# 📋 CDC Assignment Guideline — Sophiram (Group 5)

> **Assignment:** Implement Change Data Capture (CDC)
> **Member:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)
> **Deadline:** November 26, 2026 at 11:59 AM *(late = 25% penalty)*

---

## Assigned Tasks

| Task | Points |
|---|---|
| PostgreSQL → MongoDB | +10 pts |
| PostgreSQL → Data Lakehouse (Databricks Community) | +20 pts |

---

## Task 1: PostgreSQL → MongoDB (+10 pts)

### Architecture

```
┌──────────────┐   WAL Log    ┌──────────────────────┐  Kafka Topic  ┌─────────────────────┐  Sink  ┌────────────┐
│ cdc-postgres │ ───────────► │ cdc-debezium-connect │ ────────────► │ cdc-kafka-1/2/3     │ ──────► │ cdc-mongodb│
│  :5433       │              │       :8083           │              │ 39092/39094/39096   │        │   :27018   │
│  ecommerce   │              │  Kafka Connect        │              │ KRaft 3-broker      │        │ ecommerce  │
└──────────────┘              └──────────────────────┘              └─────────────────────┘        │ _cdc       │
                                                                                                    └────────────┘
```

---

## 🔄 CDC Flow — ដំណើរការពេញលេញ

---

## 🟢 PHASE 1 — Infrastructure Startup

### Step 1.1 — បង្កើត Docker Network

```bash
docker network create ite-net
```

```
ite-net (bridge network)
  └── containers ទាំងអស់ share network នេះ → ឃើញគ្នាដោយ container name
```

---

### Step 1.2 — Start CDC PostgreSQL

```bash
cd deployment/cdc/postgres
docker compose up -d
```

ដំណើរការខាងក្នុង:
```
docker start cdc-postgres
    │
    ├── Load postgresql.conf
    │       wal_level = logical          ← enable WAL logical decoding
    │       max_replication_slots = 10   ← reserve slots for Debezium
    │       max_wal_senders = 10
    │
    ├── Start PostgreSQL engine on port 5432 (external: 5433)
    │
    └── Healthcheck: pg_isready -U admin -d ecommerce ✅
```

Verify:
```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce -c "SHOW wal_level;"
#  wal_level
# -----------
#  logical       ← ត្រូវ
```

---

### Step 1.3 — Start CDC Kafka (3 brokers)

```bash
cd deployment/cdc/kafka
docker compose up -d
```

ដំណើរការខាងក្នុង:
```
cdc-kafka-1 (broker+controller, external port 39092)
cdc-kafka-2 (broker+controller, external port 39094)  ← KRaft mode (គ្មាន Zookeeper)
cdc-kafka-3 (broker+controller, external port 39096)
    │
    ├── CLUSTER_ID: 'cDcClUsTer-X86sw-cdc1'  ← ខុសពី main kafka cluster
    ├── Controller election via KRaft protocol
    ├── Brokers communicate: cdc-kafka-N:9090 (internal PLAINTEXT)
    └── External access: localhost:39092/39094/39096
```

CDC Kafka UI → http://localhost:28080

---

### Step 1.4 — Start CDC MongoDB

```bash
cd deployment/cdc/mongodb
docker compose up -d
```

ដំណើរការខាងក្នុង:
```
cdc-mongodb container (internal 27017, external 27018)
    │
    ├── MONGO_INITDB_ROOT_USERNAME = mongod
    ├── MONGO_INITDB_ROOT_PASSWORD = mongod
    ├── Create admin database + root user
    └── Ready to accept connections
```

Verify:
```bash
docker exec -it cdc-mongodb mongosh -u mongod -p mongod --authenticationDatabase admin
```

---

### Step 1.5 — Start Debezium Kafka Connect

```bash
cd deployment/cdc/debezium
docker compose up -d
```

ដំណើរការខាងក្នុង (2 containers):
```
① cdc-debezium-mongodb-installer  (run once → exit)
    │
    └── curl download mongo-kafka-connect-1.14.1-all.jar
            → save to shared volume: cdc-debezium-plugins

② cdc-debezium-connect  (depends on ① finishing first)
    │
    ├── Load plugins from /kafka/connect/mongodb-connector/
    │       └── mongo-kafka-connect-all.jar ← MongoDB Sink plugin
    │
    ├── Connect to Kafka brokers:
    │       cdc-kafka-1:9090, cdc-kafka-2:9090, cdc-kafka-3:9090
    │
    ├── Create internal Kafka topics (auto):
    │       cdc_connect_configs   ← store connector configs
    │       cdc_connect_offsets   ← track CDC offsets
    │       cdc_connect_statuses  ← connector/task status
    │
    └── REST API ready on port 8083
```

Verify:
```bash
curl http://localhost:8083/connectors
# []  ← empty, connectors not registered yet
```

---

## 🟡 PHASE 2 — Register Connectors

### Step 2.1 — Register PostgreSQL Source Connector

```bash
python pg_to_mongo_cdc.py --register
# or
curl -X POST http://localhost:8083/connectors \
  -H "Content-Type: application/json" \
  -d @pg-source-connector.json
```

ដំណើរការខាងក្នុង:
```
Kafka Connect API (8083)
    │
    ├── Save config → cdc_connect_configs topic
    │
    ├── Spawn Debezium PostgreSQL Connector Task
    │       │
    │       ├── Connect to cdc-postgres:5432
    │       │       database: ecommerce
    │       │       user: admin / admin123
    │       │
    │       ├── Create Replication Slot: "debezium_slot"
    │       │       (reserves a WAL position in PostgreSQL)
    │       │
    │       ├── Create Publication: "debezium_publication"
    │       │       (register all public.* tables for replication)
    │       │
    │       └── BEGIN SNAPSHOT (snapshot.mode = initial)
    │               → READ all existing rows → publish to Kafka as op="r"
    │
    └── Connector state: RUNNING ✅
```

---

### Step 2.2 — Register MongoDB Sink Connector

```bash
curl -X POST http://localhost:8083/connectors \
  -H "Content-Type: application/json" \
  -d @mongo-sink-connector.json
```

ដំណើរការខាងក្នុង:
```
Kafka Connect API (8083)
    │
    ├── Save config → cdc_connect_configs topic
    │
    ├── Spawn MongoDB Sink Connector Task
    │       │
    │       ├── Connect to cdc-mongodb:27017
    │       │       auth: mongod/mongod (authSource=admin)
    │       │
    │       ├── Subscribe to Kafka topics:
    │       │       pgserver.public.users
    │       │       pgserver.public.orders
    │       │       pgserver.public.products
    │       │
    │       └── Ready to consume + write to MongoDB ✅
    │
    └── Connector state: RUNNING ✅
```

---

## 🔵 PHASE 3 — Live CDC Data Flow

### 🔵 Flow A — INSERT

```sql
INSERT INTO users (name, email) VALUES ('Sophiram', 'sophiram@istad.co');
```

```
cdc-postgres
    │
    ├── Write row to table users
    └── Write to WAL (Write-Ahead Log):
            op = INSERT, after = {id:1, name:'Sophiram', email:'sophiram@istad.co'}

cdc-debezium-connect (reading WAL via pgoutput)
    │
    └── Detect new WAL entry → build CDC event (Debezium envelope):
        {
          "op": "c",
          "before": null,
          "after": { "id": 1, "name": "Sophiram", "email": "sophiram@istad.co" },
          "source": { "table": "users", "lsn": 12345 },
          "ts_ms": 1700000000000
        }
        → Publish to Kafka topic: pgserver.public.users

cdc-kafka-1/2/3
    │
    └── Store message in topic: pgserver.public.users
            key   = { "id": 1 }
            value = { CDC envelope above }

MongoDB Sink Connector
    │
    ├── Consume message from pgserver.public.users
    ├── Apply ExtractNewRecordState (unwrap):
    │       { "id": 1, "name": "Sophiram", "email": "sophiram@istad.co", "__op": "c" }
    └── Execute MongoDB: replaceOne({ _id: {id:1} }, {...}, upsert=true)

cdc-mongodb (ecommerce_cdc.users)
    └── Document inserted ✅
        { "_id": {"id": 1}, "id": 1, "name": "Sophiram", "email": "sophiram@istad.co" }
```

---

### 🔵 Flow B — UPDATE

```sql
UPDATE users SET name = 'Sophiram Updated' WHERE id = 1;
```

```
cdc-postgres
    └── Write to WAL:
            op = UPDATE
            before = { id:1, name:'Sophiram' }
            after  = { id:1, name:'Sophiram Updated' }

cdc-debezium-connect
    └── Detect UPDATE in WAL → build CDC event:
        {
          "op": "u",
          "before": { "id": 1, "name": "Sophiram" },
          "after":  { "id": 1, "name": "Sophiram Updated" },
          ...
        }
        → Publish to Kafka: pgserver.public.users

MongoDB Sink Connector
    ├── Unwrap → { "id": 1, "name": "Sophiram Updated", "__op": "u" }
    └── Execute: replaceOne({ _id: {id:1} }, {...}, upsert=true)

cdc-mongodb
    └── Document updated ✅
        { "id": 1, "name": "Sophiram Updated", "email": "sophiram@istad.co" }
```

---

### 🔵 Flow C — DELETE

```sql
DELETE FROM users WHERE id = 1;
```

```
cdc-postgres
    └── Write to WAL:
            op = DELETE
            before = { id:1, name:'Sophiram Updated' }
            after  = null

cdc-debezium-connect
    └── Publish 2 messages to Kafka:
        ① CDC event:
            { "op": "d", "before": { "id": 1, ... }, "after": null }
        ② Tombstone message:
            key = { "id": 1 }, value = null
            (used by Kafka for log compaction cleanup)

MongoDB Sink Connector
    ├── delete.handling.mode = "rewrite"
    │       → unwrap DELETE as: { "id": 1, "__op": "d", "__deleted": "true" }
    └── Execute: deleteOne({ _id: {id:1} })

cdc-mongodb
    └── Document deleted ✅
```

---

### 🔵 Flow D — Initial Snapshot (ពេល Connector ចាប់ផ្តើមមុន)

```
cdc-debezium-connect Start (snapshot.mode = initial)
    │
    ├── Check: replication slot exists? No → create slot "debezium_slot"
    ├── Lock tables briefly
    ├── READ all existing rows from public.*
    │       → op = "r" (read/snapshot)
    └── Publish ALL existing rows to Kafka topics

MongoDB Sink
    └── Insert all existing rows as documents (upsert)
```

---

## 🟣 PHASE 4 — Validation

### Create Tables First

```bash
docker exec -it cdc-postgres psql -U admin -d ecommerce
```

```sql
CREATE TABLE IF NOT EXISTS users (
    id         SERIAL PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    email      VARCHAR(150) UNIQUE NOT NULL,
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS products (
    id         SERIAL PRIMARY KEY,
    name       VARCHAR(200) NOT NULL,
    price      NUMERIC(10, 2),
    stock      INT DEFAULT 0,
    created_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS orders (
    id         SERIAL PRIMARY KEY,
    user_id    INT REFERENCES users(id),
    product_id INT REFERENCES products(id),
    quantity   INT NOT NULL,
    total      NUMERIC(10, 2),
    ordered_at TIMESTAMP DEFAULT NOW()
);
```

### Check Connector Status

```bash
python pg_to_mongo_cdc.py --status
```
```
[STATUS] pg-ecommerce-source
  Connector : RUNNING
  Task 0    : RUNNING

[STATUS] mongo-sink-connector
  Connector : RUNNING
  Task 0    : RUNNING
```

### Watch Live Events

```bash
python pg_to_mongo_cdc.py --consume --limit 20
```
```
  [INSERT  ] table=users
              after  → {"id": 1, "name": "Sophiram", "email": "sophiram@istad.co"}

  [UPDATE  ] table=users
              after  → {"id": 1, "name": "Sophiram Updated"}
              before → {"id": 1, "name": "Sophiram"}

  [DELETE  ] table=users
              before → {"id": 1, "name": "Sophiram Updated"}
```

### Verify in MongoDB

```bash
docker exec -it cdc-mongodb mongosh -u mongod -p mongod --authenticationDatabase admin
```
```js
use ecommerce_cdc
db.users.find().pretty()
db.orders.find().pretty()
db.products.find().pretty()
```

### Count Comparison

```bash
# PostgreSQL count
docker exec -it cdc-postgres psql -U admin -d ecommerce \
  -c "SELECT COUNT(*) FROM users;"

# MongoDB count
docker exec -it cdc-mongodb mongosh -u mongod -p mongod \
  --authenticationDatabase admin \
  --eval "db.getSiblingDB('ecommerce_cdc').users.countDocuments()"
```

> 🎯 ចំនួន **ត្រូវស្មើគ្នា** = data consistency ✅

---

## 🗺️ Summary Map

```
[1] Network     docker network create ite-net
      ↓
[2] PostgreSQL  cd deployment/cdc/postgres && docker compose up -d
                  cdc-postgres | port 5433 | wal_level=logical | db=ecommerce
      ↓
[3] Kafka       cd deployment/cdc/kafka && docker compose up -d
                  cdc-kafka-1/2/3 | ports 39092/39094/39096 | UI:28080
      ↓
[4] MongoDB     cd deployment/cdc/mongodb && docker compose up -d
                  cdc-mongodb | port 27018 | db=ecommerce_cdc
      ↓
[5] Debezium    cd deployment/cdc/debezium && docker compose up -d
                  cdc-debezium-connect:8083 + MongoDB JAR plugin
      ↓
[6] Register    python pg_to_mongo_cdc.py --register
                  pg-ecommerce-source + mongo-sink-connector
      ↓
[7] Test        INSERT → UPDATE → DELETE in cdc-postgres
      ↓
[8] Verify      cdc-mongodb documents match cdc-postgres rows ✅
```

---

## Credentials Reference

| Service | Container | Internal | External | Credentials |
|---|---|---|---|---|
| PostgreSQL | `cdc-postgres` | `cdc-postgres:5432` | `localhost:5433` | `admin / admin123` |
| Kafka | `cdc-kafka-1/2/3` | `cdc-kafka-1:9090` | `localhost:39092` | — |
| Kafka UI | `cdc-kafka-ui` | — | `localhost:28080` | — |
| MongoDB | `cdc-mongodb` | `cdc-mongodb:27017` | `localhost:27018` | `mongod / mongod` |
| Debezium | `cdc-debezium-connect` | — | `localhost:8083` | — |

---

## Task 2: PostgreSQL → Data Lakehouse (Databricks Community) (+20 pts)

This task has **two flows**. Implement both.

### Architecture

```
cdc-postgres → Debezium → cdc-kafka ──┬── Flow 1: Python Consumer → Databricks Bronze (Delta)
                                       └── Flow 2: Spark Structured Streaming → Bronze → Silver
```

> [!IMPORTANT]
> Databricks Community Edition **cannot reach `localhost`**. Your Kafka broker must be **publicly accessible** — use a cloud VM or expose it via [ngrok](https://ngrok.com/):
> ```bash
> ngrok tcp 39092
> ```

---

### Flow 1 — Python Kafka Consumer → Databricks Bronze Table

#### Step 1 — Install Confluent Kafka

```bash
pip install confluent-kafka requests
```

#### Step 2 — Python Consumer Script

```python
from confluent_kafka import Consumer
import json

conf = {
    'bootstrap.servers': 'your-public-host:39092',  # ngrok or cloud VM
    'group.id': 'cdc-bronze-group',
    'auto.offset.reset': 'earliest',
    'enable.auto.commit': False   # manual offset management
}

consumer = Consumer(conf)
consumer.subscribe(['pgserver.public.users'])

records = []
try:
    while True:
        msg = consumer.poll(timeout=1.0)
        if msg is None:
            continue
        if msg.error():
            print(f"Consumer error: {msg.error()}")
            continue

        value = json.loads(msg.value().decode('utf-8'))
        op    = value.get('op')       # 'c', 'u', 'd', 'r'
        after = value.get('after')
        before = value.get('before')

        if op in ('c', 'u', 'r'):
            record = after
            record['_op'] = op
        elif op == 'd':
            record = before
            record['_op'] = 'delete'
            record['_deleted'] = True
        else:
            continue

        records.append(record)
        consumer.commit(asynchronous=False)  # manual offset commit
finally:
    consumer.close()

# Save for Databricks ingestion
with open('cdc_events.json', 'w') as f:
    for r in records:
        f.write(json.dumps(r) + '\n')
```

#### Step 3 — Load Bronze Table in Databricks

```python
# Upload cdc_events.json to DBFS via Databricks UI or CLI
df = spark.read.json("/dbfs/bronze/cdc_events/cdc_events.json")
df.write.format("delta").mode("append").saveAsTable("bronze.users_raw")
```

---

### Flow 2 — Spark Structured Streaming → Bronze + Silver Layers

#### Bronze Layer (Raw CDC Events)

```python
from pyspark.sql.functions import current_timestamp
from pyspark.sql.types import StructType, StructField, StringType, LongType, IntegerType

after_schema = StructType([
    StructField("id", IntegerType()),
    StructField("name", StringType()),
    StructField("email", StringType()),
])

cdc_schema = StructType([
    StructField("op", StringType()),
    StructField("ts_ms", LongType()),
    StructField("before", after_schema),
    StructField("after", after_schema),
])

df_kafka = (
    spark.readStream
    .format("kafka")
    .option("kafka.bootstrap.servers", "your-public-host:39092")
    .option("subscribe", "pgserver.public.users")
    .option("startingOffsets", "earliest")
    .load()
)

df_bronze = (
    df_kafka
    .selectExpr("CAST(value AS STRING) as raw_json", "timestamp as kafka_ts")
    .withColumn("ingested_at", current_timestamp())
)

(
    df_bronze.writeStream
    .format("delta")
    .option("checkpointLocation", "/dbfs/checkpoints/bronze/users")
    .outputMode("append")
    .table("bronze.users_raw")
)
```

#### Silver Layer (Parsed + Deduplicated)

```python
from pyspark.sql.functions import from_json, col

df_silver = (
    spark.readStream
    .table("bronze.users_raw")
    .withColumn("data", from_json(col("raw_json"), cdc_schema))
    .filter(col("data.op").isin("c", "u", "d"))
    .select(
        col("data.op").alias("operation"),
        col("data.ts_ms").alias("event_ts"),
        col("data.after.*"),
        col("kafka_ts"),
        col("ingested_at")
    )
    .dropDuplicates(["id", "event_ts"])
)

(
    df_silver.writeStream
    .format("delta")
    .option("checkpointLocation", "/dbfs/checkpoints/silver/users")
    .outputMode("append")
    .table("silver.users")
)
```

---

### Flow Comparison

| Feature | Flow 1 (Python Consumer) | Flow 2 (Structured Streaming) |
|---|---|---|
| Offset management | Manual `consumer.commit()` | Automatic via Spark checkpointing |
| Duplicate handling | Deduplicate before writing | `dropDuplicates()` in Spark |
| Layers | Bronze only | Bronze + Silver |
| Complexity | Simple | More robust & scalable |

---

## 📹 Video Requirements

- One video per section/challenge
- Show architecture, connector config, and data flow
- Demonstrate INSERT, UPDATE, DELETE operations live
- **Logo positions:**
  - Left: ISTAD — Scale 10%, Position x=1681, y=958
  - Right: MTPC — Scale 22%, Position x=1030, y=958
  - Right: CBRD — Scale 11%, Position x=1673, y=958
