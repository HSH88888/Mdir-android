#!/usr/bin/env python3
"""MDIR v1.0.8 시안 — ① 손가락 스크롤 ② 2줄 키보드 PgUp/PgDn 자리 ③ 사진 뷰어 넘기기 ④ 전체화면.

tools/preview.py 의 그리기 도우미와 preview_104/106 의 툴바 도우미, preview_107 의 사진을 그대로 써서
실제 화면 코드의 색·치수·글꼴을 옮겨 그린다 (실기기 캡처 아님).

  ① 접힘 380dp — 120개 폴더를 손가락으로 밀어 스크롤(윗줄이 반쯤 걸쳐 보인다), 손을 떼면 관성.
     아래 2줄 키보드는 왼쪽으로 밀어 첫 칸의 PgUp·PgDn 이 보이게 했다.
  ② 펼침 673dp — 2줄 키보드 전체: 1행 첫 칸 PgUp, 2행 첫 칸 PgDn (앰버로 강조).
  ③ 펼침 673dp — 사진 뷰어 창 모드: [◀ 이전] 3 / 12 [다음 ▶] · [자동 5초] · [전체],
     화면 좌우 끝 탭 구역과 좌우 스와이프를 표시.
  ④ 펼침 673dp — 한 번 탭한 전체화면: 여백·제목줄·하단 바 없이 사진이 화면 끝까지,
     전체화면에서도 좌우 끝 탭·스와이프로 넘어간다.
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, status_bar,
                     CAP_TEXT, CAP_AMBER)
from preview_104 import BAR_ROW, GAP, bar_key, bar_toggle, bar_label, bar_arrow
from preview_106 import item_w, flow_rows
from preview_107 import make_photo, paste_photo, toolbar

VER = "v1.0.8"
SP = 13.5

NAV = ["내장", "외장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"]
MODE = ["1칸", "상·하", "좌·우", "테마 파랑", "키보드 ON", "노트북 OFF"]
VIEW = ["가-", "가+", "글자 13.5", "자세히", "간단"]

ITEM_ON = {"자세히": True, "간단": False, "1칸": True, "상·하": False, "좌·우": False,
           "테마": False, "키보드": True, "노트북": False, "파일 정보": True, "외장": False}

DOCK_ROWS = [
    ["PgUp", "Tab", "F2 이름", "F3 보기", "F5 복사", "..", "Space", "Enter", "▲"],
    ["PgDn", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "◀", "▼", "▶"],
]
DOCK_KEY_H = 38
DOCK_GAP = 3
SP_DOCK = 11.0

PHOTO_W, PHOTO_H = 1080, 1920

PHOTOS = ["IMG_1001.jpg", "IMG_1002.jpg", "IMG_1003.jpg", "IMG_1004.jpg",
          "IMG_1005.jpg", "IMG_1006.jpg", "IMG_1007.jpg", "IMG_1008.jpg",
          "IMG_1009.jpg", "IMG_1010.jpg", "IMG_1011.jpg", "IMG_1012.jpg"]
PHOTO_NOW = 2          # 3 / 12
PHOTO_NAME = PHOTOS[PHOTO_NOW]


def many_rows(n=40):
    rows = [("..", True, "", "")]
    rows.append(("만화", True, "", "26-12-09 22:05"))
    rows.append(("사진", True, "", "26-12-10 08:31"))
    exts = [".jpg", ".png", ".jpeg", ".gif", ".webp"]
    for i in range(3, n + 1):
        name = "%03d%s" % (i, exts[i % len(exts)])
        rows.append((name, False, "%dK" % (120 + i * 7), "26-11-%02d %02d:%02d"
                     % (1 + i % 28, i % 24, (i * 7) % 60)))
    return rows


def title(u, th, w, sub, badge):
    h = 24.0
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR " + VER, th["cyan"], 13.5, anchor="lm")
    tw = u.tw("MDIR " + VER, 13.5)
    u.text(8 + tw + 4, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, badge, th["yellow"], 12, anchor="rm")
    return h


# ─────────────────────────────────────────── ① 스크롤된 패널 (v1.0.8 drawList)

def panel_scrolled(u, th, x, y, w, h, head, rows, cursor, active, top=0, off=0.0):
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"] if active else th["dim"])
    rh = u.line_h(SP)
    head_h = rh + 2
    tag = "%d/%d" % (cursor, len(rows) - 1)

    cw = u.tw("0", SP)
    date_w = cw * 14.4
    size_w = cw * 6.4
    right = x + w - 4
    size_right = right - date_w - cw * 0.7
    name_x = x + 4 + cw * 1.7
    name_w = size_right - size_w - name_x - cw * 0.4

    body = y + head_h + 2
    n_row = int((y + h - body - 2) / rh) + 1      # 한 줄 더 (걸쳐 보이는 줄)
    for i in range(n_row):
        idx = top + i
        if idx >= len(rows):
            break
        name, is_dir, size, date = rows[idx]
        y0 = body + i * rh - off
        if y0 + rh <= body:
            continue                              # 머리줄 위로 완전히 넘어간 줄
        if y0 + rh > y + h - 1:
            break                                 # 패널 아래로 넘치는 줄은 그리지 않는다
        cur = idx == cursor
        if cur:
            u.rect(x + 1, y0, w - 2, rh, fill=th["cursor"] if active else th["dim"])
        mid = y0 + rh / 2
        u.text(x + 4, mid, " ", th["yellow"], SP, anchor="lm")
        color = th["black"] if cur else (th["pale"] if is_dir else th["white"])
        shown = name + "\\" if (is_dir and name != "..") else name
        u.text(name_x, mid, u.fit(shown, name_w, SP), color, SP, anchor="lm")
        sz = "<UP>" if name == ".." else ("<DIR>" if is_dir else size)
        u.text(size_right, mid, sz, th["black"] if cur else th["white"], SP, anchor="rm")
        u.text(right, mid, date, th["black"] if cur else th["pale"], SP, anchor="rm")

    # 머리줄(경로)을 나중에 덮어써 목록이 위로 걸쳐도 글자가 겹치지 않게 한다
    u.rect(x + 1, y + 1, w - 2, head_h, fill=th["bg"])
    u.text(x + 4, y + head_h / 2, u.fit(head, w - 24 - u.tw(tag, SP), SP),
           th["cyan"] if active else th["dim"], SP, anchor="lm")
    u.text(x + w - 4, y + head_h / 2, tag, th["cyan"] if active else th["dim"], SP, anchor="rm")
    u.hline(x + 4, y + head_h, x + w - 4, th["cyan"] if active else th["dim"])



# ─────────────────────────────────────────── 2줄 키보드 (KeyLayout, v1.0.8)

def dock_cols(u):
    widths = []
    for i in range(len(DOCK_ROWS[0])):
        w = max(u.tw(DOCK_ROWS[r][i], SP_DOCK) for r in range(2)) + 9
        widths.append(max(38.0, w))
    return widths


def cap(u, x, y, w, h, label, down=False, amber=False):
    from preview import CAP, CAP_SIDE, CAP_LOW, CAP_TOP, CAP_PRESS
    r = 4
    lift = 3
    cap_h = h - lift
    side = (184, 135, 31) if amber else CAP_SIDE
    body = CAP_AMBER if amber else (CAP_PRESS if down else CAP)
    u.rrect(x, y + lift, w, cap_h, r, fill=side)
    u.rrect(x, y, w, cap_h, r, fill=body)
    if not amber and not down:
        bands = 5
        for i in range(bands):
            t = i / float(bands - 1)
            col = tuple(int(CAP_TOP[c] + (CAP_LOW[c] - CAP_TOP[c]) * t) for c in range(3))
            yy = y + 1 + i * (cap_h - 2) / float(bands)
            u.rrect(x + 1, yy, w - 2, (cap_h - 2) / float(bands) + 0.4, r - 1, fill=col)
    u.rrect(x + 2, y + 1, w - 4, 1.6, 1, fill=(255, 255, 255))
    u.text(x + w / 2, y + cap_h / 2, label, CAP_TEXT, SP_DOCK, anchor="mm")


def dock108(u, y, w, from_left=False, mark=False):
    widths = dock_cols(u)
    total = sum(widths) + DOCK_GAP * (len(widths) + 1)
    avail = w - 6
    clipped = total > avail
    if not clipped:
        x_start = 3 + DOCK_GAP
    elif from_left:
        x_start = 3 + DOCK_GAP          # 왼쪽부터 — 오른쪽이 잘린다
    else:
        x_start = 3 + avail - total + DOCK_GAP
    for r in range(2):
        x = x_start
        for i in range(len(widths)):
            amber = mark and i == 0
            cap(u, x, y + DOCK_GAP + r * (DOCK_KEY_H + DOCK_GAP), widths[i], DOCK_KEY_H,
                DOCK_ROWS[r][i], amber=amber)
            x += widths[i] + DOCK_GAP
    if clipped and not from_left:
        u.text(3 + 6, y + (DOCK_KEY_H * 2 + DOCK_GAP * 3) / 2, "«", (232, 184, 74),
               SP_DOCK + 3, anchor="lm")
    if clipped and from_left:
        u.text(w - 9, y + (DOCK_KEY_H * 2 + DOCK_GAP * 3) / 2, "»", (232, 184, 74),
               SP_DOCK + 3, anchor="rm")
    return DOCK_KEY_H * 2 + DOCK_GAP * 3


# ─────────────────────────────────────────── ③④ 사진 뷰어

def nav_keys(u, th, x0, x1, y, h, end_at=None):
    """[◀ 이전] N / M [다음 ▶] ... [자동 5초] [전체] — ImagePopup.layoutBox 와 같은 치수."""
    sp = 9.0
    gap = 2.0
    x = x0
    pw = max(40.0, u.tw("◀ 이전", sp) + 10)
    keys = []
    keys.append((x, pw, "◀ 이전", True))
    x += pw + gap
    cw = max(44.0, u.tw("99 / 99", sp) + 8)
    keys.append((x, cw, "3 / 12", None))
    x += cw + gap
    keys.append((x, pw, "다음 ▶", True))
    right = x1
    fw = max(34.0, u.tw("전체", sp) + 10)
    aw = max(52.0, u.tw("자동 5초", sp) + 10)
    keys.append((right - fw, fw, "전체", True))
    keys.append((right - fw - gap - aw, aw, "자동 5초", True))
    for kx, kw, label, on in keys:
        if on is None:
            u.rect(kx, y, kw, h, fill=th["bg"])
            u.rect(kx, y, kw, h, outline=th["cyan"])
            u.text(kx + kw / 2, y + h / 2, label, th["cyan"], sp, anchor="mm")
        else:
            u.rect(kx, y, kw, h, fill=th["cursor"])
            u.rect(kx, y, kw, h, outline=th["yellow"])
            u.text(kx + kw / 2, y + h / 2, label, th["black"], sp, anchor="mm")
    return h


def viewer(u, th, w, h, full=False, zones=True):
    head, info, nav, hint = 22.0, 14.0, 23.0, 13.0
    if full:
        bx, by, bw, bh = 0.0, 0.0, float(w), float(h)
        iy = by
        ih = bh
    else:
        mx, my = max(8.0, w * 0.06), max(14.0, h * 0.10)
        bx, by = mx, my
        bw, bh = w - mx * 2, h - my * 2
        u.rect(bx, by, bw, bh, fill=th["bg"])
        u.rect(bx, by, bw, bh, outline=th["cyan"])

        # 제목줄
        u.rect(bx + 1, by + 1, bw - 2, head, fill=th["cursor"])
        cbx, cbw, cbh = bx + bw - 23, 20, head - 6
        u.text(bx + 5, by + head / 2, u.fit("사진 크게 보기 — " + PHOTO_NAME, cbx - bx - 14, 12),
               th["black"], 12, anchor="lm")
        u.rect(cbx, by + 3, cbw, cbh, fill=th["yellow"])
        u.d.line([(u.px(cbx + 4), u.px(by + 3 + 4)), (u.px(cbx + cbw - 4), u.px(by + 3 + cbh - 4))],
                 fill=th["bg"], width=max(1, u.px(1.4)))
        u.d.line([(u.px(cbx + cbw - 4), u.px(by + 3 + 4)), (u.px(cbx + 4), u.px(by + 3 + cbh - 4))],
                 fill=th["bg"], width=max(1, u.px(1.4)))
        # 해상도 · 용량 · 배율 · 위치
        u.text(bx + 5, by + head + info * 0.78,
               "%d × %d   315K   확대 1.0×   3 / 12" % (PHOTO_W, PHOTO_H),
               th["pale"], 9, anchor="lm")
        iy = by + head + info
        ih = bh - head - info - nav - hint

    # 사진 — 가장자리는 사진 영역에서 잘린다
    ix, iw = bx, bw
    u.rect(ix, iy, iw, ih, fill=(0, 0, 0))
    paste_photo(u, ix, iy, iw, ih, crop=0.72)

    if not full:
        # 아래 넘김 바 + 안내
        ny = by + bh - nav - hint
        nav_keys(u, th, bx + 4, bx + bw - 4, ny, nav)
        u.text(bx + bw / 2, by + bh - hint / 2,
               "좌우로 밀기·끝 탭 = 이전/다음   ·   한 번 탭 = 전체화면   ·   두 번 탭 = 2.5배   ·   [✕] = 닫기",
               th["pale"], 8.5, anchor="mm")

    if zones:
        zd = 0.15
        for fx in (zd, 1 - zd):
            dashed_v(u, ix + iw * fx, iy + 4, iy + ih - 4, (255, 255, 85))
        u.text(ix + iw * zd / 2, iy + ih * 0.5, "◀ 이전", (255, 255, 85), 11, anchor="mm")
        u.text(ix + iw * (1 - zd / 2), iy + ih * 0.5, "다음 ▶", (255, 255, 85), 11, anchor="mm")
        u.text(ix + iw * zd / 2, iy + ih * 0.5 + 15, "끝 탭 구역", (255, 255, 85), 8.5, anchor="mm")
        u.text(ix + iw * (1 - zd / 2), iy + ih * 0.5 + 15, "끝 탭 구역", (255, 255, 85), 8.5,
               anchor="mm")

        # 스와이프 화살표
        cx0, cx1 = ix + iw * 0.30, ix + iw * 0.70
        cy = iy + ih * 0.20
        u.d.line([(u.px(cx0), u.px(cy)), (u.px(cx1), u.px(cy))], fill=(255, 255, 85),
                 width=max(2, u.px(2)))
        for xx, sgn in ((cx0, -1), (cx1, 1)):
            u.d.line([(u.px(xx), u.px(cy)), (u.px(xx + 7 * sgn), u.px(cy - 5))],
                     fill=(255, 255, 85), width=max(2, u.px(2)))
            u.d.line([(u.px(xx), u.px(cy)), (u.px(xx + 7 * sgn), u.px(cy + 5))],
                     fill=(255, 255, 85), width=max(2, u.px(2)))
        u.text((cx0 + cx1) / 2, cy - 12, "좌우로 밀면 이전 · 다음", (255, 255, 85), 10, anchor="mm")

    if full:
        u.text(w / 2, h - 8, "한 번 탭 = 바 돌아오기   ·   좌우 끝 탭·밀기 = 이전/다음   ·   뒤로 = 닫기",
               (255, 255, 255), 9, anchor="mm")


def dashed_v(u, x, y0, y1, color, dash=5.0):
    yy = y0
    while yy < y1:
        u.d.line([(u.px(x), u.px(yy)), (u.px(x), u.px(min(y1, yy + dash)))],
                 fill=color, width=max(1, u.px(2)))
        yy += dash * 2


def tint(u, x, y, w, h, color):
    """px 사각형에 반투명 색을 입힌다 (끝 탭 구역 표시)."""
    x1 = min(x + w, u.img.width)
    y1 = min(y + h, u.img.height)
    x = max(0, x)
    y = max(0, y)
    if x1 <= x or y1 <= y:
        return
    base = u.img.crop((x, y, x1, y1)).convert("RGBA")
    ov = Image.new("RGBA", base.size, color)
    u.img.paste(Image.alpha_composite(base, ov).convert("RGB"), (x, y))


def finger(u, x, y, sz=16.0, up=True):
    """손가락 모양 — 위로 미는 손짓."""
    u.rrect(x - sz * 0.28, y - sz * 0.55, sz * 0.56, sz * 0.95, sz * 0.28,
            fill=(255, 226, 196), outline=(120, 88, 60))
    u.rrect(x - sz * 0.28, y - sz * 0.55, sz * 0.56, sz * 0.42, sz * 0.28, fill=(255, 240, 220))
    if up:
        u.d.line([(u.px(x), u.px(y - sz * 1.1)), (u.px(x), u.px(y - sz * 2.4))],
                 fill=(255, 255, 85), width=max(2, u.px(2)))
        u.d.line([(u.px(x), u.px(y - sz * 2.4)), (u.px(x - 5), u.px(y - sz * 2.4 + 7))],
                 fill=(255, 255, 85), width=max(2, u.px(2)))
        u.d.line([(u.px(x), u.px(y - sz * 2.4)), (u.px(x + 5), u.px(y - sz * 2.4 + 7))],
                 fill=(255, 255, 85), width=max(2, u.px(2)))


# ─────────────────────────────────────────── 화면 컷

def screen_scroll(img, w, h, s):
    """① 접힘 380dp — 목록을 손가락으로 밀어 스크롤, 키보드는 왼쪽으로 밀어 PgUp·PgDn 보이게."""
    th = BLUE
    ITEM_ON.update({"1칸": False, "상·하": True, "좌·우": False, "자세히": True, "간단": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  2-PANEL (상·하)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + VIEW, "▼") + 1

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    status_y = h - status_h - 2
    dock_y = status_y - dock_h - 4
    area = dock_y - 4 - cy
    ph = (area - 4) / 2

    rows = many_rows(42)
    # 위 패널 — 7번째 항목이 반쯤 걸쳐 보이게 (off = 줄 높이의 0.62)
    rh = u.line_h(SP)
    panel_scrolled(u, th, 3, cy, w - 6, ph, "/storage/emulated/0/Download/만화",
                   rows, 9, True, top=7, off=0.0)
    panel_scrolled(u, th, 3, cy + ph + 4, w - 6, ph, "/storage/emulated/0/사진",
                   [("..", True, "", ""), ("2026", True, "", "26-12-10 08:31"),
                    ("여행.png", False, "2.4M", "26-12-09 21:05")], 2, False)

    # 빈 자리에 손짓 안내 (앱이 그리는 것이 아니라 설명)
    ax, ay = 3 + 10, cy + ph + 4 + ph * 0.62
    u.text(ax, ay, "↕", th["yellow"], 15, anchor="lm")
    u.text(ax + 14, ay, "손가락으로 밀면 스크롤 · 손을 떼면 관성", th["yellow"], 10, anchor="lm")

    dock108(u, dock_y, w, from_left=True, mark=True)
    status_bar(u, th, status_y, w,
               "손가락으로 위아래로 밀면 스크롤 — 손을 떼면 관성으로 쭉",
               "A 43  B 4  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")


def screen_keys(img, w, h, s):
    """② 펼침 673dp — 2줄 키보드: 1행 첫 칸 PgUp, 2행 첫 칸 PgDn."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False, "자세히": True, "간단": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  1칸 크게 (좌·우)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "▲") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    status_y = h - status_h - 2
    dy = status_y - dock_h - 4
    area = dy - 4 - cy
    panel_scrolled(u, th, 3, cy, w - 6, area, "/storage/emulated/0/Download/만화",
                   many_rows(42), 9, True, top=6, off=0)
    dock108(u, dy, w, from_left=False, mark=True)
    status_bar(u, th, status_y, w,
               "1행 첫 칸 PgUp · 2행 첫 칸 PgDn — PgUp/PgDn 으로 한 화면씩",
               "A 43  B 4  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")


def screen_viewer(img, w, h, s):
    """③ 펼침 673dp — 사진 뷰어 창 모드: 넘김 바 · 자동 5초 · 전체 · 좌우 끝 탭 구역."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False, "자세히": False, "간단": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  1칸 크게 (좌·우)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "▲") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    status_y = h - status_h - 2
    dy = status_y - dock_h - 4
    area = dy - 4 - cy
    panel_scrolled(u, th, 3, cy, w - 6, area, "/storage/emulated/0/사진/만화",
                   many_rows(30), PHOTO_NOW + 2, True, top=0, off=0)
    dock108(u, dy, w, from_left=False, mark=False)
    status_bar(u, th, status_y, w,
               "사진 12장 — 좌우로 밀거나 끝을 탭해 넘기기 · 한 번 탭 = 전체화면 · [자동] = 3·5초",
               "A 43  B 4  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")

    dim(u, 190)
    viewer(u, th, w, h, full=False, zones=True)


def screen_full(img, w, h, s):
    """④ 펼침 673dp — 한 번 탭한 전체화면: 사진이 화면 끝까지, 좌우 끝 탭·스와이프 그대로."""
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=(0, 0, 0))
    viewer(u, th, w, h, full=True, zones=True)


def dim(u, alpha=190):
    img = u.img
    out = Image.alpha_composite(img.convert("RGBA"),
                                Image.new("RGBA", img.size, (0, 0, 0, alpha))).convert("RGB")
    img.paste(out)


def edge(img, x, y, w, h, s):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def render(s=1.4):
    FW_FOLD, FH_FOLD = 380, 620
    FW_WIDE, FH_WIDE = 673, 520
    gap = int(28 * s)
    mx = int(28 * s)
    top = int(150 * s)

    cells = [
        (screen_scroll, FW_FOLD, FH_FOLD,
         "① 접힘 380dp — 손가락으로 밀면 스크롤(윗줄 반쯤 걸침) · 손을 떼면 관성 · 키보드 첫 칸 PgUp/PgDn"),
        (screen_keys, FW_WIDE, FH_WIDE,
         "② 펼침 673dp — 2줄 키보드: 1행 첫 칸 PgUp · 2행 첫 칸 PgDn"),
        (screen_viewer, FW_WIDE, FH_WIDE,
         "③ 사진 뷰어 — [◀ 이전] 3 / 12 [다음 ▶] · [자동 5초] · [전체], 좌우 끝 탭·스와이프로 넘기기"),
        (screen_full, FW_WIDE, FH_WIDE,
         "④ 한 번 탭 = 전체화면 — 여백·제목줄·하단 바 없이 화면 끝까지, 끝 탭·스와이프 넘김 그대로"),
    ]

    W = mx * 2 + int(FW_FOLD * s) + int(FW_WIDE * s) * 3 + gap * 3
    H = top + int(max(FH_FOLD, FH_WIDE) * s) + int(100 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(14 * s)), "MDIR " + VER + " — 손가락 스크롤 · PgUp/PgDn 자리 · 사진 넘기기·전체화면·자동",
           font=font(SANS, int(32 * s)), fill=(16, 16, 22))
    d.text((mx, int(54 * s)),
           "① 목록을 한 손가락으로 밀어 스크롤 — 픽셀 단위로 부드럽게, 손을 떼면 OverScroller 관성. 스크롤만으로 커서가 화면 밖에 나가도 되돌리지 않습니다.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(78 * s)),
           "② 2줄 키보드: 1행 맨 왼쪽 PgUp, 2행 맨 왼쪽 PgDn (앰버 = 바뀐 자리). 접은 화면에서는 왼쪽으로 밀면 나옵니다.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))
    d.text((mx, int(102 * s)),
           "③④ 사진 뷰어: 그림 목록은 Rust(mdir-core::gallery)가 추리고, 좌우 스와이프·끝 탭·넘김 바로 이동, [자동] 은 꺼짐→3초→5초.",
           font=font(SANS, int(15 * s)), fill=(72, 72, 84))

    ox = mx
    for fn, fw, fh, cap in cells:
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), BLUE["bg"])
        fn(sc, fw, fh, s)
        oy = top
        edge(img, ox, oy, sc.width, sc.height, s)
        img.paste(sc, (ox, oy))
        d.text((ox - int(2 * s), oy + sc.height + int(20 * s)), cap,
               font=font(SANS, int(15 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(24 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (실기기 캡처 아님) — 줄 38dp 키캡 · 사진 뷰어 제목줄 22dp · 넘김 바 23dp · [자동]/[전체] 9sp.",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.8-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
