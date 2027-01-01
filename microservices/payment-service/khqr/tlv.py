from binascii import crc_hqx


def tlv(tag: str, value: str) -> str:
    if len(tag) != 2 or not tag.isascii() or not tag.isdigit():
        raise ValueError("Invalid TLV tag")

    if not 1 <= len(value) <= 99:
        raise ValueError("Invalid TLV length")

    return f"{tag}{len(value):02d}{value}"


def crc(text: str) -> str:
    return f"{crc_hqx(text.encode('utf-8'), 0xFFFF):04X}"


def parse_tlv(text: str) -> dict:
    result = {}
    index = 0

    while index < len(text):

        if index + 4 > len(text):
            raise ValueError("Invalid TLV header")

        tag = text[index:index + 2]
        length_text = text[index + 2:index + 4]

        if not tag.isascii() or not tag.isdigit():
            raise ValueError("Invalid tag")

        if not length_text.isascii() or not length_text.isdigit():
            raise ValueError("Invalid length")

        length = int(length_text)

        if length == 0:
            raise ValueError("Invalid zero length")

        start = index + 4
        end = start + length

        if end > len(text):
            raise ValueError(f"Invalid length at tag {tag}")

        if tag in result:
            raise ValueError(f"Duplicate tag {tag}")

        result[tag] = text[start:end]
        index = end

    return result