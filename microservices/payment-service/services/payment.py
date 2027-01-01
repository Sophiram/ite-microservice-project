from uuid import UUID

from fastapi import HTTPException
from sqlalchemy.orm import Session
from sqlalchemy.exc import SQLAlchemyError

from repositories.payment_repository import PaymentRepository
from schemas.payment import (
    CreatePaymentRequest,
    PaymentResponse
)


class PaymentService:

    def __init__(self, db: Session):
        self.db = db
        self.repository = PaymentRepository(db)

    def create_payment(
            self,
            data: CreatePaymentRequest
    ) -> PaymentResponse:

        # Temporary classroom test order
        if data.order_id != "TEST-001":
            raise HTTPException(
                status_code=404,
                detail="Test order not found"
            )

        amount_minor = 1000
        currency = "USD"

        try:
            payment = self.repository.create(
                order_id=data.order_id,
                provider=data.provider,
                amount_minor=amount_minor,
                currency=currency
            )

            response = PaymentResponse.model_validate(payment)

            self.db.commit()

            return response

        except SQLAlchemyError as error:
            self.db.rollback()

            raise HTTPException(
                status_code=503,
                detail="Unable to create payment record"
            ) from error

    def get_payment(
            self,
            payment_id: UUID
    ) -> PaymentResponse:

        payment = self.repository.find_by_id(payment_id)

        if payment is None:
            raise HTTPException(
                status_code=404,
                detail="Payment not found"
            )

        return PaymentResponse.model_validate(payment)

    def get_payments_by_order(
            self,
            order_id: str
    ) -> list[PaymentResponse]:

        payments = self.repository.find_by_order_id(order_id)

        return [
            PaymentResponse.model_validate(payment)
            for payment in payments
        ]