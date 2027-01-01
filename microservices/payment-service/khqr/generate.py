import hashlib
import time
import qrcode
import re

from decimal import Decimal
from io import BytesIO
from .tlv import tlv, crc, parse_tlv
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from pathlib import Path

CURRENCY = {
    "USD": "840",
    "KHR": "116"
}


# Generate KHQR Payload
def generate_payload(
        account_id: str,
        currency: str,
        amount: Decimal | None,
        merchant_name: str,
        merchant_city: str = "Phnom Penh",
        merchant_type: str = "individual",
        qr_type: str = "dynamic",
        merchant_id: str | None = None,
        acquiring_bank: str | None = None,
        merchant_name_kh: str | None = None,
        merchant_city_kh: str | None = None,
        bill_number: str | None = None,
        expires_in_minutes: int = 5
) -> str:

    currency = currency.upper()

    if currency not in CURRENCY:
        raise ValueError("Unsupported currency")

    if qr_type not in ("static", "dynamic"):
        raise ValueError("Invalid QR type")

    if merchant_type not in ("individual", "corporate"):
        raise ValueError("Invalid merchant type")

    if not account_id.isascii() or not 1 <= len(account_id) <= 32:
        raise ValueError("Invalid account ID")

    if not merchant_name.isascii() or not 1 <= len(merchant_name) <= 25:
        raise ValueError("Invalid merchant name")

    if not merchant_city.isascii() or not 1 <= len(merchant_city) <= 15:
        raise ValueError("Invalid merchant city")

    # Static or Dynamic QR
    point_of_initiation = "11" if qr_type == "static" else "12"

    # Individual or Corporate Merchant
    if merchant_type == "individual":

        merchant_account = tlv(
            "29",
            tlv("00", account_id)
        )

    else:
        if not merchant_id or not acquiring_bank:
            raise ValueError(
                "Corporate KHQR requires merchant_id and acquiring_bank"
            )

        if len(merchant_id) > 32 or len(acquiring_bank) > 32:
            raise ValueError("Corporate merchant information is too long")

        if not merchant_id.isascii() or not acquiring_bank.isascii():
            raise ValueError("Invalid corporate merchant information")

        merchant_account = tlv(
            "30",
            tlv("00", account_id)
            + tlv("01", merchant_id)
            + tlv("02", acquiring_bank)
        )

    # Amount
    amount_field = ""

    if qr_type == "dynamic" and amount is None:
        raise ValueError("Dynamic KHQR requires amount")
    if qr_type == "dynamic" and not (
            bill_number and bill_number.strip()
    ):
        raise ValueError("Dynamic KHQR requires bill number")
    
    if amount is not None:

        if not amount.is_finite() or amount <= 0:
            raise ValueError("Invalid amount")

        if currency == "KHR":
            if amount != amount.to_integral_value():
                raise ValueError("KHR amount must be a whole number")

            amount_text = f"{amount:.0f}"

        else:
            if amount != amount.quantize(Decimal("0.01")):
                raise ValueError("USD supports two decimal places")

            amount_text = f"{amount:.2f}"

        if len(amount_text) > 13:
            raise ValueError("Amount is too long")

        amount_field = tlv("54", amount_text)

    # Additional Data
    additional_data = ""

    if bill_number:
        if len(bill_number) > 25 or not bill_number.isascii():
            raise ValueError("Invalid bill number")

        additional_data = tlv(
            "62",
            tlv("01", bill_number)
        )

    # Khmer Merchant Information
    language = ""

    if merchant_city_kh and not merchant_name_kh:
        raise ValueError("Khmer merchant name is required")

    if merchant_name_kh:

        if len(merchant_name_kh) > 25:
            raise ValueError("Khmer merchant name is too long")

        language = (
                tlv("00", "km")
                + tlv("01", merchant_name_kh)
        )

        if merchant_city_kh:
            if len(merchant_city_kh) > 15:
                raise ValueError("Khmer merchant city is too long")

            language += tlv("02", merchant_city_kh)

        language = tlv("64", language)

    # Creation Timestamp
    created_ms = time.time_ns() // 1_000_000

    timestamp = tlv("00", str(created_ms))

    # Expiration Timestamp
    if qr_type == "dynamic":
        expired_ms = created_ms + (
                expires_in_minutes * 60 * 1000
        )

        timestamp += tlv("01", str(expired_ms))

    timestamp = tlv("99", timestamp)

    # KHQR Payload
    text = (
            tlv("00", "01")
            + tlv("01", point_of_initiation)
            + merchant_account
            + tlv("52", "5999")
            + tlv("53", CURRENCY[currency])
            + amount_field
            + tlv("58", "KH")
            + tlv("59", merchant_name)
            + tlv("60", merchant_city)
            + additional_data
            + language
            + timestamp
            + "6304"
    )

    return text + crc(text)


# Generate QR Image
def generate(qr: str) -> bytes:

    data = decode(qr)

    merchant_name = data["merchant_name"]
    currency = data["currency"]
    amount = data["amount"]

    # Card dimensions
    W = 600
    H = 870
    PADDING = 35
    RED = "#E1232E"

    # Fonts
    assets = Path(__file__).parent / "assets"

    regular_font = assets / "NotoSans-Regular.ttf"
    bold_font = assets / "NotoSans-Bold.ttf"
    khmer_font = assets / "NotoSansKhmer-Bold.ttf"

    font_header = ImageFont.truetype(str(bold_font), 42)
    font_name = ImageFont.truetype(str(regular_font), 26)
    font_amount = ImageFont.truetype(str(bold_font), 55)
    font_currency = ImageFont.truetype(str(regular_font), 26)
    # Format amount
    if amount is None:
        amount_text = ""
    elif currency == "KHR":
        amount_text = f"{Decimal(amount):,.0f}"
    else:
        amount_text = f"{Decimal(amount):,.2f}"

    # Background
    canvas = Image.new(
        "RGBA",
        (W + PADDING * 2, H + PADDING * 2),
        "white"
    )

    # Shadow
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    shadow_draw = ImageDraw.Draw(shadow)

    shadow_draw.rounded_rectangle(
        (PADDING, PADDING, W + PADDING, H + PADDING),
        radius=35,
        fill=(0, 0, 0, 35)
    )

    shadow = shadow.filter(ImageFilter.GaussianBlur(16))
    canvas.alpha_composite(shadow)

    # White Card
    card = Image.new("RGBA", (W, H), "white")
    draw = ImageDraw.Draw(card)

    # Red Header
    draw.rectangle(
        (0, 0, W, 105),
        fill=RED
    )

    # Red corner
    draw.polygon(
        [(W - 50, 105), (W, 105), (W, 155)],
        fill=RED
    )

    # KHQR Logo or text
    logo_path = Path(__file__).parent / "assets" / "khqr-logo.png"

    if logo_path.exists():
        logo = Image.open(logo_path).convert("RGBA")
        logo.thumbnail((150, 60))

        card.paste(
            logo,
            ((W - logo.width) // 2, (105 - logo.height) // 2),
            logo
        )
    else:
        draw.text(
            (W // 2, 52),
            "KHQR",
            font=font_header,
            fill="white",
            anchor="mm"
        )

    # Merchant Name
    draw.text(
        (85, 150),
        merchant_name,
        font=font_name,
        fill="black"
    )

    # Amount and Currency
    while amount_text and (
            draw.textlength(amount_text, font=font_amount)
            + draw.textlength(currency, font=font_currency)
            + 15 > W - 170
    ):
        font_amount = ImageFont.truetype(
            str(bold_font), font_amount.size - 1
        )

    draw.text(
        (85, 195),
        amount_text,
        font=font_amount,
        fill="black"
    )

    amount_width = draw.textlength(
        amount_text,
        font=font_amount
    )

    draw.text(
        (85 + amount_width + 15, 215),
        currency,
        font=font_currency,
        fill="black"
    )

    # Dashed Divider
    for x in range(0, W, 22):
        draw.line(
            (x, 295, min(x + 12, W), 295),
            fill="#AAAAAA",
            width=2
        )

    # QR Code
    qr_code = qrcode.QRCode(
        error_correction=qrcode.constants.ERROR_CORRECT_H,
        box_size=1,
        border=4
    )

    qr_code.add_data(qr)
    qr_code.make(fit=True)

    qr_image = qr_code.make_image(
        fill_color="black",
        back_color="white"
    ).convert("RGB")

    scale = 510 // qr_image.width

    qr_size = qr_image.width * scale

    qr_image = qr_image.resize(
        (qr_size, qr_size),
        Image.Resampling.NEAREST
    )

    # Currency Symbol in QR Center
    qr_draw = ImageDraw.Draw(qr_image)

    center = qr_size // 2
    active_width = qr_code.modules_count * scale

    # Icon size
    radius = int(active_width * 0.085)
    border = max(3, int(radius * 0.14))
    # icon_size = int(qr_code.modules_count * scale * 0.12)
    # r = icon_size // 2

    # Outer white circle
    qr_draw.ellipse(
        (
            center - radius,
            center - radius,
            center + radius,
            center + radius
        ),
        fill="white"
    )

    # Inner Black Circle
    r = radius - border
    qr_draw.ellipse(
        (
            center - r,
            center - r,
            center + r,
            center + r
        ),
        fill="black"
    )
    # Currency Symbol
    symbol = "$" if currency == "USD" else "៛"

    font_path = bold_font if currency == "USD" else khmer_font

    symbol_font = ImageFont.truetype(
        str(font_path),
        int(r * 1.35)
    )
    # try:
    #     symbol_font = ImageFont.truetype(
    #         "arialbd.ttf" if currency == "USD" else "khmeruib.ttf",
    #         int(r * 1.35)
    #     )
    # except OSError:
    #     symbol = "$" if currency == "USD" else "KHR"
    #     symbol_font = ImageFont.truetype(
    #         "arialbd.ttf",
    #         int(r * 0.65)
    #     )
    # Center Text
    bbox = qr_draw.textbbox(
        (0, 0),
        symbol,
        font=symbol_font
    )

    text_x = center - (bbox[0] + bbox[2]) / 2
    text_y = center - (bbox[1] + bbox[3]) / 2

    qr_draw.text(
        (text_x, text_y),
        symbol,
        fill="white",
        font=symbol_font
    )

    # Place QR on Card
    card.paste(
        qr_image,
        ((W - qr_size) // 2, 325 + (510 - qr_size) // 2)
    )

    # Rounded Corners
    mask = Image.new("L", (W, H), 0)
    mask_draw = ImageDraw.Draw(mask)

    mask_draw.rounded_rectangle(
        (0, 0, W - 1, H - 1),
        radius=35,
        fill=255
    )

    canvas.paste(card, (PADDING, PADDING), mask)

    # Return PNG
    buffer = BytesIO()

    canvas.save(buffer, format="PNG")

    return buffer.getvalue()

# Generate MD5
def get_md5(qr: str) -> str:
    return hashlib.md5(qr.encode("utf-8")).hexdigest()

def decode(qr: str) -> dict:
    fields = parse_tlv(qr)
    merchant = parse_tlv(
        fields.get("29") or fields.get("30") or ""
    )
    timestamp = parse_tlv(fields.get("99", ""))
    language = parse_tlv(fields.get("64", ""))
    additional_data = parse_tlv(fields.get("62", ""))
    currency_map = {
        "116": "KHR",
        "840": "USD"
    }
    return {
        "qr_type": {
            "11": "static",
            "12": "dynamic"
        }.get(fields.get("01")),

        "merchant_type": (
            "corporate" if "30" in fields
            else "individual" if "29" in fields
            else None
        ),
        "account_id": merchant.get("00"),
        "merchant_id": merchant.get("01"),
        "acquiring_bank": merchant.get("02"),
        "currency": currency_map.get(fields.get("53")),
        "amount": fields.get("54"),
        "merchant_name": fields.get("59"),
        "merchant_city": fields.get("60"),
        "merchant_name_kh": language.get("01"),
        "merchant_city_kh": language.get("02"),
        "bill_number": additional_data.get("01"),
        "created_ms": timestamp.get("00"),
        "expired_ms": timestamp.get("01"),
        "crc": fields.get("63"),
        "md5": get_md5(qr)
    }

def validate(qr: str) -> dict:
    try:
        fields = parse_tlv(qr)

        required_tags = {
            "00", "01", "52", "53",
            "58", "59", "60", "63"
        }

        if not required_tags.issubset(fields):
            raise ValueError("Missing required KHQR tags")

        if not qr.startswith("000201"):
            raise ValueError("Invalid KHQR format")

        if list(fields)[-1] != "63":
            raise ValueError("CRC must be the last tag")

        if ("29" in fields) == ("30" in fields):
            raise ValueError("Invalid merchant account information")

        if fields["01"] not in ["11", "12"]:
            raise ValueError("Invalid QR type")

        if fields["53"] not in ["116", "840"]:
            raise ValueError("Invalid currency")

        if fields["58"] != "KH":
            raise ValueError("Invalid country code")

        # Validate CRC16
        received_crc = fields["63"]

        if not re.fullmatch(r"[0-9A-F]{4}", received_crc):
            raise ValueError("Invalid CRC format")

        calculated_crc = crc(qr[:-4])

        if received_crc != calculated_crc:
            raise ValueError("Invalid CRC16 checksum")

        data = decode(qr)

        if not data["account_id"]:
            raise ValueError("Missing account ID")

        if data["merchant_type"] == "corporate":
            if not data["merchant_id"] or not data["acquiring_bank"]:
                raise ValueError("Missing corporate merchant information")

        # Dynamic KHQR Validation
        if fields["01"] == "12":

            if "54" not in fields:
                raise ValueError("Missing transaction amount")

            if not data["expired_ms"] or not data["created_ms"]:
                raise ValueError("Missing timestamp")

            if int(data["expired_ms"]) <= int(data["created_ms"]):
                raise ValueError("Invalid expiration timestamp")

            now_ms = time.time_ns() // 1_000_000

            if now_ms >= int(data["expired_ms"]):
                raise ValueError("KHQR has expired")

        # Validate Amount
        if "54" in fields:
            amount_text = fields["54"]

            pattern = (
                r"[0-9]+" if fields["53"] == "116"
                else r"[0-9]+(?:\.[0-9]{1,2})?"
            )

            if not re.fullmatch(pattern, amount_text):
                raise ValueError("Invalid amount format")

            if len(amount_text) > 13 or Decimal(amount_text) <= 0:
                raise ValueError("Invalid amount")

        return {
            "valid": True,
            "message": "KHQR structure is valid",
            "data": data
        }

    except ValueError as e:
        return {
            "valid": False,
            "message": str(e),
            "data": None
        }