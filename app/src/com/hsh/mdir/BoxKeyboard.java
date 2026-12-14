package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * `[박스]` 키보드 — 오른쪽 아래 한손 3×4 베이지 기계식 키패드 (v1.0.29).
 *
 *   [음성] [▲] [상위..]
 *   [◀]  [Enter] [▶]
 *   [보기] [▼] [복사]
 *   [이름] [선택] [삭제]
 *
 * 배치는 {@link BoxLayout} 이 갖고 있고(단위 시험이 같은 표를 검사한다), 이 클래스는 그리기와
 * 손가락만 맡는다. 두 줄 키보드(`KeyDock`)와 같은 베이지 키캡(`Caps`)을 써서 누르면 1dp 내려앉고
 * 짧은 햅틱이 온다 — 크기·간격은 {@link BoxLayout#KEY_DP}·{@link BoxLayout#GAP_DP} 그대로다.
 *
 * 키가 보내는 토큰은 두 줄 키보드와 같은 이름이라 `MainActivity.onPadKey` 가 그대로 받는다.
 */
class BoxKeyboard extends View {

    interface Listener {
        void onBoxKey(String token);
    }

    private final Caps caps;
    private final float density;
    private int pressedRow = -1;
    private int pressedCol = -1;
    private Listener listener;

    BoxKeyboard(Context c) {
        super(c);
        setClickable(true);
        setFocusable(false);
        density = c.getResources().getDisplayMetrics().density;
        caps = new Caps(c, BoxLayout.FONT_SP);
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    /** 판이 차지하는 폭 (px) — 부모가 오른쪽에 붙일 때 쓴다. */
    int widthPx() {
        return Math.round(BoxLayout.widthDp() * density);
    }

    private float x0(int col) {
        return (BoxLayout.PAD_DP + col * (BoxLayout.KEY_DP + BoxLayout.GAP_DP)) * density;
    }

    private float y0(int row) {
        return (BoxLayout.PAD_DP + row * (BoxLayout.KEY_DP + BoxLayout.GAP_DP)) * density;
    }

    private int keyPx() {
        return Math.round(BoxLayout.KEY_DP * density);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(Math.round(BoxLayout.widthDp() * density),
                Math.round(BoxLayout.heightDp() * density));
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int n = keyPx();
        for (int r = 0; r < BoxLayout.rows(); r++) {
            for (int i = 0; i < BoxLayout.cols(); i++) {
                boolean down = pressedRow == r && pressedCol == i;
                caps.draw(c, x0(i), y0(r), n, n, BoxLayout.label(r, i), down, false);
            }
        }
    }

    private int hit(float x, float y) {
        return BoxLayout.hit(x / density, y / density);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int hit = hit(ev.getX(), ev.getY());
                if (hit >= 0) {
                    pressedRow = hit / 10;
                    pressedCol = hit % 10;
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int hit = hit(ev.getX(), ev.getY());
                int r = hit >= 0 ? hit / 10 : -1;
                int col = hit >= 0 ? hit % 10 : -1;
                if (r != pressedRow || col != pressedCol) {
                    pressedRow = r;
                    pressedCol = col;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int hit = hit(ev.getX(), ev.getY());
                int r = hit >= 0 ? hit / 10 : -1;
                int col = hit >= 0 ? hit % 10 : -1;
                if (r >= 0 && r == pressedRow && col == pressedCol && listener != null) {
                    listener.onBoxKey(BoxLayout.TOKENS[r][col]);
                }
                pressedRow = -1;
                pressedCol = -1;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressedRow = -1;
                pressedCol = -1;
                invalidate();
                return true;
            }
            default:
                return super.onTouchEvent(ev);
        }
    }
}
