#!/usr/bin/env python3
"""MDIR v1.0.32 시안(목업) — 제목줄 오른쪽 `[업데이트]` 자리와 업데이트 창.

위 : 접힌 폴드 374dp · S25 411dp 의 **새 제목줄**
     `MDIR v1.0.32  1칸 크게 (상·하)            [업데이트] 패널 A`
아래: `[업데이트]` 를 눌렀을 때 뜨는 두 창 (최신 버전 / 새 버전 → [설치] [취소])

app/src 의 색·치수·글자를 그대로 옮겨 그린 목업이다(실기기 캡처 아님).
글자 폭은 실제 폰트 메트릭으로 재서, 374dp 폭에서 줄바꿈 없이 들어가는지 함께 보여 준다.
"""
import os

from PIL import Image

import preview

preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"

from preview import BLUE, Ui  # noqa: E402

VER = "v1.0.32"
S = 3                       # 1dp = 3px (읽기 좋게)
PAD_X, PAD_Y = 5, 2         # buildTitleBar 의 row 여백
SP_TITLE, SP_SUB, SP_KEY, SP_BADGE = 13.5, 10.5, 10.5, 12.0
KEY_PAD_X, KEY_PAD_Y, KEY_RMARGIN = 5, 1, 5


def title_row(u, th, x, y, w, sub, draw=True):
    """buildTitleBar() 를 그대로 옮긴 한 줄. (총 폭, 각 조각 폭) 을 돌려준다."""
    title = "MDIR " + VER
    key = "[업데이트]"
    badge = "패널 A"

    wt = u.tw(title, SP_TITLE)
    ws = u.tw(sub, SP_SUB)
    wk = u.tw(key, SP_KEY) + KEY_PAD_X * 2
    wb = u.tw(badge, SP_BADGE)
    used = PAD_X + wt + 4 + ws + 0 + wk + KEY_RMARGIN + wb + PAD_X

    if not draw:
        return used, dict(title=wt, sub=ws, key=wk, badge=wb)

    # 테두리 (Dos.box CYAN 1dp, 바탕 BG)
    u.rect(x, y, w, 2 + max(u.line_h(SP_TITLE), u.line_h(SP_BADGE)) + 2 + 4,
           fill=th["bg"], outline=th["cyan"])
    cx = x + PAD_X
    cy = y + PAD_Y
    u.text(cx, cy, title, th["cyan"], SP_TITLE)
    cx += wt + 4
    # 가운데 설명 — 자리가 모자라면 여기만 `…` 로 줄어든다
    room = w - PAD_X * 2 - wt - 4 - wk - KEY_RMARGIN - wb
    u.text(cx, cy + 1, u.fit(sub, max(0, room), SP_SUB), th["pale"], SP_SUB)
    # [업데이트] — 오른쪽 끝에서 badge 폭 + 여백만큼 왼쪽
    kx = x + w - PAD_X - wb - KEY_RMARGIN - wk
    kh = u.line_h(SP_KEY) + KEY_PAD_Y * 2
    ky = cy + (u.line_h(SP_TITLE) - kh) / 2.0
    u.rect(kx, ky, wk, kh, fill=th["bg"], outline=th["yellow"])
    u.text(kx + wk / 2, ky + kh / 2 - 1, key, th["yellow"], SP_KEY, anchor="mm")
    u.text(x + w - PAD_X - wb, cy, badge, th["yellow"], SP_BADGE)
    return used, dict(title=wt, sub=ws, key=wk, badge=wb)


def dialog(u, th, x, y, w, title, lines, buttons, active=0):
    """DosDialog 와 같은 모양 — 청록 제목 줄, 흰 본문, 노란 단추."""
    pad = 8
    lh = u.line_h(12)
    h = pad + u.line_h(12.5) + 6 + lh * len(lines) + 4 + 26 + pad
    u.rect(x, y, w, h, fill=th["bg"], outline=th["cyan"])
    u.rect(x + pad, y + pad, w - pad * 2, u.line_h(12.5), fill=th["cursor"])
    u.text(x + pad + 4, y + pad, " " + title, th["black"], 12.5)
    ly = y + pad + u.line_h(12.5) + 6
    for line in lines:
        u.text(x + pad, ly, line, th["white"], 12)
        ly += lh
    # 단추 — 오른쪽 정렬
    bw = [max(48, u.tw(b, 12.5) + 18) for b in buttons]
    bx = x + w - pad - sum(bw) - 4 * (len(buttons) - 1)
    by = y + h - pad - 24
    for i, b in enumerate(buttons):
        on = i == active
        u.rect(bx, by, bw[i], 24, fill=th["yellow"] if on else th["bg"],
               outline=th["yellow"])
        u.text(bx + bw[i] / 2, by + 12 - 1, b, th["black"] if on else th["yellow"],
               12.5, anchor="mm")
        bx += bw[i] + 4
    return h


def main():
    th = BLUE
    W = 430                 # 그림 폭 (dp)
    H = 520
    img = Image.new("RGB", (W * S, H * S), (243, 243, 245))
    u = Ui(img, s=S)

    # ── 1) 접힌 폴드 374dp
    y = 10
    u.text(8, y, "접힌 폴드 374dp — 새 제목줄", (60, 60, 60), 10)
    y += 16
    used, parts = title_row(u, th, 8, y, 374, "  1칸 크게 (상·하)")
    u.text(8, y + 26, "쓰는 폭 %.1f / 374dp  (제목 %.1f · 설명 %.1f · 단추 %.1f · 배지 %.1f)"
           % (used, parts["title"], parts["sub"], parts["key"], parts["badge"]),
           (90, 90, 90), 8.5)

    # ── 2) S25 411dp
    y += 48
    u.text(8, y, "S25 · 펼친 폭 411dp", (60, 60, 60), 10)
    y += 16
    used2, _ = title_row(u, th, 8, y, 411, "  2-PANEL (좌·우)")
    u.text(8, y + 26, "쓰는 폭 %.1f / 411dp — 남는 자리는 설명 뒤 빈칸" % used2, (90, 90, 90), 8.5)

    # ── 3) 창 두 개
    y += 48
    u.text(8, y, "[업데이트] 를 눌렀을 때 (374dp 폭 기준)", (60, 60, 60), 10)
    y += 16
    h1 = dialog(u, th, 18, y, 338, "업데이트 확인",
                ["지금 버전: v1.0.32", "GitHub 최신 버전: v1.0.32", "새 버전이 없습니다."],
                ["확인"])
    y2 = y + h1 + 12
    dialog(u, th, 18, y2, 338, "업데이트 — v1.0.33",
           ["지금 버전: v1.0.32",
            "새 버전: v1.0.33 — MDIR v1.0.33",
            "",
            "· 사진 보기 [다음 폴더] 단추",
            "· 목록 [정렬] 창에 최근 쓴 순서",
            "· ZIP 풀 때 진행률 표시",
            "",
            "지금 내려받아 설치기를 열까요?"],
           ["설치", "취소"], active=0)

    out = os.path.join(os.path.dirname(__file__), "..", "..", "..", "downloads", "mdir-1.0.32-preview.png")
    out = os.path.abspath(out)
    img.crop((0, 0, W * S, H * S)).save(out)
    print("saved", out)
    print("374dp 사용 폭 %.1f (여유 %.1f), 411dp 사용 폭 %.1f"
          % (used, 374 - used, used2))


if __name__ == "__main__":
    main()
