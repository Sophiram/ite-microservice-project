# 🏰 មគ្គុទ្ទេសក៍ពេញលេញ: PostgreSQL → Data Lakehouse (Databricks Community) (+20 pts)

> **មុខវិជ្ជា/កិច្ចការ:** Assignment — Implement Change Data Capture (CDC)  
> **សមាជិក:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)  
> **ពិន្ទុ:** +20 pts (Task 2: PostgreSQL to Data Lakehouse)

---

# 📑 មាតិកា (Table of Contents)
1. [ស្ថាបត្យកម្មប្រព័ន្ធ Medallion Lakehouse (Architecture)](#1-ស្ថាបត្យកម្មប្រព័ន្ធ-medallion-lakehouse)
2. [Flow 1: Python Kafka Consumer → Databricks Bronze Table](#2-flow-1-python-kafka-consumer--databricks-bronze-table)
   - [2.1 គោលបំណង និងសមាសភាគ](#21-គោលបំណង-និងសមាសភាគ)
   - [2.2 ការបកស្រាយកូដ `flow1_kafka_to_databricks_bronze.py`](#22-ការបកស្រាយកូដ-flow1_kafka_to_databricks_bronzepy)
   - [2.3 ការបកស្រាយ Notebook `flow1_databricks_bronze_notebook.py`](#23-ការបកស្រាយ-notebook-flow1_databricks_bronze_notebookpy)
   - [2.4 របៀប Run និងលទ្ធផលជាក់ស្ដែង](#24-របៀប-run-និងលទ្ធផលជាក់ស្ដែង)
3. [Flow 2: Spark Structured Streaming & Kafka Connector ក្នុង Databricks](#3-flow-2-spark-structured-streaming--kafka-connector-ក្នុង-databricks)
   - [3.1 គោលបំណង និងសមាសភាគ](#31-គោលបំណង-និងសមាសភាគ)
   - [3.2 ការបកស្រាយ Notebook `flow2_databricks_spark_streaming_notebook.py`](#32-ការបកស្រាយ-notebook-flow2_databricks_spark_streaming_notebookpy)
   - [3.3 យុទ្ធសាស្ត្រ Delta MERGE (INSERT, UPDATE, DELETE)](#33-យុទ្ធសាស្ត្រ-delta-merge-insert-update-delete)
   - [3.4 Checkpointing និង Deduplication](#34-checkpointing-និង-deduplication)
4. [របៀប Setup លើ Databricks Community Edition](#4-របៀប-setup-លើ-databricks-community-edition)
   - [4.1 បង្កើត Single-Node Cluster](#41-បង្កើត-single-node-cluster)
   - [4.2 Import Notebooks ចូល Workspace](#42-import-notebooks-ចូល-workspace)
   - [4.3 បង្កើត Personal Access Token (PAT)](#43-បង្កើត-personal-access-token-pat)
   - [4.4 ភ្ជាប់ Localhost Kafka ទៅ Cloud Databricks តាមរយៈ Ngrok](#44-ភ្ជាប់-localhost-kafka-ទៅ-cloud-databricks-តាមរយៈ-ngrok)
5. [Script និយាយពន្យល់សម្រាប់ Video Presentation (+20 pts)](#5-script-និយាយពន្យល់សម្រាប់-video-presentation-20-pts)

---

# 1. ស្ថាបត្យកម្មប្រព័ន្ធ Medallion Lakehouse

```
┌──────────────────────────────────────────────────────────────────────────────────┐
│                   PostgreSQL to Data Lakehouse Architecture                      │
│                                                                                  │
│   [PostgreSQL:5433]                                                              │
│          │  WAL Logical Decoding (pgoutput)                                      │
│          ▼                                                                       │
│   [Debezium Connect:8083]                                                        │
│          │  Captures INSERT ('c'), UPDATE ('u'), DELETE ('d')                    │
│          ▼                                                                       │
│   [Kafka Cluster (3 Brokers: 39092, 39094, 39096)]                              │
│          │  Topic: "pgserver.public.users"                                       │
│          ├─────────────────────────────────────────┐                             │
│          │                                         │                             │
│          ▼ (FLOW 1: Python Consumer)               ▼ (FLOW 2: Spark Streaming)   │
│   [flow1_kafka_to_databricks_bronze.py]     [Spark Structured Streaming]         │
│          │  - Extract & Transform                  │  - readStream.format("kafka")│
│          │  - Duplicate handling                   │  - Checkpointing             │
│          │  - Manual offset commit                 │  - dropDuplicates            │
│          │  - DBFS REST API upload                 │  - foreachBatch MERGE        │
│          ▼                                         ▼                             │
│   [🥉 BRONZE LAYER (Delta Lake)]             [🥉 BRONZE STREAM LAYER]            │
│   `bronze_cdc_users`                         `bronze_users_stream`               │
│   (Raw append, audit history)                (Raw streaming append)              │
│                                                    │                             │
│                                                    ▼                             │
│                                              [🥈 SILVER LAYER (Delta Lake)]      │
│                                              `silver_users`                      │
│                                              (Cleaned, SCD Type 1, Upsert/Delete)│
└──────────────────────────────────────────────────────────────────────────────────┘
```

---

# 2. Flow 1: Python Kafka Consumer → Databricks Bronze Table

## 2.1 គោលបំណង និងសមាសភាគ
- **File 1:** [`flow1_kafka_to_databricks_bronze.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow1_kafka_to_databricks_bronze.py)  
  Script ដំណើរការលើម៉ាស៊ីន Local ដែលតភ្ជាប់ទៅកាន់ Kafka Broker (`localhost:39092`) ដើម្បីទាញយក CDC Events, ត្រួតពិនិត្យភាពស្ទួន (Deduplication), គ្រប់គ្រង Offset ដោយដៃ (Manual Offset Management), រៀបចំទម្រង់ Bronze Envelope និង Upload ទៅកាន់ Databricks DBFS តាមរយៈ REST API។
- **File 2:** [`flow1_databricks_bronze_notebook.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow1_databricks_bronze_notebook.py)  
  Databricks Notebook សម្រាប់អានឯកសារ JSON ដែល Upload មកក្នុង DBFS រួច Ingest ចូលតារាង Delta Lake Bronze Table `bronze_cdc_users` ជាមួយ Schema Evolution និងធ្វើការវិភាគ SQL Queries។

---

## 2.2 ការបកស្រាយកូដ `flow1_kafka_to_databricks_bronze.py`

### ក. ថ្នាក់ `CDCDeduplicator` (Deduplication Handler)
```python
class CDCDeduplicator:
    def is_duplicate(self, table: str, record_id: Any, op: str, ts_ms: Optional[int], lsn: Optional[int]) -> bool:
        signature_raw = f"{table}:{record_id}:{op}:{ts_ms}:{lsn}"
        sig_hash = hashlib.sha256(signature_raw.encode("utf-8")).hexdigest()
        if sig_hash in self._seen_signatures:
            return True
        self._seen_signatures.add(sig_hash)
        return False
```
- **គោលបំណង:** បង្កើត Signature SHA-256 ពី `(table, id, op, ts_ms, lsn)`។ ប្រសិនបើ Event ណាដែលមាន Signature ដូចគ្នាធ្លាប់ចូលរួចហើយ វានឹងត្រូវច្រោះចោល (Drop duplicate) ការពារករណី Network retry ឬ Replay។

### ខ. ការគ្រប់គ្រង Offset ដោយដៃ (Manual Offset Management)
```python
self.consumer_conf = {
    "bootstrap.servers": bootstrap_servers,
    "group.id": group_id,
    "auto.offset.reset": "earliest",
    "enable.auto.commit": False,  # Manual commit ensures no lost events
}
...
# បន្ទាប់ពី Save ចូល Disk / Upload ទៅ Databricks ជោគជ័យ ទើប Commit:
self.consumer.commit(asynchronous=False)
```
- **គោលបំណង:** បិទ Auto Commit (`enable.auto.commit: False`) ដើម្បីធានា **At-least-once Processing**។ ប្រសិនបើ Script ដួលនៅពាក់កណ្ដាលទី ពេល Restart វានឹងបន្តពី Offset ចុងក្រោយដែល Save ជោគជ័យ ដោយមិនបាត់បង់ទិន្នន័យឡើយ។

### គ. ការទាញយក និងបំលែង CDC Events (Extract & Transform)
```python
payload = data.get("payload", data)
op = payload.get("op", "unknown")
before = payload.get("before")
after = payload.get("after")

bronze_record = {
    "_bronze_id": f"{topic}_{partition}_{offset}",
    "_cdc_table": table,
    "_cdc_op": op,
    "_op_description": {"c": "INSERT", "u": "UPDATE", "d": "DELETE", "r": "SNAPSHOT"}.get(op),
    "_is_deleted": (op == "d"),
    "_ingest_timestamp": datetime.now(timezone.utc).isoformat(),
    "before_state": before,
    "after_state": after,
    "current_data": after if op in ("c", "u", "r") else before,
}
```
- **គោលបំណង:** បំប្លែង Debezium Complex Envelope ទៅជា Flat Bronze Record ដោយរក្សាទុកទាំង `before_state`, `after_state`, ប្រភេទ Operation (`op`), និង Flag `_is_deleted` សម្រាប់ Audit Trail។

### ឃ. Upload ទៅ Databricks DBFS តាម REST API
```python
url = f"{self.host}/api/2.0/dbfs/put"
content_str = "\n".join([json.dumps(r) for r in records])
content_b64 = base64.b64encode(content_str.encode("utf-8")).decode("utf-8")
payload = {"path": dbfs_target_path, "contents": content_b64, "overwrite": True}
requests.post(url, headers=self.headers, json=payload)
```
- **គោលបំណង:** ផ្ញើ Batched JSON ទៅកាន់ Databricks File System (DBFS) ដោយផ្ទាល់តាមរយៈ HTTP POST Request 2.0 ដោយមិនបាច់ត្រូវការ Cloud Storage Bucket ខាងក្រៅ។

---

## 2.3 ការបកស្រាយ Notebook `flow1_databricks_bronze_notebook.py`

### ក. អាន JSON ចេញពី DBFS
```python
raw_bronze_df = spark.read.json(f"{DBFS_BRONZE_USERS_PATH}/*.json")
```
- អាន Batch ឯកសារទាំងអស់ដែល Upload មកកាន់ `/FileStore/cdc_bronze/users/`។

### ខ. Ingest ចូល Delta Lake Table
```python
(
    raw_bronze_df.write
    .format("delta")
    .mode("append")
    .option("mergeSchema", "true")
    .save(DELTA_BRONZE_TABLE_PATH)
)
```
- **`format("delta")`**: ប្រើ Delta Lake Storage format ដែលគាំទ្រ ACID Transactions និង Time Travel។
- **`mode("append")`**: បន្ថែមទិន្នន័យថ្មីៗចូលជាបន្តបន្ទាប់។
- **`option("mergeSchema", "true")`**: អនុញ្ញាត Schema Evolution ប្រសិនបើ PostgreSQL បន្ថែម Column ថ្មី។

---

## 2.4 របៀប Run និងលទ្ធផលជាក់ស្ដែង

### Command ដំណើរការ:
```bash
# ដំណើរការ Local Testing & Staging:
python deployment/cdc/databricks/flow1_kafka_to_databricks_bronze.py --local-only --max-messages 10

# ដំណើរការ Upload ទៅ Databricks Community:
python deployment/cdc/databricks/flow1_kafka_to_databricks_bronze.py \
    --databricks-host "https://community.cloud.databricks.com" \
    --databricks-token "dapi..." \
    --dbfs-path "/FileStore/cdc_bronze"
```

### លទ្ធផលដែលទទួលបានជាក់ស្ដែង (Verified Live Output):
```
======================================================================
🚀 Flow 1: Python Kafka Consumer to Databricks Bronze Layer
   Subscribed to Topics: ['pgserver.public.users', 'pgserver.public.products', 'pgserver.public.orders']
   Consumer Group      : databricks-bronze-lakehouse-consumer-v1
   Local Lakehouse Dir : ...\deployment\cdc\databricks\bronze_lakehouse
======================================================================
[INSERT] Table: orders     ID: 4 Offset: 5
[INSERT] Table: orders     ID: 5 Offset: 6
[DELETE] Table: orders     ID: 1 Offset: 7
[TOMBSTONE] Table: orders     ID: N/A Offset: 8
[INSERT] Table: products   ID: 1 Offset: 0
[INSERT] Table: products   ID: 2 Offset: 1
[INSERT] Table: products   ID: 3 Offset: 2
[INSERT] Table: products   ID: 4 Offset: 3
[INSERT] Table: products   ID: 5 Offset: 4
  [LOCAL BRONZE] Staged 5 records to bronze_products_20261123_070205.json
  [OFFSET COMMIT] Committed offset after batch of 5.
[INSERT] Table: users      ID: 1000004 Offset: 0
  [LOCAL BRONZE] Staged 4 records to bronze_orders_20261123_070205.json
  [LOCAL BRONZE] Staged 1 records to bronze_users_20261123_070205.json
[INFO] Ingestion stopped. Total events processed: 10
```

---

# 3. Flow 2: Spark Structured Streaming & Kafka Connector ក្នុង Databricks

## 3.1 គោលបំណង និងសមាសភាគ
- **File:** [`flow2_databricks_spark_streaming_notebook.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow2_databricks_spark_streaming_notebook.py)  
  Databricks Notebook ប្រើ Spark Structured Streaming តភ្ជាប់ដោយផ្ទាល់ទៅកាន់ Kafka Topic `pgserver.public.users`។ ទិន្នន័យត្រូវបានបញ្ជូនចូលជា **Bronze Layer** (Raw Append) រួចបន្តរៀបចំចូលជា **Silver Layer** (Cleansed Current State) ដោយប្រើបច្ចេកវិទ្យា **Delta Lake MERGE (Upsert & Delete)**។

---

## 3.2 ការកំណត់ Kafka Data Source ក្នុង Databricks
```python
kafka_raw_stream = (
    spark.readStream
    .format("kafka")
    .option("kafka.bootstrap.servers", KAFKA_BOOTSTRAP_SERVERS)
    .option("subscribe", "pgserver.public.users")
    .option("startingOffsets", "earliest")
    .option("failOnDataLoss", "false")
    .load()
)
```
- **`format("kafka")`**: ប្រើ Native Apache Spark Kafka Connector (Built-in ក្នុង Databricks Runtime)។
- **`startingOffsets: earliest`**: អានចាប់តាំងពី Event ដំបូងបង្អស់។

---

## 3.3 យុទ្ធសាស្ត្រ Delta MERGE (INSERT, UPDATE, DELETE)

នៅក្នុង Silver Layer យើងប្រើ `foreachBatch` រួមជាមួយ `DeltaTable.merge` ដើម្បីអនុវត្ត **SCD Type 1 (Slowly Changing Dimension)**:

```python
silver_table = DeltaTable.forPath(spark, PATH_DELTA_SILVER)

(
    silver_table.alias("target")
    .merge(
        deduped_df.alias("source"),
        "target.id = source.id"
    )
    # 1. ប្រតិបត្តិការ DELETE ('d')
    .whenMatchedDelete(
        condition="source.op = 'd'"
    )
    # 2. ប្រតិបត្តិការ UPDATE ('u')
    .whenMatchedUpdate(
        set={
            "name": "source.name",
            "email": "source.email",
            "created_at": "source.created_at",
            "ingest_time": "source.ingest_time"
        }
    )
    # 3. ប្រតិបត្តិការ INSERT ('c')
    .whenNotMatchedInsert(
        condition="source.op != 'd'",
        values={
            "id": "source.id",
            "name": "source.name",
            "email": "source.email",
            "created_at": "source.created_at",
            "ingest_time": "source.ingest_time"
        }
    )
    .execute()
)
```

### តារាងប្រៀបធៀបប្រតិបត្តិការក្នុង Silver Layer:
| ប្រតិបត្តិការ | CDC Op Code | សកម្មភាពលើ Delta Silver Table |
|---|---|---|
| **INSERT** | `'c'` / `'r'` | `whenNotMatchedInsert` បន្ថែម Row ថ្មី |
| **UPDATE** | `'u'` | `whenMatchedUpdate` កែប្រែ Name, Email ទៅតាម Value ថ្មី |
| **DELETE** | `'d'` | `whenMatchedDelete` លុប Row ចេញពី Silver Table |

---

## 3.4 Checkpointing និង Deduplication

1. **Checkpointing (`option("checkpointLocation", ...)`):**  
   Spark Structured Streaming កត់ត្រា Offset និង State ចូលក្នុង DBFS Directory (`/FileStore/checkpoints/...`)។ ប្រសិនបើ Cluster Restart ឬ Failover កើតឡើង Spark នឹង Resume ពីចំណុច Checkpoint នោះភ្លាម ដោយគ្មានទិន្នន័យស្ទួន ឬបាត់បង់ (Exactly-once guarantee)។
2. **Deduplication:**  
   ប្រើ `dropDuplicates(["id", "ts_ms"])` ក្នុង Microbatch ដើម្បីការពារករណី Event ដូចគ្នាត្រូវបាន Re-send ពី Network។

---

# 4. របៀប Setup លើ Databricks Community Edition

### 4.1 បង្កើត Single-Node Cluster
1. ចូលទៅកាន់ [Databricks Community](https://community.cloud.databricks.com)
2. ចុច **Compute** $\to$ **Create Compute**
3. ដាក់ឈ្មោះ Cluster (ឧ. `cdc-lakehouse-cluster`)
4. ជ្រើសរើស Databricks Runtime: **14.3 LTS (Scala 2.12, Spark 3.5.0)**
5. ចុច **Create Cluster** (រង់ចាំប្រហែល 3-5 នាទីដើម្បីឱ្យ State ប្រែជា `Running`)

### 4.2 Import Notebooks ចូល Workspace
1. ចុច **Workspace** $\to$ **Users** $\to$ Folder ឈ្មោះរបស់អ្នក
2. ចុចលើសញ្ញា Arrow ចុះក្រោម $\to$ ជ្រើសរើស **Import**
3. Import ឯកសារទាំងពីរ:
   - `flow1_databricks_bronze_notebook.py`
   - `flow2_databricks_spark_streaming_notebook.py`
4. Attach Notebook ជាមួយ Cluster ដែលទើបបង្កើតរួចចុច **Run All**

### 4.3 បង្កើត Personal Access Token (PAT)
1. ចុចលើ Profile Icon នៅជ្រុងខាងស្ដាំខាងលើ $\to$ **Settings**
2. ជ្រើសរើស **Developer** $\to$ នៅត្រង់ **Access tokens** ចុច **Manage**
3. ចុច **Generate new token** $\to$ ដាក់ឈ្មោះ `cdc-uploader` $\to$ Copy Token (ឧ. `dapi...`)
4. ប្រើ Token នេះជាមួយ `flow1_kafka_to_databricks_bronze.py`

### 4.4 ភ្ជាប់ Localhost Kafka ទៅ Cloud Databricks តាមរយៈ Ngrok
ដោយសារ Databricks Community ស្ថិតនៅលើ Cloud AWS វាមិនអាចហៅ `localhost:39092` បានដោយផ្ទាល់ឡើយ។ ដើម្បីបើក Public Tunnel ក្នុងរយៈពេល 10 វិនាទី:
```bash
# 1. ដំឡើង ngrok (បើមិនទាន់មាន): choco install ngrok ឬ download ពី ngrok.com
# 2. បើក TCP Tunnel សម្រាប់ Kafka Broker 1 (Port 39092):
ngrok tcp 39092
```
Output របស់ ngrok នឹងបង្ហាញ:
```
Forwarding   tcp://0.tcp.ap.ngrok.io:12345 -> localhost:39092
```
អ្នកគ្រាន់តែយកអាសយដ្ឋាន `0.tcp.ap.ngrok.io:12345` ទៅដាក់ក្នុងអថេរ `KAFKA_BOOTSTRAP_SERVERS` ក្នុង Databricks Notebook ជាការស្រេច!

---

# 5. Script និយាយពន្យល់សម្រាប់ Video Presentation (+20 pts)

### ឈុតទី 1: សេចក្ដីផ្ដើម (Introduction)
> *"ជម្រាបសួរលោកគ្រូ និងមិត្តភក្តិទាំងអស់គ្នា! ខ្ញុំបាទឈ្មោះ Sophiram មកពី Group 5។  
> នៅក្នុងផ្នែកទី 2 នេះ ខ្ញុំសូមបង្ហាញពីការអនុវត្តកិច្ចការបន្ថែម **PostgreSQL to Data Lakehouse (Databricks Community) (+20 pts)** ដោយប្រើប្រាស់ Medallion Architecture។  
> យើងបានបែងចែកដំណោះស្រាយជាពីរ Flows ច្បាស់លាស់:  
> - **Flow 1:** ប្រើ Python Kafka Consumer ដើម្បីទាញយក CDC Events, ដោះស្រាយ Deduplication, គ្រប់គ្រង Offset ដោយដៃ និង Ingest ចូល Databricks Delta Bronze Table។  
> - **Flow 2:** ប្រើ Spark Structured Streaming តភ្ជាប់ផ្ទាល់ជាមួយ Kafka Connector ដើម្បីបង្កើត Streaming Pipeline ឆ្លងកាត់ទាំងស្រទាប់ Bronze និង Silver Layer ដោយប្រើ Delta MERGE។"*

### ឈុតទី 2: បង្ហាញ Flow 1 (Python Consumer → Bronze Layer)
> *"សម្រាប់ Flow 1 យើងបានបង្កើត Script `flow1_kafka_to_databricks_bronze.py`។  
> នៅក្នុង Script នេះ:  
> 1. យើងបានកំណត់ `enable.auto.commit = False` ដើម្បីអនុវត្ត **Manual Offset Management** ធានាថា Offset នឹងត្រូវ Commit តែបន្ទាប់ពី Batch ត្រូវបាន Flush ជោគជ័យប៉ុណ្ណោះ។  
> 2. យើងបានបង្កើត Class `CDCDeduplicator` ដើម្បី Hash Signature ពី `(table, id, op, ts_ms, lsn)` ការពារ Duplicate Events។  
> 3. យើងបំប្លែងរាល់ប្រតិបត្តិការ INSERT, UPDATE, DELETE ទៅជា Bronze Standard Schema រួច Upload ចូល Databricks DBFS តាមរយៈ Databricks REST API 2.0។  
> នៅពេលយើងបើក Notebook `flow1_databricks_bronze_notebook.py` នៅលើ Databricks យើងអាច Query តារាង Delta `bronze_cdc_users` ដែលរក្សាទុកប្រវត្តិ Change គ្រប់ Event ទាំងអស់។"*

### ឈុតទី 3: បង្ហាញ Flow 2 (Spark Structured Streaming → Bronze & Silver)
> *"សម្រាប់ Flow 2 យើងបានរៀបចំ Spark Structured Streaming Pipeline លើ Databricks:  
> 1. **Bronze Layer:** អាន Stream ផ្ទាល់ពី Kafka Topic `pgserver.public.users` តាមរយៈ `spark.readStream.format('kafka')` ហើយរក្សាទុក Raw Stream ក្នុង Delta Table ដោយមាន Checkpointing ធានាភាពមិនបាត់បង់ទិន្នន័យ។  
> 2. **Silver Layer:** យើងប្រើ PySpark Schema ដើម្បី Parse JSON Payload, ច្រោះភាពស្ទួនតាមរយៈ `dropDuplicates(['id', 'ts_ms'])` និងអនុវត្ត **DeltaTable MERGE**:  
>    - ប្រសិនបើ Event ជា `'c'` (INSERT) $\to$ បន្ថែម Record ថ្មី។  
>    - ប្រសិនបើ Event ជា `'u'` (UPDATE) $\to$ កែប្រែ Name និង Email ទៅតាមតម្លៃចុងក្រោយ។  
>    - ប្រសិនបើ Event ជា `'d'` (DELETE) $\to$ លុប Record នោះចេញពី Silver Table ភ្លាមៗ។  
> ដូចដែលលោកគ្រូបានឃើញនៅលើ Screen ក្នុងតារាង `silver_users` Record ID 1 ត្រូវបាន Update ឈ្មោះថ្មី ចំណែក Record ID 2 ត្រូវបាន Delete ចេញ ឆ្លុះបញ្ចាំងពីស្ថានភាពជាក់ស្ដែង (Current State) យ៉ាងសុក្រឹត!  
> សូមអរគុណ!"*
