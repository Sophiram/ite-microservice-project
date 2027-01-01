"""Authenticated order checkout (Bakong KHQR & Stripe Sandbox). No production fulfillment."""
from typing import Literal
from uuid import UUID

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, Response
from pydantic import BaseModel
from sqlalchemy import select, text

from database.connection import get_db
from models.payment import Payment
from routers.stripe_api import webhook as stripe_webhook_handler
from schemas.payment import CreatePaymentRequest, PaymentResponse
from schemas.stripe import StripeUIMode
from services.bakong_checkout import BakongCheckout
from schemas.payment import CheckoutResult, WebhookAck
from services.intent_checkout import active_attempt, open_intent
from services.hosted_checkout import HostedCheckout
from services.store_client import Shopper

router = APIRouter(prefix="/api/payments", tags=["Order checkout"])


def resolve_shopper(authorization: str = Header("")) -> Shopper:
    if not authorization.startswith("Bearer "):
        raise HTTPException(401, "Sign in required")
    return Shopper(authorization)


@router.get("/orders/{order_id}", response_model=list[PaymentResponse])
def history(order_id: UUID, shopper: Shopper = Depends(resolve_shopper), db=Depends(get_db)):
    shopper.order(str(order_id))
    return list(
        db.scalars(
            select(Payment)
            .where(Payment.order_id == str(order_id))
            .order_by(Payment.created_at.desc())
        ).all()
    )


class StoreRequest(CreatePaymentRequest):
    ui_mode: StripeUIMode = "elements"


@router.post("", response_model=CheckoutResult, response_model_exclude_unset=True)
def start(data: StoreRequest, response: Response, shopper: Shopper = Depends(resolve_shopper), db=Depends(get_db)):
    response.headers["Cache-Control"] = "no-store"
    quote = shopper.order(data.order_id)
    if quote.orderStatus != "PENDING":
        raise HTTPException(409, "Order is no longer pending")
    rows = active_attempt(db, str(quote.orderId), data.provider, data.ui_mode)
    resume_session = any(row.provider == "STRIPE" and row.status == "PENDING"
                         and (row.provider_reference or "").startswith("cs_test_") for row in rows)
    if data.provider == "STRIPE" and data.ui_mode == "elements" and not resume_session:
        return open_intent(db, shopper, quote, rows)
    if data.provider == "BAKONG":
        return BakongCheckout(db, shopper).open(data.order_id)
    if data.provider == "STRIPE":
        return HostedCheckout(db, shopper).open(data.order_id, ui_mode=data.ui_mode)
    raise HTTPException(400, "Unsupported payment provider")


@router.get("/{payment_id}")
def get_payment(payment_id: UUID, shopper: Shopper = Depends(resolve_shopper), db=Depends(get_db)):
    return BakongCheckout(db, shopper).get_status(payment_id)


@router.get("/{payment_id}/qr")
def get_payment_qr(payment_id: UUID, shopper: Shopper = Depends(resolve_shopper), db=Depends(get_db)):
    png_bytes = BakongCheckout(db, shopper).get_qr_image(payment_id)
    return Response(content=png_bytes, media_type="image/png", headers={"Cache-Control": "no-store"})


@router.post("/{order_id}/verify", response_model=CheckoutResult, response_model_exclude_unset=True)
async def verify(
    order_id: UUID,
    provider: Literal["BAKONG", "STRIPE"] | None = Query(None),
    shopper: Shopper = Depends(resolve_shopper),
    db=Depends(get_db),
):
    latest = db.scalar(
        select(Payment)
        .where(Payment.order_id == str(order_id))
        .order_by(Payment.created_at.desc())
    )
    target_provider = provider or (latest.provider if latest else "STRIPE")
    if target_provider == "BAKONG":
        return await BakongCheckout(db, shopper).verify(str(order_id))
    quote = shopper.order(str(order_id))
    if db.get_bind().dialect.name == "postgresql":
        db.execute(text("select pg_advisory_xact_lock(hashtext(:id))"), {"id": str(order_id)})
    stripe_rows = db.scalars(select(Payment).where(Payment.order_id == str(order_id),
        Payment.provider == "STRIPE").order_by(Payment.created_at.desc()).with_for_update()).all()
    if stripe_rows and (stripe_rows[0].provider_reference or "").startswith("pi_"):
        from fastapi.concurrency import run_in_threadpool
        return await run_in_threadpool(open_intent, db, shopper, quote, stripe_rows, True)
    return HostedCheckout(db, shopper).open(str(order_id), verify_only=True)


@router.post("/webhooks/stripe", response_model=WebhookAck)
async def stripe_webhook_alias(request: Request, stripe_signature: str | None = Header(None)):
    return await stripe_webhook_handler(request=request, stripe_signature=stripe_signature)
