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
 * [순서 변경] 창 (v1.0.19) — 툴바 단추의 차례를 [▲]·[▼] 로 한 칸씩 바꾼다.
 *
 *   ┌─ [순서 변경] ────────────────────┐
 *   │ 내장                    [▲][▼] │
 *   │ 외장                    [▲][▼] │
 *   │ …                                │
 *   │ 사진파일 ∨              [▲][▼] │  ← ∨ = [∨] 를 펼쳤을 때만 보이는 단추
 *   │ …                                │
 *   │ [기본 순서로]        [닫기]     │
 *   └──────────────────────────────┘
 *
 * 누를 때마다 {@link BarPrefs#move} 로 순서를 바꾸고 곧바로 알린다(`OnOrder`) —
 * MainActivity 가 `bar_order` 에 저장하고 툴바만 다시 그린다. 그래서 창을 닫지 않고도
 * 위쪽 툴바에서 바뀐 차례를 바로 볼 수 있다.
 * 순서를 바로잡는 규칙(모르는 이름·중복 버리기, 빠진 단추 병합)은 {@link BarPrefs} 가 갖는다.
 */
class BarOrderDialog {

    /** 순서가 바뀔 때마다 새 순서가 온다 (이미 저장·정규화된 차례). */
    interface OnOrder {
        void onOrder(String[] order);
    }

    private final Activity activity;
    private final FrameLayout root;
    private final OnOrder cb;
    private final List<Row> rows = new ArrayList<>();
    private String[] order;
    private View overlay;
    private TextView reset;

    private static class Row {
        TextView name;
        TextView up;
        TextView down;
    }

    private BarOrderDialog(Activity a, FrameLayout root, OnOrder cb) {
        this.activity = a;
        this.root = root;
        this.cb = cb;
    }

    /** 창을 띄운다. `order` 는 지금 툴바 차례. */
    static BarOrderDialog show(Activity a, FrameLayout stage, String[] order, OnOrder cb) {
        BarOrderDialog d = new BarOrderDialog(a, stage, cb);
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
                "[▲]·[▼] 로 한 칸씩 옮깁니다. 바꾸면 바로 저장됩니다. ∨ 는 [∨] 를 펼쳤을 때만 보이는 단추입니다.",
                Dos.PALE, 10.5f);
        hint.setPadding(0, Dos.dp(activity, 5), 0, Dos.dp(activity, 4));
        box.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < order.length; i++) {
            list.addView(buildRow(i), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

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
        int boxW = Math.min(screenW - Dos.dp(activity, 40), Dos.dp(activity, 400));

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(boxW,
                Math.min((int) (screenH * 0.82f), screenH), Gravity.CENTER);
        layer.addView(box, boxLp);
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = layer;

        refresh();
    }

    /** 한 줄 — 이름 + [▲][▼]. 단추는 그 줄의 자리 번호를 그대로 쓴다. */
    private View buildRow(final int index) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        Row r = new Row();
        r.name = Dos.label(activity, "", Dos.WHITE, 12f);
        r.name.setSingleLine(true);
        r.name.setPadding(Dos.dp(activity, 2), Dos.dp(activity, 3), Dos.dp(activity, 2),
                Dos.dp(activity, 3));
        row.addView(r.name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        r.up = Dos.keySmall(activity, "\u25B2", new Runnable() {
            public void run() {
                move(index, -1);
            }
        });
        r.down = Dos.keySmall(activity, "\u25BC", new Runnable() {
            public void run() {
                move(index, +1);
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

    /** 그 자리의 단추를 위(-1)·아래(+1)로 한 칸 옮긴다. */
    private void move(int index, int delta) {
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

    /** 지금 차례를 줄에 다시 그린다 — 끝 줄의 [▲]/[▼] 는 흐리게. */
    private void refresh() {
        for (int i = 0; i < rows.size() && i < order.length; i++) {
            Row r = rows.get(i);
            String name = order[i];
            r.name.setText(name + (ToolBar.inDropdown(name) ? "  \u2228" : ""));
            r.name.setTextColor(i % 2 == 0 ? Dos.WHITE : Dos.PALE);
            dim(r.up, i > 0);
            dim(r.down, i < order.length - 1);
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
