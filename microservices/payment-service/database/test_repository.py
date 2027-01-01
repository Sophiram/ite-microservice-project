from database.connection import SessionLocal
from repositories.payment_repository import PaymentRepository


with SessionLocal() as db:

    repository = PaymentRepository(db)

    try:
        payment = repository.create(
            order_id="TEST-001",
            provider="STRIPE",
            amount_minor=1000,
            currency="USD"
        )

        print("Payment ID:", payment.id)
        print("Status:", payment.status)

        updated = repository.update_status(
            payment.id,
            "EXPIRED"
        )

        print("Updated status:", updated.status)

    finally:
        db.rollback()