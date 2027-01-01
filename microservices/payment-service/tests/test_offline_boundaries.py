import hashlib
import os
import secrets
import unittest
from decimal import Decimal
from unittest.mock import patch

import httpx
from fastapi import HTTPException

from khqr.generate import decode, generate_payload, get_md5, validate
from khqr.tlv import crc, parse_tlv, tlv
from services.bakong import BakongService


class OfflineKHQR(unittest.TestCase):
    def test_tlv_crc_digest_and_expiry(self):
        self.assertEqual("29B1", crc("123456789"))
        self.assertEqual({"01": "12"}, parse_tlv(tlv("01", "12")))
        with self.assertRaises(ValueError):
            parse_tlv("010212010211")
        with patch("khqr.generate.time.time_ns", return_value=1_800_000_000_000_000_000) as clock:
            payload = generate_payload("NOT-PAYABLE", "USD", Decimal("8.50"), "Offline fixture",
                                       bill_number="LOCAL-42", expires_in_minutes=5)
            fields = decode(payload)
            self.assertEqual(("dynamic", "USD", "8.50", "LOCAL-42", "NOT-PAYABLE"),
                             tuple(fields[k] for k in ("qr_type", "currency", "amount", "bill_number", "account_id")))
            self.assertEqual(300000, int(fields["expired_ms"]) - int(fields["created_ms"]))
            self.assertEqual(hashlib.md5(payload.encode()).hexdigest(), get_md5(payload))
            self.assertTrue(validate(payload)["valid"])
            self.assertFalse(validate(payload.replace("8.50", "1.00"))["valid"])
            clock.return_value += 300_000_000_000
            self.assertFalse(validate(payload)["valid"])


class OfflineBakong(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        context = patch.dict(os.environ, {"BAKONG_BASE_URL": "https://localhost.invalid",
                                         "BAKONG_ACCESS_TOKEN": secrets.token_hex(),
                                         "BAKONG_EMAIL": "fixture@example.invalid"})
        context.start()
        self.addCleanup(context.stop)
        self.service = BakongService()
        self.calls = []
        self.reply = lambda request: httpx.Response(200, json={"responseCode": 0})
        client = httpx.AsyncClient
        transport = httpx.MockTransport(self.respond)
        http = patch("services.bakong.httpx.AsyncClient",
                     side_effect=lambda **kwargs: client(transport=transport, **kwargs))
        http.start()
        self.addCleanup(http.stop)

    def respond(self, request):
        self.calls.append(request.url.path)
        self.assertEqual(30, request.extensions["timeout"]["read"])
        if request.url.path == "/v1/renew_token":
            self.assertNotIn("Authorization", request.headers)
            return httpx.Response(200, json={"responseCode": 0, "data": {"token": secrets.token_hex()}})
        self.assertTrue(request.headers["Authorization"].startswith("Bearer "))
        return self.reply(request)

    async def poll(self):
        return await self.service.post("check_transaction_by_md5", {"md5": "0" * 32})

    async def test_repeated_unauthorized_stops_after_one_renewal(self):
        self.reply = lambda _: httpx.Response(401, json={})
        with self.assertRaises(HTTPException) as error:
            await self.poll()
        self.assertEqual(502, error.exception.status_code)
        self.assertEqual(["/v1/check_transaction_by_md5", "/v1/renew_token",
                          "/v1/check_transaction_by_md5"], self.calls)
        self.assertEqual(3, len(self.service.request_limiter.requests))

    async def test_timeout_malformed_response_and_provider_quota(self):
        def timeout(request):
            raise httpx.ReadTimeout("Offline test", request=request)
        for responder, code in [(timeout, 504), (lambda _: httpx.Response(200, text="invalid"), 502),
                                 (lambda _: httpx.Response(429, json={}), 429),
                                 (lambda _: httpx.Response(503, json={}), 503)]:
            self.reply = responder
            with self.assertRaises(HTTPException) as error:
                await self.poll()
            self.assertEqual(code, error.exception.status_code)
        self.assertEqual(4, len(self.calls))

    async def test_rolling_quota_prevents_request_101(self):
        # Replace the limiter's clock without changing the asyncio event loop clock.
        with patch("utils.request_limit.time") as clock:
            clock.monotonic.return_value = 10
            for _ in range(100):
                await self.poll()
            clock.monotonic.return_value = 86409
            with self.assertRaises(HTTPException) as error:
                await self.poll()
            self.assertEqual(429, error.exception.status_code)
            self.assertEqual(100, len(self.calls))
            clock.monotonic.return_value = 86410
            await self.poll()
            self.assertEqual(101, len(self.calls))
