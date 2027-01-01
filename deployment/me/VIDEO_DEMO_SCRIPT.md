# 🎬 វីដេអូបង្រៀនបង្កើត Pipeline: PostgreSQL ទៅ Data Lakehouse (Databricks) តាមរយៈ CDC
## ឯកសារមគ្គុទ្ទេសក៍ និង Script និយាយលម្អិតបែបគ្រូបង្រៀនសិស្ស (Instructor-Style Tutorial Guide)

> **ប្រធានបទ:** Implement Change Data Capture (CDC) - PostgreSQL to Data Lakehouse (Databricks Community)  
> **អ្នកសម្របសម្រួល / Speaker:** Sophiram (Group 5)  
> **ទម្រង់:** Tutorial Step-by-Step បង្រៀនតាំងពីដំបូងរហូតដល់ចប់ ព្រមទាំងបកស្រាយកូដ និងតេស្តផ្ទាល់ភ្នែក  
> **លក្ខខណ្ឌ Logo Overlay វីដេអូ:**  
> - **ខាងឆ្វេង:** ISTAD Logo (Scale 10%, x = -1681, y = 958)  
> - **ខាងស្ដាំ:** MPTC Logo (Scale 22%, x = 1030, y = 958) និង CBRD Logo (Scale 11%, x = 1673, y = 958)

---

# 📑 មាតិកានៃមេរៀន (Lesson Outline)
1. **[Scene 1] សេចក្ដីផ្ដើម និងស្ថាបត្យកម្មប្រព័ន្ធ (Intro & Architecture Overview)**
2. **[Scene 2] ការរៀបចំ និងដំណើរការ Infrastructure (Prerequisites & Setup)**
3. **[Scene 3] Flow 1: បង្កើត Python Kafka Consumer ទៅកាន់ Databricks Bronze Layer**
4. **[Scene 4] Flow 2: ប្រើ Spark Structured Streaming ឆ្លងកាត់ Bronze & Silver Layers**
5. **[Scene 5] ការធ្វើតេស្ត Live ជាក់ស្ដែង: INSERT, UPDATE, DELETE & Audit Trail**
6. **[Scene 6] សង្ខេបមេរៀន និងការបញ្ចប់ (Outro & Recap)**

---

## 🎬 [Scene 1] សេចក្ដីផ្ដើម និងស្ថាបត្យកម្មប្រព័ន្ធ (Intro & Architecture Overview)

### 🖥️ [On Screen / Action]:
- បើក Slide ដំបូង ឬបង្ហាញរូបភាពស្ថាបត្យកម្ម (Architecture Diagram) ពេញអេក្រង់។
- រូបភាពបង្ហាញពីលំហូរ: `PostgreSQL (WAL)` ➔ `Debezium Connector` ➔ `Apache Kafka (3 Brokers)` ➔ `Databricks Lakehouse (Bronze & Silver Layers)`.

```
┌─────────────────┐      ┌──────────────────┐      ┌─────────────────────────┐
│ PostgreSQL:5433 │ ───► │ Debezium Connect │ ───► │ Kafka Cluster 3 Brokers │
│  (WAL Logical)  │      │   (Port 8083)    │      │ (39092, 39094, 39096)   │
└─────────────────┘      └──────────────────┘      └────────────┬────────────┘
                                                                │
                 ┌──────────────────────────────────────────────┴─────────────────────────────┐
                 ▼ (Flow 1: Python Consumer)                                                  ▼ (Flow 2: Spark Streaming)
     ┌─────────────────────────────────────────┐                                  ┌───────────────────────────────────┐
     │ flow1_kafka_to_databricks_bronze.py     │                                  │ Spark Structured Streaming        │
     │ - Extract & Transform                   │                                  │ - readStream from Kafka           │
     │ - Deduplication & Offset Commit         │                                  │ - Microbatch & Checkpointing      │
     │ - Ingest to Databricks DBFS/Table       │                                  │ - Delta Lake MERGE (Upsert/Delete)│
     └──────────────────┬──────────────────────┘                                  └─────────────────┬─────────────────┘
                        ▼                                                                           ▼
     ┌─────────────────────────────────────────┐                                  ┌───────────────────────────────────┐
     │ 🥉 BRONZE DELTA TABLE: `bronze_cdc_users`│                                  │ 🥈 SILVER DELTA TABLE: `silver_users`│
     │ (Raw CDC event append & audit history)  │                                  │ (Cleaned SCD Type 1, current state│
     └─────────────────────────────────────────┘                                  └───────────────────────────────────┘
```

### 🎙️ [Voiceover Script (Khmer)]:
> *"សួស្ដីអ្នកទាំងអស់គ្នា! សូមស្វាគមន៍មកកាន់វីដេអូមេរៀនអនុវត្តជាក់ស្ដែងពីរបៀបបង្កើត **Data Pipeline ដោយប្រើបច្ចេកវិទ្យា Change Data Capture (CDC)** ពី **PostgreSQL** ទៅកាន់ **Data Lakehouse (Databricks)**។  
> 
> តើអ្វីទៅជាបញ្ហាដែលយើងចង់ដោះស្រាយ?  
> ជាទូទៅ នៅក្នុងប្រព័ន្ធ Enterprise យើងមាន Transactional Database ដូចជា PostgreSQL សម្រាប់ដំណើរការ Web ឬ Mobile App។ ប៉ុន្តែក្រុម Data Engineers ឬ Data Scientists ត្រូវការទិន្នន័យទាំងនោះភ្លាមៗ ដើម្បីធ្វើ Analytics, Machine Learning ឬ Dashboard ដោយមិនចង់ប៉ះពាល់ដល់ Performance របស់ Database ចម្បងឡើយ។  
> 
> ដំណោះស្រាយដ៏ល្អបំផុត គឺ **CDC (Change Data Capture)**:  
> - នៅពេលមានការ **INSERT, UPDATE, ឬ DELETE** ក្នុង PostgreSQL វានឹងកត់ត្រាចូលក្នុង **Write-Ahead Log (WAL)**។  
> - **Debezium** នឹងចាប់យក Log នោះភ្លាមៗ ហើយបំប្លែងជា Event ផ្ញើទៅកាន់ **Apache Kafka**។  
> - បន្ទាប់មក យើងនឹងរៀនវិធីសាស្ត្រ ២ ក្នុងការទាញទិន្នន័យពី Kafka ចូលក្នុង Databricks:  
>   - **Flow 1:** យើងនឹងសរសេរ **Python Kafka Consumer** ដោយផ្ទាល់ដៃ ដើម្បីទាញ Event, ឆែក Deduplication, Commit Offset និង Ingest ចូល **Bronze Table**។  
>   - **Flow 2:** យើងនឹងប្រើ **Spark Structured Streaming** ជាមួយ **Delta Lake MERGE** ដើម្បីរៀបចំទិន្នន័យឆ្លងកាត់ **Bronze** (ស្រទាប់ Raw) និង **Silver** (ស្រទាប់ Cleansed Current State)។  
> 
> តោះ! កុំឱ្យខាតពេលយូរ យើងចាប់ផ្ដើម Setup បរិស្ថានការងារទាំងអស់គ្នា!"*

---

## 🛠️ [Scene 2] ការរៀបចំ និងដំណើរការ Infrastructure (Prerequisites & Setup)

### 🖥️ [On Screen / Action]:
- បើក Terminal (Git Bash ឬ PowerShell) ក្នុង VS Code ត្រង់ Folder: `../cdc`
- Highlight បង្ហាញឯកសារ Compose នីមួយៗ រួចវាយ Command ដំណើរការ Containers ម្តងមួយៗ។

### 💻 [Code Explanation]:
1. **`../cdc/postgres/docker-compose.yml`**: ចំណុចស្លាប់រស់គឺ `wal_level=logical` ដើម្បីបើក Logical Decoding ឱ្យ Debezium អាន WAL បាន។
2. **`../cdc/kafka/docker-compose.yml`**: បង្កើត Kafka Cluster 3 Brokers តាម KRaft mode (គ្មាន ZooKeeper) ជាមួយ Replication Factor 3 ធានា High Availability។
3. **`../cdc/debezium/docker-compose.yml`**: ជា CDC Engine ភ្ជាប់ Kafka Broker ដើម្បីរង់ចាំទទួល Connector Configs។

### ⌨️ [Terminal Commands to Run]:
```bash
# 1. ចូលទៅកាន់ CDC Directory
cd /d/MicroserviceProject/istad-ite-project/deployment/cdc

# 2. Start PostgreSQL (Source DB នៅលើ Port 5433)
docker compose -f postgres/docker-compose.yml up -d

# 3. Start Kafka Cluster 3 Brokers (Ports 39092, 39094, 39096)
docker compose -f kafka/docker-compose.yml up -d

# 4. Start Debezium Connect Engine (Port 8083)
docker compose -f debezium/docker-compose.yml up -d

# 5. ពិនិត្យមើល Container ទាំងអស់
docker ps --filter "name=cdc" --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
```

បន្ទាប់ពី Debezium `Up (healthy)` ហើយ យើងធ្វើការ Register PostgreSQL Source Connector:
```bash
# Register Connector តាម REST API
curl -i -X POST http://localhost:8083/connectors \
  -H "Accept:application/json" \
  -H "Content-Type:application/json" \
  -d @debezium/pg-source-connector.json

# ផ្ទៀងផ្ទាត់ស្ថានភាព Connector
curl -s http://localhost:8083/connectors/pg-ecommerce-source/status
```

### 🎙️ [Voiceover Script (Khmer)]:
> *"ជំហានដំបូង គឺយើងត្រូវ Start Infrastructure ទាំងអស់ជាមុនសិន។  
> យើងមាន Container ធំៗចំនួន ៣ ផ្នែក៖  
> ១. **PostgreSQL Container (`cdc-postgres`)**: យើងរត់វានៅលើ Port `5433`។ កន្លែងដែលសំខាន់បំផុតក្នុងឯកសារ `../cdc/postgres/docker-compose.yml` គឺយើងកំណត់ parameter `wal_level=logical`។ ប្រសិនបើគ្មាន parameter នេះទេ PostgreSQL នឹងមិនកត់ត្រា row-level changes ឡើយ ហើយ Debezium ក៏មិនអាចដំណើរការបានដែរ។  
> ២. **Kafka Cluster (`cdc-kafka-1, 2, 3`)**: យើងបង្កើតជា 3-broker cluster ដោយប្រើបច្ចេកវិទ្យា KRaft mode ដែលមិនត្រូវការ ZooKeeper ឡើយ។  
> ៣. **Debezium Connect**: ជាម៉ាស៊ីនបំប្លែងទិន្នន័យពី WAL របស់ Postgres ទៅជា Kafka Message។  
>
> ឥឡូវដូចដែលអ្នកទាំងអស់គ្នាឃើញលើ Terminal Containers ទាំងអស់បាន `Up` និង `healthy` រួចរាល់ហើយ។  
> បន្ទាប់មក យើងផ្ញើ JSON Configuration `pg-source-connector.json` ទៅកាន់ Debezium REST API តាមរយៈ `curl POST`។  
> ពេលយើង check status ឃើញលោតពាក្យ **`state: RUNNING`** ទាំង Connector និង Task នោះមានន័យថា Debezium បានភ្ជាប់ជាមួយ PostgreSQL និងកំពុងចាំស្ដាប់ការផ្លាស់ប្ដូរទិន្នន័យ ១០០% ហើយ!"*

---

## 🐍 [Scene 3] Flow 1: បង្កើត Python Kafka Consumer ទៅកាន់ Databricks Bronze Layer

### 🖥️ [On Screen / Action]:
- បើកឯកសារ [`../cdc/databricks/flow1_kafka_to_databricks_bronze.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow1_kafka_to_databricks_bronze.py) ក្នុង VS Code។
- Highlight ផ្នែកកូដធំៗទាំង ៥ តាមលំដាប់លំដោយ។

### 💻 [Code Explanation]:

#### ១. ការបង្កើត Consumer និង Subscribe Topics
```python
self.consumer_conf = {
    "bootstrap.servers": bootstrap_servers,  # localhost:39092
    "group.id": group_id,
    "auto.offset.reset": "earliest",
    "enable.auto.commit": False,             # បិទ Auto Commit ដើម្បីគ្រប់គ្រងដោយដៃ
    "session.timeout.ms": 15000,
}
self.consumer = Consumer(self.consumer_conf)
self.consumer.subscribe(self.topics)
```
- **គោលបំណង:** ភ្ជាប់ទៅកាន់ Kafka Broker `localhost:39092` និងស្ដាប់ Topic `pgserver.public.users`។ ការកំណត់ `enable.auto.commit: False` គឺដើម្បីកុំឱ្យ Kafka commit offset ដោយស្វ័យប្រវត្តិមុនពេលដែលយើង save ទិន្នន័យបានសម្រេច។

#### ២. ការដោះស្រាយភាពស្ទួន (Duplicate Handling)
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
- **គោលបំណង:** ប្រសិនបើ Network មានបញ្ហា ហើយ Kafka ផ្ញើ Event ដដែលមកម្តងទៀត យើងបង្កើត Signature SHA-256 ពី `(table, id, op, ts_ms, lsn)`។ ប្រសិនបើ Signature នេះធ្លាប់មានក្នុង Cache ហើយ វានឹងត្រូវបាន drop ចោលភ្លាម ការពារទិន្នន័យស្ទួន។

#### ៣. ការបំប្លែង Event និងបែងចែក INSERT, UPDATE, DELETE
```python
payload = data.get("payload", data)
op = payload.get("op")           # 'c'=INSERT, 'u'=UPDATE, 'd'=DELETE
before = payload.get("before")   # ទិន្នន័យចាស់
after = payload.get("after")     # ទិន្នន័យថ្មី

bronze_record = {
    "_bronze_id": f"{topic}_{partition}_{offset}",
    "_cdc_table": table,
    "_cdc_op": op,
    "_op_description": {"c": "INSERT", "u": "UPDATE", "d": "DELETE"}.get(op),
    "_is_deleted": (op == "d"),
    "_ingest_timestamp": datetime.now(timezone.utc).isoformat(),
    "before_state": before,
    "after_state": after,
    "current_data": after if op in ("c", "u", "r") else before,
}
```
- **គោលបំណង:** ស្រង់ទិន្នន័យពី Debezium Envelope។ បើ `op == 'c'` គឺ INSERT យក `after`, បើ `op == 'u'` គឺ UPDATE យកទាំង `before` និង `after`, បើ `op == 'd'` គឺ DELETE យក `before` និងដាក់ `_is_deleted = True` សម្រាប់ Audit Trail។

#### ៤. ការគ្រប់គ្រង Offset ដោយដៃ (Manual Offset Management)
```python
# បន្ទាប់ពី Save Batch ចូលទៅក្នុង Storage ជោគជ័យ ទើបហៅ:
self.consumer.commit(asynchronous=False)
```
- **គោលបំណង:** ធានានូវ **At-least-once Processing**។ ប្រសិនបើ Script ដាច់ភ្លើងនៅពាក់កណ្ដាលទី ពេលបើកឡើងវិញ វានឹងទាញពី Offset ចុងក្រោយដែល Save ជោគជ័យ ដោយមិនបាត់ Event ឡើយ។

---

### 🖥️ [Action - Run Terminal]:
បើក Terminal រួច Run Script សាកល្បង៖
```bash
python deployment/cdc/databricks/flow1_kafka_to_databricks_bronze.py --local-only --max-messages 5
```

### 🖥️ [Action - Switch to Databricks Notebook]:
- បើក Browser ចូល Databricks Community: `flow1_databricks_bronze_notebook`
- បង្ហាញកូដបង្កើត Delta Table:
```python
# Save as Managed Delta Table in Databricks Serverless
(
    raw_bronze_df.write
    .format("delta")
    .mode("overwrite")
    .saveAsTable("bronze_cdc_users")
)
```
- ចុច Run SQL Cell: `SELECT * FROM bronze_cdc_users;`

### 🎙️ [Voiceover Script (Khmer)]:
> *"ឥឡូវនេះ យើងចូលមកដល់ **Flow 1: Python Kafka Consumer ទៅកាន់ Databricks Bronze Layer**។  
> នៅក្នុង file `flow1_kafka_to_databricks_bronze.py` យើងបានសរសេរកូដមួយដើម្បីធ្វើតួនាទីជាអ្នកទាញទិន្នន័យពី Kafka យកទៅតម្កល់ក្នុង Data Lakehouse។  
> 
> សូមក្រឡេកមើលចំណុចគន្លឹះធំៗទាំង ៤ នៅក្នុងកូដនេះ៖  
> - **ចំណុចទី ១ (Connection & Manual Offset):** យើងកំណត់ `enable.auto.commit = False`។ ហេតុអ្វីបានជាយើងត្រូវបិទ auto commit? ពីព្រោះយើងចង់ធ្វើ **Manual Offset Management**។ យើងនឹងបញ្ជាឱ្យ Kafka commit offset តែនៅពេលណាដែលទិន្នន័យត្រូវបាន save ជោគជ័យចូលទៅក្នុង Disk ឬ Databricks ប៉ុណ្ណោះ។ នេះជាការធានាថា គ្មាន Event ណាត្រូវបានបាត់បង់ឡើយ ទោះជាកុំព្យូទ័ររលត់ភ្លាមៗក៏ដោយ។  
> - **ចំណុចទី ២ (Duplicate Handling):** យើងបង្កើត class `CDCDeduplicator`។ វានឹងបង្កើត hash signature ពី Table, ID, Operation និង Timestamp។ បើមាន Event ស្ទួនធ្លាក់មក វានឹងច្រោះចោលភ្លាម។  
> - **ចំណុចទី ៣ (Extract & Transform):** Debezium បោះកញ្ចប់មកមានសភាពធំ និងស្មុគស្មាញ។ យើងស្រង់យកតែ `before`, `after`, និងប្រភេទប្រតិបត្តិការ `op`។ បើ `op = c` គឺ INSERT, បើ `u` គឺ UPDATE, ហើយបើ `d` គឺ DELETE។  
> 
> ឥឡូវខ្ញុំនឹង Run Script នេះនៅលើ Terminal ឱ្យអ្នកទាំងអស់គ្នាទស្សនា។  
> *(ចង្អុល mouse លើ Terminal)* ដូចដែលអ្នកទាំងអស់គ្នាឃើញ Script បានចាប់យក Event ពី Kafka ភ្លាមៗ ហើយធ្វើការ Commit Offset ដោយជោគជ័យ!  
> 
> បន្ទាប់មក នៅលើ Databricks Notebook `flow1_databricks_bronze_notebook` យើងយកទិន្នន័យ Raw CDC នោះមក save ចូលជា Delta Table ឈ្មោះថា `bronze_cdc_users`។  
> ពេលយើង run command `SELECT * FROM bronze_cdc_users` យើងឃើញទិន្នន័យទាំងអស់ត្រូវបានកត់ត្រាទុកយ៉ាងលម្អិត រួមទាំងប្រវត្តិនៃការ INSERT, UPDATE និង DELETE ផងដែរ!"*

---

## ⚡ [Scene 4] Flow 2: ប្រើ Spark Structured Streaming ឆ្លងកាត់ Bronze & Silver Layers

### 🖥️ [On Screen / Action]:
- បើកបង្ហាញ Diagram Medallion Architecture (Bronze ➔ Silver).
- បើក Databricks Notebook: [`flow2_databricks_spark_streaming_notebook.py`](file:///D:/MicroserviceProject/istad-ite-project/deployment/cdc/databricks/flow2_databricks_spark_streaming_notebook.py)

```
                       Medallion Architecture
 ┌──────────────────────┐         ┌────────────────────────┐
 │   🥉 BRONZE LAYER    │ ──────► │    🥈 SILVER LAYER     │
 │ `bronze_users_stream`│ MERGE   │     `silver_users`     │
 │  - Raw Append Mode   │ (Upsert)│  - Cleansed Schema     │
 │  - Audit Event Log   │         │  - SCD Type 1          │
 │  - Keeps c, u, d     │         │  - Active State Only   │
 └──────────────────────┘         └────────────────────────┘
```

### 💻 [Code Explanation]:

#### ១. Configure Kafka Data Source ក្នុង Spark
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
- **គោលបំណង:** បង្កើត Streaming DataFrame អាន Message ជា Real-time ពី Kafka Topic ដោយផ្ទាល់។

#### ២. Write ចូល Bronze Layer ជាមួយ Checkpointing
```python
bronze_query = (
    bronze_stream.writeStream
    .format("delta")
    .outputMode("append")
    .option("checkpointLocation", "/FileStore/checkpoints/cdc_bronze_users")
    .start(PATH_DELTA_BRONZE)
)
```
- **គោលបំណង:** ស្រទាប់ Bronze គឺរក្សាទុកទិន្នន័យបែប Raw Append ដោយមិនទាន់កែច្នៃឡើយ។ `checkpointLocation` ធានាការចងចាំ State និង Fault Tolerance។

#### ៣. Transform, Deduplicate និង MERGE ចូល Silver Layer
```python
silver_table = DeltaTable.forPath(spark, PATH_DELTA_SILVER)

(
    silver_table.alias("target")
    .merge(deduped_df.alias("source"), "target.id = source.id")
    # ១. បើ Event ជា DELETE ('d') -> លុបចេញពី Silver
    .whenMatchedDelete(condition="source.op = 'd'")
    # ២. បើ Event ជា UPDATE ('u') -> កែប្រែ Name & Email
    .whenMatchedUpdate(set={
        "name": "source.name",
        "email": "source.email",
        "ingest_time": "source.ingest_time"
    })
    # ៣. បើ Event ជា INSERT ('c') -> បន្ថែម Record ថ្មី
    .whenNotMatchedInsert(condition="source.op != 'd'", values={
        "id": "source.id",
        "name": "source.name",
        "email": "source.email",
        "ingest_time": "source.ingest_time"
    })
    .execute()
)
```
- **គោលបំណង:** Silver Layer គឺអនុវត្ត **SCD Type 1 (Slowly Changing Dimension)**។ យើងប្រើ `DeltaTable.merge` ដើម្បី Upsert: បើ INSERT បញ្ចូលថ្មី, បើ UPDATE ផ្លាស់ប្ដូរតម្លៃចាស់, ហើយបើ DELETE គឺលុបចេញពីតារាង Silver ភ្លាម ដើម្បីឱ្យ Silver Table ឆ្លុះបញ្ចាំងពី **Current Active State**។

### 🎙️ [Voiceover Script (Khmer)]:
> *"ឥឡូវនេះ យើងបន្តដំណើរទៅកាន់ **Flow 2: ប្រើប្រាស់ Spark Structured Streaming នៅក្នុង Databricks**។  
> នៅក្នុងស្ថាបត្យកម្មទំនើប Data Lakehouse យើងប្រើប្រាស់គោលការណ៍ **Medallion Architecture** ដែលបែងចែកជាស្រទាប់ Bronze និង Silver៖  
> 
> - **ស្រទាប់ទី ១ គឺ Bronze Layer:** យើងប្រើ `spark.readStream.format('kafka')` ដើម្បីអាន Stream ដោយផ្ទាល់ពី Kafka Topic។ បន្ទាប់មក យើង writeStream ចូលជា Delta Table ក្នុង `append` mode។ ស្រទាប់ Bronze នេះមាននាទីជា Raw Storage រក្សាទុកប្រវត្តិ Change គ្រប់ Event ទាំងអស់ មិនថាតែ INSERT, UPDATE ឬ DELETE ឡើយ ដោយមាន Checkpointing ធានា Fault Tolerance។  
> 
> - **ស្រទាប់ទី ២ គឺ Silver Layer:** ស្រទាប់នេះត្រូវការទិន្នន័យដែលស្អាត (Cleansed Data) និងឆ្លុះបញ្ចាំងពីស្ថានភាពបច្ចុប្បន្ន (Current State)។ ដើម្បីសម្រេចបាននូវចំណុចនេះ នៅក្នុង Function `process_cdc_microbatch`:  
>   - ទីមួយ យើងធ្វើ Deduplication ដោយប្រើ `dropDuplicates(['id', 'ts_ms'])`។  
>   - ទីពីរ យើងប្រើអាវុធដ៏មានឥទ្ធិពលបំផុតរបស់ Delta Lake គឺ **`DeltaTable.merge` (Upsert)**៖  
>     - ប្រសិនបើ Event នោះជា **DELETE (`op = 'd'`)** យើងប្រើ `.whenMatchedDelete()` ដើម្បីលុប Record នោះចេញពី Silver Table ភ្លាម។  
>     - ប្រសិនបើ Event នោះជា **UPDATE (`op = 'u'`)** យើងប្រើ `.whenMatchedUpdate()` ដើម្បី Update ឈ្មោះ ឬ Email ថ្មី។  
>     - ហើយប្រសិនបើ Event នោះជា **INSERT (`op = 'c'`)** យើងប្រើ `.whenNotMatchedInsert()` ដើម្បីបន្ថែម Row ថ្មីចូល។  
> 
> នេះហើយជាបច្ចេកទេសដ៏អស្ចារ្យដែលធ្វើឱ្យស្រទាប់ Silver របស់យើងក្លាយជា Single Source of Truth!"*

---

## 🧪 [Scene 5] ការធ្វើតេស្ត Live ជាក់ស្ដែង: INSERT, UPDATE, DELETE & Audit Trail

### 🖥️ [On Screen / Action]:
- ចែក Screen ជាពីរ៖ ម្ខាង Terminal (PostgreSQL & Kafka Consumer) និងម្ខាង Browser (Databricks)។
- វាយ SQL Command ក្នុង Terminal ម្តងមួយៗ ហើយ Refresh បង្ហាញលទ្ធផលលើ Databricks ភ្លាមៗ។

### ⌨️ [Terminal SQL Commands to Run]:

#### 1. តេស្ត INSERT
```bash
docker exec cdc-postgres psql -U admin -d ecommerce -c "
INSERT INTO users (name, email) VALUES ('Sophiram Instructor', 'instructor@istad.co');
SELECT id, name, email FROM users ORDER BY id DESC LIMIT 1;"
```

#### 2. តេស្ត UPDATE
```bash
docker exec cdc-postgres psql -U admin -d ecommerce -c "
UPDATE users SET name='Sophiram Lead Engineer' WHERE email='instructor@istad.co';
SELECT id, name, email FROM users WHERE email='instructor@istad.co';"
```

#### 3. តេស្ត DELETE
```bash
docker exec cdc-postgres psql -U admin -d ecommerce -c "
DELETE FROM users WHERE email='instructor@istad.co';
SELECT COUNT(*) as user_exists FROM users WHERE email='instructor@istad.co';"
```

### 🖥️ [Action - Query Databricks]:
លើ Databricks Notebook រត់ SQL Query:
```sql
-- ពិនិត្យមើល Bronze Table (ឃើញប្រវត្តិទាំង ៣ សកម្មភាព: c, u, d)
SELECT _cdc_op, _op_description, _is_deleted, payload 
FROM bronze_cdc_users 
ORDER BY _cdc_offset DESC LIMIT 5;
```

### 🎙️ [Voiceover Script (Khmer)]:
> *"ឥឡូវនេះ ដើម្បីឱ្យកាន់តែច្បាស់ យើងមកធ្វើការ Test Live ផ្ទាល់ភ្នែកជាមួយគ្នាទាំងអស់គ្នា!  
> 
> **តេស្តទី ១: ប្រតិបត្តិការ INSERT**  
> ខ្ញុំធ្វើការ INSERT user ថ្មីឈ្មោះ 'Sophiram Instructor' ចូលទៅក្នុង PostgreSQL។  
> *(ចុច Enter លើ Terminal)*  
> ភ្លាមៗនោះ នៅលើ Python Consumer និង Kafka UI យើងឃើញ Message ថ្មីមួយបានធ្លាក់ចូលមកភ្លាម។ នៅក្នុង Databricks តារាង Bronze បានកត់ត្រា Event នេះដោយមាន `_cdc_op: 'c'` និង `_is_deleted: false`។  
> 
> **តេស្តទី ២: ប្រតិបត្តិការ UPDATE**  
> ឥឡូវខ្ញុំកែប្រែឈ្មោះ user នេះទៅជា 'Sophiram Lead Engineer'។  
> *(ចុច Enter លើ Terminal)*  
> ក្រឡេកមកមើល Databricks តារាង Bronze ទទួលបាន Event ថ្មីមួយទៀតដែលមាន `_cdc_op: 'u'` ដែលមានទាំង Before State ឈ្មោះចាស់ និង After State ឈ្មោះថ្មី។  
> 
> **តេស្តទី ៣: ប្រតិបត្តិការ DELETE**  
> ចុងក្រោយ ខ្ញុំលុប user នេះចេញពី PostgreSQL តែម្តង។  
> *(ចុច Enter លើ Terminal)*  
> នៅក្នុង Database ដើម PostgreSQL ទិន្នន័យត្រូវបានលុបបាត់ (Count = 0)។  
> ប៉ុន្តែក្រឡេកមកមើលក្នុង **Bronze Data Lakehouse** របស់យើង៖ ទិន្នន័យមិនបានបាត់បង់ទៅណាឡើយ! វាត្រូវបានកត់ត្រាទុកជា Soft-Delete ជាមួយ `_cdc_op: 'd'` និង `_is_deleted: true`។  
> នេះហើយជាអត្ថប្រយោជន៍ដ៏ធំធេងនៃ Data Lakehouse គឺយើងមាន **Complete Audit Trail** ដឹងច្បាស់ថា Record ណាត្រូវបានលុប នៅម៉ោងប៉ុន្មាន និងដោយអ្នកណា!"*

---

## 🎯 [Scene 6] សង្ខេបមេរៀន និងការបញ្ចប់ (Outro & Recap)

### 🖥️ [On Screen / Action]:
- បង្ហាញ Slide សង្ខេបលទ្ធផល និង Table ប្រៀបធៀប។
- បង្ហាញមុខ Speaker ឬ Logo ISTAD, MPTC, CBRD តាមការកំណត់។

### 📊 [Summary Comparison Table on Slide]:
| លក្ខណៈសម្បត្តិ (Feature) | PostgreSQL (Source) | Bronze Layer (Data Lake) | Silver Layer (Data Lake) |
|---|---|---|---|
| **ទម្រង់ផ្ទុក (Storage)** | Relational Rows | Delta Lake Raw Append | Delta Lake Cleaned |
| **ការលុបទិន្នន័យ (DELETE)** | Hard Delete (បាត់ទិន្នន័យ) | Soft Delete / Audit Log | Matched & Deleted / Flag |
| **ប្រវត្តិការកែប្រែ (History)** | ឃើញតែតម្លៃចុងក្រោយ | រក្សាទុកគ្រប់ Version (SCD2) | Current State (SCD1) |
| **គោលបំណងប្រើប្រាស់** | OLTP (Web/App Backend) | Raw Storage & Audit Log | BI, Analytics & Machine Learning |

### 🎙️ [Voiceover Script (Khmer)]:
> *"ជាចុងបញ្ចប់នៃវីដេអូនេះ យើងបានសម្រេចនូវសមិទ្ធផលសំខាន់ៗជាច្រើន៖  
> ១. យើងបានយល់ច្បាស់ពីគោលការណ៍នៃ **CDC តាមរយៈ PostgreSQL WAL និង Debezium**។  
> ២. យើងបានបង្កើត **Python Kafka Consumer** ក្នុង **Flow 1** ដោយមានទាំងការគ្រប់គ្រង Offset ដោយដៃ និងការការពារទិន្នន័យស្ទួន (Deduplication)។  
> ៣. យើងបានកសាង **Medallion Pipeline** ក្នុង **Flow 2** ដោយប្រើ **Spark Structured Streaming** និង **Delta Lake MERGE** ឆ្លងកាត់ស្រទាប់ Bronze និង Silver យ៉ាងរលូន។  
> ៤. និងបានធ្វើការផ្ទៀងផ្ទាត់រាល់ប្រតិបត្តិការ **INSERT, UPDATE, DELETE** ធានាបាននូវ Data Consistency និង Audit Trail ក្នុងប្រព័ន្ធ Data Lakehouse។  
> 
> ខ្ញុំបាទឈ្មោះ Sophiram តំណាងឱ្យ Group 5 សូមថ្លែងអំណរគុណយ៉ាងជ្រាលជ្រៅចំពោះការទស្សនា និងតាមដានវីដេអូនេះតាំងពីដើមរហូតដល់ចប់។  
> ប្រសិនបើមានចម្ងល់បន្ថែម អ្នកទាំងអស់គ្នាអាច comment ឬពិភាក្សាគ្នាបាន។ សូមជម្រាបលា និងជួបគ្នាក្នុងវីដេអូបន្ទាប់!"*

---

# 📋 Checklist មុនពេលចុច Record វីដេអូ (Pre-Recording Checklist)
- [ ] Docker Containers ទាំង ៧ កំពុង `Up (healthy)` (`cdc-postgres`, `cdc-kafka-1/2/3`, `cdc-kafka-ui`, `cdc-mongodb`, `cdc-debezium-connect`)
- [ ] PostgreSQL Source Connector កំពុងស្ថិតក្នុង State `RUNNING`
- [ ] Terminal បាន CD ទៅកាន់: `D:\MicroserviceProject\istad-ite-project\deployment\cdc\databricks`
- [ ] ផ្ទាំង Browser បានបើក Databricks Community Workspace រួចជាស្រេច
- [ ] Logo ISTAD (ឆ្វេង), MPTC & CBRD (ស្ដាំ) បានរៀបចំក្នុង OBS / កម្មវិធី Record ត្រឹមត្រូវតាម Coordinate
- [ ] សាកល្បង Mic សំឡេងឱ្យច្បាស់ល្អ គ្មានសំឡេងរំខាន
