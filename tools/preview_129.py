#!/usr/bin/env python3
"""MDIR v1.0.29 시안 — [키보드] 4종 선택 · 박스 키보드 · 롱탭 메뉴.

왼쪽 화면: 새 툴바(1열 최근파일·최근폴더 … 파일정보, 보기 줄 아·- 아·+ 가·- 가·+)와
          [키보드] 를 눌렀을 때 바로 아래에 뜨는 [없음] [박스] [두 줄] [쿼티],
          그리고 오른쪽 아래 한손 [박스] 키보드(BoxLayout 그대로 4×3).
오른쪽 화면: 파일을 길게 눌렀을 때의 메뉴(열기 / 연결 프로그램 / 복사 / 잘라내기 / 붙여넣기 /
          이름 바꾸기 / 삭제 / 공유 / 선택 / 새 폴더 / 닫기)와 동영상 [종료] 단추.

app/src 의 색·치수·글자를 그대로 옮겨 그린 목업이다(실기기 캡처 아님).
"""
import os

from PIL import Image, ImageDraw

import preview

preview.MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"
preview.SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"

from preview import BLUE, BLACK, CAP, cap, Ui  # noqa: E402

VER = "v1.0.29"
W, H = 411, 700          # 접힌 폰 세로 (dp)
S = 2                     # 1dp = 2px

# ── BoxLayout.java 와 같은 값
BOX_KEY, BOX_GAP, BOX_PAD, BOX_FONT = 42.0, 3.0, 4.0, 11.0
BOX_TOKENS = [["음성", "▲", "상위.."], ["◀", "Enter", "▶"],
              ["보기", "▼", "복사"], ["이름", "선택", "삭제"]]

TOP = ["내장", "외장", "최근파일", "최근폴더", "다운로드", "사진", "문서", "연결", "파일정보"]
BOTTOM = ["자세히", "간단", "아이콘", "아·-", "아·+", "가·-", "가·+"]
MORE = ["1칸", "상·하", "좌·우", "테마", "키보드", "붙여넣기", "버튼 설정", "순서 변경"]


def bar_btn(u, th, x, y, label, sp=12.5, on=False):
    pad = 6
    w = max(34, u.tw(label, sp) + pad * 2)
    h = 34
    if on:
        u.rect(x, y, w, h, fill=th["yellow"])
        u.text(x + w / 2, y + h / 2, label, th["black"], sp, anchor="mm")
    else:
        u.rect(x, y, w, h, fill=th["bg"], outline=th["yellow"])
        u.text(x + w / 2, y + h / 2, label, th["yellow"], sp, anchor="mm")
    return w


def flow(u, th, labels, x0, y, maxw, gap=3, sp=12.5, on=None):
    """BarFlow — 폭을 넘으면 다음 줄로 (줄 높이 38dp)."""
    x, row = x0, 0
    for lab in labels:
        w = max(34, u.tw(lab, sp) + 12)
        if x > x0 and x + w > x0 + maxw:
            row += 1
            x = x0
        bar_btn(u, th, x, y + row * 38, lab, sp, on=(on is not None and lab in on))
        x += w + gap
    return y + (row + 1) * 38


def title(u, th, w, sub):
    h = 22
    u.rect(3, 3, w - 6, h, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + h / 2, "MDIR " + VER, th["cyan"], 13.5, anchor="lm")
    u.text(8 + u.tw("MDIR " + VER, 13.5) + 5, 3 + h / 2, sub, th["pale"], 10.5, anchor="lm")
    u.text(w - 8, 3 + h / 2, "패널 A", th["yellow"], 12, anchor="rm")
    return h


def list_rows(u, th, y, names, cur=0):
    for i, (nm, size, date) in enumerate(names):
        if i == cur:
            u.rect(3, y, W - 6, 20, fill=th["cursor"])
        fg = th["black"] if i == cur else th["cyan"]
        u.text(10, y + 10, u.fit(nm, W - 150, 12.5), fg, 12.5, anchor="lm")
        u.text(W - 148, y + 10, size, fg, 12.5, anchor="rm")
        u.text(W - 10, y + 10, date, fg, 11.5, anchor="rm")
        y += 20
    return y


def status(u, th, y, msg):
    u.rect(3, y, W - 6, 30, fill=th["bg"], outline=th["cyan"])
    u.text(8, y + 8, msg, th["yellow"], 11, anchor="lm")
    u.text(8, y + 22, "1칸 · 자세히 · 글자 13.5 · 키보드 박스 · 12개", th["pale"], 10, anchor="lm")


def box_keyboard(u, th, right, bottom):
    """BoxKeyboard — 오른쪽 아래 한손 4×3 베이지 기계식 키패드."""
    total_w = BOX_PAD * 2 + 3 * BOX_KEY + 2 * BOX_GAP
    total_h = BOX_PAD * 2 + 4 * BOX_KEY + 3 * BOX_GAP + 3
    x0 = right - total_w
    y0 = bottom - total_h
    for r, row in enumerate(BOX_TOKENS):
        for c, lab in enumerate(row):
            x = x0 + BOX_PAD + c * (BOX_KEY + BOX_GAP)
            y = y0 + BOX_PAD + r * (BOX_KEY + BOX_GAP)
            cap(u, x, y, BOX_KEY, BOX_KEY, lab, sp=BOX_FONT)
    return total_w, total_h


def screen_a(u):
    """툴바 + [키보드] 4칸 팝업 + 박스 키보드."""
    th = BLUE
    u.rect(0, 0, W, H, fill=th["bg"])
    y = title(u, th, W, "박스 키보드")
    top_y = y + 3
    y = flow(u, th, TOP, 3, top_y, W - 40)
    bar_btn(u, th, W - 38, top_y, "▼", 13.5)          # [∨] 는 첫 줄 오른쪽 끝
    y = flow(u, th, BOTTOM, 3, y + 3, W - 6, on={"아이콘"})

    # [∨] 안(접히는 부분) — 펼친 모습. [키보드] 자리를 기억해 팝업을 그 아래에 둔다.
    u.text(3, y + 6, "▽ 접히는 부분 (펼친 모습)", th["pale"], 10, anchor="lm")
    y += 16
    x = 3
    kb_x = 3
    for lab in MORE:
        w = max(34, u.tw(lab, 12.5) + 12)
        if lab == "키보드":
            kb_x = x
        bar_btn(u, th, x, y, lab, 12.5, on=(lab == "키보드"))
        x += w + 3
    more_y = y
    y = list_rows(u, th, y + 42, [("Download\\", "", "26-12-15 03:12"),
                                 ("Mdir.apk", "468.9K", "26-12-15 04:20"),
                                 ("report.txt", "1.2K", "26-12-14 22:10"),
                                 ("photo.jpg", "2.4M", "26-12-14 21:03"),
                                 ("..\\", "", "26-12-10 09:00")], cur=1)
    status(u, th, H - 34, "키보드 — 박스. 오른쪽 아래 한손 3×4")

    # [키보드] 4칸 팝업 — 단추 바로 아래
    labels = ["없음", "박스", "두 줄", "쿼티"]
    w = 4 * 52 + 3 * 3 + 6
    px = min(kb_x, W - 6 - w)
    py = more_y + 38
    u.rect(px, py, w, 45, fill=th["bg"], outline=th["yellow"], width=2)
    for i, lab in enumerate(labels):
        bx = px + 3 + i * (52 + 3)
        if lab == "박스":
            u.rect(bx, py + 4, 52, 37, fill=th["yellow"])
            u.text(bx + 26, py + 22, lab, th["black"], 12.5, anchor="mm")
        else:
            u.rect(bx, py + 4, 52, 37, fill=th["bg"], outline=th["yellow"])
            u.text(bx + 26, py + 22, lab, th["yellow"], 12.5, anchor="mm")

    box_keyboard(u, th, W - 3, H - 36)


def screen_b(u):
    """롱탭 메뉴 + 동영상 [종료] 단추."""
    th = BLUE
    u.rect(0, 0, W, H, fill=th["bg"])
    y = title(u, th, W, "길게 누르기")
    top_y = y + 3
    y = flow(u, th, TOP, 3, top_y, W - 40)
    bar_btn(u, th, W - 38, top_y, "▼", 13.5)
    y = flow(u, th, BOTTOM, 3, y + 3, W - 6, on={"아이콘"})
    y = list_rows(u, th, y + 6, [("Mdir.apk", "468.9K", "26-12-15 04:20"),
                                 ("report.txt", "1.2K", "26-12-14 22:10"),
                                 ("photo.jpg", "2.4M", "26-12-14 21:03")], cur=0)

    # 메뉴 창 (DosDialog)
    bx, by, bw = 12, 150, W - 24
    u.rect(bx, by, bw, 320, fill=th["bg"], outline=th["cyan"], width=2)
    u.rect(bx + 1, by + 1, bw - 2, 22, fill=th["cursor"])
    u.text(bx + 6, by + 12, " [길게 누르기] Mdir.apk", th["black"], 12.5, anchor="lm")
    lines = ["파일: Mdir.apk", "468.9K  ·  26-12-15 04:20",
             "키보드를 [없음] 으로 꺼 두어도 여기서 모두 할 수 있습니다."]
    ly = by + 28
    for ln in lines:
        u.text(bx + 8, ly, u.fit(ln, bw - 16, 11.5), th["white"], 11.5, anchor="la")
        ly += 17
    items = ["열기", "연결 프로그램", "복사", "잘라내기", "붙여넣기 (2개)",
             "이름 바꾸기", "삭제", "공유", "선택", "새 폴더", "닫기"]
    per = 3
    for i, lab in enumerate(items):
        r, c = divmod(i, per)
        cx = bx + 8 + c * ((bw - 16) / per)
        cy = ly + 6 + r * 44
        cw = (bw - 16) / per - 6
        u.rect(cx, cy, cw, 40, fill=th["bg"], outline=th["yellow"])
        u.text(cx + cw / 2, cy + 20, u.fit(lab, cw - 6, 12.5), th["yellow"], 12.5, anchor="mm")

    # 동영상 [종료] (아래 바 맨 끝)
    u.rect(3, H - 120, W - 6, 86, fill=(0, 0, 0))
    cells = ["◀ 이전", "⏸ 일시정지", "다음 ▶", "잠금",
             "-10초", "+10초", "배속 1.0x", "비율 맞춤",
             "회전 0°", "소리 8/15", "밝기 60%", "종료"]
    for i, lab in enumerate(cells):
        r, c = divmod(i, 4)
        cw = (W - 10 - 3 * 4) / 4
        cx = 5 + c * (cw + 4)
        cy = H - 116 + r * 28
        last = (lab == "종료")
        u.rect(cx, cy, cw, 24, fill=th["yellow"] if last else th["cursor"],
               outline=th["yellow"] if last else th["dim"])
        u.text(cx + cw / 2, cy + 12, lab, th["black"] if last else th["black"], 11.5, anchor="mm")
    u.text(W / 2, H - 26, "동영상 제어 바 — 맨 끝 [종료] (v1.0.29)", th["yellow"], 11, anchor="mm")


def main():
    out_dir = "/workspace/downloads"
    pad = 16
    img = Image.new("RGB", (int((W * 2 + 4) * S + pad * 3), int(H * S + pad * 2 + 24)),
                    (28, 28, 32))
    d = ImageDraw.Draw(img)

    for i, fn in enumerate((screen_a, screen_b)):
        cell = Image.new("RGB", (W * S, H * S), BLUE["bg"])
        u = Ui(cell, s=S)
        fn(u)
        x = pad + i * (W * S + pad)
        img.paste(cell, (x, pad + 24))
        label = "① [키보드] 4종 선택 + 박스 키보드" if i == 0 else "② 길게 누르기 메뉴 + 동영상 [종료]"
        d.text((x, pad + 4), label, fill=(255, 255, 255))

    path = os.path.join(out_dir, "mdir-1.0.29-preview.png")
    img.save(path)
    print(path, img.size)


if __name__ == "__main__":
    main()
