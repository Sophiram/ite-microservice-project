"""Independent localhost JVMs and Next.js. Only fresh, disposable stores are used."""
import argparse
from contextlib import ExitStack
from getpass import getpass
import json
import os
from pathlib import Path
import re
import secrets
import socket
import subprocess as sp
import sys
import tempfile
import threading
import time
from uuid import uuid4

import httpx

ROOT = Path(__file__).resolve().parents[1]
PAY = ROOT / "microservices/payment-service"
WEB = PAY / "frontend-demo"
HOST = "127.0.0.1"
SERVICES = {
    "iam": ("iam-service/iam-main", "LocalIam"),
    "customer": ("customer-service/customer-service-main", "kh.edu.istad.platform.customer.CustomerApplicationService"),
    "product": ("product-service/product-service-main", "kh.edu.istad.platform.product.ProductApplication"),
    "order": ("order-service/order-service-main", "kh.edu.istad.platform.order.OrderApplicationService"),
    "business": ("business-service", "kh.edu.istad.platform.business.BusinessApplicationService"),
    "notification": ("notification-service", "kh.edu.istad.notification.service.NotificationServiceApplication"),
    "gateway": ("gateway-server", "kh.edu.istad.platform.gateway.GatewayServerApplication"),
}
CLEAN = {k: v for k, v in os.environ.items() if k.upper() in {
    "PATH", "WINDIR", "SYSTEMROOT", "HOME", "USERPROFILE", "TMP", "TEMP", "LANG", "JAVA_HOME",
    "APPDATA", "LOCALAPPDATA", "PATHEXT", "COMSPEC",
}}


def allocate(names):
    with ExitStack() as stack:
        ports = {}
        for name in names:
            sock = stack.enter_context(socket.socket())
            sock.bind((HOST, 0))
            ports[name] = sock.getsockname()[1]
        return ports


def docker(*args, **env):
    result = sp.run(["docker", *args], env={**os.environ, **env}, capture_output=True, text=True, timeout=65)
    if result.returncode:
        raise RuntimeError(f"Docker {args[0]} failed. Check the engine and cached images.")
    return result.stdout.strip()


def wait(name, predicate, seconds=90):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        if predicate():
            return
        time.sleep(.5)
    raise TimeoutError(f"{name} was not ready")


def available(container, *args):
    try:
        docker("exec", container, *args)
        return True
    except RuntimeError:
        return False


def stores(stack, ports, db, password):
    def create(image, port, inner, **env):
        args = [arg for key in env for arg in ("-e", key)]
        cid = docker("run", "--pull=never", "--rm", "-d", "-p", f"{HOST}:{ports[port]}:{inner}",
                     *args, image, **env)
        if not re.fullmatch("[a-f0-9]{64}", cid):
            raise RuntimeError("Unexpected container ID")
        stack.callback(docker, "stop", "-t", "3", cid)
        return cid

    cid = docker("run", "--pull=never", "--rm", "-d", "-p", f"{HOST}:{ports['consul']}:8500",
                 "hashicorp/consul:1.21.3", "agent", "-dev", "-client=0.0.0.0")
    stack.callback(docker, "stop", "-t", "3", cid)
    wait("Consul", lambda: available(cid, "consul", "members"))
    pg = create("postgres:16-alpine", "pg", 5432, POSTGRES_USER="iteuser", POSTGRES_PASSWORD=password)
    mongo = create("mongo:7.0", "mongo", 27017, MONGO_INITDB_ROOT_USERNAME="fixture",
                   MONGO_INITDB_ROOT_PASSWORD=password)
    broker = create("apache/kafka:4.4.0", "kafka", 9092,
                    KAFKA_NODE_ID="1", KAFKA_PROCESS_ROLES="broker,controller",
                    KAFKA_LISTENERS="LOCAL://:9092,INTERNAL://:29092,CONTROLLER://:9093",
                    KAFKA_ADVERTISED_LISTENERS=f"LOCAL://{HOST}:{ports['kafka']},INTERNAL://localhost:29092",
                    KAFKA_LISTENER_SECURITY_PROTOCOL_MAP="LOCAL:PLAINTEXT,INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT",
                    KAFKA_INTER_BROKER_LISTENER_NAME="INTERNAL", KAFKA_CONTROLLER_LISTENER_NAMES="CONTROLLER",
                    KAFKA_CONTROLLER_QUORUM_VOTERS="1@localhost:9093", KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR="1",
                    KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR="1", KAFKA_TRANSACTION_STATE_LOG_MIN_ISR="1",
                    KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS="0", KAFKA_HEAP_OPTS="-Xms128m -Xmx256m")
    wait("postgres", lambda: available(pg, "pg_isready", "-h", HOST, "-U", "iteuser"))
    for database in db.values():
        docker("exec", pg, "createdb", "-U", "iteuser", database)
    wait("mongo", lambda: available(mongo, "mongosh", "--quiet", "--eval",
        'db.getSiblingDB("admin").auth("fixture",process.env.MONGO_INITDB_ROOT_PASSWORD);'
        'db.getSiblingDB("verify_customer").customers.createIndex({iamUserId:1},{unique:true})'))
    wait("kafka", lambda: available(broker, "/opt/kafka/bin/kafka-topics.sh", "--bootstrap-server",
                                    "localhost:29092", "--list"))
    print("Fresh PostgreSQL, MongoDB and Kafka ready", flush=True)
    return broker


def stop(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(8)
        except sp.TimeoutExpired:
            proc.kill()
            proc.wait()


def launch(stack, name, cmd, directory, **env):
    proc = sp.Popen(cmd, env={**CLEAN, **env}, cwd=directory, stdout=sp.PIPE,
                    stderr=sp.STDOUT, text=True, encoding="utf-8", errors="replace")
    stack.callback(stop, proc)
    seeded = threading.Event()

    def observe():
        # Never copy service logs, request URLs, JDBC strings or tokens into reports.
        for line in proc.stdout:
            if "MARKET_READY" in line:
                seeded.set()
            match = re.search(r"(?:Caused by: |^)([\w.]+(?:Exception|Error))\b", line)
            if match:
                print(name, match[1], flush=True)
            if "Could not resolve placeholder" in line:
                print(name, re.findall(r"placeholder '([\w.-]+)'", line), flush=True)
    threading.Thread(target=observe, daemon=True).start()

    def ready():
        if proc.poll() is not None:
            raise RuntimeError(f"{name} stopped with {proc.returncode}")
        if name == "iam" and not seeded.is_set():
            return False
        try:
            with socket.create_connection((HOST, ports[name]), .5):
                return True
        except OSError:
            return False
    return ready


def spring(stack, work, db, password, key, users, url):
    java = Path(os.environ["JAVA_HOME"]) / "bin"
    cp = {k: ROOT / "microservices" / path / "build/verification.args" for k, (path, _) in SERVICES.items()}
    if not all(path.is_file() for path in cp.values()):
        raise RuntimeError("Run Gradle verificationClasspath first")
    sp.run([java / "javac", "@" + str(cp["iam"]), "-proc:none", "-d", work,
            ROOT / "verification/LocalIam.java"], cwd=work, env=CLEAN, check=True)
    (work / ".env").touch()
    (work / "iam.args").write_text(cp["iam"].read_text().replace('-cp "', '-cp ".' + os.pathsep))
    cp["iam"] = work / "iam.args"
    ready = {}
    for name, (_, main) in SERVICES.items():
        settings = {
            "spring.profiles.active": "isolated", "spring.cloud.consul.enabled": False,
            "spring.cloud.consul.config.enabled": False, "spring.cloud.consul.discovery.enabled": False,
            "spring.cloud.service-registry.auto-registration.enabled": False,
            "spring.cloud.consul.config.import-check.enabled": False, "spring.cloud.consul.config.watch.enabled": False,
            "logging.level.root": "WARN", "logging.level.org.springframework.security": "WARN",
            "server.address": HOST, "server.port": ports[name], "global.version": "isolated",
            "spring.kafka.bootstrap-servers": f"{HOST}:{ports['kafka']}", "MAIL_FROM_ADDRESS": "sender@example.invalid", "spring.mail.host": HOST,
            "management.health.mail.enabled": False,
        }
        env = {}
        if name in db:
            suffix = f"postgresql://{HOST}:{ports['pg']}/{db[name]}"
            jdbc = "jdbc:" + suffix
            prefix = "spring.r2dbc." if name == "order" else "spring.datasource."
            settings.update({"spring.liquibase.url": jdbc, "spring.liquibase.user": "iteuser",
                             "spring.liquibase.password": password, prefix + "username": "iteuser",
                             prefix + "password": password, prefix + "url": "r2dbc:" + suffix if name == "order" else jdbc})
            env["SPRING_DATASOURCE_URL"] = jdbc
        if name == "iam":
            settings["spring.security.oauth2.authorizationserver.issuer"] = url["iam"]
            env.update(users, CHECK_WEB_PORT=str(ports["web"]))
        if name == "customer":
            settings.update({"spring.mongodb.host": HOST, "spring.mongodb.port": ports["mongo"],
                             "spring.mongodb.username": "fixture", "spring.mongodb.password": password,
                             "spring.mongodb.authentication-database": "admin", "spring.mongodb.database": "verify_customer"})
        if name in ("order","notification"):
            settings.update({"payment.sandbox-events": "1", "payment.event-key": key})
        if name == "product":
            settings.update({"spring.grpc.server.port": ports["grpc"], "spring.grpc.server.address": HOST})
        if name == "order":
            settings.update({"service.product.grpc.address": f"{HOST}:{ports['grpc']}",
                             "service.product.grpc.deadline": "12s", "payment.internal-api-key": key,
                             "spring.http.serviceclient.customer-service.base-url": "lb://customer-service"})
        if name in ("customer", "order", "gateway", "business"):
            settings["spring.security.oauth2.resourceserver.jwt.issuer-uri"] = url["iam"]
        if name in ("order", "gateway"):
            settings["spring.security.oauth2.client.provider.iam-service.issuer-uri"] = url["iam"]
            settings.update({"spring.cloud.consul.enabled": True,
                             "spring.cloud.consul.discovery.enabled": True,
                             "spring.cloud.consul.discovery.register": False,
                             "spring.cloud.consul.host": HOST, "spring.cloud.consul.port": ports["consul"]})
        ready[name] = launch(stack, name, [java / "java", "-Xms32m", "-Xmx192m", "-XX:+UseSerialGC",
            "-XX:ActiveProcessorCount=2", "-XX:TieredStopAtLevel=1", "@" + str(cp[name]), main],
            work, SPRING_APPLICATION_JSON=json.dumps(settings), **env)
        if name == "iam":
            wait(name, ready[name], 160)
            print("IAM ready with isolated public PKCE client", flush=True)
    for name, check in ready.items():
        wait(name, check, 160)
    with httpx.Client(base_url=url["consul"], trust_env=False) as agent:
        for name in SERVICES:
            service = "gateway-server" if name == "gateway" else name + "-service"
            agent.put("/v1/agent/service/register", json={"Name": service, "Address": HOST,
                      "Port": ports[name]}).raise_for_status()
            entries = agent.get("/v1/health/service/" + service).json()
            assert any(item["Service"]["Port"] == ports[name] for item in entries)
    print("Seven Spring services ready and registered in disposable Consul", flush=True)

def run(stack, serve):
    work = Path(stack.enter_context(tempfile.TemporaryDirectory(prefix="istad-")))
    suffix = secrets.token_hex(6)
    db = {name: f"verify_{name}_{suffix}" for name in ("iam", "order", "product")}
    db["pay"] = "verify_payment_" + suffix
    password, key = secrets.token_hex(24), secrets.token_hex(32)
    users = {"CHECK_ALPHA": getpass("Choose a temporary IAM password for alpha: ") if serve else secrets.token_hex(16) + "Az!",
             "CHECK_BETA": secrets.token_hex(16) + "Az!"}
    url = {name: f"http://{HOST}:{port}" for name, port in ports.items()}
    broker = stores(stack, ports, db, password)
    webhook_secret = secrets.token_hex(32)
    spring(stack, work, db, password, key, users, url)
    with httpx.Client(trust_env=False, timeout=20) as client:
        response = client.post(url["product"] + "/api/products", json={
            "businessId": str(uuid4()), "sku": "DESK-01", "name": "Desk Lamp", "description": "Local",
            "unitPrice": 8.50, "currency": "USD", "availableQuantity": 10,
        })
        response.raise_for_status()
        client_product = response.json()
        for path in ("customer-service/api/customers/me", "order-service/api/orders", "product-service/api/products"):
            for headers in ({}, {"Authorization": "Bearer invalid"}):
                response = client.get(url["gateway"] + "/" + path, headers=headers)
                if response.status_code not in (401, 403, 302):
                    raise RuntimeError(f"Unexpected anonymous gateway response {path} {response.status_code}")

    assert "gallery" in client_product and "recommendedProductIds" in client_product
    with httpx.Client(trust_env=False) as probe:
        status = probe.get(url["business"] + "/api/demo").status_code
        assert status in (200, 401, 403), status
    wait("Notification consumer", lambda: "order-message-event" in docker(
        "exec", broker, "/opt/kafka/bin/kafka-consumer-groups.sh", "--bootstrap-server",
        "localhost:29092", "--describe", "--members", "--verbose", "--group", "notification-service"))
    print("PASS Business HTTP, Notification Kafka subscription, Consul registrations and Product metadata")
    docker("exec", broker, "sh", "-c", "echo market-runtime-check | /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:29092 --topic order-message-event")
    def consumed():
        report = docker("exec", broker, "/opt/kafka/bin/kafka-consumer-groups.sh",
                        "--bootstrap-server", "localhost:29092", "--describe", "--group", "notification-service")
        return any(len(cols) > 4 and cols[1] == "order-message-event" and cols[3] == "1"
                   for cols in map(str.split, report.splitlines()))
    wait("Notification offset commit", consumed)
    print("Notification consumed isolated Kafka message", flush=True)
    pay = launch(stack, "pay", [sys.executable, "-c",
        "from database.connection import Base,engine;import models.payment;Base.metadata.create_all(engine);"
        f"import uvicorn;uvicorn.run('main:app',host='{HOST}',port={ports['pay']},access_log=False)"],
        PAY, DATABASE_URL=f"postgresql+psycopg://iteuser:{password}@{HOST}:{ports['pg']}/{db['pay']}",
        PYTHON_DOTENV_DISABLED="1", INTERNAL_API_KEY=key,
        STRIPE_WEBHOOK_SECRET=webhook_secret, PAYMENT_SANDBOX_EVENTS="1", STRIPE_STORE_SANDBOX="1",
        PAYMENT_EVENT_KEY=key, KAFKA_BOOTSTRAP_SERVERS=f"{HOST}:{ports['kafka']}", IAM_ISSUER_URI=url["iam"],
        CUSTOMER_SERVICE_URL=url["gateway"] + "/customer-service",
        ORDER_QUERY_URL=url["gateway"] + "/order-service", ORDER_SERVICE_URL=url["order"])
    web = launch(stack, "web", ["node", "node_modules/next/dist/bin/next", "start", "-H", HOST, "-p", str(ports["web"])],
        WEB, STOREFRONT_ORIGIN=url["web"], IAM_CLIENT_ID="local-market", IAM_ISSUER_URI=url["iam"],
        IAM_SCOPES="openid profile customer.read orders.read", GATEWAY_URL=url["gateway"],
        PRODUCT_SERVICE_URL=url["product"], PAYMENT_API_URL=url["pay"], STRIPE_STORE_SANDBOX="0",
        DIRECT_ORDER_API="0", INTERNAL_API_KEY="", NEXT_TELEMETRY_DISABLED="1", NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY="")
    wait("FastAPI", pay)
    wait("Next.js", web)
    with httpx.Client(base_url=url["consul"], trust_env=False) as agent:
        for name in ("pay", "web"):
            agent.put("/v1/agent/service/register", json={"Name": "payment-service" if name == "pay" else "storefront",
                      "Port": ports[name], "Address": HOST}).raise_for_status()
    routes = httpx.get(url["pay"] + "/openapi.json", trust_env=False).json()["paths"]
    assert "/api/v1/stripe/checkout-session" in routes and "/api/payments/{order_id}/verify" in routes
    print("Gateway denied anonymous and invalid tokens. Storefront ready at", url["web"], flush=True)
    if serve:
        print(f"Read the synthetic IAM verification message in {work / 'alpha.mail'}")
        input(f"IAM {url['iam']} | Gateway {url['gateway']} | user alpha | Press Enter to stop\n")
        return
    proc = sp.run(["node", "verify-login.mjs"], cwd=WEB, env={**CLEAN, **users, "CHECK_WEB": url["web"],
                  "CHECK_MAIL": str(work), "CHECK_IAM": url["iam"]}, stdout=sp.PIPE, text=True, timeout=150, check=True)
    result = json.loads(proc.stdout)
    records = docker("exec", broker, "/opt/kafka/bin/kafka-console-consumer.sh", "--bootstrap-server",
                     "localhost:29092", "--topic", "order.created", "--from-beginning", "--max-messages", str(len(result)),
                     "--timeout-ms", "25000", "--property", "print.key=true")
    expected = {item["orderId"]: item for item in result}
    if len(expected) != 1:
        raise RuntimeError("Unexpected order count")
    for line in records.splitlines():
        if "\t{" not in line:
            continue
        key, payload = line.split("\t", 1)
        event = json.loads(payload)
        order = expected.pop(key, None)
        if order is None or any(event[field] != value for field, value in order.items()):
            raise RuntimeError("Unexpected Kafka event correlation")
    if expected:
        raise RuntimeError("Missing order.created events")
    print("PASS OAuth2, Gateway, order ownership and order.created", flush=True)
    if options.receipt_test:
        import psycopg
        import hmac
        order_id = result[0]["orderId"]
        args = dict(host=HOST,port=ports["pg"],user="iteuser",password=password,autocommit=True)
        with psycopg.connect(dbname=db["pay"], **args) as pay_db, psycopg.connect(dbname=db["order"], **args) as orders:
            ref = "cs_test_" + secrets.token_hex(12)
            pay_db.execute("insert into payments(id,order_id,provider,amount_minor,currency,status,provider_reference) values (%s,%s,'STRIPE',1700,'USD','PENDING',%s)", (uuid4(),order_id,ref))
            receipt = dict(id=ref,object="checkout.session",mode="payment",client_reference_id=order_id,
                           amount_total=1700,currency="usd",status="complete",payment_status="paid",livemode=False)
            def deliver():
                body = json.dumps(dict(id="evt_"+suffix,object="event",type="checkout.session.completed",
                                       livemode=False,data={"object":receipt})).encode()
                ts = str(int(time.time()))
                signature = hmac.digest(webhook_secret.encode(), ts.encode()+b"."+body,"sha256").hex()
                return httpx.post(url["pay"]+"/api/v1/stripe/webhook",content=body,trust_env=False,
                                  headers={"Stripe-Signature":f"t={ts},v1={signature}"})
            receipt["amount_total"] = 1
            assert deliver().status_code == 409
            receipt["amount_total"] = 1700
            deliver().raise_for_status()
            deliver().raise_for_status()
            assert pay_db.execute("select count(*) from payment_outbox").fetchone()[0] == 1
            wait("outbox", lambda: pay_db.execute("select count(sent_at) from payment_outbox").fetchone()[0] == 1, 160)
            print("PASS receipt, amount rejection, replay and Kafka publish", flush=True)
            wait("order settlement",lambda: orders.execute("select order_status from orders where id=%s",(order_id,)).fetchone()[0]=="PAID")
            wait("receipt notification",lambda: any("payment.completed.sandbox" in line and line.split()[3]=="1" for line in docker(
                "exec",broker,"/opt/kafka/bin/kafka-consumer-groups.sh","--bootstrap-server","localhost:29092",
                "--describe","--group","notification-sandbox-v1").splitlines()))
            print("PASS isolated Order PAID and Notification Kafka offset")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--serve", action="store_true", help="Interactive disposable storefront")
    parser.add_argument("--receipt-test", action="store_true", help="Signed offline fixture in disposable databases only")
    options = parser.parse_args()
    ports = allocate([*SERVICES, "consul", "pg", "mongo", "kafka", "grpc", "web", "pay"])
    with ExitStack() as resources:
        run(resources, options.serve)
