import os
import unittest
import httpx

from unittest.mock import patch
from services.bakong import BakongService


class TestBakongService(unittest.IsolatedAsyncioTestCase):

    async def test_automatic_token_renewal(self):
        calls = []

        def handler(request):
            calls.append(request.url.path)

            if request.url.path.endswith("/renew_token"):
                return httpx.Response(200, json={
                    "responseCode": 0,
                    "data": {"token": "local-new-token"}
                })

            if request.headers.get("Authorization") == "Bearer local-old-token":
                return httpx.Response(401, json={})

            return httpx.Response(200, json={
                "responseCode": 0,
                "responseMessage": "Success"
            })

        client_class = httpx.AsyncClient
        transport = httpx.MockTransport(handler)

        with patch.dict(os.environ, {
            "BAKONG_BASE_URL": "https://example.invalid",
            "BAKONG_ACCESS_TOKEN": "local-old-token",
            "BAKONG_EMAIL": "test@example.invalid"
        }):
            service = BakongService()

            with patch(
                    "services.bakong.httpx.AsyncClient",
                    side_effect=lambda **kwargs: client_class(
                        transport=transport, **kwargs
                    )
            ):
                result = await service.post(
                    "check_bakong_account",
                    {"accountId": "demo@invalid"}
                )

            self.assertEqual(result["responseCode"], 0)
            self.assertEqual(service.token, "local-new-token")
            self.assertEqual(calls, [
                "/v1/check_bakong_account",
                "/v1/renew_token",
                "/v1/check_bakong_account"
            ])