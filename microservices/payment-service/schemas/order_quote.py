from decimal import Decimal
from typing import Literal
from uuid import UUID
from pydantic import BaseModel, Field


class OrderQuote(BaseModel):
    orderId: UUID
    totalAmount: Decimal = Field(gt=0, decimal_places=2, max_digits=15)
    currency: Literal["USD"]
    orderStatus: Literal["PENDING", "PAID"]
