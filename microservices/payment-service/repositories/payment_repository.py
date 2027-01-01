from uuid import UUID

from sqlalchemy import select
from sqlalchemy.orm import Session

from models.payment import Payment


class PaymentRepository:

    def __init__(self, db: Session):
        self.db = db

    def create(
            self,
            order_id: str,
            provider: str,
            amount_minor: int,
            currency: str,
            provider_reference: str | None = None
    ) -> Payment:

        payment = Payment(
            order_id=order_id,
            provider=provider,
            amount_minor=amount_minor,
            currency=currency,
            status="PENDING",
            provider_reference=provider_reference
        )

        self.db.add(payment)
        self.db.flush()
        self.db.refresh(payment)

        return payment

    def find_by_id(self, payment_id: UUID) -> Payment | None:

        return self.db.get(Payment, payment_id)

    def find_by_order_id(self, order_id: str) -> list[Payment]:

        statement = (
            select(Payment)
            .where(Payment.order_id == order_id)
            .order_by(Payment.created_at.desc())
        )

        return list(self.db.scalars(statement).all())

    def find_by_provider_reference(
            self,
            provider: str,
            reference: str
    ) -> Payment | None:

        statement = select(Payment).where(
            Payment.provider == provider,
            Payment.provider_reference == reference
        )

        return self.db.scalars(statement).one_or_none()

    def update_status(
            self,
            payment_id: UUID,
            new_status: str
    ) -> Payment:

        statement = (
            select(Payment)
            .where(Payment.id == payment_id)
            .with_for_update()
        )

        payment = self.db.scalars(statement).one_or_none()

        if payment is None:
            raise ValueError("Payment not found")

        if payment.status == new_status:
            return payment

        allowed_transitions = {
            "CREATED": {"PENDING", "CANCELLED"},
            "PENDING": {"PAID", "FAILED", "EXPIRED", "CANCELLED"}
        }

        if new_status not in allowed_transitions.get(
                payment.status, set()
        ):
            raise ValueError("Invalid payment status transition")

        payment.status = new_status

        self.db.flush()
        self.db.refresh(payment)

        return payment