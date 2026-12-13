package com.hsh.mdir;

import android.content.Context;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

/**
 * [파일 정보] 창 안에서 영상을 바로 재생한다 (v1.0.24b) — 안드로이드 기본 `TextureView` + `MediaPlayer`.
 *
 * 바깥 앱으로 나가지 않고, 사진 미리보기와 **같은 틀**(원본 비율 유지 · 남는 자리 최대 · 필요하면 90°)에
 * 영상을 재생한다. 추가 라이브러리는 쓰지 않는다.
 *
 * 크기·회전 맞추는 법
 *   1. Rust(`MdirCore.photoInfoFit`)가 정한 각도(deg)와 화면에 차지하는 크기(dw×dh)를 그대로 쓴다.
 *   2. `TextureView` 는 **돌리기 전 사각형**(rw×rh, 영상 원본 비율)으로 놓고 `setRotation(deg)` 로 돌린다 —
 *      화면에 보이는 크기는 dw×dh 가 되고, 영상은 늘어나지 않는다(비율 유지).
 *   3. 사각형의 중심은 미리보기 상자(`RectF box`)의 중심과 같다.
 *
 * 재생 규칙
 *   · 미리보기를 탭하면 재생/일시정지 토글
 *   · 끝까지 가면 멈춰 있다가 다시 탭하면 처음부터
 *   · 다른 파일로 커서를 옮기거나 [파일 정보]를 닫거나 앱이 백그라운드로 가면 즉시 `release()`
 *     (소리·화면이 남지 않게). 부르는 쪽(MainActivity)이 그 시점을 안다.
 */
class InfoVideo implements TextureView.SurfaceTextureListener {

    interface Listener {
        /** 재생을 시작했다. */
        void onVideoPlay(String path);

        /** 멈추고 놓았다. */
        void onVideoStop(String path);

        /** 코덱·파일 문제 — 화면에 알린다. */
        void onVideoError(String path, String why);
    }

    private final TextureView tv;
    private final Context ctx;
    private Listener listener;
    private MediaPlayer mp;
    /** 재생기에 준 표면 — 놓을 때 함께 release 한다. */
    private Surface surface;
    /** 지금 재생(또는 준비 중)인 파일. */
    private String path;
    /** prepareAsync 가 끝났는가. */
    private boolean prepared;
    /** 준비가 끝나면 바로 재생할 것인가. */
    private boolean wantPlay;
    private boolean playing;
    /** 지금 상자 — 크기가 바뀌면 다시 놓는다. */
    private RectF boxNow;

    InfoVideo(Context c) {
        ctx = c;
        tv = new TextureView(c);
        tv.setOpaque(true);
        tv.setSurfaceTextureListener(this);
        tv.setVisibility(View.GONE);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
    }

    /** 겹쳐 놓을 뷰 — 부르는 쪽이 `[파일 정보]` 상자(FileInfoView 위)에 넣는다. */
    View view() {
        return tv;
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** 지금 재생 중(또는 준비 중)인가. */
    boolean isActive() {
        return path != null;
    }

    /** 지금 다루는 파일. */
    String pathNow() {
        return path;
    }

    boolean isPlaying() {
        return playing;
    }

    /**
     * 이 파일을 이 상자 안에서 재생한다 — `deg` 는 0 또는 90, `dw`·`dh` 는 돌린 뒤 화면 크기.
     * 이미 준비된 파일이면 크기만 다시 맞춘다.
     */
    void play(String file, int deg, int dw, int dh, RectF box) {
        if (file == null || box == null) return;
        place(deg, dw, dh, box);
        tv.setVisibility(View.VISIBLE);
        if (file.equals(path) && mp != null) {
            wantPlay = true;                 // 같은 파일 — 이어서/다시 재생
            if (prepared) start();
            return;
        }
        releasePlayer();
        path = file;
        prepared = false;
        wantPlay = true;
        if (tv.isAvailable()) {
            startPlayer();
        }                                    // 표면이 아직 없으면 onSurfaceTextureAvailable 에서 시작
    }

    /** 상자·각도만 다시 맞춘다 (창 폭이 바뀌었을 때). */
    void place(int deg, int dw, int dh, RectF box) {
        if (box == null || dw <= 0 || dh <= 0) return;
        boxNow = new RectF(box);
        boolean sideways = PhotoFit.sideways(deg);
        int vw = Math.max(1, sideways ? dh : dw);      // 돌리기 전 사각형
        int vh = Math.max(1, sideways ? dw : dh);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(vw, vh);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = Math.round(box.centerX() - vw / 2f);
        lp.topMargin = Math.round(box.centerY() - vh / 2f);
        tv.setLayoutParams(lp);
        tv.setRotation(PhotoFit.norm(deg));
    }

    /** 재생/일시정지. 끝까지 간 뒤면 처음부터 다시. */
    void toggle() {
        if (mp == null || !prepared) {
            wantPlay = true;
            return;
        }
        if (playing) {
            pause();
            return;
        }
        try {
            if (mp.getCurrentPosition() >= Math.max(0, mp.getDuration() - 150)) mp.seekTo(0);
        } catch (RuntimeException ignored) {
        }
        start();
    }

    /** 재생을 멈추고 놓는다 — 다른 파일로 옮겼거나 창을 닫았을 때. */
    void stop() {
        String was = path;
        releasePlayer();
        path = null;
        prepared = false;
        wantPlay = false;
        playing = false;
        tv.setVisibility(View.GONE);
        if (was != null && listener != null) listener.onVideoStop(was);
    }

    /** 창이 사라질 때 — 뷰까지 놓는다. */
    void release() {
        releasePlayer();
        path = null;
        prepared = false;
        playing = false;
        tv.setSurfaceTextureListener(null);
        if (tv.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) tv.getParent()).removeView(tv);
        }
    }

    private void startPlayer() {
        releasePlayer();
        SurfaceTexture st = null;
        try {
            st = tv.getSurfaceTexture();
        } catch (RuntimeException ignored) {
        }
        if (st == null) return;
        final String file = path;
        try {
            mp = new MediaPlayer();
            surface = new Surface(st);
            mp.setSurface(surface);
            mp.setDataSource(file);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer m) {
                    prepared = true;
                    if (wantPlay) start();
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer m) {
                    playing = false;
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer m, int what, int extra) {
                    String f = path;
                    releasePlayer();
                    path = null;
                    prepared = false;
                    playing = false;
                    tv.setVisibility(View.GONE);
                    if (f != null && listener != null) {
                        listener.onVideoError(f, "영상을 재생할 수 없습니다 (코덱·파일 확인)");
                    }
                    return true;
                }
            });
            mp.prepareAsync();
        } catch (Exception e) {
            releasePlayer();
            if (listener != null) listener.onVideoError(file, "영상을 열지 못했습니다");
        }
    }

    private void start() {
        if (mp == null || !prepared) return;
        try {
            mp.start();
            playing = true;
            if (listener != null && path != null) listener.onVideoPlay(path);
        } catch (RuntimeException e) {
            playing = false;
        }
    }

    private void pause() {
        if (mp == null || !prepared) return;
        try {
            mp.pause();
        } catch (RuntimeException ignored) {
        }
        playing = false;
    }

    private void releasePlayer() {
        playing = false;
        if (mp != null) {
            try {
                mp.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                mp.release();
            } catch (RuntimeException ignored) {
            }
            mp = null;
        }
        if (surface != null) {
            try {
                surface.release();
            } catch (RuntimeException ignored) {
            }
            surface = null;
        }
    }

    // ────────────────────────────────────── TextureView 표면

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        if (path != null && mp == null) startPlayer();     // 표면이 없어 미뤄 둔 재생
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        releasePlayer();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {
    }
}
