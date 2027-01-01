import os
import unittest
from types import SimpleNamespace
from unittest.mock import Mock, patch
from fastapi import HTTPException
from services.stripe_service import StripeService


class TestStripeService(unittest.TestCase):
    def test_reject_non_test_configuration(self):
        with patch.dict(os.environ, {"STRIPE_SECRET_KEY": "not-a-test-key"}):
            with self.assertRaises(HTTPException):
                StripeService().get_client()

    def test_create_all_modes_without_network(self):
        service = StripeService()
        client = Mock()
        client.v1.checkout.sessions.create.return_value = SimpleNamespace(
            id="cs_test_fixture", livemode=False, url=None, client_secret="local-fixture")
        with patch.object(service, "get_client", return_value=client):
            for mode in ("hosted_page", "embedded_page", "form", "elements"):
                with self.subTest(mode=mode):
                    result = service.create_checkout_session("TEST-001", 1000, mode)
                    self.assertEqual(result.ui_mode, mode)
                    self.assertEqual(result.session_id, "cs_test_fixture")

    def test_retrieve_without_network(self):
        service = StripeService()
        client = Mock()
        client.v1.checkout.sessions.retrieve.return_value = SimpleNamespace(
            id="cs_test_fixture", livemode=False, client_reference_id="TEST-001",
            status="complete", payment_status="paid", payment_intent="pi_fixture",
            amount_total=1000, currency="usd")
        with patch.object(service, "get_client", return_value=client):
            result = service.retrieve_checkout_session("cs_test_fixture")
            self.assertEqual(result.payment_status, "paid")
            self.assertEqual(result.amount_total, 1000)
