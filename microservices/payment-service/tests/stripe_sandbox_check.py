"""Explicit, opt-in Stripe test API + CLI check. No live keys, card data or store orders."""
import os
import json
import re
import socket
import subprocess
import sys
import threading
import time
from decimal import Decimal
from types import SimpleNamespace
from uuid import uuid4

from dotenv import dotenv_values
from sqlalchemy import create_engine, select, func
from sqlalchemy.engine import make_url
from sqlalchemy.schema import CreateSchema, DropSchema


def check():
    env = dotenv_values()
    key = env.get("STRIPE_SECRET_KEY") or ""
    url = make_url(env["DATABASE_URL"])
    if (sys.argv[1:] not in (["--test-only"], ["--test-only", "--render"]) or not key.startswith("sk_test_")
            or url.host not in ("127.0.0.1", "localhost") or not url.drivername.startswith("postgresql")):
        raise SystemExit("Requires --test-only, local PostgreSQL and Stripe test credentials")
    schema = "stripe_check_" + uuid4().hex
    admin = create_engine(url)
    with admin.begin() as conn:
        conn.execute(CreateSchema(schema))
    print("Isolated PostgreSQL schema ready", flush=True)
    try:
        isolated = url.update_query_dict({"options": "-csearch_path=" + schema})
        os.environ.update(PYTHON_DOTENV_DISABLED="1", STRIPE_STORE_SANDBOX="1",
                          PAYMENT_SANDBOX_EVENTS="0", STRIPE_SECRET_KEY=key,
                          STRIPE_PUBLISHABLE_KEY=env["STRIPE_PUBLISHABLE_KEY"],
                          DATABASE_URL=isolated.render_as_string(hide_password=False))
        run(key, schema)
    finally:
        with admin.begin() as conn:
            conn.execute(DropSchema(schema, cascade=True))
        admin.dispose()


def run(key, schema):
    import stripe
    import uvicorn
    from fastapi import FastAPI
    from database.connection import Base, engine, SessionLocal
    from models.payment import Payment, PaymentOutbox, StripeEvent
    from routers.store_checkout import router
    from services.intent_checkout import open_intent, active_attempt
    from services.stripe_service import StripeService

    with engine.connect() as conn:
        if conn.exec_driver_sql("select current_schema()").scalar() != schema:
            raise RuntimeError("Schema isolation failed")
    Base.metadata.create_all(engine)
    server_app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
    for route in router.routes:
        if route.path == "/api/payments/webhooks/stripe":
            server_app.add_api_route(route.path, route.endpoint, methods=["POST"])
    sock = socket.socket()
    sock.bind(("127.0.0.1", 0))
    target = f"http://127.0.0.1:{sock.getsockname()[1]}/api/payments/webhooks/stripe"
    server = uvicorn.Server(uvicorn.Config(server_app, log_level="critical", access_log=False))
    thread = threading.Thread(target=server.run, kwargs={"sockets":[sock]}, daemon=True)
    thread.start()
    cli = subprocess.Popen(["stripe", "listen", "--events",
        "payment_intent.succeeded,payment_intent.payment_failed", "--forward-to", target],
        env={**os.environ, "STRIPE_API_KEY": key}, stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT, text=True, errors="replace")
    ready = threading.Event()

    def watch():
        for line in cli.stdout:
            match = re.search(r"whsec_[a-zA-Z0-9]+", line)
            if match:
                os.environ["STRIPE_WEBHOOK_SECRET"] = match.group()
                ready.set()

    threading.Thread(target=watch, daemon=True).start()
    try:
        listening = ready.wait(45)
        print("Stripe CLI ready:", listening, flush=True)
        if not listening or cli.poll() is not None:
            raise RuntimeError("CLI listener unavailable")
        api = StripeService().get_client().v1.payment_intents
        from services.hosted_checkout import HostedCheckout
        if "--render" in sys.argv:
            inputs = []
            created = []
            try:
                for mode in ("hosted_page", "embedded_page", "form", "elements"):
                    quote = SimpleNamespace(orderId=uuid4(), totalAmount=Decimal("17.00"),
                                            currency="USD", orderStatus="PENDING")
                    shopper = SimpleNamespace(owner=uuid4(), order=lambda _: quote)
                    with SessionLocal() as db:
                        response = (open_intent(db, shopper, quote, []) if mode == "elements" else
                                    HostedCheckout(db, shopper).open(str(quote.orderId), ui_mode=mode))
                        created.append(db.scalar(select(Payment.provider_reference).where(Payment.order_id == str(quote.orderId))))
                        inputs.append(dict(orderId=str(quote.orderId), mode=mode, result=response))
                child_env = {k:v for k,v in os.environ.items() if not k.startswith(("STRIPE_", "DATABASE_", "BAKONG_"))}
                subprocess.run(["node","e2e/stripe-render.cjs"], cwd="frontend-demo", env=child_env,
                               input=json.dumps(inputs), text=True, check=True)
            finally:
                for ref in created:
                    if ref.startswith("pi_"):
                        api.cancel(ref)
                    elif ref.startswith("cs_test_"):
                        StripeService().get_client().v1.checkout.sessions.expire(ref)
            return
        for mode in ("hosted_page", "embedded_page", "form"):
            quote = SimpleNamespace(orderId=uuid4(), totalAmount=Decimal("17.00"),
                                    currency="USD", orderStatus="PENDING")
            shopper = SimpleNamespace(owner=uuid4(), order=lambda _: quote)
            with SessionLocal() as db:
                response = HostedCheckout(db, shopper).open(str(quote.orderId), ui_mode=mode)
                ref = db.scalar(select(Payment.provider_reference).where(Payment.order_id == str(quote.orderId)))
                if not ref.startswith("cs_test_"):
                    raise ValueError("Unexpected environment")
                StripeService().get_client().v1.checkout.sessions.expire(ref)
                if not response.get("checkout_url" if mode == "hosted_page" else "client_secret"):
                    raise ValueError("Missing checkout credentials")
                print("Created and expired Stripe test session:", mode, flush=True)
        passed = 0
        for method, expected in [("pm_card_visa", "PAID"), ("pm_card_chargeDeclined", "FAILED"),
                                 ("pm_card_threeDSecure2Required", "requires_action")]:
            quote = SimpleNamespace(orderId=uuid4(), totalAmount=Decimal("17.00"),
                                    currency="USD", orderStatus="PENDING")
            shopper = SimpleNamespace(owner=uuid4())
            with SessionLocal() as db:
                rows = active_attempt(db, str(quote.orderId), "STRIPE", "elements")
                result = open_intent(db, shopper, quote, rows)
                ref = result["client_secret"].split("_secret_")[0]
            try:
                intent = api.confirm(ref, {"payment_method": method, "return_url":"http://localhost:3000/"})
                status = intent.status
            except stripe.CardError as err:
                status = err.code
            print(method, status, flush=True)
            if expected == "requires_action":
                passed += int(status == expected)
                if status == expected:
                    api.cancel(ref)
                continue
            for _ in range(40):
                with SessionLocal() as db:
                    row = db.scalar(select(Payment).where(Payment.provider_reference == ref))
                    state = row.status
                    count = db.scalar(select(func.count()).select_from(StripeEvent).filter_by(payment_id=row.id))
                    outbox = db.get(PaymentOutbox, row.id) is not None
                if state == expected:
                    break
                time.sleep(.5)
            print("PostgreSQL", state, "events", count, "outbox", outbox, flush=True)
            passed += int(state == expected and count == 1 and outbox == (expected == "PAID"))
        if passed != 3:
            raise RuntimeError("Incomplete sandbox verification")
    finally:
        if cli.poll() is None:
            cli.terminate()
            cli.wait(timeout=5)
        server.should_exit = True
        thread.join(timeout=5)
        engine.dispose()


if __name__ == "__main__":
    try:
        check()
    except Exception as exc:
        # Do not print SDK error messages containing account or credential details.
        print("Check stopped:", type(exc).__name__, getattr(exc, "code", None))
        sys.exit(1)
