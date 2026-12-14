package com.hsh.mdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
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
 * · 아이콘 보기(v1.0.9): 도스 파란 테두리 타일 격자 — 사진·동영상은 실제 축소 그림,
 *   폴더·문서·ZIP·APK 는 레트로 도스 큰 아이콘, 아래에 파일 이름. 열 수는 [아-]/[아+] 또는 핀치로.
 *   그림은 화면에 보이는 타일만 뒤에서 읽어 LruCache 에 둔다(3,000장 폴더도 끊기지 않게).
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

        /** 아이콘 보기에서 핀치로 열 수가 바뀌었다 — 설정에 저장한다 (v1.0.9). */
        void onPanelIconCols(DirPanelView v, int cols);

        /**
         * 파일·폴더를 **길게 눌렀다** (v1.0.29) — 롱탭 메뉴를 띄운다(열기·복사·삭제·공유…).
         * `index` 는 그 항목의 목록 자리다. 키보드를 [없음] 으로 꺼 두어도 모든 조작이 된다.
         */
        void onPanelLongPress(DirPanelView v, int index);
    }

    /** 글자 크기 한계 (sp). */
    static final float MIN_SP = 9f;
    static final float MAX_SP = 27f;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 타일 그림 — 줄여 그릴 때 매끄럽게. */
    private final Paint pImg = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private Panel panel;
    private Listener listener;
    private boolean active;

    /** 이름만 다단 열로 보는 간단 보기. */
    private boolean simple;

    // v1.0.9 — 아이콘(격자) 보기 (v1.0.14 — 열 수는 처음에 화면 폭으로 자동)
    private boolean icons;
    /** 사용자가 정한 아이콘 열 수 — {@link IconGrid#AUTO}(0)이면 화면 폭으로 계산한다. */
    private int iconCols = IconGrid.AUTO;
    private float tileW = 1f;
    private float thumbH = 1f;
    /** 이름 영역 높이 — 두 줄 + 줄 사이 여백 (v1.0.16). */
    private float labelH;
    /** 이름 한 줄 높이 — 글자 크기와 줄 간격의 기준. */
    private float nameLineH;
    /** 타일 아래 이름 글자 크기 (px) — 목록 글자 크기(fontSp)를 따라간다 (v1.0.17). */
    private float iconNameSize = 1f;
    /** 이름 폭 재기 — pText 의 글자 폭으로 두 줄로 나눈다. */
    private final IconGrid.Width nameWidth = new IconGrid.Width() {
        @Override
        public float of(String s) {
            return pText.measureText(s);
        }
    };
    private float tileRowH = 1f;
    private float tileGap;
    /** 보이는 타일의 작은 그림 — 두 패널이 함께 쓴다. */
    private final ThumbCache thumbs;
    /** 그림을 아직 못 읽은 타일이 있는가 — 다 읽으면 다시 그린다. */
    private final ThumbCache.Ready thumbReady = new ThumbCache.Ready() {
        @Override
        public void onThumb(String path, Bitmap bmp) {
            invalidate();
        }
    };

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
    /** v1.0.29 — 길게 누르기 (롱탭 메뉴). */
    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            if (!dragging || pinching || dragged) return;
            if (listener == null || panel == null) return;
            int idx = indexAt(longPressX, longPressY);
            if (idx < 0) return;
            longFired = true;
            panel.cursor = idx;
            invalidate();
            listener.onPanelLongPress(DirPanelView.this, idx);
        }
    };
    private float longPressX;
    private float longPressY;
    /** 길게 누르기가 이미 불렸는가 — 손을 뗄 때 탭으로 또 열지 않게. */
    private boolean longFired;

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
        thumbs = ThumbCache.shared(c);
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
        measureCols();   // v1.0.14 — 항목 수가 바뀌면 간단 보기 열 수도 다시 고른다
        layoutRows();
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

    /** v1.0.9 — 아이콘(격자) 보기로 바꾼다. 간단 보기와는 함께 켜지지 않는다. */
    void setIcons(boolean on) {
        if (icons == on) return;
        icons = on;
        measureCols();
        layoutRows();
        scroll.reset();
        clampScroll();
        invalidate();
    }

    boolean isIcons() {
        return icons;
    }

    /** 아이콘 열 수 — {@link IconGrid#AUTO}(0)이면 자동, 아니면 2·3·4·5·6·8 중 가장 가까운 값. */
    void setIconCols(int cols) {
        int v = cols <= IconGrid.AUTO ? IconGrid.AUTO : IconGrid.clampCols(cols);
        if (v == iconCols) return;
        iconCols = v;
        if (icons) {
            measureCols();
            layoutRows();
            clampScroll();
            invalidate();
        }
    }

    /** 저장된(또는 고른) 열 수 — 0 이면 자동. */
    int iconCols() {
        return iconCols;
    }

    /** 지금 화면에 실제로 그리는 아이콘 열 수 — 자동이면 패널 폭으로 계산한 값. */
    int iconColsShown() {
        return IconGrid.resolveCols(iconCols, widthDp());
    }

    private float widthDp() {
        return getWidth() / getResources().getDisplayMetrics().density;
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

    /** 간단 보기에서 폭·항목 수·이름 길이에 맞춰 열 수를 고른다 (v1.0.14). */
    private void measureCols() {
        if (icons) {
            cols = Math.max(1, IconGrid.resolveCols(iconCols, widthDp()));
            return;
        }
        if (!simple) {
            cols = 1;
            return;
        }
        // 1칸 크게는 패널이 화면 폭을 다 쓰므로 열이 3~4개, 2패널은 절반 폭이라 2개.
        // v1.0.14 — 거기에 더해 항목 수(빈 열 방지)와 이름 길이(… 잘림 완화)를 본다.
        int rows = bodyRows();
        int n = panel == null ? 0 : panel.rows.size();
        cols = SimpleColumns.compute(widthDp(), n, rows, avgNameDp(Math.max(1, rows) * 2));
    }

    /** 목록 본문에 들어가는 줄 수 — 열 수와 상관없다 (글자 높이만 본다). */
    private int bodyRows() {
        int body = Math.max(0, getHeight() - headerH - Dos.dp(getContext(), 2));
        return Math.max(1, body / Math.max(1, rowH));
    }

    /**
     * 상위 항목들의 평균 이름 폭 (dp) — 간단 보기 열 수 계산에 쓴다 (v1.0.14).
     * 화면에 처음 보이는 분량만 재서, 긴 이름 몇 개가 전체를 좌우하지 않게 한다.
     */
    private float avgNameDp(int max) {
        if (panel == null || panel.rows.isEmpty() || max <= 0) return 0f;
        int n = Math.min(max, panel.rows.size());
        float sum = 0f;
        for (int i = 0; i < n; i++) {
            String nm = displayName(panel.rows.get(i));
            if (nm != null) sum += pText.measureText(nm);
        }
        return sum / Math.max(1, n) / getResources().getDisplayMetrics().density;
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
        if (icons) {
            tileGap = Dos.dp(getContext(), 2);
            tileW = IconGrid.tileW(getWidth(), pad, tileGap, Math.max(1, cols));
            // v1.0.17 — 타일 아래 이름도 [가-]/[가+]·핀치 글자 크기를 따라간다.
            //  (타일이 좁으면 타일 폭의 24% 를 상한으로 두어 두세 자만 들어가 깨지지 않게)
            iconNameSize = IconGrid.nameSize(textSize, tileW,
                    Dos.sp(getContext(), IconGrid.NAME_MIN_DP));
            nameLineH = IconGrid.nameLineH(iconNameSize);
            labelH = IconGrid.labelH(nameLineH);
            thumbH = IconGrid.thumbH(tileW);
            tileRowH = IconGrid.rowH(tileW, labelH, tileGap);
            rowsVisible = IconGrid.rowsVisible(body, tileRowH);
            return;
        }
        rowsVisible = Math.max(1, body / rowH);
    }

    private void clampScroll() {
        if (panel == null) return;
        int n = panel.rows.size();
        if (icons) {
            clampIconScroll(n);
            return;
        }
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

    /**
     * v1.0.9 — 아이콘 보기의 스크롤. ListScroll 을 **타일 한 줄** 단위로 쓴다(cols=1, rowH=타일 줄 높이).
     * 항목 번호는 `줄 × 열 + 칸`, panel.top 은 그 줄의 첫 항목 번호다.
     */
    private void clampIconScroll(int n) {
        int colsI = Math.max(1, cols);
        scroll.viewport(Math.max(1, rowsVisible), 1, Math.max(1, Math.round(tileRowH)));
        if (n <= 0) {
            panel.cursor = 0;
            panel.top = 0;
            scroll.reset();
            return;
        }
        scroll.setCount(Math.max(1, IconGrid.rowCount(n, colsI)));
        if (panel.cursor < 0) panel.cursor = 0;
        if (panel.cursor >= n) panel.cursor = n - 1;
        if (!scroll.free) {
            // 커서가 보이는 줄로 맞춘다 (키보드·명령으로 옮겼을 때).
            int first = IconGrid.firstRowFor(panel.cursor, scroll.top, rowsVisible, n, colsI);
            scroll.setTop(first);
        } else {
            // 손가락으로 밀어 보는 중 — 커서가 화면 밖에 나가도 되돌리지 않는다.
            scroll.clamp();
        }
        panel.top = IconGrid.firstOfRow(scroll.top, colsI);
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

    /** 검색·최근·미디어 목록이면 기준 폴더부터의 상대 경로로 보여 준다. */
    private String displayName(Panel.Row r) {
        String nm = r.display();
        if ((panel.searchMode || panel.scanMode()) && r.fromRoot != null) {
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
        } else if (panel.scanMode()) {
            right = panel.rows.size() + "개";
        }
        if (simple) right = panel.rows.size() + "개 " + cols + "열";
        if (icons) right = IconGrid.headLabel(panel.rows.size(), Math.max(1, cols));
        pText.setColor(active ? Dos.CYAN : Dos.DIM);
        pText.setTextAlign(Paint.Align.LEFT);
        String head;
        if (panel.searchMode) {
            head = panel.voiceLabel != null
                    ? "[\uD83C\uDFA4] \"" + panel.voiceLabel + "\""
                    : "F9 \"" + panel.searchPattern + "\"";
        } else if (panel.recentMode) {
            head = panel.recentFolders ? "[최근폴더] 최근에 바뀐 순" : "[최근 파일] 최근에 고친 순";
        } else if (panel.mediaKind != MediaScan.NONE) {
            head = MediaScan.title(panel.mediaKind, panel.mediaFolders);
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
        if (icons) {
            drawIcons(c, w, n, fm);
        } else if (simple) {
            drawGrid(c, w, top, fm, cw, n);
        } else {
            drawList(c, w, top, fm, cw, n);
        }
        c.restore();

        // 빈 영역은 그대로 두고, 아래쪽 힌트
        if (n == 0) {
            pText.setColor(Dos.YELLOW);
            c.drawText(panel.searchMode
                            ? (panel.voiceLabel != null ? "말로 찾은 항목이 없습니다" : "찾은 항목이 없습니다")
                            : (panel.recentMode ? (panel.recentFolders
                                    ? "최근에 바뀐 폴더가 없습니다" : "최근에 고친 파일이 없습니다")
                            : (panel.mediaKind != MediaScan.NONE
                            ? MediaScan.emptyText(panel.mediaKind, panel.mediaFolders)
                            : "빈 폴더입니다")),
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

    // ────────────────────────────────────────── 아이콘(격자) 보기 (v1.0.9)

    /**
     * 아이콘 보기 — 도스 테두리 타일 격자. 화면에 보이는 타일(+한 줄)만 그리고,
     * 사진·동영상은 뒤에서 읽은 작은 그림을, 나머지는 레트로 도스 아이콘을 그린다.
     */
    private void drawIcons(Canvas c, int w, int n, Paint.FontMetrics fm) {
        if (n <= 0) return;
        int colsI = Math.max(1, cols);
        int rowsAll = IconGrid.rowCount(n, colsI);
        int off = Math.round(scroll.off);
        int first = scroll.top;
        float bodyTop = headerH + 2;
        pText.setTextSize(iconNameSize);
        Paint.FontMetrics nfm = pText.getFontMetrics();
        for (int ri = 0; ri <= rowsVisible; ri++) {
            int row = first + ri;
            if (row < 0) continue;
            if (row >= rowsAll) break;
            float y0 = bodyTop + ri * tileRowH - off;
            if (y0 > getHeight()) break;
            if (y0 + tileRowH < bodyTop) continue;
            for (int ci = 0; ci < colsI; ci++) {
                int idx = IconGrid.index(row, ci, colsI, n);
                if (idx < 0) continue;
                Panel.Row row2 = panel.rows.get(idx);
                float x0 = pad + ci * (tileW + tileGap);
                drawTile(c, row2, idx == panel.cursor, panel.isMarked(row2), x0, y0, nfm);
            }
        }
        pText.setTextSize(textSize);
    }

    /** 타일 하나 — 테두리 · 그림 · 아래 이름. */
    private void drawTile(Canvas c, Panel.Row r, boolean cur, boolean marked,
                          float x0, float y0, Paint.FontMetrics fm) {
        RectF tile = new RectF(x0, y0, x0 + Math.max(1f, tileW - tileGap),
                y0 + Math.max(1f, tileRowH - tileGap));
        pFill.setColor(cur ? Dos.CURSOR_BG : Dos.BG);
        c.drawRect(tile, pFill);
        pLine.setColor(cur || marked ? Dos.YELLOW : Dos.CYAN);
        c.drawRect(tile, pLine);

        float inset = Math.max(1f, Dos.dp(getContext(), 1));
        RectF art = new RectF(tile.left + inset, tile.top + inset,
                tile.right - inset, tile.top + Math.max(1f, thumbH) - inset);

        String key = r.fullPath != null ? r.fullPath : r.name;
        Bitmap th = null;
        int tkind = MediaScan.T_NONE;
        if (!r.isDir && key != null) {
            // v1.0.12 — 사진·동영상뿐 아니라 APK 실제 아이콘·PDF 첫 장·음악 앨범 아트도 그린다.
            tkind = MediaScan.thumbKind(key);
            if (tkind != MediaScan.T_NONE) {
                th = thumbs.get(key);
                if (th == null) thumbs.request(key, tkind, thumbReady);
            }
        }
        if (th != null && !th.isRecycled()) {
            // 사진·동영상·PDF·앨범 아트는 채우고, APK 아이콘은 비율을 지켜 여백을 두고 가운데로.
            if (tkind == MediaScan.T_APK) {
                drawFit(c, th, art);
            } else {
                drawCover(c, th, art);
            }
            if (tkind == MediaScan.T_VIDEO) drawPlayMark(c, art);
        } else {
            drawDosIcon(c, r, art);
        }

        // 아래 파일 이름 — 두 줄까지, 가운데, 둘째 줄도 넘치면 … (v1.0.16)
        String name = displayName(r);
        if (name != null && name.endsWith("\\")) name = name.substring(0, name.length() - 1);
        float nameMaxW = Math.max(1f, tile.width() - Dos.dp(getContext(), 4));
        String[] lines = IconGrid.wrapName(name == null ? "" : name, nameMaxW, nameWidth);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(cur ? Dos.BLACK : (marked ? Dos.YELLOW : (r.isDir ? Dos.PALE : Dos.WHITE)));
        float nameTop = tile.top + Math.max(1f, thumbH);
        float metricsH = fm.descent - fm.ascent;
        for (int k = 0; k < lines.length; k++) {
            if (lines[k] == null || lines[k].length() == 0) continue;
            float baseline = nameTop + IconGrid.lineTop(nameLineH, k)
                    + (nameLineH - metricsH) / 2f - fm.ascent;
            c.drawText(lines[k], tile.centerX(), baseline, pText);
        }
        pText.setTextAlign(Paint.Align.LEFT);
    }

    /** 그림을 타일 안에 꽉 채운다 (가운데 기준으로 잘라 그린다). */
    private void drawCover(Canvas c, Bitmap b, RectF dst) {
        float bw = b.getWidth();
        float bh = b.getHeight();
        if (bw <= 0f || bh <= 0f || dst.width() <= 0f || dst.height() <= 0f) return;
        float k = Math.max(dst.width() / bw, dst.height() / bh);
        float sw = dst.width() / k;
        float sh = dst.height() / k;
        float sx = (bw - sw) / 2f;
        float sy = (bh - sh) / 2f;
        int save = c.save();
        c.clipRect(dst);
        c.drawBitmap(b, new android.graphics.Rect((int) sx, (int) sy, (int) (sx + sw), (int) (sy + sh)), dst, pImg);
        c.restoreToCount(save);
    }

    /**
     * 그림을 타일 안에 비율 그대로 넣는다 — APK 아이콘처럼 테두리를 자르면 안 되는 것에 쓴다 (v1.0.12).
     * 사방에 작은 여백(dp 3)을 두고 가운데 맞춤.
     */
    private void drawFit(Canvas c, Bitmap b, RectF dst) {
        float bw = b.getWidth();
        float bh = b.getHeight();
        if (bw <= 0f || bh <= 0f) return;
        float m = Dos.dp(getContext(), 3);
        float aw = dst.width() - m * 2f;
        float ah = dst.height() - m * 2f;
        if (aw <= 1f || ah <= 1f) {
            aw = dst.width();
            ah = dst.height();
        }
        float k = Math.min(aw / bw, ah / bh);
        float dw = bw * k;
        float dh = bh * k;
        RectF at = new RectF(dst.centerX() - dw / 2f, dst.centerY() - dh / 2f,
                dst.centerX() + dw / 2f, dst.centerY() + dh / 2f);
        c.drawBitmap(b, null, at, pImg);
    }

    /** 동영상 타일 위에 재생 표시(▶). */
    private void drawPlayMark(Canvas c, RectF area) {
        float s = Math.min(area.width(), area.height()) * 0.22f;
        float cx = area.centerX();
        float cy = area.centerY();
        pFill.setColor(0x99000000);
        c.drawCircle(cx, cy, s, pFill);
        Path tri = new Path();
        tri.moveTo(cx - s * 0.30f, cy - s * 0.45f);
        tri.lineTo(cx + s * 0.48f, cy);
        tri.lineTo(cx - s * 0.30f, cy + s * 0.45f);
        tri.close();
        pFill.setColor(Dos.WHITE);
        c.drawPath(tri, pFill);
    }

    /** 레트로 도스 큰 아이콘 — 폴더·`..`·문서·ZIP·APK·동영상·사진. */
    private void drawDosIcon(Canvas c, Panel.Row r, RectF art) {
        float side = Math.min(art.width(), art.height()) * 0.66f;
        if (side < 6f) return;
        float cx = art.centerX();
        float cy = art.centerY();
        float l = cx - side / 2f;
        float t = cy - side * 0.38f;
        float b = t + side * 0.76f;
        float rr = l + side;
        String ext = r.ext != null && r.ext.length() > 0 ? r.ext
                : MediaRule.extOf(r.fullPath == null ? r.name : r.fullPath);
        if (ext == null) ext = "";

        if (r.isDir) {
            // 노란 폴더 — 탭이 위 왼쪽에 달린 도스 폴더
            pFill.setColor(Dos.YELLOW);
            c.drawRect(l, t + side * 0.14f, rr, b, pFill);
            c.drawRect(l, t + side * 0.02f, l + side * 0.48f, t + side * 0.18f, pFill);
            pLine.setColor(Dos.BG);
            c.drawRect(l, t + side * 0.14f, rr, b, pLine);
            if (r.parent) {
                // `..` — 위로 가는 화살표
                pFill.setColor(Dos.BG);
                Path up = new Path();
                float ax = cx;
                float ay = t + side * 0.34f;
                up.moveTo(ax, ay);
                up.lineTo(ax + side * 0.20f, ay + side * 0.20f);
                up.lineTo(ax + side * 0.07f, ay + side * 0.20f);
                up.lineTo(ax + side * 0.07f, ay + side * 0.36f);
                up.lineTo(ax - side * 0.07f, ay + side * 0.36f);
                up.lineTo(ax - side * 0.07f, ay + side * 0.20f);
                up.lineTo(ax - side * 0.20f, ay + side * 0.20f);
                up.close();
                c.drawPath(up, pFill);
            }
            return;
        }

        // 종이 — 흰 바탕 + 접힌 모서리, 가운데에 확장자 글자
        float pl = l + side * 0.12f;
        float pr = rr - side * 0.12f;
        float pt = t + side * 0.02f;
        float pb = b - side * 0.02f;
        pFill.setColor(Dos.WHITE);
        c.drawRect(pl, pt, pr, pb, pFill);
        pLine.setColor(Dos.BG);
        c.drawRect(pl, pt, pr, pb, pLine);
        float fold = side * 0.20f;
        pFill.setColor(Dos.BG);
        Path corner = new Path();
        corner.moveTo(pr - fold, pt);
        corner.lineTo(pr, pt + fold);
        corner.lineTo(pr - fold, pt + fold);
        corner.close();
        c.drawPath(corner, pFill);

        String tag;
        if ("zip".equalsIgnoreCase(ext)) tag = "ZIP";
        else if ("apk".equalsIgnoreCase(ext)) tag = "APK";
        else if (MediaRule.isVideo(r.fullPath == null ? r.name : r.fullPath)) tag = "▶";
        else if (ext.length() == 0) tag = "?";
        else tag = ext.length() > 4 ? ext.substring(0, 4) : ext;
        tag = tag.toUpperCase(java.util.Locale.ROOT);

        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(Dos.BG);
        pText.setTextSize(side * (tag.length() > 2 ? 0.22f : 0.28f));
        c.drawText(tag, (pl + pr) / 2f, pb - fold * 0.55f, pText);
        pText.setTextSize(iconNameSize);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ────────────────────────────────────────── 손가락

    private float span(MotionEvent ev) {
        if (ev.getPointerCount() < 2) return 0f;
        float dx = ev.getX(0) - ev.getX(1);
        float dy = ev.getY(0) - ev.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    /**
     * 화면 좌표 (x, y) 가 몇 번째 항목인가 (v1.0.29) — 롱탭 메뉴가 그 항목을 집는다.
     * 머리줄·빈 자리·범위 밖이면 -1. 탭 처리(ACTION_UP)와 같은 계산을 쓴다.
     */
    int indexAt(float x, float y) {
        if (panel == null) return -1;
        int n = panel.rows.size();
        if (n == 0) return -1;
        if (y < headerH) return -1;
        int idx;
        if (icons) {
            float bodyTop = headerH + 2;
            int rowRel = (int) Math.floor((y - bodyTop + scroll.off) / Math.max(1f, tileRowH));
            int row = scroll.top + rowRel;
            int col = (int) ((x - pad) / Math.max(1f, tileW + tileGap));
            if (col < 0) col = 0;
            int colsI = Math.max(1, cols);
            if (col >= colsI) col = colsI - 1;
            idx = IconGrid.index(row, col, colsI, n);
        } else {
            int rows = Math.max(1, rowsVisible);
            int row = scroll.rowAt(y, headerH + 2);
            if (row < 0 || row >= rows) return -1;
            if (simple) {
                float colW = (getWidth() - pad * 2f) / Math.max(1, cols);
                int col = colW <= 0 ? 0 : (int) ((x - pad) / colW);
                if (col < 0) col = 0;
                if (col >= cols) col = cols - 1;
                idx = scroll.top + col * rows + row;
            } else {
                idx = scroll.top + row;
            }
        }
        if (idx < 0 || idx >= n) return -1;
        return idx;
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
                longFired = false;
                downY = lastY = ev.getY();
                downX = ev.getX();
                longPressX = ev.getX();
                longPressY = ev.getY();
                // v1.0.29 — 손을 떼지 않고 그 자리에 머물면 롱탭 메뉴.
                removeCallbacks(longPress);
                postDelayed(longPress, android.view.ViewConfiguration.getLongPressTimeout());
                if (listener != null) listener.onPanelActivate(this);
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(longPress);
                if (ev.getPointerCount() >= 2) {
                    pinching = true;
                    dragging = false;
                    dragged = false;
                    pinchDist0 = Math.max(1f, span(ev));
                    // 아이콘 보기에서는 두 손가락이 열 수를 바꾸고(v1.0.9), 그 밖에는 글자 크기.
                    pinchBaseSp = textSp;
                    if (listener != null) listener.onPanelActivate(this);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (pinching && ev.getPointerCount() >= 2) {
                    float d = span(ev);
                    if (d > 1f) {
                        if (icons) {
                            // 벌리면 타일이 커지고(열 줄임), 오므리면 작아진다(열 늘림).
                            // v1.0.14 — 자동 열 수일 때는 지금 화면에 그린 열 수에서 한 칸씩.
                            final int curCols = Math.max(1, cols);
                            if (d / pinchDist0 > 1.30f) {
                                int c = IconGrid.zoom(curCols, -1);
                                pinchDist0 = d;
                                if (c != curCols) {
                                    setIconCols(c);
                                    if (listener != null) listener.onPanelIconCols(this, c);
                                }
                            } else if (d / pinchDist0 < 0.77f) {
                                int c = IconGrid.zoom(curCols, 1);
                                pinchDist0 = d;
                                if (c != curCols) {
                                    setIconCols(c);
                                    if (listener != null) listener.onPanelIconCols(this, c);
                                }
                            }
                        } else {
                            float sp = clampSp(pinchBaseSp * (d / pinchDist0));
                            if (listener != null) listener.onPanelZoom(this, sp);
                        }
                    }
                    return true;
                }
                if (dragging && ev.getPointerCount() == 1) {
                    float y = ev.getY();
                    if (!dragged
                            && (Math.abs(y - downY) > touchSlop
                            || Math.abs(ev.getX() - downX) > touchSlop)) {
                        dragged = true;
                        removeCallbacks(longPress);       // v1.0.29 — 스크롤이면 롱탭 취소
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
                removeCallbacks(longPress);
                if (longFired) {          // v1.0.29 — 롱탭 메뉴가 열렸으면 탭으로 처리하지 않는다
                    longFired = false;
                    dragged = false;
                    pinching = false;
                    return true;
                }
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
                if (icons) {
                    // 아이콘 보기 — 타일 하나를 짚었는가 (v1.0.9)
                    float bodyTop = headerH + 2;
                    int rowRel = (int) Math.floor((y - bodyTop + scroll.off) / Math.max(1f, tileRowH));
                    int row = scroll.top + rowRel;
                    int col = (int) ((ev.getX() - pad) / Math.max(1f, tileW + tileGap));
                    if (col < 0) col = 0;
                    int colsI = Math.max(1, cols);
                    if (col >= colsI) col = colsI - 1;
                    int idxi = IconGrid.index(row, col, colsI, panel.rows.size());
                    if (idxi < 0) return true;
                    if (idxi == panel.cursor) {
                        if (listener != null) listener.onPanelOpen(this);
                    } else {
                        panel.cursor = idxi;
                        invalidate();
                        if (listener != null) listener.onPanelCursor(this);
                    }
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
                longFired = false;
                removeCallbacks(longPress);
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }
}
