# 🎬 មគ្គុទ្ទេសក៍ពន្យល់ Flow និង Script Demo វីដេអូ CDC (PostgreSQL → MongoDB)

> **បេសកកម្ម:** ពន្យល់ស្ថាបត្យកម្ម CDC, Configuration Files, និង Script សម្រាប់និយាយធ្វើ Demo វីដេអូផ្លូវការ  
> **សមាជិក:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)  
> **ពិន្ទុ:** +10 pts (PostgreSQL → MongoDB)

---

## 📑 មាតិកា (Table of Contents)
1. [ស្ថាបត្យកម្ម និង Flow ដំណើរការទាំងមូល (End-to-End Architecture)](#1-ស្ថាបត្យកម្ម-និង-flow-ដំណើរការទាំងមូល)
2. [ការពន្យល់ File នីមួយៗ និងកូដគន្លឹះសំខាន់ៗ (Files & Key Code Explained)](#2-ការពន្យល់-file-នីមួយៗ-និងកូដគន្លឹះសំខាន់ៗ)
3. [Script សម្រាប់ថតវីដេអូ Demo (Step-by-Step Video Script)](#3-script-សម្រាប់ថតវីដេអូ-demo-step-by-step-video-script)
4. [ការរៀបចំ Logo និងលក្ខខណ្ឌ Assignment](#4-ការរៀបចំ-logo-និងលក្ខខណ្ឌ-assignment)

---

## 1. ស្ថាបត្យកម្ម និង Flow ដំណើរការទាំងមូល

```
[1. Write Transaction]
   PostgreSQL (cdc-postgres:5433)
       │
       │ 1. អនុវត្ត INSERT / UPDATE / DELETE លើ Table "users"
       │ 2. PostgreSQL កត់ត្រា Row-level changes ទៅក្នុង WAL (Write-Ahead Log)
       ▼
[2. Change Data Capture Engine]
   Debezium Connect (cdc-debezium-connect:8083)
       │
       │ 3. Plugin "pgoutput" អាន WAL log តាមរយៈ Replication Slot "debezium_slot"
       │ 4. បំប្លែង Transaction ជា Debezium CDC Event (JSON Envelope)
       │ 5. បាញ់ Message ទៅកាន់ Kafka Topic: "pgserver.public.users"
       ▼
[3. Distributed Streaming Broker]
   Kafka Cluster (cdc-kafka-1/2/3: 39092, 39094, 39096)
       │
       │ 6. រក្សាទុក Message ក្នុង Partition ដោយបែងចែកតាម Key (id នៃ row)
       ▼
[4. Data Sink & Transformation]
   MongoDB Sink Connector (Plugin ក្នុង cdc-debezium-connect)
       │
       │ 7. ទាញយក Message (Consume) ពី Kafka Topic
       │ 8. អនុវត្ត SMT (ExtractNewRecordState) ដើម្បី Unwrap យកតែ Payload
       │ 9. បញ្ជូនពាក្យបញ្ជា Upsert / Replace ទៅកាន់ MongoDB
       ▼
[5. Final Target]
   MongoDB (cdc-mongodb:27018)
       │
       │ 10. Document ត្រូវបានបង្កើត ឬកែប្រែក្នុង Database "ecommerce_cdc" ភ្លាមៗ!
```

---

## 2. ការពន្យល់ File នីមួយៗ និងកូដគន្លឹះសំខាន់ៗ

### 📁 2.1. `../cdc/postgres/docker-compose.yml`
ឯកសារបង្កើត PostgreSQL Database ជា Source ដើម។

**កូដគន្លឹះសំខាន់បំផុត:**
```yaml
command:
  - postgres
  - -c
  - wal_level=logical          # 🌟 ចំណុចស្លាប់រស់! បើគ្មានពាក្យនេះ Debezium មិនអាចចាប់ទិន្នន័យបានឡើយ
  - -c
  - max_replication_slots=10   # បម្រុងទុក Slot សម្រាប់ Replication Streaming
  - -c
  - max_wal_senders=10         # ចំនួន process ដែលអនុញ្ញាតឱ្យ stream WAL ទៅក្រៅ
```
- **`wal_level=logical`**: ប្រាប់ PostgreSQL ឱ្យសរសេរព័ត៌មានលម្អិតនៃទិន្នន័យចាស់ និងថ្មី (Before/After) ចូលទៅក្នុង Log File (WAL) ជំនួសឱ្យការកត់ត្រាត្រឹមតែ physical binary block។

---

### 📁 2.2. `../cdc/kafka/docker-compose.yml`
ឯកសារបង្កើត Kafka Cluster ចំនួន ៣ Brokers ដោយដំណើរការតាម **KRaft Mode** (គ្មាន ZooKeeper) និង Kafka UI Dashboard។

**កូដគន្លឹះសំខាន់បំផុត:**
```yaml
KAFKA_PROCESS_ROLES: 'broker,controller'
CLUSTER_ID: 'cDcClUsTer-X86sw-cdc1'        # ID រួមសម្រាប់ Broker ទាំង ៣ ស្គាល់គ្នា
KAFKA_LISTENERS: 'PLAINTEXT://:9090,CONTROLLER://cdc-kafka-1:9091,EXTERNAL://:9092'
KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://cdc-kafka-1:9090,EXTERNAL://localhost:39092
```
- **Port `9090` (PLAINTEXT)**: សម្រាប់ឱ្យ Container ក្នុងបណ្តាញ Docker ដូចគ្នា (ដូចជា Debezium) ភ្ជាប់មកលឿន និងមានសុវត្ថិភាព។
- **Port `39092` (EXTERNAL)**: សម្រាប់ឱ្យកម្មវិធីខាងក្រៅ Docker (ដូចជា Python Script ឬ Databricks tunnel) ភ្ជាប់មកប្រើប្រាស់។
- **Kafka UI**: ដំណើរការលើ Port `28080` ដើម្បីតាមដាន Topic, Partition និង Message ជាក់ស្ដែង។

---

### 📁 2.3. `../cdc/debezium/docker-compose.yml`
បេះដូងនៃប្រព័ន្ធ CDC — ជាកន្លែងដែល Debezium Connect និង MongoDB Connector Plugin ដំណើរការ។

**កូដគន្លឹះសំខាន់បំផុត:**
```yaml
# 1. Container ទាញយក JAR plugin ដោយស្វ័យប្រវត្តិ
cdc-debezium-mongodb-installer:
  image: alpine:latest
  command: >
    sh -c "apk add --no-cache curl && mkdir -p /output && curl -sSL https://repo1.maven.org/maven2/org/mongodb/kafka/mongo-kafka-connect/1.14.1/mongo-kafka-connect-1.14.1-all.jar -o /output/mongo-kafka-connect-all.jar && echo 'MongoDB connector downloaded successfully.'"

# 2. Container Kafka Connect Engine
cdc-debezium-connect:
  image: debezium/connect:3.0.0.Final
  environment:
    BOOTSTRAP_SERVERS: cdc-kafka-1:9090,cdc-kafka-2:9090,cdc-kafka-3:9090
    CONNECT_PLUGIN_PATH: /kafka/connect,/kafka/connect/mongodb-connector
```
- យើងប្រើ **Multi-container pattern**: ឱ្យ `alpine` ដោនឡូត MongoDB Driver JAR ដាក់ចូល Shared Volume `cdc-debezium-plugins` រួចឱ្យ `cdc-debezium-connect` ទាញយក JAR នោះទៅចុះឈ្មោះជា Plugin ពេល Startup។

---

### 📁 2.4. `../cdc/debezium/pg-source-connector.json`
Configuration សម្រាប់ប្រាប់ Debezium ឱ្យទៅចាប់ទិន្នន័យពី PostgreSQL។

**កូដគន្លឹះសំខាន់បំផុត:**
```json
{
  "connector.class": "io.debezium.connector.postgresql.PostgresConnector",
  "database.hostname": "cdc-postgres",
  "database.dbname": "ecommerce",
  "topic.prefix": "pgserver",         // 🌟 បុព្វបទឈ្មោះ Kafka Topic (pgserver.public.<table_name>)
  "plugin.name": "pgoutput",          // ប្រើ logical decoder ផ្លូវការរបស់ PostgreSQL
  "slot.name": "debezium_slot",       // ឈ្មោះ Replication Slot ក្នុង Postgres
  "publication.name": "debezium_publication",
  "table.include.list": "public.*",   // ចាប់ទិន្នន័យគ្រប់ table ក្នុង schema public
  "snapshot.mode": "initial"          // ពេល start ដំបូង អានទិន្នន័យចាស់ទាំងអស់មកសិន
}
```

---

### 📁 2.5. `../cdc/debezium/mongo-sink-connector.json`
Configuration សម្រាប់ទាញទិន្នន័យពី Kafka ទៅសរសេរចូល MongoDB។

**កូដគន្លឹះសំខាន់បំផុត:**
```json
{
  "connector.class": "com.mongodb.kafka.connect.MongoSinkConnector",
  "topics": "pgserver.public.users,pgserver.public.orders,pgserver.public.products",
  "connection.uri": "mongodb://mongod:mongod@cdc-mongodb:27017/?authSource=admin",
  "database": "ecommerce_cdc",
  
  // 🌟 SMT: ស្រាយកញ្ចប់ Debezium Envelope យកតែសាច់ Data
  "transforms": "unwrap",
  "transforms.unwrap.type": "io.debezium.transforms.ExtractNewRecordState",
  "transforms.unwrap.delete.handling.mode": "rewrite", // 🌟 ពេល DELETE មិនបោះចោលទេ គឺកត់ត្រា field __deleted=true
  "transforms.unwrap.add.fields": "op,ts_ms,source.table",

  // យុទ្ធសាស្ត្រសរសេរ៖ បើមាន ID ជាន់គ្នា ត្រូវធ្វើ Replace/Upsert
  "writemodel.strategy": "com.mongodb.kafka.connect.sink.writemodel.strategy.ReplaceOneBusinessKeyStrategy"
}
```

---

## 3. Script សម្រាប់ថតវីដេអូ Demo (Step-by-Step Video Script)

### 🎬 SCENE 1: សេចក្តីផ្តើម (Introduction)
* **សកម្មភាពលើអេក្រង់:** បង្ហាញស្លាយ ឬ Architecture Diagram ក្នុង README.md។
* **Script និយាយ:**
> "ជម្រាបសួរលោកគ្រូ និងសួស្តីអ្នកទាំងអស់គ្នា! ខ្ញុំបាទឈ្មោះ **Sophiram** មកពី **Group 5**។ ថ្ងៃនេះខ្ញុំនឹងធ្វើការបង្ហាញ និង Demo អំពី Assignment ការអនុវត្ត **Change Data Capture (CDC)** ពី **PostgreSQL ទៅកាន់ MongoDB** ដោយប្រើប្រាស់ **Debezium** និង **Apache Kafka**។ 
>
> ស្ថាបត្យកម្មរបស់យើងមាន ៤ ផ្នែកចម្បង៖
> 1. **PostgreSQL** ជាប្រភពទិន្នន័យ ដែលបានកំណត់ `wal_level = logical`
> 2. **Debezium Kafka Connect** ចាប់យក Row-level changes តាម Logical Decoding
> 3. **Apache Kafka (3 Brokers KRaft)** ធ្វើជា Message Broker ផ្ទុក CDC Events
> 4. **MongoDB Sink Connector** ធ្វើការ Unwrap Debezium Envelope និង Upsert ចូលទៅកាន់ MongoDB ក្នុង Database `ecommerce_cdc`។"

---

### 🎬 SCENE 2: បង្ហាញ Infrastructure & Containers (Show Setup)
* **សកម្មភាពលើអេក្រង់:** បើក Terminal រត់ពាក្យបញ្ជាបង្ហាញ Container ទាំងអស់៖
  ```bash
  docker ps --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
  ```
* **Script និយាយ:**
> "ឥឡូវនេះយើងក្រឡេកមកមើល Docker Containers ដែលកំពុងដំណើរការ៖
> - យើងមាន `cdc-postgres` ដំណើរការលើ Port `5433`
> - `cdc-kafka-1`, `2`, និង `3` ដំណើរការលើ Port `39092, 39094, 39096`
> - `cdc-mongodb` ដំណើរការលើ Port `27018`
> - និង `cdc-debezium-connect` លើ Port `8083`។
> 
> សេវាកម្មទាំងអស់នេះស្ថិតនៅក្នុង Docker Network តែមួយគឺ `ite-net`។"

---

### 🎬 SCENE 3: ពិនិត្យស្ថានភាព Connectors (Check Connector Status)
* **សកម្មភាពលើអេក្រង់:** រត់ Script ពិនិត្យ Connector Status ក្នុង Terminal៖
  ```bash
  python deployment/cdc/debezium/pg_to_mongo_cdc.py --status
  ```
* **Script និយាយ:**
> "នៅពេលយើងពិនិត្យមើលស្ថានភាពរបស់ Connectors ទាំងពីរតាមរយៈ REST API៖
> - `pg-ecommerce-source`: មាន State ស្មើនឹង **RUNNING**
> - `mongo-sink-connector`: ក៏មាន State ស្មើនឹង **RUNNING** ដូចគ្នា។
> 
> នេះបញ្ជាក់ថា Debezium បានភ្ជាប់ទៅកាន់ PostgreSQL Replication Slot រួចរាល់ ហើយ MongoDB Sink ក៏បានត្រៀមខ្លួនរួចរាល់ក្នុងការរង់ចាំទទួល Events ពី Kafka Topics ផងដែរ។"

---

### 🎬 SCENE 4: Demo ជាក់ស្តែងលើ INSERT (Operation: INSERT)
* **សកម្មភាពលើអេក្រង់:** 
  1. បែងចែកអេក្រង់ជា ២៖ ឆ្វេងជា `cdc-postgres`, ស្តាំជា `cdc-mongodb (mongosh)`
  2. ខាងឆ្វេង (Postgres) រត់ពាក្យបញ្ជា INSERT:
     ```bash
     docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
     INSERT INTO users (name, email) VALUES ('Sophiram Demo', 'sophiram.demo@istad.co');
     "
     ```
  3. ខាងស្តាំ (MongoDB) រត់ Query មើលភ្លាមៗ៖
     ```bash
     docker exec -it cdc-mongodb mongosh -u mongod -p mongod --authenticationDatabase admin --eval "
     db.getSiblingDB('ecommerce_cdc').users.find({email: 'sophiram.demo@istad.co'}).pretty()
     "
     ```
* **Script និយាយ:**
> "ឥឡូវនេះខ្ញុំនឹងធ្វើការ Demo អំពី Operation ទីមួយគឺ **INSERT**៖
> ខ្ញុំបញ្ចូល Record ថ្មីឈ្មោះ `'Sophiram Demo'` ទៅក្នុង Table `users` នៃ PostgreSQL។
> គ្រាន់តែចុច Enter ភ្លាម... ពេលយើង Query មើលក្នុង MongoDB... អ្នកទាំងអស់គ្នាឃើញថា Document ត្រូវបាន Sync មកដល់ MongoDB ភ្លាមៗ (Near Real-Time)!
> 
> នៅក្នុង Document នេះយើងសង្កេតឃើញមាន Metadata សំខាន់ៗដែលផ្ញើមកជាមួយ៖
> - `__op: 'c'` មានន័យថា Create (INSERT)
> - `__deleted: 'false'`
> - និង `__source_table: 'users'`។"

---

### 🎬 SCENE 5: Demo ជាក់ស្តែងលើ UPDATE (Operation: UPDATE)
* **សកម្មភាពលើអេក្រង់:**
  1. ខាង Postgres រត់ UPDATE:
     ```bash
     docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
     UPDATE users SET name = 'Sophiram Successfully Updated' WHERE email = 'sophiram.demo@istad.co';
     "
     ```
  2. ខាង MongoDB រត់ Query បង្ហាញលទ្ធផល៖
     ```bash
     docker exec -it cdc-mongodb mongosh -u mongod -p mongod --authenticationDatabase admin --eval "
     db.getSiblingDB('ecommerce_cdc').users.find({email: 'sophiram.demo@istad.co'}).pretty()
     "
     ```
* **Script និយាយ:**
> "បន្ទាប់មកទៀត ខ្ញុំនឹងធ្វើតេស្តលើ **UPDATE** Operation៖
> ខ្ញុំធ្វើការកែប្រែឈ្មោះពី `'Sophiram Demo'` ទៅជា `'Sophiram Successfully Updated'`។
> នៅពេលយើងមកពិនិត្យមើលក្នុង MongoDB Collection `users` ម្តងទៀត៖
> - ឈ្មោះក្នុង MongoDB ត្រូវបានផ្លាស់ប្តូរភ្លាមៗ
> - ហើយតម្លៃ `__op` បានប្រែប្រួលទៅជា `'u'` ដែលតំណាងឱ្យ **UPDATE**!"

---

### 🎬 SCENE 6: Demo ជាក់ស្តែងលើ DELETE (Operation: DELETE)
* **សកម្មភាពលើអេក្រង់:**
  1. ខាង Postgres រត់ DELETE:
     ```bash
     docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
     DELETE FROM users WHERE email = 'sophiram.demo@istad.co';
     "
     ```
  2. ខាង MongoDB រត់ Query បង្ហាញ Document:
     ```bash
     docker exec -it cdc-mongodb mongosh -u mongod -p mongod --authenticationDatabase admin --eval "
     db.getSiblingDB('ecommerce_cdc').users.find({email: 'sophiram.demo@istad.co'}).pretty()
     "
     ```
* **Script និយាយ:**
> "ចុងក្រោយគឺ **DELETE** Operation៖
> ខ្ញុំធ្វើការលុប Record នេះចេញពី PostgreSQL។
> ដោយសារតែយើងបានកំណត់នៅក្នុង Sink Connector នូវ property `delete.handling.mode = rewrite` ដូច្នេះនៅពេលមានការលុបក្នុង Postgres វានឹងធ្វើការកត់ត្រាក្នុង MongoDB នូវ៖
> - `__deleted: 'true'`
> - និង `__op: 'd'` (Delete)។
> 
> នេះគឺជាយុទ្ធសាស្ត្រ Soft-Delete / Audit Trail ដ៏ល្អបំផុតក្នុងប្រព័ន្ធ Enterprise ដែលធានាថាយើងដឹងពីប្រវត្តិទិន្នន័យដែលបានលុប និងមិនបាត់បង់ Data ដោយអចេតនាឡើយ។"

---

### 🎬 SCENE 7: បង្ហាញ Kafka Web UI & សន្និដ្ឋាន (Kafka UI & Conclusion)
* **សកម្មភាពលើអេក្រង់:** បើកផ្ទាំង Browser `http://localhost:28080` បង្ហាញ Topics (`pgserver.public.users`) និង Messages ដែលទើបតែកើតឡើង។
* **Script និយាយ:**
> "ដើម្បីកាន់តែច្បាស់ យើងអាចចូលទៅកាន់ **Kafka UI** លើ Port `28080`៖
> យើងឃើញ Topic `pgserver.public.users` ផ្ទុកនូវរាល់ CDC Events ទាំងអស់ដែលមាន Partition, Offset និង Schema ត្រឹមត្រូវ។
> 
> ជាសរុបមក Pipeline CDC ពី **PostgreSQL ទៅកាន់ MongoDB** ត្រូវបានអនុវត្តដោយជោគជ័យ ១០០% ដោយចាប់យកបានរាល់ប្រតិបត្តិការ **INSERT, UPDATE, DELETE** ប្រកបដោយភាពត្រឹមត្រូវ និង Real-Time។ 
> សូមអរគុណលោកគ្រូ និងអ្នកទាំងអស់គ្នាសម្រាប់ការតាមដានទស្សនា!"

---

## 4. ការរៀបចំ Logo និងលក្ខខណ្ឌ Assignment

| Logo | ទីតាំង (Position) | ទំហំ (Scale) | កូអរដោនេ (Coordinates) |
|---|---|---|---|
| **ISTAD** | ខាងឆ្វេង (Left) | 10% | x = -1681, y = 958 |
| **MTPC** | ខាងស្តាំ (Right) | 22% | x = 1030, y = 958 |
| **CBRD** | ខាងស្តាំ (Right) | 11% | x = 1673, y = 958 |

> ⚠️ **Deadline:** 26-November-2026, 11:59 AM (យឺតយ៉ាវដក ២៥% នៃពិន្ទុសរុប)
