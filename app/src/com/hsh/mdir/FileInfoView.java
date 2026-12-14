package com.hsh.mdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * [파일 정보] 창 — 좁은 화면에서는 패널 아래·키보드 위에 붙는 한 줄 상자(v1.0.4),
 * 폭이 충분한 화면(펼친 폴드·가로)에서는 목록 오른쪽 세로 패널(v1.0.6)로 그린다.
 *
 *   한 줄 상자(가로)                       오른쪽 세로 패널(vertical)
 *   ┌──────────────────────────────────┐  ┌────────────┐
 *   │  ┌──────┐  이름                     │  │  ┌──────┐  │
 *   │  │ 아이콘│  전체 경로                 │  │  │ 아이콘│  │
 *   │  │/썸네일│  종류 · 크기 (바이트)       │  │  └──────┘  │
 *   │  └──────┘  수정 시각 · 권한          │  │  이름       │
 *   └──────────────────────────────────┘  │  경로       │
 *                                          │  종류·크기  │
 *                                          │  수정·권한  │
 *                                          └────────────┘
 *
 * 아이콘은 폴더·APK·ZIP·PDF·문서·음악·영상·그림을 도스 느낌의 선으로 직접 그린다.
 * v1.0.12 — 사진·동영상뿐 아니라 APK 실제 아이콘·PDF 첫 장·음악 앨범 아트도
 * {@link ThumbCache} 가 뒤에서 읽어 아이콘 칸에 그린다(다 읽으면 invalidate 로 다시 그린다).
 *
 * v1.0.7 — 그림 파일의 썸네일(아이콘)을 탭하면 {@link ImagePopup} 이 그 사진을 크게 띄운다.
 * 썸네일 오른쪽 아래에 확대 표시(⤢)를 그려 눌러도 된다는 것을 알 수 있게 했다.
 *
 * v1.0.24 — 세로 패널의 사진은 **원본 비율 그대로, 자르지 않고, 남는 자리만큼 가장 크게**
 * 그린다. 창(가로×남는 세로)과 사진 비율을 Rust(`MdirCore.photoInfoFit`)에 보내
 * **정방향과 90° 중 더 넓게 들어가는 쪽**을 골라 돌려 그린다 — 세로로 긴 창에 가로 사진이
 * 오면 90° 로 세로를 꽉 채우고, 경계선을 끌어 창을 넓히면 다시 정방향으로 돌아온다.
 * 사진은 목록 아이콘(360px)을 늘리지 않고 창 크기에 맞춰 따로 읽는다({@link PhotoPreview}).
 *
 * v1.0.25 — 폴더(`<DIR>`)에 커서가 서면 그 폴더의 **파일 개수 · 폴더 개수 · 총 용량**을
 * Rust(`MdirCore.dirStats`)가 뒤에서 세어 `파일 12개 · 폴더 3개` / `총 1.25 GB` 로 보여 준다.
 * 커서가 다른 항목으로 넘어가면 돌고 있던 계산을 곧 멈추고 글자를 지운다({@link #stopDirStats()}).
 * 같은 판에서 세로 패널의 사진 상자는 **사진 높이에 딱 맞춘다** — 예전에는 남는 세로를
 * 상자째 다 차지해 사진 위·아래에 빈 자리가 두 덩이로 생기고 정보 글자가 바닥으로 밀렸다.
 */
class FileInfoView extends View {

    /** 썸네일 탭 — 이 파일을 크게 보여 달라. */
    interface OnImageTap {
        void onImageTap(String path, String name);
    }

    /**
     * 영상 미리보기 탭 (v1.0.24b) — `[파일 정보]` 안에서 바로 재생한다.
     * `box` 는 미리보기가 차지한 자리(이 뷰 좌표)다 — 재생기가 같은 자리에 놓인다.
     */
    interface OnVideoTap {
        void onVideoTap(String path, RectF box);
    }

    /** 썸네일을 만들 파일 크기 한계 — 이보다 크면 아이콘만 그린다. */
    private static final long THUMB_MAX_BYTES = 32L * 1024 * 1024;
    /** APK·PDF 는 아이콘·첫 장만 읽으면 되므로 조금 더 큰 파일도 받는다. */
    private static final long ARCHIVE_MAX_BYTES = 80L * 1024 * 1024;

    private static final int KIND_FOLDER = 0;
    private static final int KIND_APK = 1;
    private static final int KIND_ZIP = 2;
    private static final int KIND_PDF = 3;
    private static final int KIND_DOC = 4;
    private static final int KIND_TEXT = 5;
    private static final int KIND_IMAGE = 6;
    private static final int KIND_AUDIO = 7;
    private static final int KIND_VIDEO = 8;
    private static final int KIND_OTHER = 9;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String name = "";
    private String path = "";
    private String kindName = "";
    private String sizeText = "";
    private String permText = "";
    private long mtime;
    private int kind = KIND_OTHER;
    private Bitmap thumb;
    /** 지금 아이콘 칸에 그릴 미리보기의 그림 종류 ({@link MediaScan#T_NONE} 이면 도스 아이콘). */
    private int thumbKind = MediaScan.T_NONE;
    /** 그 미리보기의 파일 경로 — 늦게 읽힌 그림이 다른 항목에 붙지 않게 대조한다. */
    private String thumbPath;
    /** 두 패널·[파일 정보]가 함께 쓰는 작은 그림 캐시 (v1.0.12). */
    private final ThumbCache thumbs;
    /** 뒤에서 다 읽었을 때 — 지금 보고 있는 파일의 그림이면 다시 그린다. */
    private final ThumbCache.Ready thumbReady = new ThumbCache.Ready() {
        @Override
        public void onThumb(String path, Bitmap bmp) {
            if (path != null && path.equals(thumbPath)) {
                thumb = bmp;
                invalidate();
            }
        }
    };
    /** 세로 패널로 그리는가 — 펼친 폴드·가로 화면의 오른쪽 [파일 정보] (v1.0.6). */
    private boolean vertical;
    /** 지금 목록 글자 크기 (sp) — 이 창의 글자도 같은 배율로 키우고 줄인다 (v1.0.17). */
    private float textSp = InfoText.BASE_SP;
    /** 썸네일을 탭했을 때 알려 줄 곳 (v1.0.7). */
    private OnImageTap imageTap;
    /** 영상 미리보기를 탭했을 때 알려 줄 곳 (v1.0.24b). */
    private OnVideoTap videoTap;
    /** 지금 그려진 아이콘(썸네일) 상자 — 탭 판정에 쓴다. */
    private final RectF iconBox = new RectF();
    /** 사진·영상이 실제로 그려진 사각형 (상자 안 가운데) — 재생기를 같은 자리에 놓는다. */
    private final RectF photoRect = new RectF();
    /** 마지막으로 고른 회전 각도 (0/90) — 재생기에 넘긴다. */
    private int lastDeg;
    /** 마지막으로 알린 사각형 — 자리가 바뀜때만 알린다. */
    private final RectF reportedRect = new RectF();
    /** 미리보기 자리가 바뀌었다 — 부르는 쪽이 재생기를 다시 놓는다. */
    private Runnable previewMoved;

    // ────────────────────────────── v1.0.24 사진 큰 미리보기·Rust 맞춤

    /** 큰 미리보기 캐시 — 파일@해상도 하나가 몇 MB 라 서너 장만 둔다(12MB 상한). */
    private static LruCache<String, PhotoPreview.Shot> previewCache;
    /** 미리보기 읽기 실 — 파일 하나씩 차례대로(목록을 빨리 넘겨도 메모리가 늘지 않는다). */
    private static ExecutorService previewPool;
    /** 화면에 알리는 실 (UI 스레드). */
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** 지금 세로 패널에 크게 그릴 정방향 미리보기와 그 원본 크기. */
    private Bitmap big;
    private int bigW;
    private int bigH;
    /** 큰 미리보기를 읽어 둔 파일·해상도 (다른 파일로 옮겼는지 대조). */
    private String bigPath;
    private int bigSide;
    /** 이 미리보기가 영상 프레임인가 (그림이면 false) — ▶ 표시를 얹는 데 쓴다. */
    private boolean bigVideo;
    /** 읽기 요청 번호 — 늦게 온 그림을 버린다. */
    private int previewReq;
    /** 마지막으로 Rust 에 물어본 (사진 크기·창 크기)와 그 답 — 매번 JNI 를 부르지 않는다. */
    private int[] fitKey;
    private int[] fitVal;

    // ────────────────────────────── v1.0.25 폴더 개수·용량

    /** 폴더를 세는 실 — 하나씩 차례대로(앞 계산은 곧 멈추므로 밀리지 않는다). */
    private static ExecutorService dirPool;
    /** 지금 폴더 계산 요청 번호 — 커서가 옮겨 가면 늘려 이전 계산을 멈춘다. */
    private int dirGen;
    /** `파일 12개 · 폴더 3개` — 세는 중에는 안내, 폴더가 아니면 빈 값. */
    private String dirCountText = "";
    /** `총 1.25 GB` — 다 세면 채운다. */
    private String dirSizeText = "";
    /** 경계선을 끄는 중인가 — 이때는 폭이 px 단위로 계속 바뀌므로 사진을 다시 읽지 않는다. */
    private boolean liveResize;

    /**
     * 경계선을 끄는 동안인지 알린다 (v1.0.25).
     *
     * 끄는 동안에는 창 폭이 손가락을 따라 매 순간 바뀌어, `onSizeChanged` 마다 새 해상도로
     * 사진을 다시 읽으면 읽기 실이 메모리·CPU 를 잡아먹어 끌기가 버벅인다. 그동안은 읽어 둔
     * 그림을 새 상자에 맞춰 늘려 그리기만 하고, **손을 뗐을 때 한 번만** 고화질로 다시 읽는다.
     */
    void setLiveResize(boolean on) {
        if (liveResize == on) return;
        liveResize = on;
        if (!on && vertical && bigPath != null && wantSide() != bigSide) {
            requestBig(bigPath, bigVideo);      // 손을 뗏다 — 이 폭에 맞는 해상도로 한 번만
        }
        invalidate();
    }

    FileInfoView(Context c) {
        super(c);
        thumbs = ThumbCache.shared(c);
        pText.setTypeface(Dos.mono());
        pText.setTextSize(Dos.sp(c, InfoText.NAME_SP));
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        setBackgroundColor(Dos.BG);
        setClickable(true);
    }

    /** 썸네일 탭을 받을 곳을 정한다 — MainActivity 가 사진 크게 보기 팝업을 연다. */
    void setOnImageTap(OnImageTap l) {
        imageTap = l;
    }

    /** 영상 미리보기 탭을 받을 곳을 정한다 — MainActivity 가 그 자리에서 재생한다 (v1.0.24b). */
    void setOnVideoTap(OnVideoTap l) {
        videoTap = l;
    }

    /** 미리보기 자리(또는 각도)가 바뀌었다 — 재생기를 같은 자리로 다시 놓는 데 쓴다. */
    void setOnPreviewMoved(Runnable r) {
        previewMoved = r;
    }

    /** 지금 그려진 미리보기(사진·영상) 자리 — 재생기를 같은 자리에 놓는다. */
    RectF previewBox() {
        return photoRect.width() > 0 ? new RectF(photoRect) : new RectF(iconBox);
    }

    /** 미리보기에 고른 각도 (0 또는 90). */
    int previewDeg() {
        return lastDeg;
    }

    /** 지금 영상 미리보기가 떠 있는가 (큰 프레임을 읽었고 영상 파일). */
    boolean videoReady() {
        return kind == KIND_VIDEO && big != null && photoRect.width() > 0;
    }

    /** 지금 커서 항목이 그림 파일인가 (탭하면 크게 보기가 되는가). */
    boolean canZoom() {
        return kind == KIND_IMAGE;
    }

    /** 세로 패널 모드 — 아이콘을 위에, 이름·경로·종류·크기·수정·권한을 아래로 쌓는다. */
    void setVertical(boolean v) {
        vertical = v;
        invalidate();
    }

    /**
     * 목록 글자 크기(sp)를 알려 준다 (v1.0.17) — 이름·경로·종류·크기·수정·권한·힌트 글자가
     * {@link InfoText#scale} 배율로 함께 커지고 작아진다. [가-]/[가+]·핀치 때 부른다.
     */
    void setTextSp(float sp) {
        float v = Math.max(1f, sp);
        if (Math.abs(v - textSp) < 0.01f) return;
        textSp = v;
        invalidate();
    }

    /** 지금 이 창이 따르는 목록 글자 크기 (sp). */
    float textSp() {
        return textSp;
    }

    /** 커서가 가리키는 항목을 창에 채운다. r 이 null 이면 빈 상자를 그린다. */
    void setFile(Panel.Row r, String panelPath) {
        stopDirStats();                     // v1.0.25 — 앞 항목의 폴더 계산을 멈추고 글자를 지운다
        if (r == null) {
            name = "(항목 없음)";
            path = panelPath == null ? "" : panelPath;
            kindName = "";
            sizeText = "";
            permText = "";
            mtime = 0;
            kind = KIND_OTHER;
            thumb = null;
            thumbPath = null;
            thumbKind = MediaScan.T_NONE;
            clearBig();
            invalidate();
            return;
        }
        name = r.display();
        path = r.fullPath != null ? r.fullPath : Panel.join(panelPath, r.name);
        mtime = r.mtime;
        thumb = null;
        thumbPath = null;
        thumbKind = MediaScan.T_NONE;
        clearBig();
        if (r.parent) {
            kind = KIND_FOLDER;
            kindName = "상위 폴더";
            sizeText = "<UP>";
            permText = "";
        } else if (r.isDir) {
            kind = KIND_FOLDER;
            kindName = "폴더 (DIR)";
            sizeText = "<DIR>";
            permText = perms(path, true);
            startDirStats(path);            // v1.0.25 — 파일·폴더 개수와 총 용량을 뒤에서 센다
        } else {
            kind = kindOf(r.ext);
            kindName = kindLabel(kind, r.ext);
            sizeText = Dos.size(r.size) + " (" + String.format(Locale.KOREA, "%,d", r.size) + " 바이트)";
            permText = perms(path, false);
            // v1.0.12 — 사진·동영상·APK 실제 아이콘·PDF 첫 장·음악 앨범 아트를 같은 칸에 보여 준다.
            int tk = MediaScan.thumbKind(path);
            long limit = (tk == MediaScan.T_APK || tk == MediaScan.T_PDF)
                    ? ARCHIVE_MAX_BYTES : THUMB_MAX_BYTES;
            if (tk != MediaScan.T_NONE && r.size > 0 && r.size <= limit) {
                thumbKind = tk;
                thumbPath = path;
                thumb = thumbs.get(path);
                if (thumb == null) thumbs.request(path, tk, thumbReady);
            }
            // v1.0.24 — 그림 파일이면 세로 창에 크게 그릴 정방향 미리보기를 따로 읽는다.
            //  v1.0.24b — 영상도 같은 자리에 **첫 화면(1초 지점 프레임)** 을 크게 보여 준다.
            if (vertical && (kind == KIND_IMAGE || kind == KIND_VIDEO)
                    && r.size > 0 && r.size <= THUMB_MAX_BYTES) {
                requestBig(path, kind == KIND_VIDEO);
            }
        }
        invalidate();
    }

    // ────────────────────────────── v1.0.25 폴더 개수·용량

    /** 폴더를 세는 실 — 앱 전체에서 하나. */
    private static ExecutorService dirPool() {
        if (dirPool == null) {
            dirPool = Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "mdir-dirstats");
                    t.setPriority(Thread.MIN_PRIORITY);
                    t.setDaemon(true);
                    return t;
                }
            });
        }
        return dirPool;
    }

    /**
     * 앞 항목의 폴더 계산을 멈추고 글자를 지운다 (v1.0.25) — 번호를 늘려 돌고 있던 계산이
     * 다음 항목에서 스스로 끝나게 하고(Rust 쪽 `dirStatsCancel`), 늦게 도착할 답도 버린다.
     */
    private void stopDirStats() {
        dirCountText = "";
        dirSizeText = "";
        int prev = dirGen;
        dirGen++;
        if (prev > 0) {
            try {
                MdirCore.dirStatsCancel(prev);
            } catch (Throwable ignored) {       // 엔진을 부를 수 없으면 그냥 둔다
            }
        }
    }

    /**
     * 폴더 하나를 뒤에서 센다 (v1.0.25) — 바로 `크기 계산 중...` 을 띄우고,
     * **지금도 그 폴더를 보고 있을 때만** 결과를 창에 채운다.
     */
    private void startDirStats(final String p) {
        if (p == null || p.isEmpty()) return;
        final int gen = ++dirGen;
        dirCountText = "크기 계산 중...";
        dirSizeText = "";
        invalidate();
        dirPool().execute(new Runnable() {
            public void run() {
                String j;
                try {
                    j = MdirCore.dirStats(p, gen);
                } catch (Throwable e) {         // 엔진이 없거나 실패 — 안내만 남긴다
                    j = null;
                }
                final String json = j;
                ui.post(new Runnable() {
                    public void run() {
                        if (gen != dirGen || !p.equals(path)) return;   // 커서가 떠난 뒤 온 답
                        applyDirStats(json);
                    }
                });
            }
        });
    }

    /** 계산 결과를 두 줄로 채운다 — 읽지 못했으면 짧은 안내만. */
    private void applyDirStats(String json) {
        DirStats s = DirStats.parse(json);
        if (s == null) {
            dirCountText = "개수·용량을 읽지 못했습니다";
            dirSizeText = "";
        } else {
            dirCountText = s.countText();
            dirSizeText = s.sizeText();
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopDirStats();                     // 창이 닫히면 돌고 있는 계산도 멈춘다 (v1.0.25)
    }

    // ────────────────────────────── v1.0.24 큰 미리보기

    /** 세로 패널이면 큰 미리보기를 버리고, 아니면 그대로 둔다. */
    private void clearBig() {
        big = null;
        bigW = 0;
        bigH = 0;
        bigPath = null;
        bigSide = 0;
        bigVideo = false;
        fitKey = null;
        fitVal = null;
    }

    /** 미리보기 캐시 — 앱 전체에서 하나. */
    private static LruCache<String, PhotoPreview.Shot> previewCache() {
        if (previewCache == null) {
            int maxKb = 12 * 1024;
            try {
                int heapKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
                int eighth = heapKb / 8;
                if (eighth < maxKb) maxKb = Math.max(4 * 1024, eighth);
            } catch (RuntimeException ignored) {
            }
            previewCache = new LruCache<String, PhotoPreview.Shot>(maxKb) {
                @Override
                protected int sizeOf(String k, PhotoPreview.Shot s) {
                    if (s == null || s.bmp == null) return 1;
                    return Math.max(1, s.bmp.getByteCount() / 1024);
                }
            };
        }
        return previewCache;
    }

    /** 미리보기 실 — 하나. */
    private static ExecutorService previewPool() {
        if (previewPool == null) {
            previewPool = Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "mdir-preview");
                    t.setPriority(Thread.MIN_PRIORITY);
                    t.setDaemon(true);
                    return t;
                }
            });
        }
        return previewPool;
    }

    /**
     * 창 크기에 맞는 미리보기 해상도(긴 변, 160px 단위) — 몇 px 달라졌다고 다시 읽지 않는다.
     * 창 크기를 아직 모르면 720px 로 시작하고, 자리가 잡힌 뒤 더 필요하면 다시 읽는다.
     */
    private int wantSide() {
        int m = Math.max(getWidth(), getHeight());
        if (m <= 0) m = 480;
        int side = Math.round(m * 1.5f);
        if (side < 480) side = 480;
        if (side > 1280) side = 1280;
        return (side / 160) * 160;
    }

    /** 이 파일을 세로 창에 크게 그릴 미리보기를 읽어 둔다(이미 있으면 바로).
     *  `video` 면 목록 아이콘과 같은 1초 지점 프레임을 창 크기로 읽는다(v1.0.24b). */
    private void requestBig(final String p, final boolean video) {
        if (p == null) return;
        final int side = wantSide();
        bigPath = p;
        bigSide = side;
        bigVideo = video;
        final String key = p + "@" + side + (video ? "#v" : "#p");
        PhotoPreview.Shot have = previewCache().get(key);
        if (have != null) {
            useBig(have);
            return;
        }
        final int req = ++previewReq;
        previewPool().execute(new Runnable() {
            public void run() {
                if (req != previewReq) return;      // 목록을 빨리 넘겨 이미 지난 요청 — 읽지 않는다
                final PhotoPreview.Shot s = video
                        ? PhotoPreview.decodeVideo(p, side)
                        : PhotoPreview.decode(p, side);
                ui.post(new Runnable() {
                    public void run() {
                        previewCache().put(key, s);
                        if (req != previewReq || !p.equals(bigPath)) return;   // 늦게 온 그림
                        useBig(s);
                    }
                });
            }
        });
    }

    /** 읽은 미리보기를 지금 그림으로 — 세로 패널이면 다시 그린다. */
    private void useBig(PhotoPreview.Shot s) {
        if (s == null || s.bmp == null) {
            big = null;
            bigW = 0;
            bigH = 0;
            fitKey = null;
            invalidate();
            return;
        }
        big = s.bmp;
        bigW = s.w;
        bigH = s.h;
        fitKey = null;      // 크기가 바뀌었으니 Rust 에 다시 물어본다
        invalidate();
    }

    /**
     * 사진·창 크기가 바뀌었을 때만 Rust 에 물어본다 — 돌릴 각도(0/90)와 그때의 표시 크기.
     * 답: `{deg, dw, dh}` (dw·dh 는 돌린 뒤 화면에 차지하는 px).
     */
    private int[] fitFor(int pw, int ph, int vw, int vh) {
        if (fitKey != null && fitVal != null && fitKey[0] == pw && fitKey[1] == ph
                && fitKey[2] == vw && fitKey[3] == vh) {
            return fitVal;
        }
        int deg = -1;
        int dw = 0;
        int dh = 0;
        try {
            String j = MdirCore.photoInfoFit(pw, ph, vw, vh);
            deg = PhotoFit.parseInt(j, "deg", -1);
            dw = PhotoFit.parseInt(j, "dw", 0);
            dh = PhotoFit.parseInt(j, "dh", 0);
        } catch (Throwable ignored) {       // 엔진을 부를 수 없으면 아래 대체 계산
        }
        if (deg < 0 || dw <= 0 || dh <= 0) {
            deg = PhotoFit.bestContainDegrees(pw, ph, vw, vh);
            int[] sz = PhotoFit.containSize(pw, ph, vw, vh, deg);
            dw = sz[0];
            dh = sz[1];
        }
        fitKey = new int[]{pw, ph, vw, vh};
        fitVal = new int[]{PhotoFit.norm(deg), dw, dh};
        return fitVal;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fitKey = null;                      // 창이 커졌으면 각도를 다시 고른다
        // 읽어 둔 미리보기가 이 창에 모자라면(해상도 단계가 바뀌면) 한 번 더 읽는다.
        // v1.0.25 — 경계선을 끄는 중에는 읽지 않는다(손을 뗐을 때 setLiveResize(false) 가 한 번 읽는다).
        if (!liveResize && vertical && bigPath != null && wantSide() != bigSide) {
            requestBig(bigPath, bigVideo);
        }
        invalidate();
    }

    // ────────────────────────────────────── 종류

    private static int kindOf(String ext) {
        String e = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (e.equals("apk") || e.equals("aab") || e.equals("xapk")) return KIND_APK;
        if (e.equals("zip") || e.equals("tar") || e.equals("gz") || e.equals("7z") || e.equals("rar")) {
            return KIND_ZIP;
        }
        if (e.equals("pdf")) return KIND_PDF;
        if (e.equals("hwp") || e.equals("hwpx") || e.equals("doc") || e.equals("docx")
                || e.equals("xls") || e.equals("xlsx") || e.equals("ppt") || e.equals("pptx")
                || e.equals("odt")) {
            return KIND_DOC;
        }
        if (e.equals("txt") || e.equals("md") || e.equals("log") || e.equals("csv")
                || e.equals("json") || e.equals("xml") || e.equals("ini") || e.equals("sh")) {
            return KIND_TEXT;
        }
        if (e.equals("jpg") || e.equals("jpeg") || e.equals("png") || e.equals("gif")
                || e.equals("webp") || e.equals("bmp") || e.equals("heic") || e.equals("heif")) {
            return KIND_IMAGE;
        }
        if (e.equals("mp3") || e.equals("flac") || e.equals("m4a") || e.equals("wav")
                || e.equals("ogg") || e.equals("opus") || e.equals("aac")) {
            return KIND_AUDIO;
        }
        if (e.equals("mp4") || e.equals("mkv") || e.equals("avi") || e.equals("mov")
                || e.equals("webm") || e.equals("3gp") || e.equals("m4v")) {
            return KIND_VIDEO;
        }
        return KIND_OTHER;
    }

    private static String kindLabel(int kind, String ext) {
        String e = ext == null ? "" : ext.toUpperCase(Locale.ROOT);
        switch (kind) {
            case KIND_APK:
                return "안드로이드 앱 (APK)";
            case KIND_ZIP:
                return "압축 파일 (" + (e.isEmpty() ? "ZIP" : e) + ")";
            case KIND_PDF:
                return "PDF 문서";
            case KIND_DOC:
                return "문서 (" + (e.isEmpty() ? "DOC" : e) + ")";
            case KIND_TEXT:
                return "텍스트 (" + (e.isEmpty() ? "TXT" : e) + ")";
            case KIND_IMAGE:
                return "그림 (" + (e.isEmpty() ? "IMG" : e) + ")";
            case KIND_AUDIO:
                return "음악 (" + (e.isEmpty() ? "AUDIO" : e) + ")";
            case KIND_VIDEO:
                return "영상 (" + (e.isEmpty() ? "VIDEO" : e) + ")";
            default:
                return e.isEmpty() ? "파일" : "파일 (" + e + ")";
        }
    }

    /** 읽기/쓰기 권한 표시 — 폴더는 d 를 앞에 붙인다. */
    private static String perms(String path, boolean dir) {
        File f = new File(path);
        StringBuilder b = new StringBuilder();
        b.append(dir ? 'd' : '-');
        try {
            b.append(f.canRead() ? 'r' : '-');
            b.append(f.canWrite() ? 'w' : '-');
            b.append(f.canExecute() ? 'x' : '-');
        } catch (RuntimeException e) {
            b.append("---");
        }
        return b.toString();
    }

    // ────────────────────────────────────── 그리기

    @Override
    protected void onDraw(Canvas c) {
        if (vertical) {
            drawVertical(c);
        } else {
            drawHorizontal(c);
        }
    }

    /**
     * 한 줄 상자 — 왼쪽 아이콘, 오른쪽에 이름·경로·종류·크기·수정·권한 네 줄.
     *
     * v1.0.33 — 위 경계선을 끌어 높이를 키울 수 있게 되어, 커진 높이에 맞춰 다시 잡는다:
     *   · 줄 간격은 글자 크기에 맞는 값({@link InfoText#lineMaxDp})까지만 벌리고,
     *   · 네 줄 덩어리는 상자 **가운데**로 모으며,
     *   · 아이콘(사진 썸네일)은 키운 만큼 커져 {@link InfoText#iconMaxDp} 까지 찼다운다.
     */
    private void drawHorizontal(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        int pad = Dos.dp(getContext(), 4);
        if (w <= pad * 2 || h <= pad * 2) return;

        // 테두리
        pLine.setColor(Dos.CYAN);
        float half = pLine.getStrokeWidth() / 2f;
        c.drawRect(half, half, w - half, h - half, pLine);

        // 아이콘 칸 — 기본 76dp, 높이를 키우면 최대 1.8배까지 커진다 (v1.0.33)
        int room = h - pad * 2;
        int base = Dos.dp(getContext(), InfoText.iconDp(textSp));
        int cap = Dos.dp(getContext(), InfoText.iconMaxDp(textSp));
        int box = Math.min(room, room > base ? cap : base);
        int ix = pad + Dos.dp(getContext(), 2);
        int iy = (h - box) / 2;
        iconBox.set(ix, iy, ix + box, iy + box);
        drawIcon(c, ix, iy, box);
        if (kind == KIND_IMAGE) zoomMark(c);

        // 글자 — 이름 / 경로 / 종류·크기 / 수정·권한 (네 줄을 덩어리로 가운데 정렬)
        float x = ix + box + Dos.dp(getContext(), 8);
        float maxW = w - x - pad - Dos.dp(getContext(), 2);
        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.NAME_SP, textSp)));
        float lineH = Math.min((h - pad * 2) / 4f, Dos.dp(getContext(), InfoText.lineMaxDp(textSp)));
        float top = (h - lineH * 4f) / 2f;
        // 기준선은 이름(이 창에서 가장 큰 글자)의 글꼴 높이로 잡는다 (v1.0.17).
        float baseline = top + (lineH - (pText.descent() + pText.ascent())) / 2f;

        pText.setColor(Dos.YELLOW);
        pText.setTextAlign(Paint.Align.LEFT);
        c.drawText(fit(name, maxW), x, baseline, pText);

        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.PATH_SP, textSp)));
        pText.setColor(Dos.PALE);
        c.drawText(fit(path, maxW), x, baseline + lineH, pText);

        pText.setColor(Dos.WHITE);
        String kindLine = kindName.isEmpty() ? "" : kindName;
        if (!sizeText.isEmpty()) kindLine = kindLine + "  ·  " + sizeText;
        // v1.0.25 — 폴더면 개수·용량을 같은 줄에 이어 붙인다 (자리가 모자라면 끝을 …)
        if (!dirCountText.isEmpty()) kindLine = kindLine + "  ·  " + dirCountText;
        if (!dirSizeText.isEmpty()) kindLine = kindLine + "  ·  " + dirSizeText;
        c.drawText(fit(kindLine, maxW), x, baseline + lineH * 2, pText);

        StringBuilder meta = new StringBuilder();
        if (mtime > 0) meta.append("수정 ").append(Dos.date(mtime));
        if (!permText.isEmpty()) {
            if (meta.length() > 0) meta.append("   ");
            meta.append("권한 ").append(permText);
        }
        // 수정·권한 줄은 종류 줄과 같은 글자 크기(10sp 기준)를 쓴다 — 위에서 세팅한 크기가 이어진다.
        pText.setColor(Dos.PALE);
        c.drawText(fit(meta.toString(), maxW), x, baseline + lineH * 3, pText);
    }

    /** 세로 패널에 그릴 글줄 한 덩이 — 같은 글자 크기·색으로 maxLines 만큼 접어 그린다. */
    private static final class Ln {
        final String s;
        final float spSize;
        final int color;
        final int maxLines;
        final float gapDp;

        Ln(String s, float spSize, int color, int maxLines, float gapDp) {
            this.s = s == null ? "" : s;
            this.spSize = spSize;
            this.color = color;
            this.maxLines = maxLines;
            this.gapDp = gapDp;
        }
    }

    /** 세로 패널의 글줄 차례 — 사진·영상이면 맨 위에 안내 한 줄이 붙는다. */
    private List<Ln> verticalLines() {
        List<Ln> out = new ArrayList<>(6);
        if (kind == KIND_IMAGE) {
            out.add(new Ln("탭 = 사진 크게 보기", InfoText.HINT_SP, Dos.YELLOW, 1, 3f));
        } else if (kind == KIND_VIDEO) {
            out.add(new Ln("탭 = 이 자리에서 재생", InfoText.HINT_SP, Dos.YELLOW, 1, 3f));
        }
        out.add(new Ln(name, InfoText.NAME_SP, Dos.YELLOW, 3, 3f));              // 이름
        out.add(new Ln(path, InfoText.PATH_V_SP, Dos.PALE, 4, 5f));               // 경로
        out.add(new Ln(kindName, InfoText.META_SP, Dos.WHITE, 3, 0f));            // 종류
        out.add(new Ln(sizeText, InfoText.META_SP, Dos.WHITE, 3, 5f));            // 크기
        // v1.0.25 — 폴더면 `파일 12개 · 폴더 3개` 와 `총 1.25 GB` 를 바로 아래 줄에
        if (!dirCountText.isEmpty()) out.add(new Ln(dirCountText, InfoText.META_SP, Dos.WHITE, 3, 0f));
        if (!dirSizeText.isEmpty()) out.add(new Ln(dirSizeText, InfoText.META_SP, Dos.WHITE, 3, 5f));
        if (mtime > 0) out.add(new Ln("수정 " + Dos.date(mtime), InfoText.META_SP, Dos.PALE, 2, 0f));
        if (!permText.isEmpty()) out.add(new Ln("권한 " + permText, InfoText.META_SP, Dos.PALE, 2, 0f));
        return out;
    }

    /** 글줄 묶음을 다 그렸을 때의 높이 (px) — 사진에 남는 자리를 재는 데 쓴다. */
    private float blockHeight(List<Ln> lines, float maxW) {
        float total = 0f;
        for (Ln ln : lines) {
            pText.setTextSize(Dos.sp(getContext(), InfoText.sp(ln.spSize, textSp)));
            float lh = (pText.descent() - pText.ascent()) + Dos.dp(getContext(), 2);
            total += wrap(ln.s, maxW, ln.maxLines).size() * lh + Dos.dp(getContext(), ln.gapDp);
        }
        return total;
    }

    /**
     * 오른쪽 세로 패널 (v1.0.6, v1.0.24, v1.0.25) — 사진·아이콘을 위에, 이름·경로·종류·크기·수정·권한을 아래로.
     *
     * v1.0.24 바뀜
     *   · 글자 왼쪽 여백을 6dp → 9dp 로 넓혀 테두리에 붙어 잘려 보이지 않게 한다(오른쪽도 6dp).
     *   · 그림 파일은 **남는 세로 자리를 다 주고**, 원본 비율 그대로 자르지 않고 그 안에 꽉 차게
     *     그린다 — 각도(정방향/90°)는 Rust 가 "더 넓게 들어가는 쪽"으로 고른다.
     *   · 글자가 길어 자리가 모자라면 사진에 최소 30%(96dp)를 남기고 글자는 아래에서 잘린다
     *     (예전과 같이 그 자리에서 그친다).
     *
     * v1.0.25 바뀜
     *   · 사진 상자 높이를 **사진이 실제로 차지하는 높이(dh)** 에 딱 맞춘다. 예전에는 남는 세로를
     *     상자째 다 먹고 사진을 그 안 가운데에 두어 사진 위·아래에 빈 자리가 두 덩이 생기고
     *     정보 글자가 바닥으로 밀렸다. 이제 사진 바로 밑에서 글줄이 이어진다(남는 자리는 맨 아래).
     *   · 폴더면 `파일 N개 · 폴더 M개` / `총 X` 줄이 크기 줄 아래에 붙는다.
     */
    private void drawVertical(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        int padL = Dos.dp(getContext(), 9);       // v1.0.24 — 왼쪽 여백 (테두리에 붙지 않게)
        int padR = Dos.dp(getContext(), 6);
        int padT = Dos.dp(getContext(), 5);
        int padB = Dos.dp(getContext(), 5);
        if (w <= padL + padR || h <= padT + padB) return;

        // 테두리
        pLine.setColor(Dos.CYAN);
        float half = pLine.getStrokeWidth() / 2f;
        c.drawRect(half, half, w - half, h - half, pLine);

        float x = padL;
        float maxW = w - padL - padR;
        if (maxW < Dos.dp(getContext(), 20)) return;

        float top = padT;
        float bottom = h - padB;
        pText.setTextAlign(Paint.Align.LEFT);
        List<Ln> lines = verticalLines();

        boolean photo = vertical && (kind == KIND_IMAGE || kind == KIND_VIDEO)
                && big != null && bigW > 0 && bigH > 0;
        if (photo) {
            // ── 사진: 남는 세로 자리를 다 주고, 자르지 않고 가장 넓게
            float textH = blockHeight(lines, maxW);
            float room = bottom - top - textH - Dos.dp(getContext(), 4);
            float minH = Math.max(Dos.dp(getContext(), 96), h * 0.30f);
            float imgH = Math.max(minH, room);
            if (imgH > bottom - top) imgH = bottom - top;        // 창이 아주 낮으면 사진만
            int vw = Math.max(1, Math.round(maxW));
            int vh = Math.max(1, Math.round(imgH));
            int[] fitv = fitFor(bigW, bigH, vw, vh);
            int deg = fitv[0];
            float dw = Math.max(1, fitv[1]);
            float dh = Math.max(1, fitv[2]);
            if (dw > maxW) dw = maxW;
            if (dh > imgH) dh = imgH;
            // v1.0.25 — 상자는 사진 높이에 딱 맞춘다(위·아래 빈 여백 없이 글자가 바로 이어진다).
            float boxH = Math.min(imgH, dh);
            float cx = x + maxW / 2f;
            float cy = top + boxH / 2f;
            iconBox.set(x, top, x + maxW, top + boxH);
            photoRect.set(cx - dw / 2f, cy - dh / 2f, cx + dw / 2f, cy + dh / 2f);
            lastDeg = deg;
            // 테두리 — 사진이 놓이는 자리를 도스 상자로 보여 준다
            pLine.setColor(Dos.CYAN);
            c.drawRect(x, top, x + maxW, top + boxH, pLine);
            c.save();
            c.rotate(deg, cx, cy);
            float rw = PhotoFit.sideways(deg) ? dh : dw;      // 돌리기 전 사각형
            float rh = PhotoFit.sideways(deg) ? dw : dh;
            c.drawBitmap(big, null, new RectF(cx - rw / 2f, cy - rh / 2f,
                    cx + rw / 2f, cy + rh / 2f), null);
            c.restore();
            if (kind == KIND_VIDEO) playMark(c);          // 영상 — "여기서 재생" ▶ (v1.0.24b)
            else zoomMark(c);
            top += boxH + Dos.dp(getContext(), 6);
            // 자리가 바뀌었으면(창 폭 끌기·회전) 재생기를 다시 놓게 알린다 — 그리는 중은 피해 다음 차례에.
            if (kind == KIND_VIDEO && previewMoved != null && !reportedRect.equals(photoRect)) {
                reportedRect.set(photoRect);
                post(previewMoved);
            }
        } else {
            // ── 아이콘(도스 그림 또는 목록 썸네일) — 위쪽 정사각형
            float availH = bottom - top;
            int box = Math.min(Math.round(maxW),
                    Math.max(Dos.dp(getContext(), 56), Math.round(availH * 0.45f)));
            iconBox.set(x, top, x + box, top + box);
            drawIcon(c, Math.round(x), Math.round(top), box);
            if (kind == KIND_IMAGE) zoomMark(c);
            top += box + Dos.dp(getContext(), 6);
        }

        // ── 글줄
        float y = top;
        for (Ln ln : lines) {
            pText.setTextSize(Dos.sp(getContext(), InfoText.sp(ln.spSize, textSp)));
            pText.setColor(ln.color);
            y = drawLines(c, wrap(ln.s, maxW, ln.maxLines), x, y, maxW, bottom);
            y += Dos.dp(getContext(), ln.gapDp);
        }
    }

    /** 줄 목록을 y 부터 한 줄씩 그리고 다음 y 를 돌려준다. 바닥을 넘으면 그만 그린다. */
    private float drawLines(Canvas c, java.util.List<String> lines, float x, float y,
                           float maxW, float bottom) {
        float lh = (pText.descent() - pText.ascent()) + Dos.dp(getContext(), 2);
        for (String ln : lines) {
            if (y + lh > bottom) break;
            c.drawText(ln, x, y - pText.ascent(), pText);
            y += lh;
        }
        return y;
    }

    /** 글자를 폭에 맞춰 접는다(한글은 글자 단위) — maxLines 를 넘으면 끝을 …로 줄인다. */
    private java.util.List<String> wrap(String s, float maxW, int maxLines) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (s == null || s.isEmpty() || maxW <= 0) return out;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (cur.length() > 0 && pText.measureText(cur.toString() + ch) > maxW) {
                out.add(cur.toString());
                cur.setLength(0);
                if (out.size() > maxLines) break;
            }
            cur.append(ch);
        }
        if (cur.length() > 0 && out.size() <= maxLines) out.add(cur.toString());
        if (out.size() > maxLines) {
            java.util.ArrayList<String> cut = new java.util.ArrayList<>(out.subList(0, maxLines));
            cut.set(maxLines - 1, fit(cut.get(maxLines - 1) + "\u2026", maxW));
            return cut;
        }
        return out;
    }

    private String fit(String s, float maxW) {
        if (s == null) return "";
        if (pText.measureText(s) <= maxW) return s;
        int n = s.length();
        while (n > 1) {
            String t = s.substring(0, n) + "\u2026";
            if (pText.measureText(t) <= maxW) return t;
            n--;
        }
        return "\u2026";
    }

    /** 아이콘 그리기 — 도스 선 느낌으로 종류별 모양. */
    private void drawIcon(Canvas c, int x, int y, int box) {
        float s = box / 16f;                 // 16칸 격자
        if (thumb != null && !thumb.isRecycled()) {
            // 실제 썸네일 — 상자 안에 비율 유지
            float bw = thumb.getWidth();
            float bh = thumb.getHeight();
            float k = Math.min((box - 2 * s) / bw, (box - 2 * s) / bh);
            float dw = bw * k;
            float dh = bh * k;
            float dx = x + (box - dw) / 2f;
            float dy = y + (box - dh) / 2f;
            pLine.setColor(Dos.CYAN);
            c.drawRect(x + s * 0.2f, y + s * 0.2f, x + box - s * 0.2f, y + box - s * 0.2f, pLine);
            c.drawBitmap(thumb, null, new RectF(dx, dy, dx + dw, dy + dh), null);
            return;
        }

        pLine.setColor(Dos.YELLOW);
        pFill.setColor(Dos.BG);
        float l = x + s * 1.0f, t = y + s * 0.6f, r = x + box - s * 0.8f, b = y + box - s * 0.6f;

        switch (kind) {
            case KIND_FOLDER: {
                // 폴더 — 위쪽 탭이 있는 사각형
                c.drawRect(l, t + s * 2.2f, r, b, pFill);
                c.drawRect(l, t + s * 2.2f, r, b, pLine);
                c.drawRect(l + s * 0.6f, t + s * 0.9f, l + s * 5.6f, t + s * 2.4f, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawLine(l, t + s * 4.6f, r, t + s * 4.6f, pLine);
                break;
            }
            case KIND_APK: {
                // 앱 — 상자 + 안테나
                c.drawRect(l + s, t + s * 2f, r - s, b, pFill);
                c.drawRect(l + s, t + s * 2f, r - s, b, pLine);
                c.drawCircle(x + box / 2f, t + s * 1.2f, s * 1.1f, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawLine(x + box / 2f - s * 2.2f, t + s * 5.4f, x + box / 2f + s * 2.2f, t + s * 5.4f, pLine);
                c.drawLine(x + box / 2f - s * 2.2f, t + s * 7.4f, x + box / 2f + s * 2.2f, t + s * 7.4f, pLine);
                label(c, "APK", x, y, box, s);
                break;
            }
            case KIND_ZIP: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                // 지퍼
                for (int i = 0; i < 5; i++) {
                    float yy = t + s * 2.2f + i * s * 1.5f;
                    c.drawRect(x + box / 2f - s * 0.9f, yy, x + box / 2f + s * 0.9f, yy + s * 0.8f, pLine);
                }
                label(c, "ZIP", x, y, box, s);
                break;
            }
            case KIND_PDF:
            case KIND_DOC:
            case KIND_TEXT:
            case KIND_OTHER: {
                // 종이 — 오른쪽 위 모서리를 접은 문서
                float fold = s * 3f;
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(l + s, t + s);
                p.lineTo(r - s - fold, t + s);
                p.lineTo(r - s, t + s + fold);
                p.lineTo(r - s, b);
                p.lineTo(l + s, b);
                p.close();
                c.drawPath(p, pFill);
                c.drawPath(p, pLine);
                c.drawLine(r - s - fold, t + s, r - s - fold, t + s + fold, pLine);
                c.drawLine(r - s - fold, t + s + fold, r - s, t + s + fold, pLine);
                if (kind == KIND_TEXT || kind == KIND_OTHER) {
                    pLine.setColor(Dos.CYAN);
                    for (int i = 0; i < 4; i++) {
                        float yy = t + s * 5.4f + i * s * 1.9f;
                        c.drawLine(l + s * 2.2f, yy, r - s * 2.4f, yy, pLine);
                    }
                } else {
                    label(c, kind == KIND_PDF ? "PDF" : (kind == KIND_DOC ? "DOC" : ""), x, y, box, s);
                }
                break;
            }
            case KIND_IMAGE: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawCircle(l + s * 4.4f, t + s * 4.4f, s * 1.2f, pLine);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(l + s * 1.4f, b - s * 1.4f);
                p.lineTo(l + s * 5.4f, t + s * 7.6f);
                p.lineTo(l + s * 8.4f, b - s * 1.4f);
                p.moveTo(l + s * 6.4f, b - s * 1.4f);
                p.lineTo(l + s * 9.6f, t + s * 6.2f);
                p.lineTo(r - s * 1.4f, b - s * 1.4f);
                c.drawPath(p, pLine);
                break;
            }
            case KIND_AUDIO: {
                // 음표
                pLine.setColor(Dos.YELLOW);
                c.drawCircle(x + box * 0.36f, y + box * 0.70f, s * 2.0f, pLine);
                c.drawCircle(x + box * 0.66f, y + box * 0.62f, s * 2.0f, pLine);
                c.drawLine(x + box * 0.48f, y + box * 0.68f, x + box * 0.48f, y + box * 0.26f, pLine);
                c.drawLine(x + box * 0.78f, y + box * 0.60f, x + box * 0.78f, y + box * 0.20f, pLine);
                c.drawLine(x + box * 0.48f, y + box * 0.26f, x + box * 0.78f, y + box * 0.20f, pLine);
                break;
            }
            case KIND_VIDEO: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                pLine.setColor(Dos.CYAN);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(x + box * 0.40f, y + box * 0.30f);
                p.lineTo(x + box * 0.40f, y + box * 0.70f);
                p.lineTo(x + box * 0.70f, y + box * 0.50f);
                p.close();
                c.drawPath(p, pLine);
                break;
            }
            default:
                break;
        }
    }

    /** 아이콘 아래(또는 위)에 붙는 짧은 글자 — APK / ZIP / PDF / DOC. */
    private void label(Canvas c, String s, int x, int y, int box, float grid) {
        if (s.isEmpty()) return;
        pText.setTextSize(Dos.sp(getContext(), InfoText.ICON_LABEL_SP));
        pText.setColor(Dos.YELLOW);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, x + box / 2f, y + box - grid * 1.6f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    /**
     * 영상 미리보기 오른쪽 아래의 재생 표시(▶) — 노란 상자 안에 검은 삼각형 (v1.0.24b).
     * 탭하면 이 자리에서 재생된다는 것을 알린다.
     */
    private void playMark(Canvas c) {
        if (iconBox.width() <= 0) return;
        float s = Dos.dp(getContext(), 18);
        float r = iconBox.right - Dos.dp(getContext(), 2);
        float b = iconBox.bottom - Dos.dp(getContext(), 2);
        pFill.setColor(Dos.YELLOW);
        c.drawRect(r - s, b - s, r, b, pFill);
        pFill.setColor(Dos.BG);
        android.graphics.Path p = new android.graphics.Path();
        float in = s * 0.28f;
        p.moveTo(r - s + in, b - s + in);
        p.lineTo(r - s + in, b - in);
        p.lineTo(r - in * 0.6f, b - s / 2f);
        p.close();
        c.drawPath(p, pFill);
    }

    /**
     * 그림 파일 썸네일 오른쪽 아래의 확대 표시(⤢) — v1.0.7.
     * 탭하면 사진이 크게 뜬다는 것을 알려 준다(아이콘 그림을 가리지 않게 작게).
     */
    private void zoomMark(Canvas c) {
        if (iconBox.width() <= 0) return;
        float s = Dos.dp(getContext(), 11);
        float r = iconBox.right - Dos.dp(getContext(), 1);
        float b = iconBox.bottom - Dos.dp(getContext(), 1);
        pFill.setColor(Dos.YELLOW);
        c.drawRect(r - s, b - s, r, b, pFill);
        pLine.setColor(Dos.BG);
        float in = Dos.dp(getContext(), 2.5f);
        c.drawLine(r - s + in, b - in, r - in, b - s + in, pLine);
        c.drawLine(r - s + in, b - in, r - s + in, b - in - in, pLine);
        c.drawLine(r - in, b - s + in, r - in - in, b - s + in, pLine);
    }

    /**
     * 썸네일 탭 — 그림 파일일 때만 크게 보기를 알린다 (v1.0.7).
     * 그 밖의 파일·폴더는 아무 일도 하지 않아 아래 목록 조작을 방해하지 않는다.
     */
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
            if (kind == KIND_IMAGE && imageTap != null && iconBox.width() > 0
                    && iconBox.contains(ev.getX(), ev.getY())) {
                imageTap.onImageTap(path, name);
            } else if (kind == KIND_VIDEO && videoTap != null && big != null
                    && iconBox.width() > 0 && iconBox.contains(ev.getX(), ev.getY())) {
                videoTap.onVideoTap(path, new RectF(iconBox));      // 이 자리에서 바로 재생 (v1.0.24b)
            }
        }
        return true;
    }
}
