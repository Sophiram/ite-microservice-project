# 🎬 CDC Video Demo — ពន្យល់ File នីមួយៗ + Config នីមួយៗ
## PostgreSQL → MongoDB Change Data Capture (+10 pts)

> **អ្នកសិក្សា:** Sophiram | Group 5 (Cholona, Sengkim, Sophiram)
> **Assignment:** Implement Change Data Capture (CDC)

---

# 📐 Architecture Overview — និយាយនៅ Slide ទី 1

```
┌─────────────────────────────────────────────────────────────────┐
│                    CDC System Architecture                       │
│                                                                  │
│  [PostgreSQL:5433]                                               │
│       │  WAL (Write-Ahead Log) — wal_level=logical               │
│       ▼                                                          │
│  [Debezium Connect:8083]                                         │
│       │  pg-source-connector.json                                │
│       │  អានការផ្លាស់ប្ដូររបស់ Row ពី WAL                        │
│       ▼                                                          │
│  [Kafka Cluster 3 Brokers: 39092, 39094, 39096]                 │
│       │  Topics: pgserver.public.users                           │
│       │          pgserver.public.products                        │
│       │          pgserver.public.orders                          │
│       ▼                                                          │
│  [Debezium Connect:8083]                                         │
│       │  mongo-sink-connector.json                               │
│       │  ExtractNewRecordState SMT                               │
│       ▼                                                          │
│  [MongoDB:27018]                                                 │
│       Database: ecommerce_cdc                                    │
│       Collections: users | products | orders                     │
└─────────────────────────────────────────────────────────────────┘
```

**Script និយាយ:**
> "នៅក្នុង Project Assignment របស់ Group 5 យើងបានអនុវត្ត Change Data Capture
> ដែលជាបច្ចេកទេស Sync ទិន្នន័យពី PostgreSQL ទៅ MongoDB ដោយ Real-time
> តាមរយៈ Debezium Kafka Connect។
> Flow ទិន្នន័យចាប់ផ្ដើមពី PostgreSQL WAL Log
> ហើរតាម Debezium → Kafka → MongoDB Sink Connector
> ហើយទៅដល់ MongoDB Collection ។"

---

# 📄 FILE 1: `../cdc/postgres/docker-compose.yml`

## 🎯 គោលបំណង File នេះ
> File នេះប្រើសម្រាប់ **Start PostgreSQL Container** ដែលជា **Source Database**
> (ទិន្នន័យ Original នៅទីនេះ)។ អ្វីដែលពិសេសបំផុតគឺ
> File នេះបើកដំណើរការ **Logical Replication** ក្នុង PostgreSQL
> ដែលជាលក្ខខណ្ឌ **ជីវិតមរណៈ** ដើម្បីឱ្យ Debezium
> អាចអានការផ្លាស់ប្ដូររបស់ Data (INSERT/UPDATE/DELETE) ពី WAL Log បាន។

## 💻 Code + ពន្យល់ Config មួយៗ

```yaml
services:
  cdc-postgres:
    image: postgres:18.4
```
> **`image: postgres:18.4`**
> យើងប្រើ PostgreSQL version 18.4 ជា Official Docker Image ។
> Version នេះ Support `pgoutput` Logical Decoding Plugin ដែល Built-in
> (គ្មានដំឡើងបន្ថែម)។

```yaml
    container_name: cdc-postgres
```
> **`container_name: cdc-postgres`**
> ឈ្មោះ Container ។ Container ផ្សេងទៀត (Debezium)
> ត្រូវ Reference ទៅ Container នេះដោយឈ្មោះ `cdc-postgres`
> (Docker Internal DNS)។

```yaml
    environment:
      POSTGRES_DB: ecommerce
      POSTGRES_USER: admin
      POSTGRES_PASSWORD: admin123
```
> **Environment Variables:**
> - `POSTGRES_DB: ecommerce` → បង្កើត Database ឈ្មោះ `ecommerce` ដោយ Auto
> - `POSTGRES_USER: admin` → Username សម្រាប់ Login
> - `POSTGRES_PASSWORD: admin123` → Password (Debezium ប្រើ Credential នេះ)

```yaml
    ports:
      - "5433:5432"
```
> **`ports: "5433:5432"`**
> Map Port 5433 (Host) → 5432 (Container)។
> **ហេតុអ្វីប្រើ 5433?**
> ព្រោះ Main Deployment Project មាន PostgreSQL រត់នៅ Port 5432 ស្រាប់ហើយ
> ដូច្នេះយើង Map ទៅ 5433 ដើម្បីជៀសវាង Port Conflict។

```yaml
    command:
      - postgres
      - -c
      - wal_level=logical
      - -c
      - max_replication_slots=10
      - -c
      - max_wal_senders=10
```
> **⭐ KEY CONFIG — ព្រោះ Debezium ត្រូវការ ១០០%**
>
> **`wal_level=logical`** ← **ចំណុចសំខាន់បំផុត!**
> PostgreSQL ធម្មតា `wal_level=replica` ដែល Record តែ Binary Changes
> ប៉ុន្តែ Debezium ត្រូវការ `logical` ដែល Record ព័ត៌មានលម្អិត
> (Table Name, Column Names, Before/After Values) ដើម្បីបំប្លែងជា JSON Event។
>
> **`max_replication_slots=10`**
> PostgreSQL Reserve "Slot" ដើម្បី Track Position WAL ដែល Debezium អានដល់ហើយ
> (ដូច Bookmark ក្នុង Book)។ ត្រូវ Reserve ≥1 Slot ដើម្បី Debezium Connect។
>
> **`max_wal_senders=10`**
> Maximum Concurrent Connections ពី Replication Clients (Debezium)
> ទៅ PostgreSQL WAL Stream។

```yaml
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U admin -d ecommerce"]
      interval: 5s
      timeout: 5s
      retries: 10
```
> **`healthcheck`**
> Docker ពិនិត្យរៀងរាល់ 5 វិនាទីថា PostgreSQL Ready ដើម្បី Accept Connection
> (ប្រើ Command `pg_isready`)។ Container ផ្សេងដែល `depends_on: cdc-postgres`
> នឹង Wait រហូតដល់ Healthy ។

**Script និយាយ Video:**
> "File postgres/docker-compose.yml នេះ Start PostgreSQL Container ។
> Config ដែលសំខាន់បំផុតគឺ wal_level=logical
> ដែលបើក Logical Decoding ក្នុង PostgreSQL Engine ។
> បើគ្មាន Config នេះ Debezium ជ្រើសរើសមិនបាននូវ Row Changes ពី WAL Log ឡើយ ។
> Port 5433 ដើម្បីជៀសវាង Conflict ជាមួយ Main Postgres ។"

---

# 📄 FILE 2: `../cdc/kafka/docker-compose.yml`

## 🎯 គោលបំណង File នេះ
> File នេះ Start **Apache Kafka Cluster 3 Brokers** ដែលជា **Message Broker**
> (ស្ថានីយ Bus ទិន្នន័យ)។ Kafka ទទួលយក CDC Events ពី Debezium
> ហើយ Forward ទៅ MongoDB Sink Connector ។
> Kafka ធ្វើអោយ System **Resilient** — ទោះ MongoDB ដួល
> Events ស្ថិតក្នុង Kafka Topic រហូតដល់ Processed ។
> **KRaft Mode** = Kafka ដំណើរការគ្មាន ZooKeeper (Modern Architecture)។

## 💻 Code + ពន្យល់ Config មួយៗ

```yaml
  cdc-kafka-1:
    image: confluentinc/cp-kafka:latest
    container_name: cdc-kafka-1
    ports:
      - "39092:9092"
```
> **Broker 1** (cdc-kafka-1) on Port 39092
> Main Port ដើម្បី External Clients (Debezium, Consumers) Connect ។
> Port 39092 ជៀសវាង Conflict ជាមួយ Main Kafka (29092)។

```yaml
    environment:
      KAFKA_NODE_ID: 1
```
> **`KAFKA_NODE_ID: 1`**
> Unique ID ររបស់ Broker Node នេះក្នុង Cluster ។
> Broker 2 = `2`, Broker 3 = `3` ។

```yaml
      KAFKA_PROCESS_ROLES: 'broker,controller'
```
> **`KAFKA_PROCESS_ROLES: broker,controller`**
> **KRaft Mode** — Node នេះ ជា ទាំង Broker (Store/Serve Messages)
> **និង** Controller (Manage Cluster Metadata) ក្នុង Entity តែមួយ ។
> ធម្មតា (Zookeeper Mode) ត្រូវ ZooKeeper ម្ដង Kafka ម្ដងទៀត ។

```yaml
      KAFKA_CONTROLLER_QUORUM_VOTERS: '1@cdc-kafka-1:9091,2@cdc-kafka-2:9091,3@cdc-kafka-3:9091'
```
> **`KAFKA_CONTROLLER_QUORUM_VOTERS`**
> KRaft Leader Election — Brokers ទាំង 3 Vote ដើម្បីជ្រើស Controller Leader ។
> Format: `{nodeId}@{host}:{controllerPort}` ។
> Port 9091 = Internal Controller Communication (គ្មានប្រើ External) ។

```yaml
      CLUSTER_ID: 'cDcClUsTer-X86sw-cdc1'
```
> **`CLUSTER_ID`**
> Unique Identifier ររបស់ Kafka Cluster ។
> Brokers ទាំង 3 ត្រូវ Share CLUSTER_ID **ដូចគ្នា** ដើម្បី Form Cluster ។

```yaml
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 3
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 3
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 2
```
> **Replication Configs:**
> - `REPLICATION_FACTOR: 3` → Copy Topic Data ទៅ 3 Brokers (Fault Tolerance)
>   បើ Broker 1 ដួល Data នៅ Broker 2 & 3 ។
> - `MIN_ISR: 2` → Minimum 2 Brokers ត្រូវ Acknowledge ដើម្បី Write Success ។

```yaml
  cdc-kafka-ui:
    image: ghcr.io/kafbat/kafka-ui:latest
    ports:
      - "28080:8080"
    environment:
      KAFKA_CLUSTERS_0_NAME: cdc-cluster
      KAFKA_CLUSTERS_0_BOOTSTRAPSERVERS: cdc-kafka-1:9090,cdc-kafka-2:9090,cdc-kafka-3:9090
      KAFKA_CLUSTERS_0_KAFKACONNECT_0_NAME: debezium
      KAFKA_CLUSTERS_0_KAFKACONNECT_0_ADDRESS: http://cdc-debezium-connect:8083
```
> **`cdc-kafka-ui`** — Kafka Web UI
> - Port `28080` → Open Browser http://localhost:28080
> - `BOOTSTRAPSERVERS` → ភ្ជាប់ Kafka UI ទៅ 3 Brokers
> - `KAFKACONNECT_0_ADDRESS` → ផ្ដល់ View Debezium Connectors ពក្នុង Kafka UI ផ្ទាល់

**Script និយាយ Video:**
> "File kafka/docker-compose.yml Start Kafka Cluster 3 Brokers ។
> យើងប្រើ KRaft Mode ដែល Modern Architecture គ្មាន ZooKeeper ។
> Brokers ទាំង 3 Share CLUSTER_ID ដូចគ្នា ហើយ Vote គ្នា ដើម្បីជ្រើស Leader ។
> REPLICATION_FACTOR 3 ធានាថា Data Safe ទោះ Broker ណាមួយ ដួល ។
> Kafka UI Port 28080 ជា Web Dashboard ដើម្បីមើល Topics Messages Connectors ។"

---

# 📄 FILE 3: `../cdc/mongodb/docker-compose.yaml`

## 🎯 គោលបំណង File នេះ
> File នេះ Start **MongoDB Container** ជា **Destination Database**
> (ទិន្នន័យ Synced ទៅទីនេះ)។ MongoDB ទទួល Events ពី Kafka
> ហើយ Save ជា **BSON Document** ក្នុង Collections ។
> ការប្រើ MongoDB ជា Destination ផ្ដល់ Flexibility:
> Document Model ងាយស្រួល Query ជាង Relational Table
> ហើយ Scale Horizontally បាន ។

## 💻 Code + ពន្យល់ Config មួយៗ

```yaml
services:
  cdc-mongodb:
    image: mongodb/mongodb-community-server:latest
    container_name: cdc-mongodb
    ports:
      - "27018:27017"
```
> **`ports: "27018:27017"`**
> Map Port 27018 (Host) → 27017 (Container) ។
> **ហេតុអ្វីប្រើ 27018?**
> Main Deployment មាន MongoDB នៅ Port 27017 ស្រាប់ ។
> CDC MongoDB ចំហ Port 27018 ដើម្បីជៀសវាង Conflict ។

```yaml
    environment:
      - MONGO_INITDB_ROOT_USERNAME=mongod
      - MONGO_INITDB_ROOT_PASSWORD=mongod
```
> **Root Credentials:**
> `mongod/mongod` ជា Username/Password Admin ។
> MongoDB Sink Connector ប្រើ Credential នេះ Connect (URI: `mongod:mongod@cdc-mongodb:27017`) ។

```yaml
    volumes:
      - cdc-mongodb-vol:/data/db
```
> **`volumes`**
> Data MongoDB Save ក្នុង Named Volume `cdc-mongodb-vol` ។
> ទោះ Restart Container ទិន្នន័យ **ស្ថិតនៅ** ។

**Script និយាយ Video:**
> "File mongodb/docker-compose.yaml Start MongoDB Container ជា Destination ។
> Port 27018 ដើម្បីជៀសវាង Conflict ។
> Credential mongod/mongod ប្រើ ដោយ MongoDB Sink Connector ។
> ទិន្នន័យ Synced Save ក្នុង Database ecommerce_cdc
> ដែល Auto-Created ដោយ Connector ។"

---

# 📄 FILE 4: `../cdc/debezium/docker-compose.yml`

## 🎯 គោលបំណង File នេះ
> File នេះ Start **Debezium Kafka Connect Engine** — ជា **Core** ររបស់ CDC System ទាំងអស់ ។
> Debezium Connect ជា Java Process ដែល Run Connectors (Plugins)
> ដើម្បី Bridge ទិន្នន័យ ។ File នេះ Start **2 Containers:**
> 1. **`cdc-debezium-connect`** = Connector Engine (ចំបង)
> 2. **`cdc-debezium-mongodb-installer`** = One-Shot Container
>    Download MongoDB Kafka Connector JAR ពី Maven (ម្ដង)

## 💻 Code + ពន្យល់ Config មួយៗ

### Container 1: cdc-debezium-connect

```yaml
  cdc-debezium-connect:
    image: debezium/connect:3.0.0.Final
```
> **`image: debezium/connect:3.0.0.Final`**
> Official Debezium Connect Image version 3.0.0.Final ។
> Version `3.0.0.Final` ជា Stable Release (ដំបូង Trial ប្រើ `3.0` Error ។
> ត្រូវប្រើ Tag ពេញ `3.0.0.Final`) ។

```yaml
    ports:
      - "8083:8083"
```
> **Port 8083** = Debezium REST API
> ប្រើ Register/Delete/Check Connectors តាម HTTP:
> `GET http://localhost:8083/connectors` → List Connectors ទាំងអស់

```yaml
    environment:
      BOOTSTRAP_SERVERS: cdc-kafka-1:9090,cdc-kafka-2:9090,cdc-kafka-3:9090
```
> **`BOOTSTRAP_SERVERS`**
> Debezium Connect ភ្ជាប់ Kafka ដើម្បី Publish/Consume Messages ។
> ប្រើ Port 9090 (Internal PLAINTEXT listener) ព្រោះ Containers ទាំងអស់
> ស្ថិតក្នុង Docker Network `ite-net` តែមួយ ។

```yaml
      GROUP_ID: cdc-debezium-group
```
> **`GROUP_ID`**
> Kafka Consumer Group ID ររបស់ Debezium Connect Cluster ។
> ប្រើ Coordinate Offset Commits (Track position ដែល Process ដល់) ។

```yaml
      CONFIG_STORAGE_TOPIC: cdc_connect_configs
      OFFSET_STORAGE_TOPIC: cdc_connect_offsets
      STATUS_STORAGE_TOPIC: cdc_connect_statuses
```
> **Internal Storage Topics (ក្នុង Kafka):**
> - `CONFIG_STORAGE_TOPIC` → Store Connector Configurations
> - `OFFSET_STORAGE_TOPIC` → **ចំណុចសំខាន់!** Store WAL Position
>   ដែល Debezium Process ដល់ ។ ប្រសិន Restart Debezium
>   វា Continue ពី Position ចុងក្រោយ (Exactly-Once) ។
> - `STATUS_STORAGE_TOPIC` → Store Connector State (RUNNING/PAUSED/FAILED)

```yaml
      CONFIG_STORAGE_REPLICATION_FACTOR: 1
      OFFSET_STORAGE_REPLICATION_FACTOR: 1
      STATUS_STORAGE_REPLICATION_FACTOR: 1
```
> **Replication Factor 1**
> ក្នុង Production ប្រើ 3 ។ ក្នុង Dev/Demo ប្រើ 1 (Simple) ។

```yaml
      CONNECT_PLUGIN_PATH: /kafka/connect,/kafka/connect/mongodb-connector
```
> **`CONNECT_PLUGIN_PATH`**
> Directories ដែល Debezium ស្វែងរក Connector Plugins ។
> Path ទី 2 `/kafka/connect/mongodb-connector` = ទីតាំង MongoDB JAR
> ដែល Download ដោយ Installer Container ។

```yaml
    volumes:
      - cdc-debezium-plugins:/kafka/connect/mongodb-connector
```
> **Shared Volume `cdc-debezium-plugins`**
> Installer Container Download JAR ទៅ Volume នេះ ។
> Debezium Connect Mount Volume ដូចគ្នា ហើយ Load JAR ពី Path នោះ ។
> **Flow:** Alpine Download JAR → Volume → Debezium Loads JAR ✅

```yaml
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8083/connectors"]
      interval: 10s
      timeout: 5s
      retries: 10
```
> **`healthcheck`**
> Docker ពិនិត្យ REST API `/connectors` ។
> ប្រសិន Response OK (HTTP 200) → Container Healthy ✅
> Kafka UI `depends_on` Healthcheck នេះ ។

---

### Container 2: cdc-debezium-mongodb-installer

```yaml
  cdc-debezium-mongodb-installer:
    image: alpine:latest
    volumes:
      - cdc-debezium-plugins:/output
    command: >
      sh -c "apk add --no-cache curl &&
      curl -sSL https://repo1.maven.org/.../mongo-kafka-connect-1.14.1-all.jar
      -o /output/mongo-kafka-connect-all.jar &&
      echo 'MongoDB connector downloaded successfully.'"
```
> **One-Shot Container (Exited after done)**
> - `image: alpine:latest` = Lightweight Linux (ប្រើ ការ Download JAR ប៉ុណ្ណោះ)
> - `apk add --no-cache curl` = ដំឡើង curl ក្នុង Alpine
> - `curl -sSL ... -o /output/...jar` = Download MongoDB Kafka Connect JAR
>   ពី Maven Central Repository (20MB)
> - `-sSL` = Silent (-s), Show Error (-S), Follow Redirect (-L)
> - Container Exits (0) បន្ទាប់ Download ជោគជ័យ
> - **ហេតុអ្វីប្រើ Alpine?**
>   Image ដំបូង Trial ប្រើ `curlimages/curl:latest` → Failed Pull ។
>   Alpine + `apk add curl` → ✅ Works

**Script និយាយ Video:**
> "File debezium/docker-compose.yml Start 2 Containers ។
> Container ទី 1 cdc-debezium-connect ជា Core Engine ។
> BOOTSTRAP_SERVERS ភ្ជាប់ Kafka ។
> OFFSET_STORAGE_TOPIC រក្សា WAL Position ដែល Processed
> ដូច្នេះ Restart Container ក៏ Continue ពី Point ចុងក្រោយ ។
> CONNECT_PLUGIN_PATH ប្រាប់ Debezium ឱ្យ Load MongoDB Connector JAR ។
> Container ទី 2 cdc-debezium-mongodb-installer ចាប់ Alpine
> ហើយ Download MongoDB Kafka Connect JAR ពី Maven
> Save ទៅ Shared Volume ហើយ Exit ។"

---

# 📄 FILE 5: `../cdc/debezium/pg-source-connector.json`

## 🎯 គោលបំណង File នេះ
> File JSON នេះជា **Configuration ររបស់ PostgreSQL Source Connector** ។
> យើង Submit File នេះ ទៅ Debezium REST API (HTTP POST)
> ដើម្បី Register Connector ។
> Connector នេះ **អាន WAL ពី PostgreSQL**
> ហើយ **Publish Events ទៅ Kafka Topics** ។
> Format Topic = `{prefix}.{schema}.{table}`
> ឧទាហរណ៍ `pgserver.public.users` ។

## 💻 Code + ពន្យល់ Config មួយៗ

```json
{
  "name": "pg-ecommerce-source",
```
> **`name`**
> ឈ្មោះ Connector (Unique ក្នុង Debezium) ។
> ប្រើ Reference ពេល Check Status: `GET /connectors/pg-ecommerce-source/status`

```json
  "config": {
    "connector.class": "io.debezium.connector.postgresql.PostgresConnector",
```
> **`connector.class`**
> Java Class ររបស់ Debezium PostgreSQL Connector Plugin ។
> Debezium Load Class នេះ ដើម្បី Handle PostgreSQL Logical Replication ។

```json
    "tasks.max": "1",
```
> **`tasks.max: 1`**
> Maximum Parallel Tasks ។ PostgreSQL Logical Replication
> ប្រើ Single Thread (1 Replication Slot) ដូច្នេះ Max = 1 ។

```json
    "database.hostname": "cdc-postgres",
    "database.port": "5432",
    "database.user": "admin",
    "database.password": "admin123",
    "database.dbname": "ecommerce",
```
> **Database Connection:**
> - `database.hostname: cdc-postgres` → Container Name (Docker DNS ​Resolve ដោយ Auto)
> - `database.port: 5432` → Internal Port (ក្នុង Docker Network)
>   **Note:** ប្រើ 5432 (Internal) មិនមែន 5433 (External Host Port)
> - Credentials `admin/admin123` = ត្រូវ Match PostgreSQL environment vars

```json
    "topic.prefix": "pgserver",
```
> **`topic.prefix: pgserver`**
> Prefix ររបស់ Kafka Topic Names ។
> Format: `{prefix}.{schema}.{table}`
> → `pgserver.public.users`, `pgserver.public.products`, `pgserver.public.orders`

```json
    "plugin.name": "pgoutput",
```
> **`plugin.name: pgoutput`**
> Logical Decoding Plugin ដែល Debezium ប្រើ ។
> `pgoutput` = **Built-in ក្នុង PostgreSQL ≥10** (គ្មានដំឡើង Extension បន្ថែម) ។
> Alternative: `decoderbufs` ឬ `wal2json` ដែលត្រូវ Install Separately ។

```json
    "slot.name": "debezium_slot",
```
> **`slot.name: debezium_slot`**
> PostgreSQL Replication Slot Name ។
> PostgreSQL Create Slot ររបស់ Debezium ដូច "Bookmark"
> ដើម្បី Track Position WAL ដែល Debezium Consumed ហើយ ។
> **ប្រសិន Debezium Restart** → Continue ពី Bookmark (Slot Position) ។
> **ហ្គានប្រយ័ត្ន:** Slot បន្តរក WAL Files ទោះ Debezium Down →
> PostgreSQL Disk Full ប្រសិន Debezium Down យូរ ។

```json
    "publication.name": "debezium_publication",
```
> **`publication.name: debezium_publication`**
> PostgreSQL Publication = ការ Define Tables ណាខ្លះដែល Replicate ។
> Debezium Auto-Create Publication `debezium_publication` covering ​Tables ដែល Include ។

```json
    "table.include.list": "public.*",
```
> **`table.include.list: public.*`**
> Capture **ទាំង Tables** ក្នុង Schema `public` ។
> Format: `schema.table` ។
> ឧទាហរណ៍: `public.users,public.orders` ដើម្បី Specific Tables ។

```json
    "heartbeat.interval.ms": "10000",
```
> **`heartbeat.interval.ms: 10000`**
> Debezium ផ្ញើ Heartbeat Event រៀងរាល់ 10 វិនាទី ។
> ហេតុអ្វី? ប្រសិន Tables ស្ងាត់ (គ្មាន Change) Replication Slot
> មិន Advance → WAL Accumulate ។ Heartbeat Force Advance Slot ។

```json
    "snapshot.mode": "initial"
```
> **`snapshot.mode: initial`**
> ពេល Connector Register ជា លើកដំបូង:
> → Snapshot Tables ស្រាប់ (ទិន្នន័យ Existing) → Publish ទៅ Kafka
> → បន្ទាប់មក Streaming Mode (Real-time Changes)
>
> Options: `never` (Skip snapshot), `always` (Snapshot every restart)

**Script និយាយ Video:**
> "File pg-source-connector.json ជា Configuration ររបស់ Debezium PostgreSQL Connector ។
> connector.class ប្រាប់ Debezium ប្រើ PostgreSQL Connector Plugin ។
> database.hostname ប្រើ Container Name cdc-postgres ដែល Docker Resolve ដោយ Auto ។
> plugin.name pgoutput ជា Built-in Plugin ក្នុង PostgreSQL ។
> slot.name debezium_slot ជា Bookmark Track Position WAL ។
> snapshot.mode initial ធ្វើ Sync Data Existing ជា លើកដំបូង
> ហើយ Stream Real-time Changes ក្រោយមក ។"

---

# 📄 FILE 6: `../cdc/debezium/mongo-sink-connector.json`

## 🎯 គោលបំណង File នេះ
> File JSON នេះជា **Configuration ររបស់ MongoDB Sink Connector** ។
> Connector នេះ **Subscribe Kafka Topics** ហើយ **Write Events ទៅ MongoDB** ។
> ប្រើ **SMT (Single Message Transform) ExtractNewRecordState**
> ដើម្បី Unwrap Debezium Envelope (Complex Format)
> យកតែ Row Data ដែល Clean ។
> `delete.handling.mode: rewrite` = Soft-Delete
> (DELETE ក្លាយជា `__deleted: "true"`) ។

## 💻 Code + ពន្យល់ Config មួយៗ

```json
{
  "name": "mongo-sink-connector",
  "config": {
    "connector.class": "com.mongodb.kafka.connect.MongoSinkConnector",
```
> **`connector.class`**
> MongoDB Kafka Connect Official Driver (JAR ដែល Download ដោយ Installer) ។
> Class រក JAR ក្នុង `/kafka/connect/mongodb-connector/mongo-kafka-connect-all.jar` ។

```json
    "topics": "pgserver.public.users,pgserver.public.orders,pgserver.public.products",
```
> **`topics`**
> Kafka Topics ដែល Connector Subscribe (Listen) ។
> ត្រូវ Match Topics ដែល Source Connector Publish ។

```json
    "connection.uri": "mongodb://mongod:mongod@cdc-mongodb:27017/?authSource=admin",
```
> **`connection.uri`**
> MongoDB Connection String ។
> Format: `mongodb://user:password@host:port/?authSource=adminDB`
> - `cdc-mongodb` = Container Name (Internal DNS)
> - `27017` = Internal Port (ក្នុង Docker Network)
> - `authSource=admin` = Authenticate ប្រឆាំង `admin` Database

```json
    "database": "ecommerce_cdc",
```
> **`database: ecommerce_cdc`**
> MongoDB Database Name ។ Auto-Created ប្រសិន មិនទាន់មាន ។

```json
    "mongo.errors.tolerance": "all",
    "mongo.errors.log.enable": "true",
```
> **Error Tolerance:**
> ប្រសិន Document ណាមួយ Write Fail (ឧ. Validation Error)
> Connector **Continue** (មិន Stop) ហើយ Log Error ។
> ក្នុង Production ជា Common Practice ។

```json
    "transforms": "unwrap",
    "transforms.unwrap.type": "io.debezium.transforms.ExtractNewRecordState",
```
> **⭐ SMT — ExtractNewRecordState**
> Debezium Kafka Message Format (Envelope) មាន Complex Structure:
> ```json
> { "before": {...}, "after": {...}, "source": {...}, "op": "c", "ts_ms": ... }
> ```
> SMT `ExtractNewRecordState` ស្រង់ `after` Value ចេញ
> ហើយ Flatten ជា Flat Document:
> ```json
> { "id": 1, "name": "Sophiram", "__op": "c", "__deleted": "false" }
> ```

```json
    "transforms.unwrap.drop.tombstones": "false",
```
> **`drop.tombstones: false`**
> Tombstone = Kafka Message ដែល Value = NULL (Signal DELETE) ។
> `false` = Keep Tombstone Messages (ចាំបាច់ ដើម្បី Handle DELETE) ។

```json
    "transforms.unwrap.delete.handling.mode": "rewrite",
```
> **⭐ `delete.handling.mode: rewrite`**
> Options:
> - `drop` = DELETE Events → Drop (MongoDB Document ត្រូវ Hard-Delete)
> - `rewrite` = DELETE Events → Rewrite Document ជា `{..., __deleted: "true"}`
>   (**Soft-Delete + Audit Trail**) → Document **ស្ថិតក្នុង MongoDB** ដោយ Flag ។
>
> **ហេតុអ្វីប្រើ rewrite?**
> Audit Trail — ដឹងថាមាន Record ណាត្រូវវ Delete នៅពេលណា ។

```json
    "transforms.unwrap.add.fields": "op,ts_ms,source.table",
```
> **`add.fields`**
> បន្ថែម Metadata Fields ទៅ MongoDB Document:
> - `op` → Operation Type: `c`=INSERT, `u`=UPDATE, `d`=DELETE, `r`=SNAPSHOT
>   → Save ជា `__op` Field
> - `ts_ms` → Timestamp Event (Milliseconds) → `__ts_ms`
> - `source.table` → Table Name ប្រភព → `__source_table`

```json
    "document.id.strategy": "com.mongodb.kafka.connect.sink.processor.id.strategy.FullKeyStrategy",
    "writemodel.strategy": "com.mongodb.kafka.connect.sink.writemodel.strategy.ReplaceOneBusinessKeyStrategy",
```
> **ID & Write Strategy:**
> - `FullKeyStrategy` = ប្រើ Kafka Message Key (PostgreSQL Primary Key) ជា MongoDB `_id`
> - `ReplaceOneBusinessKeyStrategy` = **Upsert**: ប្រសិន Document ជាមួយ `_id` ដូចមានស្រាប់
>   → Replace (UPDATE) ។ ប្រសិន គ្មាន → Insert ។
>   ធានា **Idempotency** (Process Message ច្រើន​ដង លទ្ធផល ដូចគ្នា) ។

```json
    "topic.override.pgserver.public.users.collection": "users",
    "topic.override.pgserver.public.orders.collection": "orders",
    "topic.override.pgserver.public.products.collection": "products"
```
> **`topic.override.*.collection`**
> Map Topic Name → MongoDB Collection Name:
> `pgserver.public.users` → Collection `users`
> `pgserver.public.orders` → Collection `orders`
> `pgserver.public.products` → Collection `products`

**Script និយាយ Video:**
> "File mongo-sink-connector.json ជា Config MongoDB Sink ។
> topics ប្រាប់ Connector Subscribe Kafka Topics ណាខ្លះ ។
> SMT ExtractNewRecordState Unwrap Debezium Complex Envelope
> យក Row Data ដែល Clean ។
> delete.handling.mode rewrite បំប្លែង DELETE Event ជា Document
> ដែលមាន __deleted true — Soft-Delete Audit Trail ។
> ReplaceOneBusinessKeyStrategy ធ្វើ Upsert ដោយ Primary Key
> ធានា Idempotency ។"

---

# 📄 FILE 7: `../cdc/debezium/pg_to_mongo_cdc.py`

## 🎯 គោលបំណង File នេះ
> Python Script ជំនួស Manual PowerShell/curl Commands ។
> ប្រើ Library `requests` ទំនាក់ទំនង Debezium REST API
> និង `confluent-kafka` Subscribe Kafka Topics ។
> Functions 3 ចំបង:
> 1. **`--register`** Register Source + Sink Connectors
> 2. **`--status`** ពិនិត្យ State Connectors
> 3. **`--consume`** Watch Live CDC Events ពី Kafka (Real-time Log)

## 💻 Code + ពន្យល់ Function មួយៗ

```python
KAFKA_CONNECT_URL = "http://localhost:8083"
KAFKA_BOOTSTRAP   = "localhost:39092"
TOPICS = [
    "pgserver.public.users",
    "pgserver.public.orders",
    "pgserver.public.products",
]
```
> **Configuration Constants:**
> - `KAFKA_CONNECT_URL` = Debezium REST API Endpoint
> - `KAFKA_BOOTSTRAP` = External Kafka Port (Host Machine)
> - `TOPICS` = Topics ដើម្បី Consume

```python
def register_connector(payload: dict) -> None:
    existing = requests.get(f"{url}/{name}").status_code
    if existing == 200:
        resp = requests.put(f"{url}/{name}/config", ...)   # UPDATE
    else:
        resp = requests.post(url, ...)                     # CREATE
```
> **`register_connector()`**
> Smart Register: ពិនិត្យ Connector មានស្រាប់ ឬ អត់?
> - **HTTP 200** = មានស្រាប់ → `PUT /config` (Update)
> - **HTTP 404** = មិនមាន → `POST /connectors` (Create)
> → ជៀសវាង Error "Connector already exists"

```python
def check_connector_status(name: str) -> None:
    status = resp.json()
    print(f"  Connector : {status['connector']['state']}")
    for task in status.get("tasks", []):
        print(f"  Task {task['id']} : {task['state']}")
        if task.get("trace"):
            print(f"  Trace : {task['trace'][:400]}")  # Error Detail
```
> **`check_connector_status()`**
> `GET /connectors/{name}/status` → Print State ។
> ប្រសិន Task FAILED → Print Error Trace (400 chars) ។

```python
def consume_events(limit: int = 50) -> None:
    op_map = {"c": "INSERT", "u": "UPDATE", "d": "DELETE", "r": "SNAPSHOT"}
    consumer = Consumer(conf)
    consumer.subscribe(TOPICS)
    while count < limit:
        msg = consumer.poll(timeout=5.0)
        payload = value.get("payload", value)
        op = payload.get("op", "?")
        print(f"  [{op_map.get(op)}] table={table}")
        print(f"             after → {json.dumps(after)}")
```
> **`consume_events()`**
> Real-time Consumer — Print Event ទุk Op Type ។
> `op_map` Map Single Char → Human-Readable Label ។
> `consumer.poll(timeout=5.0)` = Wait 5s ដើម្បី Message ។

### ▶️ Commands:
```bash
pip install requests confluent-kafka

python debezium/pg_to_mongo_cdc.py --register
python debezium/pg_to_mongo_cdc.py --status
python debezium/pg_to_mongo_cdc.py --consume --limit 20
```

**Script និយាយ Video:**
> "File pg_to_mongo_cdc.py ជា Python Automation Script ។
> Function register_connector Smart Check Exist ហើយ Create ឬ Update ។
> Function check_connector_status ពិនិត្យ State ហើយ Print Error Trace ប្រសិន FAILED ។
> Function consume_events ជា Real-time Consumer
> Print Event Type INSERT UPDATE DELETE ពី Kafka Topics ។"

---

# 🎬 Video Demo Script — ពន្យល់ Slide មួយៗ

## Slide 1: Title
> "សួស្ដី! ខ្ញុំឈ្មោះ Sophiram ពី Group 5 ។
> Assignment របស់ខ្ញុំគឺ Change Data Capture
> ដែលជាបច្ចេកទេស Sync ទិន្នន័យ Real-time
> ពី PostgreSQL ទៅ MongoDB ។"

## Slide 2: Architecture Diagram
> "System Flow ចាប់ផ្ដើមពី PostgreSQL WAL Log
> → Debezium Read WAL → Publish ទៅ Kafka Topics
> → MongoDB Sink Subscribe Topics → Write ទៅ MongoDB ។
> Flow នេះ Real-time — Insert ក្នុង Postgres ១ វិនាទី
> MongoDB Reflect ជា Document ។"

## Slide 3: Show docker ps (containers)
> "Container ទាំង 7 Up Running:
> cdc-postgres, cdc-kafka 1 2 3, cdc-kafka-ui, cdc-mongodb, cdc-debezium-connect ។"

## Slide 4: Show Connector Status
```powershell
Invoke-RestMethod http://localhost:8083/connectors/pg-ecommerce-source/status | ConvertTo-Json
Invoke-RestMethod http://localhost:8083/connectors/mongo-sink-connector/status | ConvertTo-Json
```
> "Source Connector RUNNING ។ Sink Connector RUNNING ។ System Ready ។"

## Slide 5: Test INSERT
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
INSERT INTO users (name, email) VALUES ('Sophiram', 'sophiram@example.com');"

docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').users.find().pretty()"
```
> "Insert Row ទៅ PostgreSQL ។ MongoDB Reflect __op c (INSERT) ។"

## Slide 6: Test UPDATE
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
UPDATE users SET name='Sophiram Updated' WHERE id=1;"

docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').users.find({id:1}).pretty()"
```
> "Update PostgreSQL ។ MongoDB Reflect __op u (UPDATE) ។"

## Slide 7: Test One-to-Many
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
INSERT INTO products (name, price) VALUES ('Laptop', 999.99), ('Mouse', 29.99);
INSERT INTO orders (user_id, product_id, quantity) VALUES (1, 1, 2), (1, 2, 5);"

docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').orders.find({user_id:1}).pretty()"
```
> "One-to-Many: User 1 Order 2 Products ។ MongoDB orders Collection
> មាន 2 Documents ក្នុង user_id 1 ។"

## Slide 8: Test DELETE (Soft-Delete)
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
DELETE FROM orders WHERE id=1;"

docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').orders.find().pretty()"
```
> "DELETE ក្នុង PostgreSQL ។ MongoDB __op d __deleted true ។
> Record ស្ថិតក្នុង MongoDB ជា Soft-Delete Audit Trail ។"

## Slide 9: Data Consistency
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "
SELECT COUNT(*) FROM users;"

docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').users.countDocuments({'__deleted':'false'})"
```
> "PostgreSQL Count = MongoDB Active Count ។ Data Consistent ✅ ។"

## Slide 10: Kafka UI
> "http://localhost:28080 — បង្ហាញ Topics Messages Connectors
> ក្នុង Real-time Dashboard ។"
