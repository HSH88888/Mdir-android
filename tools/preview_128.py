#!/usr/bin/env python3
"""MDIR v1.0.28 시안 — [파일 정보] 인라인 영상의 반투명 스피커 단추 + 경계선 손잡이 눈금 13줄.

접은 폴드8(374dp) 폭에 바로 그린다. 단추 크기·자리는 `SpeakerGeom`(sizeDp·rect·PAD_DP),
눈금 수·간격·길이는 `SplitGeom`(TICKS·TICK_GAP_DP·tickHalfDp) 의 값을 그대로 계산해 그린다.
아이콘 모양은 `SpeakerButton.onDraw` 의 비율(스피커 몸통 + 원뿔, 켜짐이면 파형 두 줄, 무음이면 ✕)을
같은 좌표로 옮겼다. app/src 의 색·치수를 그대로 옮겨 그린 목업이다 (실기기 캡처 아님).
"""
import os

from PIL import Image, ImageDraw

import preview

preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, SANS

VER = "v1.0.28"
S = 3                                   # 1dp = 3px (아이콘을 눈으로 보려고 크게)

# ── SplitGeom 과 같은 값
HANDLE_DP = 10
TICKS = 13
TICK_GAP_DP = 4.0
TICK_HALF_DP = 10.0

# ── SpeakerGeom 과 같은 값
TOUCH_DP, MIN_DP, PAD_DP = 44.0, 36.0, 4.0


def size_dp(bw, bh):
    box = min(bw, bh)
    if box <= 0:
        return 0.0
    return max(MIN_DP, min(TOUCH_DP, box * 0.45))


def rect_dp(bl, bt, br, bb, size, pad, host_w, host_h):
    left = br - pad - size
    top = bb - pad - size
    left = max(left, bl)
    top = max(top, bt)
    if host_w > 0:
        left = min(left, host_w - size)
    if host_h > 0:
        top = min(top, host_h - size)
    return max(left, 0.0), max(top, 0.0)


class Canvas:
    def __init__(self, w_dp, h_dp, theme):
        self.s = S
        self.img = Image.new("RGB", (int(w_dp * S), int(h_dp * S)), theme["bg"])
        self.over = Image.new("RGBA", self.img.size, (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)
        self.o = ImageDraw.Draw(self.over)
        self.th = theme

    def p(self, v):
        return int(round(v * self.s))

    def rect(self, x, y, w, h, fill=None, outline=None, width=1.0):
        box = [self.p(x), self.p(y), self.p(x + w), self.p(y + h)]
        if fill is not None:
            self.d.rectangle(box, fill=fill)
        if outline is not None:
            self.d.rectangle(box, outline=outline, width=max(1, self.p(width)))

    def text(self, x, y, s, color, size_dp_=10.5, anchor="la"):
        from PIL import ImageFont
        f = ImageFont.truetype(SANS, max(6, self.p(size_dp_)))
        self.d.text((self.p(x), self.p(y)), s, font=f, fill=color, anchor=anchor)

    def circle_alpha(self, cx, cy, r, rgb, alpha, outline=None, width=1.0):
        box = [self.p(cx - r), self.p(cy - r), self.p(cx + r), self.p(cy + r)]
        self.o.ellipse(box, fill=rgb + (alpha,))
        if outline is not None:
            self.o.ellipse(box, outline=outline + (255,), width=max(1, self.p(width)))

    def speaker(self, cx, cy, s_dp, muted, pressed=False):
        """SpeakerButton.onDraw 와 같은 비율 — s_dp 는 단추 한 변."""
        th = self.th
        self.circle_alpha(cx, cy, s_dp / 2, (0, 0, 0), 224 if pressed else 150)
        edge = max(1.0, s_dp * 0.03)
        self.circle_alpha(cx, cy, s_dp / 2 - edge / 2, (0, 0, 0), 0,
                          outline=th["pale"] if muted else th["yellow"], width=edge)
        k = s_dp * 0.56
        x0, y0 = cx - k / 2, cy - k / 2
        ink = th["pale"] if muted else th["yellow"]
        cone = [(x0 + k * 0.04, y0 + k * 0.36), (x0 + k * 0.22, y0 + k * 0.36),
                (x0 + k * 0.46, y0 + k * 0.12), (x0 + k * 0.46, y0 + k * 0.88),
                (x0 + k * 0.22, y0 + k * 0.64), (x0 + k * 0.04, y0 + k * 0.64)]
        self.d.polygon([(self.p(a), self.p(b)) for a, b in cone], fill=ink)
        w = max(1.5, s_dp * 0.055)
        mx, my = x0 + k * 0.52, y0 + k * 0.5
        if muted:
            for a, b, c, e in ((0.64, 0.38, 0.86, 0.62), (0.86, 0.38, 0.64, 0.62)):
                self.d.line([(self.p(x0 + k * a), self.p(y0 + k * b)),
                             (self.p(x0 + k * c), self.p(y0 + k * e))],
                            fill=th["yellow"], width=max(2, self.p(w)))
        else:
            for r in (k * 0.13, k * 0.26):
                self.d.arc([self.p(mx - r), self.p(my - r), self.p(mx + r), self.p(my + r)],
                           -55, 55, fill=th["yellow"], width=max(2, self.p(w)))

    def handle(self, x, y, h, dragging=False):
        """SplitHandle.onDraw — 1dp 시안 선 + 노란 눈금 13줄."""
        th = self.th
        self.rect(x, y, HANDLE_DP, h, fill=th["bg"])
        cx = x + HANDLE_DP / 2
        self.d.line([(self.p(cx), self.p(y)), (self.p(cx), self.p(y + h))],
                    fill=th["yellow"] if dragging else th["cyan"], width=self.p(2 if dragging else 1))
        tick = TICK_HALF_DP if not dragging else 14.0
        th_ = 0.75
        cy = y + h / 2
        for i in range(TICKS):
            yy = cy + (i - (TICKS - 1) / 2) * TICK_GAP_DP
            self.d.rectangle([self.p(cx - tick), self.p(yy - th_),
                              self.p(cx + tick), self.p(yy + th_)],
                             fill=th["yellow"] if dragging else th["pale"])

    def save(self, path):
        self.img = Image.alpha_composite(self.img.convert("RGBA"), self.over).convert("RGB")
        self.img.save(path)
        print(path, self.img.size)


def main(out_dir):
    th = BLUE
    W, H = 374, 460
    c = Canvas(W, H, th)
    list_w = 196.0
    info_x = list_w + HANDLE_DP
    info_w = W - info_x

    # 왼쪽 목록
    files = ["..", "Movies", "Download", "DCIM", "Music", "Documents",
             "20261214_영상.mp4", "회칙(2027).hwp", "Mdir-v1.0.28.apk"]
    c.text(6, 6, "A  C:\\Movies\\KakaoTalk", th["cyan"], 10.5)
    c.rect(4, 20, list_w - 8, H - 26, outline=th["yellow"])
    for i, name in enumerate(files):
        y = 24 + i * 22
        if i == 6:
            c.rect(5, y - 2, list_w - 10, 20, fill=th["cursor"], outline=th["white"])
            c.text(9, y, name, th["white"], 11)
        else:
            c.text(9, y, name, th["pale"] if i < 6 else th["cyan"], 11)

    # 경계선 손잡이 — 눈금 13줄 (가운데에 세로 48dp 줄무늬)
    c.handle(list_w, 20, H - 26)

    # 오른쪽 [파일 정보] — 영상 상자 + 스피커 단추
    c.text(info_x + 6, 6, "파일 정보", th["cyan"], 10.5)
    c.rect(info_x + 3, 20, info_w - 6, H - 26, outline=th["yellow"])
    bx, by, bw, bh = info_x + 6, 40, info_w - 12, 88.0
    c.rect(bx, by, bw, bh, fill=(4, 4, 24))
    # 목업 영상 — 형형색색 조명
    for i, col in enumerate([(190, 40, 190), (40, 120, 230), (230, 200, 40), (40, 200, 120)]):
        c.d.ellipse([c.p(bx + 8 + i * 12), c.p(by + 10 + (i % 2) * 22),
                     c.p(bx + 20 + i * 12), c.p(by + 24 + (i % 2) * 22)], fill=col)
    c.d.rectangle([c.p(bx + bw * 0.28), c.p(by + bh * 0.45),
                   c.p(bx + bw * 0.72), c.p(by + bh * 0.92)], fill=(18, 18, 40))
    c.text(bx + bw / 2, by + bh * 0.62, "재생 중 (무음)", (210, 210, 230), 9, anchor="mm")

    size = size_dp(bw, bh)
    sx, sy = rect_dp(bx, by, bx + bw, by + bh, size, PAD_DP, W, H)
    c.speaker(sx + size / 2, sy + size / 2, size, muted=True)
    c.text(bx + 2, by + bh + 6, "파일 크기 48.2 MB · 길이 1:23", th["pale"], 9)
    c.text(bx + 2, by + bh + 22, "해상도 1080×1920 · H.264", th["pale"], 9)
    c.text(info_x + 6, H - 26, "스피커 단추 %.0fdp · 오른쪽 아래 4dp" % size, th["cyan"], 9)

    # 아래쪽 — 단추 두 상태 확대 (5배)
    zy = 200
    c.text(6, zy, "스피커 단추 (5배 확대) — 무음 / 소리 켜짐", th["cyan"], 10.5)
    big = 44.0
    c.speaker(6 + big * 0.5, zy + 18 + big * 0.5, big * 1.6, muted=True)
    c.speaker(6 + big * 0.5 + big * 1.9, zy + 18 + big * 0.5, big * 1.6, muted=False)
    c.text(6, zy + 18 + big * 1.6 + 6, "탭하면 ✕ ↔ 파형 · 영상 탭은 재생/일시정지 그대로", th["pale"], 9)

    # 손잡이 눈금 확대 — 3줄(v1.0.27) vs 13줄(v1.0.28)
    hy = zy + 130
    c.text(6, hy, "경계선 손잡이 — v1.0.27(3줄) → v1.0.28(13줄)", th["cyan"], 10.5)
    c.rect(6, hy + 14, HANDLE_DP, 96, fill=th["bg"])
    cx = 6 + HANDLE_DP / 2
    c.d.line([(c.p(cx), c.p(hy + 14)), (c.p(cx), c.p(hy + 110))], fill=th["cyan"], width=c.p(1))
    cy = hy + 14 + 48
    for i in (-1, 0, 1):
        c.d.rectangle([c.p(cx - TICK_HALF_DP), c.p(cy + i * 3 - 0.75),
                       c.p(cx + TICK_HALF_DP), c.p(cy + i * 3 + 0.75)], fill=th["pale"])
    c.handle(70, hy + 14, 96)
    c.text(96, hy + 40, "13줄 · 간격 4dp · 세로 48dp", th["pale"], 9)
    c.text(96, hy + 58, "끄는 동안 노랗게 · 조금 길게", th["pale"], 9)

    c.save(os.path.join(out_dir, "mdir-1.0.28-preview.png"))


if __name__ == "__main__":
    main(os.path.dirname(os.path.abspath(__file__)))
