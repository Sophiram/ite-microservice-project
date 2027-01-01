"""Local invariants without creating or confirming a Stripe payment."""
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch
from uuid import uuid4

os.environ.setdefault("DATABASE_URL", "sqlite+pysqlite:///:memory:")

from fastapi import HTTPException
from sqlalchemy import create_engine, select
from sqlalchemy.orm import sessionmaker

from database.connection import Base
from models.payment import Payment, PaymentOutbox, StripeEvent
from services.intent_checkout import active_attempt, intent_status
from services.receipts import receive


class IntentGuardTests(unittest.TestCase):
    def setUp(self):
        engine = create_engine("sqlite+pysqlite:///:memory:")
        self.addCleanup(engine.dispose)
        Base.metadata.create_all(engine)
        self.sessions = sessionmaker(engine)
        self.order = str(uuid4())
        self.ref = "pi_" + uuid4().hex
        with self.sessions.begin() as db:
            db.add(Payment(order_id=self.order, amount_minor=1700, currency="USD",
                           provider="STRIPE", provider_reference=self.ref))
        self.intent = SimpleNamespace(id=self.ref, amount=1700, currency="usd", livemode=False,
            metadata=SimpleNamespace(order_id=self.order, integration="istad_elements"))
        self.event = SimpleNamespace(id="evt_" + uuid4().hex, livemode=False,
            type="payment_intent.payment_failed", data=SimpleNamespace(object=self.intent))
        local = patch("services.receipts.SessionLocal", self.sessions)
        local.start()
        self.addCleanup(local.stop)

    def test_decline_replay_is_one_event_without_outbox(self):
        receive(self.event)
        receive(self.event)
        with self.sessions() as db:
            self.assertEqual(db.scalar(select(Payment)).status, "FAILED")
            self.assertEqual(len(db.scalars(select(StripeEvent)).all()), 1)
            self.assertIsNone(db.scalar(select(PaymentOutbox)))

    def test_reject_wrong_order_or_amount(self):
        for values in ({"amount": 1}, {"currency": "eur"}, {"livemode": True},
                       {"metadata": SimpleNamespace(integration="istad_elements", order_id=str(uuid4()))}):
            with self.subTest(values=values), patch.multiple(self.intent, **values):
                with self.assertRaises(HTTPException) as result:
                    receive(self.event)
                self.assertEqual(result.exception.status_code, 409)
        with self.sessions() as db:
            self.assertIsNone(db.scalar(select(StripeEvent)))
            self.assertEqual(db.scalar(select(Payment)).status, "PENDING")

    def test_active_intent_excludes_another_provider_or_mode(self):
        with self.sessions() as db:
            for provider, mode in [("BAKONG", "elements"), ("STRIPE", "hosted_page")]:
                with self.assertRaises(HTTPException) as result:
                    active_attempt(db, self.order, provider, mode)
                self.assertEqual(result.exception.status_code, 409)
            rows = active_attempt(db, self.order, "STRIPE", "elements")
            self.assertEqual(rows[0].provider_reference, self.ref)

    def test_authentication_and_processing_are_pending(self):
        for status in ("requires_action", "processing", "requires_confirmation"):
            self.assertEqual(intent_status(SimpleNamespace(status=status)), "PENDING")
