package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * MDIR III 스타일 패널 하나를 직접 그린다.
 *
 * · 자세히 보기: 각 줄 [*]이름            크기  날짜
 * · 간단 보기(v1.0.3): 이름만 다단 열 (2패널=2열, 1칸 크게=폭에 따라 3~4열)
 * · 커서 막대: 청록(#00AAAA) 배경 + 검은 글씨 (도스 반전 막대)
 * · 한 번 탭 = 커서 이동, 커서가 이미 있는 줄을 한 번 더 탭 = 폴더 진입/F3 보기
 * · 두 손가락 핀치 = 글자 크기 조절 (v1.0.3, 리스너로 알려 설정에 저장)
 */
class DirPanelView extends View {

    interface Listener {
        void onPanelActivate(DirPanelView v);

        void onPanelCursor(DirPanelView v);

        void onPanelOpen(DirPanelView v);

        /** 핀치 줄자 — 새 글자 크기(sp). */
        void onPanelZoom(DirPanelView v, float textSp);
    }

    /** 글자 크기 한계 (sp). */
    static final float MIN_SP = 9f;
    static final float MAX_SP = 27f;
    /** 간단 보기에서 한 열에 들어가는 최소 폭 (dp) — 이보다 좁으면 열을 줄인다. */
    private static final float MIN_COL_DP = 130f;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Panel panel;
    private Listener listener;
    private boolean active;

    /** 이름만 다단 열로 보는 간단 보기. */
    private boolean simple;

    private float textSp;
    private float textSize;
    private int rowH;
    private int headerH;
    private int rowsVisible = 1;
    /** 화면에 보이는 열 수 (자세히 보기는 1). */
    private int cols = 1;
    private int pad;

    // 핀치
    private boolean pinching;
    private float pinchDist0 = 1f;
    private float pinchBaseSp;

    DirPanelView(Context c) {
        this(c, 13.5f);
    }

    DirPanelView(Context c, float sp) {
        super(c);
        setFocusable(false);
        setClickable(true);
        pText.setTypeface(Dos.mono());
        textSp = clampSp(sp);
        textSize = Dos.sp(c, textSp);
        pText.setTextSize(textSize);
        pText.setAntiAlias(true);
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        pad = Dos.dp(c, 4);
        setBackgroundColor(Dos.BG);
        measureRows();
    }

    static float clampSp(float sp) {
        if (sp < MIN_SP) return MIN_SP;
        if (sp > MAX_SP) return MAX_SP;
        return sp;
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

    /** 글자 크기 바꾸기 — 화면을 다시 만들지 않고 이 뷰만 다시 잰다. */
    void setTextSp(float sp) {
        float v = clampSp(sp);
        if (Math.abs(v - textSp) < 0.01f) return;
        textSp = v;
        textSize = Dos.sp(getContext(), textSp);
        pText.setTextSize(textSize);
        measureRows();
        measureCols();
        layoutRows();
        clampScroll();
        invalidate();
    }

    float textSp() {
        return textSp;
    }

    void setSimple(boolean s) {
        if (simple == s) return;
        simple = s;
        measureCols();
        layoutRows();
        clampScroll();
        invalidate();
    }

    boolean isSimple() {
        return simple;
    }

    int visibleRows() {
        return rowsVisible;
    }

    /** 한 화면에 보이는 항목 수 (간단 보기는 열×줄). */
    int visibleEntries() {
        return Math.max(1, rowsVisible) * Math.max(1, cols);
    }

    private void measureRows() {
        Paint.FontMetrics fm = pText.getFontMetrics();
        rowH = (int) Math.ceil(fm.descent - fm.ascent) + Dos.dp(getContext(), 7);
        headerH = rowH + Dos.dp(getContext(), 2);
    }

    /** 간단 보기에서 폭에 맞춰 열 수를 고른다 — 2패널 2열, 1칸 크게 3~4열. */
    private void measureCols() {
        if (!simple) {
            cols = 1;
            return;
        }
        float wdp = getWidth() / getResources().getDisplayMetrics().density;
        int n = (int) (wdp / MIN_COL_DP);
        if (n < 2) n = 2;
        if (n > 4) n = 4;
        cols = n;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        measureRows();
        measureCols();
        layoutRows();
        clampScroll();
    }

    private void layoutRows() {
        int h = getHeight();
        int body = Math.max(0, h - headerH - Dos.dp(getContext(), 2));
        rowsVisible = Math.max(1, body / rowH);
    }

    private void clampScroll() {
        if (panel == null) return;
        int n = panel.rows.size();
        if (n == 0) {
            panel.cursor = 0;
            panel.top = 0;
            return;
        }
        if (panel.cursor < 0) panel.cursor = 0;
        if (panel.cursor >= n) panel.cursor = n - 1;
        if (simple) {
            // 항목은 위에서 아래로 채우고 다음 열로 넘어간다 (도스 MDIR 다단 열).
            panel.clampGrid(Math.max(1, rowsVisible), cols);
        } else {
            if (panel.top > Math.max(0, n - rowsVisible)) {
                panel.top = Math.max(0, n - rowsVisible);
            }
            if (panel.top < 0) panel.top = 0;
            if (panel.cursor < panel.top) panel.top = panel.cursor;
            if (panel.cursor >= panel.top + rowsVisible) panel.top = panel.cursor - rowsVisible + 1;
        }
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

    /** 검색·최근 목록이면 기준 폴더부터의 상대 경로로 보여 준다. */
    private String displayName(Panel.Row r) {
        String nm = r.display();
        if ((panel.searchMode || panel.recentMode) && r.fromRoot != null) {
            String rel = r.fullPath;
            if (rel != null && rel.length() > r.fromRoot.length() + 1 && rel.startsWith(r.fromRoot)) {
                nm = rel.substring(r.fromRoot.length() + 1);
            }
        }
        return nm;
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
        if (simple) right = panel.rows.size() + "개 " + cols + "열";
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

        int n = panel.rows.size();
        if (simple) {
            drawGrid(c, w, top, fm, cw, n);
        } else {
            drawList(c, w, top, fm, cw, n);
        }

        // 빈 영역은 그대로 두고, 아래쪽 힌트
        if (n == 0) {
            pText.setColor(Dos.YELLOW);
            c.drawText(panel.searchMode ? "찾은 항목이 없습니다"
                            : (panel.recentMode ? "최근에 고친 파일이 없습니다" : "빈 폴더입니다"),
                    pad, headerH + 2 + rowH, pText);
        }
    }

    /** 자세히 보기 — 이름·크기·날짜 한 줄. */
    private void drawList(Canvas c, int w, int top, Paint.FontMetrics fm, float cw, int n) {
        // "yy-MM-dd HH:mm" = 14칸, "<DIR>"/"38.4M" = 6칸
        float dateW = cw * 14.4f;
        float sizeW = cw * 6.4f;
        float dateX = w - pad - dateW;
        float sizeX = dateX - sizeW - cw * 0.7f;
        float nameX = pad + cw * 1.6f;
        float nameW = sizeX - nameX - cw * 0.6f;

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

            pText.setColor(cur ? Dos.BLACK : (marked ? Dos.YELLOW
                    : (r.isDir ? Dos.PALE : Dos.WHITE)));
            c.drawText(fit(displayName(r), nameW), nameX, baseline, pText);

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
    }

    /** 간단 보기 — 이름만, 위에서 아래로 채우고 옆 열로. */
    private void drawGrid(Canvas c, int w, int top, Paint.FontMetrics fm, float cw, int n) {
        int rows = Math.max(1, rowsVisible);
        int firstCol = panel.top / rows;
        float colW = (w - pad * 2f) / Math.max(1, cols);
        for (int ci = 0; ci < cols; ci++) {
            float x0 = pad + ci * colW;
            float nameX = x0 + cw * 1.3f;
            float nameW = colW - cw * 1.9f;
            for (int ri = 0; ri < rows; ri++) {
                int idx = (firstCol + ci) * rows + ri;
                if (idx >= n) break;
                Panel.Row r = panel.rows.get(idx);
                int y0 = headerH + 2 + ri * rowH;
                boolean cur = idx == panel.cursor;
                boolean marked = panel.isMarked(r);
                if (cur) {
                    pFill.setColor(active ? Dos.CURSOR_BG : Dos.DIM);
                    c.drawRect(x0 - cw * 0.2f, y0, x0 + colW - cw * 0.4f, y0 + rowH, pFill);
                }
                int baseline = y0 + (int) ((rowH - (fm.descent - fm.ascent)) / 2 - fm.ascent);
                pText.setColor(Dos.YELLOW);
                c.drawText(marked ? "*" : " ", x0 - cw * 0.1f, baseline, pText);
                pText.setColor(cur ? Dos.BLACK : (marked ? Dos.YELLOW
                        : (r.isDir ? Dos.PALE : Dos.WHITE)));
                c.drawText(fit(displayName(r), nameW), nameX, baseline, pText);
            }
        }
    }

    // ────────────────────────────────────────── 손가락

    private float span(MotionEvent ev) {
        if (ev.getPointerCount() < 2) return 0f;
        float dx = ev.getX(0) - ev.getX(1);
        float dy = ev.getY(0) - ev.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (panel == null) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pinching = false;
                if (listener != null) listener.onPanelActivate(this);
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (ev.getPointerCount() >= 2) {
                    pinching = true;
                    pinchDist0 = Math.max(1f, span(ev));
                    pinchBaseSp = textSp;
                    if (listener != null) listener.onPanelActivate(this);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (pinching && ev.getPointerCount() >= 2) {
                    float d = span(ev);
                    if (d > 1f) {
                        float sp = clampSp(pinchBaseSp * (d / pinchDist0));
                        if (listener != null) listener.onPanelZoom(this, sp);
                    }
                    return true;
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                // 손가락 하나가 떨어져도 아직 핀치 중 — 남은 손가락으로 탭이 되지 않게 한다.
                return true;

            case MotionEvent.ACTION_UP: {
                if (pinching) {
                    pinching = false;
                    return true;
                }
                float y = ev.getY();
                if (y < headerH) {
                    // 머리줄(경로) 탭 = 이 패널 활성화만
                    if (listener != null) listener.onPanelActivate(this);
                    return true;
                }
                int rows = Math.max(1, rowsVisible);
                int row = (int) ((y - headerH - 2) / Math.max(1, rowH));
                if (row < 0 || row >= rows) return true;
                int idx;
                if (simple) {
                    float colW = (getWidth() - pad * 2f) / Math.max(1, cols);
                    int col = colW <= 0 ? 0 : (int) ((ev.getX() - pad) / colW);
                    if (col < 0) col = 0;
                    if (col >= cols) col = cols - 1;
                    idx = (panel.top / rows + col) * rows + row;
                } else {
                    idx = panel.top + row;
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

            case MotionEvent.ACTION_CANCEL:
                pinching = false;
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }
}
