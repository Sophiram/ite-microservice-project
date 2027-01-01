#!/usr/bin/env python3
"""
pg_to_mongo_cdc.py
------------------
PostgreSQL → MongoDB CDC Helper Script

CDC service info (deployment/cdc/):
  PostgreSQL    : cdc-postgres:5432 (internal) | localhost:5433 (external)
                  user=admin  password=admin123  db=ecommerce
  Kafka         : cdc-kafka-1:9090 (internal)  | localhost:39092 (external)
  MongoDB       : cdc-mongodb:27017 (internal)  | localhost:27018 (external)
                  user=mongod  password=mongod  authSource=admin
  Kafka Connect : localhost:8083

Usage:
    pip install confluent-kafka requests
    python pg_to_mongo_cdc.py --register   # register both connectors
    python pg_to_mongo_cdc.py --status     # check connector health
    python pg_to_mongo_cdc.py --consume    # watch live CDC events
"""

import json
import argparse
import requests
from confluent_kafka import Consumer, KafkaError

# ─── Configuration ────────────────────────────────────────────────────────────

KAFKA_CONNECT_URL = "http://localhost:8083"
KAFKA_BOOTSTRAP   = "localhost:39092"       # cdc-kafka-1 external listener
TOPICS = [
    "pgserver.public.users",
    "pgserver.public.orders",
    "pgserver.public.products",
]
CONSUMER_GROUP = "pg-mongo-cdc-debug"

# ─── Connector payloads ───────────────────────────────────────────────────────

PG_SOURCE_CONNECTOR = {
    "name": "pg-ecommerce-source",
    "config": {
        "connector.class": "io.debezium.connector.postgresql.PostgresConnector",
        "tasks.max": "1",

        "database.hostname": "cdc-postgres",
        "database.port": "5432",
        "database.user": "admin",
        "database.password": "admin123",
        "database.dbname": "ecommerce",
        "topic.prefix": "pgserver",

        "plugin.name": "pgoutput",
        "slot.name": "debezium_slot",
        "publication.name": "debezium_publication",
        "table.include.list": "public.*",
        "heartbeat.interval.ms": "10000",
        "snapshot.mode": "initial",
    },
}

MONGO_SINK_CONNECTOR = {
    "name": "mongo-sink-connector",
    "config": {
        "connector.class": "com.mongodb.kafka.connect.MongoSinkConnector",
        "tasks.max": "1",

        "topics": ",".join(TOPICS),
        "connection.uri": "mongodb://mongod:mongod@cdc-mongodb:27017/?authSource=admin",
        "database": "ecommerce_cdc",

        "mongo.errors.tolerance": "all",
        "mongo.errors.log.enable": "true",

        "transforms": "unwrap",
        "transforms.unwrap.type": "io.debezium.transforms.ExtractNewRecordState",
        "transforms.unwrap.drop.tombstones": "false",
        "transforms.unwrap.delete.handling.mode": "rewrite",
        "transforms.unwrap.add.fields": "op,ts_ms,source.table",

        "document.id.strategy": "com.mongodb.kafka.connect.sink.processor.id.strategy.FullKeyStrategy",
        "writemodel.strategy": "com.mongodb.kafka.connect.sink.writemodel.strategy.ReplaceOneBusinessKeyStrategy",

        "topic.override.pgserver.public.users.collection": "users",
        "topic.override.pgserver.public.orders.collection": "orders",
        "topic.override.pgserver.public.products.collection": "products",
    },
}

# ─── Helpers ──────────────────────────────────────────────────────────────────

def register_connector(payload: dict) -> None:
    name = payload["name"]
    url  = f"{KAFKA_CONNECT_URL}/connectors"

    existing = requests.get(f"{url}/{name}").status_code
    if existing == 200:
        print(f"[INFO] Connector '{name}' already exists — updating...")
        resp = requests.put(
            f"{url}/{name}/config",
            headers={"Content-Type": "application/json"},
            data=json.dumps(payload["config"]),
        )
    else:
        print(f"[INFO] Registering connector '{name}'...")
        resp = requests.post(
            url,
            headers={"Content-Type": "application/json"},
            data=json.dumps(payload),
        )

    if resp.status_code in (200, 201):
        print(f"[OK]   '{name}' registered successfully.")
    else:
        print(f"[ERR]  Failed '{name}': {resp.status_code} — {resp.text}")


def check_connector_status(name: str) -> None:
    resp = requests.get(f"{KAFKA_CONNECT_URL}/connectors/{name}/status")
    if resp.status_code == 200:
        status = resp.json()
        print(f"\n[STATUS] {name}")
        print(f"  Connector : {status['connector']['state']}")
        for task in status.get("tasks", []):
            print(f"  Task {task['id']}    : {task['state']}")
            if task.get("trace"):
                print(f"  Trace     : {task['trace'][:400]}")
    else:
        print(f"[ERR] Cannot get status for '{name}': {resp.status_code}")


def consume_events(limit: int = 50) -> None:
    conf = {
        "bootstrap.servers": KAFKA_BOOTSTRAP,
        "group.id": CONSUMER_GROUP,
        "auto.offset.reset": "earliest",
        "enable.auto.commit": "true",
    }
    consumer = Consumer(conf)
    consumer.subscribe(TOPICS)
    print(f"\n[CONSUMER] Listening on: {TOPICS}")
    print("─" * 60)

    op_map = {"c": "INSERT", "u": "UPDATE", "d": "DELETE", "r": "SNAPSHOT"}
    count = 0

    try:
        while count < limit:
            msg = consumer.poll(timeout=5.0)
            if msg is None:
                print("[CONSUMER] Waiting for messages...")
                continue
            if msg.error():
                if msg.error().code() == KafkaError._PARTITION_EOF:
                    continue
                print(f"[ERR] {msg.error()}")
                break

            if msg.value() is None:
                print(f"  [TOMBSTONE] topic={msg.topic()} key={msg.key()}")
                count += 1
                continue

            try:
                value = json.loads(msg.value().decode("utf-8"))
            except json.JSONDecodeError:
                continue

            payload = value.get("payload", value)
            op      = payload.get("op", "?")
            table   = payload.get("source", {}).get("table", msg.topic())
            after   = payload.get("after")
            before  = payload.get("before")

            op_label = op_map.get(op, op)
            print(f"  [{op_label:8s}] table={table}")
            if op in ("c", "u", "r") and after:
                print(f"             after  → {json.dumps(after)}")
            if op in ("u", "d") and before:
                print(f"             before → {json.dumps(before)}")
            print()
            count += 1

    except KeyboardInterrupt:
        print("\n[CONSUMER] Stopped by user.")
    finally:
        consumer.close()
        print(f"[CONSUMER] Processed {count} events.")


# ─── Main ─────────────────────────────────────────────────────────────────────

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="PG → MongoDB CDC Helper")
    parser.add_argument("--register", action="store_true", help="Register source + sink connectors")
    parser.add_argument("--status",   action="store_true", help="Print connector statuses")
    parser.add_argument("--consume",  action="store_true", help="Consume and print CDC events")
    parser.add_argument("--limit",    type=int, default=50, help="Max events to consume (default: 50)")
    args = parser.parse_args()

    if args.register:
        register_connector(PG_SOURCE_CONNECTOR)
        register_connector(MONGO_SINK_CONNECTOR)
    if args.status:
        check_connector_status("pg-ecommerce-source")
        check_connector_status("mongo-sink-connector")
    if args.consume:
        consume_events(limit=args.limit)
    if not any([args.register, args.status, args.consume]):
        parser.print_help()
