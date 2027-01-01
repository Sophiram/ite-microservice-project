# 📘 ការពន្យល់លម្អិតពីកូដ Flow 2 (Line-by-Line & Cell-by-Cell Code Explanation)

> **File:** [`../cdc/databricks/flow2_databricks_spark_streaming_notebook.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow2_databricks_spark_streaming_notebook.py)  
> **Topic:** Native Apache Spark Structured Streaming with Pinggy TCP Tunnel & Delta Lake MERGE  
> **Author:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)  
> **Assignment:** Task 2 — PostgreSQL → Data Lakehouse (Databricks Community) (+20 pts)

---

## 📑 មាតិកា (Table of Contents)
1. [ទិដ្ឋភាពទូទៅនៃស្ថាបត្យកម្ម Flow 2](#១-ទិដ្ឋភាពទូទៅនៃស្ថាបត្យកម្ម-flow-2)
2. [ការពន្យល់ Cell ទី ១៖ ការកំណត់ Schemas និង Parameters នៃការតភ្ជាប់](#២-ការពន្យល់-cell-ទី-១-ការកំណត់-schemas-និង-parameters-នៃការតភ្ជាប់)
3. [ការពន្យល់ Cell ទី ២៖ Ingest Stream ពី Kafka ចូល Bronze Layer (`bronze_users_raw`)](#៣-ការពន្យល់-cell-ទី-២-ingest-stream-ពី-kafka-ចូល-bronze-layer-bronze_users_raw)
4. [ការពន្យល់ Cell ទី ៣៖ Process Stream ពី Bronze ចូល Silver Layer (Delta MERGE INTO)](#៤-ការពន្យល់-cell-ទី-៣-process-stream-ពី-bronze-ចូល-silver-layer-delta-merge-into)
5. [ការពន្យល់ Cell ទី ៤៖ Live Demonstration & Verification (INSERT, UPDATE, DELETE)](#៥-ការពន្យល់-cell-ទី-៤-live-demonstration--verification-insert-update-delete)
6. [ការពន្យល់ Cell ទី ៥៖ Medallion Architecture Comparison (Bronze vs Silver)](#៦-ការពន្យល់-cell-ទី-៥-medallion-architecture-comparison-bronze-vs-silver)

---

## ១. ទិដ្ឋភាពទូទៅនៃស្ថាបត្យកម្ម Flow 2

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

## ២. ការពន្យល់ Cell ទី ១៖ ការកំណត់ Schemas និង Parameters នៃការតភ្ជាប់

```python
from pyspark.sql import functions as F
from pyspark.sql.types import StructType, StructField, StringType, LongType, IntegerType
from delta.tables import DeltaTable
```
* **ការពន្យល់៖**
  * `pyspark.sql.functions as F`: ផ្ដល់នូវ SQL functions សំខាន់ៗដូចជា `current_timestamp()`, `from_json()`, `coalesce()` សម្រាប់ដំណើរការទិន្នន័យក្នុង DataFrame។
  * `pyspark.sql.types`: ផ្ដល់ Data Types ដូចជា `IntegerType`, `StringType`, `LongType`, `StructType` សម្រាប់កំណត់ Schema របស់ Debezium CDC Payload។
  * `delta.tables.DeltaTable`: ជា Class សំខាន់របស់ **Delta Lake API** សម្រាប់ធ្វើប្រតិបត្តិការកម្រិតខ្ពស់ដូចជា `MERGE INTO`, `UPDATE`, `DELETE` និង Time Travel។

```python
KAFKA_BOOTSTRAP_SERVERS = "guidt-202-79-25-250.run.pinggy-free.link:33837"
KAFKA_TOPIC = "pgserver.public.users"
CHECKPOINT_BRONZE = "/Volumes/workspace/default/cdc_raw_data/checkpoints/bronze"
CHECKPOINT_SILVER = "/Volumes/workspace/default/cdc_raw_data/checkpoints/silver"
```
* **ការពន្យល់៖**
  * `KAFKA_BOOTSTRAP_SERVERS`: អាសយដ្ឋាន Public Internet ដែលផ្ដល់ដោយ **Pinggy TCP Tunnel** ដែលបើកផ្លូវពី Cloud Databricks ចូលមកកាន់ Kafka Broker នៅលើម៉ាស៊ីនផ្ទាល់ខ្លួន (`localhost:39092`)។
  * `KAFKA_TOPIC`: ឈ្មោះ Topic ដែល Debezium បញ្ជូនរាល់បម្រែបម្រួលរបស់ Table `users` មក។
  * `CHECKPOINT_BRONZE` & `CHECKPOINT_SILVER`: ទីតាំងរក្សាទុក Offset State ក្នុង **Unity Catalog Volume**។ Checkpoint នេះធានាភាព **Fault-Tolerance** និង **Exactly-Once processing** ប្រសិនបើ Cluster ដួល ឬ Restart ក៏ Streaming មិនបាត់បង់ទិន្នន័យ ឬអានស្ទួនដែរ។

```python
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
```
* **ការពន្យល់៖**
  * `user_schema`: កំណត់ទម្រង់ជួរឈររបស់ User (`id`, `name`, `email`)។
  * `cdc_schema`: កំណត់ទម្រង់ Envelope របស់ Debezium៖
    * `op`: ប្រភេទប្រតិបត្តិការ (`c` = CREATE/INSERT, `u` = UPDATE, `d` = DELETE, `r` = INITIAL SNAPSHOT)
    * `ts_ms`: ពេលវេលាគិតជា Milliseconds ដែល Event បានកើតឡើងក្នុង PostgreSQL
    * `before`: ផ្ទុកតម្លៃចាស់មុនពេលកែប្រែ (មានតម្លៃពេល Update ឬ Delete)
    * `after`: ផ្ទុកតម្លៃថ្មីក្រោយពេលកែប្រែ (មានតម្លៃពេល Insert ឬ Update)

---

## ៣. ការពន្យល់ Cell ទី ២៖ Ingest Stream ពី Kafka ចូល Bronze Layer (`bronze_users_raw`)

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
```
* **ការពន្យល់៖**
  * `spark.readStream.format("kafka")`: ប្រើ Native Apache Spark Kafka Connector ដើម្បីភ្ជាប់ទៅកាន់ Kafka Broker តាមអ៊ីនធឺណិត។
  * `.option("startingOffsets", "earliest")`: អានចាប់តាំងពី Message ដំបូងបង្អស់ដែលមានក្នុង Topic។
  * `.option("failOnDataLoss", "false")`: ការពារកុំឱ្យ Streaming Query ដួល ប្រសិនបើ Kafka Topic ត្រូវបាន Reset ឬ Purge សារចាស់ៗ។

```python
# 2. Select Value ជា String និងបន្ថែម Ingestion Timestamp
df_bronze = (
    df_kafka
    .selectExpr("CAST(value AS STRING) as raw_json", "timestamp as kafka_ts", "offset", "partition")
    .withColumn("ingested_at", F.current_timestamp())
)
```
* **ការពន្យល់៖**
  * ដោយសារ Kafka រក្សាទុក Payload ជា Binary Bytes ដូច្នេះយើងត្រូវប្រើ `CAST(value AS STRING)` ដើម្បីបម្លែងជាអត្ថបទ JSON ដើម (`raw_json`)។
  * យើងរក្សាទុកទាំង `offset`, `partition`, `kafka_ts` និងបន្ថែម `ingested_at` ដើម្បីដឹងពីពេលវេលាដែល Databricks ទទួលបានទិន្នន័យ។

```python
# 3. Write Stream ចូល Delta Bronze Table
bronze_query = (
    df_bronze.writeStream
    .format("delta")
    .option("checkpointLocation", CHECKPOINT_BRONZE)
    .outputMode("append")
    .table("bronze_users_raw")
)
```
* **ការពន្យល់៖**
  * `.format("delta")`: សរសេរទិន្នន័យចូល Delta Lake Storage Format គាំទ្រ ACID Transactions។
  * `.outputMode("append")`: **Bronze Layer ត្រូវតែប្រើ Append Mode** ជានិច្ច ព្រោះគោលដៅនៃ Bronze Layer គឺរក្សាទុកប្រវត្តិ Audit Log ទាំងអស់ (Insert, Update, Delete) ដោយគ្មានការលុបចោលទិន្នន័យចាស់ឡើយ (Immutable Raw History)។
  * `.table("bronze_users_raw")`: បង្កើតជា Managed Delta Table ឈ្មោះ `bronze_users_raw` ក្នុង Unity Catalog។

---

## ៤. ការពន្យល់ Cell ទី ៣៖ Process Stream ពី Bronze ចូល Silver Layer (Delta MERGE INTO)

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
```
* **ការពន្យល់៖** បង្កើតតារាង Silver Table ជាមុន ដើម្បីធានាថា Schema មានភាពច្បាស់លាស់ និងត្រៀមទទួលការធ្វើ `MERGE`។

```python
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
```
* **ការពន្យល់៖**
  * `F.from_json(F.col("raw_json"), cdc_schema)`: ពន្លា JSON Text ឱ្យទៅជា Structured Columns តាម CDC Schema។
  * `F.coalesce(after.id, before.id)`: ក្នុងករណីប្រតិបត្តិការ **DELETE (`d`)** តម្លៃ `after` គឺស្មើ `null` ដូច្នេះ `coalesce` នឹងដកស្រង់ ID ពី `before.id` មកជំនួសវិញ ដើម្បីដឹងថាត្រូវលុប User ID ណាពី Silver Table!

```python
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
```
* **ការពន្យល់ (ចំណុចគន្លឹះនៃ SCD Type 1 Upsert/Delete):**
  * `silver_table.alias("target").merge(..., "target.id = source.id")`: ប្រៀបធៀបរវាងទិន្នន័យបច្ចុប្បន្ន (`target`) ជាមួយទិន្នន័យថ្មីដែលទើបហូរចូល (`source`) ដោយផ្អែកលើ Primary Key `id`។
  * `.whenMatchedDelete(...)`: ប្រសិនបើមាន ID ដូចគ្នា ហើយ Event ជា `DELETE` (`op = 'd'`) វានឹង**លុប Row នោះចេញពី Silver Table**។
  * `.whenMatchedUpdate(...)`: ប្រសិនបើមាន ID ដូចគ្នា ហើយ Event ជា `UPDATE` (`op = 'u'`) វានឹង**កែប្រែ Name និង Email ទៅតាមទិន្នន័យថ្មី**។
  * `.whenNotMatchedInsert(...)`: ប្រសិនបើគ្មាន ID នេះក្នុង Silver Table ទេ វានឹង**បញ្ចូលជា User ថ្មី**។
  * នេះធានាថា Silver Table តែងតែស្ថិតក្នុងស្ថានភាពបច្ចុប្បន្នចុងក្រោយបង្អស់ (Current State) ដូចគ្នានឹង PostgreSQL ដែរ!

```python
# 5. Write Stream ចូល Delta Silver Table ដោយប្រើ foreachBatch
silver_query = (
    df_silver_parsed.writeStream
    .format("delta")
    .foreachBatch(upsert_to_silver)
    .option("checkpointLocation", CHECKPOINT_SILVER)
    .start()
)
```
* **ការពន្យល់៖**
  * ដោយសារ Spark Streaming ធម្មតាមិនអាចធ្វើ Delta `MERGE INTO` បានដោយផ្ទាល់ទេ ទើប Spark ផ្ដល់នូវ API `.foreachBatch(upsert_to_silver)` ដើម្បីឱ្យរាល់ពេលមាន Microbatch ថ្មីហូរចូល វានឹងហៅ Function `upsert_to_silver` មកធ្វើការ Merge ចូល Delta Table ដោយស្វ័យប្រវត្តិ។

---

## ៥. ការពន្យល់ Cell ទី ៤៖ Live Demonstration & Verification (INSERT, UPDATE, DELETE)

* **🧪 ជំហានទី ១ (INSERT):**
  * រត់ `INSERT INTO users (name, email) VALUES ('Dara Pich', 'dara@istad.co');` លើ Postgres
  * Cell SQL `SELECT * FROM silver_users WHERE email = 'dara@istad.co';` នឹងបង្ហាញ User ឈ្មោះ **Dara Pich** ដែលទើបបញ្ចូលថ្មី។
* **🧪 ជំហានទី ២ (UPDATE):**
  * រត់ `UPDATE users SET name = 'Dara Pich (Senior Dev)' ...` លើ Postgres
  * Cell SQL `SELECT * FROM silver_users WHERE email = 'dara@istad.co';` នឹងបង្ហាញឈ្មោះថ្មី **Dara Pich (Senior Dev)** ត្រូវបានកែប្រែភ្លាមៗ។
* **🧪 ជំហានទី ៣ (DELETE):**
  * រត់ `DELETE FROM users WHERE email = 'dara@istad.co';` លើ Postgres
  * Cell SQL ក្នុង **Silver**: នឹងបង្ហាញ **Count = 0** (User ត្រូវបានលុបចេញបាត់ពី Silver Table)។
  * Cell SQL ក្នុង **Bronze**: នឹងបង្ហាញ **Event DELETE នៅតែរក្សាទុក** ក្នុង `bronze_users_raw` (Audit Log មិនបាត់បង់)។

---

## ៦. ការពន្យល់ Cell ទី ៥៖ Medallion Architecture Comparison (Bronze vs Silver)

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
* **ការពន្យល់៖**
  * **Bronze Layer:** រាប់ចំនួន Events ទាំងអស់ (រួមទាំង Insert, Update, Delete) ដូច្នេះចំនួន Row នឹងកើនឡើងជានិច្ច គ្មានការថយចុះទេ។
  * **Silver Layer:** រាប់តែចំនួន Active Users ជាក់ស្ដែងប៉ុណ្ណោះ (ពេល Delete ចំនួន Row នឹងថយចុះ)។
  * Query នេះបង្ហាញឱ្យលោកគ្រូឃើញច្បាស់ពីភាពខុសគ្នារវាង **Raw History Storage (Bronze)** និង **Curated Current State (Silver)** ក្នុងស្ថាបត្យកម្ម Databricks Lakehouse!
