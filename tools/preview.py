#!/usr/bin/env python3
"""MDIR v1.0.2 화면 미리보기 (4컷).

① 접은(전면) 화면 · 파랑 테마 · 2줄 도킹 베이지 키보드
② 펼친(가로) 화면 · 블랙 테마 · 2줄 도킹 키보드
③ [최근 파일] 목록 (펼친 화면 · 파랑)
④ 폴드8 반접힘 노트북 모드 · 위 2패널 + 아래 6행 풀 베이지 키보드

app/src 의 실제 색·치수·글꼴을 그대로 옮겨 그린 목업이다 (실기기 캡처 아님).
각 화면은 dp 좌표로 따로 그린 뒤 기기 틀 위에 붙여, 화면 밖으로 나가는 부분은 잘린다.
"""
import os
from PIL import Image, ImageDraw, ImageFont

MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.otf"
SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.otf"

# ── 테마 (Dos.java 와 같은 값)
BLUE = dict(bg=(0, 0, 170), cyan=(0, 255, 255), yellow=(255, 255, 85),
            white=(255, 255, 255), black=(0, 0, 0), cursor=(0, 170, 170),
            dim=(0, 106, 106), pale=(85, 255, 255), name="파랑")
BLACK = dict(bg=(10, 12, 16), cyan=(0, 229, 255), yellow=(255, 213, 79),
             white=(255, 255, 255), black=(0, 0, 0), cursor=(0, 166, 190),
             dim=(21, 96, 108), pale=(127, 231, 242), name="블랙")

# ── 베이지 기계식 키캡 (Caps.java)
CAP_TOP = (244, 234, 210)
CAP = (230, 217, 188)
CAP_LOW = (207, 190, 156)
CAP_SIDE = (180, 161, 124)
CAP_TEXT = (59, 46, 28)
CAP_AMBER = (232, 184, 74)
CAP_AMBER_SIDE = (184, 135, 31)
CAP_PRESS = (216, 199, 164)
PLATE = (34, 30, 25)
PLATE_EDGE = (58, 52, 43)

PAGE = (243, 243, 245)

SP = 12.5
SP_KEY = 11.5
SP_TITLE = 13.5

_cache = {}


def font(path, px):
    key = (path, px)
    if key not in _cache:
        _cache[key] = ImageFont.truetype(path, max(6, px))
    return _cache[key]


class Ui:
    """dp 단위로 그리는 도우미. s = 픽셀/dp 배율."""

    def __init__(self, img, s=1.0, ox=0, oy=0):
        self.img = img
        self.d = ImageDraw.Draw(img)
        self.s = s
        self.ox = ox
        self.oy = oy

    def px(self, v):
        return int(round(v * self.s))

    def f(self, sp):
        return font(MONO, self.px(sp))

    def line_h(self, sp):
        asc, desc = self.f(sp).getmetrics()
        return (asc + desc) / self.s + 3.0

    def text(self, x, y, s, color, sp, anchor="la"):
        self.d.text((self.ox + self.px(x), self.oy + self.px(y)), s,
                    font=self.f(sp), fill=color, anchor=anchor)

    def tw(self, s, sp):
        return self.d.textlength(s, font=self.f(sp)) / self.s

    def rect(self, x, y, w, h, fill=None, outline=None, width=1.0):
        x0, y0 = self.px(x), self.px(y)
        x1, y1 = self.px(x + w), self.px(y + h)
        if fill is not None:
            self.d.rectangle([x0, y0, x1, y1], fill=fill)
        if outline is not None:
            self.d.rectangle([x0, y0, x1, y1], outline=outline, width=max(1, self.px(width)))

    def rrect(self, x, y, w, h, r, fill=None, outline=None, width=1.0):
        x0, y0 = self.px(x), self.px(y)
        x1, y1 = self.px(x + w), self.px(y + h)
        self.d.rounded_rectangle([x0, y0, x1, y1], radius=max(1, self.px(r)),
                                 fill=fill, outline=outline,
                                 width=max(1, self.px(width)) if outline else 0)

    def hline(self, x1, y, x2, color, width=1.0):
        self.d.line([self.ox + self.px(x1), self.oy + self.px(y),
                     self.ox + self.px(x2), self.oy + self.px(y)],
                    fill=color, width=max(1, self.px(width)))

    def fit(self, s, maxw, sp):
        if self.tw(s, sp) <= maxw:
            return s
        n = len(s)
        while n > 1:
            t = s[:n] + "\u2026"
            if self.tw(t, sp) <= maxw:
                return t
            n -= 1
        return "\u2026"


# ─────────────────────────────────────────── 부품

def key_btn(u, th, x, y, label, sp=SP_KEY):
    pad = 10
    w = u.tw(label, sp) + pad * 2
    h = u.line_h(sp) + 14
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
    u.text(x + w / 2, y + h / 2 - 1, label, th["yellow"], sp, anchor="mm")
    return w + 4, h


def toggle_btn(u, th, x, y, label, on):
    pad = 8
    w = u.tw(label, SP_KEY + 1) + pad * 2
    h = u.line_h(SP_KEY + 1) + 10
    if on:
        u.rect(x, y, w, h, fill=th["yellow"])
        u.text(x + w / 2, y + h / 2 - 1, label, th["black"], SP_KEY + 1, anchor="mm")
    else:
        u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
        u.text(x + w / 2, y + h / 2 - 1, label, th["yellow"], SP_KEY + 1, anchor="mm")
    return w + 4, h


def cap(u, x, y, w, h, label, sp=SP_KEY, down=False, amber=False):
    r = 4
    lift = 3
    cap_h = h - lift
    side = CAP_AMBER_SIDE if amber else CAP_SIDE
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
    u.text(x + w / 2, y + cap_h / 2, label, CAP_TEXT, sp, anchor="mm")


def title_bar(u, th, w, laptop, wide):
    h = u.line_h(SP_TITLE) + 6
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR v1.0.2", th["cyan"], SP_TITLE, anchor="lm")
    tw = u.tw("MDIR v1.0.2", SP_TITLE)
    sub = "  노트북 모드 (반접힘)" if laptop else ("  2-PANEL (좌·우)" if wide else "  2-PANEL (상·하)")
    u.text(8 + tw + 4, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, "패널 A", th["yellow"], 12, anchor="rm")
    return h


def quick_bar(u, th, y, wide):
    cx = 3
    h = 0
    labels = ["내장", "다운로드", "사진", "문서", "최근 파일"]
    if not wide:
        labels.append("1칸 크게")
    for lab in labels:
        adv, hh = key_btn(u, th, cx, y, lab)
        cx += adv
        h = hh
    return h


def mode_bar(u, th, y, kb_on, laptop_on):
    cx = 3
    h = 0
    for label, on in (("테마 " + th["name"], th["name"] == "블랙"),
                      ("키보드 " + ("ON" if kb_on else "OFF"), kb_on),
                      ("노트북 " + ("ON" if laptop_on else "OFF"), laptop_on)):
        adv, hh = toggle_btn(u, th, cx, y, label, on)
        cx += adv
        h = hh
    return h


def panel(u, th, x, y, w, h, head, rows, cursor, active, marks=(), tag=None):
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"] if active else th["dim"])
    rh = u.line_h(SP)
    head_h = rh + 2
    tag_s = tag if tag else "%d/%d" % (cursor, len(rows) - 1)
    u.text(x + 4, y + head_h / 2, u.fit(head, w - 24 - u.tw(tag_s, SP), SP),
           th["cyan"] if active else th["dim"], SP, anchor="lm")
    u.text(x + w - 4, y + head_h / 2, tag_s, th["cyan"] if active else th["dim"], SP, anchor="rm")
    u.hline(x + 4, y + head_h, x + w - 4, th["cyan"] if active else th["dim"])

    cw = u.tw("0", SP)
    date_w = cw * 14.4
    size_w = cw * 6.4
    right = x + w - 4
    size_right = right - date_w - cw * 0.7
    name_x = x + 4 + cw * 1.7
    name_w = size_right - size_w - name_x - cw * 0.4

    body = y + head_h + 2
    n_fit = int((y + h - body - 2) / rh)
    for i in range(n_fit):
        if i >= len(rows):
            break
        name, is_dir, size, date = rows[i]
        y0 = body + i * rh
        cur = i == cursor
        marked = name in marks
        if cur:
            u.rect(x + 1, y0, w - 2, rh, fill=th["cursor"] if active else th["dim"])
        mid = y0 + rh / 2
        u.text(x + 4, mid, "*" if marked else " ", th["yellow"], SP, anchor="lm")
        color = th["black"] if cur else (th["yellow"] if marked else (th["pale"] if is_dir else th["white"]))
        shown = name + "\\" if (is_dir and name != "..") else name
        u.text(name_x, mid, u.fit(shown, name_w, SP), color, SP, anchor="lm")
        sz = "<UP>" if name == ".." else ("<DIR>" if is_dir else size)
        u.text(size_right, mid, sz, th["black"] if cur else (th["yellow"] if marked else th["white"]),
               SP, anchor="rm")
        u.text(right, mid, date, th["black"] if cur else (th["yellow"] if marked else th["pale"]),
               SP, anchor="rm")


def status_bar(u, th, y, w, msg, info):
    h = u.line_h(11) + u.line_h(10) + 8
    u.rect(3, y, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, y + h * 0.30, u.fit(msg, w - 18, 11), th["yellow"], 11, anchor="lm")
    u.text(8, y + h * 0.74, u.fit(info, w - 18, 10), th["pale"], 10, anchor="lm")
    return h


DOCK_ROWS = [
    ["Tab", "Space", "..", "▲", "PgUp", "F2 이름", "F3 보기", "F5 복사", "F6 이동"],
    ["◀", "▼", "▶", "Enter", "PgDn", "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP"],
]
DOCK_H = 38 * 2 + 4 * 3


def dock2(u, y, w):
    gap = 4
    key_h = 38
    cols = len(DOCK_ROWS[0])
    min_w = []
    for i in range(cols):
        mw = max(u.tw(DOCK_ROWS[r][i], SP_KEY) for r in range(2)) + 12
        min_w.append(max(40, mw))
    avail = (w - 6) - gap * (cols + 1)
    ms = sum(min_w)
    scale = avail / ms if avail > ms else 1.0
    widths = [m * scale for m in min_w]
    for r in range(2):
        x = 3 + gap
        for i in range(cols):
            cap(u, x, y + gap + r * (key_h + gap), widths[i], key_h, DOCK_ROWS[r][i])
            x += widths[i] + gap
    return DOCK_H


FULL_ROWS = [
    ["Esc", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "Del"],
    ["1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "⌫"],
    ["Tab", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "..", "PgUp"],
    ["전체", "A", "S", "D", "F", "G", "H", "J", "K", "L", "Enter", "PgDn"],
    ["ZIP", "Z", "X", "C", "V", "B", "N", "M", ".", "Space", "▲", "Home"],
    ["한/영", "최근파일", "Space", "End", "◀", "▼", "▶"],
]
FULL_TOKENS = [
    ["ESC", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "DEL"],
    ["1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "BS"],
    ["TAB", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "PARENT", "PGUP"],
    ["ALL", "A", "S", "D", "F", "G", "H", "J", "K", "L", "ENTER", "PGDN"],
    ["ZIP", "Z", "X", "C", "V", "B", "N", "M", "DOT", "SPACE", "UP", "HOME"],
    ["HANGEUL", "RECENT", "SPACE", "END", "LEFT", "DOWN", "RIGHT"],
]


def _disp_width(s):
    return sum(1 if ord(c) < 0x2000 else 2 for c in s)


def _weight(token, label):
    if token == "SPACE":
        return 2.6
    if token in ("HANGEUL", "RECENT"):
        return 2.0
    if token in ("ALL", "ENTER"):
        return 1.8
    n = max(1, _disp_width(label))
    return max(0.95, n * 0.52 + 0.5)


def full_kb(u, x, y, w, h):
    gap = 4
    u.rrect(x, y, w, h, 6, fill=PLATE)
    u.rect(x, y, w, 1, fill=PLATE_EDGE)
    rows = len(FULL_ROWS)
    key_h = max(20, (h - gap * (rows + 1)) / float(rows))
    sp = max(9, min(13, key_h * 0.34))
    for r in range(rows):
        labels = FULL_ROWS[r]
        tokens = FULL_TOKENS[r]
        weights = [_weight(tokens[i], labels[i]) for i in range(len(labels))]
        total = sum(weights)
        avail = w - gap * (len(labels) + 1)
        cx = x + gap
        ry = y + gap + r * (key_h + gap)
        for i, lab in enumerate(labels):
            kw = avail * weights[i] / total
            cap(u, cx, ry, kw, key_h, lab, sp=sp)
            cx += kw + gap


# ─────────────────────────────────────────── 데이터

ROOT_PATH = "/storage/emulated/0"
DOWN_PATH = "/storage/emulated/0/Download"

ROOT_ROWS = [
    ("..", True, "", ""),
    ("Android", True, "", "26-11-30 08:12"),
    ("DCIM", True, "", "26-12-07 19:41"),
    ("Download", True, "", "26-12-08 00:12"),
    ("Documents", True, "", "26-12-05 09:03"),
    ("KakaoTalk", True, "", "26-12-07 12:31"),
    ("Movies", True, "", "26-11-28 21:20"),
    ("Music", True, "", "26-11-22 13:47"),
    ("Pictures", True, "", "26-12-06 17:05"),
    ("2027_업무계획", True, "", "26-12-07 22:58"),
    ("메모.txt", False, "18K", "26-12-07 23:40"),
    ("전기기사_일정.pdf", False, "412K", "26-12-03 06:21"),
]

DOWN_ROWS = [
    ("..", True, "", ""),
    ("공문_외주정비_입찰공고.pdf", False, "1.2M", "26-12-08 06:41"),
    ("사진_모음.zip", False, "38.4M", "26-12-07 18:55"),
    ("MDIR_v1.0.2.apk", False, "273K", "26-12-08 07:12"),
    ("보고서_최종.docx", False, "88K", "26-12-06 14:02"),
    ("겨울_여행_계획.xlsx", False, "24K", "26-12-02 20:19"),
    ("받은_영수증_2026.pdf", False, "670K", "26-11-30 09:44"),
    ("스크린샷_1207.png", False, "2.8M", "26-12-07 21:03"),
]

RECENT_ROWS = [
    ("Download/공문_외주정비_입찰공고.pdf", False, "1.2M", "26-12-08 06:41"),
    ("DCIM/Camera/IMG_20261208_065102.jpg", False, "4.2M", "26-12-08 06:51"),
    ("KakaoTalk/Download/사진_모음.zip", False, "38.4M", "26-12-08 06:33"),
    ("Documents/2027_업무계획_초안.hwp", False, "96K", "26-12-08 05:58"),
    ("Download/MDIR_v1.0.2.apk", False, "273K", "26-12-08 05:40"),
    ("Pictures/스크린샷_1208_0522.png", False, "1.1M", "26-12-08 05:22"),
    ("Download/니로_보증_민원_답변.pdf", False, "1.9M", "26-12-07 23:04"),
    ("Music/voice_1207.m4a", False, "3.1M", "26-12-07 22:47"),
    ("DCIM/Camera/IMG_20261207_194120.jpg", False, "3.8M", "26-12-07 19:41"),
    ("Documents/쌍둥이_입학서류.hwp", False, "96K", "26-12-07 16:02"),
    ("Download/공무원_9급_일정.png", False, "740K", "26-12-07 09:31"),
    ("Recordings/통화_1207.m4a", False, "820K", "26-12-07 07:12"),
]


# ─────────────────────────────────────────── 화면 4컷 (dp 좌표)

def screen_folded(img, w, h, s):
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, False, False) + 3
    cy += quick_bar(u, th, cy, False) + 3
    cy += mode_bar(u, th, cy, True, False) + 3
    status_h = u.line_h(11) + u.line_h(10) + 8
    area = h - cy - DOCK_H - status_h - 6
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 3, True)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 1, False,
          marks=("사진_모음.zip",))
    dy = cy + area + 3
    u.rect(0, dy - 2, w, DOCK_H + 4, fill=PLATE)
    dock2(u, dy, w)
    u.text(w - 3, dy + DOCK_H / 2, "»", CAP_AMBER, SP_KEY + 2, anchor="rm")
    status_bar(u, th, dy + DOCK_H + 3, w,
               "2줄 키보드는 옆으로 밀면 나머지 키가 나옵니다",
               "A 11  B 7(선택1)  |  이름▲  |  여유 78.4G")


def screen_wide_black(img, w, h, s):
    th = BLACK
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, False, True) + 3
    cy += quick_bar(u, th, cy, True) + 3
    cy += mode_bar(u, th, cy, True, False) + 3
    status_h = u.line_h(11) + u.line_h(10) + 8
    area = h - cy - DOCK_H - status_h - 6
    gap = 4
    pw = (w - 6 - gap) / 2
    panel(u, th, 3, cy, pw, area, ROOT_PATH, ROOT_ROWS, 4, True)
    panel(u, th, 3 + pw + gap, cy, pw, area, DOWN_PATH, DOWN_ROWS, 1, False,
          marks=("공문_외주정비_입찰공고.pdf",))
    dy = cy + area + 3
    u.rect(0, dy - 2, w, DOCK_H + 4, fill=PLATE)
    dock2(u, dy, w)
    status_bar(u, th, dy + DOCK_H + 3, w,
               "블랙 테마 — OLED 리얼 블랙(#0A0C10) + 시안·앰버",
               "A 11  B 7(선택1)  |  이름▲  |  여유 78.4G")


def screen_recent(img, w, h, s):
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, False, True) + 3
    cy += quick_bar(u, th, cy, True) + 3
    cy += mode_bar(u, th, cy, False, False) + 3
    status_h = u.line_h(11) + u.line_h(10) + 8
    keys_h = u.line_h(SP_KEY) + 14
    area = h - cy - keys_h * 2 - status_h - 12
    gap = 4
    pw = (w - 6 - gap) / 2
    panel(u, th, 3, cy, pw, area, "[최근 파일] 최근에 고친 순", RECENT_ROWS, 2, True, tag="12개")
    panel(u, th, 3 + pw + gap, cy, pw, area, DOWN_PATH, DOWN_ROWS, 3, False,
          marks=("MDIR_v1.0.2.apk",))
    ky = cy + area + 4
    cx = 3
    for lab in ["▲", "▼", "PgUp", "PgDn", "Space 선택", "Enter", ".. 상위", "Tab 전환"]:
        adv, _ = key_btn(u, th, cx, ky, lab)
        cx += adv
    fy = ky + keys_h + 3
    cx = 3
    for lab in ["Tab 전환", "전체선택", "F2 이름", "F3 보기", "F5 복사", "F6 이동",
                "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "정렬"]:
        if cx + u.tw(lab, SP_KEY) + 22 > w - 3:
            u.text(w - 6, fy + keys_h / 2, "»", th["yellow"], SP_KEY, anchor="rm")
            break
        adv, _ = key_btn(u, th, cx, fy, lab)
        cx += adv
    status_bar(u, th, fy + keys_h + 4, w,
               "[최근 파일] 12개 — 최근에 고친 순 (F3 보기 · F5/F6 반대편으로)",
               "A 최근12  B 7(선택1)  |  이름▲  |  여유 78.4G")


def screen_laptop(img, w, h, s):
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, True, True) + 3
    cy += mode_bar(u, th, cy, False, True) + 3
    status_h = u.line_h(11) + u.line_h(10) + 8
    avail = h - cy - status_h - 6
    ph = avail / 2
    gap = 4
    pw = (w - 6 - gap) / 2
    panel(u, th, 3, cy, pw, ph, ROOT_PATH, ROOT_ROWS, 2, True)
    panel(u, th, 3 + pw + gap, cy, pw, ph, DOWN_PATH, DOWN_ROWS, 3, False,
          marks=("보고서_최종.docx",))
    ky = cy + ph + 3
    kh = (cy + avail) - ky
    u.rect(0, ky - 2, w, kh + 4, fill=PLATE)
    full_kb(u, 1, ky, w - 2, kh - 1)
    status_bar(u, th, h - status_h - 3, w,
               "노트북 모드 — 위 절반 2패널, 아래 절반 6행 풀 키보드",
               "A 11  B 7(선택1)  |  이름▲  |  여유 78.4G")


# ─────────────────────────────────────────── 캔버스

def device(img, x, y, w, h):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def caption(img, x, y, text, size):
    ImageDraw.Draw(img).text((x, y), text, font=font(SANS, size), fill=(20, 20, 26))


def make_screen(wd, hd, s, fn):
    im = Image.new("RGB", (int(round(wd * s)), int(round(hd * s))), BLUE["bg"])
    fn(im, wd, hd, s)
    return im


def render(s=1.15):
    s = float(s)
    FW, FH = 380, 700      # 접은 화면 (dp)
    WW, WH = 760, 540      # 펼친 화면 (dp)
    cell = int(810 * s)
    mx = int(40 * s)
    title_h = int(120 * s)

    row1_h = int(FH * s)
    H1 = title_h + row1_h + int(60 * s)
    row2_h = int(WH * s)
    H = H1 + row2_h + int(60 * s)
    W = mx * 2 + cell * 2
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(22 * s)), "MDIR v1.0.2 — 화면 미리보기", font=font(SANS, int(38 * s)),
           fill=(16, 16, 22))
    d.text((mx, int(72 * s)),
           "정통 도스 MDIR III 2패널 파일 관리자 · com.hsh.mdir · arm64-v8a · "
           "최근 파일 · 파랑/블랙 · 2줄 도킹 베이지 키보드 · 반접힘 노트북 모드",
           font=font(SANS, int(18 * s)), fill=(72, 72, 84))

    # ① 접은 전면 — 왼쪽 위
    sc = make_screen(FW, FH, s, screen_folded)
    ox = mx + (cell - sc.width) // 2
    oy = title_h
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(16 * s),
            "① 접은 화면 · 파랑 · 2줄 도킹 베이지 키보드", int(20 * s))

    # ② 펼친 가로 · 블랙 — 오른쪽 위
    sc = make_screen(WW, WH, s, screen_wide_black)
    ox = mx + cell + (cell - sc.width) // 2
    oy = title_h + int(60 * s)
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(16 * s),
            "② 펼친 화면 · 블랙 테마 · 2줄 도킹", int(20 * s))

    # ③ 최근 파일 — 왼쪽 아래
    sc = make_screen(WW, WH, s, screen_recent)
    ox = mx + (cell - sc.width) // 2
    oy = H1
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(16 * s),
            "③ [최근 파일] — 순수 Rust 스캔, 최근 수정 60개", int(20 * s))

    # ④ 노트북 모드 — 오른쪽 아래
    sc = make_screen(WW, WH, s, screen_laptop)
    ox = mx + cell + (cell - sc.width) // 2
    oy = H1
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(16 * s),
            "④ 폴드8 반접힘 노트북 모드 — 6행 풀 베이지 키보드", int(20 * s))

    return img


def main():
    img = render(1.15)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.2-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
