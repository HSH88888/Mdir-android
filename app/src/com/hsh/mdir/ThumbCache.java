package com.hsh.mdir;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 아이콘 보기·[파일 정보]용 작은 그림 캐시 (v1.0.9, v1.0.12 에서 APK·PDF·음악까지).
 *
 * 3,000장이 넘는 폴더에서도 스크롤이 끊기지 않도록:
 *   · 지금 화면에 보이는(+한 줄 더) 타일만 {@link #request} 한다 — 목록 전체를 미리 읽지 않는다.
 *   · 읽기는 뒤쪽 실 두 개(스레드 풀)에서 하고, 다 읽으면 화면에 알려 다시 그리게 한다.
 *   · 읽은 그림은 {@link LruCache} 에 둔다 (메모리의 1/8, 24MB 까지). 넘으면 오래된 것부터 버린다.
 *   · 같은 파일을 여러 번 요청해도 한 번만 읽는다(pending).
 *
 * 읽는 방법은 {@link MediaScan} 의 그림 종류(T_*)가 고른다:
 *   · 사진      — 줄여 읽는다(긴 변 360px)
 *   · 동영상    — MediaMetadataRetriever 로 1초 지점 프레임
 *   · APK       — PackageManager.getPackageArchiveInfo 로 실제 앱 아이콘(AdaptiveIconDrawable 포함)
 *                 → sourceDir·publicSourceDir 를 반드시 채운 뒤 loadIcon, 비트맵 ARGB_8888 ≤ 360px
 *   · PDF       — PdfRenderer 로 첫 장을 흰 바탕에 그린다(긴 변 ≤ 360px)
 *   · 음악      — MediaMetadataRetriever.getEmbeddedPicture() 로 앨범 아트(≤ 360px)
 *
 * 두 패널과 [파일 정보] 창이 하나를 함께 쓴다 — 같은 폴더를 양쪽에서 봐도 그림을 두 번 읽지 않는다.
 */
class ThumbCache {

    interface Ready {
        /** 다 읽었다 — 화면을 다시 그린다 (UI 스레드에서 부른다). */
        void onThumb(String path, Bitmap bmp);
    }

    /** 읽어 둔 그림의 긴 변 (px) — 2열(아주 크게)에서도 크게 깨지지 않을 만큼. */
    static final int MAX_SIDE = 360;
    /** 캐시 최대 크기 (KB) — 기기 메모리의 1/8, 24MB 상한. */
    static final int MAX_KB = 24 * 1024;

    private final LruCache<String, Bitmap> cache;
    private final ExecutorService pool;
    private final HashSet<String> pending = new HashSet<>();
    /** 한 번 읽어 봤지만 그림이 없던 파일 — 다시 그릴 때마다 되풀이해 읽지 않게 기억한다. */
    private final HashSet<String> failed = new HashSet<>();
    private final HashMap<String, List<Ready>> waiting = new HashMap<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** APK 아이콘을 읽을 PackageManager 를 얻기 위한 앱 컨텍스트 (없으면 APK 아이콘만 건너뛴다). */
    private Context app;
    private static ThumbCache shared;

    /** 두 패널·[파일 정보]가 함께 쓰는 하나 — 처음 부를 때 만든다. */
    static synchronized ThumbCache shared() {
        if (shared == null) shared = new ThumbCache(null);
        return shared;
    }

    /** 앱 컨텍스트를 함께 넘겨 APK 실제 아이콘까지 읽게 한다 (v1.0.12). */
    static synchronized ThumbCache shared(Context c) {
        if (shared == null) shared = new ThumbCache(c == null ? null : c.getApplicationContext());
        else if (shared.app == null && c != null) shared.app = c.getApplicationContext();
        return shared;
    }

    private ThumbCache(Context app) {
        this.app = app;
        int maxKb = MAX_KB;
        try {
            int heapKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
            int eighth = heapKb / 8;
            if (eighth < maxKb) maxKb = Math.max(4 * 1024, eighth);
        } catch (RuntimeException ignored) {
        }
        cache = new LruCache<String, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(String key, Bitmap b) {
                if (b == null) return 0;
                return Math.max(1, b.getByteCount() / 1024);
            }
        };
        pool = Executors.newFixedThreadPool(2, new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "mdir-thumb");
                t.setPriority(Thread.MIN_PRIORITY);
                t.setDaemon(true);
                return t;
            }
        });
    }

    /** 이미 읽어 둔 그림 — 없으면 null (읽기를 걸지 않는다). */
    Bitmap get(String path) {
        if (path == null) return null;
        return cache.get(path);
    }

    /** 그림 종류를 모르는 옛 호출 — 사진/동영상만 구분한다. */
    void request(final String path, final boolean video, Ready cb) {
        request(path, video ? MediaScan.T_VIDEO : MediaScan.T_PHOTO, cb);
    }

    /**
     * 그림을 청한다 — 캐시에 있으면 곧바로 알려 주고, 없으면 뒤에서 읽어 다 읽은 뒤 알려 준다.
     * 같은 파일을 읽는 중이면 그 목록에만 더한다. `kind` 는 {@link MediaScan} 의 T_* 값.
     */
    void request(final String path, final int kind, Ready cb) {
        if (path == null || kind == MediaScan.T_NONE) return;
        if (failed.contains(path)) return;      // 그림이 없는 파일(깨진 APK·PDF·코덱)은 다시 읽지 않는다
        Bitmap have = cache.get(path);
        if (have != null) {
            if (cb != null) cb.onThumb(path, have);
            return;
        }
        if (cb != null) {
            List<Ready> list = waiting.get(path);
            if (list == null) {
                list = new ArrayList<>(2);
                waiting.put(path, list);
            }
            if (!list.contains(cb)) list.add(cb);
        }
        if (pending.contains(path)) return;
        pending.add(path);
        pool.execute(new Runnable() {
            public void run() {
                final Bitmap b = load(path, kind);
                ui.post(new Runnable() {
                    public void run() {
                        pending.remove(path);
                        List<Ready> list = waiting.remove(path);
                        if (b != null) cache.put(path, b);
                        else failed.add(path);
                        if (list != null) {
                            for (Ready r : list) r.onThumb(path, b);
                        }
                    }
                });
            }
        });
    }

    /** 뒤쪽 실에서 부르는 실제 읽기 — 종류에 따라 방법을 고른다. */
    Bitmap load(String path, int kind) {
        switch (kind) {
            case MediaScan.T_APK:
                return apkIcon(app, path);
            case MediaScan.T_PDF:
                return pdfThumb(path);
            case MediaScan.T_AUDIO:
                return audioThumb(path);
            case MediaScan.T_VIDEO:
                return videoThumb(path);
            case MediaScan.T_PHOTO:
                return photoThumb(path);
            default:
                return null;
        }
    }

    /** 사진 — 긴 변 MAX_SIDE 로 줄여 읽고, EXIF 방향대로 정방향으로 돌린다 (v1.0.24). */
    static Bitmap photoThumb(String path) {
        try {
            BitmapFactory.Options bd = new BitmapFactory.Options();
            bd.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bd);
            int w = bd.outWidth;
            int h = bd.outHeight;
            if (w <= 0 || h <= 0) return null;
            int sample = 1;
            while ((w / sample > MAX_SIDE) || (h / sample > MAX_SIDE)) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;    // 메모리 절반
            return ExifFix.upright(BitmapFactory.decodeFile(path, o), path);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 동영상 — 1초 지점 프레임. 코덱을 못 읽으면 null (타일은 ▶ 도스 아이콘으로 그린다). */
    static Bitmap videoThumb(String path) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(path);
            Bitmap b = null;
            try {
                b = r.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        MAX_SIDE, MAX_SIDE);
            } catch (RuntimeException ignored) {
            }
            if (b == null) b = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            return b;
        } catch (RuntimeException e) {
            return null;
        } catch (OutOfMemoryError e) {
            return null;
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * APK 실제 앱 아이콘 (v1.0.12).
     *
     * `getPackageArchiveInfo` 는 아이콘 리소스를 읽으려면 `applicationInfo.sourceDir` 와
     * `publicSourceDir` 를 apk 경로로 채워 두어야 한다 — 비어 있으면 loadIcon 이 null 이다.
     * AdaptiveIconDrawable 도 Drawable.draw 로 비트맵에 그려 넣으므로 그대로 나온다.
     * 패키지가 깨졌거나 아이콘이 없으면 null (부르는 쪽이 흰 APK 도스 아이콘으로 그린다).
     */
    static Bitmap apkIcon(Context ctx, String path) {
        if (ctx == null || path == null) return null;
        try {
            PackageManager pm = ctx.getPackageManager();
            PackageInfo info = pm.getPackageArchiveInfo(path, 0);
            if (info == null || info.applicationInfo == null) return null;
            info.applicationInfo.sourceDir = path;
            info.applicationInfo.publicSourceDir = path;
            Drawable d = info.applicationInfo.loadIcon(pm);
            return drawable(d);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Drawable 을 ARGB_8888 비트맵으로 (긴 변 MAX_SIDE 까지 줄여서). */
    static Bitmap drawable(Drawable d) {
        if (d == null) return null;
        try {
            if (d instanceof BitmapDrawable) {
                Bitmap b = ((BitmapDrawable) d).getBitmap();
                if (b != null && !b.isRecycled()) return b;
            }
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0 || h <= 0) {
                w = MAX_SIDE;
                h = MAX_SIDE;
            }
            float k = Math.min(1f, (float) MAX_SIDE / Math.max(w, h));
            int bw = Math.max(1, Math.round(w * k));
            int bh = Math.max(1, Math.round(h * k));
            Bitmap out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            d.setBounds(0, 0, bw, bh);
            d.draw(c);
            return out;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * PDF 첫 장 (v1.0.12) — PdfRenderer(API 21+)로 1페이지를 흰 바탕 위에 그린다(긴 변 ≤ MAX_SIDE).
     * 비밀번호가 걸렸거나 깨진 PDF 면 null.
     */
    static Bitmap pdfThumb(String path) {
        ParcelFileDescriptor fd = null;
        PdfRenderer renderer = null;
        PdfRenderer.Page page = null;
        try {
            fd = ParcelFileDescriptor.open(new File(path), ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            if (renderer.getPageCount() <= 0) return null;
            page = renderer.openPage(0);
            int pw = page.getWidth();
            int ph = page.getHeight();
            if (pw <= 0 || ph <= 0) return null;
            float k = Math.min(1f, (float) MAX_SIDE / Math.max(pw, ph));
            int bw = Math.max(1, Math.round(pw * k));
            int bh = Math.max(1, Math.round(ph * k));
            Bitmap out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.drawColor(Color.WHITE);           // PDF 는 투명 바탕이라 흰 종이로 깔아 준다
            page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return out;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Throwable t) {                 // PdfRenderer 는 깨진 파일에 예외를 던진다
            return null;
        } finally {
            if (page != null) {
                try {
                    page.close();
                } catch (RuntimeException ignored) {
                }
            }
            if (renderer != null) {
                try {
                    renderer.close();
                } catch (RuntimeException ignored) {
                }
            }
            if (fd != null) {
                try {
                    fd.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * 음악 파일 앨범 아트 (v1.0.12) — MediaMetadataRetriever.getEmbeddedPicture().
     * 그림이 안 박혀 있으면 null (음표 도스 아이콘으로 그린다).
     */
    static Bitmap audioThumb(String path) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(path);
            byte[] art = r.getEmbeddedPicture();
            if (art == null || art.length == 0) return null;
            BitmapFactory.Options bd = new BitmapFactory.Options();
            bd.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(art, 0, art.length, bd);
            int w = bd.outWidth;
            int h = bd.outHeight;
            if (w <= 0 || h <= 0) return null;
            int sample = 1;
            while ((w / sample > MAX_SIDE) || (h / sample > MAX_SIDE)) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;   // 앨범 아트는 정사각형·투명 모서리
            return BitmapFactory.decodeByteArray(art, 0, art.length, o);
        } catch (OutOfMemoryError e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
            }
        }
    }

    /** 읽어 둔 그림을 모두 버린다 (테마·열 수가 크게 바뀌었거나 메모리를 비울 때). */
    void clear() {
        cache.evictAll();
        failed.clear();
    }
}
