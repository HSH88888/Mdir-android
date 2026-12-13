package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

/**
 * 2줄 도킹 베이지 기계식 키캡 바 — 배치는 {@link KeyLayout} 에 있다 (v1.0.9).
 *
 *   1줄: [PgUp] [음성 명령] [F2 이름] [F3 보기] [F5 복사] [Space] [Tab] [▲] [ZIP]
 *   2줄: [PgDn] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [Enter] [◀] [▼] [▶]
 *
 * 사용자 요청대로 PgUp 을 1행 첫 칸, PgDn 을 2행 첫 칸에 두고(v1.0.8),
 * 1행 2칸은 v1.0.9 의 [F1 도움말] 자리에서 v1.0.18 부터 [음성 명령] 이다(상단 툴바 [🎤] 를 옮김).
 * 오른쪽 네 칸에는 ▲·Enter·◀▼▶ 와 Space·Tab·ZIP 을 모아 오른손 엄지로 바로 짚을 수 있게 했다.
 * 키캡은 위에서 빛을 받은 베이지 3D 입체로 그리고, 누르면 2dp 내려앉으며
 * 짧은 햅틱 진동이 온다.
 *
 * v1.0.19 — 아홉 칸이 **한 화면에 쏙 들어간다**. 부모가 내준 가로 폭(`setAvailable`, 또는
 * onMeasure 가 받은 폭)을 {@link KeyLayout#fit} 에 넘겨 칸 폭과 글자 크기를 받아 쓰고,
 * onMeasure·onSizeChanged·onDraw·hit 이 모두 그 같은 값(`fit`)만 본다.
 * 하한(8.8sp·4dp·26dp)으로도 안 들어가는 아주 좁은 화면에서만 부모 HorizontalScrollView 가
 * 가로로 밀어 주며, 그때는 오른쪽 끝(엄지 구역)에서 시작한다.
 */
class KeyDock extends View {

    interface Listener {
        void onDockKey(String token);
    }

    /** 배치는 KeyLayout 이 갖고 있다 — 단위 시험이 같은 표를 검사한다. */
    static final String[][] TOKENS = KeyLayout.TOKENS;
    static final String[][] LABELS = KeyLayout.LABELS;

    private final Caps caps;
    private final int cols = KeyLayout.cols();
    private final float density;
    private final float[] colW;
    /** 기본 글자 크기(11sp)로 잰, 칸마다 가장 긴 글자의 폭 (px). */
    private final float[] baseTextW;
    private final int keyH;
    private final int gap;
    /** 부모가 내준 가로 폭 (px) — 0 이면 아직 모른다. */
    private int avail;
    private KeyLayout.Fit fit;
    private int desiredW;
    private int pressedRow = -1;
    private int pressedCol = -1;
    private Listener listener;

    KeyDock(Context c) {
        super(c);
        setClickable(true);
        setFocusable(false);
        density = c.getResources().getDisplayMetrics().density;
        caps = new Caps(c, KeyLayout.FONT_SP);
        gap = Dos.dp(c, 3);
        keyH = Dos.dp(c, 38);
        colW = new float[cols];
        baseTextW = new float[cols];
        for (int i = 0; i < cols; i++) {
            float w = 0f;
            for (int r = 0; r < TOKENS.length; r++) {
                w = Math.max(w, caps.measure(LABELS[r][i]));
            }
            baseTextW[i] = w;
        }
        refit(getResources().getDisplayMetrics().widthPixels);
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    /**
     * 부모(HorizontalScrollView)가 내준 가로 폭을 알려 준다 (v1.0.19).
     * 값이 달라졌으면 다시 맞추고 true — 부르는 쪽이 requestLayout 을 기다리면 된다.
     */
    boolean setAvailable(int px) {
        if (px <= 0 || px == avail) return false;
        refit(px);
        requestLayout();
        return true;
    }

    /** 지금 가로로 밀어야 하는가 — 하한으로도 다 안 들어갈 때만. */
    boolean scrolls() {
        return fit != null && fit.scroll;
    }

    private void refit(int availPx) {
        if (availPx > 0) avail = availPx;
        fit = KeyLayout.fit(avail, gap, density, baseTextW);
        caps.setTextSp(fit.fontSp);
        for (int i = 0; i < cols; i++) colW[i] = fit.colW[i];
        desiredW = fit.totalW;
    }

    /** onMeasure 가 받은 widthSpec(또는 부모 폭)에서 가용 폭을 고른다 — 부모 폭이 먼저. */
    private int availWidth(int widthSpec) {
        int pw = parentWidth();
        if (pw > 0) return pw;
        int mode = MeasureSpec.getMode(widthSpec);
        if (mode != MeasureSpec.UNSPECIFIED) return MeasureSpec.getSize(widthSpec);
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int parentWidth() {
        ViewParent p = getParent();
        if (p instanceof View) {
            // 부모(HorizontalScrollView)는 자식을 재기 전에 자기 재어둔 폭이 이미 있다.
            int mw = ((View) p).getMeasuredWidth();
            if (mw > 0) return mw;
            int w = ((View) p).getWidth();
            if (w > 0) return w;
        }
        return 0;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int availNow = availWidth(widthSpec);
        if (availNow > 0 && availNow != avail) refit(availNow);
        int w = fit.scroll ? fit.totalW : Math.max(fit.totalW, avail);
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
            w = Math.max(w, MeasureSpec.getSize(widthSpec));
        }
        setMeasuredDimension(w, keyH * 2 + gap * 3 + caps.lift());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // 실제 폭이 가용 폭과 다르면(부모가 다르게 잡았으면) 그 폭으로 다시 맞춘다.
        if (w > 0 && !fit.scroll && w != avail) {
            refit(w);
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
