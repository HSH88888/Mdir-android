package com.hsh.mdir;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * [순서 변경] 창 (v1.0.22) — 툴바 단추를 **4열 버튼 격자**로 보여 주고,
 * 스마트폰 홈화면처럼 **손가락으로 끌어** 차례를 바꾼다.
 *
 *   ┌─ [순서 변경] ─────────────────────────────┐
 *   │ ▌늘 보이는 1열                      8칸  │
 *   │ [내장 ][외장 ][다운로드][사진 ]           │
 *   │ [문서 ][최근 파일][연결 ][파일 정보]      │
 *   │ ▌[∨] 접히는 부분                   16칸  │
 *   │ [사진파일][사진폴더][음악 ][음악파일]     │
 *   │ …  (4열 × 4줄)                             │
 *   │ ▌늘 보이는 2열 (보기)               7칸  │
 *   │ [자세히][간단 ][아이콘][가- ]             │
 *   │ [가+ ][아- ][아+ ][   ]                   │
 *   │ [기본 순서로]                     [닫기]   │
 *   └──────────────────────────────────────┘
 *
 * v1.0.21 — 칸을 누른 손가락이 `touchSlop` 넘게 움직이면 **곧바로**(길게 누르기 대기 없이) 들린다.
 * 손가락을 따라 떠 있는 미리보기(플로팅 타일)가 움직이고, 원래 칸은 어두운 빈 슬롯이 된다.
 * 손가락을 떼면 그때 한 번 {@link OnOrder} 로 알려 `bar_order`·`bar_zone_counts` 에 저장하고
 * 툴바를 다시 그린다. 끄는 동안에는 저장하지 않는다.
 *
 * v1.0.22 — **구역 사이를 자유롭게 넘나든다**. 구역 경계는 고정이 아니라 사용자가 정한
 * 칸 수(`counts` = `[1열, 접히는 부분, 보기 줄]`)이고, 손가락이 다른 구역의 칸 위나
 * 빈 구역 영역(또는 그 구역 머리말 아래)에 오면 곧바로 그 구역으로 소속이 바뀐다 —
 * {@link BarPrefs#moveAcrossZones} 가 칸 수를 옮기고 차례에 끼워 넣는다.
 * 머리말의 칸 수(`8칸`)와 4열 격자의 줄 수가 즉시 따라 바뀌고, 한 구역이 0칸이 되어도
 * `[이 구역으로 끌어다 놓기]` 빈 슬롯(1줄)을 그려 다시 채울 수 있게 한다.
 *
 * 칸들을 **직접 그리는 판**({@link Board})으로 바꾼 이유: 구역을 넘나들면 칸 수·줄 수가
 * 바뀌어 격자를 다시 짜야 하는데, 칸 View 를 지웠다 다시 만들면 그 View 가 받고 있던
 * 손가락 이벤트가 끊긴다. 판 하나가 그림·자리 계산·손가락을 모두 맡으면 끄는 도중에
 * 몇 번을 다시 짜도 이벤트가 이어진다. 격자가 창보다 길어지면 `ScrollView` 가 스크롤하고,
 * 칸을 잡은 채 창 위·아래 경계로 끌면 자동으로 스크롤한다(auto-scroll).
 *
 * 세로 화면(갤럭시 S25 411×800+dp)에서는 8줄 + 머리말 3 + 단추 줄이 스크롤 없이 한 창에 들어오도록
 * 타일 높이를 화면 높이에서 계산해 맞춘다(30~54dp).
 *
 * 창은 전체 화면 겹침 판(overlayHost)에 얹혀 화면 가운데 선다 — 툴바·[파일 정보]·키보드에
 * 가리거나 잘리지 않는다(v1.0.20 그대로).
 */
class BarOrderDialog {

    /** 격자 열 수 — 스마트폰 홈화면처럼 4열. */
    static final int COLUMNS = 4;

    /** 타일 사이 간격 (dp). */
    static final int GAP_DP = 4;

    /** 타일 높이의 하한·상한 (dp) — 좁은 화면에서도 손가락으로 잡히게, 넓은 화면에서 넘 크지 않게. */
    static final int TILE_MIN_DP = 30;
    static final int TILE_MAX_DP = 54;

    /** 구역 머리말 높이 (dp) — `▌늘 보이는 1열   8칸`. */
    static final int HEADER_DP = 22;

    /** 구역과 구역 사이 여백 (dp). */
    static final int ZONE_GAP_DP = 8;

    /** 칸 글자 크기 (sp). */
    static final float TILE_TEXT_SP = 11.5f;

    /** 머리말 글자 크기 (sp). */
    static final float HEADER_TEXT_SP = 11.5f;

    /** 칸을 잡고 창 위·아래 경계에 이만큼(px) 가까워지면 자동으로 스크롤한다. */
    static final int AUTO_SCROLL_EDGE_DP = 26;

    /** 자동 스크롤 한 걸음 (dp). */
    static final int AUTO_SCROLL_STEP_DP = 12;

    /** 순서와 구역 칸 수가 바뀔 때마다 온다 (놓은 순간·[기본 순서로]). */
    interface OnOrder {
        void onOrder(String[] order, int[] counts);
    }

    private final Activity activity;
    private final ViewGroup root;
    private final OnOrder cb;

    /** 한 줄기 차례 (길이 31) — 드래그할 때마다 이 배열이 그 자리에서 바뀐다. */
    private String[] order;
    /** 구역별 칸 수 `[1열, 접히는 부분, 보기 줄]` — 드래그할 때마다 이 배열이 바뀐다. */
    private int[] counts;

    private FrameLayout overlay;
    private TextView reset;
    private ScrollView scroll;
    private Board board;
    /** 손가락을 따라다니는 미리보기 — 겹침 판에 얹어 격자를 다시 짜도 끊기지 않는다. */
    private TextView preview;
    private int layerOriginX;
    private int layerOriginY;

    private BarOrderDialog(Activity a, ViewGroup root, OnOrder cb) {
        this.activity = a;
        this.root = root;
        this.cb = cb;
    }

    /** 창을 띄운다. `order`·`counts` 는 지금 툴바 차례와 구역 칸 수. */
    static BarOrderDialog show(Activity a, ViewGroup host, String[] order, int[] counts, OnOrder cb) {
        BarOrderDialog d = new BarOrderDialog(a, host, cb);
        d.build(order, counts);
        return d;
    }

    boolean isShowing() {
        return overlay != null && overlay.getParent() != null;
    }

    void dismiss() {
        endDrag(false);
        if (overlay != null) {
            if (overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            overlay = null;
        }
    }

    // ────────────────────────────────────────────── 창 만들기

    private void build(String[] start, int[] startCounts) {
        order = BarPrefs.normalizeOrder(start, startCounts);
        counts = BarPrefs.sanitizeCounts(startCounts, order.length);

        FrameLayout layer = new FrameLayout(activity);
        layer.setBackgroundColor(0x99000000);
        layer.setClickable(true);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Dos.box(activity, Dos.CYAN, Dos.BG, 1f));
        int pad = Dos.dp(activity, 8);
        box.setPadding(pad, pad, pad, pad);

        TextView t = Dos.label(activity, " [" + ToolBar.ORDER + "] — 툴바 단추 차례 바꾸기",
                Dos.BLACK, 12.5f);
        t.setBackground(Dos.solid(Dos.CURSOR_BG));
        t.setPadding(Dos.dp(activity, 4), Dos.dp(activity, 3), Dos.dp(activity, 4), Dos.dp(activity, 3));
        box.addView(t, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = Dos.label(activity,
                "칸을 끌어 1열 · [\u2228] 접히는 부분 · 보기 줄 어디로든 옮길 수 있습니다."
                        + " 다른 구역이나 빈 구역에 놓으면 그 구역으로 갑니다.",
                Dos.PALE, 10.5f);
        hint.setPadding(0, Dos.dp(activity, 5), 0, Dos.dp(activity, 4));
        box.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 화면 높이에서 타일 높이를 계산한다 — 세로 화면이면 8줄이 스크롤 없이 다 들어온다.
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int boxW = Math.min(screenW - Dos.dp(activity, 24), Dos.dp(activity, 400));
        int boxH = Math.min((int) (screenH * 0.82f), screenH - Dos.dp(activity, 24));
        int gridRows = 0;
        for (int z = 0; z < ToolBar.zoneCount(); z++) {
            gridRows += rowsOf(Math.max(1, counts[z]));
        }
        int tileH = tileHeight(activity, boxH, gridRows);

        // 칸 폭 — 상자 안쪽 폭에서 간격을 빼고 4로 나눈다.
        int inner = boxW - pad * 2;
        int tileW = (inner - Dos.dp(activity, GAP_DP) * (COLUMNS - 1)) / COLUMNS;

        // 구역 격자는 직접 그리는 판이 맡는다 — 손가락도 이 판이 받는다(칸을 다시 짜도 이벤트가 이어진다).
        board = new Board(activity, Math.max(1, tileW), Math.max(Dos.dp(activity, TILE_MIN_DP),
                Math.min(tileH, Dos.dp(activity, TILE_MAX_DP))));
        board.setModel(order, counts);
        board.setDrag(new Board.Drag() {
            public void onDragStart(int globalIndex) {
                showPreview(globalIndex);
            }

            public void onDragMove(float rawX, float rawY) {
                movePreview(rawX, rawY);
            }

            public void onDragEnd(boolean moved) {
                endDrag(moved);
            }
        });

        // 제목·안내는 그대로 두고, 격자만 스크롤한다 — 아래 단추 줄은 늘 보인다.
        scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(board, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        board.setScroll(scroll);
        box.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 아래 단추 줄 — [기본 순서로] [닫기]
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(0, Dos.dp(activity, 8), 0, 0);
        reset = Dos.key(activity, "기본 순서로", new Runnable() {
            public void run() {
                order = BarPrefs.resetOrder();
                counts = BarPrefs.defaultCounts(order.length);
                refresh();
                if (cb != null) cb.onOrder(order.clone(), counts.clone());
            }
        });
        TextView close = Dos.key(activity, "닫기", new Runnable() {
            public void run() {
                dismiss();
            }
        });
        for (TextView b : new TextView[]{reset, close}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.rightMargin = Dos.dp(activity, 4);
            foot.addView(b, blp);
        }
        box.addView(foot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(boxW, boxH, Gravity.CENTER);
        layer.addView(box, boxLp);
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = layer;

        refresh();
    }

    /** 이 칸 수가 4열에서 몇 줄이 되는가 — 8 → 2줄, 16 → 4줄, 7 → 2줄, 0 → 1줄(빈 슬롯). */
    static int rowsOf(int cells) {
        return BarOrderGeom.rowsOf(cells);
    }

    /**
     * 타일 높이(px) — 창 높이에서 제목·안내·머리말·단추 줄을 빼고 남는 자리를 줄 수로 나눈다.
     * 30dp 아래로는 줄이지 않고(손가락으로 잡히게), 54dp 위로는 키우지 않는다.
     */
    static int tileHeight(Activity a, int boxH, int rows) {
        int fixed = Dos.dp(a, 8) * 2          // 상자 안쪽 여백
                + Dos.dp(a, 22)               // 제목 줄
                + Dos.dp(a, 40)               // 안내 두 줄
                + Dos.dp(a, HEADER_DP) * ToolBar.zoneCount()   // 구역 머리말
                + Dos.dp(a, ZONE_GAP_DP) * ToolBar.zoneCount() // 구역 사이 여백
                + Dos.dp(a, 46);              // [기본 순서로]·[닫기]
        int spare = boxH - fixed - Dos.dp(a, GAP_DP) * rows;
        int h = rows > 0 ? spare / rows : Dos.dp(a, TILE_MAX_DP);
        return Math.max(Dos.dp(a, TILE_MIN_DP), Math.min(Dos.dp(a, TILE_MAX_DP), h));
    }

    // ────────────────────────────────────────────── 미리보기 (손가락을 따라다니는 타일)

    private void showPreview(int globalIndex) {
        if (globalIndex < 0 || globalIndex >= order.length) return;
        TextView v = Dos.label(activity, order[globalIndex], Dos.BLACK, TILE_TEXT_SP);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setBackground(Dos.box(activity, Dos.WHITE, Dos.CURSOR_BG, 2f));
        v.setAlpha(0.96f);
        v.setElevation(Dos.dp(activity, 10));
        overlay.addView(v, new FrameLayout.LayoutParams(board.tileW, board.tileH));
        preview = v;
        int[] loc = new int[2];
        overlay.getLocationOnScreen(loc);
        layerOriginX = loc[0];
        layerOriginY = loc[1];
    }

    /** 미리보기를 손가락 **위**에 띄운다 — 칸 가운데를 손가락이 가리지 않게. */
    private void movePreview(float rawX, float rawY) {
        if (preview == null) return;
        preview.setTranslationX(rawX - layerOriginX - preview.getWidth() / 2f);
        preview.setTranslationY(rawY - layerOriginY - preview.getHeight() * 0.8f);
    }

    private void endDrag(boolean notify) {
        if (preview != null) {
            if (preview.getParent() instanceof ViewGroup) {
                ((ViewGroup) preview.getParent()).removeView(preview);
            }
            preview = null;
        }
        refresh();
        if (notify && cb != null) cb.onOrder(order.clone(), counts.clone());
    }

    // ────────────────────────────────────────────── 다시 그리기

    private void refresh() {
        if (board != null) {
            board.setModel(order, counts);
            board.requestLayout();
            board.invalidate();
        }
        if (reset != null) {
            reset.setAlpha(BarPrefs.isDefault(order, counts) ? 0.45f : 1f);
        }
    }

    // ────────────────────────────────────────────── 4열 판 (직접 그린다)

    /**
     * 구역별 4열 격자를 **직접 그리는 판** (v1.0.22).
     *
     * 칸 View 를 만들지 않고 {@link #onDraw} 로 머리말·칸·빈 슬롯을 그리고,
     * {@link #onTouchEvent} 가 손가락을 받아 자리를 계산한다. 그래서 구역을 넘겨 칸 수·줄 수가
     * 바뀌어도(다시 짜도) 끄는 손가락이 끊기지 않는다.
     * 격자가 창보다 길면 부모 `ScrollView` 가 스크롤하고, 칸을 잡은 채 경계로 끌면 스스로 스크롤한다.
     */
    static final class Board extends View {

        /** 끄는 동안 창에 알리는 말 — 미리보기는 창이 겹침 판에 얹는다. */
        interface Drag {
            void onDragStart(int globalIndex);

            void onDragMove(float rawX, float rawY);

            void onDragEnd(boolean moved);
        }

        final int tileW;
        final int tileH;
        private final int gap;
        private final int headerH;
        private final int zoneGap;
        /** 자리 계산 — 창과 시험이 같은 계산을 쓴다(@link BarOrderGeom}). */
        private final BarOrderGeom.Geom geom;

        private String[] order = new String[0];
        private int[] counts = new int[ToolBar.zoneCount()];

        /** 줄 수만 따로 들고 있다(그리기·자리 계산이 매번 다시 낸다). */
        private final int[] zRows = new int[ToolBar.zoneCount()];
        private int contentH;

        private ScrollView scroll;
        private Drag drag;
        private final int touchSlop;

        /** 들고 있는 칸의 전체 차례 인덱스 (없으면 -1). */
        private int dragIdx = -1;
        private boolean dragging;
        private boolean moved;
        private int downZone = -1;
        private int downPos = -1;
        private float downX;
        private float downY;
        private float fingerX;
        private float fingerY;
        /** 지금 손가락이 가리키는 삽입 자리 — 넣을 곳을 밝은 세로선으로 보여 준다. */
        private int hoverZone = -1;
        private int hoverLocal = -1;

        private final Paint pFill = new Paint();
        private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);

        Board(Context c, int tileW, int tileH) {
            super(c);
            this.tileW = tileW;
            this.tileH = tileH;
            gap = Dos.dp(c, GAP_DP);
            headerH = Dos.dp(c, HEADER_DP);
            zoneGap = Dos.dp(c, ZONE_GAP_DP);
            geom = new BarOrderGeom.Geom(tileW, tileH, gap, headerH, zoneGap);
            touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
            pFill.setStyle(Paint.Style.FILL);
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeWidth(Math.max(1, Dos.dp(c, 1)));
            pText.setTypeface(Dos.mono());
            setFocusable(true);
        }

        void setModel(String[] order, int[] counts) {
            this.order = order;
            int len = order == null ? 0 : order.length;
            // 창과 **같은 배열**을 들고 움직인다 — 드래그한 칸 수가 그대로 저장값으로 돌아가야 한다
            this.counts = counts == null ? ToolBar.zoneCounts(null, len) : counts;
            calc();
        }

        void setScroll(ScrollView s) {
            scroll = s;
        }

        void setDrag(Drag d) {
            drag = d;
        }

        // ── 자리 계산

        /** 칸 수가 바뀌면 줄 수·전체 높이를 다시 낸다(자리 자체는 {@link BarOrderGeom} 이 낸다). */
        private void calc() {
            for (int z = 0; z < zRows.length; z++) {
                zRows[z] = BarOrderGeom.rowsOf(z < counts.length ? counts[z] : 0);
            }
            contentH = geom.contentHeight(counts);
        }

        int zoneTop(int z) {
            return geom.zoneTop(counts, z);
        }

        int zoneHeight(int z) {
            return geom.zoneHeight(counts, z);
        }

        private int cellX(int col) {
            return geom.cellX(col);
        }

        private int cellY(int z, int row) {
            return geom.cellY(counts, z, row);
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            calc();
            int w = MeasureSpec.getSize(wSpec);
            if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED) {
                w = BarOrderGeom.COLS * (tileW + gap) - gap;
            }
            setMeasuredDimension(w, contentH);
        }

        // ── 그리기

        @Override
        protected void onDraw(Canvas c) {
            calc();
            float sp = Dos.sp(getContext(), HEADER_TEXT_SP);
            for (int z = 0; z < counts.length; z++) {
                int n = counts[z];
                // 머리말 — ▌구역 이름 (왼쪽) · N칸 (오른쪽)
                pText.setTextAlign(Paint.Align.LEFT);
                pText.setTextSize(sp);
                pText.setColor(Dos.YELLOW);
                float base = zoneTop(z) + headerH - Dos.dp(getContext(), 5);
                c.drawText("\u258C" + ToolBar.zoneLabel(z), 0, base, pText);
                pText.setTextAlign(Paint.Align.RIGHT);
                pText.setColor(hoverZone == z && dragging ? Dos.WHITE : Dos.PALE);
                c.drawText(n + "칸", getWidth(), base, pText);

                if (n == 0) {
                    drawEmptyZone(c, z);
                } else {
                    int zStart = ToolBar.zoneStart(counts, z);
                    for (int i = 0; i < n; i++) {
                        int row = i / BarOrderGeom.COLS;
                        int col = i % BarOrderGeom.COLS;
                        int global = zStart + i;
                        drawTile(c, cellX(col), cellY(z, row),
                                order != null && global < order.length ? order[global] : "",
                                dragging && global == dragIdx);
                    }
                }
            }
            drawInsertCaret(c);
        }

        /** 한 칸 — 노란 1dp 테두리 상자에 단추 이름. 들고 있는 칸은 어두운 빈 슬롯. */
        private void drawTile(Canvas c, int x, int y, String label, boolean held) {
            int r = x + tileW;
            int b = y + tileH;
            if (held) {
                pFill.setColor(0x40000000);
                c.drawRect(x, y, r, b, pFill);
                pLine.setColor(Dos.PALE);
                c.drawRect(x, y, r, b, pLine);
                return;
            }
            pFill.setColor(Dos.BG);
            c.drawRect(x, y, r, b, pFill);
            pLine.setColor(Dos.YELLOW);
            c.drawRect(x, y, r, b, pLine);
            drawFitted(c, label, (x + r) / 2f, (y + b) / 2f, tileW - Dos.dp(getContext(), 6),
                    TILE_TEXT_SP, Dos.YELLOW);
        }

        /** 0칸이 된 구역 — 1줄 높이의 `[이 구역으로 끌어다 놓기]` 빈 슬롯(다시 채울 수 있게). */
        private void drawEmptyZone(Canvas c, int z) {
            int y = zoneTop(z) + headerH;
            int b = y + tileH;
            pFill.setColor(Dos.BG);
            c.drawRect(0, y, getWidth(), b, pFill);
            pLine.setColor(Dos.PALE);
            c.drawRect(0, y, getWidth(), b, pLine);
            boolean over = dragging && hoverZone == z;
            drawFitted(c, "\uC774 \uAD6C\uC5ED\uC73C\uB85C \uB04C\uC5B4\uB2E4 \uB193\uAE30",
                    getWidth() / 2f, (y + b) / 2f, getWidth() - Dos.dp(getContext(), 10),
                    HEADER_TEXT_SP, over ? Dos.WHITE : Dos.PALE);
        }

        /** 끄는 동안 넣을 자리 — 밝은 세로선 하나(들고 있는 칸 자리와 같으면 그리지 않는다). */
        private void drawInsertCaret(Canvas c) {
            if (!dragging || hoverZone < 0 || hoverLocal < 0) return;
            if (hoverZone >= counts.length) return;
            int n = counts[hoverZone];
            if (n <= 0) return;
            int heldLocal = dragIdx - ToolBar.zoneStart(counts, hoverZone);
            if (heldLocal == hoverLocal) return;       // 이미 어두운 빈 슬롯이 그 자리에 있다
            int local = Math.min(hoverLocal, n);
            int row = local / BarOrderGeom.COLS;
            int col = local % BarOrderGeom.COLS;
            if (row > zRows[hoverZone] - 1) row = zRows[hoverZone] - 1;
            int x = cellX(col) - gap / 2;
            if (x < 0) x = 0;
            int y = cellY(hoverZone, row);
            pFill.setColor(Dos.WHITE);
            c.drawRect(x, y, x + Math.max(2, Dos.dp(getContext(), 2)), y + tileH, pFill);
        }

        /** 칸 폭에 맞춰 글자를 줄여 가운데 그린다 — `사진폴더` 같은 네 글자도 잘리지 않게. */
        private void drawFitted(Canvas c, String s, float cx, float cy, int maxW, float baseSp, int color) {
            if (s == null || s.isEmpty()) return;
            pText.setTextAlign(Paint.Align.CENTER);
            float size = Dos.sp(getContext(), baseSp);
            pText.setTextSize(size);
            pText.setColor(color);
            float w = pText.measureText(s);
            if (w > maxW && w > 0f) {
                pText.setTextSize(Math.max(Dos.dp(getContext(), 7), size * maxW / w));
            }
            Paint.FontMetrics fm = pText.getFontMetrics();
            c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, pText);
        }

        // ── 손가락

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX();
            float y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    cancel();
                    downX = x;
                    downY = y;
                    fingerX = x;
                    fingerY = y;
                    int[] hit = tileAt(x, y);
                    if (hit == null) return false;     // 머리말·빈 자리 — 부모가 스크롤한다
                    downZone = hit[0];
                    downPos = hit[1];
                    // 칸 위에서 시작하면 스크롤이 먼저 가로채지 않게 한다 — 움직이면 곧바로 드래그
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }

                case MotionEvent.ACTION_MOVE: {
                    fingerX = x;
                    fingerY = y;
                    if (!dragging) {
                        float dx = x - downX;
                        float dy = y - downY;
                        if (dx * dx + dy * dy <= (float) touchSlop * touchSlop) return true;
                        dragging = true;
                        moved = false;
                        dragIdx = ToolBar.zoneStart(counts, downZone) + downPos;
                        hoverZone = downZone;
                        hoverLocal = downPos;
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        if (drag != null) drag.onDragStart(dragIdx);
                    }
                    apply(x, y);
                    autoScroll(y);
                    invalidate();
                    if (drag != null) drag.onDragMove(e.getRawX(), e.getRawY());
                    return true;
                }

                case MotionEvent.ACTION_UP: {
                    if (!dragging) {
                        cancel();
                        return true;
                    }
                    apply(x, y);
                    boolean wasMoved = moved;
                    dragging = false;
                    dragIdx = -1;
                    hoverZone = -1;
                    hoverLocal = -1;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    invalidate();
                    if (drag != null) drag.onDragEnd(wasMoved);
                    return true;
                }

                case MotionEvent.ACTION_CANCEL: {
                    boolean wasMoved = moved;
                    boolean wasDragging = dragging;
                    cancel();
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    invalidate();
                    if (wasDragging && wasMoved && drag != null) drag.onDragEnd(true);
                    return true;
                }

                default:
                    return true;
            }
        }

        private void cancel() {
            dragging = false;
            moved = false;
            dragIdx = -1;
            downZone = -1;
            downPos = -1;
            hoverZone = -1;
            hoverLocal = -1;
        }

        /** 손가락 자리로 끼워 넣기를 적용한다 — 같은 구역이든 다른 구역이든. */
        private void apply(float x, float y) {
            if (dragIdx < 0) return;
            int[] at = insertAt(x, y);
            if (at == null) return;
            hoverZone = at[0];
            hoverLocal = at[1];
            int before = dragIdx;
            int idx = BarPrefs.moveAcrossZones(order, counts, dragIdx, at[0], at[1]);
            if (idx >= 0) {
                if (idx != before) moved = true;
                dragIdx = idx;
                requestLayout();
            }
        }

        /** 창 위·아래 경계에 가까워지면 격자를 스스로 스크롤한다. */
        private void autoScroll(float y) {
            if (scroll == null) return;
            int edge = Dos.dp(getContext(), AUTO_SCROLL_EDGE_DP);
            int step = Dos.dp(getContext(), AUTO_SCROLL_STEP_DP);
            int top = scroll.getScrollY();
            int bottom = top + scroll.getHeight();
            if (y < top + edge) {
                scroll.scrollBy(0, -step);
            } else if (y > bottom - edge) {
                scroll.scrollBy(0, step);
            }
        }

        /** 이 자리에 있는 칸 — {구역, 그 구역 안 자리}, 없으면 null. */
        private int[] tileAt(float x, float y) {
            calc();
            return geom.tileAt(counts, x, y);
        }

        /**
         * 손가락 자리가 가리키는 **삽입 자리** — {구역, 그 구역 목록에서의 자리(0…칸 수)}.
         * 칸의 오른쪽 절반이면 그 칸 **다음**에 넣는다. 머리말·빈 구역 영역은 그 구역 맨 앞,
         * 마지막 구역 아래는 맨 끝에 넣는다.
         */
        private int[] insertAt(float x, float y) {
            calc();
            return geom.insertAt(counts, x, y);
        }
    }
}
