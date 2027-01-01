from typing import Any
from schemas.stripe import StripeUIMode

VALID_MODES = {"hosted_page", "embedded_page", "form", "elements"}


def build_checkout_params(
        order_id: str, amount_minor: int, ui_mode: StripeUIMode,
        frontend_url: str = "http://localhost:3000"
) -> dict[str, Any]:
    if type(amount_minor) is not int or amount_minor <= 0:
        raise ValueError("Invalid order amount")
    if not order_id or ui_mode not in VALID_MODES:
        raise ValueError("Invalid order or UI mode")
    base = frontend_url.rstrip("/")
    params: dict[str, Any] = {
        "mode": "payment",
        "ui_mode": ui_mode,
        "client_reference_id": order_id,
        "metadata": {"order_id": order_id},
        "line_items": [{
            "price_data": {
                "currency": "usd",
                "product_data": {"name": f"Classroom order {order_id}"},
                "unit_amount": amount_minor,
            },
            "quantity": 1,
        }],
    }
    if ui_mode == "hosted_page":
        params["success_url"] = (
            f"{base}/payment/success"
            "?session_id={CHECKOUT_SESSION_ID}"
        )

        params["cancel_url"] = f"{base}/payment/cancel"

    else:
        params["return_url"] = (
            f"{base}/payment/result"
            "?session_id={CHECKOUT_SESSION_ID}"
        )

    return params
