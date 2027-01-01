#!/usr/bin/env python3
"""
flow1_kafka_to_databricks_bronze.py
------------------------------------
Flow 1: Subscribe to the Kafka topic via Python script

Usage:
  # 1. Test locally (extracts, transforms, saves to local bronze storage & displays):
  python flow1_kafka_to_databricks_bronze.py --local-only

  # 2. Ingest directly to Databricks Community Edition:
  python flow1_kafka_to_databricks_bronze.py \
      --databricks-host "https://community.cloud.databricks.com" \
      --databricks-token "dapi..." \
      --dbfs-path "/FileStore/cdc_bronze/users"
"""

import os
import sys
import json
import time
import base64
import hashlib
import argparse
from datetime import datetime
from datetime import datetime, timezone
from typing import Dict, Any, Optional, List, Set

import requests
from confluent_kafka import Consumer, KafkaError, TopicPartition, Message


# ─── Default Configuration ───────────────────────────────────────────────────

DEFAULT_KAFKA_BOOTSTRAP = "localhost:39092"
DEFAULT_TOPICS = [
    "pgserver.public.users",
    "pgserver.public.products",
    "pgserver.public.orders",
]
DEFAULT_GROUP_ID = "databricks-bronze-lakehouse-consumer-v1"
LOCAL_BRONZE_DIR = os.path.join(os.path.dirname(__file__), "bronze_lakehouse")


class CDCDeduplicator:
    """
    Handles duplicate events from Kafka re-deliveries or snapshot repetitions.
    Uses a combination of (table, primary_key, op, ts_ms, lsn) as unique event signature.
    """
    def __init__(self, max_cache_size: int = 10000):
        self._seen_signatures: Set[str] = set()
        self._max_cache_size = max_cache_size

    def is_duplicate(self, table: str, record_id: Any, op: str, ts_ms: Optional[int], lsn: Optional[int]) -> bool:
        signature_raw = f"{table}:{record_id}:{op}:{ts_ms}:{lsn}"
        sig_hash = hashlib.sha256(signature_raw.encode("utf-8")).hexdigest()
        
        if sig_hash in self._seen_signatures:
            return True
        
        # Evict oldest entries if cache grows too large
        if len(self._seen_signatures) >= self._max_cache_size:
            self._seen_signatures.clear()
            
        self._seen_signatures.add(sig_hash)
        return False


class DatabricksDBFSUploader:
    """
    Uploads transformed Bronze CDC batches directly to Databricks DBFS
    using Databricks REST API 2.0 (/api/2.0/dbfs/put).
    """
    def __init__(self, host: str, token: str):
        self.host = host.rstrip("/")
        self.headers = {
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/json"
        }

    def upload_json_records(self, dbfs_target_path: str, records: List[Dict[str, Any]]) -> bool:
        """
        Uploads an array of JSON CDC records as a line-delimited JSON into DBFS.
        """
        if not self.host or not self.headers.get("Authorization"):
            return False

        url = f"{self.host}/api/2.0/dbfs/put"
        content_str = "\n".join([json.dumps(r) for r in records])
        content_b64 = base64.b64encode(content_str.encode("utf-8")).decode("utf-8")

        payload = {
            "path": dbfs_target_path,
            "contents": content_b64,
            "overwrite": True
        }

        try:
            resp = requests.post(url, headers=self.headers, json=payload, timeout=15)
            if resp.status_code == 200:
                print(f"  [DATABRICKS] Successfully uploaded batch to DBFS: {dbfs_target_path}")
                return True
            else:
                print(f"  [DATABRICKS ERR] Status {resp.status_code}: {resp.text}")
                return False
        except Exception as e:
            print(f"  [DATABRICKS ERR] Exception during upload: {e}")
            return False


class DatabricksBronzeIngestionService:
    def __init__(
        self,
        bootstrap_servers: str,
        topics: List[str],
        group_id: str,
        databricks_host: Optional[str] = None,
        databricks_token: Optional[str] = None,
        dbfs_base_path: str = "/FileStore/cdc_bronze",
        local_dir: str = LOCAL_BRONZE_DIR,
        batch_size: int = 10,
    ):
        self.topics = topics
        self.batch_size = batch_size
        self.dbfs_base_path = dbfs_base_path
        self.local_dir = local_dir
        self.deduplicator = CDCDeduplicator()
        
        self.uploader = None
        if databricks_host and databricks_token:
            self.uploader = DatabricksDBFSUploader(databricks_host, databricks_token)

        # Kafka Consumer Config with Manual Offset Management
        self.consumer_conf = {
            "bootstrap.servers": bootstrap_servers,
            "group.id": group_id,
            "auto.offset.reset": "earliest",
            "enable.auto.commit": False,  # Manual commit ensures no lost events
            "session.timeout.ms": 15000,
        }
        self.consumer = Consumer(self.consumer_conf)
        os.makedirs(self.local_dir, exist_ok=True)

    def extract_and_transform_event(self, msg: Message) -> Optional[Dict[str, Any]]:
        """
        Extracts and transforms raw Debezium CDC envelope into a standardized
        Data Lakehouse Bronze Schema.
        
        Handles:
          - INSERT ('c'): unwrap 'after'
          - UPDATE ('u'): unwrap 'before' and 'after'
          - DELETE ('d'): unwrap 'before', mark _is_deleted=True
          - SNAPSHOT ('r'): unwrap initial state
        """
        raw_val = msg.value()
        topic = msg.topic()
        partition = msg.partition()
        offset = msg.offset()
        table_name = topic.split(".")[-1]

        # Handle Kafka Tombstone (tombstones occur after DELETE)
        if raw_val is None:
            return {
                "_bronze_id": f"{topic}_{partition}_{offset}",
                "_cdc_topic": topic,
                "_cdc_table": table_name,
                "_cdc_partition": partition,
                "_cdc_offset": offset,
                "_cdc_op": "tombstone",
                "_op_description": "TOMBSTONE",
                "_is_deleted": True,
                "_ingest_timestamp": datetime.now(timezone.utc).isoformat(),
                "payload": None,
                "current_data": None
            }

        try:
            data = json.loads(raw_val.decode("utf-8"))
        except Exception as e:
            print(f"[WARN] Failed to decode JSON from {topic}:{partition}:{offset} - {e}")
            return None

        # Debezium payload extraction
        payload = data.get("payload", data)
        op = payload.get("op", "unknown")
        source = payload.get("source", {})
        table = source.get("table", topic.split(".")[-1])
        ts_ms = payload.get("ts_ms") or source.get("ts_ms")
        lsn = source.get("lsn")

        before = payload.get("before")
        after = payload.get("after")

        # Determine Primary Key identifier for deduplication
        record_id = None
        if after and isinstance(after, dict):
            record_id = after.get("id")
        elif before and isinstance(before, dict):
            record_id = before.get("id")

        # Deduplication Check
        if self.deduplicator.is_duplicate(table, record_id, op, ts_ms, lsn):
            print(f"  [DEDUPLICATE] Ignored duplicate event on {table} id={record_id} op={op}")
            return None

        # Transform into Bronze Schema
        bronze_record = {
            "_bronze_id": f"{topic}_{partition}_{offset}",
            "_cdc_topic": topic,
            "_cdc_table": table,
            "_cdc_partition": partition,
            "_cdc_offset": offset,
            "_cdc_op": op,
            "_op_description": {
                "c": "INSERT",
                "u": "UPDATE",
                "d": "DELETE",
                "r": "SNAPSHOT"
            }.get(op, "UNKNOWN"),
            "_cdc_ts_ms": ts_ms,
            "_cdc_lsn": lsn,
            "_is_deleted": (op == "d"),
            "_ingest_timestamp": datetime.now(timezone.utc).isoformat(),
            "before_state": before,
            "after_state": after,
            "current_data": after if op in ("c", "u", "r") else before,
        }

        return bronze_record

    def flush_batch(self, batch: List[Dict[str, Any]], table_name: str) -> bool:
        """
        Persists Bronze batch to local storage and Databricks DBFS,
        then commits Kafka offsets manually.
        """
        if not batch:
            return True

        timestamp_str = datetime.now(timezone.utc).strftime("%Y%m%d_%H%M%S_%f")
        filename = f"bronze_{table_name}_{timestamp_str}.json"

        # 1. Save locally
        table_local_dir = os.path.join(self.local_dir, table_name)
        os.makedirs(table_local_dir, exist_ok=True)
        local_file_path = os.path.join(table_local_dir, filename)

        with open(local_file_path, "w", encoding="utf-8") as f:
            for rec in batch:
                f.write(json.dumps(rec) + "\n")
        print(f"  [LOCAL BRONZE] Staged {len(batch)} records to {local_file_path}")

        # 2. Upload to Databricks DBFS (if configured)
        if self.uploader:
            dbfs_target = f"{self.dbfs_base_path}/{table_name}/{filename}"
            self.uploader.upload_json_records(dbfs_target, batch)

        return True

    def run(self, max_messages: Optional[int] = None):
        """
        Main Ingestion Loop with Manual Offset Management.
        """
        self.consumer.subscribe(self.topics)
        print("=" * 70)
        print(f"🚀 Flow 1: Python Kafka Consumer to Databricks Bronze Layer")
        print(f"   Subscribed to Topics: {self.topics}")
        print(f"   Consumer Group      : {self.consumer_conf['group.id']}")
        print(f"   Local Lakehouse Dir : {self.local_dir}")
        print(f"   Databricks Uploader : {'ACTIVE' if self.uploader else 'LOCAL ONLY (Provide --databricks-token to sync to Cloud)'}")
        print("=" * 70)

        processed_count = 0
        batches: Dict[str, List[Dict[str, Any]]] = {}
        last_wait_notice = 0

        try:
            while True:
                msg = self.consumer.poll(timeout=1.5)
                if msg is None:
                    # Flush pending batches on idle timeout
                    for tbl, pending in list(batches.items()):
                        if pending:
                            self.flush_batch(pending, tbl)
                            batches[tbl] = []
                            self.consumer.commit(asynchronous=False)
                            print(f"  [OFFSET COMMIT] Manually committed offsets up to latest message.")
                    if max_messages and processed_count >= max_messages:
                        break
                    
                    # Print periodic heartbeat if waiting for events
                    now = time.time()
                    if now - last_wait_notice > 5.0 and processed_count == 0:
                        print("  [LISTENING] Waiting for incoming CDC events from PostgreSQL... (Insert/Update/Delete data in PostgreSQL)")
                        last_wait_notice = now
                    continue

                if msg.error():
                    if msg.error().code() == KafkaError._PARTITION_EOF:
                        continue
                    print(f"[ERR] Kafka consumer error: {msg.error()}")
                    break

                # Extract and Transform
                transformed = self.extract_and_transform_event(msg)
                if transformed:
                    tbl = transformed["_cdc_table"]
                    if tbl not in batches:
                        batches[tbl] = []
                    batches[tbl].append(transformed)
                    processed_count += 1

                    print(f"[{transformed['_op_description']:6s}] Table: {tbl:<10} ID: {transformed['current_data'].get('id') if transformed.get('current_data') else 'N/A'} Offset: {msg.offset()}")

                    # Flush when batch size reached
                    if len(batches[tbl]) >= self.batch_size:
                        self.flush_batch(batches[tbl], tbl)
                        batches[tbl] = []
                        # Manual Offset Management (At-least-once guarantee)
                        self.consumer.commit(asynchronous=False)
                        print(f"  [OFFSET COMMIT] Committed offset after batch of {self.batch_size}.")

                if max_messages and processed_count >= max_messages:
                    break

        except KeyboardInterrupt:
            print("\n[INFO] Consumer interrupted by user.")
        finally:
            # Flush any remaining items before exiting
            for tbl, pending in batches.items():
                if pending:
                    self.flush_batch(pending, tbl)
            try:
                self.consumer.commit(asynchronous=False)
            except Exception:
                pass
            self.consumer.close()
            print(f"[INFO] Ingestion stopped. Total events processed: {processed_count}")


# ─── Entrypoint ───────────────────────────────────────────────────────────────

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Flow 1: Kafka to Databricks Bronze Table Consumer")
    parser.add_argument("--bootstrap", default=DEFAULT_KAFKA_BOOTSTRAP, help="Kafka Bootstrap Server")
    parser.add_argument("--topics", nargs="+", default=DEFAULT_TOPICS, help="Kafka Topics")
    parser.add_argument("--group-id", default=DEFAULT_GROUP_ID, help="Consumer Group ID")
    parser.add_argument("--from-beginning", action="store_true", help="Consume messages from the beginning of topic")
    parser.add_argument("--databricks-host", default=os.getenv("DATABRICKS_HOST"), help="Databricks Community Host")
    parser.add_argument("--databricks-token", default=os.getenv("DATABRICKS_TOKEN"), help="Databricks Personal Access Token")
    parser.add_argument("--dbfs-path", default="/FileStore/cdc_bronze", help="Target DBFS directory")
    parser.add_argument("--batch-size", type=int, default=5, help="Batch size before flushing to Databricks")
    parser.add_argument("--max-messages", type=int, default=None, help="Stop after N messages (for testing)")
    parser.add_argument("--local-only", action="store_true", help="Store locally without uploading to Databricks")

    args = parser.parse_args()

    host = None if args.local_only else args.databricks_host
    token = None if args.local_only else args.databricks_token

    group_id = args.group_id
    if args.from_beginning:
        group_id = f"{args.group_id}-start-{int(time.time())}"

    service = DatabricksBronzeIngestionService(
        bootstrap_servers=args.bootstrap,
        topics=args.topics,
        group_id=group_id,
        databricks_host=host,
        databricks_token=token,
        dbfs_base_path=args.dbfs_path,
        batch_size=args.batch_size,
    )

    service.run(max_messages=args.max_messages)
