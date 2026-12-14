package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * 목록과 오른쪽 `[파일 정보]` 사이의 **얇은 경계선 손잡이** (v1.0.24).
 *
 * 도스 MDIR III 의 패널 구분선처럼 1dp 시안 선을 세우고, 가운데에 노란 눈금을 그려
 * "여기를 끌 수 있다"는 것을 알린다. 끄는 동안 그 선이 굵어지고 노랗게 바뀐다.
 *
 * v1.0.28 — 눈금을 **3줄 → 13줄**로 늘렸다(사용자 요청 `"손잡이 10개만 더 추가 ^^"`, 세로로 길게).
 * 13줄 × 간격 4dp = 48dp 짜리 줄무늬라 손가락이 선을 보지 않고도 잡힌다(수는 `SplitGeom.TICKS`).
 *
 * 계산은 {@link SplitGeom} 이 하고, 이 뷰는 **손가락 움직임만** 알려 준다:
 *   · `onSplitDrag(dx)`    — 누른 자리에서 움직인 거리(px, 시작점 기준 누적)
 *   · `onSplitRelease(dx)` — 손을 뗐다(여기서 폭을 저장한다)
 *   · `onSplitReset()`     — 두 번 탭(기본 폭으로 되돌린다)
 *
 * v1.0.25 — 움직인 거리를 **`getRawX()`(화면 전체 좌표)** 로 잰다. 예전에는 `getX()`(뷰 안
 * 좌표)를 썼는데, 폭이 바뀌면서 이 손잡이 자체가 손가락 밑에서 좌우로 움직여 좌표가 반대로
 * 튀었다 — 넓히면 손잡이가 왼쪽으로 가서 `getX()` 가 커지고, 또 넓히고… 하는 되돌이로 화면이
 * 심하게 떨렸다. 화면 절대 좌표는 손잡이가 움직여도 그대로라 한 방향으로만 따라간다.
 *
 * 가로 스크롤·목록이 옆에 있어도 끌기를 뺏기지 않게 부모에게 알린다
 * (`requestDisallowInterceptTouchEvent`).
 */
class SplitHandle extends View {

    interface Listener {
        void onSplitDrag(float dxPx);

        void onSplitRelease(float dxPx);

        void onSplitReset();
    }

    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float slop;
    private Listener listener;
    /** 누른 자리 (화면 절대 좌표) — 이 뷰가 움직여도 기준점이 흘들리지 않는다 (v1.0.25). */
    private float downRawX;
    private boolean dragging;
    private long lastUpMs;

    SplitHandle(Context c) {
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
        float cx = w / 2f;
        float stroke = Math.max(1f, Dos.dp(getContext(), dragging ? 2f : 1f));
        pLine.setStrokeWidth(stroke);
        pLine.setColor(dragging ? Dos.YELLOW : Dos.CYAN);
        c.drawLine(cx, 0f, cx, h, pLine);

        // 가운데 손잡이 — 노란 눈금 (v1.0.28 — 3줄 → 13줄, 세로로 길게 잡기 쉽게)
        float tick = Dos.dp(getContext(), SplitGeom.tickHalfDp(dragging));
        float th = Math.max(1f, Dos.dp(getContext(), 0.75f));
        pFill.setColor(dragging ? Dos.YELLOW : Dos.PALE);
        float cy = h / 2f;
        for (int i = 0; i < SplitGeom.TICKS; i++) {
            float y = cy + Dos.dp(getContext(), SplitGeom.tickOffsetDp(i));
            c.drawRect(cx - tick, y - th, cx + tick, y + th, pFill);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (SplitGeom.doubleTap(lastUpMs, ev.getEventTime())) {
                    // 두 번 탭 — 기본 폭으로 (다음 뗌을 새 탭으로 본다).
                    //  부르는 쪽이 화면을 다시 그리므로(이 뷰가 사라진다) 터치 처리 중에
                    //  바로 부르지 않고 다음 차례로 미룬다.
                    lastUpMs = 0L;
                    dragging = false;
                    final Listener l = listener;
                    if (l != null) post(new Runnable() {
                        public void run() {
                            l.onSplitReset();
                        }
                    });
                    invalidate();
                    return true;
                }
                downRawX = ev.getRawX();
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getRawX() - downRawX;
                if (!dragging) {
                    if (Math.abs(dx) < slop) return true;
                    dragging = true;
                    invalidate();
                }
                if (listener != null) listener.onSplitDrag(dx);
                return true;
            }
            case MotionEvent.ACTION_UP: {
                lastUpMs = ev.getEventTime();
                float dx = ev.getRawX() - downRawX;
                if (dragging && listener != null) listener.onSplitRelease(dx);
                else if (listener != null) listener.onSplitRelease(0f);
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
