package com.hsh.mdir;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * [순서 변경] 창 (v1.0.19 · 3구역 v1.0.20) — 툴바 단추의 차례를 [▲]·[▼] 로 한 칸씩 바꾼다.
 *
 *   ┌─ [순서 변경] ─────────────────────────────┐
 *   │ ▌늘 보이는 1열                             │
 *   │ 1. 내장                          [▲][▼]  │
 *   │ 2. 외장                          [▲][▼]  │
 *   │ …                                          │
 *   │ ▌[∨] 접히는 부분                          │
 *   │ 1. 사진파일                        [▲][▼]  │
 *   │ …                                          │
 *   │ ▌늘 보이는 2열 (보기)                     │
 *   │ 1. 자세히                        [▲][▼]  │
 *   │ …                                          │
 *   │ [기본 순서로]                     [닫기]   │
 *   └──────────────────────────────────────┘
 *
 * v1.0.20 — 단추를 **3구역**(늘 보이는 1열 · [∨] 접히는 부분 · 늘 보이는 보기 줄)으로 나눠
 * 머리말 아래에 구역마다 `1.` `2.` … 순번을 매기고, **[▲]·[▼] 는 그 구역 안에서만** 움직인다
 * (구역 경계를 넘어 섞이지 않는다). 규칙은 {@link BarPrefs#move}·{@link BarPrefs#canMove} 가 갖는다.
 *
 * 누를 때마다 곧바로 알린다(`OnOrder`) — MainActivity 가 `bar_order` 에 저장하고 툴바만
 * 다시 그린다. 그래서 창을 닫지 않고도 위쪽 툴바에서 바뀐 차례를 바로 볼 수 있다.
 *
 * 창은 전체 화면 겹침 판(overlayHost)에 얹혀 화면 가운데 선다 — 툴바·[파일 정보]·키보드에
 * 가리거나 잘리지 않는다(v1.0.20).
 */
class BarOrderDialog {

    /** 순서가 바뀔 때마다 새 순서가 온다 (이미 저장·정규화된 차례). */
    interface OnOrder {
        void onOrder(String[] order);
    }

    private final Activity activity;
    private final ViewGroup root;
    private final OnOrder cb;
    private final List<Row> rows = new ArrayList<>();
    private String[] order;
    private View overlay;
    private TextView reset;

    /** 한 줄 — 구역(zone) 안 자리(pos)의 단추. 자리로 줄을 다시 그린다. */
    private static class Row {
        int zone;
        int pos;
        TextView name;
        TextView up;
        TextView down;
    }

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
        if (overlay != null) {
            if (overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            overlay = null;
        }
    }

    private void build(String[] start) {
        order = BarPrefs.normalizeOrder(start);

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
                "[▲]·[▼] 로 한 칸씩 옮깁니다. 1열·접히는 부분·보기 줄은 따로이라 구역 안에서만 움직입니다."
                        + " 바꾸면 바로 저장됩니다.",
                Dos.PALE, 10.5f);
        hint.setPadding(0, Dos.dp(activity, 5), 0, Dos.dp(activity, 4));
        box.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 구역마다 머리말 + 순번 줄 — 1열, [∨] 접히는 부분, 보기 줄 차례
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int z = 0; z < ToolBar.zoneCount(); z++) {
            TextView head = Dos.label(activity, "\u258C" + ToolBar.zoneLabel(z), Dos.YELLOW, 11.5f);
            head.setPadding(0, Dos.dp(activity, 7), 0, Dos.dp(activity, 2));
            list.addView(head, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int n = 0;
            for (int i = 0; i < order.length; i++) {
                if (ToolBar.zoneOf(order[i]) != z) continue;
                list.addView(buildRow(z, n), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                n++;
            }
        }

        // 제목·안내는 그대로 두고, 목록만 스크롤한다 — 아래 단추 줄은 늘 보인다.
        ScrollView sc = new ScrollView(activity);
        sc.setVerticalScrollBarEnabled(true);
        sc.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 아래 단추 줄 — [기본 순서로] [닫기]
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(0, Dos.dp(activity, 8), 0, 0);
        reset = Dos.key(activity, "기본 순서로", new Runnable() {
            public void run() {
                order = BarPrefs.resetOrder();
                refresh();
                if (cb != null) cb.onOrder(order);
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

        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int boxW = Math.min(screenW - Dos.dp(activity, 24), Dos.dp(activity, 400));
        int boxH = Math.min((int) (screenH * 0.82f), screenH - Dos.dp(activity, 24));

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(boxW, boxH, Gravity.CENTER);
        layer.addView(box, boxLp);
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = layer;

        refresh();
    }

    /** 한 줄 — 순번 + 이름 + [▲][▼]. 단추는 그 구역·자리를 그대로 쓴다. */
    private View buildRow(final int zone, final int pos) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        Row r = new Row();
        r.zone = zone;
        r.pos = pos;
        r.name = Dos.label(activity, "", Dos.WHITE, 12f);
        r.name.setSingleLine(true);
        r.name.setPadding(Dos.dp(activity, 4), Dos.dp(activity, 3), Dos.dp(activity, 2),
                Dos.dp(activity, 3));
        row.addView(r.name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        r.up = Dos.keySmall(activity, "\u25B2", new Runnable() {
            public void run() {
                move(zone, pos, -1);
            }
        });
        r.down = Dos.keySmall(activity, "\u25BC", new Runnable() {
            public void run() {
                move(zone, pos, +1);
            }
        });
        for (TextView b : new TextView[]{r.up, r.down}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    Dos.dp(activity, 40), Dos.dp(activity, 30));
            blp.leftMargin = Dos.dp(activity, 2);
            row.addView(b, blp);
        }
        rows.add(r);
        return row;
    }

    /** 구역 안 그 자리의 단추를 위(-1)·아래(+1)로 한 칸 옮긴다 — 구역 밖으로는 나가지 않는다. */
    private void move(int zone, int pos, int delta) {
        int index = ToolBar.zoneStart(zone) + pos;
        String[] next = BarPrefs.move(order, index, delta);
        if (sameArray(next, order)) return;
        order = next;
        refresh();
        if (cb != null) cb.onOrder(order);
    }

    private static boolean sameArray(String[] a, String[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) return false;
        }
        return true;
    }

    /** 지금 차례를 줄에 다시 그린다 — 구역 머리말마다 순번을 새로 매기고, 구역 끝의 [▲]/[▼] 는 흐리게. */
    private void refresh() {
        for (Row r : rows) {
            int index = ToolBar.zoneStart(r.zone) + r.pos;
            String name = index < order.length ? order[index] : "";
            r.name.setText((r.pos + 1) + ". " + name + (ToolBar.inDropdown(name) ? "  \u2228" : ""));
            r.name.setTextColor(r.pos % 2 == 0 ? Dos.WHITE : Dos.PALE);
            dim(r.up, BarPrefs.canMove(order, index, -1));
            dim(r.down, BarPrefs.canMove(order, index, +1));
        }
        if (reset != null) {
            boolean def = BarPrefs.isDefaultOrder(order);
            reset.setAlpha(def ? 0.45f : 1f);
        }
    }

    private static void dim(TextView b, boolean on) {
        b.setAlpha(on ? 1f : 0.3f);
        b.setEnabled(on);
    }
}
