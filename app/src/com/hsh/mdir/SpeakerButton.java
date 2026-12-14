package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * `[파일 정보]` 인라인 영상 **오른쪽 아래의 반투명 스피커 단추** (v1.0.28).
 *
 * 그림 파일을 넣지 않고 `Canvas` 로 직접 그린다 — 어떤 장면 위에서도 또렷하다.
 *   · 바탕: 반투명 검정 원 + 얇은 옅은 청록 테두리 (누르면 조금 진해진다)
 *   · 소리 켜짐(🔊): 스피커 몸통 + 원뿔, 오른쪽에 파형 두 줄
 *   · 무음(🔇): 스피커 몸통 + 원뿔, 파형 대신 노란 **✕**
 *
 * 자리·크기는 {@link SpeakerGeom} 이 정하고 `InfoVideo` 가 여백으로 넣는다.
 * 누르면 `Listener.onSpeakerTap()` 만 알린다 — 소리 상태는 {@link VideoSound} 가 들고 있다.
 * 영상(`TextureView`)보다 **나중에** 창에 넣어 위에 그려지고, 자기 터치를 직접 먹으므로
 * 단추를 눌러도 영상의 재생/일시정지가 함께 일어나지 않는다.
 */
class SpeakerButton extends View {

    interface Listener {
        /** 단추를 눌렀다 — 소리를 켜고 끈다. */
        void onSpeakerTap();
    }

    private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cone = new Path();
    private final RectF arc = new RectF();
    private Listener listener;
    private boolean muted = true;
    private boolean pressed;

    SpeakerButton(Context c) {
        super(c);
        pBg.setStyle(Paint.Style.FILL);
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeCap(Paint.Cap.ROUND);
        pLine.setStrokeJoin(Paint.Join.ROUND);
        setClickable(true);
        setFocusable(false);
        setContentDescription(SpeakerGeom.label(true));
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** 소리 상태를 그림에 반영한다 — 무음이면 ✕, 켜짐이면 파형. */
    void setMuted(boolean m) {
        muted = m;
        setContentDescription(SpeakerGeom.label(m));
        invalidate();
    }

    boolean muted() {
        return muted;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float s = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;

        // 바탕 — 반투명 검정 원 (누르면 조금 진하게) + 얇은 테두리
        pBg.setColor(0xFF000000);
        pBg.setAlpha(pressed ? 224 : 150);
        c.drawCircle(cx, cy, s / 2f, pBg);
        float edge = Math.max(1f, s * 0.03f);
        pLine.setStrokeWidth(edge);
        pLine.setColor(muted ? Dos.PALE : Dos.YELLOW);
        c.drawCircle(cx, cy, s / 2f - edge / 2f, pLine);

        // 스피커 — 몸통(왼쪽 네모) + 원뿔(삼각형)
        float k = s * 0.56f;                 // 아이콘이 차지하는 크기
        float x0 = cx - k / 2f;
        float y0 = cy - k / 2f;
        pBg.setAlpha(255);
        pBg.setColor(muted ? Dos.PALE : Dos.YELLOW);
        cone.reset();
        cone.moveTo(x0 + k * 0.04f, y0 + k * 0.36f);
        cone.lineTo(x0 + k * 0.22f, y0 + k * 0.36f);
        cone.lineTo(x0 + k * 0.46f, y0 + k * 0.12f);
        cone.lineTo(x0 + k * 0.46f, y0 + k * 0.88f);
        cone.lineTo(x0 + k * 0.22f, y0 + k * 0.64f);
        cone.lineTo(x0 + k * 0.04f, y0 + k * 0.64f);
        cone.close();
        c.drawPath(cone, pBg);

        // 오른쪽 — 켜짐이면 파형 두 줄, 무음이면 ✕
        pLine.setStrokeWidth(Math.max(1.5f, s * 0.055f));
        float mx = x0 + k * 0.52f;           // 원뿔 끝에서 조금 오른쪽 — 파형이 원뿔에 겹치지 않게
        float my = y0 + k * 0.5f;
        if (muted) {
            pLine.setColor(Dos.YELLOW);
            c.drawLine(x0 + k * 0.64f, y0 + k * 0.38f, x0 + k * 0.86f, y0 + k * 0.62f, pLine);
            c.drawLine(x0 + k * 0.86f, y0 + k * 0.38f, x0 + k * 0.64f, y0 + k * 0.62f, pLine);
        } else {
            pLine.setColor(Dos.YELLOW);
            for (int i = 0; i < 2; i++) {
                float r = k * (i == 0 ? 0.13f : 0.26f);
                arc.set(mx - r, my - r, mx + r, my + r);
                c.drawArc(arc, -55f, 110f, false, pLine);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = true;
                invalidate();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                boolean in = ev.getX() >= 0f && ev.getX() <= getWidth()
                        && ev.getY() >= 0f && ev.getY() <= getHeight();
                if (in != pressed) {
                    pressed = in;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                boolean tap = pressed;
                pressed = false;
                invalidate();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                if (tap && listener != null) listener.onSpeakerTap();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                invalidate();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }
}
