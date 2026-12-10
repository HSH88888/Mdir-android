#!/usr/bin/env python3
"""MDIR v1.0.11 시안 — ① 회전 전(세로) 재생 ② 기기를 돌려도 같은 자리에서 이어 재생
③ v1.0.10: 바를 숨기면 남던 안내 글씨(지움) ④ v1.0.11: 바를 숨기면 영상만.

app/src 의 실제 색·치수(PlayerBars / VideoFit)를 그대로 옮겨 그린다 (실기기 캡처 아님).
"""
import os

from PIL import Image, ImageDraw

from preview import BLUE, BLACK, PAGE, SANS, Ui, font
from preview_110 import video_frame, key as vkey, dim, V_KEY, V_GAP, V_PAD, V_TOP, V_TIME, V_SEEK

VER = "v1.0.11"
RED = (255, 96, 96)

LABELS = ["◀ 이전", "⏸ 일시정지", "다음 ▶", "잠금",
          "-10초", "+10초", "배속 1.0x", "비율 맞춤",
          "회전 0°", "소리 8/15", "밝기 60%"]


def bar_rows(w):
    cols = int((w - V_PAD * 2 + V_GAP) // (88 + V_GAP))
    cols = max(3, min(6, cols))
    return cols, (11 + cols - 1) // cols


def video_screen(img, w, h, s, bars=True, clock="0:41 / 3:45", hint=False):
    u = Ui(img, s)
    th = BLACK
    cols, rows = bar_rows(w)
    bot = 0 if not bars else (V_PAD * 2 + V_TIME + V_SEEK + V_GAP
                              + rows * V_KEY + (rows - 1) * V_GAP)
    top = 0 if not bars else V_TOP

    u.rect(0, 0, w, h, fill=(0, 0, 0))
    video_frame(u, w, h, top, bot)

    if bars:
        # 위 바 — 제목·위치·[✕]
        u.rect(0, 0, w, top, fill=(6, 8, 10))
        u.hline(0, top, w, th["cyan"])
        u.text(6, top / 2, "▶ VID_0012.mp4   4 / 7", th["white"], 12.5, anchor="lm")
        u.rect(w - top, 0, top, top, fill=th["bg"], outline=th["yellow"])
        u.text(w - top / 2, top / 2, "✕", th["yellow"], 14, anchor="mm")

        # 아래 바 — 시간·시크바·단추
        by = h - bot
        u.rect(0, by, w, bot, fill=(6, 8, 10))
        u.hline(0, by, w, th["cyan"])
        u.text(V_PAD, by + V_PAD + V_TIME - 2, clock, th["pale"], 11, anchor="ls")
        sy = by + V_PAD + V_TIME
        u.rect(V_PAD, sy + V_SEEK / 2 - 2.5, w - V_PAD * 2, 5, fill=th["dim"])
        prog = 0.19
        u.rect(V_PAD, sy + V_SEEK / 2 - 2.5, (w - V_PAD * 2) * prog, 5, fill=th["yellow"])
        u.d.ellipse([u.px(V_PAD + (w - V_PAD * 2) * prog - 5), u.px(sy + V_SEEK / 2 - 5),
                     u.px(V_PAD + (w - V_PAD * 2) * prog + 5), u.px(sy + V_SEEK / 2 + 5)],
                    fill=th["white"])

        y = by + V_PAD + V_TIME + V_SEEK + V_GAP
        i = 0
        while i < len(LABELS):
            n = min(cols, len(LABELS) - i)
            cell = (w - V_PAD * 2 - V_GAP * (n - 1)) / n
            x = V_PAD
            for _ in range(n):
                vkey(u, th, x, y, cell, V_KEY, LABELS[i], sp=12.5)
                x += cell + V_GAP
                i += 1
            y += V_KEY + V_GAP

    if hint:
        # v1.0.10 이 바 숨김 상태에서 늘 그리던 한 줄 — v1.0.11 에서 지웠다 (빨간 줄로 표시)
        ty = h - 12
        u.text(w / 2, ty, "가운데 탭 = 제어 바 · 왼쪽/오른쪽 1/3 = 이전/다음",
               (110, 110, 120), 9.5, anchor="mm")
        tw = u.tw("가운데 탭 = 제어 바 · 왼쪽/오른쪽 1/3 = 이전/다음", 9.5)
        u.d.line([(u.px(w / 2 - tw / 2 - 2), u.px(ty + 0.5)),
                  (u.px(w / 2 + tw / 2 + 2), u.px(ty - 1.5))], fill=RED, width=max(2, u.px(1)))


def video_rotated(img, w, h, s):
    """돌린 화면 — 같은 시각(0:41)에서 이어서, 아래 바는 2줄(6칸)로 다시 배치."""
    video_screen(img, w, h, s, bars=True, clock="0:41 / 3:45")


def wrap(draw, text, maxw, fnt):
    """글자 폭을 재며 줄바꿈 — 캡션이 서로 겹치지 않게."""
    lines, cur = [], ""
    for word in text.split(" "):
        trial = (cur + " " + word).strip()
        if draw.textlength(trial, font=fnt) <= maxw or not cur:
            cur = trial
        else:
            lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def render(s=1.4):
    FW, FH = 380, 620            # 접은 화면 (세로)
    RW, RH = 620, 380            # 돌린 화면 (가로)
    gap = int(26 * s)
    mx = int(28 * s)
    top = int(168 * s)

    cells = [
        (lambda im, w, h, sc: video_screen(im, w, h, sc, bars=True, clock="0:41 / 3:45"),
         FW, FH,
         "① 회전 전 — 접은 화면(380dp)에서 0:41 재생 중. 아래 바는 4칸 × 3줄"),
        (video_rotated, RW, RH,
         "② 기기를 돌려도 재생이 끊기지 않는다 — 같은 0:41 그대로. 폭 620dp 에 맞춰 아래 바는 6칸 × 2줄로 다시 배치 (v1.0.11: 겹침 판이 창에 붙은 채 남아 Surface 가 살아 있다)"),
        (lambda im, w, h, sc: video_screen(im, w, h, sc, bars=False, hint=True),
         FW, FH,
         "③ v1.0.10 — 바를 숨기면 화면 아래에 안내 글씨가 남았다 (v1.0.11 에서 지움)"),
        (lambda im, w, h, sc: video_screen(im, w, h, sc, bars=False, hint=False),
         FW, FH,
         "④ v1.0.11 — 바를 숨기면 안내 글씨 없이 영상만. 가운데 탭 = 바, 좌·우 1/3 = 이전/다음"),
    ]

    cw_fold = int(FW * s)
    cw_rot = int(RW * s)
    W = mx * 2 + cw_fold * 3 + cw_rot + gap * 3
    cap_font = font(SANS, int(14 * s))
    cap_lines = 3
    H = top + int(FH * s) + int(18 * s) + cap_lines * int(24 * s) + int(40 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(14 * s)),
           "MDIR " + VER + " — 회전해도 동영상이 끊기지 않는다 · 바 숨김 안내 글씨 삭제",
           font=font(SANS, int(31 * s)), fill=(16, 16, 22))
    d.text((mx, int(54 * s)),
           "① 회전 전에는 세로 화면(380dp)의 영상 영역에 맞춰 재생합니다. 아래 바는 폭에 따라 4칸 × 3줄.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(78 * s)),
           "② 기기를 돌리면 v1.0.10 은 화면을 다시 그리며 videoPlayer.close() 로 영상을 닫았습니다(기기에 따라 강제 종료). v1.0.11 은 사진·동영상을 떼지 않는 겹침 판(overlayHost)에 얹어 재생을 그대로 이어 가고,",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(102 * s)),
           "   영상 자리는 VideoFit 이 매번 다시 재므로 폭이 넓어지면 아래 바가 3줄 → 2줄로 낮아져 영상이 바 밑으로 들어가지 않습니다. 위·아래 바는 화면에 맞춰 가운데 정렬.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(126 * s)),
           "③④ 바를 숨긴 상태의 \"가운데 탭 = 제어 바 · 왼쪽/오른쪽 1/3 = 이전/다음\" 안내 글씨를 지웠습니다 — 조작은 그대로(가운데 탭 = 바, 좌·우 1/3 = 이전/다음).",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))

    ox = mx
    for fn, fw, fh, cap in cells:
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), (0, 0, 0))
        fn(sc, fw, fh, s)
        oy = top
        d.rectangle([ox - 1, oy - 1, ox + sc.width, oy + sc.height], outline=(190, 190, 196))
        img.paste(sc, (ox, oy))
        lines = wrap(d, cap, sc.width, cap_font)
        cy = oy + sc.height + int(16 * s)
        for ln in lines[:cap_lines]:
            d.text((ox, cy), ln, font=cap_font, fill=(20, 20, 26))
            cy += int(24 * s)
        ox += sc.width + gap

    d.text((mx, H - int(18 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (실기기 캡처 아님) — PlayerBars·VideoFit 이 잰 자리 그대로.",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.11-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
