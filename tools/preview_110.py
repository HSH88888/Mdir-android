#!/usr/bin/env python3
"""MDIR v1.0.10 시안 — ① 사진 뷰어 2줄 큰 단추([회전]·[고정]·[자동맞춤])
② 사진 뷰어 전체화면(가운데 1/3 탭 = 바 복귀) ③ 동영상 플레이어 3줄 큰 단추
④ 동영상 가운데 탭 = 바 토글.

app/src 의 실제 색·치수(PhotoBars / PlayerBars)를 그대로 옮겨 그린다 (실기기 캡처 아님).
"""
import os

from PIL import Image, ImageDraw

from preview import BLUE, BLACK, PAGE, SANS, Ui, font
from preview_107 import make_photo, edge

VER = "v1.0.10"
PHOTO = make_photo(360, 640)
PHOTO_L = make_photo(640, 360)

# PhotoBars 와 같은 값
P_ROW, P_GAP, P_PAD, P_HINT = 44.0, 4.0, 4.0, 14.0
P_ROW1 = (0.29, 0.42, 0.29)
P_ROW2 = (0.21, 0.185, 0.245, 0.18, 0.18)

# PlayerBars 와 같은 값
V_KEY, V_GAP, V_PAD, V_TOP, V_TIME, V_SEEK = 46.0, 4.0, 5.0, 34.0, 13.0, 16.0


def dim(img, alpha=120):
    ov = Image.new("RGBA", img.size, (0, 0, 0, alpha))
    img.paste(Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB"), (0, 0))


def key(u, th, x, y, w, h, label, on=False, off=False, sp=12.5):
    """실제 navKey/drawKey 처럼 칸이 좁으면 글자만 9sp 까지 줄인다 (잘리지 않음)."""
    fill = th["yellow"] if on else (th["dim"] if off else th["cursor"])
    u.rect(x, y, w, h, fill=fill, outline=th["yellow"] if not off else th["dim"])
    col = th["black"] if not off else th["bg"]
    while sp > 9.0 and u.tw(label, sp) > w - 8:
        sp -= 0.5
    u.text(x + w / 2, y + h / 2 + 0.5, label, col, sp, anchor="mm")


def photo_img(u, area, deg):
    """사진을 영역에 맞춰(회전 반영) 가운데 붙인다 — ImagePopup 과 같은 계산."""
    ax, ay, aw, ah = area
    src = PHOTO_L
    rot = src.transpose(Image.ROTATE_90) if deg % 180 == 90 else src
    k = min(aw / rot.width, ah / rot.height)
    dw, dh = rot.width * k, rot.height * k
    u.img.paste(rot.resize((max(1, u.px(dw)), max(1, u.px(dh))), Image.LANCZOS),
                (u.px(ax + (aw - dw) / 2), u.px(ay + (ah - dh) / 2)))


def thirds(u, th, x, y, w, h, labels=("◀ 이전", "탭 = 바", "다음 ▶")):
    for i in (1, 2):
        xx = x + w * i / 3
        yy = y
        while yy < y + h:
            u.d.line([(u.px(xx), u.px(yy)), (u.px(xx), u.px(min(y + h, yy + 5)))],
                     fill=(255, 255, 85), width=1)
            yy += 11
    u.text(x + w / 6, y + 13, labels[0], th["yellow"], 9, anchor="mm")
    u.text(x + w / 2, y + 13, labels[1], th["yellow"], 9, anchor="mm")
    u.text(x + w * 5 / 6, y + 13, labels[2], th["yellow"], 9, anchor="mm")


# ─────────────────────────────────────────── ① 사진 뷰어 (접힘 380dp)

def screen_photo(img, w, h, s):
    u = Ui(img, s)
    th = BLUE
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    # 뒤 화면(목록)을 살짝 보이게
    u.rect(0, 0, w, h, fill=th["bg"])
    for i in range(3):
        u.rect(6, 40 + i * 20, w - 12, 18, fill=th["cursor"] if i == 1 else th["bg"],
               outline=th["cyan"])
        u.text(10, 49 + i * 20, ["..", "사진", "IMG_1042.jpg"][i], th["white"], 10, anchor="lm")
    dim(u.img, 200)

    mx = max(8.0, w * 0.06)
    my = max(12.0, h * 0.08)
    bx, by = mx, my
    bw, bh = w - mx * 2, h - my * 2
    foot = P_ROW * 2 + P_GAP + P_HINT
    u.rect(bx, by, bw, bh, fill=th["bg"], outline=th["cyan"])

    # 제목줄 22dp + ✕
    u.rect(bx + 1, by + 1, bw - 2, 21, fill=th["cursor"])
    u.text(bx + 5, by + 11, u.fit("사진 크게 보기 — IMG_1042.jpg", bw - 36, 12), th["black"], 12,
           anchor="lm")
    # [✕] — 글꼴에 없는 글자를 쓰지 않고 두 선으로 그린다 (실제 코드와 같음)
    u.rect(bx + bw - 23, by + 3, 18, 18, fill=th["yellow"])
    for a, b in (((bx + bw - 19, by + 7), (bx + bw - 9, by + 17)),
                 ((bx + bw - 9, by + 7), (bx + bw - 19, by + 17))):
        u.d.line([(u.px(a[0]), u.px(a[1])), (u.px(b[0]), u.px(b[1]))], fill=th["bg"],
                 width=max(1, u.px(1)))
    # 정보 줄 14dp
    u.text(bx + 5, by + 30, u.fit("1920 × 1080   2.4M   확대 1.0×   3 / 2906   회전 90°",
                                  bw - 10, 9), th["pale"], 9, anchor="lm")

    area = (bx + 4, by + 36, bw - 8, bh - 36 - foot)
    u.rect(*area, fill=(0, 0, 0))
    photo_img(u, area, 90)
    thirds(u, th, *area, labels=("◀ 이전", "가운데 탭 = 바", "다음 ▶"))

    # 1줄 — [◀ 이전] [3 / 2906] [다음 ▶]  (44dp)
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

    # 2줄 — [회전 90°] [고정 ON] [자동맞춤 ON] [자동 꺼짐] [전체]
    y2 = fy + P_ROW + P_GAP
    inner2 = bw - P_PAD * 2 - P_GAP * 4
    x = bx + P_PAD
    labels = [("회전 90°", False, False), ("고정 ON", True, False), ("자동맞춤 ON", True, False),
              ("자동 꺼짐", False, False), ("전체", False, False)]
    for frac, (lab, on, off) in zip(P_ROW2, labels):
        kw = inner2 * frac
        key(u, th, x, y2, kw, P_ROW, lab, on=on, off=off)
        x += kw + P_GAP

    u.text(bx + bw / 2, by + bh - 5,
           "가운데 1/3 탭 = 바 토글 · 좌·우 1/3 = 이전/다음 · 밀어 넘기기", th["pale"], 9, anchor="mm")


# ─────────────────────────────────────────── ② 사진 전체화면 (펼침)

def screen_photo_full(img, w, h, s):
    u = Ui(img, s)
    th = BLUE
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    area = (0, 0, w, h)
    photo_img(u, area, 0)
    thirds(u, th, *area, labels=("◀ 이전", "가운데 탭 = 바 다시 보이기", "다음 ▶"))


# ─────────────────────────────────────────── ③ 동영상 (접힘 380dp, 3줄)

def video_frame(u, w, h, top, bot):
    frame = PHOTO.transpose(Image.ROTATE_90).convert("RGB")
    aw, ah = w, h - top - bot
    k = min(aw / frame.width, ah / frame.height)
    fw, fh = frame.width * k, frame.height * k
    u.img.paste(frame.resize((max(1, u.px(fw)), max(1, u.px(fh))), Image.LANCZOS),
                (u.px((w - fw) / 2), u.px(top + (ah - fh) / 2)))
    dim(u.img, 45)


def screen_video(img, w, h, s):
    u = Ui(img, s)
    th = BLACK
    cols = int((w - V_PAD * 2 + V_GAP) // (88 + V_GAP))
    cols = max(3, min(6, cols))
    rows = (11 + cols - 1) // cols
    bot = V_PAD * 2 + V_TIME + V_SEEK + V_GAP + rows * V_KEY + (rows - 1) * V_GAP
    top = V_TOP

    u.rect(0, 0, w, h, fill=(0, 0, 0))
    video_frame(u, w, h, top, bot)

    # 위 바
    u.rect(0, 0, w, top, fill=(6, 8, 10))
    u.hline(0, top, w, th["cyan"])
    u.text(6, top / 2, "▶ VID_0012.mp4   4 / 7", th["white"], 12.5, anchor="lm")
    u.rect(w - top, 0, top, top, fill=th["bg"], outline=th["yellow"])
    u.text(w - top / 2, top / 2, "✕", th["yellow"], 14, anchor="mm")

    # 아래 바
    by = h - bot
    u.rect(0, by, w, bot, fill=(6, 8, 10))
    u.hline(0, by, w, th["cyan"])
    u.text(V_PAD, by + V_PAD + V_TIME - 2, "1:12 / 3:45", th["pale"], 11, anchor="ls")
    sy = by + V_PAD + V_TIME
    u.rect(V_PAD, sy + V_SEEK / 2 - 2.5, w - V_PAD * 2, 5, fill=th["dim"])
    prog = 0.34
    u.rect(V_PAD, sy + V_SEEK / 2 - 2.5, (w - V_PAD * 2) * prog, 5, fill=th["yellow"])
    u.d.ellipse([u.px(V_PAD + (w - V_PAD * 2) * prog - 5), u.px(sy + V_SEEK / 2 - 5),
                 u.px(V_PAD + (w - V_PAD * 2) * prog + 5), u.px(sy + V_SEEK / 2 + 5)],
                fill=th["white"])

    labels = ["◀ 이전", "⏸ 일시정지", "다음 ▶", "잠금",
              "-10초", "+10초", "배속 1.0x", "비율 맞춤",
              "회전 0°", "소리 8/15", "밝기 60%"]
    y = by + V_PAD + V_TIME + V_SEEK + V_GAP
    i = 0
    while i < len(labels):
        n = min(cols, len(labels) - i)
        cell = (w - V_PAD * 2 - V_GAP * (n - 1)) / n
        x = V_PAD
        for _ in range(n):
            key(u, th, x, y, cell, V_KEY, labels[i], sp=12.5)
            x += cell + V_GAP
            i += 1
        y += V_KEY + V_GAP



# ─────────────────────────────────────────── ④ 동영상 (펼침, 바 숨김)

def screen_video_off(img, w, h, s):
    u = Ui(img, s)
    th = BLACK
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    video_frame(u, w, h, 0, 0)
    thirds(u, th, 0, 0, w, h, labels=("◀ 이전", "가운데 탭 = 제어 바", "다음 ▶"))
    u.text(w / 2, h - 12, "가운데 탭 = 제어 바 · 왼쪽/오른쪽 1/3 = 이전/다음", (110, 110, 120), 9.5,
           anchor="mm")


# ─────────────────────────────────────────── 틀

def render(s=1.4):
    FW_FOLD, FH_FOLD = 380, 620
    FW_WIDE, FH_WIDE = 673, 520
    gap = int(28 * s)
    mx = int(28 * s)
    top = int(150 * s)

    cells = [
        (screen_photo, FW_FOLD, FH_FOLD,
         "① 사진 뷰어(접힘 380dp) — 아래 바를 2줄로, 단추 높이 44dp·글자 13/12.5sp. [회전 90°] [고정 ON] [자동맞춤 ON] [자동 꺼짐] [전체]. 위치 칸은 `3 / 2906` 도 잘리지 않게 넓게"),
        (screen_photo_full, FW_WIDE, FH_WIDE,
         "② 전체화면 — 제목줄·아래 바·시스템 바까지 숨김. 가운데 1/3 탭이면 바가 돌아오고, 좌·우 1/3 은 이전/다음 (두 번 탭은 2.5배 확대)"),
        (screen_video, FW_FOLD, FH_FOLD,
         "③ 동영상 플레이어(접힘 380dp) — 단추 높이 46dp·글자 12.5sp, 4칸씩 3줄이라 잘리지 않는다. 아래 바 전체 189dp"),
        (screen_video_off, FW_WIDE, FH_WIDE,
         "④ 동영상 — 바를 숨긴 상태. 가운데를 한 번 탭하면 바가 나오고 다시 탭하면 즉시 사라진다 (3초 자동 숨김 유지)"),
    ]

    W = mx * 2 + int(FW_FOLD * s) * 2 + int(FW_WIDE * s) * 2 + gap * 3
    H = top + int(max(FH_FOLD, FH_WIDE) * s) + int(96 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(14 * s)),
           "MDIR " + VER + " — 사진 뷰어 2줄 큰 단추 · [고정] · Rust [자동맞춤] · 동영상 큰 단추 · 가운데 탭",
           font=font(SANS, int(31 * s)), fill=(16, 16, 22))
    d.text((mx, int(54 * s)),
           "① 사진 아래 바 2줄: 1줄 [◀ 이전][3 / 2906][다음 ▶] · 2줄 [회전 90°][고정 ON][자동맞춤 ON][자동 꺼짐][전체] — 단추 높이 44dp, 글자 13/12.5sp, 칸이 좁으면 글자만 줄여 잘리지 않습니다.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(78 * s)),
           "② [고정] OFF 면 장을 넘길 때 0° 로 돌아가고 ON 이면 지금 각도를 유지. [자동맞춤] 은 순수 Rust(mdir_core::photo)가 사진·화면 크기를 비교해 0°/90° 를 고릅니다 — 수동 [회전] 을 누르면 자동은 꺼집니다.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(102 * s)),
           "③④ 동영상 단추 높이 46dp — 접은 380dp 는 4칸씩 3줄, 펼친 673dp 는 6칸씩 2줄. 가운데 탭 = 위·아래 바 토글, 좌·우 1/3 = 이전/다음, 밀어도 이전/다음.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))

    ox = mx
    for fn, fw, fh, cap in cells:
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), BLUE["bg"])
        fn(sc, fw, fh, s)
        oy = top
        edge(img, ox, oy, sc.width, sc.height, s)
        img.paste(sc, (ox, oy))
        words = cap.split(" ")
        line1, line2 = "", ""
        for wtxt in words:
            if len(line1) < 44:
                line1 += (wtxt + " ")
            else:
                line2 += (wtxt + " ")
        d.text((ox - int(2 * s), oy + sc.height + int(20 * s)), line1.strip(),
               font=font(SANS, int(14 * s)), fill=(20, 20, 26))
        if line2.strip():
            d.text((ox - int(2 * s), oy + sc.height + int(40 * s)), line2.strip(),
                   font=font(SANS, int(14 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(22 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (실기기 캡처 아님) — PhotoBars·PlayerBars 가 잰 자리 그대로.",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.10-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
