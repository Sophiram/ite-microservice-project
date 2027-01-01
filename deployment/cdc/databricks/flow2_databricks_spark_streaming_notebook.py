# Databricks notebook source
# MAGIC %md
# MAGIC # 🥈 Flow 2: Spark Structured Streaming & Delta Lake MERGE (Kafka → Silver)
# MAGIC > **Assignment:** Task 2 — PostgreSQL → Data Lakehouse (Databricks Community) (+20 pts)  
# MAGIC > **Member:** Sophiram — Group 5 (Cholona, Sengkim, Sophiram)  
# MAGIC > **Architecture:** Native Spark Structured Streaming with Pinggy TCP Tunnel & Delta MERGE

# COMMAND ----------

from pyspark.sql.functions import col, from_json, row_number, coalesce
from pyspark.sql.types import StructType, StructField, StringType, IntegerType
from pyspark.sql.window import Window
from delta.tables import DeltaTable

# ១. អាសយដ្ឋាន Pinggy TCP និង Topic របស់ users
KAFKA_BOOTSTRAP_SERVERS = "mtwci-202-79-25-250.run.pinggy-free.link:40205"
KAFKA_TOPIC = "pgserver.public.users"
TABLE_NAME = "workspace.default.silver_users"
CHECKPOINT_PATH = "/Volumes/workspace/default/cdc_checkpoints/users_cdc_final"

# ២. Reset Table និង Checkpoint ចាស់ដើម្បីកុំឱ្យជាន់ Schema Error
spark.sql("CREATE VOLUME IF NOT EXISTS workspace.default.cdc_checkpoints")
spark.sql(f"DROP TABLE IF EXISTS {TABLE_NAME}")
try:
    dbutils.fs.rm(CHECKPOINT_PATH, recurse=True)
except Exception:
    pass

# ៣. បង្កើត Managed Delta Table ថ្មីស្រឡាង (Columns ត្រូវគ្នា ១០០%)
spark.sql(f"""
CREATE TABLE {TABLE_NAME} (
    id INT,
    name STRING,
    email STRING,
    created_at STRING,
    last_op STRING
)
USING DELTA
""")

# ៤. Schema សម្រាប់ Debezium JSON Payload
user_schema = StructType([
    StructField("id", IntegerType(), True),
    StructField("name", StringType(), True),
    StructField("email", StringType(), True),
    StructField("created_at", StringType(), True)
])

debezium_schema = StructType([
    StructField("payload", StructType([
        StructField("before", user_schema, True),
        StructField("after", user_schema, True),
        StructField("op", StringType(), True),
        StructField("ts_ms", StringType(), True)
    ]), True)
])

# ៥. អាន Stream ពី Kafka
raw_kafka_df = (
    spark.readStream
    .format("kafka")
    .option("kafka.bootstrap.servers", KAFKA_BOOTSTRAP_SERVERS)
    .option("subscribe", KAFKA_TOPIC)
    .option("startingOffsets", "earliest")
    .load()
)

parsed_cdc_df = (
    raw_kafka_df
    .selectExpr("CAST(value AS STRING) as json_value")
    .select(from_json(col("json_value"), debezium_schema).alias("data"))
    .select(
        col("data.payload.op").alias("operation"),
        col("data.payload.before").alias("before"),
        col("data.payload.after").alias("after"),
        col("data.payload.ts_ms").alias("event_ts")
    )
    .filter(col("operation").isNotNull())
)

# ៦. Function សម្រាប់ធ្វើ Merge (Insert, Update, Delete)
def upsert_to_delta(micro_batch_df, batch_id):
    if micro_batch_df.isEmpty():
        return

    window_spec = Window.partitionBy(coalesce(col("after.id"), col("before.id"))).orderBy(col("event_ts").desc())
    
    latest_changes_df = (
        micro_batch_df
        .withColumn("rn", row_number().over(window_spec))
        .filter(col("rn") == 1)
        .select(
            coalesce(col("after.id"), col("before.id")).alias("id"),
            col("after.name").alias("name"),
            col("after.email").alias("email"),
            col("after.created_at").alias("created_at"),
            col("operation").alias("last_op")
        )
    )

    delta_table = DeltaTable.forName(spark, TABLE_NAME)

    (
        delta_table.alias("target")
        .merge(latest_changes_df.alias("source"), "target.id = source.id")
        .whenMatchedDelete(condition="source.last_op = 'd'")
        .whenMatchedUpdateAll(condition="source.last_op IN ('c', 'u', 'r')")
        .whenNotMatchedInsertAll(condition="source.last_op IN ('c', 'u', 'r')")
        .execute()
    )

# ៧. ចាប់ផ្តើមទាញទិន្នន័យចូល Delta Table
query = (
    parsed_cdc_df.writeStream
    .foreachBatch(upsert_to_delta)
    .option("checkpointLocation", CHECKPOINT_PATH)
    .trigger(availableNow=True)
    .start()
)

query.awaitTermination()
print("✅ ទាញទិន្នន័យ users ចូល Delta Table រួចរាល់ជោគជ័យ!")

# ៨. បង្ហាញលទ្ធផលតារាង Silver ភ្លាមៗក្នុង Cell នេះតែម្តង
display(spark.table(TABLE_NAME))
