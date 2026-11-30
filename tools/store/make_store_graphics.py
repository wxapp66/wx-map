"""Draws the Google Play store graphics from the same geometry as the launcher icon.

Writes store/icon-512.png (512x512 app icon) and store/feature-graphic.png (1024x500).
Usage: python3 tools/store/make_store_graphics.py [font.ttf]
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

NAVY = (31, 58, 95)
GREEN = (67, 160, 71)
WHITE = (255, 255, 255)
SS = 4  # supersampling factor for smooth edges

# Geometry in adaptive-icon units (108 x 108 canvas), matching ic_launcher_foreground.xml.
STAFF = [((52.8, 52.8), (35, 35)), ((35, 35), (43.5, 26.5)), ((40, 40), (48.5, 31.5))]
CIRCLE_C, CIRCLE_R, STROKE = (62, 62), 13, 3.0


def draw_symbol(img, scale, ox, oy):
    """Draws the station-model symbol; (ox, oy) is where icon unit (0, 0) lands, in pixels."""
    d = ImageDraw.Draw(img)
    p = lambda x, y: (ox + x * scale, oy + y * scale)
    w = STROKE * scale
    for a, b in STAFF:
        d.line([p(*a), p(*b)], fill=WHITE, width=round(w))
        for x, y in (a, b):  # round caps
            cx, cy = p(x, y)
            d.ellipse([cx - w / 2, cy - w / 2, cx + w / 2, cy + w / 2], fill=WHITE)
    cx, cy = p(*CIRCLE_C)
    r = CIRCLE_R * scale
    box = [cx - r, cy - r, cx + r, cy + r]
    d.ellipse(box, fill=GREEN)
    d.pieslice(box, start=-90, end=0, fill=WHITE)  # top-right quarter: scattered cloud
    d.ellipse([cx - r - w / 2, cy - r - w / 2, cx + r + w / 2, cy + r + w / 2], outline=WHITE, width=round(w))


def icon_512(path):
    size = 512 * SS
    img = Image.new("RGB", (size, size), NAVY)
    # Launchers show the central 72 of 108 units; map that region onto the full image.
    scale = size / 72
    draw_symbol(img, scale, -18 * scale, -18 * scale)
    img.resize((512, 512), Image.LANCZOS).save(path)


def feature_graphic(path, font_file):
    w, h = 1024 * SS, 500 * SS
    img = Image.new("RGB", (w, h), NAVY)
    scale = 6.4 * SS
    draw_symbol(img, scale, 70 * SS - 30 * scale, h / 2 - 54 * scale)
    d = ImageDraw.Draw(img)
    x = 430 * SS
    title_size = 96
    while True:  # largest title that fits between x and the right margin
        title = ImageFont.truetype(font_file, title_size * SS)
        try:
            title.set_variation_by_axes([700])
        except Exception:
            pass
        if ImageDraw.Draw(img).textlength("METAR Map", font=title) <= w - x - 60 * SS:
            break
        title_size -= 2
    sub = ImageFont.truetype(font_file, 38 * SS)
    try:
        sub.set_variation_by_axes([400])
    except Exception:
        pass  # not a variable font
    d.text((x, 150 * SS), "METAR Map", font=title, fill=WHITE)
    d.text((x, 280 * SS), "Live aviation weather for", font=sub, fill=(210, 222, 238))
    d.text((x, 330 * SS), "every US reporting station", font=sub, fill=(210, 222, 238))
    # Flight-category dots
    # VFR, MVFR, IFR, LIFR
    for i, c in enumerate([(67, 160, 71), (30, 136, 229), (229, 57, 53), (216, 27, 196)]):
        cx, cy, r = x + (14 + i * 46) * SS, 415 * SS, 13 * SS
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=c, outline=WHITE, width=3 * SS)
    img.resize((1024, 500), Image.LANCZOS).save(path)


if __name__ == "__main__":
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "store")
    font = sys.argv[1] if len(sys.argv) > 1 else "/usr/share/fonts/google-noto-vf/NotoSans[wght].ttf"
    icon_512(os.path.join(root, "icon-512.png"))
    feature_graphic(os.path.join(root, "feature-graphic.png"), font)
    print("wrote store/icon-512.png and store/feature-graphic.png")
