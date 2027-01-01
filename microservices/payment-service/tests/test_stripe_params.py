import unittest
from pydantic import ValidationError
from schemas.stripe import StripeCheckoutRequest
from services.stripe_params import build_checkout_params


class TestStripeParams(unittest.TestCase):
    def test_all_modes(self):
        for mode in ("hosted_page", "embedded_page", "form", "elements"):
            with self.subTest(mode=mode):
                params = build_checkout_params("TEST-001", 1000, mode)
                self.assertEqual(params["ui_mode"], mode)
                self.assertEqual(params["line_items"][0]["price_data"]["unit_amount"], 1000)
                self.assertEqual(params["metadata"]["order_id"], "TEST-001")
                if mode == "hosted_page":
                    self.assertIn("success_url", params)
                    self.assertIn("cancel_url", params)
                    self.assertNotIn("return_url", params)
                else:
                    self.assertIn("return_url", params)
                    self.assertNotIn("success_url", params)
                    self.assertNotIn("cancel_url", params)

    def test_invalid_amount(self):
        for amount in (0, -1, 10.5, True):
            with self.subTest(amount=amount), self.assertRaises(ValueError):
                build_checkout_params("TEST-001", amount, "hosted_page")

    def test_invalid_mode(self):
        with self.assertRaises(ValidationError):
            StripeCheckoutRequest(order_id="TEST-001", ui_mode="invalid")

    def test_no_amount_from_request(self):
        request = StripeCheckoutRequest(order_id="TEST-001", amount_minor=1)
        self.assertNotIn("amount_minor", request.model_dump())

    def test_return_url_placeholder(self):
        params = build_checkout_params("TEST-001", 1000, "elements")
        self.assertIn("{CHECKOUT_SESSION_ID}", params["return_url"])
