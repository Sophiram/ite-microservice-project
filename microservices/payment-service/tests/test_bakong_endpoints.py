import os
import unittest
import httpx

from unittest.mock import patch
from fastapi.testclient import TestClient
from services.bakong import BakongService


class TestBakongEndpoints(unittest.TestCase):

    def test_all_endpoints(self):

        cases = {
            "renew_token": None,

            "generate_deeplink_by_qr": {
                "qr": "test-only-qr"
            },

            "check_transaction_by_md5": {
                "md5": "a" * 32
            },

            "check_transaction_by_hash": {
                "hash": "b" * 64
            },

            "check_transaction_by_short_hash": {
                "hash": "c" * 8,
                "currency": "KHR",
                "amount": 1000
            },

            "check_bakong_account": {
                "accountId": "demo@invalid"
            },

            "check_transaction_by_instruction_ref": {
                "instructionRef": "TEST-001"
            },

            "check_transaction_by_external_ref": {
                "externalRef": "TEST-001"
            },

            "check_transaction_by_md5_list": [
                "a" * 32
            ],

            "check_transaction_by_hash_list": [
                "b" * 64
            ]
        }

        calls = []

        def handler(request):
            calls.append(request.url.path)

            data = {"tested": request.url.path}

            if request.url.path.endswith("/renew_token"):
                data = {"token": "local-new-token"}

            return httpx.Response(
                200,
                json={
                    "responseCode": 0,
                    "responseMessage": "Offline test passed",
                    "data": data
                }
            )

        client_class = httpx.AsyncClient
        transport = httpx.MockTransport(handler)

        with patch.dict(os.environ, {
            "BAKONG_BASE_URL": "https://example.invalid",
            "BAKONG_ACCESS_TOKEN": "local-test-token",
            "BAKONG_EMAIL": "test@example.invalid",
            "INTERNAL_API_KEY": "local-test-key"
        }):

            from main import app

            with patch(
                    "routers.bakong.service",
                    BakongService()
            ), patch(
                "services.bakong.httpx.AsyncClient",
                side_effect=lambda **kwargs: client_class(
                    transport=transport,
                    **kwargs
                )
            ):

                with TestClient(app) as client:

                    self.assertEqual(401, client.post("/api/v1/renew_token").status_code)
                    for size in (0, 51):
                        response = client.post(
                            "/api/v1/check_transaction_by_md5_list",
                            json=["a" * 32] * size,
                            headers={"X-Internal-API-Key": os.environ["INTERNAL_API_KEY"]},
                        )
                        self.assertEqual(422, response.status_code)
                    self.assertEqual([], calls)

                    for endpoint, payload in cases.items():

                        with self.subTest(endpoint=endpoint):

                            response = client.post(
                                f"/api/v1/{endpoint}",
                                json=payload,
                                headers={
                                    "X-Internal-API-Key": "local-test-key"
                                }
                            )

                            self.assertEqual(
                                response.status_code, 200
                            )

                            self.assertEqual(
                                response.json()["responseCode"], 0
                            )

                            self.assertEqual(
                                calls[-1],
                                f"/v1/{endpoint}"
                            )
