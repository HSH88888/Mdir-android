package com.hsh.mdir;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

/**
 * MDIR 자체 동영상 플레이어 (v1.0.10) — MyBrowser 의 전체화면 재생 화면을 도스 감성으로 옮겼다.
 *
 *   ┌────────────────────────────────────────────────┐
 *   │ ▶ 001.mp4                                 ✕   │  ← 위 바 (제목·닫기) — 3초 뒤 자동 숨김
 *   │                                                │
 *   │                  (동영상)                      │  ← 검은 바탕 · 화면 끝까지 (시스템 바도 숨김)
 *   │                                                │
 *   │  0:12 / 3:45                                   │
 *   │  ━━━━━●━━━━━━━━━━━━━━━━━━━━━━━━━━━━━          │
 *   │  [-10초] [◀ 이전] [⏸ 일시정지] [16 / 1965] [다음 ▶] [+10초] │  ← 1줄 (좌우 대칭, 46dp)
 *   │  [배속 1.0x] [비율 맞춤] [화면 회전] [잠금] [소리 6/15] [밝기 50%] [종료] │  ← 2줄
 *   └────────────────────────────────────────────────┘
 *
 *  · v1.0.33 — 아래 바를 **사진 뷰어(PhotoBars)처럼 두 줄**로 나눴다(PlayerBars).
 *    1줄은 뒤로·이전·재생·**위치(16 / 1965)**·다음·앞으로로 좌우 대칭, 2줄은 배속·비율·화면 회전·
 *    잠금·소리·밝기·종료. `[회전 0°]` 은 **`[화면 회전]`** 이 되고 각도는 눌렀을 때 짧은 안내로 알린다.
 *  · v1.0.33 — **좌우 넘김 제스처는 없앴다**(좌우 탭=이전/다음, 좌우로 밀어 넘기기 — 둘 다 제거).
 *    대신 **화면 왼쪽 절반을 위아래로 끌면 소리**, **오른쪽 절반은 밝기**가 움직인다
 *    ({@link PlayerGesture}). 끄는 동안 화면 가운데에 수치와 막대가 떠 있고, 손을 떼면 잠시 뒤 사라진다.
 *    잠금 상태에서는 이 끌기도 듣지 않는다.
 *  · v1.0.33 — `[배속]`·`[비율]` 을 누르면 바로 위에 **칩 목록**이 떠서 한 번에 고른다.
 *    같은 단추를 다시 누르면 다음 값으로 순환하고, 바깥을 누르면 닫다.
 *  · v1.0.33 — `[소리]`·`[밝기]` 단추 **바탕에 지금 값만큼 찬 게이지**가 그려지고,
 *    단추를 좌우로 끌거나 왼쪽/오른쪽을 탭해 바로 올리고 내릴 수 있다.
 *  · 화면 **가운데를 한 번 탭** = 위·아래 바가 나오고, 다시 탭하면 즉시 사라진다
 *    (바가 나온 뒤 3초 자동 숨김도 그대로 — 조작하면 다시 3초)
 *  · v1.0.11 — 화면이 돌아가도(회전·반접힘) 재생을 끊지 않는다: 겹침 판이 창에 붙은 채 남아
 *    TextureView 의 Surface 가 살아 있고, 자리는 {@link VideoFit} 이 **매번 다시** 잰다.
 *  · [-10초]/[+10초] · 시크바(끌어서 이동) · 배속 0.5~2.0x · 비율 4가지 · 90° 화면 회전
 *  · [잠금] 잠그면 잠금 해제 단추만 남는다 · 코덱 미지원 등 재생 오류 → 화면에 [다른 앱으로 열기] 안내
 *
 * MediaPlayer + TextureView 만 쓴다(외부 라이브러리 없음). 회전은 TextureView 를 돌려서 하므로
 * 영상 출력에는 손대지 않는다 — 배속·비율·회전이 서로 간섭하지 않는다.
 */
class VideoPlayer {

    interface Listener {
        /** 다른 편으로 넘어갔다 — 뒤 패널 커서를 옮긴다. */
        void onPage(int index, String path);

        /** 닫혔다. */
        void onClose(int index, String path);

        /** 재생 오류 — 다른 앱으로 열기를 골랐다. */
        void onOpenWithOther(String path);
    }

    /** 바가 저절로 숨기까지 (ms). */
    static final int AUTO_HIDE_MS = 3000;

    private final Activity activity;
    private final ViewGroup host;
    private final String[] videos;
    private final Listener listener;
    private int index;

    private FrameLayout layer;
    private TextureView texture;
    private Controls controls;
    private MediaPlayer player;

    /** 배속·비율·회전·시간 계산 — 순수 자바(PlayerState)에 맡긴다. */
    private final PlayerState state = new PlayerState();

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean hasSurface;
    private boolean prepared;
    private boolean closed;
    /** v1.0.11 — Surface 가 잠깐 사라졌다 돌아올 때 이어 볼 자리·재생 여부. */
    private long resumeAt;
    private boolean resumePlay;
    private boolean bars = true;
    private boolean locked;
    /** v1.0.33 — 지금 열린 선택 바(칩 목록) — `PlayerBars.SPEED` / `PlayerBars.RATIO` / -1(없음). */
    private int picker = -1;
    private int videoW;
    private int videoH;
    private String error;
    private long duration;

    private final Runnable hideTick = new Runnable() {
        @Override
        public void run() {
            if (!bars || locked || error != null) return;
            bars = false;
            picker = -1;                    // v1.0.33 — 바가 숨으면 선택 바도 함께 닫는다
            if (controls != null) controls.invalidate();
        }
    };

    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            if (closed) return;
            if (player != null && prepared) {
                try {
                    if (duration <= 0) duration = player.getDuration();
                } catch (RuntimeException ignored) {
                }
            }
            if (controls != null && controls.needsFrame()) controls.invalidate();
            ui.postDelayed(this, 500);
        }
    };

    private VideoPlayer(Activity a, ViewGroup host, String[] videos, int index, Listener l) {
        this.activity = a;
        this.host = host;
        this.videos = videos == null || videos.length == 0 ? new String[0] : videos;
        this.listener = l;
        this.index = GalleryNav.clamp(index, this.videos.length);
    }

    /** 전체화면 플레이어를 연다 — host(보통 화면 맨 위 FrameLayout)에 겹친다. */
    static VideoPlayer open(Activity a, ViewGroup host, String[] videos, int index, Listener l) {
        VideoPlayer v = new VideoPlayer(a, host, videos, index, l);
        v.build();
        return v;
    }

    /** 1dp 의 px 값 — 자리 계산은 PlayerBars 가 밀도만 받아 한다. */
    private float density() {
        return activity.getResources().getDisplayMetrics().density;
    }

    // ────────────────────────────────────── 만들기

    private void build() {
        layer = new FrameLayout(activity);
        layer.setBackgroundColor(0xFF000000);
        layer.setClickable(true);

        texture = new TextureView(activity);
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                hasSurface = true;
                startCurrent();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                layoutVideo();      // v1.0.11 — 화면 크기가 바뀌면 자리를 다시 잰다
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                rememberPosition();     // v1.0.11 — 돌아오면 보던 자리에서 이어 본다
                hasSurface = false;
                releasePlayer();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture st) {
            }
        });
        layer.addView(texture, new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START));

        controls = new Controls(activity);
        layer.addView(controls, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        layer.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int or, int ob) {
                layoutVideo();
            }
        });

        host.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        layer.bringToFront();
        layer.requestFocus();
        hideSystemBars(true);
        keepScreenOn(true);
        ui.post(progressTick);
        showBars();
    }

    /** 시스템 바(상태줄·내비게이션) 숨기기/되살리기. */
    private void hideSystemBars(boolean hide) {
        Window w = activity.getWindow();
        if (w == null) return;
        WindowInsetsController ic = w.getInsetsController();
        if (ic == null) return;
        if (hide) {
            ic.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            ic.hide(WindowInsets.Type.systemBars());
        } else {
            ic.show(WindowInsets.Type.systemBars());
        }
    }

    private void keepScreenOn(boolean on) {
        try {
            if (on) layer.setKeepScreenOn(true);
        } catch (RuntimeException ignored) {
        }
    }

    // ────────────────────────────────────── 재생

    private String pathNow() {
        if (videos.length == 0) return null;
        return videos[GalleryNav.clamp(index, videos.length)];
    }

    private String titleOf(String path) {
        if (path == null) return "";
        int i = path.lastIndexOf('/');
        return i >= 0 && i + 1 < path.length() ? path.substring(i + 1) : path;
    }

    /**
     * Surface 를 잃기 직전의 자리·재생 여부를 기억한다 (v1.0.11).
     * 정상적인 회전에서는 Surface 가 살아 있어 이 값을 쓸 일이 없지만, 기기가 화면을 다시 만들거나
     * 앱이 잠깐 배경으로 갔다 오면 처음(0초)부터 다시 틀지 않고 보던 자리로 돌아온다.
     */
    private void rememberPosition() {
        if (!prepared) return;
        resumeAt = position();
        resumePlay = playing();
    }

    /** 지금 편을 처음부터 준비한다. */
    private void startCurrent() {
        if (!hasSurface || closed) return;
        long resume = resumeAt;
        boolean wasPlaying = resumePlay;
        resumeAt = 0;
        resumePlay = false;
        releasePlayer();
        error = null;
        duration = 0;
        videoW = 0;
        videoH = 0;
        prepared = false;
        String path = pathNow();
        if (path == null) {
            error = "재생할 동영상이 없습니다";
            if (controls != null) controls.invalidate();
            return;
        }
        try {
            if (!new File(path).isFile()) {
                error = "파일이 없습니다";
                if (controls != null) controls.invalidate();
                return;
            }
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setDataSource(path);
            SurfaceTexture st = texture.getSurfaceTexture();
            if (st != null) mp.setSurface(new Surface(st));
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    prepared = true;
                    duration = mp.getDuration();
                    videoW = mp.getVideoWidth();
                    videoH = mp.getVideoHeight();
                    applySpeed();
                    if (resume > 0 && duration > 0) {      // v1.0.11 — 보던 자리로
                        try {
                            mp.seekTo((int) Math.min(Integer.MAX_VALUE, resume));
                        } catch (RuntimeException ignored) {
                        }
                    }
                    if (resume <= 0 || wasPlaying) {       // 멈춰 두었던 영상은 멈춘 채로
                        try {
                            mp.start();
                        } catch (RuntimeException ignored) {
                        }
                    }
                    layoutVideo();
                    if (controls != null) controls.invalidate();
                    showBars();
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    showBars();
                    if (controls != null) controls.invalidate();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    prepared = false;
                    error = "이 동영상을 재생할 수 없습니다 (코덱 미지원) — 코드 " + what + "/" + extra;
                    if (controls != null) controls.invalidate();
                    return true;
                }
            });
            player = mp;
            mp.prepareAsync();
            if (controls != null) controls.invalidate();
        } catch (IOException e) {
            error = "파일을 읽지 못했습니다: " + e.getMessage();
        } catch (RuntimeException e) {
            error = "재생기를 열지 못했습니다: " + e.getMessage();
        }
        if (error != null && controls != null) controls.invalidate();
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                if (player.isPlaying()) player.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                player.reset();
                player.release();
            } catch (RuntimeException ignored) {
            }
            player = null;
        }
        prepared = false;
    }

    private boolean playing() {
        try {
            return player != null && prepared && player.isPlaying();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private long position() {
        try {
            if (player != null && prepared) return Math.max(0, player.getCurrentPosition());
        } catch (RuntimeException ignored) {
        }
        return 0;
    }

    private void togglePlay() {
        if (player == null || !prepared) return;
        try {
            if (player.isPlaying()) {
                player.pause();
            } else {
                if (duration > 0 && position() >= duration - 200) player.seekTo(0);
                player.start();
                applySpeed();
            }
        } catch (RuntimeException ignored) {
        }
        showBars();
        controls.invalidate();
    }

    private void seekBy(long delta) {
        if (player == null || !prepared) return;
        long to = PlayerState.seek(position(), delta, duration);
        try {
            player.seekTo((int) Math.min(Integer.MAX_VALUE, to));
        } catch (RuntimeException ignored) {
        }
        showBars();
        controls.invalidate();
    }

    private void seekToFraction(float f) {
        if (player == null || !prepared || duration <= 0) return;
        long to = PlayerState.at(f, duration);
        try {
            player.seekTo((int) Math.min(Integer.MAX_VALUE, to));
        } catch (RuntimeException ignored) {
        }
        controls.invalidate();
    }

    /** 배속 — MediaPlayer.setPlaybackParams (API 23+). 안 되면 조용히 넘어간다. */
    private void applySpeed() {
        if (player == null || !prepared) return;
        try {
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(state.speed()));
        } catch (RuntimeException ignored) {
        }
    }

    private void next(int d) {
        int to = PlayerState.step(index, videos.length, d);
        if (to < 0) {
            if (controls != null) controls.invalidate();
            return;
        }
        index = to;
        state.reset();          // 다음 편은 1.0x · 맞춤 · 0° 로
        resumeAt = 0;           // 다음 편은 처음부터 (v1.0.11)
        resumePlay = true;
        picker = -1;            // v1.0.33 — 선택 바는 닫는다
        startCurrent();
        if (listener != null) listener.onPage(index, pathNow());
    }

    private void volumeStep(int dir) {
        AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI);
        } catch (RuntimeException ignored) {
        }
        showBars();
    }

    /**
     * v1.0.33 — 소리를 **비율(0~1)로 바로** 맞춘다(단추 게이지 끌기·화면 왼쪽 절반 끌기).
     * 시스템 볼륨 UI 대신 우리 오버레이·단추 게이지가 수치를 보여 준다.
     */
    private void volumeSet(float f) {
        AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int v = PlayerState.volumeAt(f, max);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        } catch (RuntimeException ignored) {
        }
    }

    /** 소리 비율(0~1) — 게이지·오버레이·끌기 시작값. */
    private float volumeFractionNow() {
        int[] v = volumeNow();
        return PlayerState.volumeFraction(v[0], v[1]);
    }

    private int[] volumeNow() {
        AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return new int[]{0, 0};
        try {
            return new int[]{am.getStreamVolume(AudioManager.STREAM_MUSIC),
                    am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)};
        } catch (RuntimeException e) {
            return new int[]{0, 0};
        }
    }

    /** 창 밝기 — 이 화면에서만. 닫으면 원래대로 돌린다. */
    private void brightStep(int dir) {
        Window w = activity.getWindow();
        if (w == null) return;
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = PlayerState.brightStep(lp.screenBrightness, dir);
        try {
            w.setAttributes(lp);
        } catch (RuntimeException ignored) {
        }
        showBars();
    }

    /** v1.0.33 — 밝기를 **비율(0~1)로 바로** 맞춘다(단추 게이지 끌기·화면 오른쪽 절반 끌기). */
    private void brightSet(float f) {
        Window w = activity.getWindow();
        if (w == null) return;
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = PlayerState.brightAt(f);
        try {
            w.setAttributes(lp);
        } catch (RuntimeException ignored) {
        }
    }

    private void resetBrightness() {
        Window w = activity.getWindow();
        if (w == null) return;
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = -1f;      // 시스템 설정을 따름
        try {
            w.setAttributes(lp);
        } catch (RuntimeException ignored) {
        }
    }

    private void setLocked(boolean on) {
        locked = on;
        bars = true;
        picker = -1;            // v1.0.33 — 잠그면 선택 바도 닫는다
        if (controls != null) controls.invalidate();
        if (!on) showBars();
    }

    private void showBars() {
        bars = true;
        ui.removeCallbacks(hideTick);
        if (playing() && !locked) ui.postDelayed(hideTick, AUTO_HIDE_MS);
        if (controls != null) controls.invalidate();
    }

    private void toggleBars() {
        bars = !bars;
        if (bars) {
            showBars();
        } else {
            ui.removeCallbacks(hideTick);
            picker = -1;        // v1.0.33 — 바를 접으면 선택 바도 닫는다
        }
        if (controls != null) controls.invalidate();
    }

    // ────────────────────────────────────── 영상 자리 (비율·회전)

    /**
     * 비율·회전에 맞춰 TextureView 의 자리와 각도를 **매번 처음부터** 잡는다 (v1.0.11 — VideoFit).
     * 회전·반접힘으로 화면 크기가 바뀌면 layout 이 바뀌며 이 함수가 다시 불리고, 바 높이도
     * 새 폭으로 다시 재므로 단추 3줄↔2줄이 바뀌어도 영상이 바 밑으로 들어가지 않는다.
     */
    private void layoutVideo() {
        if (layer == null || texture == null) return;
        int w = layer.getWidth();
        int h = layer.getHeight();
        if (w <= 0 || h <= 0) return;       // 아직 자리가 안 잡혔으면 다음 layout 에서 다시

        // 바가 차지하는 만큼은 비워 둔다 — v1.0.10 바 높이는 PlayerBars 가 폭에 따라 잰다
        // (단추 46dp · 접은 화면 3줄 / 펼친 화면 2줄).
        float topPad = PlayerBars.topHeight(density());
        float botPad = controls != null ? controls.bottomHeight(w)
                : PlayerBars.bottomHeight(w, density());
        float[] r = VideoFit.place(w, h, topPad, botPad,
                state.ratio(), videoW, videoH, state.rotation());
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) texture.getLayoutParams();
        int nw = Math.max(1, Math.round(r[VideoFit.W]));
        int nh = Math.max(1, Math.round(r[VideoFit.H]));
        if (lp.width != nw || lp.height != nh) {
            lp.width = nw;
            lp.height = nh;
            lp.gravity = Gravity.TOP | Gravity.START;
            texture.setLayoutParams(lp);
        }
        texture.setRotation(state.rotation());      // 회전은 가운데를 축으로 — 재는 값은 이미 뒤집힌 크기
        texture.setX(r[VideoFit.X]);
        texture.setY(r[VideoFit.Y]);
        if (controls != null) controls.invalidate();
    }

    /**
     * 화면이 돌아갔다(회전·반접힘) — 겹침은 그대로 두고 자리만 다시 잡는다 (v1.0.11).
     * 전체화면으로 숨긴 시스템 바를 다시 숨기고, 화면 꺼짐 방지도 다시 건다.
     */
    void onConfigChanged() {
        if (closed) return;
        hideSystemBars(true);
        if (layer != null) layer.setKeepScreenOn(true);
        layoutVideo();
        if (controls != null) controls.invalidate();
    }

    // ────────────────────────────────────── 닫기

    void close() {
        if (closed) return;
        closed = true;
        ui.removeCallbacksAndMessages(null);
        releasePlayer();
        resetBrightness();
        hideSystemBars(false);
        if (layer != null && layer.getParent() instanceof ViewGroup) {
            ((ViewGroup) layer.getParent()).removeView(layer);
        }
        layer = null;
    }

    /** 뒤로 가기 — 잠겨 있으면 먼저 풀고, 아니면 닫는다. */
    boolean back() {
        if (locked) {
            setLocked(false);
            return true;
        }
        if (listener != null) listener.onClose(index, pathNow());
        return true;
    }

    boolean isShowing() {
        return !closed && layer != null && layer.getParent() != null;
    }

    int currentIndex() {
        return index;
    }

    // ────────────────────────────────────── 제어 바 (직접 그린다)

    /**
     * 위·아래 바를 직접 그린다 — 단추 자리는 `PlayerBars`(순수 자바)가 잰다 (v1.0.33).
     * 위 바: 제목·[✕] (높이 34dp) / 아래 바: 시간 · 시크바 · 단추 **2줄**(각 46dp).
     *
     *   1줄  [-10초] [◀ 이전] [▶ 재생] [16 / 1965] [다음 ▶] [+10초]
     *   2줄  [배속 1.0x] [비율 맞춤] [화면 회전] [잠금] [소리 6/15] [밝기 50%] [종료]
     */
    private class Controls extends View {

        private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final RectF topBar = new RectF();
        private final RectF bottomBar = new RectF();
        private final RectF closeR = new RectF();
        private final RectF seekR = new RectF();
        private final RectF errR = new RectF();
        private final RectF msgR = new RectF();
        private final RectF gesR = new RectF();
        /** 자리 13개 — 0~5 가 1줄(가운데 {@link PlayerBars#POS} 는 읽기 전용), 6~12 가 2줄. */
        private final RectF[] keyR = new RectF[PlayerBars.COUNT];
        /** v1.0.33 — 선택 바 칩 자리 (지금 뜬 칩 수만큼 쓴다). */
        private final RectF[] chipR = new RectF[PlayerBars.CHIP_COUNT_SPEED];
        private int chipN;

        private boolean seekDrag;
        private boolean moved;
        private float downX;
        private float downY;
        /** 이번 손가락이 끄는 게이지 단추 — {@link PlayerBars#VOL}·{@link PlayerBars#BRIGHT}, 아니면 -1. */
        private int gaugeDrag = -1;
        /** 화면 좌/우 절반 위아래 끌기 — 지금 그리고 있는 종류. */
        private int gesKind = PlayerGesture.NONE;
        /** 이번 손가락이 끌기인가 (탭과 구분). */
        private boolean gesTouching;
        private float gesStart;
        /** 끌기 오버레이를 언제까지 보여 줄까 (uptimeMillis). */
        private long gesUntil;
        /** 짧은 안내(`배속 1.25x`)를 언제까지 보여 줄까. */
        private long msgUntil;
        private String msg;
        /** 끌기 판정 터치 슬롭 (px). */
        private final int slop;

        Controls(Context c) {
            super(c);
            setClickable(true);
            pText.setTypeface(Dos.mono());
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
            pFill.setStyle(Paint.Style.FILL);
            for (int i = 0; i < keyR.length; i++) keyR[i] = new RectF();
            for (int i = 0; i < chipR.length; i++) chipR[i] = new RectF();
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        /** 아래 바 전체 높이 (px) — 영상 자리를 비울 때 쓴다. */
        float bottomHeight(float w) {
            return PlayerBars.bottomHeight(w, density());
        }

        /** 다시 그릴 이유가 남아 있나 — 바나 오버레이가 떠 있을 때만 0.5초마다 다시 그린다. */
        boolean needsFrame() {
            long now = SystemClock.uptimeMillis();
            if (bars) return true;
            if (msg != null && now < msgUntil) return true;
            return gesKind != PlayerGesture.NONE && now < gesUntil;
        }

        // ── 그리기

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            float d = density();

            if (locked) {
                // 잠금 — 잠금 해제 단추만 남긴다 (끌기·단추 전부 듣지 않는다)
                layoutBars(w, h);
                layoutLockOnly(w, h);
                drawKey(c, keyR[PlayerBars.LOCK], "잠금 해제", true, 14f);
                return;
            }

            layoutBars(w, h);
            if (bars) {
                drawTopBar(c, d);
                drawBottomBar(c, d);
            }
            if (error != null) drawError(c, d);
            drawMsg(c, w, d);
            drawGesture(c, w, h, d);
        }

        /** 위 바 — 제목 + [✕]. v1.0.33 부터 위치(`16 / 1965`)는 1줄 가운데로 내려왔다. */
        private void drawTopBar(Canvas c, float d) {
            pFill.setColor(0xB0000000);
            c.drawRect(topBar, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawLine(topBar.left, topBar.bottom, topBar.right, topBar.bottom, pLine);
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setTextSize(Dos.sp(getContext(), 12.5f));
            pText.setColor(Dos.WHITE);
            String title = "▶ " + titleOf(pathNow());
            c.drawText(fit(title, closeR.left - 14f * d, 12.5f),
                    topBar.left + 6f * d, topBar.centerY() + pText.getTextSize() * 0.36f, pText);
            drawKey(c, closeR, "✕", true, 14f);
        }

        /** 아래 바 — 시간·시크바·1줄·2줄 (그리고 떠 있으면 선택 바). */
        private void drawBottomBar(Canvas c, float d) {
            pFill.setColor(0xB0000000);
            c.drawRect(bottomBar, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawLine(bottomBar.left, bottomBar.top, bottomBar.right, bottomBar.top, pLine);

            long pos = position();
            // 시간 — 시크바 위 왼쪽
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setTextSize(Dos.sp(getContext(), 11f));
            pText.setColor(Dos.PALE);
            c.drawText(PlayerState.clock(pos, duration), bottomBar.left + 6f * d,
                    seekR.top - 2f * d, pText);

            // 시크바 — 손가락 자리(seekR) 가운데에 두꺼운 막대
            float cy = seekR.centerY();
            float th = 5f * d;
            pFill.setColor(Dos.DIM);
            c.drawRect(seekR.left, cy - th / 2f, seekR.right, cy + th / 2f, pFill);
            float f = PlayerState.fraction(pos, duration);
            if (f > 0f) {
                pFill.setColor(Dos.YELLOW);
                c.drawRect(seekR.left, cy - th / 2f, seekR.left + seekR.width() * f, cy + th / 2f, pFill);
            }
            pFill.setColor(Dos.WHITE);
            float kx = seekR.left + Math.max(4f * d, Math.min(seekR.width() - 4f * d, seekR.width() * f));
            c.drawCircle(kx, cy, Math.max(5f * d, Dos.dp(getContext(), 5)), pFill);

            // ── 1줄 (좌우 대칭) — 뒤로 · 이전 · 재생 · 위치 · 다음 · 앞으로
            boolean canPrev = PlayerState.step(index, videos.length, -1) >= 0;
            boolean canNext = PlayerState.step(index, videos.length, 1) >= 0;
            drawKey(c, keyR[PlayerBars.BACK10], "-10초", prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.PREV], "◀ 이전", canPrev, 12.5f);
            drawKey(c, keyR[PlayerBars.PLAY], playing() ? "⏸ 일시정지" : "▶ 재생", prepared, 12.5f);
            drawPos(c, keyR[PlayerBars.POS], PlayerState.count(index, videos.length), d);
            drawKey(c, keyR[PlayerBars.NEXT], "다음 ▶", canNext, 12.5f);
            drawKey(c, keyR[PlayerBars.FWD10], "+10초", prepared, 12.5f);

            // ── 2줄 — 모양 · 잠금 · 환경 · 종료
            int[] vol = volumeNow();
            float bf = PlayerState.brightFraction(brightness());
            drawKey(c, keyR[PlayerBars.SPEED], "배속 " + state.speedLabel(), prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.RATIO], "비율 " + state.ratioLabel(), true, 12.5f);
            drawKey(c, keyR[PlayerBars.ROT], "화면 회전", true, 12.5f);
            drawKey(c, keyR[PlayerBars.LOCK], "잠금", true, 12.5f);
            drawGauge(c, keyR[PlayerBars.VOL], PlayerState.volumeLabel(vol[0], vol[1]),
                    PlayerState.volumeFraction(vol[0], vol[1]), d);
            drawGauge(c, keyR[PlayerBars.BRIGHT], "밝기 " + PlayerState.percent(bf), bf, d);
            drawKey(c, keyR[PlayerBars.CLOSE], "종료", true, 13f);

            // 선택 바 — 2줄 바로 위(1줄 띠)에 떠서 1줄을 잠시 가린다
            if (picker >= 0) drawChips(c, d);
        }

        private float brightness() {
            try {
                return activity.getWindow().getAttributes().screenBrightness;
            } catch (RuntimeException e) {
                return 0.5f;
            }
        }

        /** 1줄 자리를 잴 때 쓰는 글자 — 재생/일시정지 중 **긴 쪽**으로 재서 칸이 흔들리지 않게. */
        private String[] row1Labels() {
            return new String[]{"-10초", "◀ 이전", "⏸ 일시정지",
                    PlayerState.count(index, videos.length), "다음 ▶", "+10초"};
        }

        /**
         * 2줄 자리를 잴 때 쓰는 글자 — `[소리]`·`[밝기]` 는 **가장 긴 수치**(`소리 15/15`·`밝기 100%`)로
         * 재서 게이지를 끌어도 칸 폭이 흔들리지 않는다.
         */
        private String[] row2Labels() {
            return new String[]{"배속 " + state.speedLabel(), "비율 " + state.ratioLabel(),
                    "화면 회전", "잠금", "소리 15/15", "밝기 100%", "종료"};
        }

        /** 위·아래 바와 단추·칩 자리 — 두 줄은 고정, 폭만 글자 길이에 비례해 나눈다(PlayerBars). */
        private void layoutBars(int w, int h) {
            float d = density();
            float top = PlayerBars.topHeight(d);
            topBar.set(0f, 0f, w, top);
            closeR.set(w - top, 0f, w, top);

            float bh = PlayerBars.bottomHeight(w, d);
            bottomBar.set(0f, h - bh, w, h);
            float[] sk = PlayerBars.seek(0f, bottomBar.top, w, d);
            seekR.set(sk[0], sk[1], sk[0] + sk[2], sk[1] + sk[3]);

            float keysTop = PlayerBars.keysTop(bottomBar.top, d);
            float[][] ks = PlayerBars.keys(0f, w, keysTop, d, row1Labels(), row2Labels());
            for (int i = 0; i < PlayerBars.COUNT; i++) {
                keyR[i].set(ks[i][0], ks[i][1], ks[i][0] + ks[i][2], ks[i][1] + ks[i][3]);
            }

            chipN = picker == PlayerBars.SPEED ? PlayerState.SPEED_LABELS.length
                    : picker == PlayerBars.RATIO ? PlayerState.RATIO_LABELS.length : 0;
            if (chipN > 0) {
                float[][] cs = PlayerBars.chips(0f, w, PlayerBars.chipsTop(keysTop, d), d, chipN);
                for (int i = 0; i < chipN && i < chipR.length; i++) {
                    chipR[i].set(cs[i][0], cs[i][1], cs[i][0] + cs[i][2], cs[i][1] + cs[i][3]);
                }
            }
            errR.set(w * 0.08f, h * 0.28f, w * 0.92f, h * 0.42f);
        }

        private void layoutLockOnly(int w, int h) {
            float s = Math.max(Dos.dp(getContext(), 110), PlayerBars.KEY_DP * 2.4f * density());
            keyR[PlayerBars.LOCK].set(w - s - 10f * density(), h - s - 10f * density(),
                    w - 10f * density(), h - 10f * density());
        }

        /**
         * 단추 하나 — 켜진 단추는 청록 바탕 + 검은 글씨, 못 누르는 단추는 어두운 바탕.
         * 글자가 칸보다 넓으면 12.5sp → 9sp 까지 줄여 맞춘다(잘리거나 뭉개지지 않게).
         */
        private void drawKey(Canvas c, RectF r, String label, boolean enabled, float sizeSp) {
            if (r.width() <= 0f || r.height() <= 0f) return;
            pFill.setColor(enabled ? Dos.CURSOR_BG : 0x55006A6A);
            c.drawRect(r, pFill);
            pLine.setColor(enabled ? Dos.YELLOW : Dos.DIM);
            c.drawRect(r, pLine);
            drawLabel(c, r, label, enabled ? Dos.BLACK : 0xAA000000, sizeSp);
        }

        /**
         * v1.0.33 — `16 / 1965` 를 보여 주는 **읽기 전용** 칸. 단추처럼 보이지 않게 어두운 바탕에
         * 흐린 테두리, 글자는 노랑.
         */
        private void drawPos(Canvas c, RectF r, String label, float d) {
            if (r.width() <= 0f || r.height() <= 0f || label == null) return;
            pFill.setColor(0x44006A6A);
            c.drawRect(r, pFill);
            pLine.setColor(Dos.DIM);
            c.drawRect(r, pLine);
            drawLabel(c, r, label, Dos.YELLOW, 12.5f);
        }

        /**
         * v1.0.33 — `[소리]`·`[밝기]` 단추. **바탕의 채움 폭이 지금 값**이고, 왼쪽·오른쪽 끝의
         * `◀` `▶` 는 그쪽을 탭하면 한 칸씩 움직인다는 표시다.
         */
        private void drawGauge(Canvas c, RectF r, String label, float f, float d) {
            if (r.width() <= 0f || r.height() <= 0f) return;
            float fr = Math.max(0f, Math.min(1f, f));
            pFill.setColor(0x66006A6A);
            c.drawRect(r, pFill);
            if (fr > 0f) {
                pFill.setColor(Dos.CURSOR_BG);
                c.drawRect(r.left + 1f, r.top + 1f,
                        r.left + 1f + (r.width() - 2f) * fr, r.bottom - 1f, pFill);
            }
            pLine.setColor(Dos.YELLOW);
            c.drawRect(r, pLine);

            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 8f));
            pText.setColor(0x99FFFFFF);
            float my = r.centerY() + pText.getTextSize() * 0.36f;
            c.drawText("◀", r.left + 5f * d, my, pText);
            c.drawText("▶", r.right - 5f * d, my, pText);
            pText.setTextAlign(Paint.Align.LEFT);

            drawLabel(c, r, label, Dos.WHITE, 12f);
        }

        /** v1.0.33 — [배속]·[비율] 선택 바 — 칩 목록. 지금 값은 노란 바탕으로 표시한다. */
        private void drawChips(Canvas c, float d) {
            if (chipN <= 0) return;
            String[] labels = picker == PlayerBars.SPEED
                    ? PlayerState.SPEED_LABELS : PlayerState.RATIO_LABELS;
            int cur = picker == PlayerBars.SPEED ? state.speedIndex() : state.ratio();

            msgR.set(chipR[0]);
            msgR.left -= 2f * d;
            msgR.top -= 2f * d;
            msgR.right = chipR[Math.min(chipN, chipR.length) - 1].right + 2f * d;
            msgR.bottom += 2f * d;
            pFill.setColor(0xF0000000);
            c.drawRect(msgR, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawRect(msgR, pLine);

            for (int i = 0; i < chipN && i < labels.length && i < chipR.length; i++) {
                RectF r = chipR[i];
                boolean on = i == cur;
                pFill.setColor(on ? Dos.CURSOR_BG : 0x66006A6A);
                c.drawRect(r, pFill);
                pLine.setColor(on ? Dos.YELLOW : Dos.DIM);
                c.drawRect(r, pLine);
                drawLabel(c, r, labels[i], on ? Dos.BLACK : Dos.WHITE, 12f);
            }
        }

        /** 칸 가운데 글자 — 칸보다 넓으면 9sp 까지 줄이고, 그래도 넓으면 `…` 로 줄인다. */
        private void drawLabel(Canvas c, RectF r, String label, int color, float sizeSp) {
            if (label == null) return;
            float d = density();
            float room = Math.max(4f * d, r.width() - 6f * d);
            float size = sizeSp;
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setColor(color);
            pText.setTextSize(Dos.sp(getContext(), size));
            while (size > 9f && pText.measureText(label) > room) {
                size -= 0.5f;
                pText.setTextSize(Dos.sp(getContext(), size));
            }
            c.drawText(fit(label, room, size), r.centerX(),
                    r.centerY() + pText.getTextSize() * 0.36f, pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }

        /** 글자가 칸보다 넓으면 `…` 로 줄인다 — 그릴 글자 크기를 넘겨 측정한다. */
        private String fit(String s, float maxW, float sizeSp) {
            if (s == null) return "";
            if (maxW <= 0) return "";
            pText.setTextSize(Dos.sp(getContext(), sizeSp));
            if (pText.measureText(s) <= maxW) return s;
            int n = s.length();
            while (n > 1) {
                String t = s.substring(0, n) + "…";
                if (pText.measureText(t) <= maxW) return t;
                n--;
            }
            return "…";
        }

        /** 재생 오류 — [다른 앱으로 열기]. */
        private void drawError(Canvas c, float d) {
            pFill.setColor(0xE0000000);
            c.drawRect(errR, pFill);
            pLine.setColor(Dos.YELLOW);
            c.drawRect(errR, pLine);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 11f));
            pText.setColor(Dos.YELLOW);
            c.drawText(fit(error, errR.width() - 16f * d, 11f),
                    errR.centerX(), errR.centerY() - 7f * d, pText);
            pText.setColor(Dos.WHITE);
            c.drawText("[다른 앱으로 열기] 를 누르세요", errR.centerX(),
                    errR.centerY() + 15f * d, pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }

        /** v1.0.33 — `배속 1.25x`·`화면 회전 90°` 같은 짧은 안내 (1.4초). */
        private void drawMsg(Canvas c, int w, float d) {
            if (msg == null) return;
            long now = SystemClock.uptimeMillis();
            if (now >= msgUntil) {
                msg = null;
                return;
            }
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 11.5f));
            float tw = pText.measureText(msg);
            float bw = tw + 20f * d;
            float bh = 24f * d;
            float left = (w - bw) / 2f;
            float top = bottomBar.top - bh - 8f * d;
            msgR.set(left, top, left + bw, top + bh);
            pFill.setColor(0xE0000000);
            c.drawRect(msgR, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawRect(msgR, pLine);
            pText.setColor(Dos.YELLOW);
            c.drawText(msg, msgR.centerX(), msgR.centerY() + pText.getTextSize() * 0.36f, pText);
            pText.setTextAlign(Paint.Align.LEFT);
        }

        /**
         * v1.0.33 — 화면을 위아래로 끄는 동안 가운데 뜨는 오버레이.
         * 왼쪽 절반은 `소리 6/15`, 오른쪽 절반은 `밝기 50%` — 수치와 막대가 손가락을 따라 움직이고,
         * 손을 떼면 0.9초 뒤 사라진다.
         */
        private void drawGesture(Canvas c, int w, int h, float d) {
            if (gesKind == PlayerGesture.NONE) return;
            if (SystemClock.uptimeMillis() >= gesUntil) return;
            String title;
            float f;
            if (gesKind == PlayerGesture.VOLUME) {
                int[] v = volumeNow();
                f = PlayerState.volumeFraction(v[0], v[1]);
                title = PlayerState.volumeLabel(v[0], v[1]);
            } else {
                f = PlayerState.brightFraction(brightness());
                title = "밝기 " + PlayerState.percent(f);
            }
            float bw = Math.min(260f * d, w * 0.8f);
            float bh = 58f * d;
            float left = (w - bw) / 2f;
            float top = h * 0.44f - bh / 2f;
            gesR.set(left, top, left + bw, top + bh);
            pFill.setColor(0xD8000000);
            c.drawRect(gesR, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawRect(gesR, pLine);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(Dos.sp(getContext(), 13f));
            pText.setColor(Dos.WHITE);
            c.drawText(title, gesR.centerX(), gesR.top + 21f * d, pText);
            float barL = gesR.left + 14f * d;
            float barR = gesR.right - 14f * d;
            float barY = gesR.bottom - 17f * d;
            pFill.setColor(Dos.DIM);
            c.drawRect(barL, barY, barR, barY + 8f * d, pFill);
            if (f > 0f) {
                pFill.setColor(Dos.YELLOW);
                c.drawRect(barL, barY, barL + (barR - barL) * f, barY + 8f * d, pFill);
            }
            pText.setTextAlign(Paint.Align.LEFT);
        }

        /** 시크바를 만질 수 있는 상태인가 (바가 떠 있고 오류가 없을 때). */
        private boolean layoutSeekingPossible() {
            return prepared && duration > 0 && error == null;
        }

        // ── 손가락

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    downX = ev.getX();
                    downY = ev.getY();
                    moved = false;
                    seekDrag = false;
                    gaugeDrag = -1;
                    gesTouching = false;
                    gesKind = PlayerGesture.NONE;
                    gesUntil = 0L;
                    if (locked) return true;
                    layoutBars(getWidth(), getHeight());
                    if (bars && error == null) {
                        if (keyR[PlayerBars.VOL].contains(downX, downY)) {
                            gaugeDrag = PlayerBars.VOL;
                        } else if (keyR[PlayerBars.BRIGHT].contains(downX, downY)) {
                            gaugeDrag = PlayerBars.BRIGHT;
                        }
                    }
                    return true;
                }

                case MotionEvent.ACTION_MOVE: {
                    if (locked) return true;
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (!moved && (Math.abs(dx) > slop * 0.5f || Math.abs(dy) > slop * 0.5f)) moved = true;

                    // 1) 시크바 끌기
                    if (!seekDrag && gaugeDrag < 0 && !gesTouching && moved && bars
                            && layoutSeekingPossible() && seekR.contains(downX, downY)) {
                        seekDrag = true;
                    }
                    if (seekDrag) {
                        float f = (ev.getX() - seekR.left) / Math.max(1f, seekR.width());
                        seekToFraction(Math.max(0f, Math.min(1f, f)));
                        invalidate();
                        return true;
                    }

                    // 2) [소리]·[밝기] 단추를 좌우로 끌어 바로 맞추기
                    if (gaugeDrag >= 0 && moved) {
                        RectF r = keyR[gaugeDrag];
                        float f = (ev.getX() - r.left) / Math.max(1f, r.width());
                        if (gaugeDrag == PlayerBars.VOL) volumeSet(f);
                        else brightSet(f);
                        showBars();
                        invalidate();
                        return true;
                    }

                    // 3) 화면 좌/우 절반 위아래 끌기 — 소리(왼쪽) · 밝기(오른쪽)
                    if (error == null) {
                        if (!gesTouching) {
                            boolean onVideo = !bars
                                    || (!topBar.contains(downX, downY)
                                    && !bottomBar.contains(downX, downY));
                            if (onVideo && PlayerGesture.isDrag(dx, dy, slop)) {
                                gesTouching = true;
                                picker = -1;
                                gesKind = PlayerGesture.kind(downX, getWidth());
                                gesStart = gesKind == PlayerGesture.VOLUME
                                        ? volumeFractionNow()
                                        : PlayerState.brightFraction(brightness());
                                showBars();
                            }
                        }
                        if (gesTouching) {
                            float f = PlayerGesture.slide(gesStart, downY - ev.getY(), getHeight());
                            if (gesKind == PlayerGesture.VOLUME) volumeSet(f);
                            else brightSet(f);
                            gesUntil = SystemClock.uptimeMillis() + 900L;
                            invalidate();
                            return true;
                        }
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP: {
                    if (seekDrag) {
                        seekDrag = false;
                        showBars();
                        return true;
                    }
                    if (gaugeDrag >= 0 && moved) {
                        gaugeDrag = -1;
                        showBars();
                        return true;
                    }
                    gaugeDrag = -1;
                    if (gesTouching) {
                        gesTouching = false;
                        gesUntil = SystemClock.uptimeMillis() + 900L;
                        showBars();
                        invalidate();
                        return true;
                    }
                    if (moved) {
                        // v1.0.33 — 좌우로 밀어도 이전/다음으로 넘기지 않는다
                        return true;
                    }
                    tap(ev.getX(), ev.getY());
                    return true;
                }

                case MotionEvent.ACTION_CANCEL:
                    moved = false;
                    seekDrag = false;
                    gaugeDrag = -1;
                    gesTouching = false;
                    gesUntil = SystemClock.uptimeMillis() + 900L;
                    return true;

                default:
                    return super.onTouchEvent(ev);
            }
        }

        /**
         * 한 번 탭 (v1.0.33) — 단추를 먼저 보고, 단추가 아닌 곳이면 **가운데 탭 = 위·아래 바 켜고 끄기**.
         * 좌우 탭·좌우 밀기로 이전/다음을 넘기던 동작은 없앴다(하단 `[◀ 이전]`·`[다음 ▶]` 가 그 몫을 한다).
         */
        private void tap(float x, float y) {
            if (locked) {
                if (keyR[PlayerBars.LOCK].contains(x, y)) setLocked(false);
                return;
            }
            if (error != null && errR.contains(x, y)) {
                if (listener != null) listener.onOpenWithOther(pathNow());
                return;
            }
            if (!bars) {
                showBars();
                return;
            }
            layoutBars(getWidth(), getHeight());

            // 선택 바(칩)가 떠 있으면 칩을 먼저 본다
            if (picker >= 0) {
                int hit = chipAt(x, y);
                if (hit >= 0) {
                    pick(hit);
                    return;
                }
                boolean onSpeed = keyR[PlayerBars.SPEED].contains(x, y);
                boolean onRatio = keyR[PlayerBars.RATIO].contains(x, y);
                if (!onSpeed && !onRatio) {
                    picker = -1;            // 바깥을 누르면 선택 바만 닫는다
                    invalidate();
                    return;
                }
                // 같은 단추를 다시 눌렀다 — 아래에서 다음 값으로 순환한다
            }

            if (closeR.contains(x, y)) {
                if (listener != null) listener.onClose(index, pathNow());
                return;
            }
            if (keyR[PlayerBars.PREV].contains(x, y)) {
                next(-1);
                return;
            }
            if (keyR[PlayerBars.NEXT].contains(x, y)) {
                next(1);
                return;
            }
            if (keyR[PlayerBars.PLAY].contains(x, y)) {
                togglePlay();
                return;
            }
            if (keyR[PlayerBars.BACK10].contains(x, y)) {
                seekBy(-PlayerState.SEEK_STEP_MS);
                return;
            }
            if (keyR[PlayerBars.FWD10].contains(x, y)) {
                seekBy(PlayerState.SEEK_STEP_MS);
                return;
            }
            if (keyR[PlayerBars.SPEED].contains(x, y)) {
                if (picker == PlayerBars.SPEED) {
                    // 선택 바가 뜬 채로 다시 누르면 다음 배속으로 순환
                    state.nextSpeed();
                    applySpeed();
                    setMsg("배속 " + state.speedLabel());
                } else {
                    picker = PlayerBars.SPEED;
                }
                showBars();
                invalidate();
                return;
            }
            if (keyR[PlayerBars.RATIO].contains(x, y)) {
                if (picker == PlayerBars.RATIO) {
                    state.nextRatio();
                    layoutVideo();
                    setMsg("비율 " + state.ratioLabel());
                } else {
                    picker = PlayerBars.RATIO;
                }
                showBars();
                invalidate();
                return;
            }
            if (keyR[PlayerBars.ROT].contains(x, y)) {
                int deg = state.nextRotation();
                layoutVideo();
                setMsg("화면 회전 " + deg + "°");      // v1.0.33 — 이름은 [화면 회전], 각도는 이 안내로
                showBars();
                return;
            }
            if (keyR[PlayerBars.LOCK].contains(x, y)) {
                setLocked(true);
                return;
            }
            if (keyR[PlayerBars.VOL].contains(x, y)) {
                volumeStep(tapStep(keyR[PlayerBars.VOL], x));
                invalidate();
                return;
            }
            if (keyR[PlayerBars.BRIGHT].contains(x, y)) {
                brightStep(tapStep(keyR[PlayerBars.BRIGHT], x));
                invalidate();
                return;
            }
            if (keyR[PlayerBars.CLOSE].contains(x, y)) {
                if (listener != null) listener.onClose(index, pathNow());
                return;
            }
            // 시크바를 그냥 콕 눌렀을 때 — 그 자리로 이동
            if (layoutSeekingPossible() && seekR.contains(x, y)) {
                seekToFraction((x - seekR.left) / Math.max(1f, seekR.width()));
                showBars();
                return;
            }
            // 위·아래 바의 빈 자리 — 아무 일도 하지 않는다
            if (y < topBar.bottom || y > bottomBar.top) return;
            // 영상 화면 한 번 탭 = 바 접기
            toggleBars();
        }

        /** 게이지 단추를 탭했을 때 방향 — 왼쪽 1/3 은 내리기, 나머지는 올리기. */
        private int tapStep(RectF r, float x) {
            float f = (x - r.left) / Math.max(1f, r.width());
            return f < 0.35f ? -1 : 1;
        }

        /** 지금 떠 있는 선택 바의 칩 번호 — 없으면 -1. */
        private int chipAt(float x, float y) {
            for (int i = 0; i < chipN && i < chipR.length; i++) {
                if (chipR[i].contains(x, y)) return i;
            }
            return -1;
        }

        /** 선택 바에서 고른 값 적용 — 배속 또는 비율. */
        private void pick(int i) {
            if (picker == PlayerBars.SPEED) {
                state.setSpeed(i);
                applySpeed();
                setMsg("배속 " + state.speedLabel());
            } else if (picker == PlayerBars.RATIO) {
                state.setRatio(i);
                layoutVideo();
                setMsg("비율 " + state.ratioLabel());
            }
            picker = -1;
            showBars();
            invalidate();
        }

        private void setMsg(String s) {
            msg = s;
            msgUntil = SystemClock.uptimeMillis() + 1400L;
            if (layer != null) layer.setContentDescription(s);
            invalidate();
        }
    }
}
