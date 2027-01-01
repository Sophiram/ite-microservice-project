import unittest

from unittest.mock import patch
from fastapi import FastAPI
from fastapi.testclient import TestClient

from routers.stripe_api import router, service
from core.stripe_demo_auth import require_demo_key

app = FastAPI()
app.include_router(router)

# Override authentication for isolated unit tests only
app.dependency_overrides[require_demo_key] = lambda: None

client = TestClient(app)


class TestStripeAPI(unittest.TestCase):

    def test_create_checkout_session(self):

        with patch.object(
                service,
                "create_checkout_session"
        ) as mocked:

            mocked.return_value = {
                "session_id": "cs_test_demo",
                "ui_mode": "hosted_page",
                "checkout_url": None,
                "client_secret": None
            }

            response = client.post(
                "/api/v1/stripe/checkout-session",
                json={
                    "order_id": "TEST-001",
                    "ui_mode": "hosted_page"
                }
            )

            self.assertEqual(response.status_code, 200)

    def test_invalid_order(self):

        response = client.post(
            "/api/v1/stripe/checkout-session",
            json={
                "order_id": "UNKNOWN",
                "ui_mode": "hosted_page"
            }
        )

        self.assertEqual(response.status_code, 404)

    def test_invalid_ui_mode(self):

        response = client.post(
            "/api/v1/stripe/checkout-session",
            json={
                "order_id": "TEST-001",
                "ui_mode": "invalid"
            }
        )

        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main()