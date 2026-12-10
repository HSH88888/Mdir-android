#!/usr/bin/env python3
"""MDIR v1.0.9 시안 — ① 아이콘 격자 보기 + [F1 도움말] 키 ② 사진 열기 선택 창(늘 이렇게 열기)
③ 사진 뷰어 [회전 90°] + 좌우 1/3 탭 ④ 자체 동영상 플레이어.

tools/preview.py 의 색·글꼴 도우미와 preview_107 의 사진·기기 틀을 그대로 써서
app/src 의 실제 색·치수·글꼴을 옮겨 그린다 (실기기 캡처 아님).
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, CAP_TEXT, CAP_AMBER)
from preview_107 import make_photo, edge

VER = "v1.0.9"
BLUE_TH = BLUE

# 2줄 도킹 키보드 (KeyLayout.java 와 같은 배치)
DOCK = [
    ["PgUp", "F1 도움말", "F2 이름", "F3 보기", "F5 복사", "Space", "Tab", "▲", "ZIP"],
    ["PgDn", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "Enter", "◀", "▼", "▶"],
]
KEY_H = 38.0
GAP = 3.0
DOCK_SP = 11.0

PHOTO = make_photo(360, 640)


# ─────────────────────────────────────────── 부품

def dim(img, alpha=120):
    """RGB 화면 위에 반투명 검정을 실제로 합성한다 (ImageDraw 의 RGBA fill 은 RGB 에서 불투명)."""
    ov = Image.new("RGBA", img.size, (0, 0, 0, alpha))
    img.paste(Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB"), (0, 0))

def bar_key(u, th, x, y, label, on=False, sp=12.5, h=34.0):
    w = max(34.0, u.tw(label, sp) + 12.0)
    if on:
        u.rect(x, y, w, h, fill=th["yellow"])
        u.text(x + w / 2, y + h / 2, label, th["black"], sp, anchor="mm")
    else:
        u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
        u.text(x + w / 2, y + h / 2, label, th["yellow"], sp, anchor="mm")
    return w


def toolbar(u, th, w, y, items):
    """BarFlow 비슷하게 폭에 맞춰 줄을 바꾼다. 끝에 [▾] 고정."""
    x = 3.0
    rows = []
    limit = w - 3.0 - 34.0 - GAP
    row = 0
    for label, on in items:
        need = max(34.0, u.tw(label, 12.5) + 12.0)
        if x + need > limit and x > 3.0:
            y += 38.0
            x = 3.0
            row += 1
        bar_key(u, th, x, y + 2, label, on, h=34.0)
        x += need + GAP
        if x > limit:
            x = 3.0
            y += 38.0
            row += 1
    u.rect(w - 3.0 - 34.0, y + 2, 34.0, 34.0, fill=th["yellow"])
    u.text(w - 3.0 - 17.0, y + 19, "▾", th["black"], 13.5, anchor="mm")
    return y + 38.0 + 4.0


def title(u, th, w, sub="  2-PANEL (좌·우)", badge="패널 A"):
    u.rect(0, 0, w, 24, fill=th["bg"], outline=th["cyan"])
    u.text(5, 12, "MDIR " + VER, th["cyan"], 13.5, anchor="lm")
    u.text(5 + u.tw("MDIR " + VER, 13.5) + 4, 12.5, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 5, 12, badge, th["yellow"], 12, anchor="rm")
    return 24.0


def status(u, th, y, w, msg, info):
    u.rect(0, y, w, 32, fill=th["bg"], outline=th["cyan"])
    u.text(5, y + 9, u.fit(msg, w - 10, 11), th["yellow"], 11, anchor="lm")
    u.text(5, y + 23, u.fit(info, w - 10, 10), th["pale"], 10, anchor="lm")


def dock(u, th, y, w, amber=()):
    """2줄 도킹 베이지 키보드 — F1 도움말 자리를 앰버로 표시."""
    u.rect(0, y - 3, w, KEY_H * 2 + GAP * 3 + 4, fill=th["bg"])
    colw = (w - GAP * (len(DOCK[0]) + 1)) / len(DOCK[0])
    for r, row in enumerate(DOCK):
        for c, label in enumerate(row):
            x = GAP + c * (colw + GAP)
            yy = y + r * (KEY_H + GAP)
            hi = (r, c) in amber
            top = CAP_AMBER if hi else (244, 234, 210)
            base = (216, 199, 164) if hi else (230, 217, 188)
            low = (207, 190, 156) if hi else (207, 190, 156)
            u.rect(x, yy, colw, KEY_H, fill=base, outline=(180, 161, 124))
            u.rect(x, yy, colw, 4, fill=top)
            u.rect(x, yy + KEY_H - 5, colw, 5, fill=low)
            u.text(x + colw / 2, yy + KEY_H / 2 + 1, u.fit(label, colw - 6, DOCK_SP),
                   (59, 46, 28), DOCK_SP, anchor="mm")
    return y + KEY_H * 2 + GAP * 2


def dos_tile(u, th, x, y, size, kind, name, cursor=False, thumb=None):
    """아이콘 격자 타일 하나 — 도스 테두리 + 그림 + 아래 이름."""
    u.rect(x, y, size, size, fill=th["cursor"] if cursor else th["bg"],
           outline=th["yellow"] if cursor else th["cyan"])
    inner = size - 2
    if thumb is not None:
        px0, py0 = u.px(x + 1), u.px(y + 1)
        side = max(1, u.px(inner))
        u.img.paste(thumb.resize((side, side), Image.LANCZOS), (px0, py0))
    elif kind == "folder":
        fy = y + inner * 0.22
        u.rect(x + inner * 0.16, fy, inner * 0.68, inner * 0.46, fill=th["yellow"])
        u.rect(x + inner * 0.16, fy - inner * 0.12, inner * 0.32, inner * 0.14, fill=th["yellow"])
    elif kind == "up":
        u.rect(x + inner * 0.16, y + inner * 0.28, inner * 0.68, inner * 0.46, fill=th["yellow"])
        u.rect(x + inner * 0.16, y + inner * 0.18, inner * 0.32, inner * 0.12, fill=th["yellow"])
        ax, ay = x + size / 2, y + inner * 0.40
        u.d.polygon([(u.px(ax), u.px(ay)), (u.px(ax + inner * 0.16), u.px(ay + inner * 0.16)),
                     (u.px(ax + inner * 0.05), u.px(ay + inner * 0.16)),
                     (u.px(ax + inner * 0.05), u.px(ay + inner * 0.30)),
                     (u.px(ax - inner * 0.05), u.px(ay + inner * 0.30)),
                     (u.px(ax - inner * 0.05), u.px(ay + inner * 0.16)),
                     (u.px(ax - inner * 0.16), u.px(ay + inner * 0.16))], fill=th["bg"])
    else:
        pl = x + inner * 0.24
        pr = x + inner * 0.76
        pt = y + inner * 0.16
        pb = y + inner * 0.84
        u.rect(pl, pt, pr - pl, pb - pt, fill=(255, 255, 255), outline=th["bg"])
        u.d.polygon([(u.px(pr - inner * 0.16), u.px(pt)), (u.px(pr), u.px(pt + inner * 0.16)),
                     (u.px(pr - inner * 0.16), u.px(pt + inner * 0.16))], fill=th["bg"])
        tag = kind.upper() if kind in ("pdf", "zip", "apk") else kind
        u.text((pl + pr) / 2, pb - inner * 0.14, tag, th["bg"],
               6.0 if len(tag) > 3 else 8.0, anchor="mm")
    if kind == "video":
        cx, cy = x + size / 2, y + size / 2
        u.d.ellipse([u.px(cx - inner * 0.20), u.px(cy - inner * 0.20),
                     u.px(cx + inner * 0.20), u.px(cy + inner * 0.20)], fill=(20, 20, 20))
        u.d.polygon([(u.px(cx - inner * 0.06), u.px(cy - inner * 0.11)),
                     (u.px(cx + inner * 0.11), u.px(cy)),
                     (u.px(cx - inner * 0.06), u.px(cy + inner * 0.11))], fill=(255, 255, 255))
    u.text(x + size / 2, y + size + 2, u.fit(name, size - 4, 9),
           th["black"] if cursor else th["white"], 9, anchor="ma")


# ─────────────────────────────────────────── ① 아이콘 격자 (접힘 380dp)

def screen_icons(img, w, h, s):
    u = Ui(img, s)
    th = BLUE_TH
    u.rect(0, 0, w, h, fill=th["bg"])
    y = title(u, th, w, "  2-PANEL (상·하)")
    y = toolbar(u, th, w, y, [
        ("내장", False), ("외장", False), ("다운로드", False), ("사진", False), ("문서", False),
        ("최근 파일", False), ("파일 정보", False), ("가-", False), ("가+", False),
        ("글자 13.5", False), ("자세히", False), ("간단", False), ("아이콘 3열", True), ("연결", False),
    ])
    dock_h = KEY_H * 2 + GAP * 2 + 4
    dock_y = h - 34 - dock_h - 3
    panel_bottom = dock_y - 4

    # 패널 머리줄
    head = y
    u.rect(1, head, w - 2, panel_bottom - head, outline=th["yellow"])
    u.text(4, head + 11, "/storage/emulated/0/DCIM/Camera", th["cyan"], 10, anchor="lm")
    u.text(w - 4, head + 11, "1,204개 3열", th["cyan"], 10, anchor="rm")
    u.hline(4, head + 22, w - 4, th["cyan"])

    cols = 3
    pad = 4.0
    gap = 2.0
    tile = (w - pad * 2 - gap * (cols - 1)) / cols
    top = head + 26
    cells = [
        ("photo", "IMG_1002.jpg"), ("photo", "IMG_1003.jpg"), ("video", "VID_0012.mp4"),
        ("up", ".."), ("folder", "스크린샷"), ("pdf", "보고서.pdf"),
    ]
    for i, (kind, name) in enumerate(cells):
        r, c = divmod(i, cols)
        x = pad + c * (tile + gap)
        yy = top + r * (tile + 18)
        thumb = None
        if kind == "photo":
            thumb = thumb_photo()
        elif kind == "video":
            thumb = thumb_video()
        dos_tile(u, th, x, yy, tile, kind, name, cursor=(i == 0), thumb=thumb)

    dock(u, BLUE_TH, dock_y, w, amber=((0, 1),))
    status(u, BLUE_TH, h - 32, w,
           "아이콘 보기 — 3열 · 사진·동영상은 축소 그림, 폴더·문서는 도스 아이콘",
           "A 12  B 31  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")


def thumb_photo():
    """정사각 축소 그림 — 가운데를 잘라 채운다(타일과 같은 방식)."""
    w, h = PHOTO.size
    side = min(w, h)
    left, top = (w - side) // 2, (h - side) // 2
    return PHOTO.crop((left, top, left + side, top + side)).resize((200, 200), Image.LANCZOS)


def thumb_video():
    """영상 프레임처럼 — 사진을 조금 어둡게."""
    p = PHOTO.resize((200, 200)).convert("RGB")
    d = ImageDraw.Draw(p, "RGBA")
    d.rectangle([0, 0, 200, 200], fill=(0, 0, 0, 70))
    return p


# ─────────────────────────────────────────── ② 사진 열기 선택 창 (펼침)

def screen_choose(img, w, h, s):
    u = Ui(img, s)
    th = BLUE_TH
    u.rect(0, 0, w, h, fill=th["bg"])
    y = title(u, th, w, "  2-PANEL (좌·우)")
    y = toolbar(u, th, w, y, [
        ("내장", False), ("외장", False), ("다운로드", False), ("사진", False), ("문서", False),
        ("최근 파일", False), ("파일 정보", False), ("1칸", False), ("상·하", False),
        ("좌·우", True), ("테마 파랑", False), ("키보드 ON", False), ("노트북 OFF", False),
        ("가-", False), ("가+", False), ("글자 13.5", False), ("자세히", True), ("간단", False),
        ("아이콘 ▾", False), ("연결", False),
    ])
    # 뒤 목록 (흐리게)
    rows = [("..", "<UP>", ""), ("만화", "<DIR>", "26-12-09"), ("사진", "<DIR>", "26-12-10"),
            ("IMG_1001.jpg", "2.4M", "26-12-10 09:12"), ("IMG_1002.jpg", "2.8M", "26-12-10 09:13"),
            ("IMG_1003.jpg", "3.1M", "26-12-10 09:13"), ("VID_0012.mp4", "48.2M", "26-12-09 21:40")]
    ry = y + 4
    for i, (nm, sz, dt) in enumerate(rows):
        if i == 4:
            u.rect(3, ry, w / 2 - 5, 18, fill=th["cursor"])
            u.text(8, ry + 9, "* " + nm, th["black"], 11, anchor="lm")
            u.text(w / 2 - 10, ry + 9, sz, th["black"], 10, anchor="rm")
        else:
            u.text(8, ry + 9, "  " + nm, th["white"], 11, anchor="lm")
            u.text(w / 2 - 10, ry + 9, sz, th["white"], 10, anchor="rm")
        ry += 19
    dim(img, 130)

    # 도스 선택 창
    bw = min(w - 48, 380.0)
    bx = (w - bw) / 2
    by = h * 0.10
    lines = ["사진: IMG_1002.jpg",
             "MDIR 사진 뷰어 — 확대·회전·전체화면·자동 넘김, 같은 폴더 이전/다음",
             "다른 앱으로 열기 — 기기에 설치된 사진 앱으로 넘깁니다"]
    bh = 30 + len(lines) * 15 + 18 + 40 + 8
    u.rect(bx, by, bw, bh, fill=th["bg"], outline=th["cyan"])
    u.rect(bx, by, bw, 22, fill=th["cursor"])
    u.text(bx + 5, by + 11, "[MDIR 사진 뷰어] — 어떻게 열까요", th["black"], 11, anchor="lm")
    ty = by + 28
    for ln in lines:
        u.text(bx + 6, ty, u.fit(ln, bw - 12, 10), th["white"], 10, anchor="la")
        ty += 15
    # 확인칸
    cy = ty + 2
    u.rect(bx + 6, cy, 11, 11, fill=th["bg"], outline=th["yellow"])
    u.text(bx + 22, cy + 5.5, "이 확장자(.jpg)를 늘 이렇게 열기 — [연결] 에서 다시 정할 수 있습니다",
           th["yellow"], 9.5, anchor="lm")
    # 단추 세 개
    by2 = cy + 18
    labels = ["[MDIR 사진 뷰어]", "[다른 앱으로 열기]", "취소"]
    bwd = (bw - 4 * 6) / 3
    for i, lab in enumerate(labels):
        x = bx + 6 + i * (bwd + 4)
        u.rect(x, by2, bwd, 22, fill=th["bg"], outline=th["yellow"])
        u.text(x + bwd / 2, by2 + 11, u.fit(lab, bwd - 4, 9), th["yellow"], 9, anchor="mm")


# ─────────────────────────────────────────── ③ 사진 뷰어 회전 + 1/3 탭

def screen_rotate(img, w, h, s):
    u = Ui(img, s)
    th = BLUE_TH
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    bw = w - 46
    bh = h - 42
    bx = (w - bw) / 2
    by = (h - bh) / 2
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    u.rect(bx, by, bw, bh, fill=th["bg"], outline=th["cyan"])
    u.rect(bx, by, bw, 22, fill=th["cursor"])
    u.text(bx + 5, by + 11, "사진 크게 보기 — IMG_1002.jpg", th["black"], 12, anchor="lm")
    u.rect(bx + bw - 23, by + 3, 18, 18, fill=th["yellow"])
    u.text(bx + bw - 14, by + 12, "✕", th["bg"], 10, anchor="mm")
    u.text(bx + 5, by + 30, "1080 × 1920   2.8M   확대 1.0×   3 / 12   회전 90°",
           th["pale"], 9, anchor="lm")

    area_x = bx + 4
    area_y = by + 36
    area_w = bw - 8
    area_h = bh - 36 - 37
    u.rect(area_x, area_y, area_w, area_h, fill=(0, 0, 0))
    # 90° 돌린 사진 — 가로가 화면을 꽉 채운다
    rot = PHOTO.transpose(Image.ROTATE_90)
    k = min(area_w / rot.width, area_h / rot.height)
    rw, rh = rot.width * k, rot.height * k
    px0 = int(round(u.px(area_x + (area_w - rw) / 2)))
    py0 = int(round(u.px(area_y + (area_h - rh) / 2)))
    u.img.paste(rot.resize((max(1, u.px(rw)), max(1, u.px(rh))), Image.LANCZOS), (px0, py0))

    # 좌우 1/3 구역 표시
    for i in (1, 2):
        x = area_x + area_w * i / 3
        for yy in range(int(area_y), int(area_y + area_h), 6):
            u.d.line([(u.px(x), u.px(yy)), (u.px(x), u.px(yy + 3))],
                     fill=(255, 255, 85), width=max(1, u.px(1)))
    u.text(area_x + area_w / 6, area_y + 14, "◀ 이전", th["yellow"], 9, anchor="mm")
    u.text(area_x + area_w / 2, area_y + 14, "탭 = 바", th["yellow"], 9, anchor="mm")
    u.text(area_x + area_w * 5 / 6, area_y + 14, "다음 ▶", th["yellow"], 9, anchor="mm")

    nav_y = by + bh - 37
    ny = nav_y + 1
    x = bx + 4
    for lab, wd in (("◀ 이전", 44), ("3 / 12", 46), ("다음 ▶", 44)):
        u.rect(x, ny, wd, 23, fill=th["cursor"])
        u.text(x + wd / 2, ny + 11, lab, th["black"], 9, anchor="mm")
        x += wd + 2
    right = bx + bw - 4
    u.rect(right - 34, ny, 34, 23, fill=th["cursor"])
    u.text(right - 17, ny + 11, "전체", th["black"], 9, anchor="mm")
    u.rect(right - 34 - 2 - 52, ny, 52, 23, fill=th["cursor"])
    u.text(right - 34 - 2 - 26, ny + 11, "자동 5초", th["black"], 9, anchor="mm")
    u.rect(right - 34 - 2 - 52 - 2 - 58, ny, 58, 23, fill=CAP_AMBER)
    u.text(right - 34 - 2 - 52 - 2 - 29, ny + 11, "회전 90°", th["black"], 9, anchor="mm")
    u.text(bx + bw / 2, by + bh - 5,
           "좌우로 밀기·좌우 1/3 탭 = 이전/다음 · 한 번 탭 = 바 · 두 번 탭 = 2.5배 · [회전] 90°",
           th["pale"], 8, anchor="mm")


# ─────────────────────────────────────────── ④ 동영상 플레이어

def screen_video(img, w, h, s):
    u = Ui(img, s)
    th = BLACK
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    # 영상 (어두운 프레임)
    frame = PHOTO.transpose(Image.ROTATE_90).convert("RGB")
    k = min(w / frame.width, (h - 60) / frame.height)
    fw, fh = frame.width * k, frame.height * k
    px0 = int(round(u.px((w - fw) / 2)))
    py0 = int(round(u.px(30 + (h - 60 - fh) / 2)))
    u.img.paste(frame.resize((max(1, u.px(fw)), max(1, u.px(fh))), Image.LANCZOS), (px0, py0))
    dim(img, 55)

    u.rect(0, 0, w, 28, fill=(6, 8, 10))
    u.hline(0, 28, w, th["cyan"])
    u.text(6, 14, "▶ VID_0012.mp4   2 / 7", th["white"], 11, anchor="lm")
    u.rect(w - 28, 0, 28, 28, fill=th["bg"], outline=th["yellow"])
    u.text(w - 14, 14, "✕", th["yellow"], 10, anchor="mm")

    by = h - 56 - 26
    u.rect(0, by, w, h - by, fill=(6, 8, 10))
    u.hline(0, by, w, th["cyan"])
    u.rect(5, by + 14, w - 10, 5, fill=th["dim"])
    prog = 0.34
    u.rect(5, by + 14, (w - 10) * prog, 5, fill=th["yellow"])
    u.d.ellipse([u.px(5 + (w - 10) * prog - 3), u.px(by + 13.5 - 3),
                 u.px(5 + (w - 10) * prog + 3), u.px(by + 13.5 + 3)], fill=th["white"])
    u.text(5, by + 10, "1:12 / 3:45", th["pale"], 9, anchor="ls")

    row1 = [("◀ 이전", 0.20), ("⏸ 일시정지", 0.22), ("다음 ▶", 0.20), ("-10초", 0.17), ("+10초", 0.17)]
    x = 5.0
    y0 = by + 25
    for lab, frac in row1:
        ww = w * frac - 3
        u.rect(x, y0, ww, 22, fill=th["cursor"])
        u.text(x + ww / 2, y0 + 11, u.fit(lab, ww - 4, 9), th["black"], 9, anchor="mm")
        x += w * frac
    row2 = [("배속 1.0x", 0.20), ("비율 맞춤", 0.20), ("회전 0°", 0.16), ("소리 8/15", 0.15),
            ("밝기 60%", 0.15), ("잠금", 0.14)]
    x = 5.0
    y1 = y0 + 25
    for i, (lab, frac) in enumerate(row2):
        ww = w * frac - 3
        fill = CAP_AMBER if i in (0, 2) else th["cursor"]
        u.rect(x, y1, ww, 22, fill=fill)
        u.text(x + ww / 2, y1 + 11, u.fit(lab, ww - 4, 9), th["black"], 9, anchor="mm")
        x += w * frac


# ─────────────────────────────────────────── 틀

def render(s=1.4):
    FW_FOLD, FH_FOLD = 380, 620
    FW_WIDE, FH_WIDE = 673, 520
    gap = int(28 * s)
    mx = int(28 * s)
    top = int(150 * s)

    cells = [
        (screen_icons, FW_FOLD, FH_FOLD,
         "① 접힘 380dp — [아이콘 3열] 격자: 사진·동영상은 축소 그림, 폴더·문서는 도스 아이콘. 키보드 1행 2칸 [F1 도움말]"),
        (screen_choose, FW_WIDE, FH_WIDE,
         "② 사진 열기 — [MDIR 사진 뷰어] ↔ [다른 앱으로 열기] 를 묻고, '늘 이렇게 열기'를 체크하면 확장자별로 기억 ([연결] 에서 초기화)"),
        (screen_rotate, FW_WIDE, FH_WIDE,
         "③ 사진 뷰어 — [회전 90°] 로 돌린 채 확대·패닝, 좌우 1/3 탭 = 이전/다음, 가운데 탭 = 바 토글"),
        (screen_video, FW_WIDE, FH_WIDE,
         "④ 자체 동영상 플레이어 — 재생/일시정지·시크바·-10초/+10초·배속·비율·회전·소리·밝기·잠금 (3초 뒤 자동 숨김)"),
    ]

    W = mx * 2 + int(FW_FOLD * s) + int(FW_WIDE * s) * 3 + gap * 3
    H = top + int(max(FH_FOLD, FH_WIDE) * s) + int(96 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(14 * s)),
           "MDIR " + VER + " — 아이콘 격자 · 사진/동영상 열기 선택 · 사진 회전 · 자체 동영상 플레이어 · F1 도움말",
           font=font(SANS, int(31 * s)), fill=(16, 16, 22))
    d.text((mx, int(54 * s)),
           "① [아이콘 ▾] 은 2·3·4·5·6·8열 — 고른 열 수에 맞춰 타일이 커졌다 작아지고, 두 손가락 핀치로도 바뀝니다. 그림은 보이는 타일만 뒤에서 읽습니다.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(78 * s)),
           "② 확장자별 '늘 이렇게 열기' + 상단 [연결] 에서 개별/전체 초기화.  ③ [회전] 0°→90°→180°→270°.  ④ MediaPlayer + TextureView (외부 라이브러리 없음).",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(102 * s)),
           "키보드 9칸 × 2줄: [PgUp][F1 도움말][F2][F3][F5][Space][Tab][▲][ZIP] / [PgDn][F6][F7][F8][F9][Enter][◀][▼][▶]  — 목록 맨 위 [..] 로 상위 폴더.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))

    ox = mx
    for fn, fw, fh, cap in cells:
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), BLUE["bg"])
        fn(sc, fw, fh, s)
        oy = top
        edge(img, ox, oy, sc.width, sc.height, s)
        img.paste(sc, (ox, oy))
        # 캡션은 두 줄로 나눠 쓴다
        words = cap.split(" ")
        line1, line2 = "", ""
        for wtxt in words:
            if len(line1) < 46:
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
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (실기기 캡처 아님) — 타일 = 폭/열, 이름 9sp · 선택 창 확인칸 11.5sp · 플레이어 단추 9sp.",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.9-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
