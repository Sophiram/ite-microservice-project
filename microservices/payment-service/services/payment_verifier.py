from decimal import Decimal, InvalidOperation


def verify_payment(
        expected_account: str,
        expected_currency: str,
        expected_amount: Decimal,
        receiver_account: str,
        currency: str,
        amount: Decimal
) -> bool:

    if receiver_account != expected_account:
        return False

    if currency != expected_currency:
        return False

    try:
        actual = Decimal(str(amount))
        expected = Decimal(str(expected_amount))
    except (InvalidOperation, ValueError, TypeError):
        return False

    if not actual.is_finite() or not expected.is_finite():
        return False

    return actual > 0 and actual == expected