package com.hsh.mdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import java.io.File;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 사진 크게 보기 — 한 폴더(또는 검색·최근 목록)의 그림을 차례로 넘겨 보는 뷰어 (v1.0.8).
 *
 *   ┌──────────────────────────────────────┐
 *   │ 사진 크게 보기 — 003.png        [✕] │  ← 청록 제목줄 · 해상도·용량·배율·위치
 *   ├──────────────────────────────────────┤
 *   │                                      │
 *   │              (사진)                  │  ← 좌우로 밀면 이전/다음 · 확대하면 사진 밀기
 *   │                                      │
 *   ├──────────────────────────────────────┤
 *   │ [◀ 이전]  3 / 12  [다음 ▶] [자동] [전체] │
 *   └──────────────────────────────────────┘
 *
 *  · [회전] 0° → 90° → 180° → 270° — 회전한 채로 확대·패닝이 그대로 맞는다 (장을 넘기면 0°)
 *  · 좌우 스와이프(1배일 때) · 화면 좌우 **1/3** 탭 · 아래 [◀ 이전]/[다음 ▶] 로 이동
 *  · 한 번 탭 = 전체화면(제목줄·하단 바를 숨기고 화면 끝까지) ↔ 다시 탭하면 바가 돌아온다
 *  · 두 번 탭 = 2.5배 ↔ 맞춤 · 두 손가락 = 확대·축소(맞춤~8배) · 확대 중에는 사진을 민다
 *  · [자동] = 꺼짐 → 3초 → 5초 (켜져 있으면 그 간격으로 다음 장, 마지막에서 멈춤, 화면 꺼짐 방지)
 *  · [✕] · 바깥 탭(작은 팝업일 때) · 뒤로 가기 = 닫기
 *
 * 그림 목록과 지금 위치는 Rust 엔진(`mdir-core::gallery`)이 계산해 넘겨 준다. 넘어갈 때는
 * 바로 다음·이전 한 장을 뒤에서 미리 읽어 두어(인접 3장만 기억) 끊기지 않는다.
 * 사진을 넘기거나 닫으면 리스너로 알려 뒤쪽 패널의 커서도 같은 파일로 옮긴다.
 */
class ImagePopup extends View {

    interface Listener {
        /** 장을 넘겼다 — 뒤 패널 커서를 이 사진으로 옮긴다. */
        void onPage(int index, String path);

        /** 닫았다 — 마지막으로 보던 사진을 알려 준다. */
        void onClose(int index, String path);
    }

    /** 이보다 큰 사진은 줄여서 읽는다 — 긴 변 2560px (메모리 보호). */
    private static final int MAX_SIDE = 2560;
    /** 두 번 탭으로 키우는 배율. */
    private static final float DOUBLE_TAP_ZOOM = 2.5f;
    /** 핀치로 키울 수 있는 최대 배율(맞춤 기준). */
    private static final float MAX_ZOOM = 8f;
    /** 이만큼만 미리 읽어 둔다 (지금 사진 + 양옆). */
    private static final int CACHE_MAX = 3;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pImg = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private final String[] paths;
    private final Listener listener;
    private int index;

    /** 지금 보는 사진·읽는 중 표시. */
    private Shot shot;
    private int requestId;

    /** 미리 읽은 사진 — 지금·이전·다음 몇 장만 (메모리 보호). */
    private final LinkedHashMap<String, Shot> cache =
            new LinkedHashMap<String, Shot>(4, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Shot> eldest) {
                    return size() > CACHE_MAX;
                }
            };
    private final HashSet<String> preloading = new HashSet<>();

    /** 제목줄·하단 넘김 바를 보이는가 — 끄면 화면 가득(전체화면). */
    private boolean chrome = true;

    /** v1.0.9 — 회전 각도 (0·90·180·270). 장을 넘기면 0° 로 돌아간다. */
    private int rotation;

    /**
     * 전체화면일 때는 상태줄·내비게이션 바까지 숨겨 사진이 화면 끝까지 차지하게 한다.
     * (minSdk 30 → WindowInsetsController 사용. 앱 창이 바 높이만큼 넓어진다)
     */
    private void applySystemBars(boolean show) {
        Context c = getContext();
        if (!(c instanceof android.app.Activity)) return;
        android.view.Window w = ((android.app.Activity) c).getWindow();
        if (w == null) return;
        android.view.WindowInsetsController ic = w.getInsetsController();
        if (ic == null) return;
        if (show) {
            ic.show(android.view.WindowInsets.Type.systemBars());
        } else {
            ic.setSystemBarsBehavior(
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            ic.hide(android.view.WindowInsets.Type.systemBars());
        }
    }

    /** 창·닫기 단추·넘김 단추·사진 영역 (px). onDraw 에서 매번 잰다. */
    private final RectF box = new RectF();
    private final RectF closeBox = new RectF();
    private final RectF prevBox = new RectF();
    private final RectF pageBox = new RectF();
    private final RectF nextBox = new RectF();
    private final RectF autoBox = new RectF();
    private final RectF fullBox = new RectF();
    private final RectF rotateBox = new RectF();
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
    /** 1배에서 좌우로 민 거리 — 손을 떼면 넘길지 정한다. */
    private float swipeDx;
    private VelocityTracker velocities;
    private final int maxFling;

    private long lastTapMs;
    private float lastTapX;
    private float lastTapY;
    private final Handler ui = new Handler(Looper.getMainLooper());

    /** 한 번 탭 — 두 번 탭(확대)과 구분하려고 잠깐 미뤄 둔다. */
    private final Runnable tapAction = new Runnable() {
        @Override
        public void run() {
            chrome = !chrome;
            applySystemBars(chrome);
            invalidate();
        }
    };

    /** 자동 넘김 규칙 (꺼짐 → 3초 → 5초). */
    private final Slideshow auto = new Slideshow();

    private final Runnable autoTick = new Runnable() {
        @Override
        public void run() {
            if (!auto.on()) return;
            int n = auto.advance(index, paths.length);
            if (n < 0) {
                stopAuto();     // 마지막 장 — 자연스럽게 멈춘다
                invalidate();
                return;
            }
            gotoImage(n, false);
            if (auto.on()) ui.postDelayed(this, auto.intervalMs());
        }
    };

    ImagePopup(Context c, String[] paths, int index, Listener l) {
        super(c);
        this.paths = (paths == null || paths.length == 0) ? new String[0] : paths;
        this.listener = l;
        this.index = GalleryNav.clamp(index, this.paths.length);
        setBackgroundColor(0x00000000);
        setClickable(true);
        setFocusable(true);
        pText.setTypeface(Dos.mono());
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        maxFling = ViewConfiguration.get(c).getScaledMaximumFlingVelocity();
        applySystemBars(true);      // 지난번 전체화면이 남긴 숨김을 되살린다
        gotoImage(this.index, false);
    }

    // ────────────────────────────────────── 사진 읽기

    /** 한 장 — 화면 크기에 맞춰 줄여 읽는다. */
    private static final class Shot {
        final Bitmap bmp;
        final String err;
        final int w;
        final int h;
        final long bytes;

        Shot(Bitmap b, String e, int w, int h, long by) {
            bmp = b;
            err = e;
            this.w = w;
            this.h = h;
            bytes = by;
        }
    }

    private static Shot decode(String path) {
        Bitmap b = null;
        String e = null;
        int w = 0;
        int h = 0;
        long by = 0;
        try {
            by = new File(path).length();
        } catch (RuntimeException ignored) {
        }
        try {
            BitmapFactory.Options bd = new BitmapFactory.Options();
            bd.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bd);
            w = bd.outWidth;
            h = bd.outHeight;
            int sample = 1;
            while ((w > 0 && w / sample > MAX_SIDE) || (h > 0 && h / sample > MAX_SIDE)) {
                sample *= 2;
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            b = BitmapFactory.decodeFile(path, o);
            if (b == null) e = "사진을 읽지 못했습니다";
        } catch (OutOfMemoryError m) {
            e = "사진이 너무 큽니다 — 다른 앱으로 열어 보세요";
        } catch (RuntimeException ex) {
            e = "사진을 읽지 못했습니다: " + ex.getMessage();
        }
        return new Shot(b, e, w, h, by);
    }

    /** index 번째 사진으로 — 넘길 때는 1배 맞춤으로 돌아간다. */
    private void gotoImage(int i, boolean manual) {
        if (paths.length == 0) return;
        if (manual) stopAuto();
        index = GalleryNav.clamp(i, paths.length);
        shot = null;
        fit = 0f;
        scale = 1f;
        tx = 0f;
        ty = 0f;
        rotation = 0;           // v1.0.9 — 장을 넘기면 회전도 처음으로
        swipeDx = 0f;
        invalidate();
        final int req = ++requestId;
        final String p = paths[index];
        Shot c = cache.get(p);
        if (c != null) {
            apply(req, c);
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                final Shot s = decode(p);
                post(new Runnable() {
                    public void run() {
                        cache.put(p, s);
                        apply(req, s);
                    }
                });
            }
        }).start();
    }

    /** 읽은 사진을 화면에 올리고 양옆 한 장씩 미리 읽는다. */
    private void apply(int req, Shot s) {
        if (req != requestId) return;
        shot = s;
        fit = 0f;
        scale = 1f;
        tx = 0f;
        ty = 0f;
        invalidate();
        preload(index - 1);
        preload(index + 1);
    }

    /** 바로 옆 사진을 뒤에서 미리 읽어 둔다 — 넘길 때 끊기지 않게. */
    private void preload(int i) {
        if (i < 0 || i >= paths.length) return;
        final String p = paths[i];
        if (cache.containsKey(p) || preloading.contains(p)) return;
        preloading.add(p);
        new Thread(new Runnable() {
            public void run() {
                final Shot s = decode(p);
                post(new Runnable() {
                    public void run() {
                        preloading.remove(p);
                        cache.put(p, s);
                    }
                });
            }
        }).start();
    }

    // ────────────────────────────────────── 자리 재기

    private float headH() {
        return Dos.dp(getContext(), 22);
    }

    /** 제목줄 아래 해상도·용량·배율 한 줄. */
    private float infoH() {
        return Dos.dp(getContext(), 14);
    }

    /** 아래 넘김 바 + 안내 한 줄. */
    private float footH() {
        return Dos.dp(getContext(), 24) + Dos.dp(getContext(), 13);
    }

    private void layoutBox() {
        int w = getWidth();
        int h = getHeight();
        if (!chrome) {
            // 전체화면 — 여백 없이 화면 끝까지.
            box.set(0f, 0f, w, h);
            closeBox.setEmpty();
            prevBox.setEmpty();
            pageBox.setEmpty();
            nextBox.setEmpty();
            autoBox.setEmpty();
            fullBox.setEmpty();
            rotateBox.setEmpty();
            imgArea.set(box);
            return;
        }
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

        // 아래 넘김 바 — 왼쪽 [◀ 이전] [3 / 12] [다음 ▶], 오른쪽 [자동 5초] [전체]
        float navTop = box.bottom - foot + Dos.dp(getContext(), 1);
        float navH = Dos.dp(getContext(), 23);
        float gap = Dos.dp(getContext(), 2);
        pText.setTextSize(Dos.sp(getContext(), 9f));
        float x = box.left + Dos.dp(getContext(), 4);
        float pw = Math.max(Dos.dp(getContext(), 40), pText.measureText("◀ 이전") + Dos.dp(getContext(), 10));
        prevBox.set(x, navTop, x + pw, navTop + navH);
        x += pw + gap;
        float cw = Math.max(Dos.dp(getContext(), 44), pText.measureText("99 / 99") + Dos.dp(getContext(), 8));
        pageBox.set(x, navTop, x + cw, navTop + navH);
        x += cw + gap;
        nextBox.set(x, navTop, x + pw, navTop + navH);

        float right = box.right - Dos.dp(getContext(), 4);
        float fw = Math.max(Dos.dp(getContext(), 34), pText.measureText("전체") + Dos.dp(getContext(), 10));
        fullBox.set(right - fw, navTop, right, navTop + navH);
        float aw = Math.max(Dos.dp(getContext(), 52), pText.measureText("자동 꺼짐") + Dos.dp(getContext(), 10));
        autoBox.set(fullBox.left - gap - aw, navTop, fullBox.left - gap, navTop + navH);
        // v1.0.9 — [회전 90°] 는 [자동] 왼쪽
        float rw2 = Math.max(Dos.dp(getContext(), 48), pText.measureText("회전 270°") + Dos.dp(getContext(), 10));
        rotateBox.set(autoBox.left - gap - rw2, navTop, autoBox.left - gap, navTop + navH);
    }

    /** 맞춤 배율을 잡고, 화면 크기가 바뀌었으면 보던 배율을 유지한다. */
    private void ensureFit() {
        if (shot == null || shot.bmp == null || imgArea.width() <= 0 || imgArea.height() <= 0) {
            return;
        }
        Bitmap b = shot.bmp;
        float f = PhotoFit.fit(b.getWidth(), b.getHeight(), imgArea.width(), imgArea.height(), rotation);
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

    private boolean atFit() {
        return GalleryNav.atFit(scale, fit);
    }

    private void clampPan() {
        if (shot == null || shot.bmp == null || imgArea.width() <= 0f) {
            tx = 0f;
            ty = 0f;
            return;
        }
        float[] d = PhotoFit.drawn(shot.bmp.getWidth(), shot.bmp.getHeight(), scale, rotation);
        float[] p = PhotoFit.clampPan(tx, ty, d[0], d[1], imgArea.width(), imgArea.height());
        tx = p[0];
        ty = p[1];
    }

    /** 배율을 바꾸되 (cx,cy) 아래에 있던 사진 부분이 그 자리에 남게 한다. */
    private void setScale(float want, float cx, float cy) {
        if (shot == null || shot.bmp == null || fit <= 0f) return;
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

    // ────────────────────────────────────── 넘기기·자동

    /** 이전(-1)/다음(+1) — 손으로 넘기면 자동 넘김은 멈춘다. */
    private void page(int dir) {
        int n = dir > 0 ? GalleryNav.next(index, paths.length)
                : GalleryNav.prev(index, paths.length);
        if (n < 0) {
            invalidate();
            return;
        }
        gotoImage(n, true);
        if (listener != null) listener.onPage(index, pathNow());
    }

    /** [자동] — 꺼짐 → 3초 → 5초 → 꺼짐. */
    private void cycleAuto() {
        int ms = auto.cycle();
        if (ms > 0) {
            // 마지막 장에서 켜면 첫 장부터 다시 돈다 (그대로 끝나 있으면 넘길 곳이 없다).
            if (Slideshow.atEnd(index, paths.length) && paths.length > 1) {
                gotoImage(0, false);
                if (listener != null) listener.onPage(index, pathNow());
            }
            setKeepScreenOn(true);
            ui.removeCallbacks(autoTick);
            ui.postDelayed(autoTick, ms);
        } else {
            setKeepScreenOn(false);
            ui.removeCallbacks(autoTick);
        }
        invalidate();
    }

    private void stopAuto() {
        if (auto.on()) {
            auto.stop();
            setKeepScreenOn(false);
            invalidate();
        }
        ui.removeCallbacks(autoTick);
    }

    private String pathNow() {
        if (paths.length == 0) return null;
        return paths[GalleryNav.clamp(index, paths.length)];
    }

    private String titleOf(String path) {
        if (path == null) return "";
        int i = path.lastIndexOf('/');
        return i >= 0 && i + 1 < path.length() ? path.substring(i + 1) : path;
    }

    // ────────────────────────────────────── 그리기

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(chrome ? 0xC8000000 : 0xFF000000);
        layoutBox();
        ensureFit();

        if (chrome) {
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
            String head = "사진 크게 보기 — " + titleOf(pathNow());
            c.drawText(fit(head, titleMax), box.left + Dos.dp(getContext(), 5),
                    box.top + headH() * 0.68f, pText);

            // 해상도 · 용량 · 배율 · 위치 — 제목줄 아래 한 줄
            pText.setTextSize(Dos.sp(getContext(), 9f));
            pText.setColor(Dos.PALE);
            c.drawText(fit(infoText(), box.width() - Dos.dp(getContext(), 10)),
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
        }

        // 사진 — 넘치는 부분은 사진 영역에서만 보인다(확대해도 창 밖으로 새지 않는다).
        c.save();
        c.clipRect(imgArea);
        pFill.setColor(0xFF000000);
        c.drawRect(imgArea, pFill);
        if (shot != null && shot.bmp != null && !shot.bmp.isRecycled()) {
            Bitmap b = shot.bmp;
            float dw = b.getWidth() * scale;
            float dh = b.getHeight() * scale;
            // v1.0.9 — 회전은 그릴 때만 canvas 에 얹고, 옮긴 거리(tx·ty)는 화면 기준이라
            // 회전한 상태에서도 손가락을 그대로 따라간다.
            c.save();
            c.translate(imgArea.centerX() + tx, imgArea.centerY() + ty);
            c.rotate(rotation);
            c.drawBitmap(b, null, new RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), pImg);
            c.restore();
        } else {
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 11f));
            pText.setColor(shot != null && shot.err != null ? Dos.YELLOW : Dos.PALE);
            String msg = shot == null ? "사진을 읽는 중…"
                    : (shot.err == null ? "사진을 읽는 중…" : shot.err);
            c.drawText(fit(msg, imgArea.width() - Dos.dp(getContext(), 12)),
                    imgArea.centerX(), imgArea.centerY(), pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }
        c.restore();

        if (chrome) {
            drawNav(c);
        }
        pText.setTextAlign(Paint.Align.LEFT);
    }

    /** 해상도·용량·배율·위치 한 줄. */
    private String infoText() {
        StringBuilder b = new StringBuilder();
        if (shot != null && shot.w > 0 && shot.h > 0) {
            b.append(shot.w).append(" × ").append(shot.h);
        }
        if (shot != null && shot.bytes > 0) {
            if (b.length() > 0) b.append("   ");
            b.append(Dos.size(shot.bytes));
        }
        if (shot != null && shot.bmp != null && fit > 0f) {
            if (b.length() > 0) b.append("   ");
            b.append("확대 ").append(String.format(Locale.US, "%.1f", scale / fit)).append("×");
        }
        if (paths.length > 0) {
            if (b.length() > 0) b.append("   ");
            b.append(GalleryNav.label(index, paths.length));
        }
        if (rotation != 0) {
            if (b.length() > 0) b.append("   ");
            b.append("회전 ").append(rotation).append("\u00B0");
        }
        return b.toString();
    }

    /** 아래 넘김 바 — [◀ 이전] N / M [다음 ▶] · [자동] · [전체] · 안내 한 줄. */
    private void drawNav(Canvas c) {
        pText.setTextSize(Dos.sp(getContext(), 9f));
        navKey(c, prevBox, "◀ 이전", GalleryNav.prev(index, paths.length) >= 0);
        navKey(c, nextBox, "다음 ▶", GalleryNav.next(index, paths.length) >= 0);
        // 위치 — 누르는 단추는 아니지만 같은 높이의 상자로 보여 준다
        pFill.setColor(Dos.BG);
        c.drawRect(pageBox, pFill);
        pLine.setColor(Dos.CYAN);
        c.drawRect(pageBox, pLine);
        pText.setColor(Dos.CYAN);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText(fit(GalleryNav.label(index, paths.length), pageBox.width() - Dos.dp(getContext(), 6)),
                pageBox.centerX(), pageBox.centerY() + pText.getTextSize() * 0.36f, pText);

        navKey(c, rotateBox, PhotoFit.label(rotation), true);
        navKey(c, autoBox, auto.label(), true);
        navKey(c, fullBox, "전체", true);

        // 안내 한 줄
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(Dos.sp(getContext(), 8.5f));
        pText.setColor(Dos.PALE);
        String hint = paths.length > 1
                ? "좌우로 밀기·좌우 1/3 탭 = 이전/다음   ·   한 번 탭 = 바 보이기   ·   두 번 탭 = 2.5배   ·   [회전] 90°"
                : "두 손가락 = 확대·축소   ·   한 번 탭 = 바 보이기   ·   두 번 탭 = 2.5배   ·   [회전] 90°";
        c.drawText(fit(hint, box.width() - Dos.dp(getContext(), 12)), box.centerX(),
                box.bottom - Dos.dp(getContext(), 3), pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    private void navKey(Canvas c, RectF r, String label, boolean enabled) {
        pFill.setColor(enabled ? Dos.CURSOR_BG : Dos.DIM);
        c.drawRect(r, pFill);
        pLine.setColor(enabled ? Dos.YELLOW : Dos.DIM);
        c.drawRect(r, pLine);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(enabled ? Dos.BLACK : Dos.BG);
        c.drawText(fit(label, r.width() - Dos.dp(getContext(), 6)), r.centerX(),
                r.centerY() + pText.getTextSize() * 0.36f, pText);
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
        if (velocities == null) velocities = VelocityTracker.obtain();
        velocities.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = lastY = ev.getY();
                dragging = true;
                moved = false;
                pinching = false;
                swipeDx = 0f;
                ui.removeCallbacks(tapAction);   // 미뤄 둔 한 번 탭은 새 손짓이 이어 받는다
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (ev.getPointerCount() >= 2) {
                    pinching = true;
                    moved = true;
                    stopAuto();             // 확대를 시작하면 자동 넘김은 멈춘다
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
                    if (atFit()) {
                        // 1배 — 좌우로 밀면 넘길 준비. 사진도 손가락을 따라 조금 움직인다(화면의 30%까지).
                        float max = imgArea.width() * 0.3f;
                        swipeDx = ev.getX() - downX;
                        if (swipeDx > max) swipeDx = max;
                        if (swipeDx < -max) swipeDx = -max;
                        tx = swipeDx;
                    } else {
                        // 확대 중 — 사진을 민다 (기존 방식).
                        tx += dx;
                        ty += dy;
                        clampPan();
                    }
                    lastX = ev.getX();
                    lastY = ev.getY();
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                // 손가락 하나가 떨어져도 남은 손가락으로 탭이 되지 않게 한다.
                return true;

            case MotionEvent.ACTION_UP: {
                dragging = false;
                if (pinching) {
                    pinching = false;
                    return true;
                }
                if (moved) {
                    if (atFit()) {
                        float vx = 0f;
                        if (velocities != null) {
                            velocities.computeCurrentVelocity(1000, maxFling);
                            vx = velocities.getXVelocity();
                        }
                        int step = GalleryNav.swipeStep(swipeDx, Math.round(imgArea.width()), vx);
                        swipeDx = 0f;
                        if (step != 0) {
                            page(step);
                            return true;
                        }
                        tx = 0f;        // 넘기지 않았으면 제자리로
                    }
                    invalidate();
                    return true;
                }
                tap(ev.getX(), ev.getY());
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                pinching = false;
                swipeDx = 0f;
                if (atFit()) tx = 0f;
                return true;

            default:
                return super.onTouchEvent(ev);
        }
    }

    /** 한 번 탭 — 단추·끝 탭을 먼저 보고, 가운데면 전체화면 토글(두 번 탭이면 확대). */
    private void tap(float x, float y) {
        if (chrome) {
            if (closeBox.contains(x, y)) {
                close();
                return;
            }
            if (!box.contains(x, y)) {
                close();
                return;
            }
            if (prevBox.contains(x, y)) {
                page(-1);
                return;
            }
            if (nextBox.contains(x, y)) {
                page(1);
                return;
            }
            if (autoBox.contains(x, y)) {
                cycleAuto();
                return;
            }
            if (fullBox.contains(x, y)) {
                chrome = false;         // [전체] — 화면 가득
                applySystemBars(false);
                invalidate();
                return;
            }
            if (rotateBox.contains(x, y)) {
                rotate();               // v1.0.9 — [회전] 90° 씩
                return;
            }
        }
        if (imgArea.contains(x, y)) {
            int step = PhotoFit.third(x, imgArea.left, imgArea.width());
            if (step != 0) {
                page(step);             // 가로 1/3 탭 = 이전/다음 (전체화면에서도)
                return;
            }
        }
        centerTap(x, y);
    }

    /** 가운데 탭 — 한 번이면 전체화면 토글, 같은 자리 두 번이면 2.5배 확대/맞춤. */
    private void centerTap(float x, float y) {
        long now = System.currentTimeMillis();
        boolean again = now - lastTapMs < 300
                && Math.abs(x - lastTapX) < Dos.dp(getContext(), 44)
                && Math.abs(y - lastTapY) < Dos.dp(getContext(), 44);
        if (again) {
            lastTapMs = 0;
            ui.removeCallbacks(tapAction);
            stopAuto();                 // 확대를 시작하면 자동 넘김은 멈춘다
            if (shot != null && shot.bmp != null && fit > 0f) {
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
        // 한 번 탭은 두 번 탭과 겹치지 않게 잠깐 미룬다.
        ui.removeCallbacks(tapAction);
        ui.postDelayed(tapAction, 240);
    }

    /**
     * v1.0.9 — [회전] 한 번에 90°. 회전하면 맞춤 배율이 다시 잡혀(세로 사진이 화면을 가로로 채운다)
     * 확대·패닝도 그 크기 기준으로 다시 제한된다.
     */
    private void rotate() {
        rotation = PhotoFit.next(rotation);
        fit = 0f;               // 새 각도로 맞춤 배율을 다시 잡는다
        scale = 1f;
        tx = 0f;
        ty = 0f;
        ensureFit();
        invalidate();
    }

    private void close() {
        stopAuto();
        ui.removeCallbacks(tapAction);
        if (listener != null) listener.onClose(index, pathNow());
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacksAndMessages(null);
        setKeepScreenOn(false);
        applySystemBars(true);          // 팝업을 닫으면 상태줄·내비게이션 바를 되살린다
        if (velocities != null) {
            velocities.recycle();
            velocities = null;
        }
        super.onDetachedFromWindow();
    }

    /** 뒤로 가기 — MainActivity 가 부른다. */
    boolean back() {
        close();
        return true;
    }

    /** 지금 보는 사진의 자리 — 뒤 패널 커서를 맞출 때 쓴다. */
    int currentIndex() {
        return index;
    }

    /** 전체화면인가 (시험·안내용). */
    boolean isFullscreen() {
        return !chrome;
    }
}
