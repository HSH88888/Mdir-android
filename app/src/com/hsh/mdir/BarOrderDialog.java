package com.hsh.mdir;

import android.app.Activity;
import android.graphics.Rect;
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
 * [순서 변경] 창 (v1.0.21) — 툴바 단추를 **4열 버튼 격자**로 보여 주고,
 * 스마트폰 홈화면처럼 **손가락으로 끌어** 차례를 바꾼다.
 *
 *   ┌─ [순서 변경] ─────────────────────────────┐
 *   │ ▌늘 보이는 1열                             │
 *   │ [내장 ][외장 ][다운로드][사진 ]           │
 *   │ [문서 ][최근 파일][연결 ][파일 정보]      │
 *   │ ▌[∨] 접히는 부분                          │
 *   │ [사진파일][사진폴더][음악 ][음악파일]     │
 *   │ …  (4열 × 4줄)                             │
 *   │ ▌늘 보이는 2열 (보기)                     │
 *   │ [자세히][간단 ][아이콘][가- ]             │
 *   │ [가+ ][아- ][아+ ][   ]                   │
 *   │ [기본 순서로]                     [닫기]   │
 *   └──────────────────────────────────────┘
 *
 * v1.0.19 의 세로 1열 목록과 [▲]·[▼] 단추는 **없앴다**. 대신
 *   · 칸을 누른 손가락이 `touchSlop` 넘게 움직이면 **곧바로**(길게 누르기 대기 없이) 들린다 —
 *     손가락을 따라 떠 있는 미리보기(플로팅 타일)가 움직이고, 원래 칸은 어두운 빈 슬롯이 된다.
 *   · 손가락이 **같은 구역**의 다른 칸 위로 오면 그 자리에서 바로
 *     {@link BarPrefs#moveTo} 로 끼워 넣어 순서를 바꾸고 격자를 다시 배치한다(나머지가 밀려난다).
 *   · 손가락을 떼면 그때 한 번 {@link OnOrder} 로 알려 `bar_order` 에 저장하고 툴바를 다시 그린다.
 *     그래서 끄는 동안에는 저장하지 않고(잦은 저장 없이), 놓는 순간 한 번만 남긴다.
 *
 * 구역(늘 보이는 1열 8칸 · [∨] 접히는 부분 16칸 · 보기 줄 7칸)은 격자 안에서 머리말로 나뉘고,
 * **구역을 넘는 이동은 막는다** — 툴바에서 자리가 3줄로 고정되어 있기 때문이다.
 *
 * 세로 화면(갤럭시 S25 411×800+dp)에서는 8줄 + 머리말 3 + 단추 줄이 스크롤 없이 한 창에 들어오도록
 * 타일 높이를 화면 높이에서 계산해 맞춘다(34~54dp). 화면이 아주 낮은 가로 화면에서만 ScrollView 가
 * 스크롤되고, 타일을 잡는 순간 `requestDisallowInterceptTouchEvent(true)` 로 스크롤 간섭을 막는다.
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

    /** 순서가 바뀔 때마다 새 순서가 온다 (이미 저장·정규화된 차례). */
    interface OnOrder {
        void onOrder(String[] order);
    }

    private final Activity activity;
    private final ViewGroup root;
    private final OnOrder cb;
    private String[] order;
    private FrameLayout overlay;
    private TextView reset;
    private ScrollView scroll;

    /** 구역마다의 칸 — `tiles[zone][pos]`. 칸 수는 그 구역 단추 수와 같다. */
    private TextView[][] tiles;
    /** 구역마다 그 구역이 전체 차례에서 시작하는 자리(정규화된 차례 기준). */
    private int[] zoneBase;
    /** 끄는 동안 칸들의 화면 자리 — 들 때 한 번만 재 둔다(격자는 끄는 동안 움직이지 않는다). */
    private Rect[] dragRects;

    // ── 지금 끌고 있는 칸 (없으면 zone < 0)
    private int dragZone = -1;
    private int dragPos = -1;
    private boolean dragMoved;
    private View dragPreview;
    private int touchSlop;
    private float downRawX;
    private float downRawY;
    private int layerOriginX;
    private int layerOriginY;
    private int tileW;
    private int tileH;

    private BarOrderDialog(Activity a, ViewGroup root, OnOrder cb) {
        this.activity = a;
        this.root = root;
        this.cb = cb;
    }

    /** 창을 띄운다. `order` 는 지금 툴바 차례. */
    static BarOrderDialog show(Activity a, ViewGroup host, String[] order, OnOrder cb) {
        BarOrderDialog d = new BarOrderDialog(a, host, cb);
        d.build(order);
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

    private void build(String[] start) {
        order = BarPrefs.normalizeOrder(start);
        int zones = ToolBar.zoneCount();
        zoneBase = new int[zones];
        tiles = new TextView[zones][];
        for (int z = 0; z < zones; z++) {
            zoneBase[z] = ToolBar.zoneStart(z);
            tiles[z] = new TextView[ToolBar.zone(z).length];
        }

        touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();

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
                "단추를 손가락으로 끌어 다른 칸에 놓으면 그 자리로 옮겨집니다."
                        + " 같은 구역 안에서만 움직이고, 놓는 순간 저장됩니다.",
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
        for (int z = 0; z < zones; z++) gridRows += rowsOf(tiles[z].length);
        tileH = tileHeight(activity, boxH, gridRows);

        // 칸 폭 — 상자 안쪽 폭에서 간격을 빼고 4로 나눈다.
        int inner = boxW - pad * 2;
        tileW = (inner - Dos.dp(activity, GAP_DP) * (COLUMNS - 1)) / COLUMNS;

        // 구역마다 머리말 + 4열 격자
        LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int z = 0; z < zones; z++) {
            TextView head = Dos.label(activity, "\u258C" + ToolBar.zoneLabel(z)
                    + "  " + tiles[z].length + "칸", Dos.YELLOW, 11.5f);
            head.setPadding(0, Dos.dp(activity, 6), 0, Dos.dp(activity, 2));
            grid.addView(head, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int rows = rowsOf(tiles[z].length);
            for (int r = 0; r < rows; r++) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, 0, 0, Dos.dp(activity, GAP_DP));
                for (int c = 0; c < COLUMNS; c++) {
                    int pos = r * COLUMNS + c;
                    TextView cell;
                    if (pos < tiles[z].length) {
                        cell = buildTile(z, pos);
                        tiles[z][pos] = cell;
                    } else {
                        cell = new TextView(activity);       // 마지막 줄의 빈 칸 — 자리만 차지한다
                        cell.setVisibility(View.INVISIBLE);
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            Math.max(0, tileW), Math.max(Dos.dp(activity, TILE_MIN_DP),
                            Math.min(tileH, Dos.dp(activity, TILE_MAX_DP))));
                    if (c < COLUMNS - 1) lp.rightMargin = Dos.dp(activity, GAP_DP);
                    row.addView(cell, lp);
                }
                grid.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }

        // 제목·안내는 그대로 두고, 격자만 스크롤한다 — 아래 단추 줄은 늘 보인다.
        scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(grid, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 아래 단추 줄 — [기본 순서로] [닫기]
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(0, Dos.dp(activity, 8), 0, 0);
        reset = Dos.key(activity, "기본 순서로", new Runnable() {
            public void run() {
                order = BarPrefs.resetOrder();
                refresh();
                if (cb != null) cb.onOrder(order.clone());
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

    /** 이 칸 수가 4열에서 몇 줄이 되는가 — 8 → 2줄, 16 → 4줄, 7 → 2줄. */
    static int rowsOf(int cells) {
        return (cells + COLUMNS - 1) / COLUMNS;
    }

    /**
     * 타일 높이(px) — 창 높이에서 제목·안내·머리말·단추 줄을 빼고 남는 자리를 줄 수로 나눈다.
     * 34dp 아래로는 줄이지 않고(손가락으로 잡히게), 54dp 위로는 키우지 않는다.
     */
    static int tileHeight(Activity a, int boxH, int rows) {
        int fixed = Dos.dp(a, 8) * 2          // 상자 안쪽 여백
                + Dos.dp(a, 22)               // 제목 줄
                + Dos.dp(a, 40)               // 안내 두 줄
                + Dos.dp(a, 24) * ToolBar.zoneCount()   // 구역 머리말
                + Dos.dp(a, 46);              // [기본 순서로]·[닫기]
        int spare = boxH - fixed - Dos.dp(a, GAP_DP) * rows;
        int h = rows > 0 ? spare / rows : Dos.dp(a, TILE_MAX_DP);
        return Math.max(Dos.dp(a, TILE_MIN_DP), Math.min(Dos.dp(a, TILE_MAX_DP), h));
    }

    /** 칸 하나 — 테두리 상자에 단추 이름. 손가락으로 끌 수 있다. */
    private TextView buildTile(final int zone, final int pos) {
        TextView cell = Dos.label(activity, "", Dos.YELLOW, 11.5f);
        cell.setGravity(Gravity.CENTER);
        cell.setSingleLine(true);
        cell.setBackground(Dos.box(activity, Dos.YELLOW, Dos.BG, 1f));
        cell.setPadding(Dos.dp(activity, 2), 0, Dos.dp(activity, 2), 0);
        cell.setClickable(true);
        cell.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                return onTileTouch(zone, pos, v, e);
            }
        });
        return cell;
    }

    // ────────────────────────────────────────────── 손가락 드래그 앤 드롭

    /**
     * 칸 하나의 손가락 — 누르면 잡을 준비만 하고, `touchSlop` 넘게 움직이는 순간 곧바로 든다.
     * 든 뒤에는 손가락이 같은 구역의 다른 칸 위로 오는 대로 순서를 바꾸고, 떼면 한 번 저장한다.
     */
    private boolean onTileTouch(int zone, int pos, View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (dragZone >= 0) return true;             // 이미 끌고 있으면 새로 잡지 않는다
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                // 격자 위에서는 스크롤이 먼저 가로채지 않게 한다 — 움직이면 곧바로 드래그이기 때문
                v.getParent().requestDisallowInterceptTouchEvent(true);
                v.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (dragZone < 0) {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (dx * dx + dy * dy <= (float) touchSlop * touchSlop) return true;
                    v.setPressed(false);
                    startDrag(zone, pos);
                }
                if (dragZone >= 0) followAndReorder(e);
                return true;

            case MotionEvent.ACTION_UP:
                v.setPressed(false);
                if (dragZone < 0) return true;              // 그냥 탭 — 바뀌는 것 없음
                followAndReorder(e);
                endDrag(true);
                return true;

            case MotionEvent.ACTION_CANCEL:
                v.setPressed(false);
                endDrag(false);
                return true;

            default:
                return true;
        }
    }

    /** 칸을 든다 — 어두운 빈 슬롯 + 손가락을 따라다니는 미리보기. */
    private void startDrag(int zone, int pos) {
        TextView tile = tiles[zone][pos];
        if (tile.getWidth() <= 0 || tile.getHeight() <= 0) return;   // 아직 자리가 안 잡혔으면 들지 않는다
        dragZone = zone;
        dragPos = pos;
        dragMoved = false;

        // 칸 자리를 한 번만 재 둔다 — 다시 그려도 칸은 제자리라서 좌표가 그대로다
        dragRects = new Rect[tiles[zone].length];
        int[] loc = new int[2];
        for (int i = 0; i < dragRects.length; i++) {
            TextView c = tiles[zone][i];
            c.getLocationOnScreen(loc);
            dragRects[i] = new Rect(loc[0], loc[1], loc[0] + c.getWidth(), loc[1] + c.getHeight());
        }
        refresh();

        overlay.getLocationOnScreen(loc);
        layerOriginX = loc[0];
        layerOriginY = loc[1];

        TextView preview = Dos.label(activity, order[zoneBase[zone] + pos], Dos.BLACK, 11.5f);
        preview.setGravity(Gravity.CENTER);
        preview.setSingleLine(true);
        preview.setBackground(Dos.box(activity, Dos.WHITE, Dos.CURSOR_BG, 2f));
        preview.setAlpha(0.96f);
        preview.setElevation(Dos.dp(activity, 10));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.max(1, tile.getWidth()), Math.max(1, tile.getHeight()));
        overlay.addView(preview, lp);
        dragPreview = preview;

        tile.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    /** 손가락을 따라 미리보기를 옮기고, 다른 칸 위로 오면 그 자리로 끼워 넣는다. */
    private void followAndReorder(MotionEvent e) {
        float rawX = e.getRawX();
        float rawY = e.getRawY();
        if (dragPreview != null) {
            dragPreview.setTranslationX(Dos.dp(activity, 4) + rawX - layerOriginX
                    - dragPreview.getWidth() / 2f);
            dragPreview.setTranslationY(Dos.dp(activity, 16) + rawY - layerOriginY
                    - dragPreview.getHeight() / 2f);
        }
        int pos = posUnder(rawX, rawY);
        if (pos < 0 || pos == dragPos) return;
        // 같은 구역의 다른 칸 — 그 자리에 끼워 넣고 나머지를 한 칸씩 민다
        if (BarPrefs.moveTo(order, zoneBase[dragZone] + dragPos, zoneBase[dragZone] + pos)) {
            dragPos = pos;
            dragMoved = true;
            refresh();
        }
    }

    /** 그 화면 좌표가 지금 구역의 몇 번째 칸 위인가 — 아니면 -1. */
    private int posUnder(float rawX, float rawY) {
        if (dragZone < 0 || dragRects == null) return -1;
        for (int i = 0; i < dragRects.length; i++) {
            if (dragRects[i] != null && dragRects[i].contains((int) rawX, (int) rawY)) return i;
        }
        return -1;
    }

    /** 손을 뗀다 — 미리보기를 거두고, 움직였으면 한 번만 저장을 알린다. */
    private void endDrag(boolean notify) {
        boolean moved = dragMoved;
        if (dragPreview != null) {
            if (dragPreview.getParent() instanceof ViewGroup) {
                ((ViewGroup) dragPreview.getParent()).removeView(dragPreview);
            }
            dragPreview = null;
        }
        dragMoved = false;
        dragZone = -1;
        dragPos = -1;
        dragRects = null;
        refresh();
        if (notify && moved && cb != null) cb.onOrder(order.clone());
    }

    // ────────────────────────────────────────────── 다시 그리기

    /** 지금 차례를 칸에 다시 새긴다 — 든 칸은 어두운 빈 슬롯, 나머지는 이름. */
    private void refresh() {
        for (int z = 0; z < tiles.length; z++) {
            for (int pos = 0; pos < tiles[z].length; pos++) {
                TextView cell = tiles[z][pos];
                if (cell == null) continue;
                boolean held = z == dragZone && pos == dragPos;
                cell.setText(held ? "" : order[zoneBase[z] + pos]);
                if (held) {
                    cell.setTextColor(Dos.PALE);
                    cell.setBackground(Dos.box(activity, Dos.PALE, 0x40000000, 1f));
                } else {
                    cell.setTextColor(Dos.YELLOW);
                    cell.setBackground(Dos.box(activity, Dos.YELLOW, Dos.BG, 1f));
                }
                cell.setPressed(false);
            }
        }
        if (reset != null) {
            boolean def = BarPrefs.isDefaultOrder(order);
            reset.setAlpha(def ? 0.45f : 1f);
        }
    }
}
