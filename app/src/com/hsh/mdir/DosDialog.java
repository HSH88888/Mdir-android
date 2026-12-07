package com.hsh.mdir;

import android.app.Activity;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 도스 창 모양 확인/입력 상자.
 * AlertDialog 의 회색 테마 대신 화면 위에 직접 겹쳐 그려 MDIR III 느낌을 유지한다.
 */
class DosDialog {

    interface OnResult {
        void onChoose(int index, String input);
    }

    private final Activity activity;
    private final FrameLayout root;
    private View overlay;
    private EditText input;

    private DosDialog(Activity a, FrameLayout root) {
        this.activity = a;
        this.root = root;
    }

    static DosDialog show(Activity a, FrameLayout root, String title, String[] lines,
                          String inputDefault, String[] buttons, final OnResult cb) {
        DosDialog d = new DosDialog(a, root);
        d.build(title, lines, inputDefault, buttons, cb);
        return d;
    }

    boolean isShowing() {
        return overlay != null && overlay.getParent() != null;
    }

    void dismiss() {
        if (overlay != null) {
            try {
                InputMethodManager imm = (InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
                if (imm != null && input != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
            } catch (RuntimeException ignored) {
            }
            if (overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            overlay = null;
        }
    }

    private void build(final String title, String[] lines, String inputDefault,
                       String[] buttons, final OnResult cb) {
        FrameLayout layer = new FrameLayout(activity);
        layer.setBackgroundColor(0x99000000);
        layer.setClickable(true);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Dos.box(activity, Dos.CYAN, Dos.BG, 1f));
        int pad = Dos.dp(activity, 8);
        box.setPadding(pad, pad, pad, pad);

        // 제목 줄 (청록 바탕 + 검은 글씨)
        TextView t = Dos.label(activity, " " + title, Dos.BLACK, 12.5f);
        t.setBackground(Dos.solid(Dos.CURSOR_BG));
        t.setPadding(Dos.dp(activity, 4), Dos.dp(activity, 3), Dos.dp(activity, 4), Dos.dp(activity, 3));
        box.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (lines != null && lines.length > 0) {
            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0, Dos.dp(activity, 6), 0, Dos.dp(activity, 4));
            for (String line : lines) {
                TextView lt = Dos.label(activity, line, Dos.WHITE, 12f);
                lt.setPadding(0, Dos.dp(activity, 1), 0, Dos.dp(activity, 1));
                body.addView(lt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            box.addView(body);
        }

        if (inputDefault != null) {
            input = new EditText(activity);
            input.setText(inputDefault);
            input.setSingleLine(true);
            input.setTextColor(Dos.YELLOW);
            input.setTypeface(Dos.mono());
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            input.setBackground(Dos.box(activity, Dos.YELLOW, Dos.BG, 1f));
            input.setPadding(Dos.dp(activity, 6), Dos.dp(activity, 5), Dos.dp(activity, 6), Dos.dp(activity, 5));
            input.setInputType(InputType.TYPE_CLASS_TEXT);
            input.setSelectAllOnFocus(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Dos.dp(activity, 4);
            lp.bottomMargin = Dos.dp(activity, 4);
            box.addView(input, lp);
        }

        if (buttons != null && buttons.length > 0) {
            final int[] resultId = new int[1];
            int perRow = 3;
            for (int start = 0; start < buttons.length; start += perRow) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, Dos.dp(activity, 4), 0, 0);
                for (int i = start; i < Math.min(buttons.length, start + perRow); i++) {
                    final int idx = i;
                    TextView b = Dos.key(activity, buttons[i], null);
                    b.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String text = input == null ? null : input.getText().toString();
                            dismiss();
                            if (cb != null) cb.onChoose(idx, text);
                        }
                    });
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    blp.rightMargin = Dos.dp(activity, 4);
                    row.addView(b, blp);
                }
                // 빈칸 채우기
                for (int i = Math.min(buttons.length, start + perRow) - start; i < perRow; i++) {
                    View spacer = new View(activity);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, 1, 1f);
                    slp.rightMargin = Dos.dp(activity, 4);
                    row.addView(spacer, slp);
                }
                box.addView(row);
            }
            resultId[0] = 0;
        }

        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int boxW = Math.min(screenW - Dos.dp(activity, 48), Dos.dp(activity, 380));

        ScrollView sc = new ScrollView(activity);
        sc.addView(box, new ScrollView.LayoutParams(boxW, ViewGroup.LayoutParams.WRAP_CONTENT));
        sc.setPadding(Dos.dp(activity, 10), 0, Dos.dp(activity, 10), 0);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.CENTER;
        layer.addView(sc, boxLp);
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = layer;

        if (input != null) {
            input.requestFocus();
            input.setSelection(input.getText().length());
            input.post(new Runnable() {
                @Override
                public void run() {
                    InputMethodManager imm = (InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }
    }

}
