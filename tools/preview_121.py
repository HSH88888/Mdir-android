#!/usr/bin/env python3
"""MDIR v1.0.21 [순서 변경] 4열 격자 시안 — 앱과 같은 수치(dp)로 그린다.

갤럭시 S25 세로(411×851dp)를 2px/1dp 로 그린다.
창 = 387×698dp, 타일 = 54dp(화면 높이에서 계산한 값), 간격 4dp, 4열.
"""
from PIL import Image, ImageDraw, ImageFont

S = 2                      # 1dp = 2px
W, H = 411 * S, 851 * S
BG, CYAN, YELLOW, PALE = "#0000AA", "#00FFFF", "#FFFF55", "#55FFFF"
CURSOR, INK, WHITE = "#00AAAA", "#000000", "#FFFFFF"
FONT = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"


def f(dp):
    return ImageFont.truetype(FONT, int(dp * S))


def px(dp):
    return int(round(dp * S))


img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

# ── 뒤: 툴바 + 파일 목록 + 상태줄 (가려지는 화면)
x = px(3)
for name in ["내장", "외장", "다운로드", "사진", "문서", "최근 파일", "연결", "파일 정보"]:
    w = d.textlength(name, font=f(12.5)) + px(12)
    d.rectangle([x, px(6), x + w, px(6 + 34)], outline=YELLOW)
    d.text((x + px(6), px(6 + 10)), name, font=f(12.5), fill=YELLOW)
    x += w + px(3)
for i, line in enumerate(["C:\\          v1.0.21        2,048,113,664B",
                          "<DIR>  Download", "<DIR>  DCIM", "<DIR>  Pictures"]):
    d.text((px(8), px(46 + i * 18)), line, font=f(12), fill=PALE)

# ── 겹침 판
ov = Image.new("RGBA", (W, H), (0, 0, 0, 150))
img.paste(Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB"), (0, 0))
d = ImageDraw.Draw(img)

# ── 창 (387×698dp 가운데)
BW, BH = 387, 698
bx, by = (411 - BW) // 2, (851 - BH) // 2
d.rectangle([px(bx), px(by), px(bx + BW), px(by + BH)], fill=BG, outline=CYAN)
pad = 8
cx, cy = bx + pad, by + pad          # 안쪽 시작
inner = BW - pad * 2

# 제목 줄
d.rectangle([px(cx), px(cy), px(cx + inner), px(cy + 21)], fill=CURSOR)
d.text((px(cx + 4), px(cy + 4)), " [순서 변경] — 툴바 단추 차례 바꾸기", font=f(12.5), fill=INK)
cy += 21

# 안내 두 줄
for i, line in enumerate(["단추를 손가락으로 끌어 다른 칸에 놓으면 그 자리로 옮겨집니다.",
                          "같은 구역 안에서만 움직이고, 놓는 순간 저장됩니다."]):
    d.text((px(cx), px(cy + 5 + i * 15)), line, font=f(10.5), fill=PALE)
cy += 5 + 2 * 15 + 4

TILE, GAP, COLS = 54, 4, 4
tile_w = (inner - GAP * (COLS - 1)) // COLS


def zone(label, items, held=None, move_from=None):
    global cy
    d.text((px(cx), px(cy + 4)), "▌" + label + "  %d칸" % len(items), font=f(11.5), fill=YELLOW)
    cy += 22
    for r in range((len(items) + COLS - 1) // COLS):
        for c in range(COLS):
            i = r * COLS + c
            tx = cx + c * (tile_w + GAP)
            ty = cy
            if i >= len(items):
                continue
            if i == held:
                d.rectangle([px(tx), px(ty), px(tx + tile_w), px(ty + TILE)],
                            fill="#000055", outline=PALE)
                continue
            d.rectangle([px(tx), px(ty), px(tx + tile_w), px(ty + TILE)], outline=YELLOW)
            name = items[i]
            tw = d.textlength(name, font=f(11.5))
            d.text((px(tx) + (px(tile_w) - tw) / 2, px(ty + TILE / 2 - 7)), name,
                   font=f(11.5), fill=YELLOW)
        cy += TILE + GAP


# 끄는 중: '최근 파일'(5번)을 '외장' 자리(1번)로 — 이미 그 자리로 끼워 넣은 상태
zone("늘 보이는 1열", ["내장", "최근 파일", "다운로드", "사진", "문서", "외장", "연결", "파일 정보"],
     held=1)
zone("[∨] 접히는 부분", ["사진파일", "사진폴더", "음악", "음악파일",
                     "음악폴더", "영상", "영상파일", "영상폴더",
                     "1칸", "상·하", "좌·우", "테마",
                     "키보드", "노트북", "버튼 설정", "순서 변경"])
zone("늘 보이는 2열 (보기)", ["자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"])

# 아래 단추 줄 — 창 아래 끝에서 46dp
fy = by + BH - pad - 46
half = (inner - 4) // 2
for i, name in enumerate(["기본 순서로", "닫기"]):
    kx = cx + i * (half + 4)
    d.rectangle([px(kx), px(fy + 8), px(kx + half), px(fy + 8 + 30)], outline=YELLOW)
    tw = d.textlength(name, font=f(13.5))
    d.text((px(kx) + (px(half) - tw) / 2, px(fy + 8 + 8)), name, font=f(13.5), fill=YELLOW)

# 끌고 있는 미리보기 — 외장 칸 위, 손가락보다 조금 위
drag_x = cx + 1 * (tile_w + GAP)
drag_y = by + pad + 21 + 34 + 22 + TILE / 2        # 1열 첫 줄 가운데가 손가락 자리
preview_top = drag_y - TILE * 0.8                  # 미리보기는 손가락 위에 뜬다
d.rectangle([px(drag_x - 2), px(preview_top), px(drag_x + tile_w - 2), px(preview_top + TILE)],
            fill=CURSOR, outline=WHITE, width=px(2))
tw = d.textlength("최근 파일", font=f(11.5))
d.text((px(drag_x - 2) + (px(tile_w) - tw) / 2, px(preview_top + TILE / 2 - 7)), "최근 파일",
       font=f(11.5), fill=INK)
d.ellipse([px(drag_x + tile_w / 2 - 12), px(drag_y - 12),
           px(drag_x + tile_w / 2 + 12), px(drag_y + 12)], outline="#FFD54F", width=px(2))

d.text((px(4), px(851 - 16)), "툴바 순서 — 사용자 지정 순서로 저장했습니다 (1열·보기 줄·접히는 부분 각각)",
       font=f(11), fill=INK)
d.rectangle([0, px(851 - 18), W, H], fill=CURSOR)

OUT = "/workspace/downloads/mdir-1.0.21-preview.png"
img.save(OUT, optimize=True)
print("wrote", OUT, img.size, "남는 세로 여백(dp):", (by + BH - pad - 46) - cy)
