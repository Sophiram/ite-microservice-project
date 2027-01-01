from datetime import datetime
from typing import Literal
from uuid import UUID

from pydantic import BaseModel, Field, ConfigDict


PaymentProvider = Literal["BAKONG", "STRIPE"]

PaymentCurrency = Literal["KHR", "USD"]

PaymentStatus = Literal[
    "CREATED",
    "PENDING",
    "PAID",
    "FAILED",
    "EXPIRED",
    "CANCELLED"
]


class CreatePaymentRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    order_id: str = Field(
        min_length=1,
        max_length=100
    )

    provider: PaymentProvider


class PaymentResponse(BaseModel):

    model_config = ConfigDict(from_attributes=True)

    id: UUID
    order_id: str
    provider: PaymentProvider
    amount_minor: int
    currency: PaymentCurrency
    status: PaymentStatus
    provider_reference: str | None = None
    created_at: datetime
    updated_at: datetime

class CheckoutResult(BaseModel):
    id: UUID
    status: PaymentStatus
    sandbox: Literal[True]
    checkout_url: str | None = None
    client_secret: str | None = None
    publishable_key: str | None = None
    ui_mode: str | None = None
    order_id: str | None = None
    provider: PaymentProvider | None = None
    amount_minor: int | None = None
    currency: PaymentCurrency | None = None
    provider_reference: str | None = None
    expires_at: datetime | None = None
    qr_url: str | None = None
    created_at: datetime | None = None
    updated_at: datetime | None = None


class WebhookAck(BaseModel):
    received: bool
    event_type: str
    test_only: bool
