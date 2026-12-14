package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * 아래 `[파일 정보]` 상자 **위 경계선 손잡이** (v1.0.33) — 오른쪽 세로 패널의 {@link SplitHandle} 을
 * 90° 돌린 짝이다.
 *
 * 도스 MDIR III 의 가로 구분선처럼 1dp 시안 선을 눕히고, 가운데에 **노란 눈금 13개**를 가로로 늘어놓아
 * "여기를 위아래로 끌 수 있다"는 것을 알린다. 끄는 동안 선과 눈금이 굵어지고 노랗게 바뀐다.
 *
 * 계산은 {@link InfoGeom} 이 하고, 이 뷰는 **손가락 움직임만** 알려 준다:
 *   · `onDrag(dyPx)`    — 누른 자리에서 위아래로 움직인 거리(px, 시작점 기준 누적)
 *   · `onRelease(dyPx)` — 손을 뗐다(여기서 높이를 저장한다)
 *   · `onReset()`       — 두 번 탭(기본 높이로 되돌린다)
 *
 * v1.0.25 의 세로 손잡이와 같은 이유로 움직인 거리를 **`getRawY()`(화면 전체 좌표)** 로 잰다 —
 * 상자 높이가 바뀌면 이 손잡이도 손가락 밑에서 위아래로 움직여, 뷰 안 좌표(`getY()`)로 재면
 * 좌표가 반대로 튀며 화면이 떨린다. 화면 절대 좌표는 손잡이가 움직여도 그대로다.
 */
class BottomSplitHandle extends View {

    interface Listener {
        void onDrag(float dyPx);

        void onRelease(float dyPx);

        void onReset();
    }

    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float slop;
    private Listener listener;
    /** 누른 자리 (화면 절대 좌표) — 이 뷰가 움직여도 기준점이 흔들리지 않는다. */
    private float downRawY;
    private boolean dragging;
    private long lastUpMs;

    BottomSplitHandle(Context c) {
        super(c);
        setBackgroundColor(Dos.BG);
        setClickable(true);
        setFocusable(false);
        pLine.setStyle(Paint.Style.STROKE);
        pFill.setStyle(Paint.Style.FILL);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    void setListener(Listener l) {
        listener = l;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cy = h / 2f;
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(getContext(), dragging ? 2f : 1f)));
        pLine.setColor(dragging ? Dos.YELLOW : Dos.CYAN);
        c.drawLine(0f, cy, w, cy, pLine);

        // 가운데 손잡이 — 노란 눈금 13개를 가로로 (세로 손잡이와 같은 수·간격)
        float tick = Dos.dp(getContext(), dragging ? 4.5f : 3.5f);
        float th = Math.max(1f, Dos.dp(getContext(), 0.75f));
        pFill.setColor(dragging ? Dos.YELLOW : Dos.PALE);
        float cx = w / 2f;
        for (int i = 0; i < SplitGeom.TICKS; i++) {
            float x = cx + Dos.dp(getContext(), SplitGeom.tickOffsetDp(i));
            if (x < 0f || x > w) continue;
            c.drawRect(x - th, cy - tick, x + th, cy + tick, pFill);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (SplitGeom.doubleTap(lastUpMs, ev.getEventTime())) {
                    // 두 번 탭 — 기본 높이로 (부르는 쪽이 화면을 다시 그리므로 다음 차례로 미룬다)
                    lastUpMs = 0L;
                    dragging = false;
                    final Listener l = listener;
                    if (l != null) post(new Runnable() {
                        public void run() {
                            l.onReset();
                        }
                    });
                    invalidate();
                    return true;
                }
                downRawY = ev.getRawY();
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float dy = ev.getRawY() - downRawY;
                if (!dragging) {
                    if (Math.abs(dy) < slop) return true;
                    dragging = true;
                    invalidate();
                }
                if (listener != null) listener.onDrag(dy);
                return true;
            }
            case MotionEvent.ACTION_UP: {
                lastUpMs = ev.getEventTime();
                float dy = ev.getRawY() - downRawY;
                if (listener != null) listener.onRelease(dragging ? dy : 0f);
                dragging = false;
                invalidate();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                dragging = false;
                lastUpMs = 0L;
                invalidate();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            default:
                return super.onTouchEvent(ev);
        }
    }
}
