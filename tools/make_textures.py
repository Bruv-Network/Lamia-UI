"""Writes Lamia UI's theme textures. Run from the mod root: python tools/make_textures.py

The panel copies the look of vanilla's container panels in Lamia's own pixels: a black outline with cut
corners, a two-pixel white bevel top-left, a two-pixel #555555 bevel bottom-right and a #C6C6C6 face.
"""
import struct
import zlib
from pathlib import Path

CLEAR = (0, 0, 0, 0)
BLACK = (0, 0, 0, 255)
WHITE = (255, 255, 255, 255)
SHADOW = (0x55, 0x55, 0x55, 255)
FACE = (0xC6, 0xC6, 0xC6, 255)


def panel_pixel(x, y, n):
    near_left, near_top = x, y
    near_right, near_bottom = n - 1 - x, n - 1 - y
    corners = [(near_left, near_top), (near_right, near_top), (near_left, near_bottom), (near_right, near_bottom)]
    if any(a + b < 2 for a, b in corners):
        return CLEAR
    if min(near_left, near_top, near_right, near_bottom) == 0 or any(a == 1 and b == 1 for a, b in corners):
        return BLACK
    light = near_left <= 2 or near_top <= 2
    dark = near_right <= 2 or near_bottom <= 2
    if light and dark:
        return FACE
    if light:
        return WHITE
    if dark:
        return SHADOW
    return FACE


def hex_rgba(value):
    return ((value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF, 255)


def bevel_pixel(x, y, w, h, edge, light, face, dark):
    """A 1 px edge around a face with a 1 px light top-left bevel and a dark bottom-right bevel (2 px at the bottom)."""
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return edge
    if y >= h - 3 or x == w - 2:
        return dark
    if y == 1 or x == 1:
        return light
    return face


def button(edge):
    return lambda x, y: bevel_pixel(x, y, 16, 16, hex_rgba(edge), hex_rgba(0xA9A9A9), hex_rgba(0x6F6F6F), hex_rgba(0x4A4A4A))


def flat(edge, face):
    return lambda x, y: hex_rgba(edge) if x in (0, 15) or y in (0, 15) else hex_rgba(face)


# A tick drawn into the 16x16 checkbox: two strokes, the short one falling left, the long one rising right.
TICK = {(4, 8), (5, 9), (6, 10), (4, 7), (5, 8), (6, 9), (7, 9), (7, 10), (8, 8), (9, 7), (10, 6), (11, 5),
        (8, 9), (9, 8), (10, 7), (11, 4), (12, 4), (12, 5)}


def checkbox(edge, ticked):
    def pixel(x, y):
        if ticked and (x, y) in TICK:
            return WHITE
        return flat(edge, 0x2B2B2B)(x, y)
    return pixel


def scroller(x, y):
    """Vanilla's list thumb: #C0C0C0 with a #808080 right column and bottom row."""
    return hex_rgba(0x808080) if x == 5 or y == 7 else hex_rgba(0xC0C0C0)


def slot(x, y):
    """Vanilla's inset slot: #373737 top and left, white bottom and right, #8B8B8B where they meet and inside."""
    top_left = x == 0 or y == 0
    bottom_right = x == 17 or y == 17
    if top_left and bottom_right:
        return hex_rgba(0x8B8B8B)
    if top_left:
        return hex_rgba(0x373737)
    if bottom_right:
        return WHITE
    return hex_rgba(0x8B8B8B)


def tab(face, light, edge, selected):
    """A tab top: the panel's outline and bevel on three sides. Its bottom three rows are clear on a tab behind the
    panel; on the selected tab they carry the face and side bevels down over the panel's top edge, so the two join."""
    def pixel(x, y):
        if y >= 13:
            if not selected:
                return CLEAR
            if x == 0 or x == 15:
                return hex_rgba(edge)
            if x <= 2:
                return hex_rgba(light)
            if x >= 13:
                return SHADOW
            return hex_rgba(face)
        near_right = 15 - x
        if (x + y < 2) or (near_right + y < 2):
            return CLEAR
        if x == 0 or y == 0 or near_right == 0 or (x == 1 and y == 1) or (near_right == 1 and y == 1):
            return hex_rgba(edge)
        if y <= 2 or x <= 2:
            return hex_rgba(light) if not (near_right <= 2) else hex_rgba(face)
        if near_right <= 2:
            return SHADOW
        return hex_rgba(face)
    return pixel


def write_png(path, width, height, pixel):
    rows = b"".join(b"\x00" + b"".join(bytes(pixel(x, y)) for x in range(width)) for y in range(height))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))
    print(f"wrote {path} ({width}x{height})")


if __name__ == "__main__":
    root = Path(__file__).resolve().parent.parent / "src/main/resources/assets/lamiaui/textures/gui"
    write_png(root / "panel.png", 16, 16, lambda x, y: panel_pixel(x, y, 16))
    write_png(root / "button.png", 16, 16, button(0x000000))
    write_png(root / "button_highlighted.png", 16, 16, button(0xFFFFFF))
    write_png(root / "button_disabled.png", 16, 16, flat(0x000000, 0x2C2C2C))
    write_png(root / "slider.png", 16, 16, flat(0x000000, 0x3A3A3A))
    write_png(root / "slider_highlighted.png", 16, 16, flat(0xFFFFFF, 0x3A3A3A))
    write_png(root / "checkbox.png", 16, 16, checkbox(0x8B8B8B, False))
    write_png(root / "checkbox_highlighted.png", 16, 16, checkbox(0xFFFFFF, False))
    write_png(root / "checkbox_selected.png", 16, 16, checkbox(0x8B8B8B, True))
    write_png(root / "checkbox_selected_highlighted.png", 16, 16, checkbox(0xFFFFFF, True))
    write_png(root / "scroller.png", 6, 8, scroller)
    write_png(root / "slot.png", 18, 18, slot)
    write_png(root / "tab.png", 16, 16, tab(0xA0A0A0, 0xD8D8D8, 0x000000, False))
    write_png(root / "tab_highlighted.png", 16, 16, tab(0xB4B4B4, 0xFFFFFF, 0xFFFFFF, False))
    write_png(root / "tab_selected.png", 16, 16, tab(0xC6C6C6, 0xFFFFFF, 0x000000, True))
    # Plain white for fills drawn as textured quads in the world.
    write_png(root / "white.png", 4, 4, lambda x, y: (255, 255, 255, 255))
