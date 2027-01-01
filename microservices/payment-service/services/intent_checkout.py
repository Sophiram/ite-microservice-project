"""Storefront Payment Element integration. Only test-mode PaymentIntents."""
import os
from datetime import datetime, timezone

import stripe
from fastapi import HTTPException
from sqlalchemy import select, text

from models.payment import Payment, BakongQrSession
from services.receipts import transition
from services.stripe_service import StripeService


def active_attempt(db, order_id, provider, mode):
    # Same transaction lock as BakongCheckout.open and HostedCheckout.open.
    if db.get_bind().dialect.name == "postgresql":
        db.execute(text("select pg_advisory_xact_lock(hashtext(:id))"), {"id": order_id})
    rows = db.scalars(select(Payment).where(Payment.order_id == order_id)
                      .order_by(Payment.created_at.desc()).with_for_update()).all()
    if any(row.status == "PAID" for row in rows):
        raise HTTPException(409, "Order already paid")
    for row in rows:
        if row.provider == "BAKONG" and row.status == "PENDING":
            qr = db.get(BakongQrSession, row.id)
            if qr and qr.expires_at.replace(tzinfo=timezone.utc) <= datetime.now(timezone.utc):
                row.status = "EXPIRED"
                continue
        intent = (row.provider_reference or "").startswith("pi_")
        if row.status not in ("CREATED", "PENDING") and not (intent and row.status == "FAILED"):
            continue
        if row.provider == provider == "STRIPE" and intent and mode != "elements":
            raise HTTPException(409, {"code": "active_checkout", "mode": "elements"})
        if row.provider != provider:
            raise HTTPException(409, "Resume the existing payment first")
    return rows


def intent_status(intent):
    if intent.status == "succeeded":
        if intent.amount_received != intent.amount:
            raise HTTPException(409, "Incomplete payment")
        return "PAID"
    if intent.status == "canceled":
        return "CANCELLED"
    if intent.status == "requires_payment_method" and intent.last_payment_error:
        return "FAILED"
    return "PENDING"


def open_intent(db, shopper, quote, rows, verify=False):
    if os.getenv("STRIPE_STORE_SANDBOX") != "1":
        raise HTTPException(503, "Stripe sandbox disabled")
    order_id = str(quote.orderId)
    amount = int(quote.totalAmount * 100)
    public = os.getenv("STRIPE_PUBLISHABLE_KEY", "")
    if not verify and not public.startswith("pk_test_"):
        raise HTTPException(503, "Stripe test publishable key missing")
    metadata = {"order_id": order_id, "customer_id": str(shopper.owner), "integration": "istad_elements"}
    record = next((r for r in rows if r.provider == "STRIPE" and
                   (r.provider_reference or "").startswith("pi_")), None)
    api = StripeService().get_client().v1.payment_intents
    try:
        if record and (verify or record.status != "CANCELLED"):
            intent = api.retrieve(record.provider_reference)
            if record.amount_minor != amount or record.provider_reference != intent.id:
                raise HTTPException(409, "Order changed")
        else:
            if verify or quote.orderStatus != "PENDING":
                raise HTTPException(409, "No pending checkout")
            intent = api.create({
                "amount": amount, "currency": quote.currency.lower(),
                "automatic_payment_methods": {"enabled": True}, "metadata": metadata,
            }, options={"idempotency_key": f"istad-elements-{order_id}-{len(rows)}"})
            record = Payment(order_id=order_id, amount_minor=amount, currency=quote.currency,
                             provider="STRIPE", provider_reference=intent.id)
            db.add(record)
    except stripe.InvalidRequestError as exc:
        reason = "Amount below Stripe minimum" if exc.code == "amount_too_small" else "Invalid Stripe request"
        raise HTTPException(422, reason) from exc
    except stripe.StripeError as exc:
        raise HTTPException(502, "Stripe test service unavailable") from exc
    if (intent.livemode is not False or intent.amount != amount or intent.currency != quote.currency.lower()
            or any(getattr(intent.metadata, k, None) != v for k, v in metadata.items())):
        raise HTTPException(409, "Mismatched Stripe payment")
    status = transition(db, record, intent_status(intent), "verify:" + intent.id)
    db.commit()
    result = dict(id=str(record.id), status=status, sandbox=True)
    if not verify and status in ("PENDING", "FAILED") and intent.status in (
            "requires_payment_method", "requires_confirmation", "requires_action"):
        result.update(ui_mode="elements", client_secret=intent.client_secret, publishable_key=public)
    return result
