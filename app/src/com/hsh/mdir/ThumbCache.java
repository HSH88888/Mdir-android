package com.hsh.mdir;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 아이콘 보기용 작은 그림 캐시 (v1.0.9).
 *
 * 3,000장이 넘는 폴더에서도 스크롤이 끊기지 않도록:
 *   · 지금 화면에 보이는(+한 줄 더) 타일만 {@link #request} 한다 — 목록 전체를 미리 읽지 않는다.
 *   · 읽기는 뒤쪽 실 두 개(스레드 풀)에서 하고, 다 읽으면 화면에 알려 다시 그리게 한다.
 *   · 읽은 그림은 {@link LruCache} 에 둔다 (메모리의 1/8, 24MB 까지). 넘으면 오래된 것부터 버린다.
 *   · 사진은 줄여 읽고(긴 변 360px), 동영상은 MediaMetadataRetriever 로 1초 지점 프레임을 잡는다.
 *   · 같은 파일을 여러 번 요청해도 한 번만 읽는다(pending).
 *
 * 두 패널이 하나를 함께 쓴다 — 같은 폴더를 양쪽에서 봐도 그림을 두 번 읽지 않는다.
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
    private final HashMap<String, List<Ready>> waiting = new HashMap<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static ThumbCache shared;

    /** 두 패널이 함께 쓰는 하나 — 처음 부를 때 만든다. */
    static synchronized ThumbCache shared() {
        if (shared == null) shared = new ThumbCache();
        return shared;
    }

    ThumbCache() {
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

    /**
     * 그림을 청한다 — 캐시에 있으면 곧바로 알려 주고, 없으면 뒤에서 읽어 다 읽은 뒤 알려 준다.
     * 같은 파일을 읽는 중이면 그 목록에만 더한다.
     */
    void request(final String path, final boolean video, Ready cb) {
        if (path == null) return;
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
                final Bitmap b = video ? videoThumb(path) : photoThumb(path);
                ui.post(new Runnable() {
                    public void run() {
                        pending.remove(path);
                        List<Ready> list = waiting.remove(path);
                        if (b != null) cache.put(path, b);
                        if (list != null) {
                            for (Ready r : list) r.onThumb(path, b);
                        }
                    }
                });
            }
        });
    }

    /** 사진 — 긴 변 MAX_SIDE 로 줄여 읽는다. */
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
            return BitmapFactory.decodeFile(path, o);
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

    /** 읽어 둔 그림을 모두 버린다 (테마·열 수가 크게 바뀌었거나 메모리를 비울 때). */
    void clear() {
        cache.evictAll();
    }
}
