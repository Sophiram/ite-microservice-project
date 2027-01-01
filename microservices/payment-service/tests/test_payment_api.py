import unittest

from uuid import uuid4

from fastapi import FastAPI
from fastapi.testclient import TestClient
from sqlalchemy.orm import Session

from database.connection import get_db
from core.stripe_demo_auth import require_demo_key
from routers.payment import router
from database.connection import Base
from sqlalchemy import create_engine
from sqlalchemy.pool import StaticPool

class TestPaymentAPI(unittest.TestCase):

    def setUp(self):

        engine = create_engine("sqlite+pysqlite:///:memory:", poolclass=StaticPool,
                               connect_args={"check_same_thread": False})
        self.addCleanup(engine.dispose)
        Base.metadata.create_all(engine)
        self.connection = engine.connect()
        self.transaction = self.connection.begin()

        self.app = FastAPI()
        self.app.include_router(router)

        def override_get_db():

            with Session(
                    bind=self.connection,
                    join_transaction_mode="create_savepoint",
                    expire_on_commit=False
            ) as db:

                yield db

        self.app.dependency_overrides[get_db] = override_get_db

        self.app.dependency_overrides[
            require_demo_key
        ] = lambda: None

        self.client = TestClient(self.app)

    def tearDown(self):
        self.client.close()
        self.app.dependency_overrides.clear()

        try:
            if self.transaction.is_active:
                self.transaction.rollback()
        finally:
            self.connection.close()

    def create_payment(self):

        response = self.client.post(
            "/api/v1/payments",
            json={
                "order_id": "TEST-001",
                "provider": "STRIPE"
            }
        )

        self.assertEqual(response.status_code, 201)

        return response.json()

    def test_create_payment(self):

        payment = self.create_payment()

        self.assertEqual(payment["status"], "PENDING")
        self.assertEqual(payment["amount_minor"], 1000)
        self.assertEqual(payment["currency"], "USD")

    def test_get_payment(self):

        payment = self.create_payment()

        response = self.client.get(
            f"/api/v1/payments/{payment['id']}"
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(
            response.json()["id"],
            payment["id"]
        )

    def test_get_payments_by_order(self):

        payment = self.create_payment()

        response = self.client.get(
            "/api/v1/payments/orders/TEST-001"
        )

        self.assertEqual(response.status_code, 200)

        ids = [item["id"] for item in response.json()]

        self.assertIn(payment["id"], ids)

    def test_unknown_order(self):

        response = self.client.post(
            "/api/v1/payments",
            json={
                "order_id": "UNKNOWN",
                "provider": "STRIPE"
            }
        )

        self.assertEqual(response.status_code, 404)

    def test_payment_not_found(self):

        response = self.client.get(
            f"/api/v1/payments/{uuid4()}"
        )

        self.assertEqual(response.status_code, 404)

    def test_invalid_provider(self):

        response = self.client.post(
            "/api/v1/payments",
            json={
                "order_id": "TEST-001",
                "provider": "INVALID"
            }
        )

        self.assertEqual(response.status_code, 422)

    def test_reject_client_amount(self):

        response = self.client.post(
            "/api/v1/payments",
            json={
                "order_id": "TEST-001",
                "provider": "STRIPE",
                "amount_minor": 1
            }
        )

        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main()