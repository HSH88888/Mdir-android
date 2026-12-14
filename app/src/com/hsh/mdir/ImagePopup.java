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
 * 사진 크게 보기 — 한 폴더(또는 검색·최근 목록)의 그림을 차례로 넘겨 보는 뷰어 (v1.0.10).
 *
 *   ┌──────────────────────────────────────────────────────────┐
 *   │ 사진 크게 보기 — 003.png                          [✕]    │  ← 청록 제목줄 · 해상도·용량·배율·위치
 *   ├──────────────────────────────────────────────────────────┤
 *   │                                                          │
 *   │                         (사진)                           │  ← 좌우로 밀면 이전/다음 · 확대하면 사진 밀기
 *   │                                                          │
 *   ├──────────────────────────────────────────────────────────┤
 *   │ [◀ 이전]            [3 / 12]            [다음 ▶]         │  ← 1줄 · 높이 44dp
 *   │ [회전하기] [고정] [자동맞춤] [◀] [자동 넘김 3초] [▶] [전체] [종료] │  ← 2줄 · 44dp (v1.0.31)
 *   └──────────────────────────────────────────────────────────┘
 *
 *  · v1.0.10 — 아래 바를 2줄로 나누고 단추를 키보드 단추(38dp)보다 큰 44dp 로 키웠다.
 *    위치 칸은 `2906 / 2906` 같은 가장 긴 글자도 들어가게 잡아 숫자가 잘리지 않는다.
 *  · [회전] 0° → 90° → 180° → 270° — 회전한 채로 확대·패닝이 그대로 맞는다
 *  · [고정] OFF 면 장을 넘길 때 0° 로 돌아가고, ON 이면 지금 각도를 다음 장에도 유지한다
 *  · [자동맞춤] ON 이면 장을 열거나 넘길 때 순수 Rust(`mdir_core::photo`)가 사진·화면 크기를
 *    비교해 고른 각도(0°/90°)로 돌려 여백 없이 꽉 차게 보여 준다 — 수동 [회전] 을 누르면 꺼진다
 *  · 좌우 스와이프(1배일 때) · 사진 **양 끝 20%** 탭 = 이전/다음 · **가운데 60%** 탭 = 위·아래 바 토글
 *    (일반 화면·전체화면 모두 같다. 가운데 두 번 탭은 2.5배 확대라 한 번 탭과 구분해 잠깐 미룬다)
 *    v1.0.27 — 예전에는 좌우 1/3 이었는데, 가운데를 넓혀 잘못 넘기는 일을 줄였다.
 *  · 두 번 탭 = 2.5배 ↔ 맞춤 · 두 손가락 = 확대·축소(맞춤~8배) · 확대 중에는 사진을 민다
 *  · v1.0.31 — **[자동 넘김]** 을 누르면 **기본 3초**로 켜지고(노란 단추 `자동 넘김 3초`),
 *    켜져 있을 때 다시 누르면 꺼진다. 양옆 **[◀] [▶]** 는 간격을 **1초씩** 줄이거나 늘리며
 *    (1초~30초) 지금 기다리는 타이머를 그 자리에서 새 간격으로 다시 건다 — 꺼져 있으면
 *    조절할 간격이 없어 두 화살표는 어둡게(못 누름) 보인다.
 *    켜져 있으면 그 간격으로 다음 장, 마지막에서 멈춤, 화면 꺼짐 방지.
 *  · v1.0.31 — **[회전 0°] → [회전하기]** — 각도 숫자는 단추에 쓰지 않는다(정보 줄이 보여 준다).
 *  · [전체] = 제목줄·아래 바·시스템 바까지 숨김 · [✕] · [종료] · 뒤로 가기 = 닫기
 *  · v1.0.27 — 2줄 맨 오른쪽에 **[종료]** 를 더했다(여섯 칸). 폭은 글자 길이에 비례해
 *    나누므로(`PhotoBars.row2Weights`) 접은 화면(374dp)에서도 여섯 글자가 잘리지 않는다.
 *  · v1.0.24 — 창을 화면 전체(상태바·내비게이션 바 안쪽 100%)에 꽉 채우고 하단 2줄 단추를
 *    화면 맨 아래에 붙였다 — 사진 자리(imgArea)가 예전보다 크게 넓어진다.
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

    /** v1.0.9 — 회전 각도 (0·90·180·270). [고정] 이 꺼져 있으면 장을 넘길 때 0° 로 돌아간다. */
    private int rotation;

    /** v1.0.10 — [고정] ON 이면 지금 각도를 다음·이전 장에도 그대로 쓴다. */
    private boolean lockRot;
    /** v1.0.10 — [자동맞춤] ON 이면 장마다 Rust 가 고른 각도(0/90°)로 돌린다. */
    private boolean autoFit;
    /** v1.0.10 — 사진을 읽은 뒤 화면 크기를 알고 나서 자동 각도를 잰다. */
    private boolean needAuto;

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
    /** v1.0.31 — 자동 넘김 간격을 1초씩 조절하는 [◀] · [▶] 자리. */
    private final RectF autoMinusBox = new RectF();
    private final RectF autoPlusBox = new RectF();
    private final RectF fullBox = new RectF();
    private final RectF rotateBox = new RectF();
    /** v1.0.10 — [고정] · [자동맞춤] 단추 자리. v1.0.27 — [종료] 단추 자리. */
    private final RectF lockBox = new RectF();
    private final RectF fitBox = new RectF();
    private final RectF exitBox = new RectF();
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
            toggleChrome();
        }
    };

    /** 자동 넘김 규칙. v1.0.31 — 기본 3초로 켜고 끄기 + [◀] [▶] 1초 조절. */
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
            int orient = ExifFix.orientation(path);          // v1.0.24 — 카톡·카메라 사진이 눕지 않게
            int[] up = ExifFix.size(orient, bd.outWidth, bd.outHeight);
            w = up[0];
            h = up[1];
            int rawW = bd.outWidth;
            int rawH = bd.outHeight;
            int sample = 1;
            while ((rawW > 0 && rawW / sample > MAX_SIDE) || (rawH > 0 && rawH / sample > MAX_SIDE)) {
                sample *= 2;
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            b = BitmapFactory.decodeFile(path, o);
            if (b == null) {
                e = "사진을 읽지 못했습니다";
            } else {
                // 정방향으로 돌린 뒤부터 모든 계산(맞춤·확대·패닝)은 이 비트맵 크기로 한다.
                b = ExifFix.upright(b, orient);
            }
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
        // v1.0.10 — [고정] 이면 지금 각도를 그대로 이어 가고, [자동맞춤] 이면 사진을 읽은 뒤
        // Rust 가 고른 각도로, 둘 다 아니면 0° 로 돌아간다(장을 넘기면 회전도 처음으로).
        if (!lockRot && !autoFit) rotation = 0;
        needAuto = autoFit;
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
        needAuto = autoFit;     // 화면 크기를 아는 지금, 자동 각도를 잰다 (ensureFit)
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

    /** 1dp 의 px 값 — 자리 계산은 PhotoBars 가 밀도만 받아 한다. */
    private float density() {
        return getContext().getResources().getDisplayMetrics().density;
    }

    /** 아래 2줄 단추 바 + 안내 한 줄 (v1.0.10 — PhotoBars). */
    private float footH() {
        return PhotoBars.footH(density());
    }

    private static void setRect(RectF r, float[] a) {
        r.set(a[0], a[1], a[0] + a[2], a[1] + a[3]);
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
            autoMinusBox.setEmpty();
            autoPlusBox.setEmpty();
            fullBox.setEmpty();
            rotateBox.setEmpty();
            lockBox.setEmpty();
            fitBox.setEmpty();
            exitBox.setEmpty();
            imgArea.set(box);
            return;
        }
        // v1.0.24 — 팝업 박스를 없애고 **가용 화면 전체**를 쓴다.
        //  예전에는 둘레를 6%·8% 비워 두어 위아래·양옆에 어두운 여백이 크게 남고, 그 위에
        //  하단 단추 바가 떠 있는 것처럼 보였다. 지금은 창 전체가 곧 팝업 상자다
        //  (상태바·내비게이션 바는 window 가 이미 빼고 준 높이라 그 안쪽 100% 를 쓴다).
        float mx = 0f;
        float my = 0f;
        float bw = Math.max(Dos.dp(getContext(), 160), w);
        float bh = Math.max(Dos.dp(getContext(), 160), h);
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

        // 아래 2줄 단추 바 (v1.0.10) — 자리는 PhotoBars 가 잰다.
        //   1줄 [◀ 이전] [3 / 12] [다음 ▶]
        //   2줄 [회전하기] [고정] [자동맞춤] [◀] [자동 넘김] [▶] [전체] [종료]
        //   (v1.0.27 — 2줄은 지금 글자 길이에 비례해 폭을 나눈다 · v1.0.31 — 여덟 칸)
        float[][] s = PhotoBars.slots(box.left, box.bottom - foot, box.width(), density(),
                row2Labels());
        setRect(prevBox, s[PhotoBars.PREV]);
        setRect(pageBox, s[PhotoBars.PAGE]);
        setRect(nextBox, s[PhotoBars.NEXT]);
        setRect(rotateBox, s[PhotoBars.ROTATE]);
        setRect(lockBox, s[PhotoBars.LOCK]);
        setRect(fitBox, s[PhotoBars.AUTOFIT]);
        setRect(autoMinusBox, s[PhotoBars.AUTO_MINUS]);
        setRect(autoBox, s[PhotoBars.AUTO]);
        setRect(autoPlusBox, s[PhotoBars.AUTO_PLUS]);
        setRect(fullBox, s[PhotoBars.FULL]);
        setRect(exitBox, s[PhotoBars.CLOSE]);
    }

    /** 2줄에 지금 그릴 글자 여덟 개 — 자리(폭)와 그리기가 같은 값을 쓰게 한 곳에서 만든다. */
    private String[] row2Labels() {
        return new String[]{
                PhotoFit.rotateBtn(),
                PhotoFit.lockLabel(lockRot),
                PhotoFit.autoFitLabel(autoFit),
                "\u25C0",
                auto.label(),
                "\u25B6",
                "전체",
                "종료",
        };
    }

    /** 맞춤 배율을 잡고, 화면 크기가 바뀌었으면 보던 배율을 유지한다. */
    private void ensureFit() {
        if (shot == null || shot.bmp == null || imgArea.width() <= 0 || imgArea.height() <= 0) {
            return;
        }
        if (needAuto) {
            needAuto = false;
            int deg = autoRotation();
            if (deg >= 0 && PhotoFit.norm(deg) != rotation) {
                rotation = PhotoFit.norm(deg);
                fit = 0f;
                scale = 1f;
                tx = 0f;
                ty = 0f;
            }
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

    /** v1.0.31 — [자동 넘김]. 꺼져 있으면 기본 3초로 켜고, 켜져 있으면 끈다. */
    private void cycleAuto() {
        int ms = auto.toggle();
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

    /**
     * v1.0.31 — [◀](-1)·[▶](+1). 자동 넘김 간격을 1초씩 바꾸고, **지금 기다리는 타이머를
     * 곧바로 새 간격으로 다시 건다** — 다음 장까지 남은 시간이 그 자리에서 바뀐다.
     * 꺼져 있으면 조절할 간격이 없으므로 아무것도 하지 않는다(단추도 어둡다).
     */
    private void bumpAuto(int dir) {
        if (!auto.on()) return;
        auto.bump(dir);
        setKeepScreenOn(true);
        ui.removeCallbacks(autoTick);
        ui.postDelayed(autoTick, auto.intervalMs());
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
        // [고정]·[자동맞춤] 켜짐은 아래 단추가 노란 바탕으로 보여 준다 — 여기 또 쓰지 않는다.
        return b.toString();
    }

    /**
     * 아래 2줄 단추 바 (v1.0.10 · v1.0.27) — 1줄 [◀ 이전] [3 / 12] [다음 ▶],
     * 2줄 [회전하기] [고정] [자동맞춤] [◀] [자동 넘김 3초] [▶] [전체] [종료], 맨 아래 안내 한 줄.
     * 글자는 12.5~15sp 로 키웠고, 칸이 좁으면 글자만 조금 줄여 절대 잘리지 않게 한다.
     */
    private void drawNav(Canvas c) {
        float d = density();
        navKey(c, prevBox, "◀ 이전", GalleryNav.prev(index, paths.length) >= 0, false, 13f);
        navKey(c, nextBox, "다음 ▶", GalleryNav.next(index, paths.length) >= 0, false, 13f);

        // 위치 — 누르는 단추는 아니지만 같은 높이의 상자로 보여 준다.
        //   가장 긴 글자(`2906 / 2906`)도 잘리지 않게 폭이 모자라면 글자만 줄인다.
        pFill.setColor(Dos.BG);
        c.drawRect(pageBox, pFill);
        pLine.setColor(Dos.CYAN);
        c.drawRect(pageBox, pLine);
        pText.setColor(Dos.CYAN);
        pText.setTextAlign(Paint.Align.CENTER);
        String at = GalleryNav.label(index, paths.length);
        float size = 15f;
        for (; size > 11f; size -= 0.5f) {
            pText.setTextSize(Dos.sp(getContext(), size));
            if (pText.measureText(at) <= pageBox.width() - 8f * d) break;
        }
        c.drawText(at, pageBox.centerX(), pageBox.centerY() + pText.getTextSize() * 0.36f, pText);

        String[] row2 = row2Labels();
        navKey(c, rotateBox, row2[0], true, false, 12.5f);
        navKey(c, lockBox, row2[1], true, lockRot, 12.5f);
        navKey(c, fitBox, row2[2], true, autoFit, 12.5f);
        // v1.0.31 — [◀] [▶] 는 자동 넘김이 켜져 있을 때만 바뀔 간격이 있다(꺼지면 어둡다).
        navKey(c, autoMinusBox, row2[3], auto.on(), false, 13f);
        navKey(c, autoBox, row2[4], true, auto.on(), 12.5f);
        navKey(c, autoPlusBox, row2[5], auto.on(), false, 13f);
        navKey(c, fullBox, row2[6], true, false, 12.5f);
        navKey(c, exitBox, row2[7], true, false, 12.5f);   // v1.0.27 — 닫기

        // 안내 한 줄
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(Dos.sp(getContext(), 9f));
        pText.setColor(Dos.PALE);
        String hint = paths.length > 1
                ? "가운데 탭 = 바 토글 · 양끝 20% = 이전/다음 · 밀어서 넘기기 · 두 번 탭 = 2.5배"
                : "가운데 탭 = 바 토글 · 두 번 탭 = 2.5배 · 두 손가락 = 확대·축소";
        c.drawText(fit(hint, box.width() - Dos.dp(getContext(), 12)), box.centerX(),
                box.bottom - 4f * d, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    /**
     * 단추 하나 — 켜짐(on)은 노란 바탕 + 검은 글씨, 꺼짐은 청록 바탕 + 검은 글씨,
     * 못 누르는 자리는 어두운 바탕. 글자가 칸보다 넓으면 9sp 까지 줄여 맞춘다(잘림 없음).
     */
    private void navKey(Canvas c, RectF r, String label, boolean enabled, boolean on, float sizeSp) {
        if (r.width() <= 0f || r.height() <= 0f) return;
        float d = density();
        pFill.setColor(!enabled ? Dos.DIM : (on ? Dos.YELLOW : Dos.CURSOR_BG));
        c.drawRect(r, pFill);
        pLine.setColor(enabled ? Dos.YELLOW : Dos.DIM);
        c.drawRect(r, pLine);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(enabled ? Dos.BLACK : Dos.BG);
        float size = sizeSp;
        for (; size > 9f; size -= 0.5f) {
            pText.setTextSize(Dos.sp(getContext(), size));
            if (pText.measureText(label) <= r.width() - 8f * d) break;
        }
        c.drawText(fit(label, r.width() - 8f * d), r.centerX(),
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

    /**
     * 한 번 탭 (v1.0.10 · v1.0.27) — ① 단추를 먼저 본다 ② 사진 **양 끝 20%** 는 이전/다음
     * ③ 사진 **가운데 60%** 는 위·아래 바 토글(두 번 탭이면 2.5배) ④ 사진 밖은 바 토글.
     * 전체화면에서도 같은 규칙이다. (v1.0.24 — 창이 화면을 꽉 채워 "바깥"은 없어졌다)
     */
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
            if (rotateBox.contains(x, y)) {
                rotate();               // [회전] 90° 씩 — 자동맞춤은 꺼진다
                return;
            }
            if (lockBox.contains(x, y)) {
                toggleLock();           // [고정] — 지금 각도를 다음 장에도
                return;
            }
            if (fitBox.contains(x, y)) {
                toggleAutoFit();        // [자동맞춤] — Rust 가 고른 각도로
                return;
            }
            if (autoMinusBox.contains(x, y)) {
                bumpAuto(-1);           // [◀] — 자동 넘김을 1초 짧게 (v1.0.31)
                return;
            }
            if (autoBox.contains(x, y)) {
                cycleAuto();            // [자동 넘김] — 기본 3초로 켜기 / 끄기
                return;
            }
            if (autoPlusBox.contains(x, y)) {
                bumpAuto(+1);           // [▶] — 자동 넘김을 1초 길게 (v1.0.31)
                return;
            }
            if (fullBox.contains(x, y)) {
                chrome = false;         // [전체] — 화면 가득
                applySystemBars(false);
                invalidate();
                return;
            }
            if (exitBox.contains(x, y)) {
                close();                // [종료] — [✕]·뒤로 가기와 같다 (v1.0.27)
                return;
            }
        }
        if (imgArea.contains(x, y)) {
            int step = PhotoFit.edgeZone(x, imgArea.left, imgArea.width());
            if (step != 0) {
                page(step);             // 양 끝 20% 탭 = 이전/다음 (전체화면에서도)
                return;
            }
            centerTap(x, y);            // 가운데 60% — 한 번이면 바 토글
            return;
        }
        toggleChrome();                 // 사진 밖(테두리·바 여백) — 바 접기/되살리기
    }

    /**
     * 화면이 돌아갔다(회전·반접힘) — v1.0.11. 자리·맞춤 배율은 그릴 때마다(getWidth/getHeight)
     * 다시 재므로 여기서는 전체화면 상태에 맞춰 시스템 바만 다시 맞춘다.
     */
    void onConfigChanged() {
        applySystemBars(chrome);
        invalidate();
    }

    /** 위·아래 테두리와 바를 켜고 끈다 — 화면 끝까지 볼 때. */
    private void toggleChrome() {
        chrome = !chrome;
        applySystemBars(chrome);
        invalidate();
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
     * v1.0.10 — 손으로 돌리면 [자동맞춤] 은 꺼진다(내가 정한 각도를 따른다). [고정] 이 켜져 있으면
     * 이 각도가 다음·이전 장에도 이어진다.
     */
    private void rotate() {
        rotation = PhotoFit.next(rotation);
        autoFit = false;
        needAuto = false;
        fit = 0f;               // 새 각도로 맞춤 배율을 다시 잡는다
        scale = 1f;
        tx = 0f;
        ty = 0f;
        ensureFit();
        invalidate();
    }

    /**
     * v1.0.10 — [고정]. 켜면 지금 각도를 다음·이전 장에도 그대로 쓴다.
     * 꺼져 있으면 장을 넘길 때 0° 로 돌아간다. [자동맞춤] 과는 함께 쓸 수 없어 자동을 끈다
     * (고정한 각도를 자동이 매번 덮어쓰면 고정의 뜻이 없어진다).
     */
    private void toggleLock() {
        lockRot = !lockRot;
        if (lockRot) autoFit = false;
        invalidate();
    }

    /**
     * v1.0.10 — [자동맞춤]. 켜면 장을 열거나 넘길 때 순수 Rust(`mdir_core::photo`)가
     * 사진·화면 크기를 비교해 고른 각도(0°/90°)로 돌려 여백 없이 꽉 차게 보여 준다.
     * [고정] 과는 함께 쓸 수 없다.
     */
    private void toggleAutoFit() {
        autoFit = !autoFit;
        if (autoFit) lockRot = false;
        needAuto = autoFit;
        fit = 0f;
        scale = 1f;
        tx = 0f;
        ty = 0f;
        invalidate();
    }

    /**
     * v1.0.10 — 자동맞춤 각도. 순수 Rust 엔진(`mdir_core::photo::best_rotation`)이
     * 사진 크기와 뷰어 영역을 비교해 0° / 90° 를 고르고, JNI `MdirCore.photoRotation` 이
     * JSON 으로 돌려준다. 엔진을 부를 수 없으면 같은 규칙으로 자바가 잰다.
     */
    private int autoRotation() {
        if (shot == null || shot.bmp == null || imgArea.width() <= 0f || imgArea.height() <= 0f) {
            return rotation;
        }
        int pw = shot.bmp.getWidth();
        int ph = shot.bmp.getHeight();
        int vw = Math.round(imgArea.width());
        int vh = Math.round(imgArea.height());
        int deg = -1;
        try {
            deg = PhotoFit.parseDeg(MdirCore.photoRotation(pw, ph, vw, vh));
        } catch (Throwable ignored) {
            deg = -1;               // 엔진이 없거나 부르지 못했다 — 아래 대체 계산
        }
        if (deg < 0) deg = PhotoFit.bestDegrees(pw, ph, imgArea.width(), imgArea.height());
        return PhotoFit.norm(deg);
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
