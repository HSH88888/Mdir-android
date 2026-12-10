package com.hsh.mdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.util.Locale;

/**
 * [파일 정보] 썸네일을 탭했을 때 사진을 화면 가운데에 크게 띄우는 팝업 — v1.0.7.
 *
 *   ┌──────────────────────────────────┐
 *   │ 사진 크게 보기 — 20250509…png  [✕] │  ← 청록 제목줄 · 해상도·용량·배율
 *   ├──────────────────────────────────┤
 *   │                                  │
 *   │           (사진)                 │  ← 두 손가락 = 확대·축소(맞춤~8배)
 *   │                                  │     확대하면 한 손가락으로 밀어 옮긴다
 *   └──────────────────────────────────┘
 *      두 번 탭 = 2.5배 ↔ 맞춤 · 바깥 탭 또는 [✕] = 닫기
 *
 * 하단 한 줄 [파일 정보] 상자와 오른쪽 세로 [파일 정보] 패널 둘 다 같은 팝업을 쓴다.
 * 뒤 화면은 어둡게 덮고, 이 뷰가 화면 전체를 차지해 뒤쪽 목록·키보드로 손이 가지 않는다.
 */
class ImagePopup extends View {

    interface Listener {
        /** [✕]·바깥 탭·뒤로 가기로 닫을 때. */
        void onClose();
    }

    /** 이보다 큰 사진은 줄여서 읽는다 — 긴 변 2560px (메모리 보호). */
    private static final int MAX_SIDE = 2560;
    /** 두 번 탭으로 키우는 배율. */
    private static final float DOUBLE_TAP_ZOOM = 2.5f;
    /** 핀치로 키울 수 있는 최대 배율(맞춤 기준). */
    private static final float MAX_ZOOM = 8f;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pImg = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private final String path;
    private final String title;
    private final Listener listener;

    private Bitmap bmp;
    private String err;
    private String loading = "사진을 읽는 중…";
    /** 원본 픽셀 크기 (머리만 읽어 바로 안다). */
    private int pw;
    private int ph;
    private long bytes;
    private String sizeText = "";

    /** 창·닫기 단추·사진 영역 (px). onDraw 에서 매번 잰다. */
    private final RectF box = new RectF();
    private final RectF closeBox = new RectF();
    private final RectF imgArea = new RectF();

    /** 맞춤 배율(px/사진px) 과 지금 배율. */
    private float fit;
    private float scale = 1f;
    /** 사진 중심에서 옮긴 거리 (px). */
    private float tx;
    private float ty;
    private float baseTx;
    private float baseTy;

    private boolean pinching;
    private boolean dragging;
    private boolean moved;
    private float pinchD0 = 1f;
    private float pinchBase = 1f;
    private float pinchCx;
    private float pinchCy;
    private float downX;
    private float downY;
    private float lastX;
    private float lastY;
    private long lastTapMs;
    private float lastTapX;
    private float lastTapY;

    ImagePopup(Context c, String path, String title, Listener l) {
        super(c);
        this.path = path;
        this.title = (title == null || title.isEmpty()) ? FileOpen.nameOf(path) : title;
        this.listener = l;
        setBackgroundColor(0x00000000);
        setClickable(true);
        setFocusable(true);
        pText.setTypeface(Dos.mono());
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        readHeader();
        loadBitmap();
    }

    /** 해상도·용량 — 사진 머리만 읽으므로 바로 안다. */
    private void readHeader() {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            pw = o.outWidth;
            ph = o.outHeight;
        } catch (RuntimeException ignored) {
        }
        try {
            bytes = new File(path).length();
        } catch (RuntimeException e) {
            bytes = 0;
        }
        sizeText = Dos.size(bytes);
    }

    /** 사진은 긴 변 2560px 로 줄여서, 화면을 막지 않게 뒤에서 읽는다. */
    private void loadBitmap() {
        final String p = path;
        new Thread(new Runnable() {
            public void run() {
                Bitmap b = null;
                String e = null;
                try {
                    BitmapFactory.Options bd = new BitmapFactory.Options();
                    bd.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(p, bd);
                    int sample = 1;
                    while (bd.outWidth / sample > MAX_SIDE || bd.outHeight / sample > MAX_SIDE) {
                        sample *= 2;
                    }
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = sample;
                    b = BitmapFactory.decodeFile(p, o);
                    if (b == null) e = "사진을 읽지 못했습니다";
                } catch (OutOfMemoryError m) {
                    e = "사진이 너무 큽니다 — 다른 앱으로 열어 보세요";
                } catch (RuntimeException ex) {
                    e = "사진을 읽지 못했습니다: " + ex.getMessage();
                }
                final Bitmap fb = b;
                final String fe = e;
                post(new Runnable() {
                    public void run() {
                        bmp = fb;
                        err = fe;
                        if (bmp != null && (pw <= 0 || ph <= 0)) {
                            pw = bmp.getWidth();
                            ph = bmp.getHeight();
                        }
                        fit = 0f;                 // 새 사진 크기로 다시 맞춘다
                        scale = 1f;
                        tx = 0f;
                        ty = 0f;
                        invalidate();
                    }
                });
            }
        }).start();
    }

    // ────────────────────────────────────── 자리 재기

    private void layoutBox() {
        int w = getWidth();
        int h = getHeight();
        // 화면 둘레를 6%·8% 비워 두어 어둡게 덮인 뒤 화면이 보이게 한다 — "팝업"으로 읽히게.
        float mx = Math.max(Dos.dp(getContext(), 8), w * 0.06f);
        float my = Math.max(Dos.dp(getContext(), 12), h * 0.08f);
        float bw = Math.max(Dos.dp(getContext(), 160), w - mx * 2);
        float bh = Math.max(Dos.dp(getContext(), 160), h - my * 2);
        float bx = (w - bw) / 2f;
        float by = (h - bh) / 2f;
        box.set(bx, by, bx + bw, by + bh);
        float head = headH();
        float foot = footH();
        float edge = Dos.dp(getContext(), 4);
        float cb = Math.min(head - Dos.dp(getContext(), 6), Dos.dp(getContext(), 20));
        closeBox.set(box.right - cb - Dos.dp(getContext(), 3),
                box.top + (head - cb) / 2f, box.right - Dos.dp(getContext(), 3),
                box.top + (head + cb) / 2f);
        imgArea.set(box.left + edge, box.top + head + infoH(), box.right - edge,
                box.bottom - foot);
    }

    private float headH() {
        return Dos.dp(getContext(), 22);
    }

    /** 제목줄 아래 해상도·용량·배율 한 줄. */
    private float infoH() {
        return Dos.dp(getContext(), 14);
    }

    private float footH() {
        return Dos.dp(getContext(), 18);
    }

    /** 맞춤 배율을 잡고, 화면 크기가 바뀌었으면 보던 배율을 유지한다. */
    private void ensureFit() {
        if (bmp == null || imgArea.width() <= 0 || imgArea.height() <= 0) return;
        float f = Math.min(imgArea.width() / bmp.getWidth(), imgArea.height() / bmp.getHeight());
        if (f <= 0f) f = 1f;
        if (fit <= 0f) {
            fit = f;
            scale = f;
            tx = 0f;
            ty = 0f;
        } else if (Math.abs(fit - f) > 0.001f) {
            float rel = scale / fit;
            fit = f;
            scale = fit * rel;
            clampPan();
        }
    }

    private void clampPan() {
        if (bmp == null || imgArea.width() <= 0f) {
            tx = 0f;
            ty = 0f;
            return;
        }
        float dw = bmp.getWidth() * scale;
        float dh = bmp.getHeight() * scale;
        float lx = Math.max(0f, (dw - imgArea.width()) / 2f);
        float ly = Math.max(0f, (dh - imgArea.height()) / 2f);
        tx = Math.max(-lx, Math.min(lx, tx));
        ty = Math.max(-ly, Math.min(ly, ty));
    }

    /** 배율을 바꾸되 (cx,cy) 아래에 있던 사진 부분이 그 자리에 남게 한다. */
    private void setScale(float want, float cx, float cy) {
        if (bmp == null || fit <= 0f) return;
        float min = fit;
        float max = fit * MAX_ZOOM;
        float ns = Math.max(min, Math.min(max, want));
        float k = ns / Math.max(0.0001f, scale);
        float dx = cx - imgArea.centerX() - tx;
        float dy = cy - imgArea.centerY() - ty;
        tx -= dx * (k - 1f);
        ty -= dy * (k - 1f);
        scale = ns;
        clampPan();
    }

    // ────────────────────────────────────── 그리기

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(0xC8000000);
        layoutBox();
        ensureFit();

        // 창틀
        pFill.setColor(Dos.BG);
        c.drawRect(box, pFill);
        pLine.setColor(Dos.CYAN);
        c.drawRect(box, pLine);

        // 제목줄 — 청록 바탕 + 검은 글씨, 오른쪽 [✕]
        pFill.setColor(Dos.CURSOR_BG);
        c.drawRect(box.left + 1, box.top + 1, box.right - 1, box.top + headH(), pFill);

        pText.setTextAlign(Paint.Align.LEFT);
        pText.setColor(Dos.BLACK);
        pText.setTextSize(Dos.sp(getContext(), 12f));
        float titleMax = closeBox.left - box.left - Dos.dp(getContext(), 14);
        String head = "사진 크게 보기 — " + title;
        c.drawText(fit(head, titleMax), box.left + Dos.dp(getContext(), 5),
                box.top + headH() * 0.68f, pText);

        // 해상도 · 용량 · 배율 — 제목줄 아래 한 줄 (연한 시안으로 읽기 쉽게)
        pText.setTextSize(Dos.sp(getContext(), 9f));
        pText.setColor(Dos.PALE);
        StringBuilder info = new StringBuilder();
        if (pw > 0 && ph > 0) info.append(pw).append(" × ").append(ph);
        if (!sizeText.isEmpty()) {
            if (info.length() > 0) info.append("   ");
            info.append(sizeText);
        }
        if (bmp != null && fit > 0f) {
            if (info.length() > 0) info.append("   ");
            info.append("확대 ").append(String.format(Locale.US, "%.1f", scale / fit)).append("×");
        }
        c.drawText(fit(info.toString(), box.width() - Dos.dp(getContext(), 10)),
                box.left + Dos.dp(getContext(), 5), box.top + headH() + infoH() * 0.78f, pText);

        // [✕] — 글꼴에 없는 글자를 쓰지 않고 두 선으로 그린다
        pFill.setColor(Dos.YELLOW);
        c.drawRect(closeBox, pFill);
        pLine.setColor(Dos.BG);
        float in = Dos.dp(getContext(), 4);
        c.drawLine(closeBox.left + in, closeBox.top + in, closeBox.right - in,
                closeBox.bottom - in, pLine);
        c.drawLine(closeBox.right - in, closeBox.top + in, closeBox.left + in,
                closeBox.bottom - in, pLine);

        // 사진 — 넘치는 부분은 사진 영역에서만 보인다(확대해도 창 밖으로 새지 않는다).
        c.save();
        c.clipRect(imgArea);
        pFill.setColor(0xFF000000);
        c.drawRect(imgArea, pFill);
        if (bmp != null && !bmp.isRecycled()) {
            float dw = bmp.getWidth() * scale;
            float dh = bmp.getHeight() * scale;
            float left = imgArea.centerX() + tx - dw / 2f;
            float top = imgArea.centerY() + ty - dh / 2f;
            c.drawBitmap(bmp, null, new RectF(left, top, left + dw, top + dh), pImg);
        } else {
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 11f));
            pText.setColor(err == null ? Dos.PALE : Dos.YELLOW);
            String msg = err == null ? loading : err;
            c.drawText(fit(msg, imgArea.width() - Dos.dp(getContext(), 12)),
                    imgArea.centerX(), imgArea.centerY(), pText);
        }
        c.restore();

        // 아래 안내 한 줄
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(Dos.sp(getContext(), 8.5f));
        pText.setColor(Dos.PALE);
        String hint = "두 손가락 = 확대·축소   ·   두 번 탭 = 2.5배   ·   [✕] 또는 바깥 탭 = 닫기";
        c.drawText(fit(hint, box.width() - Dos.dp(getContext(), 12)), box.centerX(),
                box.bottom - Dos.dp(getContext(), 5), pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    private String fit(String s, float maxW) {
        if (s == null) return "";
        if (maxW <= 0) return "";
        if (pText.measureText(s) <= maxW) return s;
        int n = s.length();
        while (n > 1) {
            String t = s.substring(0, n) + "…";
            if (pText.measureText(t) <= maxW) return t;
            n--;
        }
        return "…";
    }

    // ────────────────────────────────────── 손가락

    private float span(MotionEvent ev) {
        if (ev.getPointerCount() < 2) return 0f;
        float dx = ev.getX(0) - ev.getX(1);
        float dy = ev.getY(0) - ev.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = lastY = ev.getY();
                dragging = true;
                moved = false;
                pinching = false;
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (ev.getPointerCount() >= 2) {
                    pinching = true;
                    moved = true;
                    pinchD0 = Math.max(1f, span(ev));
                    pinchBase = scale;
                    pinchCx = (ev.getX(0) + ev.getX(1)) / 2f;
                    pinchCy = (ev.getY(0) + ev.getY(1)) / 2f;
                    baseTx = tx;
                    baseTy = ty;
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (pinching && ev.getPointerCount() >= 2) {
                    float d = span(ev);
                    tx = baseTx;
                    ty = baseTy;
                    setScale(pinchBase * (d / pinchD0), pinchCx, pinchCy);
                    invalidate();
                    return true;
                }
                if (dragging) {
                    float dx = ev.getX() - lastX;
                    float dy = ev.getY() - lastY;
                    if (Math.abs(ev.getX() - downX) > Dos.dp(getContext(), 4)
                            || Math.abs(ev.getY() - downY) > Dos.dp(getContext(), 4)) {
                        moved = true;
                    }
                    tx += dx;
                    ty += dy;
                    clampPan();
                    lastX = ev.getX();
                    lastY = ev.getY();
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                // 손가락 하나가 떨어져도 남은 손가락으로 탭이 되지 않게 한다.
                return true;

            case MotionEvent.ACTION_UP:
                if (pinching) {
                    pinching = false;
                    dragging = false;
                    return true;
                }
                dragging = false;
                if (!moved) tap(ev.getX(), ev.getY());
                return true;

            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                pinching = false;
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }

    /** 한 번 탭 — 바깥이나 [✕] 면 닫고, 같은 자리를 두 번 탭하면 2.5배 ↔ 맞춤. */
    private void tap(float x, float y) {
        if (closeBox.contains(x, y) || !box.contains(x, y)) {
            close();
            return;
        }
        long now = System.currentTimeMillis();
        boolean again = now - lastTapMs < 340
                && Math.abs(x - lastTapX) < Dos.dp(getContext(), 44)
                && Math.abs(y - lastTapY) < Dos.dp(getContext(), 44);
        if (again) {
            lastTapMs = 0;
            if (bmp != null && fit > 0f) {
                if (scale > fit * 1.15f) {
                    scale = fit;
                    tx = 0f;
                    ty = 0f;
                } else {
                    setScale(fit * DOUBLE_TAP_ZOOM, x, y);
                }
                invalidate();
            }
            return;
        }
        lastTapMs = now;
        lastTapX = x;
        lastTapY = y;
    }

    private void close() {
        if (listener != null) listener.onClose();
    }

    /** 뒤로 가기 — MainActivity 가 부른다. */
    boolean back() {
        close();
        return true;
    }
}
