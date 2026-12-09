#!/usr/bin/env python3
"""MDIR v1.0.6 시안 — 화면 폭에 맞춘 상단 툴바 + 오른쪽 [파일 정보] 세로 패널.

tools/preview.py 의 그리기 도우미와 preview_104.py 의 툴바 도우미를 그대로 써서
실제 화면 코드의 색·치수·글꼴을 옮겨 그린다.

  ① 접힘 380dp — 툴바가 폭에 맞춰 2줄로 내려가고, [파일 정보]는 예전처럼 패널 아래 상자
  ② 펼침 673dp — 툴바가 2줄로 위에서 채워져 오른쪽이 비지 않고, [파일 정보]는 오른쪽 세로 패널
  ③ 펼침 673dp · 좌·우 2패널 — 오른쪽 패널을 [▶] 로 접어 26dp 손잡이만 (목록이 넓어짐)

툴바 줄 나눔은 app/src/com/hsh/mdir/ToolBar.rowOfItems 와 같은 식으로 계산한다.
"""
import os

from PIL import Image, ImageDraw

from preview import (BLUE, BLACK, PAGE, MONO, SANS, Ui, font, panel, status_bar,
                     dock2, DOCK_KEY_H, DOCK_GAP, ROOT_PATH, DOWN_PATH,
                     ROOT_ROWS, DOWN_ROWS)
from preview_104 import (BAR_ROW, GAP, title_bar, info_box, ITEM_ON,
                         bar_key, bar_toggle, bar_label, bar_arrow)

VER = "v1.0.6"
SP = 13.5

NAV = ["내장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"]
MODE = ["1칸", "상·하", "좌·우", "테마 파랑", "키보드 ON", "노트북 OFF"]
VIEW = ["가-", "가+", "글자 13.5", "자세히", "간단"]

INFO_SIDE = 200.0
INFO_RAIL = 26.0
INFO_HEAD = 22.0


def item_w(u, item):
    """MainActivity.barItem 이 만드는 단추 폭 — Dos.barKey/barToggle (12.5sp·여백 6dp·최소 34dp)."""
    if item.startswith("글자"):
        return u.tw(item, 11.5) + 12.0 + 2.0
    return max(34.0, u.tw(item, 12.5) + 12.0)


def flow_rows(widths, gap, avail, reserve):
    """ToolBar.rowOfItems 와 같은 식 — 왼쪽부터 채우고 넘치면 다음 줄."""
    row, x, out = 0, 0.0, []
    for w in widths:
        limit = avail - reserve if row == 0 else avail
        need = w + gap if x > 0 else w
        if x > 0 and x + need > limit:
            row += 1
            x = 0.0
            need = w
        out.append(row)
        x += need
    return out


def toolbar(u, th, w, y, items, arrow, sp=BAR_ROW):
    """BarFlow — 폭에 맞춰 줄을 바꾸는 툴바. [∨] 는 첫 줄 오른쪽 끝 고정."""
    avail = w - 6.0
    reserve = 34.0 + GAP
    widths = [item_w(u, i) for i in items]
    rows = flow_rows(widths, GAP, avail, reserve)
    n = max(rows) + 1
    for i, item in enumerate(items):
        r = rows[i]
        x = 3.0 + sum(widths[j] + GAP for j in range(i) if rows[j] == r)
        y0 = y + r * BAR_ROW + (BAR_ROW - 34.0) / 2
        if item in ("자세히", "간단", "1칸", "상·하", "좌·우") or item.startswith(
                ("테마", "키보드", "노트북", "파일 정보")):
            on = ITEM_ON.get(item.split(" ")[0], False)
            bar_toggle(u, th, x, y0, item, on)
        elif item.startswith("글자"):
            bar_label(u, th, x, y0, item)
        else:
            bar_key(u, th, x, y0, item)
    if arrow:
        bar_arrow(u, th, w - 3.0 - 34.0, y + (BAR_ROW - 34.0) / 2, arrow)
    return n * BAR_ROW


def wrap(u, s, maxw, sp, max_lines):
    """글자 단위로 접는다 — 실제 FileInfoView.wrap 과 같은 식(끝은 …)."""
    out, cur = [], ""
    for ch in s:
        if cur and u.tw(cur + ch, sp) > maxw:
            out.append(cur)
            cur = ""
            if len(out) > max_lines:
                break
        cur += ch
    if cur and len(out) <= max_lines:
        out.append(cur)
    if len(out) > max_lines:
        out = out[:max_lines]
        out[-1] = u.fit(out[-1] + "\\u2026", maxw, sp)
    return out


def info_panel(u, th, x, y, w, h, name, path, kind, size, date, perm, open_=True):
    """오른쪽 세로 [파일 정보] 패널 — 위 모서리 [▶]/[◀], 아래 아이콘과 정보 줄."""
    if not open_:
        # 접힘 — 폭 26dp 손잡이에 [◀] 만
        u.rect(x, y, w, h, fill=th["bg"], outline=th["cyan"])
        bw = w - 4
        u.rect(x + 2, y + 2, bw, INFO_HEAD - 4, fill=th["yellow"])
        u.text(x + 2 + bw / 2, y + 2 + (INFO_HEAD - 4) / 2, "\u25C0", th["black"], 10.5, anchor="mm")
        return

    u.rect(x, y, w, h, fill=th["bg"], outline=th["cyan"])
    u.text(x + 4, y + INFO_HEAD / 2, "파일 정보", th["cyan"], 10.5, anchor="lm")
    bw = 16.0
    u.rect(x + w - 4 - bw, y + 2, bw, INFO_HEAD - 4, fill=th["bg"], outline=th["yellow"])
    u.text(x + w - 4 - bw / 2, y + 2 + (INFO_HEAD - 4) / 2, "\u25B6", th["yellow"], 10.5, anchor="mm")

    pad = 4.0
    cx = x + pad + 2
    maxw = w - pad * 2 - 4
    box = min(maxw, 56.0)
    ix, iy = cx, y + INFO_HEAD + 2
    # 종이 아이콘 (HWPX 문서)
    l, t, r, b = ix + 2, iy + 2, ix + box - 2, iy + box - 2
    fold = 12.0
    u.d.polygon([(u.px(l), u.px(t)), (u.px(r - fold), u.px(t)), (u.px(r), u.px(t + fold)),
                 (u.px(r), u.px(b)), (u.px(l), u.px(b))], outline=th["yellow"],
                fill=th["bg"])
    u.d.line([(u.px(r - fold), u.px(t)), (u.px(r - fold), u.px(t + fold)), (u.px(r), u.px(t + fold))],
             fill=th["yellow"], width=max(1, u.px(1)))
    u.text(ix + box / 2, iy + box - 9, "HWPX", th["yellow"], 8.5, anchor="mm")

    bottom = y + h - pad - 2
    cy = iy + box + 8.0

    def lines(txt, sp, color, gap_after):
        nonlocal cy
        lh = u.line_h(sp)
        for ln in wrap(u, txt, maxw, sp, 4):
            if cy + lh > bottom:
                return
            u.text(cx, cy + lh / 2, ln, color, sp, anchor="lm")
            cy += lh
        cy += gap_after

    lines(name, 11.5, th["yellow"], 3.0)
    lines(path, 9.5, th["pale"], 5.0)
    lines(kind, 10, th["white"], 2.0)
    lines(size, 10, th["white"], 5.0)
    lines("수정 " + date, 10, th["pale"], 2.0)
    lines("권한 " + perm, 10, th["pale"], 0.0)


def info_row(u, th, w, y, h, name, path, kind, size, date, perm, label):
    """FileInfoView 한 줄 상자 — 왼쪽 아이콘, 오른쪽 이름·경로·종류·크기·수정·권한."""
    u.rect(3, y, w - 6, h, fill=th["bg"], outline=th["cyan"])
    box = h - 8
    ix, iy = 8, y + 4
    # 폴더 아이콘
    u.rect(ix + 4, iy + 10, box - 8, box - 16, outline=th["yellow"])
    u.rect(ix + 4, iy + 6, (box - 8) * 0.55, 6, outline=th["yellow"])
    u.text(ix + box / 2, iy + box - 9, label, th["yellow"], 8.5, anchor="mm")

    x = ix + box + 6
    lh = (h - 6) / 4.0
    maxw = w - x - 8
    u.text(x, y + 3 + lh * 0.5, u.fit(name, maxw, 11.5), th["yellow"], 11.5, anchor="lm")
    u.text(x, y + 3 + lh * 1.5, u.fit(path, maxw, 10), th["pale"], 10, anchor="lm")
    u.text(x, y + 3 + lh * 2.5, u.fit(kind + "  ·  " + size, maxw, 10), th["white"], 10,
           anchor="lm")
    u.text(x, y + 3 + lh * 3.5, u.fit("수정 " + date + "   권한 " + perm, maxw, 10),
           th["pale"], 10, anchor="lm")


def screen_folded(img, w, h, s):
    """① 접힘 380dp — 툴바 2줄(∨ 펼침이면 3줄), [파일 정보]는 아래 상자."""
    th = BLUE
    ITEM_ON.update({"1칸": False, "상·하": True, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (상·하)", badge="패널 A", ver=VER) + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "\u25B2") + 1

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    info_h = 60.0
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - info_h - 10
    ph = (area - 4) / 2
    panel(u, th, 3, cy, w - 6, ph, ROOT_PATH, ROOT_ROWS, 3, True, sp=SP)
    panel(u, th, 3, cy + ph + 4, w - 6, ph, DOWN_PATH, DOWN_ROWS, 1, False, sp=SP)
    info_row(u, th, w, cy + area + 3, info_h,
             "Download", "/storage/emulated/0/Download", "폴더 (DIR)", "<DIR>",
             "26-12-08 00:12", "drwx", "DIR")
    dy = cy + area + info_h + 7
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "접힘 — 폭이 좁아 툴바가 3줄로 내려가고 파일 정보는 아래 상자",
               "A 20  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


def screen_wide(img, w, h, s):
    """② 펼침 673dp — 툴바 2줄, [파일 정보]는 오른쪽 세로 패널(펼침)."""
    th = BLUE
    ITEM_ON.update({"1칸": True, "상·하": False, "좌·우": False,
                    "자세히": True, "간단": False, "파일 정보": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, "  1칸 크게 (좌·우)", badge="패널 A", ver=VER) + 4
    cy += toolbar(u, th, w, cy, NAV + MODE + VIEW, "\u25B2") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    lw = w - 6 - INFO_SIDE - 2
    panel(u, th, 3, cy, lw, area, DOWN_PATH, DOWN_ROWS, 1, True, sp=SP)
    info_panel(u, th, 3 + lw + 2, cy, INFO_SIDE, area,
               "전기계통 계획검토용.hwpx",
               "/storage/emulated/0/Download/KakaoTalk/전기계통 계획검토용.hwpx",
               "문서 (HWPX)", "117K (119,583 바이트)", "26-12-08 15:00", "-rw-", open_=True)
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "펼침 — 툴바가 폭에 맞춰 2줄로 채워지고 파일 정보는 오른쪽 세로 패널",
               "A 20  B 22  |  이름▲  |  자세히 글자 13.5  |  여유 78.4G")


def screen_wide_folded(img, w, h, s):
    """③ 펼침 673dp · 좌·우 2패널 — 오른쪽 패널을 접어 손잡이만."""
    th = BLACK
    ITEM_ON.update({"1칸": False, "상·하": False, "좌·우": True,
                    "자세히": True, "간단": False, "파일 정보": True})
    u = Ui(img, s)
    u.rect(0, 0, w, h, fill=th["bg"])
    cy = 3
    cy += title_bar(u, th, w, "  2-PANEL (좌·우)", badge="패널 B", ver=VER) + 4
    cy += toolbar(u, th, w, cy, NAV + VIEW, "\u25BC") + 3

    dock_h = DOCK_KEY_H * 2 + DOCK_GAP * 3
    status_h = u.line_h(11) + u.line_h(10) + 10
    area = h - cy - dock_h - status_h - 9
    lw = w - 6 - INFO_RAIL - 2
    pw = (lw - 4) / 2
    panel(u, th, 3, cy, pw, area, ROOT_PATH, ROOT_ROWS, 3, True, sp=SP)
    panel(u, th, 3 + pw + 4, cy, pw, area, DOWN_PATH, DOWN_ROWS, 1, False, sp=SP)
    info_panel(u, th, 3 + lw + 2, cy, INFO_RAIL, area,
               "", "", "", "", "", "", open_=False)
    dy = cy + area + 3
    dock2(u, dy, w)
    status_bar(u, th, dy + dock_h + 3, w,
               "파일 정보를 접었습니다 — 26dp 손잡이만 남고 목록이 그만큼 넓어짐",
               "A 20  B 22  |  이름▲  |  자세히 글자 13.5  |  테마 블랙  |  여유 78.4G")


def device(img, x, y, w, h):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - 12, y - 12, x + w + 12, y + h + 12], radius=32, fill=(28, 28, 32))
    d.rectangle([x, y, x + w, y + h], fill=(0, 0, 0))


def render(s=1.5):
    FW_FOLD, FH_FOLD = 360, 620
    FW_WIDE, FH_WIDE = 673, 520
    gap = int(34 * s)
    mx = int(30 * s)
    top = int(112 * s)

    cells = [(screen_folded, FW_FOLD, FH_FOLD, "① 접힘 380dp — 툴바 3줄, 파일 정보 아래 상자"),
             (screen_wide, FW_WIDE, FH_WIDE, "② 펼침 673dp · 17칸 — 툴바 2줄로 채워지고 파일 정보는 오른쪽 세로 패널"),
             (screen_wide_folded, FW_WIDE, FH_WIDE, "③ 펼침 673dp · 접힘 11칸 — 툴바 1줄, 파일 정보 접은 손잡이 26dp")]

    W = mx * 2 + int(FW_FOLD * s) + int(FW_WIDE * s) * 2 + gap * 2
    H = top + int(max(FH_FOLD, FH_WIDE) * s) + int(92 * s)
    img = Image.new("RGB", (W, H), PAGE)
    d = ImageDraw.Draw(img)
    d.text((mx, int(16 * s)), "MDIR " + VER + " 화면", font=font(SANS, int(34 * s)),
           fill=(16, 16, 22))
    d.text((mx, int(60 * s)),
           "① 상단 툴바가 화면 폭에 맞춰 스스로 줄을 바꿈 (넓으면 1~2줄, 좁으면 2~3줄)   "
           "② 펼친·가로 화면은 [파일 정보]를 오른쪽 세로 패널로  ③ [▶]로 접으면 손잡이만",
           font=font(SANS, int(16 * s)), fill=(72, 72, 84))

    ox = mx
    for i, (fn, fw, fh, cap) in enumerate(cells):
        sc = Image.new("RGB", (int(round(fw * s)), int(round(fh * s))), BLUE["bg"])
        fn(sc, fw, fh, s)
        oy = top
        device(img, ox, oy, sc.width, sc.height)
        img.paste(sc, (ox, oy))
        d.text((ox - int(4 * s), oy + sc.height + int(22 * s)), cap,
               font=font(SANS, int(17 * s)), fill=(20, 20, 26))
        ox += sc.width + gap

    d.text((mx, H - int(24 * s)),
           "실제 화면 코드의 색·치수·글꼴을 옮긴 목업입니다 (BarFlow 줄바꿈·Dos.barKey 12.5sp·줄 38dp·파일 정보 200dp).",
           font=font(SANS, int(14 * s)), fill=(96, 96, 108))
    return img


def main():
    img = render(1.5)
    out = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..",
                                       "downloads", "mdir-1.0.6-preview.png"))
    img.save(out, optimize=True)
    print("wrote", out, img.size)


if __name__ == "__main__":
    main()
