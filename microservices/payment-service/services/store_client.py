"""Resolves principal, customer profile, and order quote."""
from functools import lru_cache
import os
from uuid import UUID

import httpx
import jwt
from fastapi import HTTPException
from pydantic import ValidationError

from schemas.order_quote import OrderQuote


@lru_cache(maxsize=4)
def _jwk_client(jwks_url: str) -> jwt.PyJWKClient:
    return jwt.PyJWKClient(jwks_url)


def _service_request(method: str, base_url: str, path: str, **kwargs):
    try:
        with httpx.Client(trust_env=False, timeout=5) as client:
            response = client.request(method, f"{base_url.rstrip('/')}{path}", **kwargs)
        if response.status_code in {401, 403, 404, 409}:
            raise HTTPException(response.status_code, "Store request denied")
        response.raise_for_status()
        return response.json()
    except (ValueError, httpx.HTTPError) as exc:
        raise HTTPException(503, "Upstream microservice unavailable") from exc

def _extract_scopes(claims: dict) -> set[str]:
    raw_scope = claims.get("scope") or claims.get("scp")
    if isinstance(raw_scope, str):
        return set(raw_scope.split())
    if isinstance(raw_scope, list):
        return {str(s) for s in raw_scope}
    return set()


class Shopper:
    def __init__(self, authorization: str):
        token = authorization.removeprefix("Bearer ").strip()
        if not token:
            raise HTTPException(401, "Missing bearer token", headers={"WWW-Authenticate": "Bearer"})

        issuer = os.getenv("IAM_ISSUER_URI", "http://localhost:9000")
        jwks_url = os.getenv("IAM_JWKS_URL", f"{issuer.rstrip('/')}/oauth2/jwks")
        try:
            signing_key = _jwk_client(jwks_url).get_signing_key_from_jwt(token)
            claims = jwt.decode(
                token,
                signing_key.key,
                algorithms=["RS256"],
                issuer=issuer,
                options={"require": ["iss", "iat", "exp", "sub"], "verify_aud": False},
            )
            UUID(claims["sub"])
        except (jwt.InvalidTokenError, jwt.PyJWKClientError, ValueError, TypeError, AttributeError) as exc:
            raise HTTPException(401, "Invalid IAM token", headers={"WWW-Authenticate": "Bearer"}) from exc
        if not {"customer.read", "orders.read"}.issubset(_extract_scopes(claims)):
            raise HTTPException(403, "Insufficient scopes")
        self.headers = {"Authorization": authorization}
        customer_base = os.getenv("CUSTOMER_SERVICE_URL", "http://localhost:9091")
        profile = _service_request("GET", customer_base, "/api/customers/me", headers=self.headers)
        self.owner = UUID(profile["customerId"])

    def order(self, order_id: str):
        try:
            identifier = UUID(order_id)
        except ValueError as exc:
            raise HTTPException(400, "Invalid order ID") from exc

        order_base = os.getenv("ORDER_QUERY_URL") or os.getenv("ORDER_SERVICE_URL", "http://localhost:9092")
        raw = _service_request("GET", order_base, f"/api/orders/{identifier}", headers=self.headers)

        try:
            order = OrderQuote.model_validate(raw)
        except ValidationError as exc:
            raise HTTPException(409, "Invalid order quote") from exc
        if order.orderId != identifier:
            raise HTTPException(409, "Order reference mismatch")
        return order

