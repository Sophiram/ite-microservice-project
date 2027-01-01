import os
import json
import time
import hmac
import hashlib
import unittest

from unittest.mock import patch
from fastapi import FastAPI
from fastapi.testclient import TestClient
from routers.stripe_api import router


app = FastAPI()
app.include_router(router)

client = TestClient(app)

TEST_SECRET = "whsec_offline_test"


class TestStripeWebhook(unittest.TestCase):

    def setUp(self):
        self.env = patch.dict(os.environ, {
            "STRIPE_WEBHOOK_SECRET": TEST_SECRET,
            "STRIPE_DEMO_ENABLED": "true"
        })
        self.env.start()
        self.addCleanup(self.env.stop)

    def create_payload(self, livemode=False):
        return json.dumps({
            "id": "evt_test_001",
            "object": "event",
            "type": "checkout.session.completed",
            "livemode": livemode,
            "data": {
                "object": {
                    "id": "cs_test_demo",
                    "object": "checkout.session"
                }
            }
        }).encode("utf-8")

    def create_signature(self, payload):
        timestamp = int(time.time())

        signed_payload = (
                str(timestamp).encode() + b"." + payload
        )

        signature = hmac.new(
            TEST_SECRET.encode(),
            signed_payload,
            hashlib.sha256
        ).hexdigest()

        return f"t={timestamp},v1={signature}"

    def test_valid_signature(self):
        payload = self.create_payload()

        response = client.post(
            "/api/v1/stripe/webhook",
            content=payload,
            headers={
                "Stripe-Signature": self.create_signature(payload)
            }
        )

        self.assertEqual(response.status_code, 200)
        self.assertTrue(response.json()["received"])

    def test_invalid_signature(self):
        response = client.post(
            "/api/v1/stripe/webhook",
            content=self.create_payload(),
            headers={
                "Stripe-Signature": "invalid_signature"
            }
        )

        self.assertEqual(response.status_code, 400)

    def test_missing_signature(self):
        response = client.post(
            "/api/v1/stripe/webhook",
            content=self.create_payload()
        )

        self.assertEqual(response.status_code, 400)

    def test_reject_live_event(self):
        payload = self.create_payload(livemode=True)

        response = client.post(
            "/api/v1/stripe/webhook",
            content=payload,
            headers={
                "Stripe-Signature": self.create_signature(payload)
            }
        )

        self.assertEqual(response.status_code, 400)


if __name__ == "__main__":
    unittest.main()