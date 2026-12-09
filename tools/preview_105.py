#!/usr/bin/env python3
"""MDIR v1.0.5 시안 — 목록에서 APK 설치 · 다른 앱으로 열기 · 내장 보기 폴백.

tools/preview.py 의 그리기 도우미와 preview_104.py 의 툴바 도우미를 그대로 써서
실제 화면 코드의 색·치수·글꼴을 옮겨 그린다.

  ① .apk 를 누름 — '출처를 알 수 없는 앱 설치'가 꺼져 있으면 DosDialog 안내 창
     (설정에서 켜고 돌아오면 실치를 이어 간다)
  ② .pdf 를 누름 — content:// URI + application/pdf 로 다른 앱에 넘기고
     상태줄에 형식·앱으로 여는 중 표시 (F3 은 내장 보기)
  ③ 여는 앱이 없거나 F3 를 누르면 — 예전 그대로 내장 보기(ViewerActivity)
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, panel, status_bar,
                     dock2, key_btn, DOCK_KEY_H, DOCK_GAP, ROOT_PATH, DOWN_PATH,
                     ROOT_ROWS)
from preview_104 import BAR_ROW, bar_row, title_bar, VIEW, NAV, ITEM_ON

BAR_SP = 12.5
GAP = 3.0

VER = "v1.0.5"

INSTALL_ROWS = [
    ("..", True, "", ""),
    ("공문_외주정비_입찰공고.pdf", False, "1.2M", "26-12-08 06:41"),
    ("사진_모음.zip", False, "38.4M", "26-12-07 18:55"),
    ("MDIR_v1.0.5.apk", False, "289K", "26-12-09 09:12"),
    ("보고서_최종.docx", False, "88K", "26-12-06 14:02"),
    ("받은_영수증_2026.pdf", False, "670K", "26-11-30 09:44"),
    ("스크린샷_1207.png", False, "2.8M", "26-12-07 21:03"),
    ("통신요금_고지서.pdf", False, "184K", "26-12-05 10:22"),
    ("카톡_백업_2026.tar", False, "412M", "26-12-01 23:58"),
]


def toolbars(u, th, w, cy, sub, badge, arrow="\u25BC"):
    cy += title_bar(u, th, w, sub, badge=badge, ver=VER) + 4
    cy += bar_row(u, th, w, cy, NAV, arrow=arrow) + 1
    cy += bar_row(u, th, w, cy, VIEW) + 3
    return cy


def wrap(u, text, maxw, sp):
    """한글 문장을 창 폭에 맞춰 단어 단위로 접는다 (실제 TextView 의 자동 줄바꿈과 같은 느낌)."""
    out = []
    cur = ""
    for word in text.split(" "):
        t = word if not cur else cur + " " + word
        if u.tw(t, sp) <= maxw or not cur:
            cur = t
        else:
            out.append(cur)
            cur = word
    if cur:
        out.append(cur)
    return out


def dialog(u, th, w, y0, y1, title, lines, buttons):
    """DosDialog.build 의 모양 — 0x99000000 덮개 + 시안 테두리 상자 + 청록 제목 줄 + 키 단추."""
    # DosDialog 의 덮개는 0x99000000 (60% 검정) — 아래 목록이 비쳐 보인다
    px0, py0 = int(round(y0 * u.s)), 0
    region = u.img.crop((0, py0, u.img.width, int(round(y1 * u.s))))
    u.img.paste(Image.blend(region, Image.new("RGB", region.size, (0, 0, 0)), 0.6),
                (0, py0))
    box_w = min(w - 48, 380)
    pad = 8.0
    inner = box_w - pad * 2
    body = []
    for ln in lines:
        body.extend(wrap(u, ln, inner, 12))
    line_h = u.line_h(12)
    box_h = pad + (u.line_h(12.5) + 6) + 6 + line_h * len(body) + 4 + 4 \
        + (u.line_h(13.5) + 14) + pad
    bx = (w - box_w) / 2
    by = y0 + ((y1 - y0) - box_h) / 2

    u.rect(bx, by, box_w, box_h, fill=th["bg"], outline=th["cyan"])
    u.rect(bx + 1, by + 1, box_w - 2, u.line_h(12.5) + 6, fill=th["cursor"])
    u.text(bx + pad + 4, by + 1 + (u.line_h(12.5) + 6) / 2, title, th["black"], 12.5, anchor="lm")
    cy = by + 1 + u.line_h(12.5) + 6 + 6
    for ln in body:
        u.text(bx + pad, cy + line_h / 2, ln, th["white"], 12, anchor="lm")
        cy += line_h
    cy += 4
    bw = (inner - 4 * (len(buttons) - 1)) / 3.0
    for i, b in enumerate(buttons):
        u.rect(bx + pad + i * (bw + 4), cy, bw, u.line_h(13.5) + 14, fill=th["bg"],
               outline=th["yellow"])
        u.text(bx + pad + i * (bw + 4) + bw / 2, cy + (u.line_h(13.5) + 14) / 2, b,
               th["yellow"], 13.5, anchor="mm")


def screen_install(img, w, h, s):
    """① .apk 를 눌렀을 때 — '출처를 알 수 없는 앱 설치' 안내 창."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False, "자세히": True, "간단": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = toolbars(u, th, w, 3, "  1칸 크게", "패널 B")

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    panel(u, th, 3, cy, w - 6, area, DOWN_PATH, INSTALL_ROWS, 3, True, sp=sp)

    # DosDialog 의 덮개는 액티비티 전체를 덮는다 (root FrameLayout 에 겹친다)
    dialog(u, th, w, 0, h, " APK 설치 — 먼저 허용", [
        "이 기기에서는 MDIR 에게 '출처를 알 수 없는 앱 설치'를 허용해야 합니다.",
        "설정에서 MDIR 스위치를 켜고 뒤로 오면 설치를 바로 이어 갑니다.",
        "설치 파일: MDIR_v1.0.5.apk",
        "용량: 289K",
    ], ["설정 열기", "취소"])

    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "APK 설치 — 설정에서 '출처를 알 수 없는 앱 설치'를 켜 주세요",
               "A 20  B 9  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


def screen_open(img, w, h, s):
    """② .pdf 를 누르면 — content:// URI 로 다른 앱에 넘기고 상태줄에 형식 표시."""
    th = BLUE
    ITEM_ON.update({"1칸": False, "상·하": True, "좌·우": False, "자세히": True, "간단": False})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    sp = 13.5
    cy = toolbars(u, th, w, 3, "  2-PANEL (상·하)", "패널 B")

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 11, True, sp=sp)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, INSTALL_ROWS, 1, False, sp=sp)
    # 넘어가는 항목에 표시 — 실제 앱은 커서 줄이 곧 '누른 파일'이다
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "앱으로 여는 중 — application/pdf  (F3 = 내장 보기)",
               "A 20  B 9  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


DOC = [
    "공문 — 외주정비 입찰공고 (요약)",
    "",
    "1. 사업명: 노후 냉동기 유지보수 외주정비",
    "2. 계약방법: 협상에 의한 계약 (규격·가격 동시입찰)",
    "3. 예산: 금 42,000,000원 (부가세 포함)",
    "4. 입찰 일정",
    "   · 공고 2026-12-08 ~ 2026-12-15",
    "   · 개찰 2026-12-16 14:00 (부대 조달실)",
    "5. 제출서류: 사업자등록증, 견적서, 실적증명",
    "6. 문의: 군수지원대대 계약담당 (내선 214)",
]


def screen_viewer(img, w, h, s):
    """③ 여는 앱이 없거나 F3 — 예전 그대로 내장 보기(줄 번호 텍스트)."""
    th = BLUE
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])

    path = "/storage/emulated/0/Documents/2027_업무계획_초안.hwp"
    hb = u.line_h(11) + 8
    u.rect(3, 3, w - 6, hb, fill=th["bg"], outline=th["cyan"])
    u.text(8, 3 + hb / 2, u.fit(path + "   96K", w - 18, 11), th["cyan"], 11, anchor="lm")

    keys_h = u.line_h(13.5) + 20
    body_y = 3 + hb + 4
    body_h = h - body_y - keys_h - 8
    u.rect(3, body_y, w - 6, body_h, fill=th["bg"])
    lh = u.line_h(11.5)
    y = body_y + 4
    for i, ln in enumerate(DOC):
        if y + lh > body_y + body_h - 2:
            break
        u.text(6, y + lh / 2, "%5d " % (i + 1), th["pale"], 11.5, anchor="lm")
        num_w = u.tw("%5d " % (i + 1), 11.5)
        u.text(6 + num_w, y + lh / 2, u.fit(ln.replace("\t", "    "), w - 14 - num_w, 11.5),
               th["white"], 11.5, anchor="lm")
        y += lh

    ky = h - keys_h - 3
    x = 3
    for label in ["\u25B2 위", "\u25BC 아래", "맨 위", "맨 끝", "닫기 (F3)"]:
        kw, kh = key_btn(u, th, x, ky, label, 11.5)
        if x + kw > w + 6:      # 실제 앱처럼 한 줄 — 화면 끝에서 잘린다
            break
        x += kw
    # 안내 — 내장 보기로 돌아온 이유
    u.text(3, ky - 4, u.fit("! 이 형식(application/x-hwp)을 여는 앱이 없습니다 — 내장 보기로 엽니다",
                            w - 6, 11), th["yellow"], 11, anchor="ls")


def device(img, x, y, w, h):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def render(s=1.5):
    FW, FH = 380, 700
    cell = int(FW * s)
    gap = int(34 * s)
    mx = int(30 * s)
    top = int(112 * s)

    W = mx * 2 + cell * 3 + gap * 2
    H = top + int(FH * s) + int(92 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(16 * s)), "MDIR v1.0.5 화면", font=font(SANS, int(34 * s)),
           fill=(16, 16, 22))
    d.text((mx, int(60 * s)),
           "① .apk 를 누르면 패키지 설치기 — 먼저 '출처를 알 수 없는 앱 설치' 허용   "
           "② .pdf·.hwp·사진은 그 형식의 앱으로    ③ 앱이 없거나 F3 은 내장 보기",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    shots = [(screen_install, "① .apk — 설치 허용 안내 창"),
             (screen_open, "② .pdf — 앱으로 열기 (content:// URI)"),
             (screen_viewer, "③ 앱이 없으면 / F3 — 내장 보기")]

    for i, (fn, cap) in enumerate(shots):
        sc = Image.new("RGB", (int(round(FW * s)), int(round(FH * s))), BLUE["bg"])
        fn(sc, FW, FH, s)
        ox = mx + i * (cell + gap)
        oy = top
        device(img, ox, oy, sc.width, sc.height)
        img.paste(sc, (ox, oy))
        d.text((ox - int(4 * s), oy + sc.height + int(22 * s)), cap,
               font=font(SANS, int(17 * s)), fill=(20, 20, 26))

    d.text((mx, H - int(24 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (DosDialog 창·Dos.key 단추·상태줄 그대로).",
           font=font(SANS, int(14 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.5)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.5-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
