import unittest
from decimal import Decimal

from khqr.generate import generate_payload, decode, validate, get_md5


class TestKHQR(unittest.TestCase):

    def setUp(self):
        self.data = {
            "account_id": "demo@invalid",
            "currency": "KHR",
            "amount": Decimal("1000"),
            "merchant_name": "Demo Store",
            "bill_number": "TEST-001"
        }

    def test_generate_khqr(self):
        qr = generate_payload(**self.data)

        self.assertTrue(qr.startswith("000201"))
        self.assertTrue(validate(qr)["valid"])
        self.assertEqual(len(get_md5(qr)), 32)

    def test_decode_khqr(self):
        qr = generate_payload(**self.data)
        result = decode(qr)

        self.assertEqual(result["currency"], "KHR")
        self.assertEqual(result["amount"], "1000")
        self.assertEqual(result["bill_number"], "TEST-001")

    def test_khmer_name(self):
        self.data["merchant_name_kh"] = "ហាងសាកល្បង"

        qr = generate_payload(**self.data)

        self.assertEqual(
            decode(qr)["merchant_name_kh"],
            "ហាងសាកល្បង"
        )

    def test_missing_bill_number(self):
        self.data["bill_number"] = None

        with self.assertRaises(ValueError):
            generate_payload(**self.data)