from typing import Literal
from pydantic import BaseModel, Field


StripeUIMode = Literal[
    "hosted_page",
    "embedded_page",
    "form",
    "elements"
]


class StripeCheckoutRequest(BaseModel):
    order_id: str = Field(min_length=1)
    ui_mode: StripeUIMode = "hosted_page"

class StripeCheckoutResponse(BaseModel):
    session_id: str
    ui_mode: StripeUIMode
    checkout_url: str | None = None
    client_secret: str | None = None


class StripeCheckoutStatusResponse(BaseModel):
    session_id: str
    session_status: str | None = None
    payment_status: str | None = None
    payment_intent_id: str | None = None
    amount_total: int | None = None
    currency: str | None = None