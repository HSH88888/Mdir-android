#!/usr/bin/env python3
"""MDIR v1.0.3 화면 미리보기 (4컷).

① 접은 화면 · 파랑 · 상·하 2패널 · 간단 보기(2열) · 2줄 도킹 키보드는 오른쪽 엄지 구역부터
② 펼친 화면 · 블랙 · 1칸 크게 · 간단 보기(4열)
③ 펼친 화면 · 파랑 · 좌·우 2패널 · 자세히 보기 · 글자 확대(17pt)
④ 접은 화면 · 블랙 · 1칸 크게 · 자세히 보기 · 글자 축소(11pt)

상단 [1칸] [상·하] [좌·우] 배치 전환과 [가-] [가+] [자세히] [간단] 줄,
그리고 2줄 도킹 키보드의 오른쪽 배치(`.. Space ▲ PgDn` / `Enter ◀ ▼ ▶`)를 보여 준다.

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

PAGE = (243, 243, 245)

SP = 13.5          # 패널 글자 (기본 fontSp)
SP_KEY = 11.5      # 도스 기능키
SP_DOCK = 11.0     # 2줄 도킹 키캡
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
    """Dos.key — 38dp 최소 높이 기능키."""
    pad = 10
    w = u.tw(label, sp) + pad * 2
    h = max(38, u.line_h(sp) + 14)
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
    u.text(x + w / 2, y + h / 2 - 1, label, th["yellow"], sp, anchor="mm")
    return w + 4, h


def key_small(u, th, x, y, label, sp=12):
    """Dos.keySmall — 32dp 최소 높이 보조키."""
    pad = 8
    w = max(40, u.tw(label, sp) + pad * 2)
    h = max(32, u.line_h(sp) + 6)
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
    u.text(x + w / 2, y + h / 2 - 1, label, th["yellow"], sp, anchor="mm")
    return w + 4, h


def toggle_btn(u, th, x, y, label, on, sp=12.5, draw=True):
    """Dos.toggle — 켜져 있으면 앰버 바탕 + 검은 글씨."""
    pad = 8
    w = u.tw(label, sp) + pad * 2
    h = max(32, u.line_h(sp) + 10)
    if not draw:
        return w, h
    if on:
        u.rect(x, y, w, h, fill=th["yellow"])
        u.text(x + w / 2, y + h / 2 - 1, label, th["black"], sp, anchor="mm")
    else:
        u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
        u.text(x + w / 2, y + h / 2 - 1, label, th["yellow"], sp, anchor="mm")
    return w + 4, h


def cap(u, x, y, w, h, label, sp=SP_DOCK, down=False, amber=False):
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


def title_bar(u, th, w, sub, badge="패널 A"):
    h = u.line_h(SP_TITLE) + 6
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR v1.0.3", th["cyan"], SP_TITLE, anchor="lm")
    tw = u.tw("MDIR v1.0.3", SP_TITLE)
    u.text(8 + tw + 4, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, badge, th["yellow"], 12, anchor="rm")
    return h


def quick_bar(u, th, y):
    cx = 3
    h = 0
    for lab in ["내장", "다운로드", "사진", "문서", "최근 파일"]:
        adv, hh = key_btn(u, th, cx, y, lab)
        cx += adv
        h = hh
    return h


def mode_bar(u, th, y, kb_on, laptop_on, layout):
    """[1칸] [상·하] [좌·우]  |  [테마] [키보드] [노트북]"""
    cx = 3
    h = 0
    for label, on in (("1칸", layout == "big"), ("상·하", layout == "v"), ("좌·우", layout == "h")):
        adv, hh = toggle_btn(u, th, cx, y, label, on)
        cx += adv
        h = hh
    cx += 8
    for label, on in (("테마 " + th["name"], th["name"] == "블랙"),
                      ("키보드 " + ("ON" if kb_on else "OFF"), kb_on),
                      ("노트북 " + ("ON" if laptop_on else "OFF"), laptop_on)):
        adv, hh = toggle_btn(u, th, cx, y, label, on)
        cx += adv
        h = hh
    return h


def view_bar(u, th, y, w, sp, simple):
    """[가-] [가+] 글자 13.5 ............ [자세히] [간단]"""
    cx = 3
    h = 0
    for lab in ("가-", "가+"):
        adv, hh = key_small(u, th, cx, y, lab)
        cx += adv
        h = hh
    lab = "글자 %.1f" % sp
    u.text(cx + 2, y + h / 2, lab, th["pale"], 11, anchor="lm")
    wj, _ = toggle_btn(u, th, 0, 0, "자세히", not simple, draw=False)
    wg, _ = toggle_btn(u, th, 0, 0, "간단", simple, draw=False)
    toggle_btn(u, th, w - 7 - wg + 4, y, "간단", simple)
    toggle_btn(u, th, w - 7 - wg + 4 - wj + 4, y, "자세히", not simple)
    return h


def panel(u, th, x, y, w, h, head, rows, cursor, active, sp=SP, simple=False,
          cols=2, marks=(), tag=None, top=0):
    u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"] if active else th["dim"])
    rh = u.line_h(sp)
    head_h = rh + 2
    if simple:
        tag_s = "%d개 %d열" % (len(rows), cols)
    else:
        tag_s = tag if tag else "%d/%d" % (cursor, len(rows) - 1)
    u.text(x + 4, y + head_h / 2, u.fit(head, w - 24 - u.tw(tag_s, sp), sp),
           th["cyan"] if active else th["dim"], sp, anchor="lm")
    u.text(x + w - 4, y + head_h / 2, tag_s, th["cyan"] if active else th["dim"], sp, anchor="rm")
    u.hline(x + 4, y + head_h, x + w - 4, th["cyan"] if active else th["dim"])

    body = y + head_h + 2
    n_row = int((y + h - body - 2) / rh)

    if simple:
        cw = u.tw("0", sp)
        col_w = (w - 8) / float(cols)
        for ci in range(cols):
            x0 = x + 4 + ci * col_w
            name_x = x0 + cw * 1.3
            name_w = col_w - cw * 1.9
            for ri in range(n_row):
                idx = (top // max(1, n_row) + ci) * n_row + ri if top else ci * n_row + ri
                if idx >= len(rows):
                    break
                name, is_dir, size, date = rows[idx]
                y0 = body + ri * rh
                cur = idx == cursor
                marked = name in marks
                if cur:
                    u.rect(x0 - cw * 0.2, y0, col_w - cw * 0.4, rh,
                           fill=th["cursor"] if active else th["dim"])
                mid = y0 + rh / 2
                u.text(x0 - cw * 0.1, mid, "*" if marked else " ", th["yellow"], sp, anchor="lm")
                color = th["black"] if cur else (th["yellow"] if marked
                                                 else (th["pale"] if is_dir else th["white"]))
                shown = name + "\\" if (is_dir and name != "..") else name
                u.text(name_x, mid, u.fit(shown, name_w, sp), color, sp, anchor="lm")
        return

    cw = u.tw("0", sp)
    date_w = cw * 14.4
    size_w = cw * 6.4
    right = x + w - 4
    size_right = right - date_w - cw * 0.7
    name_x = x + 4 + cw * 1.7
    name_w = size_right - size_w - name_x - cw * 0.4

    for i in range(n_row):
        if i >= len(rows):
            break
        name, is_dir, size, date = rows[i]
        y0 = body + i * rh
        cur = i == cursor
        marked = name in marks
        if cur:
            u.rect(x + 1, y0, w - 2, rh, fill=th["cursor"] if active else th["dim"])
        mid = y0 + rh / 2
        u.text(x + 4, mid, "*" if marked else " ", th["yellow"], sp, anchor="lm")
        color = th["black"] if cur else (th["yellow"] if marked
                                         else (th["pale"] if is_dir else th["white"]))
        shown = name + "\\" if (is_dir and name != "..") else name
        u.text(name_x, mid, u.fit(shown, name_w, sp), color, sp, anchor="lm")
        sz = "<UP>" if name == ".." else ("<DIR>" if is_dir else size)
        u.text(size_right, mid, sz, th["black"] if cur else (th["yellow"] if marked else th["white"]),
               sp, anchor="rm")
        u.text(right, mid, date, th["black"] if cur else (th["yellow"] if marked else th["pale"]),
               sp, anchor="rm")


def status_bar(u, th, y, w, msg, info, item=None):
    h = u.line_h(11) + u.line_h(10) + 8 + (u.line_h(10.5) if item else 0)
    u.rect(3, y, w - 6, h, fill=th["bg"], outline=th["cyan"])
    cy = y + 3
    u.text(8, cy + u.line_h(11) / 2, u.fit(msg, w - 18, 11), th["yellow"], 11, anchor="lm")
    cy += u.line_h(11)
    if item:
        name, meta = item
        meta_w = u.tw(meta, 10)
        u.text(8, cy + u.line_h(10.5) / 2, u.fit(name, w - 24 - meta_w, 10.5), th["white"],
               10.5, anchor="lm")
        u.text(w - 8, cy + u.line_h(10.5) / 2, meta, th["cyan"], 10, anchor="rm")
        cy += u.line_h(10.5)
    u.text(8, cy + u.line_h(10) / 2, u.fit(info, w - 18, 10), th["pale"], 10, anchor="lm")
    return h


# ── 2줄 도킹 키보드 (KeyDock.TOKENS / LABELS)

DOCK_ROWS = [
    ["Tab", "F2 이름", "F3 보기", "F5 복사", "PgUp", "..", "Space", "▲", "PgDn"],
    ["F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "Enter", "◀", "▼", "▶"],
]
DOCK_KEY_H = 38
DOCK_GAP = 3


def dock_cols(u):
    cols = len(DOCK_ROWS[0])
    widths = []
    for i in range(cols):
        w = max(u.tw(DOCK_ROWS[r][i], SP_DOCK) for r in range(2)) + 9
        widths.append(max(38, w))
    return widths


def dock2(u, y, w):
    """오른쪽 끝(엄지 구역)에 맞춰 그리고, 넘치는 왼쪽은 화면 밖으로 잘린다."""
    widths = dock_cols(u)
    total = sum(widths) + DOCK_GAP * (len(widths) + 1)
    avail = w - 6
    x_start = 3 + DOCK_GAP
    clipped = total > avail
    if clipped:
        x_start = 3 + avail - total + DOCK_GAP  # 오른쪽 정렬
    for r in range(2):
        x = x_start
        for i in range(len(widths)):
            cap(u, x, y + DOCK_GAP + r * (DOCK_KEY_H + DOCK_GAP), widths[i], DOCK_KEY_H,
                DOCK_ROWS[r][i])
            x += widths[i] + DOCK_GAP
    if clipped:
        u.text(3 + 6, y + (DOCK_KEY_H * 2 + DOCK_GAP * 3) / 2, "«", CAP_AMBER, SP_DOCK + 3,
               anchor="lm")
    return DOCK_KEY_H * 2 + DOCK_GAP * 3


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
    u.rrect(x, y, w, h, 6, fill=(34, 30, 25))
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
    ("통화녹음.m4a", False, "820K", "26-12-07 07:12"),
    ("쌍둥이_입학서류.hwp", False, "96K", "26-12-07 16:02"),
    ("차량_보증_민원.pdf", False, "1.9M", "26-12-07 23:04"),
    ("마라톤_회칙_2027.pdf", False, "260K", "26-12-06 11:20"),
    ("스크린샷_1208.png", False, "1.1M", "26-12-08 05:22"),
    ("업무계획_초안.hwp", False, "96K", "26-12-08 05:58"),
    ("용접_일정표.pdf", False, "212K", "26-12-02 09:14"),
    ("겨울_여행.xlsx", False, "24K", "26-12-02 20:19"),
]

DOWN_ROWS = [
    ("..", True, "", ""),
    ("공문_외주정비_입찰공고.pdf", False, "1.2M", "26-12-08 06:41"),
    ("사진_모음.zip", False, "38.4M", "26-12-07 18:55"),
    ("MDIR_v1.0.3.apk", False, "277K", "26-12-08 07:12"),
    ("보고서_최종.docx", False, "88K", "26-12-06 14:02"),
    ("겨울_여행_계획.xlsx", False, "24K", "26-12-02 20:19"),
    ("받은_영수증_2026.pdf", False, "670K", "26-11-30 09:44"),
    ("스크린샷_1207.png", False, "2.8M", "26-12-07 21:03"),
    ("통신요금_고지서.pdf", False, "184K", "26-12-05 10:22"),
    ("이력서_영문_초안.hwp", False, "132K", "26-12-04 08:40"),
    ("니로_보증_답변.pdf", False, "1.9M", "26-12-07 23:04"),
    ("전기기사_필기_요약.pdf", False, "1.4M", "26-12-03 06:21"),
    ("용접기능사_일정.pdf", False, "212K", "26-12-02 09:14"),
    ("업무계획_카드.xlsx", False, "48K", "26-12-07 22:58"),
    ("카톡_백업_2026.tar", False, "412M", "26-12-01 23:58"),
    ("국민신문고_접수증.pdf", False, "96K", "26-11-22 18:23"),
    ("공무원_9급_일정.png", False, "740K", "26-12-07 09:31"),
    ("강릉_KTX_시간표.pdf", False, "318K", "26-11-25 05:47"),
    ("아파트_매매_체크.pdf", False, "512K", "26-11-20 06:52"),
    ("회칙_수정본.hwp", False, "84K", "26-11-24 18:26"),
    ("앱_스토어_문구.txt", False, "6K", "26-11-20 07:48"),
    ("폴드8_캡처.png", False, "3.2M", "26-11-20 08:24"),
]


# ─────────────────────────────────────────── 화면 4컷 (dp 좌표)

def screen_folded(img, w, h, s):
    """① 접은 화면 · 파랑 · 상·하 · 간단(2열) · 도킹 키보드."""
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (상·하)") + 3
    cy += quick_bar(u, th, cy) + 3
    cy += mode_bar(u, th, cy, True, False, "v") + 3
    cy += view_bar(u, th, cy, w, sp, True) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + u.line_h(10.5) + 10
    area = h - cy - dock_h - status_h - 9
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 3, True, sp=sp, simple=True, cols=2)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 2, False, sp=sp,
          simple=True, cols=2, marks=("사진_모음.zip",))

    dy = cy + area + 3
    dock2(u, dy, w)

    status_bar(u, th, dy + dock_h + 3, w,
               "간단 보기 — 이름만 다단 열 · ◀▶ 열 이동, Tab 패널",
               "A 20  B 22(선택1)  |  이름▲  |  간단 글자 13.5  |  여유 78.4G",
               item=("Download", "폴더   26-12-08 00:12"))


def screen_wide_big(img, w, h, s):
    """② 펼친 화면 · 블랙 · 1칸 크게 · 간단(4열)."""
    th = BLACK
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = 3
    cy += title_bar(u, th, w, "  1칸 크게 (좌·우)") + 3
    cy += quick_bar(u, th, cy) + 3
    cy += mode_bar(u, th, cy, True, False, "big") + 3
    cy += view_bar(u, th, cy, w, sp, True) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + u.line_h(10.5) + 10
    area = h - cy - dock_h - status_h - 9
    gap = 4
    big = (w - 6 - gap) * 2.6 / 3.6
    small = (w - 6 - gap) - big
    panel(u, th, 3, cy, big, area, DOWN_PATH, DOWN_ROWS, 2, True, sp=sp, simple=True, cols=4)
    panel(u, th, 3 + big + gap, cy, small, area, DOWN_PATH, DOWN_ROWS, 9, False, sp=sp,
          simple=True, cols=2)

    dy = cy + area + 3
    dock2(u, dy, w)

    status_bar(u, th, dy + dock_h + 3, w,
               "1칸 크게 — 활성 패널이 넓게 (◀▶ 또는 Tab 으로 패널 바꿈)",
               "A 22  B 22  |  이름▲  |  간단 글자 13.5  |  테마 블랙  |  여유 78.4G",
               item=("사진_모음.zip", "38.4M   26-12-07 18:55"))


def screen_wide_detail(img, w, h, s):
    """③ 펼친 화면 · 파랑 · 좌·우 · 자세히 · 글자 17."""
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 17.0
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (좌·우)", badge="패널 B") + 3
    cy += quick_bar(u, th, cy) + 3
    cy += mode_bar(u, th, cy, False, False, "h") + 3
    cy += view_bar(u, th, cy, w, sp, False) + 3

    keys_h = u.line_h(SP_KEY) + 14
    status_h = u.line_h(11) + u.line_h(10) + 8
    area = h - cy - keys_h * 2 - status_h - 20
    gap = 4
    pw = (w - 6 - gap) / 2
    panel(u, th, 3, cy, pw, area, ROOT_PATH, ROOT_ROWS, 4, False, sp=sp)
    panel(u, th, 3 + pw + gap, cy, pw, area, DOWN_PATH, DOWN_ROWS, 1, True, sp=sp,
          marks=("공문_외주정비_입찰공고.pdf",))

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
               "글자 17.0 — 가+ 로 키우고 핀치로도 조절 (최대 27, 최소 9) · 자세히 보기",
               "A 12  B 8(선택1)  |  이름▲  |  자세히 글자 17.0  |  여유 78.4G")


def screen_folded_big(img, w, h, s):
    """④ 접은 화면 · 블랙 · 1칸 크게 · 자세히 · 글자 11."""
    th = BLACK
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 11.0
    cy = 3
    cy += title_bar(u, th, w, "  1칸 크게 (상·하)") + 3
    cy += quick_bar(u, th, cy) + 3
    cy += mode_bar(u, th, cy, True, False, "big") + 3
    cy += view_bar(u, th, cy, w, sp, False) + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 8
    area = h - cy - dock_h - status_h - 9
    gap = 4
    big = (area - gap) * 2.6 / 3.6
    small = (area - gap) - big
    panel(u, th, 3, cy, w - 6, big, DOWN_PATH, DOWN_ROWS, 2, True, sp=sp)
    panel(u, th, 3, cy + big + gap, w - 6, small, ROOT_PATH, ROOT_ROWS, 3, False, sp=sp)

    dy = cy + area + 3
    dock2(u, dy, w)

    status_bar(u, th, dy + dock_h + 3, w,
               "글자 11.0 — 가- 로 줄여 한 화면에 더 많이",
               "A 22  B 20  |  이름▲  |  자세히 글자 11.0  |  테마 블랙  |  여유 78.4G")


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
    row2_h = int(FH * s)
    H = H1 + row2_h + int(60 * s)
    W = mx * 2 + cell * 2
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(22 * s)), "MDIR v1.0.3 — 화면 미리보기", font=font(SANS, int(38 * s)),
           fill=(16, 16, 22))
    d.text((mx, int(72 * s)),
           "정통 도스 MDIR III 2패널 파일 관리자 · com.hsh.mdir · arm64-v8a · "
           "[1칸/상·하/좌·우] 자유 전환 · [가-/가+] 글자 · [자세히/간단] 다단 열 · "
           "오른쪽 엄지 키 배치",
           font=font(SANS, int(18 * s)), fill=(72, 72, 84))

    # ① 접은 · 파랑 · 상·하 · 간단 2열 — 왼쪽 위
    sc = make_screen(FW, FH, s, screen_folded)
    ox = mx + (cell - sc.width) // 2
    oy = title_h
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(24 * s),
            "① 접은 · 상·하 · 간단 2열 · 도킹은 오른쪽 엄지 구역부터", int(20 * s))

    # ② 펼친 · 블랙 · 1칸 크게 · 간단 4열 — 오른쪽 위
    sc = make_screen(WW, WH, s, screen_wide_big)
    ox = mx + cell + (cell - sc.width) // 2
    oy = title_h + int(60 * s)
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(24 * s),
            "② 펼친 · 1칸 크게 · 간단 4열 (블랙 테마)", int(20 * s))

    # ③ 펼친 · 파랑 · 좌·우 · 자세히 17 — 왼쪽 아래
    sc = make_screen(WW, WH, s, screen_wide_detail)
    ox = mx + (cell - sc.width) // 2
    oy = H1
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(24 * s),
            "③ 펼친 · 좌·우 · 자세히 · 글자 17 (가+ / 핀치)", int(20 * s))

    # ④ 접은 · 블랙 · 1칸 크게 · 글자 11 — 오른쪽 아래
    sc = make_screen(FW, FH, s, screen_folded_big)
    ox = mx + cell + (cell - sc.width) // 2
    oy = H1
    device(img, ox, oy, sc.width, sc.height)
    img.paste(sc, (ox, oy))
    caption(img, ox - int(6 * s), oy + sc.height + int(24 * s),
            "④ 접은 · 1칸 크게 · 글자 11 (가-)", int(20 * s))

    return img


def main():
    img = render(1.15)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.3-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
