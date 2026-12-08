#!/usr/bin/env python3
"""MDIR v1.0.4 시안 — 상단 툴바 접힘/펼침 + 1칸 완전 1패널.

tools/preview.py 의 그리기 도우미(Ui, panel, status_bar, dock2 …)를 그대로 써서
실제 화면 코드의 색·치수·글꼴(Dos.barKey = 12.5sp·여백 6dp·최소 34dp, 줄 높이 34dp)을 옮겨 그린다.

  ① 접힘(기본) — 1줄(내장 … 최근 파일 파일 정보 …… [∨]) + 3줄(가- 가+ 글자 자세히 간단)
  ② [∨] 펼침   — 1줄과 3줄 사이에 2줄(1칸 상·하 좌·우 테마 키보드 노트북)이 끼어 들어온다
  ③ 파일 정보 ON + 1칸 — 패널 아래에 아이콘·경로·크기·날짜 창, 활성 패널이 목록 100%
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, panel, status_bar,
                     dock2, DOCK_KEY_H, DOCK_GAP, ROOT_PATH, DOWN_PATH,
                     ROOT_ROWS, DOWN_ROWS)

BAR_ROW = 38.0        # 줄 높이 (dp) — MainActivity.BAR_ROW_DP
BAR_SP = 12.5         # 툴바 글자 (sp)


def bar_key(u, th, x, y, label, sp=BAR_SP, h=BAR_ROW - 4.0):
    """Dos.barKey / barToggle(off) — 12.5sp, 좌우 6dp, 최소 34dp, 앰버 테두리."""
    w = max(34.0, u.tw(label, sp) + 12.0)
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
    u.text(x + w / 2, y + (h) / 2, label, th["yellow"], sp, anchor="mm")
    return w


def bar_toggle(u, th, x, y, label, on, sp=BAR_SP, h=BAR_ROW - 4.0):
    """Dos.barToggle — 켜져 있으면 앰버 바탕 + 검은 글씨."""
    w = max(34.0, u.tw(label, sp) + 12.0)
    if on:
        u.rect(x, y, w, h, fill=th["yellow"])
        u.text(x + w / 2, y + (h) / 2, label, th["black"], sp, anchor="mm")
    else:
        u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
        u.text(x + w / 2, y + (h) / 2, label, th["yellow"], sp, anchor="mm")
    return w


def bar_label(u, th, x, y, label, sp=11.5, h=BAR_ROW - 4.0):
    """'글자 13.5' 처럼 버튼이 아닌 표시 글자."""
    w = u.tw(label, sp) + 12.0
    u.text(x + 2, y + (h) / 2, label, th["pale"], sp, anchor="lm")
    return w


def bar_arrow(u, th, x, y, glyph, sp=13.5, h=BAR_ROW - 4.0):
    """줄 오른쪽 끝에 고정되는 [∨] / [▲]."""
    w = 34.0
    u.rect(x, y, w, h, fill=th["yellow"])
    u.text(x + w / 2, y + (h) / 2, glyph, th["black"], sp, anchor="mm")
    return w


GAP = 3.0


def bar_row(u, th, w, y, items, arrow=None, perm=False, sp=BAR_SP):
    """툴바 한 줄 — 버튼은 왼쪽부터, [∨] 와 (권한이 꺼졌으면) [권한 OFF] 는 오른쪽 고정.

    폭이 모자라면 항목은 오른쪽 고정 버튼 앞에서 잘리고, 그 자리에 '»' 로
    가로로 밀어 쓸 수 있다는 표시를 남긴다 (실제 앱은 HorizontalScrollView).
    """
    x = 3.0
    limit = w - 3.0
    if arrow:
        limit -= 34.0 + GAP
    if perm:
        limit -= max(34.0, u.tw("권한 OFF", 12) + 12.0) + GAP
    clipped = False
    for item in items:
        if item.startswith("글자"):
            need = u.tw(item, 11.5) + 12.0
        else:
            need = max(34.0, u.tw(item, sp) + 12.0)
        if x + need > limit:
            clipped = True
            break
        if item in ("자세히", "간단", "1칸", "상·하", "좌·우") or item.startswith(
                ("테마", "키보드", "노트북")):
            on = ITEM_ON.get(item.split(" ")[0], False)
            x += bar_toggle(u, th, x, y, item, on, h=BAR_ROW) + GAP
        elif item.startswith("글자"):
            x += bar_label(u, th, x, y, item) + GAP
        else:
            x += bar_key(u, th, x, y, item) + GAP
    if clipped:
        u.text(limit - 4, y + (BAR_ROW - 4.0) / 2, "»", th["yellow"], 13, anchor="rm")
    if perm:
        bx = w - 3.0 - 34.0 - GAP - max(34.0, u.tw("권한 OFF", 12) + 12.0)
        u.rect(bx, y, max(34.0, u.tw("권한 OFF", 12) + 12.0), BAR_ROW - 4.0,
               fill=th["yellow"])
        u.text(bx + max(34.0, u.tw("권한 OFF", 12) + 12.0) / 2, y + (BAR_ROW - 4.0) / 2,
               "권한 OFF", th["black"], 12, anchor="mm")
    if arrow:
        bar_arrow(u, th, w - 3.0 - 34.0, y, arrow)
    return BAR_ROW


# 지금 눌려 있는 토글 (시안에서 상태를 보여 주기 위해)
ITEM_ON = {"자세히": True, "간단": False, "1칸": False, "상·하": True, "좌·우": False,
           "테마": False, "키보드": True, "노트북": False}


def title_bar(u, th, w, sub, badge="패널 A", ver="v1.0.4"):
    h = u.line_h(u.px and 13.5 or 13.5) + 0
    h = 24.0
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR " + ver, th["cyan"], 13.5, anchor="lm")
    tw = u.tw("MDIR " + ver, 13.5)
    u.text(8 + tw + 4, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, badge, th["yellow"], 12, anchor="rm")
    return h


def perm_row(u, th, w, y):
    """[∨] 를 펼쳤을 때만 나오는 권한 안내 줄 — 안내 글자와 버튼이 겹치지 않게 한 줄에."""
    msg = "! 모든 파일 접근 권한이 꺼져 있습니다"
    u.text(5, y + (BAR_ROW - 4.0) / 2, msg, th["yellow"], 11.5, anchor="lm")
    lab = "모든 파일 권한 켜기"
    bw = u.tw(lab, 12.5) + 14.0
    u.rect(w - 3.0 - bw, y, bw, BAR_ROW - 4.0, fill=th["bg"], outline=th["yellow"])
    u.text(w - 3.0 - bw / 2, y + (BAR_ROW - 4.0) / 2, lab, th["yellow"], 12.5, anchor="mm")
    return BAR_ROW


NAV = ["내장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"]
MODE = ["1칸", "상·하", "좌·우", "테마 파랑", "키보드 ON", "노트북 OFF"]
VIEW = ["가-", "가+", "글자 13.5", "자세히", "간단"]


def info_box(u, th, w, y, h=60.0):
    """[파일 정보] 창 — 왼쪽 아이콘(ZIP 상자), 오른쪽 이름·경로·종류·크기·수정·권한."""
    u.rect(3, y, w - 6, h, fill=th["bg"], outline=th["cyan"])
    box = h - 8
    ix, iy = 8, y + 4
    # ZIP 아이콘
    u.rect(ix + 3, iy + 3, box - 6, box - 6, outline=th["yellow"])
    for i in range(4):
        yy = iy + 8 + i * 6
        u.rect(ix + box / 2 - 3, yy, 6, 3, fill=th["yellow"])
    u.text(ix + box / 2, iy + box - 8, "ZIP", th["yellow"], 8.5, anchor="mm")

    x = ix + box + 6
    lh = (h - 6) / 4.0
    u.text(x, y + 3 + lh * 0.5, "사진_모음.zip", th["yellow"], 11.5, anchor="lm")
    u.text(x, y + 3 + lh * 1.5, "/storage/emulated/0/Download/사진_모음.zip", th["pale"], 10,
           anchor="lm")
    u.text(x, y + 3 + lh * 2.5, "압축 파일 (ZIP)  ·  38.4M (40,265,318 바이트)", th["white"], 10,
           anchor="lm")
    u.text(x, y + 3 + lh * 3.5, "수정 26-12-07 18:55   권한 -rw-", th["pale"], 10, anchor="lm")
    return h


def screen_folded(img, w, h, s):
    """① 접힘 — 1줄 + 3줄 + 2패널(상·하) + 도킹 키보드."""
    th = BLUE
    ITEM_ON.update({"상·하": True, "1칸": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (상·하)") + 4
    cy += bar_row(u, th, w, cy, NAV, arrow="\u25BC") + 1
    cy += bar_row(u, th, w, cy, VIEW) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 3, True, sp=sp)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 2, False, sp=sp,
          marks=("사진_모음.zip",))

    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "파일 정보 OFF — 2패널이 반씩 (1칸이면 활성 패널 100%)",
               "A 20  B 22(선택1)  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


def screen_open(img, w, h, s):
    """② [∨] 펼침 — 1줄과 3줄 사이에 배치·환경 줄이 끼어 들어온다."""
    th = BLUE
    ITEM_ON.update({"상·하": True, "1칸": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (상·하)") + 4
    cy += bar_row(u, th, w, cy, NAV, arrow="\u25B2") + 1
    cy += bar_row(u, th, w, cy, MODE) + 1
    cy += bar_row(u, th, w, cy, VIEW) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 3, True, sp=sp)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 2, False, sp=sp)
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "펼쳤습니다 — 노트북 OFF 까지 잘리지 않고 한 줄에 들어갑니다",
               "A 20  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


def screen_big(img, w, h, s):
    """③ 파일 정보 ON + 1칸 — 정보 창 아래, 활성 패널이 남은 영역 100%."""
    th = BLACK
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = 3
    cy += title_bar(u, th, w, "  1칸 크게 (상·하)") + 4
    cy += bar_row(u, th, w, cy, NAV, arrow="\u25BC") + 1
    cy += bar_row(u, th, w, cy, VIEW) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    info_h = 60.0
    area = h - cy - dock_h - status_h - info_h - 12
    panel(u, th, 3, cy, w - 6, area, DOWN_PATH, DOWN_ROWS, 2, True, sp=sp)
    info_box(u, th, w, cy + area + 4, info_h)
    dy = cy + area + info_h + 8
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "1칸 — 비활성 패널 숨김, 목록 100% · 파일 정보 켜짐",
               "A 22  B 22  |  이름▲  |  자세히 글자 13.5  |  테마 블랙  |  여유 78.4G")


def device(img, x, y, w, h):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def render(s=1.5):
    FW, FH = 380, 700
    cell = int(FW * s)
    gap = int(34 * s)
    mx = int(30 * s)
    top = int(118 * s)
    pad = int(10 * s)

    W = mx * 2 + cell * 3 + gap * 2
    H = top + int(FH * s) + int(86 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(18 * s)), "MDIR v1.0.4 화면", font=font(SANS, int(34 * s)),
           fill=(16, 16, 22))
    d.text((mx, int(62 * s)),
           "① 1줄(내장 … 파일 정보 [∨]) + 3줄(가- 가+ 글자 자세히 간단)이 늘 보임   "
           "② [∨] 면 가운데 배치·환경 줄만 펼침   "
           "③ [파일 정보] + 1칸은 패널 하나가 100%",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    shots = [(screen_folded, "① 접힘 — 1줄+3줄 늘 보임, 2패널"),
             (screen_open, "② [∨] 펼침 — 노트북 OFF 까지 안 잘림"),
             (screen_big, "③ 파일 정보 + 1칸 — 패널 100%")]

    for i, (fn, cap) in enumerate(shots):
        sc = Image.new("RGB", (int(round(FW * s)), int(round(FH * s))), BLUE["bg"])
        fn(sc, FW, FH, s)
        ox = mx + i * (cell + gap)
        oy = top
        device(img, ox, oy, sc.width, sc.height)
        img.paste(sc, (ox, oy))
        d.text((ox - int(4 * s), oy + sc.height + int(22 * s)), cap,
               font=font(SANS, int(17 * s)), fill=(20, 20, 26))

    d.text((mx, H - int(22 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (Dos.barKey 12.5sp·여백 6dp·줄 34dp).",
           font=font(SANS, int(14 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.5)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..",
                                       "downloads", "mdir-1.0.4-화면.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
