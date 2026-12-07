#!/usr/bin/env python3
"""MDIR 앱 아이콘 생성 — 코발트 블루 바탕 + 청록 2패널 + 노란 테두리."""
import os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "res")
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

BG = (0, 0, 170)
CYAN = (0, 255, 255)
YELLOW = (255, 255, 85)
TEAL = (0, 170, 170)
DEEP = (0, 20, 80)

FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationMono-Bold.ttf",
]


def font(size):
    for p in FONT_CANDIDATES:
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def draw(size):
    s = 8  # 슈퍼샘플링 배율
    im = Image.new("RGB", (size * s, size * s), BG)
    d = ImageDraw.Draw(im)
    n = size * s

    # 바깥 테두리
    d.rectangle([0, 0, n - 1, n - 1], outline=CYAN, width=max(2, n // 48))
    # 상단 제목 띠
    bar = int(n * 0.16)
    d.rectangle([0, 0, n - 1, bar], fill=TEAL)
    d.text((n * 0.06, bar * 0.12), "MDIR", font=font(int(bar * 0.62)), fill=(0, 0, 0))

    # 2패널
    top = bar + int(n * 0.05)
    gap = int(n * 0.04)
    w = (n - gap * 3) // 2
    h = int(n * 0.52)
    d.rectangle([gap, top, gap + w, top + h], fill=TEAL, outline=YELLOW, width=max(2, n // 64))
    d.rectangle([gap * 2 + w, top, gap * 2 + w * 2, top + h], outline=CYAN, width=max(2, n // 64))
    # 오른쪽 패널의 줄들
    for i in range(4):
        y = top + int(h * (0.16 + i * 0.2))
        d.rectangle([gap * 2 + w + int(w * 0.1), y,
                     gap * 2 + w + int(w * (0.85 - i * 0.12)), y + max(1, n // 80)], fill=CYAN)
    # 기능키 줄
    ky = top + h + int(n * 0.06)
    kh = int(n * 0.13)
    kw = (n - gap * 4) // 5
    for i in range(5):
        x = gap + i * (kw + gap // 2)
        d.rectangle([x, ky, x + kw, ky + kh], outline=YELLOW, width=max(1, n // 96))
    return im.resize((size, size), Image.LANCZOS)


def main():
    for dens, px in SIZES.items():
        folder = os.path.join(OUT, "mipmap-" + dens)
        os.makedirs(folder, exist_ok=True)
        draw(px).save(os.path.join(folder, "ic_launcher.png"))
        print("wrote", folder)


if __name__ == "__main__":
    main()
