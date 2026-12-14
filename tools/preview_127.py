#!/usr/bin/env python3
"""MDIR v1.0.27 시안 — 사진 크게 보기 2줄 맨 오른쪽 `[종료]` + 한 번 탭 구역 양 끝 20%.

접은 폴드8(374dp) 폭에 바로 그린다. 아래 2줄 여섯 칸의 폭은 `PhotoBars.row2Weights` 와
같은 규칙(한글 1em · 숫자·영문 0.6em · 빈칸 0.5em + 단추마다 0.8em)으로 잰 값이다.
단추 글자가 좁으면 실제 `navKey` 처럼 9sp 까지 줄인다 — 잘리지 않는지 눈으로 본다.

app/src 의 실제 색·치수(PhotoBars / ImagePopup)를 그대로 옮겨 그린 목업이다 (실기기 캡처 아님).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from PIL import Image, ImageDraw

import preview

preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, Ui
from preview_110 import key, photo_img, dim

VER = "v1.0.27"

# ── PhotoBars 와 같은 값
P_ROW, P_GAP, P_PAD, P_HINT = 44.0, 4.0, 4.0, 14.0
P_ROW1 = (0.29, 0.42, 0.29)
P_KEEP = 0.80

W, H = 374, 800                    # 접은 폴드8 화면 (dp)
S = 2                              # 1dp = 2px


def char_em(ch):
    if ch == " ":
        return 0.5
    o = ord(ch)
    if 0xAC00 <= o <= 0xD7A3 or 0x3131 <= o <= 0x318E or 0x4E00 <= o <= 0x9FFF \
            or 0xFF01 <= o <= 0xFF60:
        return 1.0
    return 0.6


def em_width(s):
    return sum(char_em(c) for c in s)


def row2_weights(labels):
    need = [em_width(s) + P_KEEP for s in labels]
    total = sum(need)
    return [n / total for n in need]


def dashed_v(u, x, y, h, color, step=6, seg=3):
    yy = y
    while yy < y + h:
        u.d.line([(u.px(x), u.px(yy)), (u.px(x), u.px(min(y + h, yy + seg)))],
                 fill=color, width=max(1, u.px(1)))
        yy += step


def screen(fname, labels, on_idx=(), hint=None):
    img = Image.new("RGB", (W * S, H * S), (0, 0, 0))
    u = Ui(img, S)
    th = BLUE

    # 뒤 화면(사진 목록) — 겹침 판 위에 떠 있는 느낌
    u.rect(0, 0, W, H, fill=th["bg"])
    for i in range(4):
        u.rect(6, 40 + i * 20, W - 12, 18,
               fill=th["cursor"] if i == 1 else th["bg"], outline=th["cyan"])
        u.text(10, 49 + i * 20, ["..", "사진", "IMG_1042.jpg", "IMG_1043.jpg"][i],
               th["white"], 10, anchor="lm")
    dim(img, 200)

    # v1.0.24 — 창이 화면 끝까지
    bx, by, bw, bh = 0.0, 0.0, float(W), float(H)
    foot = P_ROW * 2 + P_GAP + P_HINT
    u.rect(bx, by, bw, bh, fill=th["bg"], outline=th["cyan"])

    # 제목줄 22dp + [✕]
    u.rect(bx + 1, by + 1, bw - 2, 21, fill=th["cursor"])
    u.text(bx + 5, by + 11, u.fit("사진 크게 보기 — IMG_1042.jpg", bw - 40, 12), th["black"], 12,
           anchor="lm")
    u.rect(bx + bw - 23, by + 3, 18, 18, fill=th["yellow"])
    for a, b in (((bx + bw - 19, by + 7), (bx + bw - 9, by + 17)),
                 ((bx + bw - 9, by + 7), (bx + bw - 19, by + 17))):
        u.d.line([(u.px(a[0]), u.px(a[1])), (u.px(b[0]), u.px(b[1]))],
                 fill=th["bg"], width=max(1, u.px(1)))
    u.text(bx + 5, by + 30, u.fit("1920 × 1080   2.4M   확대 1.0×   3 / 2906   회전 90°",
                                  bw - 10, 9), th["pale"], 9, anchor="lm")

    # 사진 자리
    area = (bx + 4, by + 36, bw - 8, bh - 36 - foot)
    u.rect(*area, fill=(0, 0, 0))
    photo_img(u, area, 90)

    # 한 번 탭 구역 — 양 끝 20% / 가운데 60%
    ax, ay, aw, ah = area
    dashed_v(u, ax + aw * 0.2, ay, ah, th["yellow"])
    dashed_v(u, ax + aw * 0.8, ay, ah, th["yellow"])
    u.text(ax + aw * 0.10, ay + 12, "이전 20%", th["yellow"], 9, anchor="mm")
    u.text(ax + aw * 0.50, ay + 12, "가운데 60% = 바 토글 · 두 번 탭 2.5배", th["yellow"], 9,
           anchor="mm")
    u.text(ax + aw * 0.90, ay + 12, "다음 20%", th["yellow"], 9, anchor="mm")

    # 1줄 — [◀ 이전] [3 / 2906] [다음 ▶]
    fy = by + bh - foot
    inner = bw - P_PAD * 2 - P_GAP * 2
    x = bx + P_PAD
    x1w = inner * P_ROW1[0]
    key(u, th, x, fy, x1w, P_ROW, "◀ 이전", sp=13)
    x += x1w + P_GAP
    pw = inner * P_ROW1[1]
    u.rect(x, fy, pw, P_ROW, fill=th["bg"], outline=th["cyan"])
    u.text(x + pw / 2, fy + P_ROW / 2 + 0.5, "3 / 2906", th["cyan"], 15, anchor="mm")
    x += pw + P_GAP
    key(u, th, x, fy, inner * P_ROW1[2], P_ROW, "다음 ▶", sp=13)

    # 2줄 — 여섯 칸 (글자 길이에 비례)
    y2 = fy + P_ROW + P_GAP
    inner2 = bw - P_PAD * 2 - P_GAP * 5
    x = bx + P_PAD
    for i, (frac, lab) in enumerate(zip(row2_weights(labels), labels)):
        kw = inner2 * frac
        key(u, th, x, y2, kw, P_ROW, lab, on=(i in on_idx))
        x += kw + P_GAP

    u.text(bx + bw / 2, by + bh - 5,
           hint or "가운데 탭 = 바 토글 · 양끝 20% = 이전/다음 · 밀어서 넘기기 · 두 번 탭 = 2.5배",
           th["pale"], 9, anchor="mm")
    img.save(fname)
    print(fname, img.size)


if __name__ == "__main__":
    out = os.path.dirname(os.path.abspath(__file__))
    # 가장 긴 글자 상태 — 회전 90° · 고정 ON · 자동맞춤 ON
    screen(os.path.join(out, "mdir-1.0.27-preview.png"),
           ["회전 90°", "고정 ON", "자동맞춤 ON", "자동 꺼짐", "전체", "종료"], on_idx=(1, 2))
