package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/**
 * MDIR III 스타일 패널 하나를 직접 그린다.
 *
 * · 자세히 보기: 각 줄 [*]이름            크기  날짜
 * · 간단 보기(v1.0.3): 이름만 다단 열 (2패널=2열, 1칸 크게=폭에 따라 3~4열)
 * · 커서 막대: 청록(#00AAAA) 배경 + 검은 글씨 (도스 반전 막대)
 * · 한 번 탭 = 커서 이동, 커서가 이미 있는 줄을 한 번 더 탭 = 폴더 진입/F3 보기
 * · 두 손가락 핀치 = 글자 크기 조절 (v1.0.3, 리스너로 알려 설정에 저장)
 * · 한 손가락 상하 드래그 = 목록 스크롤 + 손을 떼면 관성으로 쭉 (v1.0.8)
 *   — 픽셀 단위로 부드럽게 움직이고, 스크롤만으로 커서가 화면 밖에 나가도 되돌리지 않는다.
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

    // v1.0.8 — 한 손가락 스크롤·관성 플링
    private final ListScroll scroll = new ListScroll();
    private OverScroller flinger;
    private VelocityTracker velocities;
    private final int touchSlop;
    private final int maxFling;
    private float downY;
    private float downX;
    private float lastY;
    private boolean dragging;
    private boolean dragged;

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
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        maxFling = vc.getScaledMaximumFlingVelocity();
        flinger = new OverScroller(c);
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
        abortFling();
        scroll.reset();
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
        // 1칸 크게는 패널이 화면 폭을 다 쓰므로 열이 3~4개, 2패널은 절반 폭이라 2개.
        cols = ToolBar.columnsForWidth(getWidth() / getResources().getDisplayMetrics().density);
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
        scroll.viewport(Math.max(1, rowsVisible), simple ? Math.max(1, cols) : 1, Math.max(1, rowH));
        scroll.setCount(n);
        if (n == 0) {
            panel.cursor = 0;
            panel.top = 0;
            scroll.reset();
            return;
        }
        if (panel.cursor < 0) panel.cursor = 0;
        if (panel.cursor >= n) panel.cursor = n - 1;
        if (!scroll.free) {
            // 커서를 따라가는 평소 상태 — 키보드·명령으로 옮길 때.
            if (simple) {
                // 항목은 위에서 아래로 채우고 다음 열로 넘어간다 (도스 MDIR 다단 열).
                panel.clampGrid(Math.max(1, rowsVisible), cols);
            }
            scroll.setTop(panel.top);
            scroll.followCursor(panel.cursor);
            panel.top = scroll.top;
        } else {
            // v1.0.8 — 손가락으로 밀어 보는 중: 커서가 화면 밖으로 나가도 되돌리지 않는다.
            scroll.clamp();
            panel.top = scroll.top;
        }
    }

    /** 키보드·명령으로 커서를 옮겼다 — 커서가 다시 화면 안으로 오게 한다. */
    void ensureCursorVisible() {
        if (scroll.free) {
            scroll.free = false;
            scroll.off = 0f;
        }
        clampScroll();
        invalidate();
    }

    private void abortFling() {
        abortFlingOnly();
        if (velocities != null) {
            velocities.recycle();
            velocities = null;
        }
    }

    /** 굴러가던 관성 스크롤만 멈춘다 (손가락이 새로 닿했을 때). */
    private void abortFlingOnly() {
        removeCallbacks(flingTick);
        if (flinger != null && !flinger.isFinished()) flinger.abortAnimation();
    }

    /**
     * 관성 스크롤 — OverScroller 가 프레임마다 계산한 위치를 그대로 쓴다.
     * (computeScroll 에 기대지 않고 스스로 다음 프레임을 예약해 기기·렌더 경로에 상관없이 돈다)
     */
    private final Runnable flingTick = new Runnable() {
        @Override
        public void run() {
            if (flinger == null || !isAttachedToWindow()) return;
            if (!flinger.computeScrollOffset()) return;
            scroll.free = true;
            scroll.byPixels(flinger.getCurrY());
            if (panel != null) panel.top = scroll.top;
            invalidate();
            postOnAnimation(this);
        }
    };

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
        // 목록 본문만 그린다 — 스크롤로 윗줄이 반쯤 걸쳐도 머리줄(경로)을 덮지 않게.
        c.save();
        c.clipRect(0, headerH + 2, w, h);
        if (simple) {
            drawGrid(c, w, top, fm, cw, n);
        } else {
            drawList(c, w, top, fm, cw, n);
        }
        c.restore();

        // 빈 영역은 그대로 두고, 아래쪽 힌트
        if (n == 0) {
            pText.setColor(Dos.YELLOW);
            c.drawText(panel.searchMode ? "찾은 항목이 없습니다"
                            : (panel.recentMode ? "최근에 고친 파일이 없습니다" : "빈 폴더입니다"),
                    pad, headerH + 2 + rowH, pText);
        }
    }

    /** 자세히 보기 — 이름·크기·날짜 한 줄. 스크롤 오프셋만큼 위로 올려 그린다(v1.0.8). */
    private void drawList(Canvas c, int w, int top, Paint.FontMetrics fm, float cw, int n) {
        // "yy-MM-dd HH:mm" = 14칸, "<DIR>"/"38.4M" = 6칸
        float dateW = cw * 14.4f;
        float sizeW = cw * 6.4f;
        float dateX = w - pad - dateW;
        float sizeX = dateX - sizeW - cw * 0.7f;
        float nameX = pad + cw * 1.6f;
        float nameW = sizeX - nameX - cw * 0.6f;

        int off = Math.round(scroll.off);
        // 마지막 한 줄은 화면 밖으로 걸쳐 있을 수 있으므로 한 줄 더 그린다.
        for (int i = 0; i <= rowsVisible; i++) {
            int idx = scroll.top + i;
            if (idx >= n) break;
            Panel.Row r = panel.rows.get(idx);
            int y0 = headerH + 2 + i * rowH - off;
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

    /** 간단 보기 — 이름만, 위에서 아래로 채우고 옆 열로. 스크롤 오프셋은 모든 열에 같다. */
    private void drawGrid(Canvas c, int w, int top, Paint.FontMetrics fm, float cw, int n) {
        int rows = Math.max(1, rowsVisible);
        float colW = (w - pad * 2f) / Math.max(1, cols);
        int off = Math.round(scroll.off);
        for (int ci = 0; ci < cols; ci++) {
            float x0 = pad + ci * colW;
            float nameX = x0 + cw * 1.3f;
            float nameW = colW - cw * 1.9f;
            for (int ri = 0; ri <= rows; ri++) {
                int idx = scroll.top + ci * rows + ri;
                if (idx >= n) break;
                Panel.Row r = panel.rows.get(idx);
                int y0 = headerH + 2 + ri * rowH - off;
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
        if (velocities == null) velocities = VelocityTracker.obtain();
        velocities.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pinching = false;
                abortFlingOnly();
                dragging = true;
                dragged = false;
                downY = lastY = ev.getY();
                downX = ev.getX();
                if (listener != null) listener.onPanelActivate(this);
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (ev.getPointerCount() >= 2) {
                    pinching = true;
                    dragging = false;
                    dragged = false;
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
                if (dragging && ev.getPointerCount() == 1) {
                    float y = ev.getY();
                    if (!dragged
                            && (Math.abs(y - downY) > touchSlop
                            || Math.abs(ev.getX() - downX) > touchSlop)) {
                        dragged = true;
                    }
                    if (dragged) {
                        // 픽셀 단위로 부드럽게 — 손을 떼면 computeScroll 이 관성으로 이어 간다.
                        scroll.dragBy(y - lastY);
                        panel.top = scroll.top;
                        invalidate();
                    }
                    lastY = y;
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                // 손가락 하나가 떨어져도 아직 핀치 중 — 남은 손가락으로 탭이 되지 않게 한다.
                return true;

            case MotionEvent.ACTION_UP: {
                dragging = false;
                if (pinching) {
                    pinching = false;
                    dragged = false;
                    return true;
                }
                if (dragged) {
                    // 관성: 손을 떼는 속도로 OverScroller 를 굴린다 (위로 밀면 목록이 더 내려간다).
                    int vy = 0;
                    if (velocities != null) {
                        velocities.computeCurrentVelocity(1000, maxFling);
                        vy = (int) velocities.getYVelocity();
                    }
                    int start = Math.round(scroll.px());
                    int end = Math.max(0, (int) Math.ceil(scroll.maxPx()));
                    dragged = false;
                    if (Math.abs(vy) > touchSlop * 30 && start != end) {
                        // (startX, startY, velX, velY, minX, maxX, minY, maxY)
                        flinger.fling(0, start, 0, -vy, 0, 0, 0, end);
                        postOnAnimation(flingTick);
                    }
                    invalidate();
                    return true;
                }
                float y = ev.getY();
                if (y < headerH) {
                    // 머리줄(경로) 탭 = 이 패널 활성화만
                    if (listener != null) listener.onPanelActivate(this);
                    return true;
                }
                int rows = Math.max(1, rowsVisible);
                int row = scroll.rowAt(y, headerH + 2);
                if (row < 0 || row >= rows) return true;
                int idx;
                if (simple) {
                    float colW = (getWidth() - pad * 2f) / Math.max(1, cols);
                    int col = colW <= 0 ? 0 : (int) ((ev.getX() - pad) / colW);
                    if (col < 0) col = 0;
                    if (col >= cols) col = cols - 1;
                    idx = scroll.top + col * rows + row;
                } else {
                    idx = scroll.top + row;
                }
                if (idx < 0 || idx >= panel.rows.size()) return true;
                if (idx == panel.cursor) {
                    if (listener != null) listener.onPanelOpen(this);
                } else {
                    // 손으로 보던 위치는 그대로 두고 커서만 옮긴다 (줄이 튀지 않게).
                    panel.cursor = idx;
                    invalidate();
                    if (listener != null) listener.onPanelCursor(this);
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                pinching = false;
                dragging = false;
                dragged = false;
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }
}
