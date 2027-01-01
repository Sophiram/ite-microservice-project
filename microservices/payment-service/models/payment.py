from datetime import datetime
from uuid import UUID, uuid4

from sqlalchemy import (
    String,
    BigInteger,
    DateTime,
    Uuid,
    CheckConstraint,
    UniqueConstraint,
    func
)
from sqlalchemy.orm import Mapped, mapped_column

from database.connection import Base


class Payment(Base):

    __tablename__ = "payments"

    __table_args__ = (
        CheckConstraint("amount_minor > 0"),
        CheckConstraint("provider IN ('BAKONG', 'STRIPE')"),
        CheckConstraint("currency IN ('KHR', 'USD')"),
        CheckConstraint(
            "status IN ('CREATED', 'PENDING', 'PAID', "
            "'FAILED', 'EXPIRED', 'CANCELLED')"
        ),
        UniqueConstraint(
            "provider",
            "provider_reference",
            name="uq_provider_reference"
        ),
    )

    id: Mapped[UUID] = mapped_column(
        Uuid,
        primary_key=True,
        default=uuid4
    )

    order_id: Mapped[str] = mapped_column(
        String(100),
        nullable=False,
        index=True
    )

    provider: Mapped[str] = mapped_column(
        String(20),
        nullable=False
    )

    amount_minor: Mapped[int] = mapped_column(
        BigInteger,
        nullable=False
    )

    currency: Mapped[str] = mapped_column(
        String(3),
        nullable=False
    )

    status: Mapped[str] = mapped_column(
        String(20),
        nullable=False,
        server_default="PENDING"
    )

    provider_reference: Mapped[str | None] = mapped_column(
        String(255),
        nullable=True
    )

    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        server_default=func.now()
    )

    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        server_default=func.now(),
        onupdate=func.now()
    )

class PaymentOutbox(Base):
    __tablename__ = "payment_outbox"
    payment_id: Mapped[UUID] = mapped_column(Uuid, primary_key=True)
    event_id: Mapped[str] = mapped_column(String(255), unique=True)
    sent_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class BakongQrSession(Base):
    __tablename__ = "bakong_qr_sessions"
    payment_id: Mapped[UUID] = mapped_column(Uuid, primary_key=True)
    qr_payload: Mapped[str] = mapped_column(String(1024), nullable=False)
    qr_md5: Mapped[str] = mapped_column(String(64), nullable=False, index=True)
    receiver_account: Mapped[str] = mapped_column(String(64), nullable=False)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)


class StripeEvent(Base):
    __tablename__ = "stripe_events"
    event_id: Mapped[str] = mapped_column(String(255), primary_key=True)
    payment_id: Mapped[UUID] = mapped_column(Uuid, nullable=False)
    received_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())
