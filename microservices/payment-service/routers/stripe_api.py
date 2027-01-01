import os
from fastapi import APIRouter, Depends, Header, HTTPException, Request
from core.stripe_demo_auth import require_demo_key
from schemas.stripe import StripeCheckoutRequest, StripeCheckoutResponse, StripeCheckoutStatusResponse
from services.stripe_service import StripeService

router = APIRouter(prefix="/api/v1/stripe", tags=["Stripe"])
service = StripeService()

# Temporary server-owned classroom fixture. Replace with the authorized
# Spring Boot Order Service when implementing Part 3. Never accept amount
# or order ownership from the browser.
DEMO_ORDER_TOTALS = {"TEST-001": 1000}


@router.post("/checkout-session", response_model=StripeCheckoutResponse,
             dependencies=[Depends(require_demo_key)])
def create_session(data: StripeCheckoutRequest):
    amount = DEMO_ORDER_TOTALS.get(data.order_id)
    if amount is None:
        raise HTTPException(404, "Unknown classroom test order")
    return service.create_checkout_session(data.order_id, amount, data.ui_mode)


@router.get("/checkout-session/{session_id}", response_model=StripeCheckoutStatusResponse,
            dependencies=[Depends(require_demo_key)])
def retrieve_session(session_id: str):
    return service.retrieve_checkout_session(session_id)


@router.post("/webhook")
async def webhook(request: Request, stripe_signature: str | None = Header(None)):
    if os.getenv("STRIPE_STORE_SANDBOX") != "1" and os.getenv("STRIPE_DEMO_ENABLED", "").lower() != "true":
        raise HTTPException(503, "Stripe classroom demo is disabled")
    payload = await request.body()
    event = service.verify_webhook(payload, stripe_signature or "")
    if os.getenv("STRIPE_STORE_SANDBOX") == "1":
        from fastapi.concurrency import run_in_threadpool
        from services.receipts import receive
        await run_in_threadpool(receive, event)
    return {"received": True, "event_type": event.type, "test_only": True}
