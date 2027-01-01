#!/usr/bin/env python3
"""Crops, grades and converts the stock photos of the app to WebP (sources and credits: THIRD_PARTY_NOTICES.md).

Put the originals, named <Pexels id>.jpg, in a folder and run: python prepare_photos.py <folder>
"""
import sys
from pathlib import Path

from PIL import Image, ImageEnhance

OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/drawable-nodpi"

# name: (Pexels id, crop as left, top, right, bottom fractions, width in px, brightness, contrast, colour gains)
PHOTOS = {
    "photo_clock": (6598717, (0.10, 0.08, 1.0, 0.86), 1200, 0.62, 1.35, (1.06, 0.97, 0.84)),
    "photo_tournament": (28397728, (0.30, 0.50, 0.88, 1.0), 1200, 1.35, 1.0, (1.05, 1.0, 0.92)),
    "photo_play": (6114958, (0.15, 0.0, 1.0, 1.0), 900, 0.9, 1.0, (1.0, 1.0, 1.0)),
    "photo_bot": (8438864, (0.0, 0.0, 1.0, 0.90), 800, 0.9, 1.0, (1.0, 1.0, 1.0)),
    "photo_bot_wide": (8438943, (0.0, 0.0, 1.0, 1.0), 1200, 0.9, 1.0, (1.0, 1.0, 1.0)),
    "photo_manual": (10626010, (0.0, 0.06, 1.0, 1.0), 1200, 1.0, 1.0, (1.0, 1.0, 1.0)),
    "photo_library": (6114957, (0.0, 0.10, 1.0, 1.0), 1200, 0.8, 1.0, (1.0, 1.0, 1.0)),
}

if __name__ == "__main__":
    for name, (source, box, width, brightness, contrast, gains) in PHOTOS.items():
        image = Image.open(Path(sys.argv[1]) / f"{source}.jpg").convert("RGB")
        w, h = image.size
        image = image.crop((round(box[0] * w), round(box[1] * h), round(box[2] * w), round(box[3] * h)))
        image = image.resize((width, round(width * image.height / image.width)), Image.LANCZOS)
        image = ImageEnhance.Brightness(image).enhance(brightness)
        image = ImageEnhance.Contrast(image).enhance(contrast)
        image = Image.merge("RGB", [band.point(lambda v, g=g: min(255, round(v * g))) for band, g in zip(image.split(), gains)])
        target = OUT / f"{name}.webp"
        image.save(target, "WEBP", quality=76, method=6)
        print(f"{target.name}: {image.width}x{image.height}, {target.stat().st_size // 1024} KB")
