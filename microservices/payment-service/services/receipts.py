"""One durable completion per sandbox payment, across webhook and API retries."""
import hmac
import json
import logging
import os
from datetime import datetime, timezone
from fastapi import HTTPException
from sqlalchemy import select
from database.connection import SessionLocal
from models.payment import Payment, PaymentOutbox, StripeEvent


def transition(db, payment, status, event_id):
    if payment.status == "PAID":
        return "PAID"
    if status == "PAID":
        db.flush()
        db.add(PaymentOutbox(payment_id=payment.id, event_id=event_id))
    payment.status = status
    return status


def first_delivery(db, event, payment):
    # Called under the payment row lock, within the status/outbox transaction.
    if db.get(StripeEvent, event.id) is not None:
        return False
    db.add(StripeEvent(event_id=event.id, payment_id=payment.id))
    return True


def receive_intent(event):
    intent = event.data.object
    meta = intent.metadata
    if getattr(meta, "integration", None) != "istad_elements":
        return
    with SessionLocal.begin() as db:
        payment = db.scalar(select(Payment).filter_by(provider="STRIPE",
            provider_reference=intent.id).with_for_update())
        if payment is None:
            raise HTTPException(503, "Payment record not available yet")
        if (event.livemode is not False or intent.livemode is not False
                or not intent.id.startswith("pi_") or meta.order_id != payment.order_id
                or intent.currency != payment.currency.lower() or intent.amount != payment.amount_minor):
            raise HTTPException(409, "Mismatched receipt")
        if not first_delivery(db, event, payment) or payment.status in ("PAID", "CANCELLED"):
            return
        if event.type == "payment_intent.succeeded":
            if intent.status != "succeeded" or intent.amount_received != payment.amount_minor:
                raise HTTPException(409, "Incomplete payment")
            transition(db, payment, "PAID", event.id)
        elif event.type == "payment_intent.payment_failed":
            transition(db, payment, "FAILED", event.id)
        elif event.type == "payment_intent.canceled":
            transition(db, payment, "CANCELLED", event.id)


def receive(event):
    if event.type in {"payment_intent.succeeded", "payment_intent.payment_failed", "payment_intent.canceled"}:
        return receive_intent(event)
    if event.type not in {"checkout.session.completed", "checkout.session.async_payment_succeeded",
                          "checkout.session.expired", "checkout.session.async_payment_failed"}:
        return
    session = event.data.object
    if getattr(session, "client_reference_id", None) in (None, "TEST-001"):
        return
    with SessionLocal.begin() as db:
        payment = db.scalar(select(Payment).filter_by(provider="STRIPE",
                            provider_reference=session.id).with_for_update())
        if payment is None:
            raise HTTPException(503, "Payment record not available yet")
        if (event.livemode is not False or session.livemode is not False
                or not session.id.startswith("cs_test_") or session.mode != "payment"
                or session.client_reference_id != payment.order_id
                or session.amount_total != payment.amount_minor
                or session.currency != payment.currency.lower()):
            raise HTTPException(409, "Mismatched receipt")
        if not first_delivery(db, event, payment):
            return
        if event.type == "checkout.session.expired" and session.status == "expired":
            transition(db, payment, "EXPIRED", event.id)
        elif event.type == "checkout.session.async_payment_failed":
            transition(db, payment, "FAILED", event.id)
        elif session.status == "complete" and session.payment_status == "paid":
            transition(db, payment, "PAID", event.id)


def send_one(producer, key):
    with SessionLocal.begin() as db:
        item = db.scalar(select(PaymentOutbox).where(PaymentOutbox.sent_at.is_(None))
                         .limit(1).with_for_update(skip_locked=True))
        if item is None:
            return False
        payment = db.get(Payment, item.payment_id)
        if payment.status != "PAID" or payment.provider not in ("STRIPE", "BAKONG"):
            raise ValueError("Unexpected settlement source")
        source = "stripe_sandbox" if payment.provider == "STRIPE" else "bakong_khqr"
        payload = json.dumps(dict(type="payment.completed", source=source,
            paymentId=str(payment.id), orderId=payment.order_id, amountMinor=payment.amount_minor,
            currency=payment.currency), separators=(",", ":")).encode()
        signature = hmac.digest(key, payload, "sha256")
        producer.send("payment.completed.sandbox", key=payment.order_id.encode(), value=payload,
                      headers=[("payment-signature", signature)]).get(timeout=12)
        item.sent_at = datetime.now(timezone.utc)
        return True


def relay(stop):
    from kafka import KafkaProducer
    key = os.environ["PAYMENT_EVENT_KEY"].encode()
    producer = None
    try:
        while not stop.is_set():
            try:
                if not producer:
                    producer = KafkaProducer(bootstrap_servers=os.environ["KAFKA_BOOTSTRAP_SERVERS"].split(","),
                                             acks="all", max_block_ms=8000)
                if not send_one(producer, key):
                    stop.wait(2)
            except Exception as error:
                logging.warning("Payment relay retry (%s)", type(error).__name__)
                stop.wait(5)
    finally:
        if producer:
            producer.close(timeout=3)
