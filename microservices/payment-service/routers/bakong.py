import os
import secrets
from typing import Any
from khqr.generate import generate, generate_payload, get_md5, decode, validate
from fastapi import APIRouter, Body, Depends, HTTPException
from fastapi.security import APIKeyHeader
from fastapi.responses import Response
from schemas.bakong import (
    DeeplinkRequest,
    Md5Request, HashRequest,
    ShortHashRequest,AccountRequest,
    InstructionRefRequest,ExternalRefRequest,
    GenerateKhqrPayloadRequest, GenerateKhqrRequest,
    GenerateKhqrPayloadResponse, KhqrDecodeResponse,
    KhqrValidateResponse, BakongResponse, Md5Value, HashValue, ErrorDetailResponse
)
from services.bakong import BakongService


api_key_header = APIKeyHeader(
    name="X-Internal-API-Key",
    auto_error=False
)


def require_internal_key(
        api_key: str | None = Depends(api_key_header)
):
    expected = os.getenv("INTERNAL_API_KEY")

    if not expected:
        raise HTTPException(
            status_code=503,
            detail="Service authentication is not configured"
        )

    if not api_key or not secrets.compare_digest(
            api_key.encode(), expected.encode()
    ):
        raise HTTPException(
            status_code=401,
            detail="Unauthorized"
        )

BAKONG_ERROR_RESPONSES: dict[int | str, dict[str, Any]] = {    401: {
        "model": ErrorDetailResponse,
        "description": "Unauthorized"
    },
    429: {
        "model": BakongResponse | ErrorDetailResponse,
        "description": "Too Many Requests"
    },
    502: {
        "model": BakongResponse | ErrorDetailResponse,
        "description": "Bad Gateway"
    },
    503: {
        "model": BakongResponse | ErrorDetailResponse,
        "description": "Service Unavailable"
    },
    504: {
        "model": BakongResponse | ErrorDetailResponse,
        "description": "Gateway Timeout"
    }
}

router = APIRouter(
    prefix="/api/v1",
    tags=["Bakong"],
    dependencies=[Depends(require_internal_key)]
)

service = BakongService()

# Generate KHQR Payload
@router.post(
    "/khqr/generate",
    response_model=GenerateKhqrPayloadResponse
)
def create_khqr(data: GenerateKhqrPayloadRequest):

    try:
        qr = generate_payload(**data.model_dump())

        return {
            "qr": qr,
            "md5": get_md5(qr)
        }

    except ValueError as e:
        raise HTTPException(
            status_code=400,
            detail=str(e)
        )
# Generate QR Image
@router.post("/khqr")
def generate_khqr(data: GenerateKhqrRequest):

    try:
        result = validate(data.qr)
        if not result["valid"]:
            raise HTTPException(
                status_code=400,
                detail=result["message"]
            )
        image = generate(data.qr)
        md = get_md5(data.qr)

        return Response(
            content=image,
            media_type="image/png",
            headers={
                "X-QR-MD5": md,
                "Content-Disposition": f'inline; filename="{md}.png"'
            }
        )

    except ValueError as e:
        raise HTTPException(
            status_code=400,
            detail=str(e)
        )

@router.post(
    "/khqr/decode",
    response_model=KhqrDecodeResponse
)
def decode_khqr(data: GenerateKhqrRequest):
    try:
        return decode(data.qr)

    except ValueError as e:
        raise HTTPException(
            status_code=400,
            detail=str(e)
        )
@router.post(
    "/khqr/validate",
    response_model=KhqrValidateResponse
)
def validate_khqr(data: GenerateKhqrRequest):
    return validate(data.qr)

# Renew Token
@router.post("/renew_token", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def renew_token():
    return await service.renew_token()

# Generate Deeplink
@router.post("/generate_deeplink_by_qr", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def generate_deeplink(data: DeeplinkRequest):

    return await service.post(
        "generate_deeplink_by_qr",
        data.model_dump(exclude_none=True),
        auth=False
    )


# Check Transaction By MD5
@router.post("/check_transaction_by_md5", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_md5(data: Md5Request):
    return await service.post(
        "check_transaction_by_md5",
        data.model_dump()
    )


# Check Transaction By Hash
@router.post("/check_transaction_by_hash", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_hash(data: HashRequest):
    return await service.post(
        "check_transaction_by_hash",
        data.model_dump()
    )


# Check Transaction By Short Hash
@router.post("/check_transaction_by_short_hash", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_short_hash(data: ShortHashRequest):

    return await service.post(
        "check_transaction_by_short_hash",
        data.model_dump()
    )


# Check Bakong Account
# @router.post("/check_bakong_account", response_model=BakongResponse)
@router.post(
    "/check_bakong_account",
    response_model=BakongResponse,
    responses=BAKONG_ERROR_RESPONSES
)
async def check_account(data: AccountRequest):

    return await service.post(
        "check_bakong_account",
        data.model_dump(by_alias=True)
    )


# Check Transaction By Instruction Reference
@router.post("/check_transaction_by_instruction_ref", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_instruction_ref(data: InstructionRefRequest):

    return await service.post(
        "check_transaction_by_instruction_ref",
        data.model_dump()
    )


# Check Transaction By External Reference
@router.post("/check_transaction_by_external_ref", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_external_ref(data: ExternalRefRequest):

    return await service.post(
        "check_transaction_by_external_ref",
        data.model_dump()
    )


# Check Transaction By MD5 List
@router.post("/check_transaction_by_md5_list", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_md5_list(
        data: list[Md5Value] = Body(..., min_length=1, max_length=50)
):

    return await service.post(
        "check_transaction_by_md5_list",
        data
    )


# Check Transaction By Hash List
@router.post("/check_transaction_by_hash_list", response_model=BakongResponse, responses=BAKONG_ERROR_RESPONSES)
async def check_hash_list(
        data: list[HashValue] = Body(..., min_length=1, max_length=50)
):

    return await service.post(
        "check_transaction_by_hash_list",
        data
    )
