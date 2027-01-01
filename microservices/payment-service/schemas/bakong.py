from decimal import Decimal
from typing import Literal, Any, Annotated
from pydantic import BaseModel, Field, ConfigDict, AliasChoices

Md5Value = Annotated[
    str,
    Field(pattern=r"^[a-fA-F0-9]{32}$")
]

HashValue = Annotated[
    str,
    Field(pattern=r"^[a-fA-F0-9]{64}$")
]

class GenerateKhqrPayloadRequest(BaseModel):
    account_id: str = Field(min_length=1, max_length=32)
    currency: Literal["KHR", "USD"] = "KHR"
    amount: Decimal | None = Field(
        default=None,
        gt=0,
        max_digits=13,
        decimal_places=2
    )
    merchant_name: str = Field(min_length=1, max_length=25)
    merchant_city: str = Field(
        default="Phnom Penh",
        max_length=15
    )
    merchant_type: Literal["individual", "corporate"] = "individual"
    qr_type: Literal["static", "dynamic"] = "dynamic"
    merchant_id: str | None = None
    acquiring_bank: str | None = None
    merchant_name_kh: str | None = None
    merchant_city_kh: str | None = None
    bill_number: str | None = None
    expires_in_minutes: int = Field(default=5, ge=1, le=1440)

class GenerateKhqrRequest(BaseModel):
    qr: str = Field(min_length=1, max_length=2048)


class SourceInfo(BaseModel):
    appIconUrl: str
    appName: str
    appDeepLinkCallback: str


class DeeplinkRequest(BaseModel):
    qr: str
    sourceInfo: SourceInfo | None = None


class Md5Request(BaseModel):
    md5: str = Field(pattern=r"^[a-fA-F0-9]{32}$")


class HashRequest(BaseModel):
    hash: str = Field(pattern=r"^[a-fA-F0-9]{64}$")


class ShortHashRequest(BaseModel):
    hash: str = Field(min_length=8, max_length=8)
    currency: Literal["KHR", "USD"]
    amount: float = Field(gt=0)


class AccountRequest(BaseModel):
    account_id: str = Field(
        min_length=1,
        max_length=32,
        validation_alias=AliasChoices("account_id", "accountId"),
        serialization_alias="accountId"
    )


class InstructionRefRequest(BaseModel):
    instructionRef: str


class ExternalRefRequest(BaseModel):
    externalRef: str

class GenerateKhqrPayloadResponse(BaseModel):
    qr: str
    md5: str


class KhqrDecodeResponse(BaseModel):
    qr_type: str | None = None
    merchant_type: str | None = None
    account_id: str | None = None
    merchant_id: str | None = None
    acquiring_bank: str | None = None
    currency: str | None = None
    amount: str | None = None
    merchant_name: str | None = None
    merchant_city: str | None = None
    merchant_name_kh: str | None = None
    merchant_city_kh: str | None = None
    bill_number: str | None = None
    created_ms: str | None = None
    expired_ms: str | None = None
    crc: str | None = None
    md5: str


class KhqrValidateResponse(BaseModel):
    valid: bool
    message: str
    data: KhqrDecodeResponse | None = None

class BakongResponse(BaseModel):
    model_config = ConfigDict(extra="allow")
    responseCode: int
    responseMessage: str
    errorCode: int | None = None
    data: Any = None


class ErrorDetailResponse(BaseModel):
    detail: str