#!/usr/bin/env python3
"""MDIR v1.0.7 시안 — ① [외장] SD카드·USB 열기 ② 오른쪽 파일 정보 썸네일 ③ 사진 크게 보기 팝업.

tools/preview.py 의 그리기 도우미와 preview_104/106 의 툴바 도우미를 그대로 써서
실제 화면 코드의 색·치수·글꼴을 옮겨 그린다 (실기기 캡처 아님).

  ① 접힘 380dp — 1줄 저장소 이동에 [외장]이 늘고(지금 SD카드를 보고 있어 앰버),
     패널에 SD카드 목록, 아래 [파일 정보] 상자에 사진 썸네일 + 탭=크게 표시
  ② 펼침 673dp — 외장 SD카드 목록 + 오른쪽 세로 [파일 정보] 패널(썸네일 · 탭=사진 크게 보기)
  ③ 펼침 673dp — 썸네일을 탭했을 때: 뒤 화면을 어둡게 덮고 화면 가운데 큰 사진 팝업
     (제목·해상도·용량·배율, 두 손가락 확대, [✕]·바깥 탭 닫기)
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, panel, status_bar,
                     dock2, DOCK_KEY_H, DOCK_GAP, ROOT_PATH, DOWN_PATH, DOWN_ROWS)
from preview_104 import BAR_ROW, GAP, bar_key, bar_toggle, bar_label, bar_arrow
from preview_106 import item_w, flow_rows, wrap

VER = "v1.0.7"
SP = 13.5

NAV = ["내장", "외장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"]
MODE = ["1칸", "상·하", "좌·우", "테마 파랑", "키보드 ON", "노트북 OFF"]
VIEW = ["가-", "가+", "글자 13.5", "자세히", "간단"]

INFO_SIDE = 200.0
INFO_RAIL = 26.0
INFO_HEAD = 22.0

# 지금 눌려 있는 토글 — 시안에서 상태를 보여 주기 위해
ITEM_ON = {"자세히": True, "간단": False, "1칸": True, "상·하": False, "좌·우": False,
           "테마": False, "키보드": True, "노트북": False, "파일 정보": True, "외장": True}

SD_PATH = "1A2B-3C4D"
SD_ROWS = [
    ("..", True, "", ""),
    ("Android", True, "", "26-11-02 10:12"),
    ("DCIM", True, "", "26-12-09 18:40"),
    ("Download", True, "", "26-12-08 07:12"),
    ("LOST.DIR", True, "", "26-11-15 09:02"),
    ("Music", True, "", "26-11-30 22:18"),
    ("Pictures", True, "", "26-12-10 08:31"),
    ("202505091107be888890.png", False, "315K", "26-11-13 07:16"),
    ("제패트_도색.jpg", False, "2.4M", "26-12-09 21:05"),
    ("전기계통_계획검토용.hwpx", False, "117K", "26-12-08 15:00"),
    ("업무계획_2027.pdf", False, "1.2M", "26-12-07 22:58"),
    ("차량보증_민원자료.zip", False, "8.1M", "26-12-06 11:20"),
]

PHOTO_NAME = "202505091107be888890.png"
PHOTO_PATH = "/storage/1A2B-3C4D/" + PHOTO_NAME
PHOTO_KIND = "그림 (PNG)"
PHOTO_SIZE = "315K (322,531 바이트)"
PHOTO_DATE = "26-11-13 07:16"
PHOTO_PERM = "-rw-"
PHOTO_W, PHOTO_H = 1080, 1920


# ─────────────────────────────────────────── 사진 (썸네일·팝업에 쓸 그림)

def make_photo(w, h):
    """사진처럼 보이는 그림 — 하늘·언덕·나무. 실제 사진 대신 시안용으로 그린다."""
    w, h = max(8, int(w)), max(8, int(h))
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / float(h - 1)
        if t < 0.62:
            k = t / 0.62
            col = (int(150 + 70 * k), int(190 + 45 * k), int(235 - 10 * k))
        else:
            k = (t - 0.62) / 0.38
            col = (int(124 - 44 * k), int(156 - 44 * k), int(96 - 34 * k))
        d.line([(0, y), (w, y)], fill=col)
    d.ellipse([w * 0.60, h * 0.10, w * 0.60 + w * 0.16, h * 0.10 + w * 0.16],
              fill=(255, 242, 198))
    d.polygon([(0, h * 0.74), (w * 0.30, h * 0.50), (w * 0.56, h * 0.80),
               (w, h * 0.58), (w, h), (0, h)], fill=(100, 134, 78))
    d.polygon([(0, h * 0.90), (w * 0.46, h * 0.74), (w, h * 0.92), (w, h), (0, h)],
              fill=(72, 106, 58))
    for cx, s in ((w * 0.17, 0.045), (w * 0.31, 0.036)):
        d.rectangle([cx - w * s * 0.12, h * 0.66, cx + w * s * 0.12, h * 0.86],
                    fill=(86, 64, 46))
        d.ellipse([cx - w * s * 1.25, h * 0.48, cx + w * s * 1.25, h * 0.77],
                  fill=(50, 88, 52))
    # 흰 테두리 (사진 인화 느낌)
    d.rectangle([0, 0, w - 1, h - 1], outline=(236, 236, 228), width=max(1, w // 90))
    return img


_PHOTO = make_photo(PHOTO_W // 2, PHOTO_H // 2)


def paste_photo(u, x, y, w, h, crop=1.0):
    """사진을 칸에 맞춰 붙인다. crop < 1 이면 가운데를 그만큼 잘라 확대한 것처럼."""
    px0, py0 = int(round(x * u.s)), int(round(y * u.s))
    pw, ph = max(1, int(round(w * u.s))), max(1, int(round(h * u.s)))
    src = _PHOTO
    if crop < 1.0:
        sw, sh = int(src.width * crop), int(src.height * crop)
        left, top = (src.width - sw) // 2, (src.height - sh) // 2
        src = src.crop((left, top, left + sw, top + sh))
    u.img.paste(src.resize((pw, ph), Image.LANCZOS), (px0, py0))


def photo_thumb(u, th, x, y, box, mark=True):
    """썸네일 — 청록 테두리 안에 사진, 오른쪽 아래 노란 확대 표시(⤢)."""
    u.rect(x, y, box, box, fill=th["bg"], outline=th["cyan"])
    inset = 2.0
    paste_photo(u, x + inset, y + inset, box - inset * 2, box - inset * 2, crop=0.62)
    if mark:
        s = 11.0
        mx, my = x + box - s - 1, y + box - s - 1
        u.rect(mx, my, s, s, fill=th["yellow"])
        d = u.d
        d.line([(u.px(mx + 2.5), u.px(my + s - 2.5)), (u.px(mx + s - 2.5), u.px(my + 2.5))],
               fill=th["bg"], width=max(1, u.px(1)))
        d.line([(u.px(mx + 2.5), u.px(my + s - 2.5)), (u.px(mx + 2.5), u.px(my + s - 5))],
               fill=th["bg"], width=max(1, u.px(1)))
        d.line([(u.px(mx + s - 2.5), u.px(my + 2.5)), (u.px(mx + s - 5), u.px(my + 2.5))],
               fill=th["bg"], width=max(1, u.px(1)))


# ─────────────────────────────────────────── 툴바

def toolbar(u, th, w, y, items, arrow):
    """BarFlow — 폭에 맞춰 줄을 바꾸는 툴바. [∨] 는 첫 줄 오른쪽 끝 고정."""
    avail = w - 6.0
    reserve = 34.0 + GAP
    widths = [item_w(u, i) for i in items]
    rows = flow_rows(widths, GAP, avail, reserve)
    n = max(rows) + 1
    for i, item in enumerate(items):
        r = rows[i]
        x = 3.0 + sum(widths[j] + GAP for j in range(i) if rows[j] == r)
        y0 = y + r * BAR_ROW + (BAR_ROW - 34.0) / 2
        if item in ("자세히", "간단", "1칸", "상·하", "좌·우") or item.startswith(
                ("테마", "키보드", "노트북", "파일 정보", "외장")):
            bar_toggle(u, th, x, y0, item, ITEM_ON.get(item.split(" ")[0], False))
        elif item.startswith("글자"):
            bar_label(u, th, x, y0, item)
        else:
            bar_key(u, th, x, y0, item)
    if arrow:
        bar_arrow(u, th, w - 3.0 - 34.0, y + (BAR_ROW - 34.0) / 2, arrow)
    return n * BAR_ROW


def title(u, th, w, sub, badge):
    h = 24.0
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR " + VER, th["cyan"], 13.5, anchor="lm")
    tw = u.tw("MDIR " + VER, 13.5)
    u.text(8 + tw + 4, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, badge, th["yellow"], 12, anchor="rm")
    return h


# ─────────────────────────────────────────── [파일 정보] — 한 줄 상자 · 세로 패널

def info_row(u, th, w, y, h):
    """한 줄 상자 — 왼쪽 썸네일, 오른쪽 이름·경로·종류·크기·수정·권한."""
    u.rect(3, y, w - 6, h, fill=th["bg"], outline=th["cyan"])
    box = h - 8
    ix, iy = 8, y + 4
    photo_thumb(u, th, ix, iy, box)

    x = ix + box + 8
    lh = (h - 6) / 4.0
    maxw = w - x - 10
    u.text(x, y + 3 + lh * 0.5, u.fit(PHOTO_NAME, maxw, 11.5), th["yellow"], 11.5, anchor="lm")
    u.text(x, y + 3 + lh * 1.5, u.fit("storage/1A2B-3C4D/" + PHOTO_NAME, maxw, 10),
           th["pale"], 10, anchor="lm")
    u.text(x, y + 3 + lh * 2.5, u.fit(PHOTO_KIND + "  ·  " + PHOTO_SIZE, maxw, 10),
           th["white"], 10, anchor="lm")
    u.text(x, y + 3 + lh * 3.5, u.fit("수정 " + PHOTO_DATE + "   권한 " + PHOTO_PERM
                                     + "   ·  썸네일 탭 = 크게", maxw, 10),
           th["pale"], 10, anchor="lm")


def info_panel(u, th, x, y, w, h):
    """오른쪽 세로 [파일 정보] 패널 — 위 모서리 [▶], 썸네일과 정보를 아래로."""
    u.rect(x, y, w, h, fill=th["bg"], outline=th["cyan"])
    u.text(x + 4, y + INFO_HEAD / 2, "파일 정보", th["cyan"], 10.5, anchor="lm")
    bw = 16.0
    u.rect(x + w - 4 - bw, y + 2, bw, INFO_HEAD - 4, fill=th["bg"], outline=th["yellow"])
    u.text(x + w - 4 - bw / 2, y + 2 + (INFO_HEAD - 4) / 2, "\u25B6", th["yellow"], 10.5,
           anchor="mm")

    pad = 4.0
    cx = x + pad + 2
    maxw = w - pad * 2 - 4
    box = min(maxw, 56.0)
    iy = y + INFO_HEAD + 2
    photo_thumb(u, th, cx, iy, box)

    bottom = y + h - pad - 2
    cy = iy + box + 8.0

    def lines(txt, sp, color, gap_after):
        nonlocal cy
        lh = u.line_h(sp)
        for ln in wrap(u, txt, maxw, sp, 4):
            if cy + lh > bottom:
                return
            u.text(cx, cy + lh / 2, ln, color, sp, anchor="lm")
            cy += lh
        cy += gap_after

    lines("탭 = 사진 크게 보기", 8.5, th["yellow"], 3.0)
    lines(PHOTO_NAME, 11.5, th["yellow"], 3.0)
    lines("storage/1A2B-3C4D/" + PHOTO_NAME, 9.5, th["pale"], 5.0)
    lines(PHOTO_KIND, 10, th["white"], 2.0)
    lines(PHOTO_SIZE, 10, th["white"], 5.0)
    lines("수정 " + PHOTO_DATE, 10, th["pale"], 2.0)
    lines("권한 " + PHOTO_PERM, 10, th["pale"], 0.0)


# ─────────────────────────────────────────── ③ 사진 크게 보기 팝업

def popup(u, th, w, h):
    """ImagePopup — 화면 가운데 창: 청록 제목줄 + [✕], 해상도·용량·배율, 사진, 안내 한 줄."""
    mx, my = max(8.0, w * 0.06), max(12.0, h * 0.08)
    bx, by = mx, my
    bw, bh = w - mx * 2, h - my * 2
    head, info, foot = 22.0, 14.0, 18.0

    u.rect(bx, by, bw, bh, fill=th["bg"], outline=th["cyan"])

    # 제목줄 (청록 바탕 + 검은 글씨)
    u.rect(bx + 1, by + 1, bw - 2, head, fill=th["cursor"])
    cbx, cby, cbw, cbh = bx + bw - 23, by + (head - 16) / 2, 20, 16
    u.text(bx + 5, by + head * 0.68,
           u.fit("사진 크게 보기 — " + PHOTO_NAME, cbx - bx - 14, 12), th["black"], 12, anchor="lm")

    # [✕] — 글꼴에 없는 글자를 쓰지 않고 두 선으로 그린다
    u.rect(cbx, cby, cbw, cbh, fill=th["yellow"])
    u.d.line([(u.px(cbx + 4), u.px(cby + 4)), (u.px(cbx + cbw - 4), u.px(cby + cbh - 4))],
             fill=th["bg"], width=max(1, u.px(1.4)))
    u.d.line([(u.px(cbx + cbw - 4), u.px(cby + 4)), (u.px(cbx + 4), u.px(cby + cbh - 4))],
             fill=th["bg"], width=max(1, u.px(1.4)))

    # 해상도·용량·배율 — 제목줄 아래 한 줄
    u.text(bx + 5, by + head + info * 0.78,
           "%d × %d   315K   확대 2.0×" % (PHOTO_W, PHOTO_H), th["pale"], 9, anchor="lm")

    # 사진 — 가장자리는 사진 영역에서 잘린다
    ix, iy = bx + 4, by + head + info
    iw, ih = bw - 8, bh - head - info - foot
    u.rect(ix, iy, iw, ih, fill=(0, 0, 0))
    paste_photo(u, ix, iy, iw, ih, crop=0.58)

    # 아래 안내 한 줄
    u.text(bx + bw / 2, by + bh - 5,
           "두 손가락 = 확대·축소   ·   두 번 탭 = 2.5배   ·   [✕] 또는 바깥 탭 = 닫기",
           th["pale"], 8.5, anchor="mm")


def dim(img, alpha=200):
    ov = Image.new("RGBA", img.size, (0, 0, 0, alpha))
    out = Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB")
    img.paste(out)


# ─────────────────────────────────────────── 화면 3컷

def screen_folded(img, w, h, s):
    """① 접힘 380dp — [외장]이 늘 붙은 1줄, SD카드 목록, 아래 파일 정보 상자(사진 썸네일)."""
    th = BLUE
    ITEM_ON.update({"1칸": False, "상·하": True, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True, "외장": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  2-PANEL (상·하)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + VIEW, "\u25BC") + 1

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    info_h = 56.0
    status_h = u.line_h(11) + u.line_h(10) + 10
    # 바닥부터 거꾸로 잡아 겹치지 않게 한다 — 상태줄 / 키보드 / 파일 정보 상자 / 목록
    status_y = h - status_h - 2
    dock_y = status_y - dock_h - 4
    info_y = dock_y - info_h - 4
    area = info_y - 4 - cy
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, SD_PATH, SD_ROWS, 7, True, sp=SP)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 1, False, sp=SP)
    info_row(u, th, w, info_y, info_h)
    dock2(u, dock_y, w)
    status_bar(u, th, status_y, w,
               "외장 SD카드 — 1A2B-3C4D · 썸네일 탭=크게",
               "A 13  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")


def screen_wide(img, w, h, s):
    """② 펼침 673dp — 외장 목록 + 오른쪽 세로 파일 정보 패널(사진 썸네일)."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True, "외장": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  1칸 크게 (좌·우)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "\u25B2") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    lw = w - 6 - INFO_SIDE - 2
    panel(u, th, 3, cy, lw, area, SD_PATH, SD_ROWS, 7, True, sp=SP)
    info_panel(u, th, 3 + lw + 2, cy, INFO_SIDE, area)
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "펼침 — 오른쪽 [파일 정보] 썸네일을 탭하면 사진이 크게 뜹니다 (아래 ③)",
               "A 13  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")


def screen_popup(img, w, h, s):
    """③ 펼침 673dp — 뒤 화면은 어둡게, 가운데 큰 사진 팝업(확대 2.0×)."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True, "외장": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title(u, th, w, "  1칸 크게 (좌·우)", "패널 A") + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "\u25B2") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    lw = w - 6 - INFO_SIDE - 2
    panel(u, th, 3, cy, lw, area, SD_PATH, SD_ROWS, 7, True, sp=SP)
    info_panel(u, th, 3 + lw + 2, cy, INFO_SIDE, area)
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "사진 크게 보기 — 202505091107be888890.png   (두 손가락 확대 · [✕]로 닫기)",
               "A 13  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 41.2G")

    # 지금 화면을 어둡게 덮고 팝업
    dim(img, 190)
    popup(u, th, w, h)


def edge(img, x, y, w, h, s):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def render(s=1.5):
    FW_FOLD, FH_FOLD = 380, 620
    FW_WIDE, FH_WIDE = 673, 520
    gap = int(30 * s)
    mx = int(30 * s)
    top = int(150 * s)

    cells = [
        (screen_folded, FW_FOLD, FH_FOLD,
         "① 접힘 380dp — 1줄에 [외장] · SD카드 목록 · 아래 상자의 사진 썸네일 탭"),
        (screen_wide, FW_WIDE, FH_WIDE,
         "② 펼침 673dp — 외장 SD카드 + 오른쪽 [파일 정보] 썸네일 (탭 = 사진 크게 보기)"),
        (screen_popup, FW_WIDE, FH_WIDE,
         "③ 썸네일 탭 — 가운데 큰 사진 팝업 (핀치 확대 · 두 번 탭 2.5배 · [✕]/바깥 탭 닫기)"),
    ]

    W = mx * 2 + int(FW_FOLD * s) + int(FW_WIDE * s) * 2 + gap * 2
    H = top + int(max(FH_FOLD, FH_WIDE) * s) + int(96 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(16 * s)), "MDIR " + VER + " — 외장 메모리 · 사진 크게 보기",
           font=font(SANS, int(34 * s)), fill=(16, 16, 22))
    d.text((mx, int(58 * s)),
           "상단 [외장] = SD카드·USB OTG 열기 (모든 파일 권한이면 직접, 아니면 폴더 선택(SAF) 권한을 한 번 받아 둡니다)",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))
    d.text((mx, int(84 * s)),
           "[파일 정보] 썸네일 탭 = 사진 크게 보기 — 화면 가운데 팝업, 두 손가락 확대·축소, 파일명·해상도·용량·배율",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))
    d.text((mx, int(110 * s)),
           "외장 뿌리 경로: /storage/1A2B-3C4D (시안의 예시 볼륨 ID) — 실기기에서는 꽂힌 SD카드·USB 의 실제 ID",
           font=font(SANS, int(15 * s)), fill=(110, 110, 122))

    ox = mx
    for fn, fw, fh, cap in cells:
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), BLUE["bg"])
        fn(sc, fw, fh, s)
        oy = top
        edge(img, ox, oy, sc.width, sc.height, s)
        img.paste(sc, (ox, oy))
        d.text((ox - int(2 * s), oy + sc.height + int(22 * s)), cap,
               font=font(SANS, int(17 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(26 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (BarFlow 줄바꿈 · Dos.barKey 12.5sp · 줄 38dp · 파일 정보 200dp · 팝업 제목줄 32dp).",
           font=font(SANS, int(14 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.5)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.7-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
