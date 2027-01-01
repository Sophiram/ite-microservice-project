import os
import httpx

from dotenv import load_dotenv
from fastapi import HTTPException
from utils.request_limit import RequestLimiter

load_dotenv()


class BakongService:

    def __init__(self):
        self.base_url = os.getenv("BAKONG_BASE_URL")
        self.token = os.getenv("BAKONG_ACCESS_TOKEN")

        self.base_url = (self.base_url or "").rstrip("/")
        self.request_limiter = RequestLimiter(limit=100)

    async def post(
            self,
            endpoint: str,
            data,
            auth: bool = True,
            retry_on_401: bool = True
    ):
        if not self.base_url or not self.token:
            raise HTTPException(503, "Bakong is unavailable")
        if not self.request_limiter.allow():
            raise HTTPException(
                status_code=429,
                detail="Daily request limit reached"
            )
        headers = {
            "Content-Type": "application/json"
        }

        if auth:
            headers["Authorization"] = f"Bearer {self.token}"

        try:
            async with httpx.AsyncClient(
                    timeout=30.0
            ) as client:

                response = await client.post(
                    f"{self.base_url}/v1/{endpoint}",
                    headers=headers,
                    json=data
                )
                if response.status_code == 401 and auth and retry_on_401:
                    await self.renew_token()
                    return await self.post(
                        endpoint,
                        data,
                        auth=auth,
                        retry_on_401=False
                    )
                response.raise_for_status()
                return response.json()

        except httpx.HTTPStatusError as e:
            status = e.response.status_code
            error_code = None
            try:
                error = e.response.json()
                if isinstance(error, dict):
                    error_code = error.get("errorCode")
                    if type(error_code) is not int:
                        error_code = None
            except ValueError:
                pass
            if status == 401:
                status = 502
                message = "Bakong authentication failed"
            elif status == 503:
                message = "Service is currently unavailable. Please try again later."
            elif status == 429:
                message = "Bakong request limit exceeded"
            else:
                message = "Bakong API request failed"
            raise HTTPException(
                status_code=status,
                detail={
                    "responseCode": 1,
                    "responseMessage": message,
                    "errorCode": error_code,
                    "data": None
                }
            )

        except httpx.TimeoutException:
            raise HTTPException(status_code=504,detail="Bakong API request timeout")

        except httpx.RequestError:
            raise HTTPException(status_code=502,detail="Cannot connect to Bakong API")

        except ValueError:
            raise HTTPException(status_code=502,detail="Invalid Bakong API response")

    async def renew_token(self):
        email = os.getenv("BAKONG_EMAIL")
        if not email:
            raise HTTPException(
                status_code=503,
                detail ="BAKONG_EMAIL is not configured"
            )
        result = await self.post(
            "renew_token",
            {"email": email},
            auth=False
        )
        token = (result.get("data") or {}).get("token")
        if result.get("responseCode") != 0 or not token:
            raise HTTPException(
                status_code = 502,
                detail = "Failed to renew Bakong token"
            )
        self.token = token

        return {
            "responseCode": 0,
            "responseMessage": "Token renewed successfully"
        }
