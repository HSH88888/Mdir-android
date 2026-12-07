package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * MDIR III 스타일 패널 하나를 직접 그린다.
 *
 * · 각 줄: [*]이름            크기  날짜
 * · 커서 막대: 청록(#00AAAA) 배경 + 검은 글씨 (도스 반전 막대)
 * · 한 번 탭 = 커서 이동, 커서가 이미 있는 줄을 한 번 더 탭 = 폴더 진입/F3 보기
 */
class DirPanelView extends View {

    interface Listener {
        void onPanelActivate(DirPanelView v);

        void onPanelCursor(DirPanelView v);

        void onPanelOpen(DirPanelView v);
    }

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Panel panel;
    private Listener listener;
    private boolean active;

    private float textSize;
    private int rowH;
    private int headerH;
    private int rowsVisible = 1;
    private int pad;

    DirPanelView(Context c) {
        super(c);
        setFocusable(false);
        setClickable(true);
        pText.setTypeface(Dos.mono());
        textSize = Dos.sp(c, 13.5f);
        pText.setTextSize(textSize);
        pText.setAntiAlias(true);
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        pad = Dos.dp(c, 4);
        setBackgroundColor(Dos.BG);
        measureRows();
    }

    void setPanel(Panel p, boolean isActive) {
        this.panel = p;
        this.active = isActive;
        clampScroll();
        invalidate();
    }

    void setActive(boolean isActive) {
        if (active != isActive) {
            active = isActive;
            invalidate();
        }
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    int visibleRows() {
        return rowsVisible;
    }

    private void measureRows() {
        Paint.FontMetrics fm = pText.getFontMetrics();
        rowH = (int) Math.ceil(fm.descent - fm.ascent) + Dos.dp(getContext(), 7);
        headerH = rowH + Dos.dp(getContext(), 2);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        measureRows();
        int body = Math.max(0, h - headerH - Dos.dp(getContext(), 2));
        rowsVisible = Math.max(1, body / rowH);
        clampScroll();
    }

    private void clampScroll() {
        if (panel == null) return;
        int n = panel.rows.size();
        if (panel.cursor >= n) panel.cursor = Math.max(0, n - 1);
        if (panel.top > Math.max(0, n - rowsVisible)) {
            panel.top = Math.max(0, n - rowsVisible);
        }
        if (panel.top < 0) panel.top = 0;
        if (panel.cursor < panel.top) panel.top = panel.cursor;
        if (panel.cursor >= panel.top + rowsVisible) panel.top = panel.cursor - rowsVisible + 1;
    }

    void ensureCursorVisible() {
        clampScroll();
        invalidate();
    }

    private String fit(String s, float maxW) {
        if (s == null) return "";
        if (pText.measureText(s) <= maxW) return s;
        int n = s.length();
        while (n > 1) {
            String t = s.substring(0, n) + "\u2026";
            if (pText.measureText(t) <= maxW) return t;
            n--;
        }
        return "\u2026";
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        float cw = pText.measureText("0");
        int top = Dos.dp(getContext(), 1);

        // 테두리
        pLine.setColor(active ? Dos.YELLOW : Dos.DIM);
        c.drawRect(top / 2f, top / 2f, w - top / 2f, h - top / 2f, pLine);

        if (panel == null) return;

        // 머리줄: 경로 + 위치
        Paint.FontMetrics fm = pText.getFontMetrics();
        int headBaseline = top + (int) ((headerH - (fm.descent - fm.ascent)) / 2 - fm.ascent);
        String right = (panel.cursor + "/" + Math.max(0, panel.rows.size() - 1));
        if (panel.searchMode) {
            right = "\uD83D\uDD0D " + panel.rows.size();
        } else if (panel.recentMode) {
            right = panel.rows.size() + "개";
        }
        pText.setColor(active ? Dos.CYAN : Dos.DIM);
        pText.setTextAlign(Paint.Align.LEFT);
        String head;
        if (panel.searchMode) {
            head = "F9 \"" + panel.searchPattern + "\"";
        } else if (panel.recentMode) {
            head = "[최근 파일] 최근에 고친 순";
        } else {
            head = panel.path == null ? "" : panel.path;
        }
        float rw = pText.measureText(right);
        c.drawText(fit(head, w - pad * 2 - rw - cw), pad, headBaseline, pText);
        pText.setTextAlign(Paint.Align.RIGHT);
        pText.setColor(active ? Dos.CYAN : Dos.DIM);
        c.drawText(right, w - pad, headBaseline, pText);
        pText.setTextAlign(Paint.Align.LEFT);

        // 머리줄 아래 선
        pLine.setColor(active ? Dos.CYAN : Dos.DIM);
        c.drawLine(pad, headerH, w - pad, headerH, pLine);

        // 열 위치
        // "yy-MM-dd HH:mm" = 14칸, "<DIR>"/"38.4M" = 6칸
        float dateW = cw * 14.4f;
        float sizeW = cw * 6.4f;
        float dateX = w - pad - dateW;
        float sizeX = dateX - sizeW - cw * 0.7f;
        float nameX = pad + cw * 1.6f;
        float nameW = sizeX - nameX - cw * 0.6f;

        int n = panel.rows.size();
        for (int i = 0; i < rowsVisible; i++) {
            int idx = panel.top + i;
            if (idx >= n) break;
            Panel.Row r = panel.rows.get(idx);
            int y0 = headerH + 2 + i * rowH;
            boolean cur = idx == panel.cursor;
            boolean marked = panel.isMarked(r);

            if (cur) {
                // 활성 패널은 청록 반전 막대, 비활성 패널은 어둡게
                pFill.setColor(active ? Dos.CURSOR_BG : Dos.DIM);
                c.drawRect(top, y0, w - top, y0 + rowH, pFill);
            }

            int baseline = y0 + (int) ((rowH - (fm.descent - fm.ascent)) / 2 - fm.ascent);

            // 선택 표식
            pText.setColor(Dos.YELLOW);
            c.drawText(marked ? "*" : " ", pad - top, baseline, pText);

            // 이름
            int color;
            if (cur) {
                color = Dos.BLACK;
            } else if (marked) {
                color = Dos.YELLOW;
            } else if (r.isDir) {
                color = r.parent ? Dos.PALE : Dos.PALE;
            } else {
                color = Dos.WHITE;
            }
            if (cur && marked) color = Dos.BLACK;
            pText.setColor(color);
            String nm = r.display();
            if ((panel.searchMode || panel.recentMode) && r.fromRoot != null) {
                String rel = r.fullPath;
                if (rel.length() > r.fromRoot.length() + 1 && rel.startsWith(r.fromRoot)) {
                    nm = rel.substring(r.fromRoot.length() + 1);
                }
            }
            c.drawText(fit(nm, nameW), nameX, baseline, pText);

            // 크기 / 날짜
            pText.setTextAlign(Paint.Align.RIGHT);
            pText.setColor(cur ? Dos.BLACK : (marked ? Dos.YELLOW : Dos.WHITE));
            if (r.isDir) {
                c.drawText(r.parent ? "<UP>" : "<DIR>", sizeX + sizeW, baseline, pText);
            } else {
                c.drawText(Dos.size(r.size), sizeX + sizeW, baseline, pText);
            }
            pText.setColor(cur ? Dos.BLACK : (marked ? Dos.YELLOW : Dos.PALE));
            c.drawText(Dos.date(r.mtime), w - pad, baseline, pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }

        // 빈 영역은 그대로 두고, 아래쪽 힌트
        if (n == 0) {
            pText.setColor(Dos.YELLOW);
            c.drawText(panel.searchMode ? "찾은 항목이 없습니다"
                    : (panel.recentMode ? "최근에 고친 파일이 없습니다" : "빈 폴더입니다"),
                    pad, headerH + 2 + rowH, pText);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (panel == null) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (listener != null) listener.onPanelActivate(this);
                return true;
            case MotionEvent.ACTION_UP: {
                float y = ev.getY();
                int idx = panel.top + (int) ((y - headerH - 2) / Math.max(1, rowH));
                if (y < headerH) {
                    // 머리줄(경로) 탭 = 이 패널 활성화만
                    if (listener != null) listener.onPanelActivate(this);
                    return true;
                }
                if (idx < 0 || idx >= panel.rows.size()) return true;
                if (idx == panel.cursor) {
                    if (listener != null) listener.onPanelOpen(this);
                } else {
                    panel.cursor = idx;
                    ensureCursorVisible();
                    if (listener != null) listener.onPanelCursor(this);
                }
                return true;
            }
            default:
                return super.onTouchEvent(ev);
        }
    }
}
