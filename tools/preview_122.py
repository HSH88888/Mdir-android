#!/usr/bin/env python3
"""MDIR v1.0.22 [순서 변경] 구역 간 자유 드래그 시안 — 앱과 같은 수치(dp)로 그린다.

갤럭시 S25 세로(411×851dp)를 2px/1dp 로 그린다.
창 387×698dp · 타일 54dp · 간격 4dp · 4열 · 머리말 22dp · 구역 사이 8dp.

그림 두 장:
  1) mdir-1.0.22-preview.png     — 1열의 [최근 파일] 을 [∨] 접히는 부분으로 끌어다 놓는 중
                                   (칸 수 7 · 17 · 7, 1열은 7칸, 접히는 부분 17칸)
  2) mdir-1.0.22-preview-0.png   — 접히는 부분을 다 비운 0칸 구역과 [이 구역으로 끌어다 놓기] 빈 슬롯
"""
from PIL import Image, ImageDraw, ImageFont

S = 2                      # 1dp = 2px
W, H = 411 * S, 851 * S
BG, CYAN, YELLOW, PALE = "#0000AA", "#00FFFF", "#FFFF55", "#55FFFF"
CURSOR, INK, WHITE, DIM = "#00AAAA", "#000000", "#FFFFFF", "#000055"
FONT = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"

TILE, GAP, COLS, HEAD, ZGAP, PAD = 49, 4, 4, 22, 8, 8
BW, BH = 387, 698


def f(dp):
    return ImageFont.truetype(FONT, int(dp * S))


def px(dp):
    return int(round(dp * S))


TOP = ["내장", "외장", "다운로드", "사진", "문서", "최근 파일", "연결", "파일 정보"]
MORE = ["사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더",
        "1칸", "상·하", "좌·우", "테마", "키보드", "노트북", "버튼 설정", "순서 변경"]
BOTTOM = ["자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"]


def centered(d, cx, cy, text, size, color):
    tw = d.textlength(text, font=f(size))
    d.text((px(cx) - tw / 2, px(cy + size * 0.62) - size * S * 0.62), text, font=f(size), fill=color)


def screen(background_toolbar):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    x, y = px(3), 6
    for name in background_toolbar:
        w = d.textlength(name, font=f(12.5)) + px(12)
        if x + w > W:                      # 접힌 툴바는 폭에 맞춰 줄을 바꾼다
            x, y = px(3), y + 38
        d.rectangle([x, px(y), x + w, px(y + 34)], outline=YELLOW)
        d.text((x + px(6), px(y + 10)), name, font=f(12.5), fill=YELLOW)
        x += w + px(3)
    for i, line in enumerate(["C:\\          v1.0.22        2,048,113,664B",
                              "<DIR>  Download", "<DIR>  DCIM", "<DIR>  Pictures"]):
        d.text((px(8), px(46 + i * 18)), line, font=f(12), fill=PALE)
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 150))
    img.paste(Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB"), (0, 0))
    return img, ImageDraw.Draw(img)


def dialog(d, hint_lines, scroll_end):
    bx, by = (411 - BW) // 2, (851 - BH) // 2
    d.rectangle([px(bx), px(by), px(bx + BW), px(by + BH)], fill=BG, outline=CYAN)
    cx, cy = bx + PAD, by + PAD
    inner = BW - PAD * 2
    d.rectangle([px(cx), px(cy), px(cx + inner), px(cy + 21)], fill=CURSOR)
    d.text((px(cx + 4), px(cy + 4)), " [순서 변경] — 툴바 단추 차례 바꾸기", font=f(12.5), fill=INK)
    cy += 21
    for i, line in enumerate(hint_lines):
        d.text((px(cx), px(cy + 5 + i * 15)), line, font=f(10.5), fill=PALE)
    cy += 5 + len(hint_lines) * 15 + 4
    return bx, by, cx, cy, inner, scroll_end


def zone(d, cx, cy, inner, label, items, held=-1, hover_local=-1, empty_text=None):
    tile_w = (inner - GAP * (COLS - 1)) // COLS
    head_txt = "\u258C" + label
    d.text((px(cx), px(cy + 5)), head_txt, font=f(11.5), fill=YELLOW)
    tw = d.textlength("%d칸" % len(items), font=f(11.5))
    d.text((px(cx + inner) - tw, px(cy + 5)), "%d칸" % len(items), font=f(11.5), fill=PALE)
    cy += HEAD
    if not items:
        d.rectangle([px(cx), px(cy), px(cx + inner), px(cy + TILE)], outline=PALE)
        centered(d, cx + inner / 2, cy + TILE / 2, empty_text or "이 구역으로 끌어다 놓기", 11.5, PALE)
        return cy + TILE + ZGAP
    rows = (len(items) + COLS - 1) // COLS
    for r in range(rows):
        for c in range(COLS):
            i = r * COLS + c
            if i >= len(items):
                continue
            tx, ty = cx + c * (tile_w + GAP), cy + r * (TILE + GAP)
            if i == held:
                d.rectangle([px(tx), px(ty), px(tx + tile_w), px(ty + TILE)], fill=DIM, outline=PALE)
                continue
            d.rectangle([px(tx), px(ty), px(tx + tile_w), px(ty + TILE)], outline=YELLOW)
            centered(d, tx + tile_w / 2, ty + TILE / 2, items[i], 11.5, YELLOW)
    return cy + rows * TILE + (rows - 1) * GAP + ZGAP


def preview_floating(d, cx, cy_top, tile_w, name, finger_x, finger_y):
    top = finger_y - TILE * 0.8
    d.rectangle([px(finger_x - tile_w / 2), px(top), px(finger_x + tile_w / 2), px(top + TILE)],
                fill=CURSOR, outline=WHITE, width=px(2))
    centered(d, finger_x, top + TILE / 2, name, 11.5, INK)
    d.ellipse([px(finger_x - 12), px(finger_y - 12), px(finger_x + 12), px(finger_y + 12)],
              outline="#FFD54F", width=px(2))


def footer(d, bx, by, cx, inner, order_text):
    fy = by + BH - PAD - 38
    half = (inner - 4) // 2
    for i, name in enumerate(["기본 순서로", "닫기"]):
        kx = cx + i * (half + 4)
        d.rectangle([px(kx), px(fy), px(kx + half), px(fy + 32)], outline=YELLOW)
        centered(d, kx + half / 2, fy + 16, name, 13.5, YELLOW)
    d.rectangle([0, px(851 - 18), W, H], fill=CURSOR)
    d.text((px(4), px(851 - 15)), order_text, font=f(11), fill=INK)


def save(img, name):
    out = "/workspace/downloads/" + name
    img.save(out, optimize=True)
    print("wrote", out, img.size)


# ── 1) 1열 → 접히는 부분으로 끌어다 놓는 중 (칸 수 7 · 17 · 7)
toolbar1 = ["내장", "외장", "다운로드", "사진", "문서", "연결", "파일 정보"]
img, d = screen(toolbar1)
bx, by, cx, cy, inner, _se = dialog(d, ["칸을 끌어 1열 · [∨] 접히는 부분 · 보기 줄 어디로든 옮길 수 있습니다.",
                                        "다른 구역이나 빈 구역에 놓으면 그 구역으로 갑니다."], 0)
tile_w = (inner - GAP * (COLS - 1)) // COLS
top1 = ["내장", "외장", "다운로드", "사진", "문서", "연결", "파일 정보"]
more1 = MORE[:8] + ["최근 파일"] + MORE[8:]
cy = zone(d, cx, cy, inner, "늘 보이는 1열", top1)
cy = zone(d, cx, cy, inner, "[∨] 접히는 부분", more1, held=8, hover_local=8)
zone(d, cx, cy, inner, "늘 보이는 2열 (보기)", BOTTOM)
preview_floating(d, cx, cy, tile_w, "최근 파일",
                 cx + 2 * (tile_w + GAP) + tile_w / 2,  # 접히는 부분 셋째 줄 둘째 칸
                 by + PAD + 21 + 39 + HEAD + 2 * (TILE + GAP) + 2 * TILE + TILE / 2)
footer(d, bx, by, cx, inner, "툴바 순서 — 저장했습니다 (1열 7칸 · 접히는 부분 17칸 · 보기 7칸)")
save(img, "mdir-1.0.22-preview.png")

# ── 2) 0칸 구역 — [이 구역으로 끌어다 놓기]
toolbar2 = TOP + BOTTOM
img, d = screen(toolbar2)
bx, by, cx, cy, inner, _se = dialog(d, ["칸을 끌어 1열 · [∨] 접히는 부분 · 보기 줄 어디로든 옮길 수 있습니다.",
                                        "다른 구역이나 빈 구역에 놓으면 그 구역으로 갑니다."], 0)
cy = zone(d, cx, cy, inner, "늘 보이는 1열", TOP + MORE[:7])
cy = zone(d, cx, cy, inner, "[∨] 접히는 부분", [], empty_text="이 구역으로 끌어다 놓기")
zone(d, cx, cy, inner, "늘 보이는 2열 (보기)", BOTTOM + MORE[7:])
footer(d, bx, by, cx, inner, "툴바 순서 — 저장했습니다 (1열 15칸 · 접히는 부분 0칸 · 보기 16칸)")
save(img, "mdir-1.0.22-preview-0.png")
