#!/usr/bin/env python3
"""Generate launcher mipmaps and adaptive-icon layers from assets/zkas-miner-logo.png."""

from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "assets" / "zkas-miner-logo.png"
RES = ROOT / "app" / "src" / "main" / "res"

MIPMAP = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
ADAPTIVE = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

# Adaptive layers are 108 dp. The guaranteed safe zone is the inner 66 dp circle.
SAFE_DP = 66
LAYER_DP = 108


def is_teal(pixel):
    r, g, b, a = pixel
    return a > 20 and g > 80 and b > 60 and g > r + 30 and b > r + 20


def teal_bbox(image, y0, y1):
    px = image.load()
    w, h = image.size
    minx, miny, maxx, maxy = w, h, -1, -1
    for y in range(y0, y1):
        for x in range(w):
            if is_teal(px[x, y]):
                minx = min(minx, x)
                miny = min(miny, y)
                maxx = max(maxx, x)
                maxy = max(maxy, y)
    if maxx < 0:
        raise SystemExit("no teal artwork found")
    return minx, miny, maxx, maxy


def knock_out_black(image):
    """Keep teal artwork and its anti-aliased edge; make the black plate transparent."""
    src = image.convert("RGBA")
    out = Image.new("RGBA", src.size, (0, 0, 0, 0))
    sp = src.load()
    op = out.load()
    w, h = src.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = sp[x, y]
            if a == 0:
                continue
            # Near-black plate and hood fill become transparent so the adaptive
            # black background shows through. Dark teal edge pixels stay.
            if g < 36 and b < 36 and r < 36:
                continue
            op[x, y] = (r, g, b, a)
    return out


def figure_artwork(logo):
    # MINER sits below the gap after y=761. Keep the hooded figure and ZKAS badge.
    bbox = teal_bbox(logo, 0, 790)
    pad = 8
    left = max(0, bbox[0] - pad)
    top = max(0, bbox[1] - pad)
    right = min(logo.size[0], bbox[2] + 1 + pad)
    bottom = min(logo.size[1], bbox[3] + 1 + pad)
    return knock_out_black(logo.crop((left, top, right, bottom)))


def fit_in_safe_circle(artwork, canvas):
    safe = canvas * SAFE_DP / LAYER_DP
    # Fit the artwork bounding box inside the safe circle so a circular mask
    # does not clip the pickaxe, hood, or ZKAS badge.
    diagonal = (artwork.size[0] ** 2 + artwork.size[1] ** 2) ** 0.5
    scale = safe / diagonal
    size = (
        max(1, round(artwork.size[0] * scale)),
        max(1, round(artwork.size[1] * scale)),
    )
    fitted = artwork.resize(size, Image.Resampling.LANCZOS)
    layer = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    layer.paste(fitted, ((canvas - size[0]) // 2, (canvas - size[1]) // 2), fitted)
    return layer


def round_icon(figure, size):
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(canvas)
    draw.ellipse((0, 0, size - 1, size - 1), fill=(0, 0, 0, 255))
    # Leave a little margin inside the circle.
    inner = int(size * 0.78)
    fitted = figure.copy()
    fitted.thumbnail((inner, inner), Image.Resampling.LANCZOS)
    canvas.paste(
        fitted,
        ((size - fitted.size[0]) // 2, (size - fitted.size[1]) // 2),
        fitted,
    )
    return canvas


def main():
    logo = Image.open(SOURCE).convert("RGBA")
    figure = figure_artwork(logo)

    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    logo.save(nodpi / "zkas_miner_logo.png", optimize=True)

    for density, size in MIPMAP.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        logo.resize((size, size), Image.Resampling.LANCZOS).save(
            folder / "ic_launcher.png", optimize=True
        )
        round_icon(figure, size).save(folder / "ic_launcher_round.png", optimize=True)

    for density, size in ADAPTIVE.items():
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        fit_in_safe_circle(figure, size).save(
            folder / "ic_launcher_foreground.png", optimize=True
        )

    print("generated launcher icons from", SOURCE)


if __name__ == "__main__":
    main()
