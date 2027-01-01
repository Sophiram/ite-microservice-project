"""Storefront payment boundaries. No external requests."""
from unittest import TestCase
from unittest.mock import patch
from uuid import uuid4

from fastapi import HTTPException
from services.store_client import Shopper
from services.hosted_checkout import HostedCheckout


class StoreBoundaryTests(TestCase):
    def test_invalid_identity_cannot_reach_order_service(self):
        with patch("services.store_client._service_request") as downstream:
            for header in ("Bearer ", "Bearer invalid"):
                with self.assertRaises(HTTPException) as error:
                    Shopper(header)
                self.assertEqual(401, error.exception.status_code)
            downstream.assert_not_called()

    def test_cannot_replace_order_id(self):
        shopper = object.__new__(Shopper)
        shopper.headers = {}
        raw = dict(orderId=str(uuid4()), totalAmount=10, currency="USD", orderStatus="PENDING")
        with patch("services.store_client._service_request", return_value=raw):
            with self.assertRaises(HTTPException) as error:
                shopper.order(str(uuid4()))
            self.assertEqual(409, error.exception.status_code)

    def test_disabled_provider_does_not_create_payment(self):
        with patch.dict("os.environ", {"STRIPE_STORE_SANDBOX":"0"}):
            with self.assertRaises(HTTPException) as error:
                HostedCheckout(None, None).open(str(uuid4()))
            self.assertEqual(503, error.exception.status_code)

    def test_unauthorized_history_is_rejected_before_database_query(self):
        shopper = object.__new__(Shopper)
        shopper.headers = {}
        with patch("services.store_client._service_request", side_effect=HTTPException(404)):
            with self.assertRaises(HTTPException) as error:
                HostedCheckout(None, shopper).history(str(uuid4()))
            self.assertEqual(404, error.exception.status_code)
