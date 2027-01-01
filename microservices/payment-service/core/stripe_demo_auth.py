import os
import secrets
from fastapi import Depends, HTTPException
from fastapi.security import APIKeyHeader

_header = APIKeyHeader(name="X-Internal-API-Key", auto_error=False)


def require_demo_key(api_key: str | None = Depends(_header)) -> None:
    if os.getenv("STRIPE_DEMO_ENABLED", "").lower() != "true":
        raise HTTPException(503, "Stripe classroom demo is disabled")
    expected = os.getenv("INTERNAL_API_KEY")
    if not expected:
        raise HTTPException(503, "Internal API authentication is not configured")
    if not api_key or not secrets.compare_digest(api_key.encode(), expected.encode()):
        raise HTTPException(401, "Unauthorized")
