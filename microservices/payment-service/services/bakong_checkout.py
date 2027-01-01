"""Authenticated Bakong KHQR order checkout with PostgreSQL persistence and MD5 verification."""
from datetime import datetime, timedelta, timezone
from decimal import Decimal
import os
from uuid import UUID

from fastapi import HTTPException
from sqlalchemy import select, text

from khqr.generate import generate as generate_qr_image, generate_payload, get_md5
from models.payment import BakongQrSession, Payment
from services.bakong import BakongService
from services.payment_verifier import verify_payment
from services.receipts import transition

BAKONG_TTL = timedelta(minutes=5)


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


def _normalize_dt(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt


class BakongCheckout:
    def __init__(self, db, shopper):
        self.db = db
        self.shopper = shopper

    def _account_id(self) -> str:
        account = os.getenv("BAKONG_ACCOUNT_ID") or "sorn_sophiram@bkrt"
        return account.strip()[:32]

    def _merchant_name(self) -> str:
        return (os.getenv("BAKONG_MERCHANT_NAME") or "ISTAD Market").strip()[:25]

    def _serialize(self, payment: Payment, qr_session: BakongQrSession | None) -> dict:
        return {
            "id": str(payment.id),
            "order_id": payment.order_id,
            "provider": payment.provider,
            "amount_minor": payment.amount_minor,
            "currency": payment.currency,
            "status": payment.status,
            "provider_reference": payment.provider_reference,
            "expires_at": _normalize_dt(qr_session.expires_at).isoformat() if qr_session else None,
            "qr_url": f"/api/payments/{payment.id}/qr" if qr_session else None,
            "created_at": payment.created_at.isoformat() if payment.created_at else None,
            "updated_at": payment.updated_at.isoformat() if payment.updated_at else None,
            "sandbox": True,
        }

    def _expire_if_needed(self, payment: Payment, qr_session: BakongQrSession | None) -> None:
        if (
            payment.status == "PENDING"
            and qr_session is not None
            and _normalize_dt(qr_session.expires_at) <= _utc_now()
        ):
            payment.status = "EXPIRED"
            self.db.flush()

    def open(self, order_id: str) -> dict:
        quote = self.shopper.order(order_id)
        order_id = str(quote.orderId)
        if quote.orderStatus != "PENDING":
            raise HTTPException(409, "Order is no longer pending")

        amount_decimal = Decimal(str(quote.totalAmount))
        amount_minor = int((amount_decimal * 100).to_integral_value())

        if self.db.get_bind().dialect.name == "postgresql":
            self.db.execute(text("select pg_advisory_xact_lock(hashtext(:id))"), {"id": order_id})

        existing_payments = list(
            self.db.scalars(
                select(Payment)
                .where(Payment.order_id == order_id)
                .order_by(Payment.created_at.desc())
            ).all()
        )
        for existing in existing_payments:
            if existing.status == "PAID":
                raise HTTPException(409, "Order already paid")
            if existing.provider == "BAKONG" and existing.status == "PENDING":
                qr_session = self.db.get(BakongQrSession, existing.id)
                self._expire_if_needed(existing, qr_session)
                if existing.status == "PENDING" and qr_session and qr_session.receiver_account == self._account_id():
                    self.db.commit()
                    return self._serialize(existing, qr_session)
                if existing.status == "PENDING":
                    existing.status = "EXPIRED"
                    self.db.flush()

        account_id = self._account_id()
        bill_number = order_id.replace("-", "")[:24]
        payload = generate_payload(
            account_id=account_id,
            currency=quote.currency,
            amount=amount_decimal,
            merchant_name=self._merchant_name(),
            bill_number=bill_number,
            expires_in_minutes=5,
        )
        md5 = get_md5(payload)

        payment = Payment(
            order_id=order_id,
            provider="BAKONG",
            amount_minor=amount_minor,
            currency=quote.currency,
            status="PENDING",
            provider_reference=md5,
        )
        self.db.add(payment)
        self.db.flush()

        qr_session = BakongQrSession(
            payment_id=payment.id,
            qr_payload=payload,
            qr_md5=md5,
            receiver_account=account_id,
            expires_at=_utc_now() + BAKONG_TTL,
        )
        self.db.add(qr_session)
        self.db.commit()
        self.db.refresh(payment)
        return self._serialize(payment, qr_session)

    def _load_owned(self, payment_id: UUID, lock: bool = False) -> tuple[Payment, BakongQrSession | None]:
        stmt = select(Payment).where(Payment.id == payment_id)
        if lock:
            stmt = stmt.with_for_update()
        payment = self.db.scalar(stmt)
        if payment is None:
            raise HTTPException(404, "Payment not found")
        self.shopper.order(payment.order_id)
        qr_session = self.db.get(BakongQrSession, payment.id) if payment.provider == "BAKONG" else None
        return payment, qr_session

    def get_status(self, payment_id: UUID) -> dict:
        payment, qr_session = self._load_owned(payment_id, lock=True)
        self._expire_if_needed(payment, qr_session)
        self.db.commit()
        return self._serialize(payment, qr_session)

    def get_qr_image(self, payment_id: UUID) -> bytes:
        payment, qr_session = self._load_owned(payment_id, lock=False)
        if payment.provider != "BAKONG" or qr_session is None:
            raise HTTPException(404, "KHQR image is only available for Bakong payments")
        self._expire_if_needed(payment, qr_session)
        if payment.status != "PENDING":
            self.db.commit()
            raise HTTPException(409, f"Payment is {payment.status}")
        return generate_qr_image(qr_session.qr_payload)

    async def verify(self, order_id: str) -> dict:
        quote = self.shopper.order(order_id)
        order_id = str(quote.orderId)
        payments = list(
            self.db.scalars(
                select(Payment)
                .where(Payment.order_id == order_id, Payment.provider == "BAKONG")
                .order_by(Payment.created_at.desc())
            ).all()
        )
        if not payments:
            raise HTTPException(404, "Bakong checkout not found")

        payment = payments[0]
        self.db.refresh(payment, with_for_update=True)
        qr_session = self.db.get(BakongQrSession, payment.id)
        if payment.status == "PAID":
            self.db.commit()
            return self._serialize(payment, qr_session)

        self._expire_if_needed(payment, qr_session)
        if payment.status != "PENDING" or qr_session is None:
            self.db.commit()
            return self._serialize(payment, qr_session)

        bakong = BakongService()
        if not bakong.base_url or not bakong.token:
            self.db.commit()
            return self._serialize(payment, qr_session)

        response = await bakong.post("check_transaction_by_md5", {"md5": qr_session.qr_md5})
        data = response.get("data") if isinstance(response, dict) else None
        if response.get("responseCode") == 0 and isinstance(data, dict):
            expected_amount = Decimal(payment.amount_minor) / Decimal(100)
            ok = verify_payment(
                expected_account=qr_session.receiver_account,
                expected_currency=payment.currency,
                expected_amount=expected_amount,
                receiver_account=str(data.get("toAccountId") or ""),
                currency=str(data.get("currency") or "").upper(),
                amount=Decimal(str(data.get("amount") or "0")),
            )
            if ok:
                transition(self.db, payment, "PAID", f"bakong:{qr_session.qr_md5}")

        self.db.commit()
        self.db.refresh(payment)
        return self._serialize(payment, qr_session)
