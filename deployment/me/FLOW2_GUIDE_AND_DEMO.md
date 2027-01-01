# 🥈 Flow 2 Guide: Spark Structured Streaming & Live CDC Demonstration

> **Assignment:** Task 2 — PostgreSQL → Data Lakehouse (Databricks Community) (+20 pts)  
> **Member:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)  
> **Topic:** Native Apache Spark Structured Streaming with Pinggy TCP Tunnel & Medallion Architecture

---

## 📑 មាតិកា (Table of Contents)
1. [ផ្នែកទី ១៖ ការពន្យល់ពី Flow 2 ឱ្យយល់ក្បោះក្បាយ (Deep Dive)](#ផ្នែកទី-១-ការពន្យល់ពី-flow-2-ឱ្យយល់ក្បោះក្បាយ-deep-dive)
2. [ផ្នែកទី ២៖ កូដពេញលេញដូចគ្នាបេះបិទនឹង `../cdc/databricks/flow2_databricks_spark_streaming_notebook.py`](#ផ្នែកទី-២-កូដពេញលេញដូចគ្នាបេះបិទនឹង-flow2_databricks_spark_streaming_notebookpy)
3. [ផ្នែកទី ៣៖ ការធ្វើ Live Demonstration ជាក់ស្ដែង (INSERT, UPDATE, DELETE)](#ផ្នែកទី-៣-ការធ្វើ-live-demonstration-ជាក់ស្ដែង-insert-update-delete)
4. [ផ្នែកទី ៤៖ Script និយាយពន្យល់ពេលថត Video (Presentation Speech)](#ផ្នែកទី-៤-script-និយាយពន្យល់ពេលថត-video-presentation-speech)

---

# 📖 ផ្នែកទី ១៖ ការពន្យល់ពី Flow 2 ឱ្យយល់ក្បោះក្បាយ (Deep Dive)

### ១. តើ Flow 2 ជាអ្វី? ហើយខុសពី Flow 1 យ៉ាងដូចម្ដេច?
* **Flow 1 (Python Push/Staging):** យើងរត់ script Python នៅលើកុំព្យូទ័រ Local ដើម្បីទាញ Event ចេញពី Kafka រួច Save ជា File JSON ហើយ Upload ចូល Databricks Volume ដើម្បីអានជា Batch។
* **Flow 2 (Pure Native Spark Streaming):** យើង**មិនប្រើ Python Script នៅ Local ទេ**! គឺ **Databricks Spark Engine ផ្ទាល់នៅលើ Cloud ភ្ជាប់មកកាន់ Kafka របស់យើងដោយផ្ទាល់តាមរយៈ Pinggy TCP Tunnel** និងទាញទិន្នន័យបែប **Real-Time Streaming** (រាល់ពេលមានទិន្នន័យកែប្រែក្នុង Postgres គឺវាហូរចូល Databricks ក្នុងរយៈពេលត្រឹមតែពីរបីវិនាទី)។

---

### ២. ដំណើរការ End-to-End នៃ Flow 2 ក្នុង Medallion Architecture

```
[PostgreSQL:5433] ──(WAL Log)──► [Debezium:8083] ──► [Kafka Topic: users]
                                                              │
                                                      (Pinggy TCP Tunnel)
                                                              │
                                                              ▼
                                                   [Databricks Cloud Cluster]
                                                              │
              ┌───────────────────────────────────────────────┴──────────────────────────────┐
              ▼                                                                              ▼
    🥉 BRONZE LAYER (bronze_users_raw)                                            🥈 SILVER LAYER (silver_users)
    - ប្រើ spark.readStream.format("kafka")                                       - ប្រើ spark.readStream.table("bronze_users_raw")
    - រក្សាទុក Raw JSON Messages និង Offsets                                      - ប្រើ foreachBatch + DeltaTable.merge (SCD Type 1)
    - Append Mode ធានាភាព Full Audit History                                     - INSERT ('c') -> Insert ថ្មី
    - មាន Checkpointing ការពារទិន្នន័យមិនឱ្យបាត់បង់                               - UPDATE ('u') -> កែប្រែ Name & Email
                                                                                  - DELETE ('d') -> លុបចេញពី Silver
```

---

# 🛠️ ផ្នែកទី ២៖ កូដពេញលេញដូចគ្នាបេះបិទនឹង `../cdc/databricks/flow2_databricks_spark_streaming_notebook.py`

កូដខាងក្រោមនេះ គឺដូចគ្នានឹង File [`../cdc/databricks/flow2_databricks_spark_streaming_notebook.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow2_databricks_spark_streaming_notebook.py) ទាំងស្រុង៖

### 🔹 Cell 1 (Python): កំណត់ Schemas & Pinggy URL
```python
from pyspark.sql import functions as F
from pyspark.sql.types import StructType, StructField, StringType, LongType, IntegerType
from delta.tables import DeltaTable

# ⚡ Live Pinggy Tunnel URL (Active):
KAFKA_BOOTSTRAP_SERVERS = "guidt-202-79-25-250.run.pinggy-free.link:33837"
KAFKA_TOPIC = "pgserver.public.users"

# Unity Catalog Volume Checkpoint Paths
CHECKPOINT_BRONZE = "/Volumes/workspace/default/cdc_raw_data/checkpoints/bronze"
CHECKPOINT_SILVER = "/Volumes/workspace/default/cdc_raw_data/checkpoints/silver"

# Schema សម្រាប់ Debezium CDC Payload
user_schema = StructType([
    StructField("id", IntegerType()),
    StructField("name", StringType()),
    StructField("email", StringType()),
])

cdc_schema = StructType([
    StructField("op", StringType()),          # 'c'=create, 'u'=update, 'd'=delete, 'r'=snapshot
    StructField("ts_ms", LongType()),
    StructField("before", user_schema),
    StructField("after", user_schema),
])

print(f"Connecting to Kafka via Pinggy: {KAFKA_BOOTSTRAP_SERVERS}")
print(f"Target CDC Topic: {KAFKA_TOPIC}")
```

---

### 🔹 Cell 2 (Python): Ingest Stream ពី Kafka ចូល Bronze Layer (`bronze_users_raw`)
```python
# 1. Read Stream ដោយផ្ទាល់ពី Kafka
df_kafka = (
    spark.readStream
    .format("kafka")
    .option("kafka.bootstrap.servers", KAFKA_BOOTSTRAP_SERVERS)
    .option("subscribe", KAFKA_TOPIC)
    .option("startingOffsets", "earliest")
    .option("failOnDataLoss", "false")
    .load()
)

# 2. Select Value ជា String និងបន្ថែម Ingestion Timestamp
df_bronze = (
    df_kafka
    .selectExpr("CAST(value AS STRING) as raw_json", "timestamp as kafka_ts", "offset", "partition")
    .withColumn("ingested_at", F.current_timestamp())
)

# 3. Write Stream ចូល Delta Bronze Table
bronze_query = (
    df_bronze.writeStream
    .format("delta")
    .option("checkpointLocation", CHECKPOINT_BRONZE)
    .outputMode("append")
    .table("bronze_users_raw")
)

print("🚀 Bronze Stream is RUNNING in real-time!")
```

---

### 🔹 Cell 3 (Python): Process Stream ពី Bronze ចូល Silver Layer (Delta MERGE INTO)
```python
# 1. បង្កើត Silver Table ប្រសិនបើមិនទាន់មាន
spark.sql("""
    CREATE TABLE IF NOT EXISTS silver_users (
        id INT,
        name STRING,
        email STRING,
        operation STRING,
        event_ts BIGINT,
        ingested_at TIMESTAMP
    )
    USING DELTA;
""")

# 2. Read Stream ចេញពី Bronze Table
df_silver_source = spark.readStream.table("bronze_users_raw")

# 3. Parse CDC JSON Payload & Extract Current State
df_silver_parsed = (
    df_silver_source
    .withColumn("payload", F.from_json(F.col("raw_json"), cdc_schema))
    .filter(F.col("payload.op").isin("c", "u", "d", "r"))
    .select(
        F.col("payload.op").alias("operation"),
        F.col("payload.ts_ms").alias("event_ts"),
        F.coalesce(F.col("payload.after.id"), F.col("payload.before.id")).alias("id"),
        F.coalesce(F.col("payload.after.name"), F.col("payload.before.name")).alias("name"),
        F.coalesce(F.col("payload.after.email"), F.col("payload.before.email")).alias("email"),
        F.col("kafka_ts"),
        F.col("ingested_at")
    )
)

# 4. Function អនុវត្ត Delta MERGE INTO ក្នុង Microbatch នីមួយៗ
def upsert_to_silver(microbatch_df, batch_id):
    if microbatch_df.isEmpty():
        return
    
    # Deduplicate ក្នុង Microbatch ដោយជ្រើសយក Event ចុងក្រោយបំផុតតាម event_ts
    deduped_batch = microbatch_df.dropDuplicates(["id", "event_ts"])
    
    silver_table = DeltaTable.forName(spark, "silver_users")
    
    (
        silver_table.alias("target")
        .merge(
            deduped_batch.alias("source"),
            "target.id = source.id"
        )
        # ប្រតិបត្តិការ DELETE: លុប Record ចេញពី Silver
        .whenMatchedDelete(
            condition="source.operation = 'd'"
        )
        # ប្រតិបត្តិការ UPDATE: កែប្រែទិន្នន័យថ្មី
        .whenMatchedUpdate(
            condition="source.operation = 'u'",
            set={
                "name": "source.name",
                "email": "source.email",
                "operation": "source.operation",
                "event_ts": "source.event_ts",
                "ingested_at": "source.ingested_at"
            }
        )
        # ប្រតិបត្តិការ INSERT: បញ្ចូល User ថ្មី
        .whenNotMatchedInsert(
            condition="source.operation != 'd'",
            values={
                "id": "source.id",
                "name": "source.name",
                "email": "source.email",
                "operation": "source.operation",
                "event_ts": "source.event_ts",
                "ingested_at": "source.ingested_at"
            }
        )
        .execute()
    )

# 5. Write Stream ចូល Delta Silver Table ដោយប្រើ foreachBatch
silver_query = (
    df_silver_parsed.writeStream
    .format("delta")
    .foreachBatch(upsert_to_silver)
    .option("checkpointLocation", CHECKPOINT_SILVER)
    .start()
)

print("🚀 Silver Stream with Delta MERGE is RUNNING in real-time!")
```

---

# 🎬 ផ្នែកទី ៣៖ ការធ្វើ Live Demonstration ជាក់ស្ដែង (INSERT, UPDATE, DELETE)

### 🧪 តេស្តទី ១៖ INSERT (បញ្ចូលទិន្នន័យថ្មី)
**Command លើ Terminal:**
```bash
docker exec -i cdc-postgres psql -U admin -d ecommerce -c "
INSERT INTO users (name, email) VALUES ('Dara Pich', 'dara@istad.co');
"
```
**ផ្ទៀងផ្ទាត់លើ Databricks (Cell SQL):**
```sql
%sql
SELECT * FROM silver_users WHERE email = 'dara@istad.co';
```

---

### 🧪 តេស្តទី ២៖ UPDATE (កែប្រែទិន្នន័យ)
**Command លើ Terminal:**
```bash
docker exec -i cdc-postgres psql -U admin -d ecommerce -c "
UPDATE users SET name = 'Dara Pich (Senior Dev)' WHERE email = 'dara@istad.co';
"
```
**ផ្ទៀងផ្ទាត់លើ Databricks (Cell SQL):**
```sql
%sql
SELECT * FROM silver_users WHERE email = 'dara@istad.co';
```

---

### 🧪 តេស្តទី ៣៖ DELETE (លុបទិន្នន័យ)
**Command លើ Terminal:**
```bash
docker exec -i cdc-postgres psql -U admin -d ecommerce -c "
DELETE FROM users WHERE email = 'dara@istad.co';
"
```
**ផ្ទៀងផ្ទាត់លើ Databricks (Cell SQL):**
```sql
%sql
-- ក្នុង Silver: ត្រូវលុបបាត់ (Count = 0)
SELECT COUNT(*) AS count_in_silver FROM silver_users WHERE email = 'dara@istad.co';

-- ក្នុង Bronze: នៅតែរក្សាទុក Audit Log ទាំងអស់
SELECT offset, raw_json, ingested_at 
FROM bronze_users_raw 
WHERE raw_json LIKE '%dara@istad.co%' 
ORDER BY offset DESC;
```

---

### 🔹 Cell SQL: ប្រៀបធៀប Bronze vs Silver (Medallion Architecture)
```sql
%sql
SELECT 
    'Bronze Layer (Raw History of All Events)' AS layer, 
    COUNT(*) AS total_rows 
FROM bronze_users_raw
UNION ALL
SELECT 
    'Silver Layer (Active Cleansed Users Only)' AS layer, 
    COUNT(*) AS total_rows 
FROM silver_users;
```

---

# 🎙️ ផ្នែកទី ៤៖ Script និយាយពន្យល់ពេលថត Video (Presentation Speech)

### [នាទី 0:00 - 0:45] — សេចក្ដីផ្ដើម និងស្ថាបត្យកម្ម (Introduction & Architecture)

> «ជម្រាបសួរលោកគ្រូ និងសួស្ដីអ្នកទាំងអស់គ្នា! ខ្ញុំបាទឈ្មោះ **សន សុភីរម្យ** តំណាងឱ្យ **Group 5**។  
> ថ្ងៃនេះខ្ញុំសូមធ្វើការបង្ហាញពី **Task 2: Flow 2 — Real-time CDC Data Pipeline ពី PostgreSQL ទៅកាន់ Data Lakehouse (Databricks Community)** ដោយប្រើប្រាស់ **Apache Spark Structured Streaming** និង **Medallion Architecture (Bronze & Silver Layers)**។
>
> **ស្ថាបត្យកម្មប្រព័ន្ធរបស់យើងមានដូចខាងក្រោម៖**
> 1. នៅពេលមានប្រតិបត្តិការលើ PostgreSQL នោះ **Debezium CDC Connector** នឹងចាប់យក WAL Log ភ្លាមៗ រួច Publish ចូលទៅកាន់ **Kafka Cluster (KRaft)** លើ Topic `pgserver.public.users`។
> 2. ដោយសារតែកុំព្យូទ័ររបស់យើងជា Local Network ហើយ **Databricks ស្ថិតនៅលើ Cloud** ដូច្នេះយើងបានប្រើប្រាស់ **Pinggy TCP Tunnel** ដើម្បីបើក Public Tunnel អនុញ្ញាតឱ្យ Databricks Cloud Spark Cluster អាចតភ្ជាប់ចូលមកកាន់ Kafka Broker របស់យើងបានដោយផ្ទាល់។
> 3. នៅលើ Databricks យើងប្រើ **Spark Structured Streaming (`spark.readStream.format("kafka")`)** ដើម្បីទាញយកទិន្នន័យជា Real-Time ចូល **Bronze Layer (`bronze_users_raw`)** ហើយបន្ត Stream ធ្វើ **Deduplication** និងបំប្លែងទិន្នន័យចូល **Silver Layer (`silver_users`)** ដោយប្រើ Delta Lake **MERGE INTO**។»

---

### [នាទី 0:45 - 2:00] — ការបកស្រាយកូដលើ Databricks Notebook (Code Walkthrough)

> «ឥឡូវនេះ សូមក្រឡេកមកមើលកូដនៅលើ Databricks Notebook របស់យើង៖
> - **ត្រង់ Cell ទី ១ & ២:** យើងប្រើ `spark.readStream.format("kafka")` ដោយចង្អុលទៅកាន់ Pinggy URL និង Subscribe លើ Topic `pgserver.public.users`។ យើងជ្រើសរើស `startingOffsets = earliest` ដើម្បីធានាថាមិនបាត់បង់ទិន្នន័យ និងសរសេរចូល **Bronze Delta Table** ជាមួយ Checkpointing ធានាភាព Fault-Tolerant។
> - **ត្រង់ Cell ទី ៣ (Silver Layer):** យើងអាន Stream បន្តពី Bronze Table រួចប្រើ `foreachBatch` ជាមួយ **`DeltaTable.merge` (SCD Type 1)**។ បើជា INSERT គឺបង្កើត User ថ្មី, បើជា UPDATE គឺកែប្រែ Name & Email, ហើយបើជា DELETE គឺលុប User នោះចេញពី Silver Table ភ្លាមៗ។»

---

### [នាទី 2:00 - 3:30] — ការបង្ហាញ Live Demonstration ជាក់ស្ដែង (INSERT, UPDATE, DELETE)

> «ឥឡូវនេះ ខ្ញុំសូមធ្វើការ Demo ផ្ទាល់លើ Terminal ដើម្បីឱ្យលោកគ្រូបានឃើញទិន្នន័យហូរចូល Real-Time៖
> 
> *(បើក Terminal រួច Run Command INSERT)*  
> ខ្ញុំនឹងធ្វើការ **INSERT** ទិន្នន័យ User ថ្មីចូល PostgreSQL៖
> ```bash
> docker exec -i cdc-postgres psql -U admin -d ecommerce -c "INSERT INTO users (name, email) VALUES ('Dara Pich', 'dara@istad.co');"
> ```
> *(ត្រឡប់មក Databricks UI ហើយ Run `SELECT * FROM silver_users WHERE email = 'dara@istad.co';`)*  
> 👉 លោកគ្រូអាចឃើញថា ទិន្នន័យ **Dara Pich** បានហូរចូលមកដល់ Silver Layer ដោយស្វ័យប្រវត្តិក្នុងរយៈពេលត្រឹមតែប៉ុន្មានវិនាទីប៉ុណ្ណោះ!
>
> *(បើក Terminal រួច Run Command UPDATE)*  
> បន្ទាប់មក ខ្ញុំនឹងធ្វើការ **UPDATE** ឈ្មោះគាត់៖
> ```bash
> docker exec -i cdc-postgres psql -U admin -d ecommerce -c "UPDATE users SET name = 'Dara Pich (Senior Dev)' WHERE email = 'dara@istad.co';"
> ```
> *(ត្រឡប់មក Databricks UI ហើយ Run Query ម្ដងទៀត)*  
> 👉 នៅក្នុង Silver Table ឈ្មោះរបស់គាត់ត្រូវបាន Update ទៅជា **Dara Pich (Senior Dev)** យ៉ាងត្រឹមត្រូវ។
>
> *(បើក Terminal រួច Run Command DELETE)*  
> ជាចុងក្រោយ ខ្ញុំនឹងធ្វើការ **DELETE** User នេះចេញពី Postgres៖
> ```bash
> docker exec -i cdc-postgres psql -U admin -d ecommerce -c "DELETE FROM users WHERE email = 'dara@istad.co';"
> ```
> នៅក្នុង Silver Table គឺ User នេះត្រូវបានលុបចេញបាត់ (Count = 0) ប៉ុន្តែនៅក្នុង Bronze Table គឺនៅតែរក្សាទុក Event `DELETE` នេះទុកជា Audit Log យ៉ាងច្បាស់លាស់។»

---

### [នាទី 3:30 - 4:00] — សេចក្ដីសន្និដ្ឋាន (Conclusion)

> «សរុបមក Flow 2 របស់យើងបានដំណើរការយ៉ាងរលូន ដោយបង្ហាញពី៖
> 1. ការតភ្ជាប់ **Public Kafka Streaming** ចូល Databricks Cloud ដោយប្រើ Pinggy Tunnel។
> 2. ការអនុវត្ត **End-to-End Spark Structured Streaming**។
> 3. ការសាងសង់ **Medallion Architecture (Bronze & Silver)** ជាមួយ Delta Lake MERGE ធានាបាននូវ Data Quality, Deduplication និង ACID Transactions។
> 
> ខ្ញុំបាទសូមអរគុណលោកគ្រូសម្រាប់ការតាមដានទស្សនា!»
