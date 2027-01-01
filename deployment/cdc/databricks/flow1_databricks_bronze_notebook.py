# Databricks notebook source
# MAGIC %md
# MAGIC # 🥉 Flow 1: Ingest Real CDC Data from Kafka into Databricks Delta Bronze Table
# MAGIC > **Assignment:** PostgreSQL to Data Lakehouse (Databricks Community) (+20 pts)  
# MAGIC > **Author:** Sophiram — Group 5  
# MAGIC > **Architecture:** Medallion Architecture (Raw Ingestion → Delta Lake Bronze Layer)
# MAGIC 
# MAGIC ---
# MAGIC ### 📌 Objectives in this Notebook:
# MAGIC 1. Read REAL CDC JSON files produced directly by the Python Kafka Consumer (`flow1_kafka_to_databricks_bronze.py`).
# MAGIC 2. Ingest real events into a Delta Lake Bronze Table (`bronze_cdc_users`).
# MAGIC 3. Analyze real CDC operations (`INSERT`, `UPDATE`, `DELETE`) with SQL.

# COMMAND ----------

# MAGIC %md
# MAGIC ## 1. Read Real CDC JSON Files from Ingestion Path

# COMMAND ----------

from pyspark.sql import functions as F
from pyspark.sql.types import (
    StructType, StructField, StringType, IntegerType, LongType, BooleanType, MapType
)

TABLE_NAME = "bronze_cdc_users"

# 1. ទីតាំង File JSON ពិតប្រាកដក្នុង Unity Catalog Volume
# Path នេះត្រូវគ្នានឹង Volume ដែលអ្នកបាន Upload:
CDC_JSON_PATH = "/Volumes/workspace/default/cdc_raw_data/*.json"

# អាន File JSON ពិតប្រាកដដែលទាញចេញពី Kafka
raw_bronze_df = spark.read.json(CDC_JSON_PATH)

print(f"✅ Loaded {raw_bronze_df.count()} REAL CDC events from Kafka!")
raw_bronze_df.printSchema()
display(raw_bronze_df)

# COMMAND ----------

# MAGIC %md
# MAGIC ## 2. Ingest into Managed Delta Lake Bronze Table (Overwrite Mode with Auto Schema)

# COMMAND ----------

# Save Real Data into Managed Delta Table (Compatible with Serverless & Unity Catalog)
# ដាក់ option overwriteSchema=true ដើម្បីកុំឱ្យជួប error metadata mismatch ទៀត:
(
    raw_bronze_df.write
    .format("delta")
    .mode("overwrite")
    .option("overwriteSchema", "true")
    .saveAsTable(TABLE_NAME)
)

print(f"✅ Successfully ingested real CDC events into Delta Lake Table: {TABLE_NAME}")

# COMMAND ----------

# MAGIC %md
# MAGIC ## 3. Query Bronze Delta Table & Analyze Real CDC Operations

# COMMAND ----------

# MAGIC %sql
# MAGIC -- ពិនិត្យមើលទិន្នន័យពិតទាំងអស់ក្នុង Bronze Table
# MAGIC SELECT 
# MAGIC     _bronze_id,
# MAGIC     _cdc_table,
# MAGIC     _cdc_op,
# MAGIC     _op_description,
# MAGIC     _is_deleted,
# MAGIC     _cdc_offset,
# MAGIC     _ingest_timestamp,
# MAGIC     current_data
# MAGIC FROM bronze_cdc_users
# MAGIC ORDER BY _cdc_offset ASC;

# COMMAND ----------

# MAGIC %sql
# MAGIC -- រាប់ចំនួនប្រតិបត្តិការជាក់ស្ដែង (INSERT, UPDATE, DELETE)
# MAGIC SELECT 
# MAGIC     _op_description AS operation,
# MAGIC     COUNT(*) AS total_events,
# MAGIC     MIN(_ingest_timestamp) AS first_event,
# MAGIC     MAX(_ingest_timestamp) AS last_event
# MAGIC FROM bronze_cdc_users
# MAGIC GROUP BY _op_description;

# COMMAND ----------

# MAGIC %md
# MAGIC ## 4. Table History (Delta Lake ACID Commit Audit)

# COMMAND ----------

# MAGIC %sql
# MAGIC -- មើលប្រវត្តិ Commit និង Time Travel របស់ Delta Lake
# MAGIC DESCRIBE HISTORY bronze_cdc_users;
