import os
from urllib.parse import urlsplit
import stripe
from fastapi import HTTPException
from sqlalchemy import select, text
from models.payment import Payment
from services.stripe_service import StripeService


def validate(session, order_id, amount, owner):
    metadata = session.metadata
    customer = metadata.get("customer_id") if isinstance(metadata, dict) else getattr(metadata, "customer_id", None)
    if (session.livemode is not False or not session.id.startswith("cs_test_")
            or session.mode != "payment" or session.client_reference_id != order_id
            or session.amount_total != amount or session.currency != "usd"
            or customer != str(owner)):
        raise HTTPException(409, "Checkout details do not match this order")


class HostedCheckout:
    def __init__(self, db, shopper):
        self.db = db
        self.shopper = shopper

    def history(self, order_id):
        self.shopper.order(order_id)
        return self.db.scalars(select(Payment).where(Payment.order_id == order_id,
            Payment.provider_reference.like(r"cs\_test\_%", escape="\\")).order_by(Payment.created_at.desc())).all()

    def open(self, order_id, verify_only=False, ui_mode="elements"):
        if os.getenv("STRIPE_STORE_SANDBOX") != "1":
            raise HTTPException(503, "Stripe sandbox unavailable")
        quote = self.shopper.order(order_id)
        order_id = str(quote.orderId)
        if quote.orderStatus != "PENDING":
            raise HTTPException(409, "Order is no longer pending")
        amount = int(quote.totalAmount * 100)
        if self.db.get_bind().dialect.name == "postgresql":
            self.db.execute(text("select pg_advisory_xact_lock(hashtext(:id))"), {"id":order_id})
        history = self.history(order_id)
        record = history[0] if history else None
        if not verify_only and ui_mode != "hosted_page" and not os.getenv("STRIPE_PUBLISHABLE_KEY","").startswith("pk_test_"):
            raise HTTPException(503, "Stripe test publishable key missing")
        service = StripeService()
        api = service.get_client().v1.checkout.sessions
        try:
            session = None
            if record and (verify_only or record.status not in ("EXPIRED", "FAILED")):
                session = api.retrieve(record.provider_reference)
                if session.id != record.provider_reference or record.amount_minor != amount:
                    raise HTTPException(409, "Order changed")
                validate(session, order_id, amount, self.shopper.owner)
                if not verify_only and session.status == "open" and session.ui_mode != ui_mode:
                    raise HTTPException(409, {"code":"active_checkout","mode":session.ui_mode})
            elif verify_only:
                raise HTTPException(404, "Checkout not found")
            if session is None:
                params = service.build_checkout_params(order_id, amount, ui_mode)
                base = os.getenv("FRONTEND_URL", "http://localhost:3000").rstrip("/")
                back = f"{base}/checkout/{order_id}"
                if ui_mode == "hosted_page":
                    params.update(success_url=back+"?returned=1", cancel_url=back)
                else:
                    params["return_url"] = back+"?returned=1"
                params["metadata"]["customer_id"] = str(self.shopper.owner)
                params["line_items"][0]["price_data"]["product_data"]["name"] = "ISTAD Market test order"
                session = api.create(params, options={"idempotency_key":f"market-v2-{order_id}-{len(history)}"})
                record = Payment(order_id=order_id, provider="STRIPE", currency="USD",
                                 amount_minor=amount, provider_reference=session.id)
                self.db.add(record)
        except stripe.AuthenticationError as exc:
            raise HTTPException(502, "Stripe authentication failed") from exc
        except stripe.InvalidRequestError as exc:
            reason = "Amount below Stripe minimum" if exc.code == "amount_too_small" else "Stripe rejected the checkout request"
            raise HTTPException(422, reason) from exc
        except stripe.StripeError as exc:
            raise HTTPException(502, "Stripe could not process this test order") from exc
        validate(session, order_id, amount, self.shopper.owner)
        status = "PENDING"
        if session.status == "complete" and session.payment_status == "paid":
            status = "PAID"
        elif record.status == "FAILED":
            status = "FAILED"
        elif session.status == "expired":
            status = "EXPIRED"
        url = session.url if session.status == "open" and not verify_only else None
        if url and (urlsplit(url).scheme, urlsplit(url).netloc) != ("https", "checkout.stripe.com"):
            raise HTTPException(502, "Unexpected checkout destination")
        from services.receipts import transition
        if getattr(record, "id", None) is not None:
            self.db.refresh(record, with_for_update=True)
        status = transition(self.db, record, status, "verify:" + session.id)
        self.db.commit()
        result = {"id": str(record.id), "status": status, "checkout_url": url, "sandbox": True}
        if not verify_only and session.status == "open" and ui_mode != "hosted_page":
            result.update(client_secret=session.client_secret, ui_mode=ui_mode,
                          publishable_key=os.getenv("STRIPE_PUBLISHABLE_KEY",""))
        return result
