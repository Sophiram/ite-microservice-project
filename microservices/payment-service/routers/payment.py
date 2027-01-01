from uuid import UUID
from fastapi import APIRouter, Depends, status
from sqlalchemy.orm import Session
from database.connection import get_db
from core.stripe_demo_auth import require_demo_key
from schemas.payment import (
    CreatePaymentRequest,
    PaymentResponse
)
from services.payment import PaymentService


router = APIRouter(
    prefix="/api/v1/payments",
    tags=["Payment"],
    dependencies=[Depends(require_demo_key)]
)


@router.post(
    "",
    response_model=PaymentResponse,
    status_code=status.HTTP_201_CREATED
)
def create_payment(
        data: CreatePaymentRequest,
        db: Session = Depends(get_db)
):
    service = PaymentService(db)
    return service.create_payment(data)


@router.get(
    "/{payment_id}",
    response_model=PaymentResponse
)
def get_payment(
        payment_id: UUID,
        db: Session = Depends(get_db)
):
    service = PaymentService(db)
    return service.get_payment(payment_id)


@router.get(
    "/orders/{order_id}",
    response_model=list[PaymentResponse]
)
def get_payments_by_order(
        order_id: str,
        db: Session = Depends(get_db)
):
    service = PaymentService(db)
    return service.get_payments_by_order(order_id)
