# 🧠 CDC Flow — ចាប់ពី Problem → Solution → Files → Start

---

## ❓ ហេតុអ្វីបានជាយើងត្រូវការ CDC?

**Problem ធម្មតា:**
> Application ប្រើ **PostgreSQL** ជា Main Database
> ប៉ុន្តែ Team ចង់ Query Data ជា Document ក្នុង **MongoDB** ដែរ
> (ដើម្បី Flexible Query, Analytics, etc.)

**Problem បើ Sync ដោយ Manual:**
```
❌ ដោយ Manual:
   - Developer ត្រូវ Code Sync Logic ដោយខ្លួនឯង
   - ប្រសិន Server ដួល Data Lost
   - Delay ច្រើន មិន Real-time
   - DELETE ពិបាក Track

✅ ដោយ CDC (Change Data Capture):
   - Auto Capture ការផ្លាស់ប្ដូរ ទាំងអស់ (INSERT/UPDATE/DELETE)
   - Real-time (ក្នុង 1-2 វិនាទី)
   - Zero Code ក្នុង Application
   - Fault Tolerant (Resume after crash)
```

---

## 🗺️ BIG PICTURE — ដំណើរការ ពេញ

```
╔══════════════════════════════════════════════════════════╗
║  STEP 1: Developer ធ្វើ SQL ក្នុង PostgreSQL              ║
║          INSERT / UPDATE / DELETE                        ║
╚══════════════════════════════════════════════════════════╝
                        │
                        │ PostgreSQL ចុះ Record ទៅ WAL Log
                        │ (Write-Ahead Log = "Diary" ររបស់ Postgres)
                        ▼
╔══════════════════════════════════════════════════════════╗
║  STEP 2: Debezium អាន WAL Log                            ║
║          ដូចជា "គ្រូ Inspector" អានកំណត់ហេតុ             ║
║          បំប្លែង WAL → JSON Event                        ║
╚══════════════════════════════════════════════════════════╝
                        │
                        │ Publish JSON Event ទៅ Kafka Topic
                        ▼
╔══════════════════════════════════════════════════════════╗
║  STEP 3: Kafka Store Event                               ║
║          ដូចជា "ប្រអប់ Mail" Hold Message               ║
║          Topic: pgserver.public.users                    ║
╚══════════════════════════════════════════════════════════╝
                        │
                        │ MongoDB Sink Connector Subscribe Topic
                        ▼
╔══════════════════════════════════════════════════════════╗
║  STEP 4: MongoDB Sink Connector                          ║
║          ដក Event ពី Kafka → Write ទៅ MongoDB            ║
║          Transform JSON Row → BSON Document              ║
╚══════════════════════════════════════════════════════════╝
                        │
                        ▼
╔══════════════════════════════════════════════════════════╗
║  STEP 5: MongoDB Collection Updated ✅                   ║
║          DB: ecommerce_cdc                               ║
║          Collections: users / products / orders          ║
╚══════════════════════════════════════════════════════════╝
```

---

## 📂 FILES — ហេតុអ្វីបង្កើត + គោលបំណង

> **Rule:** Service នីមួយៗ ត្រូវការ **docker-compose file** ១ ។
> Connector នីមួយៗ ត្រូវការ **JSON config file** ១ ។

```
deployment/cdc/
│
├── 📄 postgres/docker-compose.yml
│       ហេតុអ្វីបង្កើត: ត្រូវការ PostgreSQL Container
│       ដែលបើក WAL Logical Decoding
│
├── 📄 kafka/docker-compose.yml
│       ហេតុអ្វីបង្កើត: ត្រូវការ Message Queue
│       ដើម្បីផ្ទុក Events ជាបណ្ដោះអាសន្ន
│
├── 📄 mongodb/docker-compose.yaml
│       ហេតុអ្វីបង្កើត: ត្រូវការ Destination Database
│       ដែលទទួល Synced Documents
│
├── 📄 debezium/docker-compose.yml
│       ហេតុអ្វីបង្កើត: ត្រូវការ CDC Engine
│       ដែល Bridge ទិន្នន័យ Postgres → Kafka → MongoDB
│
├── 📄 debezium/pg-source-connector.json
│       ហេតុអ្វីបង្កើត: Config ប្រាប់ Debezium
│       ភ្ជាប់ Postgres ណា + Table ណាខ្លះ + Topic Prefix ណា
│
├── 📄 debezium/mongo-sink-connector.json
│       ហេតុអ្វីបង្កើត: Config ប្រាប់ MongoDB Connector
│       Subscribe Topic ណា + Write ទៅ DB/Collection ណា
│
└── 📄 debezium/pg_to_mongo_cdc.py
        ហេតុអ្វីបង្កើត: Python Script ជំនួស
        Manual HTTP calls → Automate Register + Monitor
```

---

## 🚀 START ORDER — ត្រូវ Start តាម លំដាប់ ១ → ២ → ៣ → ៤

> ⚠️ **សំខាន់!** ត្រូវ Start **PostgreSQL + Kafka + MongoDB មុន** Debezium
> ព្រោះ Debezium ត្រូវ Connect ទៅ Services ទាំង ៣ ពី Start ។

```
START ORDER:

  [1] PostgreSQL   ← Source Data (ត្រូវ Ready មុន)
  [2] Kafka        ← Message Queue (ត្រូវ Ready មុន)
  [3] MongoDB      ← Destination (ត្រូវ Ready មុន)
  [4] Debezium     ← Connect ទៅ ១,២,៣ (Start ចុងក្រោយ)
  [5] Register Connectors via REST API
  [6] Create Tables in PostgreSQL
  [7] Demo!
```

---

## 📋 ជំហានៗ ពិត — Command + ពន្យល់

---

### 🟦 STEP 1 — បង្កើត Docker Network

**ហេតុអ្វីត្រូវការ:**
> Containers ទាំងអស់ ត្រូវ "និយាយ" ជាមួយគ្នា ។
> Docker Network `ite-net` ជា "ខ្សែទូរស័ព្ទ" ដែល Containers Share ។
> បើ Container ស្ថិតក្នុង Network ដូចគ្នា → ប្រើ **Container Name** ជា Hostname ។

```bash
# Command:
docker network create ite-net

# ពន្យល់:
# បង្កើត Network ឈ្មោះ "ite-net"
# (ប្រសិនបើ Network នេះ Main project ធ្វើហើយ → Skip)

# Verify:
docker network ls | grep ite-net
```

**Output:**
```
ite-net   bridge   local
```

---

### 🟦 STEP 2 — Start PostgreSQL (Source DB)

**ហេតុអ្វីបង្កើត `../cdc/postgres/docker-compose.yml`:**
> PostgreSQL Default មិន Support CDC ទេ ។
> ត្រូវ Config `wal_level=logical` ដើម្បីបើក WAL Logical Decoding ។
> File នេះ Start PostgreSQL ជា Container ជាមួយ Config CDC-ready ។

```bash
# Command:
docker compose -f deployment/cdc/postgres/docker-compose.yml up -d

# ពន្យល់:
# -f   = specify file path
# up   = Start containers
# -d   = Detached mode (background)

# Verify:
docker ps --filter "name=cdc-postgres"
```

**Output:**
```
NAMES          STATUS           PORTS
cdc-postgres   Up (healthy)     0.0.0.0:5433->5432/tcp
```

**Key Config ក្នុង File:**
```yaml
command:
  - postgres
  - -c
  - wal_level=logical    # ← បើក WAL Logical Decoding
  - -c
  - max_replication_slots=10
  - -c
  - max_wal_senders=10
ports:
  - "5433:5432"          # ← Port 5433 ជៀសវាង Conflict
```

---

### 🟦 STEP 3 — Start Kafka (Message Queue)

**ហេតុអ្វីបង្កើត `../cdc/kafka/docker-compose.yml`:**
> Debezium ផ្ញើ CDC Events ទៅ Kafka ។
> MongoDB Connector ដក Events ពី Kafka ។
> Kafka ជា "Buffer" — ប្រសិន MongoDB Slow/Down Events ស្ថិតក្នុង Kafka ។
> 3 Brokers = High Availability ។

```bash
# Command:
docker compose -f deployment/cdc/kafka/docker-compose.yml up -d

# Verify:
docker ps --filter "name=cdc-kafka"
```

**Output:**
```
NAMES          STATUS    PORTS
cdc-kafka-1    Up        0.0.0.0:39092->9092/tcp
cdc-kafka-2    Up        0.0.0.0:39094->9094/tcp
cdc-kafka-3    Up        0.0.0.0:39096->9096/tcp
cdc-kafka-ui   Up        0.0.0.0:28080->8080/tcp
```

**🌐 Kafka UI:** http://localhost:28080

**Key Config ក្នុង File:**
```yaml
KAFKA_PROCESS_ROLES: 'broker,controller'  # KRaft (គ្មាន ZooKeeper)
CLUSTER_ID: 'cDcClUsTer-X86sw-cdc1'       # Cluster Unique ID
KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 3 # Copy ទៅ 3 Brokers
```

---

### 🟦 STEP 4 — Start MongoDB (Destination DB)

**ហេតុអ្វីបង្កើត `../cdc/mongodb/docker-compose.yaml`:**
> MongoDB ជា Destination ។ Synced Documents ទៅទីនេះ ។
> Port 27018 ជៀសវាង Conflict ជាមួយ Main MongoDB (27017) ។

```bash
# Command:
docker compose -f deployment/cdc/mongodb/docker-compose.yaml up -d

# Verify:
docker ps --filter "name=cdc-mongodb"
```

**Output:**
```
NAMES         STATUS    PORTS
cdc-mongodb   Up        0.0.0.0:27018->27017/tcp
```

**Key Config ក្នុង File:**
```yaml
ports:
  - "27018:27017"                    # ← Port ជៀសវាង Conflict
environment:
  - MONGO_INITDB_ROOT_USERNAME=mongod
  - MONGO_INITDB_ROOT_PASSWORD=mongod
```

---

### 🟦 STEP 5 — Start Debezium Connect (CDC Engine)

**ហេតុអ្វីបង្កើត `../cdc/debezium/docker-compose.yml`:**
> Debezium ជា Engine ចំបង ។
> File នេះ Start 2 Containers:
> 1. **Installer**: Download MongoDB Kafka Connector JAR ពី Maven (ម្ដង)
> 2. **Connect**: Load JAR → Ready ទទួល Connector Registrations

```bash
# Command:
docker compose -f deployment/cdc/debezium/docker-compose.yml up -d

# Wait ~30 seconds for Debezium to fully start
# Verify (healthy = ready):
docker ps --filter "name=cdc-debezium"
```

**Output:**
```
NAMES                          STATUS           PORTS
cdc-debezium-connect           Up (healthy)     0.0.0.0:8083->8083/tcp
cdc-debezium-mongodb-installer Exited (0)       ← JAR downloaded, done ✅
```

**Key Config ក្នុង File:**
```yaml
# Main Connect Container:
BOOTSTRAP_SERVERS: cdc-kafka-1:9090,cdc-kafka-2:9090,cdc-kafka-3:9090
CONNECT_PLUGIN_PATH: /kafka/connect,/kafka/connect/mongodb-connector
volumes:
  - cdc-debezium-plugins:/kafka/connect/mongodb-connector  # Shared JAR

# Installer Container (One-shot):
command: >
  sh -c "apk add --no-cache curl &&
  curl -sSL https://...mongo-kafka-connect-1.14.1-all.jar
  -o /output/mongo-kafka-connect-all.jar"
```

---

### 🟦 STEP 6 — Register Connectors (HTTP POST to Debezium)

> ⚠️ **Debezium ត្រូវ Healthy មុន** Register (Wait 30s បន្ទាប់ STEP 5)

**ហេតុអ្វីបង្កើត `pg-source-connector.json`:**
> Debezium Connect Engine ដំណើរការហើយ ប៉ុន្តែ **គ្មាន Task** ។
> ត្រូវ "Register" Connector = ប្រាប់ Debezium ឱ្យ Start Reading PostgreSQL WAL ។
> File JSON = Config: ភ្ជាប់ Postgres ណា + Table ណា + Topic Prefix ណា ។

```bash
# Register PostgreSQL Source Connector:
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8083/connectors `
  -ContentType "application/json" `
  -Body (Get-Content deployment/cdc/debezium/pg-source-connector.json -Raw)

# Key JSON Config:
# "connector.class" : PostgresConnector Plugin
# "database.hostname": "cdc-postgres"  ← Container Name (Docker DNS)
# "plugin.name"      : "pgoutput"      ← Built-in WAL Decoder
# "slot.name"        : "debezium_slot" ← Bookmark WAL Position
# "topic.prefix"     : "pgserver"      ← Topics: pgserver.public.TABLE
# "snapshot.mode"    : "initial"       ← Sync existing data first
```

**ហេតុអ្វីបង្កើត `mongo-sink-connector.json`:**
> Source Connector Publish Events ទៅ Kafka ហើយ ។
> ចំណែក **Sink Connector** Subscribe Topics → Write ទៅ MongoDB ។
> File JSON = Config: Topics ណា + MongoDB URI + Database/Collection ណា ។

```bash
# Register MongoDB Sink Connector:
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8083/connectors `
  -ContentType "application/json" `
  -Body (Get-Content deployment/cdc/debezium/mongo-sink-connector.json -Raw)

# Key JSON Config:
# "connector.class" : MongoSinkConnector (from JAR)
# "topics"          : pgserver.public.users,products,orders
# "connection.uri"  : mongodb://mongod:mongod@cdc-mongodb:27017
# "database"        : "ecommerce_cdc"
# "transforms"      : ExtractNewRecordState → Unwrap Debezium Envelope
# "delete.handling.mode": "rewrite" → Soft-Delete (Audit Trail)
```

**Verify Connectors RUNNING:**
```bash
Invoke-RestMethod http://localhost:8083/connectors/pg-ecommerce-source/status | ConvertTo-Json
Invoke-RestMethod http://localhost:8083/connectors/mongo-sink-connector/status | ConvertTo-Json
```

**Output:**
```json
{ "connector": { "state": "RUNNING" }, "tasks": [{ "state": "RUNNING" }] }
{ "connector": { "state": "RUNNING" }, "tasks": [{ "state": "RUNNING" }] }
```

---

### 🟦 STEP 7 — បង្កើត Tables ក្នុង PostgreSQL

**ហេតុអ្វីធ្វើ STEP នេះ ក្រោយ Register Connector:**
> Debezium ត្រូវ Monitor Tables ។
> `snapshot.mode: initial` → Snapshot Tables ស្រាប់ → ចាប់ Stream ។
> Tables ត្រូវការ **Primary Key** ដើម្បី Debezium Generate Kafka Message Key ។

```bash
# Command:
docker exec cdc-postgres psql -U admin -d ecommerce -c "
CREATE TABLE IF NOT EXISTS users (
    id         SERIAL PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    email      VARCHAR(100) NOT NULL,
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS products (
    id         SERIAL PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    price      DECIMAL(10,2) NOT NULL,
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS orders (
    id         SERIAL PRIMARY KEY,
    user_id    INT REFERENCES users(id),    -- FK → One-to-Many
    product_id INT REFERENCES products(id),
    quantity   INT NOT NULL,
    created_at TIMESTAMP DEFAULT NOW()
);"

# ហេតុអ្វី PRIMARY KEY ត្រូវការ?
# Debezium ប្រើ Primary Key ជា Kafka Message Key
# MongoDB Sink ប្រើ Message Key ជា MongoDB _id
# → ធានា Upsert ត្រឹមត្រូវ (Insert or Update by ID)
```

---

### 🟦 STEP 8 — Python Script (Optional Automation)

**ហេតុអ្វីបង្កើត `pg_to_mongo_cdc.py`:**
> Commands PowerShell/curl វែង ។
> Python Script Automate Register + Status Check + Live Event Monitor ។

```bash
# Install:
pip install requests confluent-kafka

# Register (ជំនួស PowerShell):
python deployment/cdc/debezium/pg_to_mongo_cdc.py --register

# Check Status:
python deployment/cdc/debezium/pg_to_mongo_cdc.py --status

# Watch Live Events ពី Kafka (Real-time):
python deployment/cdc/debezium/pg_to_mongo_cdc.py --consume
```

---

## 🔄 COMPLETE FLOW DIAGRAM

```
  你  Developer
      │
      │  SQL: INSERT INTO users VALUES (...)
      ▼
┌─────────────────────────────────────────┐
│  PostgreSQL (Port 5433)                  │
│  File: postgres/docker-compose.yml       │
│                                          │
│  WAL Log: "user inserted, id=1, ..."     │
│           wal_level=logical              │
└──────────────────┬──────────────────────┘
                   │ Logical Decoding (pgoutput)
                   │ Replication Slot: debezium_slot
                   ▼
┌─────────────────────────────────────────┐
│  Debezium Connect (Port 8083)            │
│  File: debezium/docker-compose.yml       │
│  Config: pg-source-connector.json        │
│                                          │
│  Read WAL → Build JSON Event:            │
│  {                                       │
│    "op": "c",                            │
│    "after": {"id":1, "name":"Sophiram"}, │
│    "source": {"table":"users"}           │
│  }                                       │
└──────────────────┬──────────────────────┘
                   │ Publish to Kafka Topic
                   ▼
┌─────────────────────────────────────────┐
│  Kafka Cluster 3 Brokers                 │
│  File: kafka/docker-compose.yml          │
│                                          │
│  Topic: pgserver.public.users            │
│  Message: JSON Event (stored safely)     │
│  UI: http://localhost:28080              │
└──────────────────┬──────────────────────┘
                   │ Subscribe + Consume
                   ▼
┌─────────────────────────────────────────┐
│  MongoDB Sink Connector                  │
│  Config: mongo-sink-connector.json       │
│                                          │
│  SMT: ExtractNewRecordState              │
│  Unwrap → {"id":1, "name":"Sophiram",   │
│            "__op":"c", "__deleted":"false"}│
│                                          │
│  Write to MongoDB                        │
└──────────────────┬──────────────────────┘
                   │
                   ▼
┌─────────────────────────────────────────┐
│  MongoDB (Port 27018)                    │
│  File: mongodb/docker-compose.yaml       │
│                                          │
│  DB: ecommerce_cdc                       │
│  Collection: users                       │
│  Document: {id:1, name:"Sophiram", ...}  │
└─────────────────────────────────────────┘
```

---

## ⚡ QUICK START — Start ទាំងអស់ ១ Command

```bash
# Start PostgreSQL
docker compose -f deployment/cdc/postgres/docker-compose.yml up -d

# Start Kafka
docker compose -f deployment/cdc/kafka/docker-compose.yml up -d

# Start MongoDB
docker compose -f deployment/cdc/mongodb/docker-compose.yaml up -d

# Start Debezium (Wait ~30s for healthy)
docker compose -f deployment/cdc/debezium/docker-compose.yml up -d

# Check all containers
docker ps --filter "name=cdc" --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"

# Register Connectors (after Debezium healthy)
Invoke-RestMethod -Method Post -Uri http://localhost:8083/connectors `
  -ContentType "application/json" `
  -Body (Get-Content deployment/cdc/debezium/pg-source-connector.json -Raw)

Invoke-RestMethod -Method Post -Uri http://localhost:8083/connectors `
  -ContentType "application/json" `
  -Body (Get-Content deployment/cdc/debezium/mongo-sink-connector.json -Raw)

# Create Tables
docker exec cdc-postgres psql -U admin -d ecommerce -c "
CREATE TABLE IF NOT EXISTS users (id SERIAL PRIMARY KEY, name VARCHAR(100), email VARCHAR(100), created_at TIMESTAMP DEFAULT NOW());
CREATE TABLE IF NOT EXISTS products (id SERIAL PRIMARY KEY, name VARCHAR(100), price DECIMAL(10,2), created_at TIMESTAMP DEFAULT NOW());
CREATE TABLE IF NOT EXISTS orders (id SERIAL PRIMARY KEY, user_id INT REFERENCES users(id), product_id INT REFERENCES products(id), quantity INT, created_at TIMESTAMP DEFAULT NOW());"
```

---

## 📌 Summary Table — File គ្រប់ File

| File | ហេតុអ្វីបង្កើត | Start Command |
|------|---------------|---------------|
| `../cdc/postgres/docker-compose.yml` | Source DB + WAL Logical | `docker compose up -d` |
| `../cdc/kafka/docker-compose.yml` | Message Queue 3 Brokers | `docker compose up -d` |
| `../cdc/mongodb/docker-compose.yaml` | Destination DB | `docker compose up -d` |
| `../cdc/debezium/docker-compose.yml` | CDC Engine + JAR Installer | `docker compose up -d` |
| `pg-source-connector.json` | Config: Postgres→Kafka | `Invoke-RestMethod POST` |
| `mongo-sink-connector.json` | Config: Kafka→MongoDB | `Invoke-RestMethod POST` |
| `pg_to_mongo_cdc.py` | Automate Register+Monitor | `python ... --register` |
