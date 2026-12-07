#!/usr/bin/env python3
"""MDIR v1.0.0 화면 미리보기 이미지 생성.

app/src 의 실제 색·치수(여백 3dp, 테두리 1dp, 12.5sp 모노스페이스, 행 높이 = 글꼴
metrics + 2dp)를 그대로 옮겨 그린다. 폰트는 Android monospace 와 가장 비슷한
Noto Sans Mono CJK KR (한글은 2칸 폭).
"""
import os
from PIL import Image, ImageDraw, ImageFont

C_BG = (0, 0, 170)
CYAN = (0, 255, 255)
YELLOW = (255, 255, 85)
WHITE = (255, 255, 255)
BLACK = (0, 0, 0)
CURSOR = (0, 170, 170)
DIM = (0, 106, 106)
PALE = (85, 255, 255)
PAGE = (243, 243, 245)

MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.otf"
SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.otf"
SANS_B = SANS

_cache = {}


def font(path, px):
    key = (path, px)
    if key not in _cache:
        _cache[key] = ImageFont.truetype(path, max(6, px))
    return _cache[key]


class Ui:
    """dp 단위로 그리는 도우미. s = 픽셀/dp 배율."""

    def __init__(self, img, s=1.6, ox=0, oy=0):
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
        x0, y0 = self.ox + self.px(x), self.oy + self.px(y)
        x1, y1 = self.ox + self.px(x + w), self.oy + self.px(y + h)
        if fill is not None:
            self.d.rectangle([x0, y0, x1, y1], fill=fill)
        if outline is not None:
            self.d.rectangle([x0, y0, x1, y1], outline=outline, width=max(1, self.px(width)))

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


SP = 12.5          # 본문 글꼴 (DirPanelView 와 동일)
SP_KEY = 11.5      # 기능키
H1 = 12.5          # 제목

# ─────────────────────────────────────────────── 부품


def key_btn(u, x, y, label, sp=SP_KEY):
    pad = 5
    w = u.tw(label, sp) + pad * 2
    h = u.line_h(sp) + 4
    u.rect(x, y, w, h, fill=C_BG, outline=YELLOW)
    u.text(x + w / 2, y + h / 2, label, YELLOW, sp, anchor="mm")
    return w + 4, h


def title_bar(u, x, y, w, wide, badge):
    h = u.line_h(H1) + 6
    u.rect(x, y, w, h, fill=C_BG, outline=CYAN)
    u.text(x + 5, y + h / 2, "MDIR v1.0.0", CYAN, H1, anchor="lm")
    sub = "2-PANEL (좌·우)" if wide else "2-PANEL (상·하)"
    u.text(x + 5 + u.tw("MDIR v1.0.0", H1) + 10, y + h / 2, sub, PALE, 10.5, anchor="lm")
    u.text(x + w - 5, y + h / 2, badge, YELLOW, 12, anchor="rm")
    return h


def quick_bar(u, x, y, wide):
    cx, h = x, 0
    labels = ["내장", "다운로드", "사진", "문서"]
    if not wide:
        labels.append("1칸 크게")
    for lab in labels:
        adv, hh = key_btn(u, cx, y, lab)
        cx += adv
        h = hh
    return h


def panel(u, x, y, w, h, path, rows, cursor, active, marks=(), tag=None):
    u.rect(x, y, w, h, fill=C_BG, outline=YELLOW if active else DIM)
    rh = u.line_h(SP)
    head_h = rh + 2
    tag_s = tag if tag else "%d/%d" % (cursor, len(rows) - 1)
    u.text(x + 4, y + head_h / 2, u.fit(path, w - 18 - u.tw(tag_s, SP), SP),
           CYAN if active else DIM, SP, anchor="lm")
    u.text(x + w - 4, y + head_h / 2, tag_s, CYAN if active else DIM, SP, anchor="rm")
    u.hline(x + 4, y + head_h, x + w - 4, CYAN if active else DIM)

    cw = u.tw("0", SP)
    date_w = cw * 14.4
    size_w = cw * 6.4
    right = x + w - 4
    size_right = right - date_w - cw * 0.7
    name_x = x + 4 + cw * 1.7
    name_w = size_right - size_w - name_x - cw * 0.4

    body = y + head_h + 1
    n_fit = int((h - head_h - 4) / rh)
    for i in range(n_fit):
        idx = cursor - 0 if False else i
        if idx >= len(rows):
            break
        name, is_dir, size, date = rows[idx]
        y0 = body + i * rh
        if y0 + rh > y + h - 1:
            break
        cur = idx == cursor
        marked = name in marks
        if cur:
            u.rect(x + 1, y0, w - 2, rh, fill=CURSOR if active else DIM)
        mid = y0 + rh / 2
        u.text(x + 4, mid, "*" if marked else " ", YELLOW, SP, anchor="lm")
        color = BLACK if cur else (YELLOW if marked else (PALE if is_dir else WHITE))
        shown = name + "\\" if (is_dir and name != "..") else name
        u.text(name_x, mid, u.fit(shown, name_w, SP), color, SP, anchor="lm")
        sz = "<UP>" if name == ".." else ("<DIR>" if is_dir else size)
        u.text(size_right, mid, sz, BLACK if cur else (YELLOW if marked else WHITE), SP, anchor="rm")
        u.text(right, mid, date, BLACK if cur else (YELLOW if marked else PALE), SP, anchor="rm")


def status_bar(u, x, y, w, msg, info):
    h = u.line_h(11) + u.line_h(10) + 8
    u.rect(x, y, w, h, fill=C_BG, outline=CYAN)
    u.text(x + 5, y + h * 0.3, u.fit(msg, w - 10, 11), YELLOW, 11, anchor="lm")
    u.text(x + 5, y + h * 0.74, u.fit(info, w - 10, 10), PALE, 10, anchor="lm")
    return h


def device(img, x, y, w, h, radius=22):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=radius + 10, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=C_BG)


# ─────────────────────────────────────────────── 데이터

LEFT_PATH = "/storage/emulated/0"
LEFT_ROWS = [
    ("..", True, "", ""),
    ("Android", True, "", "26-11-30 08:12"),
    ("DCIM", True, "", "26-12-07 19:41"),
    ("Download", True, "", "26-12-08 00:12"),
    ("Documents", True, "", "26-12-05 09:03"),
    ("Movies", True, "", "26-11-28 21:20"),
    ("Music", True, "", "26-11-22 13:47"),
    ("Pictures", True, "", "26-12-06 17:05"),
    ("Podcasts", True, "", "26-10-02 10:00"),
    ("Ringtones", True, "", "26-09-14 07:33"),
    ("2027_업무계획", True, "", "26-12-07 22:58"),
    ("부대_군수", True, "", "26-12-06 11:16"),
    ("Alarms", True, "", "26-08-11 09:02"),
    ("Audiobooks", True, "", "26-07-04 15:31"),
    ("Notifications", True, "", "26-09-02 08:19"),
    ("Recordings", True, "", "26-11-19 21:04"),
    ("메모.txt", False, "18K", "26-12-07 23:40"),
    ("전기기사_일정.pdf", False, "412K", "26-12-03 06:21"),
    ("달력_2027.png", False, "1.1M", "26-12-01 07:02"),
    ("쌍둥이_입학서류.hwp", False, "96K", "26-11-26 16:41"),
    ("MDIR_설계메모.md", False, "6K", "26-12-08 00:16"),
]

RIGHT_PATH = "/storage/emulated/0/Download"
RIGHT_ROWS = [
    ("..", True, "", ""),
    ("공문_외주정비_입찰공고.pdf", False, "1.2M", "26-12-08 00:04"),
    ("사진_모음.zip", False, "38.4M", "26-12-07 18:55"),
    ("MDIR_v1.0.0.apk", False, "253K", "26-12-08 00:28"),
    ("보고서_최종.docx", False, "88K", "26-12-06 14:02"),
    ("카카오톡_받은파일", True, "", "26-12-07 12:31"),
    ("겨울_여행_계획.xlsx", False, "24K", "26-12-02 20:19"),
    ("받은_영수증_2026.pdf", False, "670K", "26-11-30 09:44"),
    ("voice_20261128.m4a", False, "3.1M", "26-11-28 07:12"),
    ("스크린샷_1207.png", False, "2.8M", "26-12-07 21:03"),
    ("니로_보증_민원.pdf", False, "1.9M", "26-11-22 18:44"),
    ("공무원_9급_일정.png", False, "740K", "26-11-22 09:31"),
    ("설치파일", True, "", "26-11-15 13:08"),
]

TEXT_LINES = [
    "MDIR III 스타일 2패널 파일 관리자 — 설계 메모",
    "==============================================",
    "",
    "1. 엔진 (순수 Rust, rust/mdir-core)",
    "   · 목록: .. 포함, 폴더 우선, 이름/크기/날짜/확장자 정렬",
    "   · 복사 F5 / 이동 F6: rename 후 cross-device(EXDEV) 폴백",
    "   · 삭제 F8: 재귀 삭제, 심볼릭 링크는 링크만 지움",
    "   · ZIP: CRC32 + DEFLATE 직접 구현 (외부 crate 0개)",
    "",
    "2. 조작 (MDIR 방식)",
    "   · 탭 한 번 = 커서 이동, 한 번 더 = 진입 / F3 보기",
    "   · Space = 선택 찍고 아래로, ▲▼ · PgUp/PgDn = 커서·페이지",
    "   · F5/F6 = 선택(없으면 커서) 항목을 반대편 패널로",
    "",
    "3. 화면",
    "   · 펼침(가로 600dp 이상): 좌 | 우",
    "   · 접음: 상 | 하 (1칸 크게 토글)",
    "   · #0000AA 바탕 / #00FFFF 경로 / #FFFF55 선택",
    "",
    "검증: cargo test 26개, JNI 통합 시험 32개 통과",
]

ZIP_LINES = [
    "ZIP 파일: 사진_모음.zip   38.4M",
    "위치: /storage/emulated/0/Download",
    "들어 있는 항목: 12개",
    "  사진_모음/",
    "  사진_모음/2026/IMG_0412.jpg   3.9M",
    "  사진_모음/2026/IMG_0413.jpg   4.2M",
    "  ... 6개 더",
    "어디에 풀까요?",
]


# ─────────────────────────────────────────────── 화면들

def draw_fold_open(img, x, y, w, h, s=1.0):
    u = Ui(img, s, x, y)
    p = 3
    cy = p
    cy += title_bar(u, p, cy, w - p * 2, True, "패널 A") + 3
    cy += quick_bar(u, p, cy, True) + 3
    keys_h = u.line_h(SP_KEY) + 4
    bottom = h - p - (u.line_h(11) + u.line_h(10) + 8) - keys_h * 2 - 12
    ph = bottom - cy
    gap = 4
    pw = (w - p * 2 - gap) / 2
    panel(u, p, cy, pw, ph, LEFT_PATH, LEFT_ROWS, 2, True)
    panel(u, p + pw + gap, cy, pw, ph, RIGHT_PATH, RIGHT_ROWS, 2, False,
          marks=("공문_외주정비_입찰공고.pdf", "사진_모음.zip"))
    ky = cy + ph + 3
    cx = p
    for lab in ["▲", "▼", "PgUp", "PgDn", "Space 선택", "Enter", ".. 상위", "Tab 전환"]:
        adv, _ = key_btn(u, cx, ky, lab)
        cx += adv
    fy = ky + keys_h + 4
    cx = p
    for lab in ["Tab 전환", "전체선택", "F2 이름", "F3 보기", "F5 복사", "F6 이동",
                "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "정렬"]:
        adv, _ = key_btn(u, cx, fy, lab)
        cx += adv
    status_bar(u, p, fy + keys_h + 4, w - p * 2,
               "선택 2개 — F5 복사 / F6 이동",
               "A 15(선택0)  B 10(선택2)  |  이름▲  |  여유 78.4G")


def draw_fold_closed(img, x, y, w, h, s=1.0, big=False):
    u = Ui(img, s, x, y)
    p = 3
    cy = p
    cy += title_bar(u, p, cy, w - p * 2, False, "패널 B") + 3
    cy += quick_bar(u, p, cy, False) + 3
    keys_h = u.line_h(SP_KEY) + 4
    bottom = h - p - (u.line_h(11) + u.line_h(10) + 8) - keys_h * 2 - 12
    area = bottom - cy
    if big:
        h1, h2 = area * 0.34, area * 0.66 - 3
    else:
        h1 = h2 = (area - 3) / 2
    panel(u, p, cy, w - p * 2, h1, LEFT_PATH, LEFT_ROWS, 2, False)
    y2 = cy + h1 + 3
    panel(u, p, y2, w - p * 2, h2, RIGHT_PATH, RIGHT_ROWS, 3, True, marks=("사진_모음.zip",))
    ky = y2 + h2 + 3
    cx = p
    for lab in ["▲", "▼", "PgUp", "PgDn", "Space 선택", "Enter"]:
        adv, _ = key_btn(u, cx, ky, lab)
        cx += adv
    fy = ky + keys_h + 4
    cx = p
    for lab in ["F2 이름", "F3 보기", "F5 복사", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기"]:
        if cx + u.tw(lab, SP_KEY) + 12 > w - p:
            u.text(w - p - 2, fy + keys_h / 2, "»", YELLOW, SP_KEY, anchor="rm")
            break
        adv, _ = key_btn(u, cx, fy, lab)
        cx += adv
    status_bar(u, p, fy + keys_h + 4, w - p * 2,
               "Space=선택, Enter=진입, 커서 줄 재탭=열기",
               "A 15  B 10(선택1)  |  이름▲  |  여유 78.4G")


def draw_viewer(img, x, y, w, h, s=1.0):
    u = Ui(img, s, x, y)
    p = 4
    hb = u.line_h(11) + 8
    u.rect(p, p, w - p * 2, hb, fill=C_BG, outline=CYAN)
    u.text(p + 5, p + hb / 2,
           u.fit("/storage/emulated/0/2027_업무계획/설계메모.txt   2.1K", w - p * 2 - 10, 11),
           CYAN, 11, anchor="lm")
    keys_h = u.line_h(SP_KEY) + 4
    body_y = p + hb + 4
    body_h = h - body_y - keys_h - p - 4
    lh = u.line_h(SP)
    rows = int(body_h / lh)
    maxw = w - p * 2 - 10
    shown = []
    for i, line in enumerate(TEXT_LINES):
        chunk = ""
        first = True
        for ch in line:
            if u.tw(chunk + ch, 11.5) <= maxw:
                chunk += ch
            else:
                shown.append(("%5d " % (i + 1) if first else "      ", chunk))
                first = False
                chunk = ch
        shown.append(("%5d " % (i + 1) if first else "      ", chunk))
    for i, (num, line) in enumerate(shown[:rows]):
        y0 = body_y + i * lh + lh / 2
        u.text(p + 2, y0, num, PALE, 11.5, anchor="lm")
        u.text(p + 2 + u.tw("00000 ", 11.5), y0, line, WHITE, 11.5, anchor="lm")
    by = h - keys_h - p
    cx = p
    for lab in ["▲ 위", "▼ 아래", "맨 위", "맨 끝", "닫기 (F3)"]:
        adv, _ = key_btn(u, cx, by, lab)
        cx += adv


def draw_dialog(img, x, y, w, h, s, title, lines, buttons):
    draw_fold_closed(img, x, y, w, h, s)
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 40, 160))
    u = Ui(img, s, x, y)
    sp = 12.5
    lh = u.line_h(sp)
    box_w = min(w - 24, 360)
    tb = u.line_h(12.5) + 6
    btn_h = u.line_h(SP_KEY) + 4
    rows_of_btn = (len(buttons) + 2) // 3
    box_h = tb + 8 + len(lines) * lh + 6 + rows_of_btn * (btn_h + 5) + 4
    bx = (w - box_w) / 2
    by = max(8, (h - box_h) / 2)
    u.rect(bx, by, box_w, box_h, fill=C_BG, outline=CYAN)
    u.rect(bx + 1, by + 1, box_w - 2, tb, fill=CURSOR)
    u.text(bx + 6, by + 1 + tb / 2, title, BLACK, 12.5, anchor="lm")
    ly = by + tb + 8
    for line in lines:
        u.text(bx + 8, ly + lh / 2, u.fit(line, box_w - 16, sp), WHITE, sp, anchor="lm")
        ly += lh
    ly += 4
    for start in range(0, len(buttons), 3):
        row = buttons[start:start + 3]
        bw = (box_w - 16 - 4 * (len(row) - 1)) / len(row)
        for i, lab in enumerate(row):
            bxx = bx + 8 + i * (bw + 4)
            u.rect(bxx, ly, bw, btn_h, fill=C_BG, outline=YELLOW)
            u.text(bxx + bw / 2, ly + btn_h / 2, lab, YELLOW, SP_KEY, anchor="mm")
        ly += btn_h + 5


def caption(img, x, y, text, size=24):
    ImageDraw.Draw(img).text((x, y), text, font=font(SANS, size), fill=(20, 20, 26))


def render(s=1.0):
    """미리보기 한 장을 그려 돌려준다. s = 픽셀/dp 배율."""
    W_FOLD, H_FOLD = int(380 * s), int(700 * s)
    W_OPEN, H_OPEN = int(760 * s), int(540 * s)
    W = 40 + W_OPEN + 70 + W_FOLD + 40
    H = 120 + H_FOLD + 110 + H_FOLD + 110
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((40, 22), "MDIR v1.0.0 — 화면 미리보기", font=font(SANS, 40), fill=(16, 16, 22))
    d.text((40, 74),
           "정통 도스 MDIR III 스타일 2패널 파일 관리자 · com.hsh.mdir · arm64-v8a · APK 253KB",
           font=font(SANS, 20), fill=(72, 72, 84))

    # ① 펼친 화면 (좌 | 우)
    ox, oy = 40, 120
    device(img, ox, oy, W_OPEN, H_OPEN)
    draw_fold_open(img, ox, oy, W_OPEN, H_OPEN, s)
    caption(img, ox, oy + H_OPEN + 60, "① 펼친 화면 — 좌 | 우 2패널")

    # ② 접은 화면 (상 | 하)
    ox2 = 40 + W_OPEN + 70
    device(img, ox2, oy, W_FOLD, H_FOLD)
    draw_fold_closed(img, ox2, oy, W_FOLD, H_FOLD, s)
    caption(img, ox2, oy + H_FOLD + 66, "② 접은 화면 — 상 | 하 2패널")

    # ③ 1칸 크게
    y3 = oy + H_FOLD + 70
    device(img, 40, y3, W_FOLD, H_FOLD)
    draw_fold_closed(img, 40, y3, W_FOLD, H_FOLD, s, big=True)
    caption(img, 40, y3 + H_FOLD + 66, "③ [1칸 크게]")

    # ④ F5 복사 확인창
    x4 = 40 + W_FOLD + 25
    device(img, x4, y3, W_FOLD, H_FOLD)
    draw_dialog(img, x4, y3, W_FOLD, H_FOLD, s, "F5 복사 — MDIR 방식", [
        "출발: /storage/emulated/0/Download",
        "   → 공문_외주정비_입찰공고.pdf,",
        "     사진_모음.zip (2개, 선택)",
        "도착: /storage/emulated/0/DCIM",
        "   (반대편 패널)",
        "같은 이름이 있으면 덮어씁니다.",
    ], ["복사 실행", "취소"])
    caption(img, x4, y3 + H_FOLD + 66, "④ F5 복사 — 출발 → 반대편 패널")

    # ⑤ F3 보기
    x5 = 40 + (W_FOLD + 25) * 2
    device(img, x5, y3, W_FOLD, H_FOLD)
    draw_viewer(img, x5, y3, W_FOLD, H_FOLD, s)
    caption(img, x5, y3 + H_FOLD + 66, "⑤ F3 보기 — 줄 번호 라인뷰")

    return img


def main():
    img = render(1.0)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.0-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
