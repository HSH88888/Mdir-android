package com.hsh.mdir;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * [버튼 설정] 창 (v1.0.12) — 툴바 단추를 하나씩 켜고 끈다.
 *
 *   ┌─ [버튼 설정] ──────────────────────┐
 *   │ ☑ 내장  ☑ 외장  ☑ 다운로드           │
 *   │ 미디어 — 바로 가기                   │
 *   │ ☑ 사진  ☑ 음악  ☑ 영상               │
 *   │ 미디어 — 파일·폴더 목록              │
 *   │ ☐ 사진파일 ☑ 사진폴더 …              │
 *   │ [저장] [모두 보이기] [취소]          │
 *   └────────────────────────────────┘
 *
 * 목록은 {@link BarPrefs} 가 정하고(순수 자바), 켜고 끈 결과는 이름 집합으로 돌려준다.
 * [저장] 을 누를 때만 바뀐다 — [취소] 는 아무것도 바꾸지 않는다.
 */
class BarSetupDialog {

    /** [저장] 을 눌렀을 때 숨길 이름들이 온다. */
    interface OnSaved {
        void onSaved(LinkedHashSet<String> hidden);
    }

    private final Activity activity;
    private final FrameLayout root;
    private View overlay;
    /** 항목 이름 → 체크상자 (BarPrefs.GROUPS 차례). */
    private final Map<String, CheckBox> boxes = new LinkedHashMap<>();

    private BarSetupDialog(Activity a, FrameLayout root) {
        this.activity = a;
        this.root = root;
    }

    /** 창을 띄운다. `hidden` 은 지금 숨겨 둔 이름들. */
    static BarSetupDialog show(Activity a, FrameLayout stage, Set<String> hidden, final OnSaved cb) {
        BarSetupDialog d = new BarSetupDialog(a, stage);
        d.build(hidden, cb);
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

    /** 지금 체크된 상태에서 숨길 이름들 — 꺼 둔 항목의 이름. */
    private LinkedHashSet<String> collectHidden() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, CheckBox> e : boxes.entrySet()) {
            if (!e.getValue().isChecked()) out.add(e.getKey());
        }
        return out;
    }

    private void build(Set<String> hidden, final OnSaved cb) {
        FrameLayout layer = new FrameLayout(activity);
        layer.setBackgroundColor(0x99000000);
        layer.setClickable(true);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Dos.box(activity, Dos.CYAN, Dos.BG, 1f));
        int pad = Dos.dp(activity, 8);
        box.setPadding(pad, pad, pad, pad);

        TextView t = Dos.label(activity, " [" + ToolBar.SETUP + "] — 툴바 단추 켜고 끄기", Dos.BLACK, 12.5f);
        t.setBackground(Dos.solid(Dos.CURSOR_BG));
        t.setPadding(Dos.dp(activity, 4), Dos.dp(activity, 3), Dos.dp(activity, 4), Dos.dp(activity, 3));
        box.addView(t, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = Dos.label(activity,
                "체크를 끈 단추는 툴바에서 숨깁니다. [버튼 설정] 자신은 늘 남습니다.",
                Dos.PALE, 10.5f);
        hint.setPadding(0, Dos.dp(activity, 5), 0, Dos.dp(activity, 3));
        box.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (String[] group : BarPrefs.GROUPS) {
            TextView head = Dos.label(activity, "▌" + group[0], Dos.YELLOW, 11.5f);
            head.setPadding(0, Dos.dp(activity, 6), 0, Dos.dp(activity, 1));
            box.addView(head, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout line = null;
            for (int i = 1; i < group.length; i++) {
                final String name = group[i];
                if ((i - 1) % 2 == 0) {
                    line = new LinearLayout(activity);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    box.addView(line, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                CheckBox check = new CheckBox(activity);
                check.setText(" " + name);
                check.setTextColor(Dos.WHITE);
                check.setTypeface(Dos.mono());
                check.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
                check.setChecked(BarPrefs.isVisible(hidden, name));
                check.setButtonTintList(android.content.res.ColorStateList.valueOf(Dos.CYAN));
                check.setPadding(0, Dos.dp(activity, 1), Dos.dp(activity, 2), Dos.dp(activity, 1));
                boxes.put(name, check);
                if (line != null) {
                    line.addView(check, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
            }
        }

        // 단추 줄 — [저장] [모두 보이기] [취소]
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Dos.dp(activity, 8), 0, 0);

        TextView save = Dos.key(activity, "저장", new Runnable() {
            public void run() {
                LinkedHashSet<String> hide = collectHidden();
                dismiss();
                if (cb != null) cb.onSaved(hide);
            }
        });
        TextView all = Dos.key(activity, "모두 보이기", new Runnable() {
            public void run() {
                for (CheckBox c : boxes.values()) c.setChecked(true);
            }
        });
        TextView cancel = Dos.key(activity, "취소", new Runnable() {
            public void run() {
                dismiss();
            }
        });
        for (TextView b : new TextView[]{save, all, cancel}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.rightMargin = Dos.dp(activity, 4);
            row.addView(b, blp);
        }
        box.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int boxW = Math.min(screenW - Dos.dp(activity, 40), Dos.dp(activity, 400));

        ScrollView sc = new ScrollView(activity);
        sc.addView(box, new ScrollView.LayoutParams(boxW, ViewGroup.LayoutParams.WRAP_CONTENT));
        sc.setPadding(Dos.dp(activity, 8), 0, Dos.dp(activity, 8), 0);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.min((int) (screenH * 0.82f), screenH),
                Gravity.CENTER);
        layer.addView(sc, boxLp);
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = layer;
    }
}
