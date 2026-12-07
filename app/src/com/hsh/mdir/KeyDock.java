package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * 2줄 도킹 베이지 기계식 키캡 바.
 *
 *   1줄: [Tab] [F2 이름] [F3 보기] [F5 복사] [PgUp] [..] [Space] [▲] [PgDn]
 *   2줄: [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [ZIP] [Enter] [◀] [▼] [▶]
 *
 * 오른쪽 네 칸에 `..` `Space` `Enter` `PgUp/PgDn` `▲◀▼▶` 를 모두 모았다 —
 * 오른손 엄지로 바로 짚을 수 있게 했다 (문서 찾기는 왼손/왼쪽 칸).
 * 키캡은 위에서 빛을 받은 베이지 3D 입체로 그리고, 누르면 2dp 내려앉으며
 * 짧은 햅틱 진동이 온다. 좁은(접은) 화면에서는 부모 HorizontalScrollView 가
 * 가로로 밀어 주며, 처음에는 오른쪽 끝(엄지 구역)에서 시작한다 — 키를 줄이거나 빼지 않는다.
 */
class KeyDock extends View {

    interface Listener {
        void onDockKey(String token);
    }

    static final String[][] TOKENS = {
            {"TAB", "F2", "F3", "F5", "PGUP", "PARENT", "SPACE", "UP", "PGDN"},
            {"F6", "F7", "F8", "F9", "ZIP", "ENTER", "LEFT", "DOWN", "RIGHT"},
    };
    static final String[][] LABELS = {
            {"Tab", "F2 이름", "F3 보기", "F5 복사", "PgUp", "..", "Space", "▲", "PgDn"},
            {"F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "Enter", "◀", "▼", "▶"},
    };

    private final Caps caps;
    private final int cols = TOKENS[0].length;
    private final float[] colW;
    private final float[] minColW;
    private final int keyH;
    private final int gap;
    private int desiredW;
    private int pressedRow = -1;
    private int pressedCol = -1;
    private Listener listener;

    KeyDock(Context c) {
        super(c);
        setClickable(true);
        setFocusable(false);
        caps = new Caps(c, 11f);
        gap = Dos.dp(c, 3);
        keyH = Dos.dp(c, 38);
        colW = new float[cols];
        minColW = new float[cols];
        measureCols();
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    private void measureCols() {
        float total = gap * (cols + 1);
        for (int i = 0; i < cols; i++) {
            float w = 0;
            for (int r = 0; r < TOKENS.length; r++) {
                w = Math.max(w, caps.measure(LABELS[r][i]));
            }
            minColW[i] = Math.max(Dos.dp(getContext(), 38), w + Dos.dp(getContext(), 9));
            colW[i] = minColW[i];
            total += minColW[i];
        }
        desiredW = (int) Math.ceil(total);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = desiredW;
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
            w = Math.max(w, MeasureSpec.getSize(widthSpec));
        }
        setMeasuredDimension(w, keyH * 2 + gap * 3 + caps.lift());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float avail = w - gap * (cols + 1);
        float minSum = 0;
        for (int i = 0; i < cols; i++) minSum += minColW[i];
        if (avail > minSum && minSum > 0) {
            float k = avail / minSum;
            for (int i = 0; i < cols; i++) colW[i] = minColW[i] * k;
        } else {
            for (int i = 0; i < cols; i++) colW[i] = minColW[i];
        }
    }

    private float colX(int i) {
        float x = gap;
        for (int k = 0; k < i; k++) x += colW[k] + gap;
        return x;
    }

    private float rowY(int r) {
        return gap + r * (keyH + gap);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        for (int r = 0; r < TOKENS.length; r++) {
            for (int i = 0; i < TOKENS[r].length; i++) {
                boolean down = pressedRow == r && pressedCol == i;
                caps.draw(c, colX(i), rowY(r), colW[i], keyH, LABELS[r][i], down, false);
            }
        }
    }

    private int hit(float x, float y) {
        for (int r = 0; r < TOKENS.length; r++) {
            float y0 = rowY(r);
            if (y < y0 || y > y0 + keyH) continue;
            for (int i = 0; i < TOKENS[r].length; i++) {
                float x0 = colX(i);
                if (x >= x0 && x <= x0 + colW[i]) return r * 10 + i;
            }
        }
        return -1;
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
                    listener.onDockKey(TOKENS[r][col]);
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
