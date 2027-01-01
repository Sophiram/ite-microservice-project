import unittest

from unittest.mock import patch
from fastapi import FastAPI
from fastapi.testclient import TestClient

from routers.stripe_api import router, service
from core.stripe_demo_auth import require_demo_key

app = FastAPI()
app.include_router(router)

app.dependency_overrides[require_demo_key] = lambda: None

client = TestClient(app)


class TestStripeStatusAPI(unittest.TestCase):

    def test_checkout_status(self):

        statuses = [
            ("complete", "paid"),
            ("open", "unpaid"),
            ("expired", "unpaid")
        ]

        for session_status, payment_status in statuses:

            with self.subTest(status=session_status):

                with patch.object(
                        service,
                        "retrieve_checkout_session"
                ) as mocked:

                    mocked.return_value = {
                        "session_id": "cs_test_demo",
                        "session_status": session_status,
                        "payment_status": payment_status,
                        "payment_intent_id": None,
                        "amount_total": 1000,
                        "currency": "usd"
                    }

                    response = client.get(
                        "/api/v1/stripe/checkout-session/cs_test_demo"
                    )

                    self.assertEqual(response.status_code, 200)

                    self.assertEqual(
                        response.json()["payment_status"],
                        payment_status
                    )

                    self.assertEqual(
                        response.json()["session_status"],
                        session_status
                    )


if __name__ == "__main__":
    unittest.main()