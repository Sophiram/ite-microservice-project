ARG DEBEZIUM_VERSION=3.7.1.Final
ARG ORACLE_JDBC_VERSION=23.26.4.0.0
ARG POSTGRES_JDBC_VERSION=42.7.14
ARG MONGO_KAFKA_VERSION=1.14.0

# ---------- Stage 1: download plugins ----------
FROM alpine:3.20 AS downloader
ARG DEBEZIUM_VERSION
ARG ORACLE_JDBC_VERSION
ARG POSTGRES_JDBC_VERSION
ARG MONGO_KAFKA_VERSION

RUN apk add --no-cache curl tar gzip

RUN mkdir -p /out/debezium-oracle /out/debezium-jdbc /out/debezium-postgres /out/mongo-kafka-connect \
 && curl -fSL --retry 3 \
      "https://repo.maven.apache.org/maven2/io/debezium/debezium-connector-oracle/${DEBEZIUM_VERSION}/debezium-connector-oracle-${DEBEZIUM_VERSION}-plugin.tar.gz" \
    | tar -xz --strip-components=1 -C /out/debezium-oracle \
 && curl -fSL --retry 3 \
      "https://repo.maven.apache.org/maven2/io/debezium/debezium-connector-jdbc/${DEBEZIUM_VERSION}/debezium-connector-jdbc-${DEBEZIUM_VERSION}-plugin.tar.gz" \
    | tar -xz --strip-components=1 -C /out/debezium-jdbc \
 && curl -fSL --retry 3 \
      "https://repo.maven.apache.org/maven2/io/debezium/debezium-connector-postgres/${DEBEZIUM_VERSION}/debezium-connector-postgres-${DEBEZIUM_VERSION}-plugin.tar.gz" \
    | tar -xz --strip-components=1 -C /out/debezium-postgres \
 && curl -fSL --retry 3 \
      "https://repo.maven.apache.org/maven2/com/oracle/database/jdbc/ojdbc11/${ORACLE_JDBC_VERSION}/ojdbc11-${ORACLE_JDBC_VERSION}.jar" \
      -o /out/debezium-oracle/ojdbc11.jar \
 && curl -fSL --retry 3 \
      "https://repo.maven.apache.org/maven2/org/postgresql/postgresql/${POSTGRES_JDBC_VERSION}/postgresql-${POSTGRES_JDBC_VERSION}.jar" \
      -o /out/debezium-jdbc/postgresql.jar \
 && curl -fSL --retry 3 \
      "https://repo1.maven.org/maven2/org/mongodb/kafka/mongo-kafka-connect/${MONGO_KAFKA_VERSION}/mongo-kafka-connect-${MONGO_KAFKA_VERSION}-all.jar" \
      -o /out/mongo-kafka-connect/mongo-kafka-connect-${MONGO_KAFKA_VERSION}-all.jar

# ---------- Stage 2: Kafka Connect ----------
FROM confluentinc/cp-kafka-connect:8.4.1

COPY --from=downloader /out/debezium-oracle      /usr/share/java/debezium-oracle
COPY --from=downloader /out/debezium-jdbc        /usr/share/java/debezium-jdbc
COPY --from=downloader /out/debezium-postgres    /usr/share/java/debezium-postgres
COPY --from=downloader /out/mongo-kafka-connect /usr/share/java/mongo-kafka-connect