#!/usr/bin/env python3
"""MDIR v1.0.19 시안 — 도킹 키보드 9칸 한 화면 맞춤과 [순서 변경] 창.

app/src 의 실제 계산을 그대로 옮긴 목업이다 (실기기 캡처 아님).

  · KeyLayout.fit(가용 폭, 간격 3dp, dp 배율, 글자 폭[]) → 칸 폭·글자 크기
    기본 11sp·9dp·38dp → 하한 8.8sp·4dp·26dp, 이분 탐색으로 딱 들어가는 지점.
  · KeyDock 은 그 값으로 칸을 그린다 (간격 3dp, 키 높이 38dp).
  · [순서 변경] 창은 BarOrderDialog 모양 — 이름 + [▲][▼], 아래 [기본 순서로] [닫기].
"""
import os
import math

from PIL import Image, ImageDraw

import preview

# 이 환경의 글꼴은 .ttf 다 (preview.py 는 .otf 경로를 쓴다).
preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, PAGE, Ui, cap, font, SANS  # noqa: E402

VER = "v1.0.19"
GAP = 3.0
KEY_H = 38.0

FONT = 11.0
FONT_MIN = 8.8
PAD = 9.0
PAD_MIN = 4.0
COL = 38.0
COL_MIN = 26.0

LABELS = [
    ["PgUp", "음성 명령", "F2 이름", "F3 보기", "F5 복사", "Space", "Tab", "\u25B2", "ZIP"],
    ["PgDn", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "Enter", "\u25C0", "\u25BC", "\u25B6"],
]


# ─────────────────────────────────────────── KeyLayout.fit 과 같은 계산

def base_text_w(u):
    """KeyLayoutTest 와 같은 근사 — 11sp 에서 ASCII 0.5em · 한글 1em (dp).
    (실기기의 DroidSansMono+CJK 대체 글꼴과 폭이 비슷해, 앱이 내는 값과 같은 자리에 떨어진다.)"""
    out = []
    for c in range(9):
        w = 0.0
        for r in range(2):
            t = 0.0
            for ch in LABELS[r][c]:
                t += 0.5 * FONT if ord(ch) < 0x80 else FONT
            w = max(w, t)
        out.append(w)
    return out


def col_w(s, base):
    f = FONT - (FONT - FONT_MIN) * s
    pad = PAD - (PAD - PAD_MIN) * s
    col = COL - (COL - COL_MIN) * s
    return [max(col, b * f / FONT + pad) for b in base]


def fit(avail, base, gap=GAP):
    room = avail - gap * (len(base) + 1)
    s0 = sum(col_w(0.0, base))
    if room >= s0 and s0 > 0:
        k = room / s0
        w = [x * k for x in col_w(0.0, base)]
        return w, FONT, PAD, COL, 0.0, False
    if sum(col_w(1.0, base)) > room or room <= 0:
        return col_w(1.0, base), FONT_MIN, PAD_MIN, COL_MIN, 1.0, True
    lo, hi = 0.0, 1.0
    for _ in range(40):
        mid = (lo + hi) / 2
        if sum(col_w(mid, base)) <= room:
            hi = mid
        else:
            lo = mid
    s = hi
    w = col_w(s, base)
    k = room / sum(w) if sum(w) > 0 else 1.0
    f = math.floor((FONT - (FONT - FONT_MIN) * s) * 10) / 10.0
    return [x * k for x in w], f, PAD - (PAD - PAD_MIN) * s, COL - (COL - COL_MIN) * s, s, False


def dock(u, width, cols, sp, gap=GAP):
    """KeyDock.onDraw 와 같은 자리에 키캡을 그린다. 폭을 넘는 부분은 잘린다."""
    x0 = gap
    xs = []
    for w in cols:
        xs.append(x0)
        x0 += w + gap
    for r in range(2):
        y = gap + r * (KEY_H + gap)
        for c, w in enumerate(cols):
            cap(u, xs[c], y, w, KEY_H, LABELS[r][c], sp=sp)


# ─────────────────────────────────────────── [순서 변경] 창

ORDER = ["내장", "외장", "다운로드", "사진", "문서", "최근 파일", "연결", "파일 정보",
         "사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더",
         "1칸", "상·하", "좌·우", "테마", "키보드", "노트북", "버튼 설정", "순서 변경",
         "자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"]
MORE_ITEMS = set(ORDER[8:24])
DIALOG_W = 372


def order_dialog(u, th, w, h, moved):
    pad = 8
    u.rect(0, 0, w, h, fill=th["bg"], outline=th["cyan"])
    y = pad
    t = " [" + "순서 변경" + "] — 툴바 단추 차례 바꾸기"
    tw = u.tw(t, 12.5) + 8
    u.rect(pad, y, min(tw, w - pad * 2), u.line_h(12.5) + 6, fill=th["cursor"])
    u.text(pad + 4, y + (u.line_h(12.5) + 6) / 2, t, th["black"], 12.5, anchor="lm")
    y += u.line_h(12.5) + 12

    hint = "[▲]·[▼] 로 한 칸씩 옮깁니다. 바꾸면 바로 저장됩니다."
    u.text(pad, y, hint, th["pale"], 10.5)
    y += u.line_h(10.5) + 6

    footer_h = 44
    row_h = 30
    shown = int((h - y - footer_h) / row_h)
    for i in range(shown):
        name = ORDER[i]
        ry = y + i * row_h
        if i == moved:
            u.rect(pad, ry, w - pad * 2 - 2, row_h, fill=(0, 0, 0) if False else th["cursor"])
            color = th["black"]
        else:
            color = th["white"] if i % 2 == 0 else th["pale"]
        label = name + ("  \u2228" if name in MORE_ITEMS else "")
        u.text(pad + 3, ry + row_h / 2, label, color, 12, anchor="lm")
        for k, glyph in enumerate(("\u25B2", "\u25BC")):
            bx = w - pad - 82 + k * 41
            on = (k == 0 and i > 0) or (k == 1 and i < len(ORDER) - 1)
            u.rect(bx, ry + 2, 38, row_h - 4, fill=th["bg"], outline=th["yellow"])
            u.text(bx + 19, ry + row_h / 2 - 0.5, glyph, th["yellow"] if on else th["dim"], 11.5, anchor="mm")

    fy = h - footer_h + 4
    for i, lab in enumerate(("기본 순서로", "닫기")):
        bx = pad + i * ((w - pad * 2) / 2)
        bw = (w - pad * 2) / 2 - 4
        u.rect(bx, fy, bw, 34, fill=th["bg"], outline=th["yellow"])
        col = th["dim"] if (i == 0 and moved < 0) else th["yellow"]
        u.text(bx + bw / 2, fy + 17, lab, col, 13.5, anchor="mm")


# ─────────────────────────────────────────── 화면 붙이기

def cap2(d, x, y, s, line1, line2, color):
    """패널 아래 두 줄 설명 — 오른쪽 패널과 겹치지 않게 폭 안에서 줄을 나눈다."""
    d.text((x, y), line1, font=font(SANS, int(14 * s)), fill=color)
    d.text((x, y + int(20 * s)), line2, font=font(SANS, int(14 * s)), fill=color)


def panel(img, d, ox, oy, w, h, s, th=BLUE):
    u = Ui(img, s, ox, oy)
    u.rect(0, 0, w, h, fill=th["bg"], outline=th["cyan"])
    return u


def render(s=1.4):
    aw, ah = int(411 * s), int(112 * s)        # 411dp 화면 폭 · 키보드 두 줄
    cw, ch = int(380 * s), int(112 * s)
    dw, dh = int(DIALOG_W * s), int(400 * s)
    gap = int(26 * s)
    rowgap = int(62 * s)                        # 패널 아래 두 줄 설명 자리
    mx = int(26 * s)
    top = int(150 * s)

    W = mx * 2 + aw * 2 + gap
    H = top + ah + rowgap + max(ch, dh) + int(96 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)

    d.text((mx, int(14 * s)),
           "MDIR " + VER + " — 도킹 키보드 아홉 칸 한 화면 · 툴바 [순서 변경]",
           font=font(SANS, int(30 * s)), fill=(16, 16, 22))
    d.text((mx, int(60 * s)),
           "① 예전 411dp — 11sp·9dp·38dp 로는 432dp, [ZIP]·[▶] 잘림",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))
    d.text((mx, int(86 * s)),
           "②③ 새 계산 — 411dp 10.5sp · 380dp 10.0sp, 아홉 칸 한 화면  ·  ④ [순서 변경] 창",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    # ① 예전 — 기본 값 그대로 (넘치는 부분은 잘린다)
    sc = Image.new("RGB", (aw, ah), BLUE["bg"])
    u = Ui(sc, s, 0, 0)
    base = base_text_w(u)
    bw = [max(COL, b + PAD) for b in base]
    dock(u, 411, bw, FONT)
    img.paste(sc, (mx, top))
    u2 = Ui(img, s, mx, top)
    u2.d.rectangle([mx + aw - 2, top, mx + aw, top + ah], fill=(255, 80, 80))
    cap2(d, mx, top + ah + int(10 * s), s,
         "① v1.0.18 — 411dp · 글자 11sp·여백 9dp·칸 38dp",
         "     모두 %.0fdp → 411dp 를 넘어 오른쪽이 잘림" % (sum(bw) + GAP * 10), (190, 40, 40))

    # ② 411dp 맞춤
    sc = Image.new("RGB", (aw, ah), BLUE["bg"])
    u = Ui(sc, s, 0, 0)
    cols, sp, pad, col, shrink, scroll = fit(411, base)
    dock(u, 411, cols, sp)
    img.paste(sc, (mx + aw + gap, top))
    cap2(d, mx + aw + gap, top + ah + int(10 * s), s,
         "② v1.0.19 — 411dp · 글자 %.1fsp·여백 %.1fdp·칸 %.1fdp" % (sp, pad, col),
         "     아홉 칸 모두 한 화면에 들어감", (20, 110, 40))

    # ③ 380dp 맞춤
    ry = top + ah + rowgap
    sc = Image.new("RGB", (cw, ch), BLUE["bg"])
    u = Ui(sc, s, 0, 0)
    cols3, sp3, pad3, col3, _, _ = fit(380, base)
    dock(u, 380, cols3, sp3)
    img.paste(sc, (mx, ry))
    cap2(d, mx, ry + ch + int(10 * s), s,
         "③ v1.0.19 — 380dp · 글자 %.1fsp·여백 %.1fdp" % (sp3, pad3),
         "     좁은 폰도 한 화면", (20, 110, 40))

    # ④ [순서 변경] 창
    sc = Image.new("RGB", (dw, dh), (16, 16, 22))
    u = Ui(sc, s, 0, 0)
    order_dialog(u, BLUE, DIALOG_W, 400, moved=0)
    img.paste(sc, (mx + aw + gap, ry))
    cap2(d, mx + aw + gap, ry + dh + int(10 * s), s,
         "④ v1.0.19 — [순서 변경] 창 (현재 차례대로 나열)",
         "     [▲][▼] 로 한 칸씩 · 바꾸면 바로 저장 · [기본 순서로]·[닫기]", (20, 20, 26))

    d.text((mx, H - int(26 * s)),
           "app/src 의 실제 계산(KeyLayout.fit · KeyDock.onDraw · BarOrderDialog)을 옮긴 목업입니다 (실기기 캡처 아님).",
           font=font(SANS, int(13 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.4)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..",
                                       "downloads", "mdir-1.0.19-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
