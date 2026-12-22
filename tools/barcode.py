"""Draws an EAN-13 barcode as a PNG, for testing the scanner: barcode.py <13 digits> <file.png>"""
import struct
import sys
import zlib

LEFT_ODD = ["0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"]
PARITY = ["LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"]


def modules(code: str) -> str:
    """The black (1) and white (0) stripes, without the quiet zone."""
    flip = str.maketrans("01", "10")
    left = "".join(
        LEFT_ODD[int(digit)] if side == "L" else LEFT_ODD[int(digit)].translate(flip)[::-1]
        for digit, side in zip(code[1:7], PARITY[int(code[0])])
    )
    right = "".join(LEFT_ODD[int(digit)].translate(flip) for digit in code[7:])
    return f"101{left}01010{right}101"


def check_digit(code: str) -> int:
    return -sum(int(digit) * (3 if index % 2 else 1) for index, digit in enumerate(code[:12])) % 10


def png(code: str, scale: int = 8) -> bytes:
    stripes = "0" * 12 + modules(code) + "0" * 12
    row = b"".join((b"\0" if stripe == "1" else b"\xff") * scale for stripe in stripes)
    blank = b"\xff" * len(row)
    margin = len(row) // 6
    rows = [blank] * margin + [row] * (len(row) - 2 * margin) + [blank] * margin

    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    header = struct.pack(">IIBBBBB", len(row), len(rows), 8, 0, 0, 0, 0)
    pixels = zlib.compress(b"".join(b"\0" + line for line in rows))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", pixels) + chunk(b"IEND", b"")


if __name__ == "__main__":
    code, path = sys.argv[1:]
    if len(code) != 13 or not code.isdigit() or check_digit(code) != int(code[-1]):
        sys.exit(f"{code} is not a valid EAN-13 number")
    with open(path, "wb") as file:
        file.write(png(code))
