#!/usr/bin/env python3
"""MDIR v1.0.17 시안 — 글자 크기가 아이콘 타일 이름·[파일 정보] 창까지 함께 가는 모습.

app/src 의 실제 치수를 그대로 옮긴 목업이다 (실기기 캡처 아님).

  · 타일 아래 이름 = min(fontSp, max(12dp, 타일 폭 × 0.24))   (IconGrid.nameSize)
  · 이름 한 줄 높이 = 글자 × 1.25, 이름 영역 = 두 줄 + 15%      (IconGrid.nameLineH·labelH)
  · [파일 정보] 배율 = clamp(fontSp / 13.5, 0.75, 1.75)        (InfoText.scale)
  · 가로 정보창 높이 = round(92dp × clamp(배율, 0.85, 1.5))     (InfoText.heightDp)
"""
import os

from PIL import Image, ImageDraw

import preview
# 이 환경의 글꼴은 .ttf 다 (preview.py 는 .otf 경로를 쓴다).
preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, PAGE, MONO, SANS, Ui, font
from preview_107 import edge
from preview_116 import NAMES, dos_tile, ellipsize, trim_left, trim_right, wrap as wrap116

VER = "v1.0.17"
PAD = 4.0
GAP = 2.0
COLS = 4
BREAK = " /\\-_.()·,"


# ─────────────────────────────────────────── IconGrid·InfoText 와 같은 계산

def name_size(font_sp, tile_w):
    return min(font_sp, max(12.0, tile_w * 0.24))


def name_line_h(name_sp):
    return name_sp * 1.25


def label_h(line_h):
    return line_h * 2 + max(1.0, line_h * 0.15)


def line_top(line_h, k):
    return k * (line_h + max(1.0, line_h * 0.15))


def info_scale(font_sp):
    return min(1.75, max(0.75, font_sp / 13.5))


def height_scale(font_sp):
    return min(1.5, max(0.85, info_scale(font_sp)))


def height_dp(font_sp):
    return round(92 * height_scale(font_sp))


def fit(u, s, maxw, sp):
    if u.tw(s, sp) <= maxw:
        return s
    n = len(s) - 1
    while n > 0:
        t = trim_right(s[:n]) + "\u2026"
        if len(t) > 1 and u.tw(t, sp) <= maxw:
            return t
        n -= 1
    return "\u2026"


def wrap(u, name, maxw, sp):
    """IconGrid.wrapName — 글자 폭을 그 sp 로 잰다."""
    tw = lambda t: u.tw(t, sp)
    out = ["", ""]
    if not name:
        return out
    if tw(name) <= maxw:
        out[0] = name
        return out
    fit_i = 0
    for i in range(1, len(name) + 1):
        if tw(name[:i]) <= maxw:
            fit_i = i
        else:
            break
    if fit_i <= 0:
        out[0] = ellipsize(name, maxw, tw)
        return out
    if fit_i >= len(name):
        out[0] = name
        return out
    cut = fit_i
    for j in range(fit_i, max(1, fit_i - 6), -1):
        if name[j - 1] in BREAK and trim_right(name[:j]):
            cut = j
            break
    out[0] = trim_right(name[:cut])
    out[1] = ellipsize(trim_left(name[cut:]), maxw, tw)
    return out


# ─────────────────────────────────────────── 그리기

def info_box(u, th, x, y, w, ds, font_sp):
    """[파일 정보] 가로 창 — InfoText 배율로 네 줄."""
    sc = info_scale(font_sp)
    u.rect(x, y, w, ds, fill=th["bg"], outline=th["cyan"])
    box = min(ds - 8, 76.0)
    ix = x + 4 + 2
    iy = y + (ds - box) / 2
    u.rect(ix + 1, iy + 1, box - 2, box - 2, fill=th["bg"], outline=th["yellow"])
    u.rect(ix + box * 0.3, iy + box * 0.28, box * 0.4, box * 0.34, fill=th["yellow"])
    tx = ix + box + 8
    maxw = x + w - tx - 6
    lh = (ds - 8) / 4
    lines = [
        ("WalkieTalkie_2026.apk", 11.5 * sc, th["yellow"]),
        ("/storage/emulated/0/Download/A/WalkieTalkie_2026.apk", 10.0 * sc, th["pale"]),
        ("안드로이드 앱 (APK)  ·  2.4M (2,517,196 바이트)", 10.0 * sc, th["white"]),
        ("수정 2026-12-13 20:14   권한 -rw-rw----", 10.0 * sc, th["pale"]),
    ]
    for i, (s, sp, col) in enumerate(lines):
        asc = sp * 0.93
        th_txt = sp * 1.17
        by = iy + i * lh + (lh - th_txt) / 2 + asc - 0.4
        u.text(tx, by, fit(u, s, maxw, sp), col, sp, anchor="ls")


def grid_screen(img, w, h, s, font_sp):
    u = Ui(img, s)
    th = BLUE
    u.rect(0, 0, w, h, fill=th["bg"])

    head_h = 24.0
    u.text(4, head_h / 2 + 1, "/storage/emulated/0/Download", th["cyan"], 10, anchor="lm")
    u.text(w - 4, head_h / 2 + 1, "8개 %d열" % COLS, th["cyan"], 10, anchor="rm")
    u.hline(0, head_h, w, th["cyan"])

    ds = height_dp(font_sp)
    body_h = h - head_h - 2 - ds - 4

    tile_w = (w - PAD * 2 - GAP * (COLS - 1)) / COLS
    nsp = name_size(font_sp, tile_w)
    lh = label_h(name_line_h(nsp))
    row_h = tile_w + lh + GAP
    tile_h = row_h - GAP
    name_w = (tile_w - GAP) - 4.0

    asc = nsp * 0.93
    text_h = nsp * 1.17

    def baseline(band_top, k):
        return band_top + line_top(name_line_h(nsp), k) + (name_line_h(nsp) - text_h) / 2 + asc - 0.4

    top = head_h + 2
    for i, (kind, name) in enumerate(NAMES):
        r, c = divmod(i, COLS)
        x = PAD + c * (tile_w + GAP)
        y = top + r * row_h
        if y + tile_h > top + body_h:
            break
        cur = (i == 3)
        dos_tile(u, th, x, y, tile_w - GAP, tile_h, kind, name, cursor=cur)
        color = th["black"] if cur else th["white"]
        cx = x + (tile_w - GAP) / 2
        band = y + tile_w
        for k, ln in enumerate(wrap(u, name, name_w, nsp)):
            if not ln:
                continue
            u.text(cx, baseline(band, k), ln, color, nsp, anchor="ms")

    info_box(u, th, 0, h - ds, w, ds, font_sp)


def render(s=1.5):
    FW, FH = 411, 470
    gap = int(30 * s)
    mx = int(28 * s)
    top = int(150 * s)

    W = mx * 2 + int(FW * s) * 3 + gap * 2
    H = top + int(FH * s) + int(88 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)

    d.text((mx, int(12 * s)),
           "MDIR " + VER + " — 글자 크기가 목록·아이콘 이름·[파일 정보]에 함께 걸립니다",
           font=font(SANS, int(30 * s)), fill=(16, 16, 22))
    d.text((mx, int(56 * s)),
           "① [가-] 최소 9sp  ② 기본 13.5sp  ③ [가+] 최대 27sp — 타일이 좁으면 타일 폭의 24%(최소 12dp)에서 멈춥니다.",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))
    d.text((mx, int(80 * s)),
           "아래 [파일 정보] 창은 이름·경로·종류·크기·수정·권한이 같은 배율로 커지고, 가로 창 높이도 92dp → 138dp 로 늘어 네 줄이 겹치지 않습니다.",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    ox = mx
    for fsp, cap in ((9.0, "① 9sp (최소)"), (13.5, "② 13.5sp (기본)"), (27.0, "③ 27sp (최대)")):
        sc = Image.new("RGB", (int(round(FW * s)), int(round(FH * s))), BLUE["bg"])
        grid_screen(sc, FW, FH, s, fsp)
        edge(img, ox, top, sc.width, sc.height, s)
        img.paste(sc, (ox, top))
        d.text((ox - int(2 * s), top + sc.height + int(18 * s)),
               "%s — 타일 이름 %.1fsp · 정보 %.0fsp · 높이 %ddp"
               % (cap, name_size(fsp, (FW - PAD * 2 - GAP * (COLS - 1)) / COLS), 11.5 * info_scale(fsp), height_dp(fsp)),
               font=font(SANS, int(15 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(24 * s)),
           "app/src 의 실제 치수(IconGrid.nameSize·labelH, InfoText.scale·heightDp)를 옮긴 목업입니다 (실기기 캡처 아님).",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.5)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..",
                                       "downloads", "mdir-1.0.17-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
