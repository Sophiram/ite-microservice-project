import os
from typing import Any
import stripe
from dotenv import load_dotenv
from fastapi import HTTPException
from stripe import StripeClient
from schemas.stripe import StripeUIMode, StripeCheckoutResponse, StripeCheckoutStatusResponse
from services.stripe_params import build_checkout_params

load_dotenv()


class StripeService:
    def get_client(self) -> StripeClient:
        key = os.getenv("STRIPE_SECRET_KEY", "")
        if not key.startswith("sk_test_"):
            raise HTTPException(503, "Only an authorized Stripe test configuration is permitted")
        return StripeClient(key)

    def build_checkout_params(self, order_id: str, amount_minor: int,
                              ui_mode: StripeUIMode) -> dict[str, Any]:
        return build_checkout_params(
            order_id, amount_minor, ui_mode,
            os.getenv("FRONTEND_URL", "http://localhost:3000"),
        )

    def create_checkout_session(self, order_id: str, amount_minor: int,
                                ui_mode: StripeUIMode) -> StripeCheckoutResponse:
        params: Any = self.build_checkout_params(order_id, amount_minor, ui_mode)
        try:
            session = self.get_client().v1.checkout.sessions.create(params)

        except stripe.StripeError as err:
            print("Stripe Error:", type(err).__name__)
            print("Status Code:", getattr(err, "http_status", None))
            print("Error Code:", getattr(err, "code", None))
            print("Parameter:", getattr(err, "param", None))
            print("UI Mode:", ui_mode)
            raise HTTPException(
                status_code=502,
                detail="Failed to create test Checkout Session"
            ) from err

        if session.livemode is not False:
            raise HTTPException(502, "Live mode is not permitted")
        return StripeCheckoutResponse(
            session_id=session.id, ui_mode=ui_mode,
            checkout_url=getattr(session, "url", None),
            client_secret=getattr(session, "client_secret", None),
        )

    def retrieve_checkout_session(self, session_id: str) -> StripeCheckoutStatusResponse:
        if not session_id.startswith("cs_test_"):
            raise HTTPException(400, "Only test Checkout Session IDs are permitted")
        try:
            session = self.get_client().v1.checkout.sessions.retrieve(session_id)
        except stripe.StripeError as err:
            raise HTTPException(502, "Failed to retrieve test Checkout Session") from err
        if session.livemode is not False:
            raise HTTPException(502, "Live mode is not permitted")
        # Classroom demo only: do not expose any other order's test session.
        if getattr(session, "client_reference_id", None) != "TEST-001":
            raise HTTPException(404, "Classroom test session not found")
        pi = getattr(session, "payment_intent", None)
        return StripeCheckoutStatusResponse(
            session_id=session.id, session_status=session.status,
            payment_status=session.payment_status,
            payment_intent_id=pi if isinstance(pi, str) else getattr(pi, "id", None),
            amount_total=session.amount_total, currency=session.currency,
        )

    def verify_webhook(self, payload: bytes, signature: str) -> stripe.Event:
        secret = os.getenv("STRIPE_WEBHOOK_SECRET")
        if not secret:
            raise HTTPException(503, "Stripe webhook is not configured")
        if not signature:
            raise HTTPException(400, "Stripe signature is missing")
        try:
            event = stripe.Webhook.construct_event(payload, signature, secret)
        except (ValueError, stripe.SignatureVerificationError) as err:
            raise HTTPException(400, "Invalid webhook payload or signature") from err
        if getattr(event, "livemode", None) is not False:
            raise HTTPException(400, "Live mode events are not permitted")
        return event
