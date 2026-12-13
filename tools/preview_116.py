#!/usr/bin/env python3
"""MDIR v1.0.16 시안 — 아이콘 보기 이름 두 줄 (① v1.0.15 한 줄 ② v1.0.16 두 줄).

app/src 의 실제 치수를 그대로 옮긴 목업이다 (실기기 캡처 아님).

  · IconGrid: pad 4dp · gap 2dp · 이름 한 줄 14dp · 두 줄이면 14*2 + 14*15% = 30.1dp
  · 이름 글자 = min(패널 13.5sp, max(8sp, 14*0.82)) = 11.5sp (Dos.mono)
  · 이름 폭 = 타일 폭 − 4dp, 넘치면 경로·확장자·공백 경계에서 나누고 둘째 줄만 …
"""
import os

from PIL import Image, ImageDraw

import preview
# 이 환경의 글꼴은 .ttf 다 (preview.py 는 .otf 경로를 쓴다).
preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, PAGE, MONO, SANS, Ui, font
from preview_107 import edge

VER = "v1.0.16"

PAD = 4.0
GAP = 2.0
LINE_H = 14.0
NAME_SP = 11.5
COLS = 4
BREAK = " /\\-_.()·,"

NAMES = [
    ("up", ".."),
    ("folder", "Download"),
    ("folder", "A"),
    ("apk", "WalkieTalkie_2026.apk"),
    ("photo", "IMG_20261213_201436.jpg"),
    ("pdf", "보고서_최종_수정본.pdf"),
    ("folder", "스크린샷"),
    ("zip", "Rust-llm-pet-backup.zip"),
]


# ─────────────────────────────────────────── IconGrid 와 같은 계산

def label_h(line_h=LINE_H):
    return line_h * 2 + max(1.0, line_h * 0.15)


def line_top(line_h, k):
    return k * (line_h + max(1.0, line_h * 0.15))


def trim_left(s):
    return s.lstrip(" ")


def trim_right(s):
    return s.rstrip(" ")


def wrap(name, maxw, tw):
    out = ["", ""]
    if not name:
        return out
    if tw(name) <= maxw:
        out[0] = name
        return out
    fit = 0
    for i in range(1, len(name) + 1):
        if tw(name[:i]) <= maxw:
            fit = i
        else:
            break
    if fit <= 0:
        out[0] = ellipsize(name, maxw, tw)
        return out
    if fit >= len(name):
        out[0] = name
        return out
    cut = fit
    for j in range(fit, max(1, fit - 6), -1):
        if name[j - 1] in BREAK and trim_right(name[:j]):
            cut = j
            break
    out[0] = trim_right(name[:cut])
    out[1] = ellipsize(trim_left(name[cut:]), maxw, tw)
    return out


def ellipsize(s, maxw, tw):
    if tw(s) <= maxw:
        return s
    n = len(s) - 1
    while n > 0:
        t = trim_right(s[:n]) + "\u2026"
        if len(t) > 1 and tw(t) <= maxw:
            return t
        n -= 1
    return "\u2026"


# ─────────────────────────────────────────── 그리기

def dos_tile(u, th, x, y, w, h, kind, name, cursor=False):
    u.rect(x, y, w, h, fill=th["cursor"] if cursor else th["bg"],
           outline=th["yellow"] if cursor else th["cyan"])
    inner = min(w, h) - 2
    if kind == "folder":
        fy = y + 1 + inner * 0.24
        u.rect(x + 1 + inner * 0.16, fy, inner * 0.66, inner * 0.44, fill=th["yellow"])
        u.rect(x + 1 + inner * 0.16, fy - inner * 0.12, inner * 0.32, inner * 0.14, fill=th["yellow"])
    elif kind == "up":
        u.rect(x + 1 + inner * 0.16, y + 1 + inner * 0.30, inner * 0.66, inner * 0.42, fill=th["yellow"])
        u.rect(x + 1 + inner * 0.16, y + 1 + inner * 0.20, inner * 0.32, inner * 0.12, fill=th["yellow"])
        ax, ay = x + w / 2, y + 1 + inner * 0.42
        u.d.polygon([(u.px(ax), u.px(ay)),
                     (u.px(ax + inner * 0.15), u.px(ay + inner * 0.15)),
                     (u.px(ax + inner * 0.05), u.px(ay + inner * 0.15)),
                     (u.px(ax + inner * 0.05), u.px(ay + inner * 0.28)),
                     (u.px(ax - inner * 0.05), u.px(ay + inner * 0.28)),
                     (u.px(ax - inner * 0.05), u.px(ay + inner * 0.15)),
                     (u.px(ax - inner * 0.15), u.px(ay + inner * 0.15))], fill=th["bg"])
    elif kind == "photo":
        u.rect(x + 1 + inner * 0.14, y + 1 + inner * 0.20, inner * 0.72, inner * 0.54,
               fill=(120, 170, 160))
        u.rect(x + 1 + inner * 0.14, y + 1 + inner * 0.58, inner * 0.72, inner * 0.16,
               fill=(70, 120, 110))
    else:
        pl = x + 1 + inner * 0.24
        pr = x + 1 + inner * 0.76
        pt = y + 1 + inner * 0.16
        pb = y + 1 + inner * 0.84
        u.rect(pl, pt, pr - pl, pb - pt, fill=(255, 255, 255), outline=th["bg"])
        u.d.polygon([(u.px(pr - inner * 0.16), u.px(pt)), (u.px(pr), u.px(pt + inner * 0.16)),
                     (u.px(pr - inner * 0.16), u.px(pt + inner * 0.16))], fill=th["bg"])
        u.text((pl + pr) / 2, pb - inner * 0.13, kind.upper(), th["bg"], 7.5, anchor="mm")


def grid_screen(img, w, h, s, two_lines, version, cursor_idx=3):
    u = Ui(img, s)
    th = BLUE
    u.rect(0, 0, w, h, fill=th["bg"])

    # 패널 머리줄 — 경로 · 개수
    head_h = 24.0
    u.text(4, head_h / 2 + 1, "/storage/emulated/0/Download", th["cyan"], 10, anchor="lm")
    u.text(w - 4, head_h / 2 + 1, "8개 %d열" % COLS, th["cyan"], 10, anchor="rm")
    u.hline(0, head_h, w, th["cyan"])

    tile_w = (w - PAD * 2 - GAP * (COLS - 1)) / COLS
    lh = label_h() if two_lines else LINE_H
    row_h = tile_w + lh + GAP
    tile_h = row_h - GAP
    name_w = (tile_w - GAP) - 4.0

    # 안드로이드 FontMetrics 비율(asc 0.93em · desc 0.24em)로 이름 줄을 앉힌다.
    asc = NAME_SP * 0.93
    text_h = NAME_SP * 1.17

    def baseline(band_top, k):
        return band_top + line_top(LINE_H, k) + (LINE_H - text_h) / 2 + asc - 0.4

    top = head_h + 2
    for i, (kind, name) in enumerate(NAMES):
        r, c = divmod(i, COLS)
        x = PAD + c * (tile_w + GAP)
        y = top + r * row_h
        if y > h:
            break
        cur = (i == cursor_idx)
        dos_tile(u, th, x, y, tile_w - GAP, tile_h, kind, name, cursor=cur)

        color = th["black"] if cur else th["white"]
        cx = x + (tile_w - GAP) / 2
        band = y + tile_w
        if two_lines:
            lines = wrap(name, name_w, lambda t: u.tw(t, NAME_SP))
            for k, ln in enumerate(lines):
                if not ln:
                    continue
                u.text(cx, baseline(band, k), ln, color, NAME_SP, anchor="ms")
        else:
            u.text(cx, baseline(band, 0), u.fit(name, name_w, NAME_SP),
                   color, NAME_SP, anchor="ms")

    # 아래 상태줄
    u.text(4, h - 10, version + " — 아이콘 보기 4열", th["pale"], 10, anchor="lm")


def render(s=1.4):
    FW, FH = 411, 560
    gap = int(34 * s)
    mx = int(28 * s)
    top = int(132 * s)

    W = mx * 2 + int(FW * s) * 2 + gap
    H = top + int(FH * s) + int(96 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)

    d.text((mx, int(14 * s)),
           "MDIR " + VER + " — 아이콘 보기, 파일 이름이 두 줄까지 보입니다",
           font=font(SANS, int(31 * s)), fill=(16, 16, 22))
    d.text((mx, int(56 * s)),
           "① v1.0.15: 이름 한 줄 — 타일 폭을 넘으면 `Download/A/Walkie…` 처럼 잘렸습니다.",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))
    d.text((mx, int(80 * s)),
           "② v1.0.16: 이름 영역을 두 줄로 늘리고 경로(/ · 공백 · 마침표)에서 먼저 나눕니다. 둘째 줄도 넘칠 때만 …",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    ox = mx
    for two, ver, cap in ((False, "v1.0.15", "① 지금 (한 줄)"),
                          (True, "v1.0.16", "② v1.0.16 (두 줄)")):
        sc = Image.new("RGB", (int(round(FW * s)), int(round(FH * s))), BLUE["bg"])
        grid_screen(sc, FW, FH, s, two, ver, cursor_idx=3)
        edge(img, ox, top, sc.width, sc.height, s)
        img.paste(sc, (ox, top))
        d.text((ox - int(2 * s), top + sc.height + int(20 * s)), cap,
               font=font(SANS, int(17 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(26 * s)),
           "app/src 의 실제 치수(IconGrid.labelH·wrapName, 이름 11.5sp)를 옮긴 목업입니다 (실기기 캡처 아님).",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..",
                                       "downloads", "mdir-1.0.16-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
