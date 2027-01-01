from datetime import datetime, timedelta, timezone
from decimal import Decimal
import hmac
import json
import os
import unittest
from unittest.mock import AsyncMock, MagicMock, patch
from uuid import uuid4

from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

os.environ.setdefault("DATABASE_URL", "sqlite+pysqlite:///:memory:")

from database.connection import Base, get_db  # noqa: E402
from main import app  # noqa: E402
from models.payment import BakongQrSession, Payment, PaymentOutbox  # noqa: E402
from routers.store_checkout import resolve_shopper  # noqa: E402
from schemas.order_quote import OrderQuote  # noqa: E402
from services.receipts import send_one  # noqa: E402


class _FakeShopper:
    def __init__(self, order_id: str, total: Decimal = Decimal("17.00"), status: str = "PENDING"):
        self.owner = uuid4()
        self._order_id = order_id
        self._total = total
        self._status = status

    def order(self, order_id: str) -> OrderQuote:
        return OrderQuote(
            orderId=order_id,
            totalAmount=self._total,
            currency="USD",
            orderStatus=self._status,
        )


class BakongCheckoutTests(unittest.TestCase):
    def setUp(self):
        self.engine = create_engine(
            "sqlite+pysqlite:///:memory:",
            connect_args={"check_same_thread": False},
            poolclass=StaticPool,
        )
        Base.metadata.create_all(bind=self.engine)
        self.Session = sessionmaker(bind=self.engine, autoflush=False, expire_on_commit=False)
        self.order_id = str(uuid4())
        self.shopper = _FakeShopper(self.order_id)

        def override_db():
            db = self.Session()
            try:
                yield db
            finally:
                db.close()

        app.dependency_overrides[get_db] = override_db
        app.dependency_overrides[resolve_shopper] = lambda: self.shopper
        self.client = TestClient(app)

    def tearDown(self):
        app.dependency_overrides.clear()
        Base.metadata.drop_all(bind=self.engine)
        self.engine.dispose()

    def test_bakong_checkout_qr_and_verify_publishes_outbox(self):
        # 1. Start Bakong checkout
        res = self.client.post("/api/payments", json={"order_id": self.order_id, "provider": "BAKONG"})
        self.assertEqual(res.status_code, 200, res.text)
        body = res.json()
        self.assertEqual(body["provider"], "BAKONG")
        self.assertEqual(body["status"], "PENDING")
        self.assertEqual(body["amount_minor"], 1700)
        payment_id = body["id"]
        md5 = body["provider_reference"]
        self.assertTrue(md5)

        # 2. Fetch KHQR PNG image
        qr_res = self.client.get(f"/api/payments/{payment_id}/qr")
        self.assertEqual(qr_res.status_code, 200)
        self.assertEqual(qr_res.headers["content-type"], "image/png")
        self.assertTrue(qr_res.content.startswith(b"\x89PNG"))

        # 3. Verify payment via mocked Bakong check_transaction_by_md5
        with self.Session() as db:
            expected_account = db.get(BakongQrSession, __import__("uuid").UUID(payment_id)).receiver_account
        with patch("services.bakong_checkout.BakongService") as MockBakong:
            inst = MockBakong.return_value
            inst.base_url = "https://api-bakong.nbc.gov.kh"
            inst.token = "test-token"
            inst.post = AsyncMock(
                return_value={
                    "responseCode": 0,
                    "data": {
                        "toAccountId": expected_account,
                        "currency": "USD",
                        "amount": "17.00",
                    },
                }
            )
            verify_res = self.client.post(f"/api/payments/{self.order_id}/verify?provider=BAKONG")
        self.assertEqual(verify_res.status_code, 200, verify_res.text)
        self.assertEqual(verify_res.json()["status"], "PAID")

        # 4. Outbox row exists and send_one emits Kafka event with bakong_khqr source
        with self.Session() as db:
            outbox = db.query(PaymentOutbox).filter_by(payment_id=payment_id if hasattr(payment_id, "hex") else __import__("uuid").UUID(payment_id)).one()
            self.assertEqual(outbox.event_id, f"bakong:{md5}")

        fake_producer = MagicMock()
        fake_future = MagicMock()
        fake_producer.send.return_value = fake_future
        key = b"0123456789abcdef0123456789abcdef"

        with patch("services.receipts.SessionLocal", self.Session):
            sent = send_one(fake_producer, key)
        self.assertTrue(sent)
        fake_producer.send.assert_called_once()
        topic = fake_producer.send.call_args.args[0]
        kwargs = fake_producer.send.call_args.kwargs
        self.assertEqual(topic, "payment.completed.sandbox")
        payload = json.loads(kwargs["value"].decode())
        self.assertEqual(payload["type"], "payment.completed")
        self.assertEqual(payload["source"], "bakong_khqr")
        self.assertEqual(payload["orderId"], self.order_id)
        self.assertEqual(payload["amountMinor"], 1700)
        expected_sig = hmac.digest(key, kwargs["value"], "sha256")
        self.assertEqual(kwargs["headers"], [("payment-signature", expected_sig)])

    def test_bakong_expired_session_transitions_to_expired(self):
        res = self.client.post("/api/payments", json={"order_id": self.order_id, "provider": "BAKONG"})
        payment_id = __import__("uuid").UUID(res.json()["id"])

        with self.Session() as db:
            qr = db.get(BakongQrSession, payment_id)
            qr.expires_at = datetime.now(timezone.utc) - timedelta(minutes=1)
            db.commit()

        status_res = self.client.get(f"/api/payments/{payment_id}")
        self.assertEqual(status_res.status_code, 200)
        self.assertEqual(status_res.json()["status"], "EXPIRED")

        qr_res = self.client.get(f"/api/payments/{payment_id}/qr")
        self.assertEqual(qr_res.status_code, 409)
