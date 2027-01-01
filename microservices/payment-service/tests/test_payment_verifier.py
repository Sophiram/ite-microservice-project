import unittest

from decimal import Decimal
from services.payment_verifier import verify_payment


class TestPaymentVerifier(unittest.TestCase):

    def test_valid_payment(self):
        self.assertTrue(verify_payment(
            "demo@invalid", "KHR", Decimal("1000"),
            "demo@invalid", "KHR", Decimal("1000")
        ))

    def test_wrong_account(self):
        self.assertFalse(verify_payment(
            "demo@invalid", "KHR", Decimal("1000"),
            "other@invalid", "KHR", Decimal("1000")
        ))

    def test_wrong_currency(self):
        self.assertFalse(verify_payment(
            "demo@invalid", "KHR", Decimal("1000"),
            "demo@invalid", "USD", Decimal("1000")
        ))

    def test_wrong_amount(self):
        self.assertFalse(verify_payment(
            "demo@invalid", "KHR", Decimal("1000"),
            "demo@invalid", "KHR", Decimal("500")
        ))