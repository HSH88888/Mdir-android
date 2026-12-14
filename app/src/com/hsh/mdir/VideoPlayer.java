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
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.VelocityTracker;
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
 *   ┌────────────────────────────────────────────┐
 *   │ ▶ 001.mp4                        2 / 7  ✕ │  ← 위 바 (제목·위치·닫기) — 3초 뒤 자동 숨김
 *   │                                            │
 *   │                 (동영상)                   │  ← 검은 바탕 · 화면 끝까지 (시스템 바도 숨김)
 *   │                                            │
 *   │ 0:12 / 3:45                                │
 *   │ ━━━━━●━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━ │
 *   │ [◀ 이전] [⏸ 일시정지] [다음 ▶] [잠금]     │  ← 아래 바 · 단추 높이 46dp
 *   │ [-10초] [+10초] [배속 1.0x] [비율 맞춤]   │     접은 화면(380dp)은 4칸씩 3줄,
 *   │ [회전 0°] [소리 8/15] [밝기 60%]          │     펼친 화면은 6칸씩 2줄 (PlayerBars)
 *   └────────────────────────────────────────────┘
 *
 *  · v1.0.11 — 화면이 돌아가도(회전·반접힘) 재생을 끊지 않는다: 겹침 판이 창에 붙은 채 남아
 *    TextureView 의 Surface 가 살아 있고, 자리는 {@link VideoFit} 이 **매번 다시** 잰다.
 *    바를 숨긴 상태의 안내 글씨("가운데 탭 = 제어 바 …")는 지웠다 — 영상만 보인다.
 *  · v1.0.10 — 단추를 키보드 단추(38dp)보다 큰 46dp 로 키우고 글자를 12.5sp 로 키웠다.
 *    화면 폭에 따라 한 줄 칸 수를 바꿔 380dp 접은 화면에서도 잘리거나 뭉개지지 않는다.
 *  · 화면 **가운데를 한 번 탭** = 위·아래 바가 나오고, 다시 탭하면 즉시 사라진다
 *    (바가 나온 뒤 3초 자동 숨김도 그대로 — 조작하면 다시 3초)
 *  · 왼쪽 1/3 탭 = 이전, 오른쪽 1/3 탭 = 다음 — 바가 떠 있을 때도 같다. 좌우로 밀어도 이전/다음
 *  · [-10초]/[+10초] · 시크바(끌어서 이동) · 배속 0.5~2.0x · 비율 4가지 · 90° 회전
 *  · [소리] 미디어 볼륨 한 칸 · [밝기] 창 밝기 한 칸 · [잠금] 잠그면 잠금 해제 단추만 남는다
 *  · 코덱 미지원 등 재생 오류 → 화면에 [다른 앱으로 열기] 안내 (누르면 넘긴다)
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
    private int videoW;
    private int videoH;
    private String error;
    private long duration;

    private final Runnable hideTick = new Runnable() {
        @Override
        public void run() {
            if (!bars || locked || error != null) return;
            bars = false;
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
            if (controls != null && bars) controls.invalidate();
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
        if (bars) showBars();
        else ui.removeCallbacks(hideTick);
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
     * 위·아래 바를 직접 그린다 — v1.0.10 부터 단추 자리는 `PlayerBars`(순수 자바)가 잰다.
     * 위 바: 제목·위치·[✕] (높이 34dp) / 아래 바: 시간 · 시크바 · 단추 11개(높이 46dp).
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
        /** 단추 11개 자리 — `PlayerBars` 의 번호(PREV … BRIGHT)와 같은 순서. */
        private final RectF[] keyR = new RectF[PlayerBars.COUNT];

        private boolean seekDrag;
        private boolean dragging;
        private boolean moved;
        private float downX;
        private float downY;
        private float swipeDx;
        private VelocityTracker velocities;
        private final int maxFling;

        Controls(Context c) {
            super(c);
            setClickable(true);
            pText.setTypeface(Dos.mono());
            pLine.setStyle(Paint.Style.STROKE);
            pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
            pFill.setStyle(Paint.Style.FILL);
            for (int i = 0; i < keyR.length; i++) keyR[i] = new RectF();
            maxFling = ViewConfiguration.get(c).getScaledMaximumFlingVelocity();
        }

        /** 아래 바 전체 높이 (px) — 영상 자리를 비울 때 쓴다. */
        float bottomHeight(float w) {
            return PlayerBars.bottomHeight(w, density());
        }

        @Override
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            int w = getWidth();
            int h = getHeight();
            float d = density();

            if (locked) {
                // 잠금 — 잠금 해제 단추만 남긴다
                layoutBars(w, h);
                layoutLockOnly(w, h);
                drawKey(c, keyR[PlayerBars.LOCK], "잠금 해제", true, 14f);
                return;
            }

            if (!bars) {
                // 바가 숨은 상태 (v1.0.11) — 안내 글씨 없이 영상만 보인다.
                return;
            }

            layoutBars(w, h);

            // 위 바 — 제목·위치 + [✕] (높이 34dp)
            pFill.setColor(0xB0000000);
            c.drawRect(topBar, pFill);
            pLine.setColor(Dos.CYAN);
            c.drawLine(topBar.left, topBar.bottom, topBar.right, topBar.bottom, pLine);
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setTextSize(Dos.sp(getContext(), 12.5f));
            pText.setColor(Dos.WHITE);
            String title = "▶ " + titleOf(pathNow())
                    + (videos.length > 1 ? "   " + PlayerState.count(index, videos.length) : "");
            c.drawText(fit(title, closeR.left - 14f * d, 12.5f),
                    topBar.left + 6f * d, topBar.centerY() + pText.getTextSize() * 0.36f, pText);
            drawKey(c, closeR, "✕", true, 14f);

            // 아래 바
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

            // 단추 11개 — 46dp 높이
            drawKey(c, keyR[PlayerBars.PREV], "◀ 이전",
                    PlayerState.step(index, videos.length, -1) >= 0, 12.5f);
            drawKey(c, keyR[PlayerBars.PLAY], playing() ? "⏸ 일시정지" : "▶ 재생", prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.NEXT], "다음 ▶",
                    PlayerState.step(index, videos.length, 1) >= 0, 12.5f);
            drawKey(c, keyR[PlayerBars.LOCK], "잠금", true, 12.5f);
            drawKey(c, keyR[PlayerBars.BACK10], "-10초", prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.FWD10], "+10초", prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.SPEED], "배속 " + state.speedLabel(), prepared, 12.5f);
            drawKey(c, keyR[PlayerBars.RATIO], "비율 " + state.ratioLabel(), true, 12.5f);
            drawKey(c, keyR[PlayerBars.ROT], "회전 " + state.rotation() + "°", true, 12.5f);
            drawKey(c, keyR[PlayerBars.VOL],
                    PlayerState.volumeLabel(volumeNow()[0], volumeNow()[1]), true, 12.5f);
            drawKey(c, keyR[PlayerBars.BRIGHT],
                    PlayerState.brightLabel(brightness()), true, 12.5f);
            // v1.0.29 — 맨 끝 [종료] — 사진 뷰어와 같은 눈에 띄는 단추.
            drawKey(c, keyR[PlayerBars.CLOSE], "종료", true, 13f);

            // 오류 안내 — [다른 앱으로 열기]
            if (error != null) {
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
        }

        private float brightness() {
            try {
                return activity.getWindow().getAttributes().screenBrightness;
            } catch (RuntimeException e) {
                return 0.5f;
            }
        }

        /** 위·아래 바와 단추 자리 — 폭에 따라 칸 수가 바뀐다(PlayerBars). */
        private void layoutBars(int w, int h) {
            float d = density();
            float top = PlayerBars.topHeight(d);
            topBar.set(0f, 0f, w, top);
            closeR.set(w - top, 0f, w, top);

            float bh = PlayerBars.bottomHeight(w, d);
            bottomBar.set(0f, h - bh, w, h);
            float[] sk = PlayerBars.seek(0f, bottomBar.top, w, d);
            seekR.set(sk[0], sk[1], sk[0] + sk[2], sk[1] + sk[3]);

            float[][] ks = PlayerBars.keys(0f, w, PlayerBars.keysTop(bottomBar.top, d), d);
            for (int i = 0; i < PlayerBars.COUNT; i++) {
                keyR[i].set(ks[i][0], ks[i][1], ks[i][0] + ks[i][2], ks[i][1] + ks[i][3]);
            }
            errR.set(w * 0.08f, h * 0.32f, w * 0.92f, h * 0.46f);
        }

        private void layoutLockOnly(int w, int h) {
            float s = Math.max(Dos.dp(getContext(), 110), PlayerBars.KEY_DP * 2.4f * density());
            keyR[PlayerBars.LOCK].set(w - s - 10f * density(), h - s - 10f * density(),
                    w - 10f * density(), h - 10f * density());
        }

        /**
         * 단추 하나 — 켜진 단추는 노란 바탕 + 검은 글씨, 못 누르는 단추는 어두운 바탕.
         * 글자가 칸보다 넓으면 10sp 까지 줄여 맞춘다(잘리거나 뭉개지지 않게).
         */
        private void drawKey(Canvas c, RectF r, String label, boolean enabled, float sizeSp) {
            if (r.width() <= 0f || r.height() <= 0f) return;
            float d = density();
            pFill.setColor(enabled ? Dos.CURSOR_BG : 0x55006A6A);
            c.drawRect(r, pFill);
            pLine.setColor(enabled ? Dos.YELLOW : Dos.DIM);
            c.drawRect(r, pLine);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setColor(enabled ? Dos.BLACK : 0xAA000000);
            float size = sizeSp;
            for (; size > 10f; size -= 0.5f) {
                pText.setTextSize(Dos.sp(getContext(), size));
                if (pText.measureText(label) <= r.width() - 8f * d) break;
            }
            c.drawText(fit(label, r.width() - 8f * d, size), r.centerX(),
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

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (velocities == null) velocities = VelocityTracker.obtain();
            velocities.addMovement(ev);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    dragging = true;
                    moved = false;
                    swipeDx = 0f;
                    seekDrag = false;
                    return true;

                case MotionEvent.ACTION_MOVE: {
                    if (!dragging) return true;
                    if (Math.abs(ev.getX() - downX) > Dos.dp(getContext(), 5)
                            || Math.abs(ev.getY() - downY) > Dos.dp(getContext(), 5)) {
                        moved = true;
                    }
                    if (layoutSeekingPossible() && bars && seekR.contains(downX, downY)) {
                        seekDrag = true;
                        float f = (ev.getX() - seekR.left) / Math.max(1f, seekR.width());
                        seekToFraction(Math.max(0f, Math.min(1f, f)));
                        invalidate();
                        return true;
                    }
                    if (moved) {
                        swipeDx = ev.getX() - downX;
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP: {
                    dragging = false;
                    if (seekDrag) {
                        seekDrag = false;
                        showBars();
                        return true;
                    }
                    if (moved) {
                        float vx = 0f;
                        if (velocities != null) {
                            velocities.computeCurrentVelocity(1000, maxFling);
                            vx = velocities.getXVelocity();
                        }
                        if (locked) {
                            return true;
                        }
                        int step = GalleryNav.swipeStep(swipeDx, getWidth(), vx);
                        swipeDx = 0f;
                        if (step != 0) {
                            next(step);
                            return true;
                        }
                        return true;
                    }
                    tap(ev.getX(), ev.getY());
                    return true;
                }

                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    seekDrag = false;
                    return true;

                default:
                    return super.onTouchEvent(ev);
            }
        }

        /** 시크바를 만질 수 있는 상태인가 (바가 떠 있고 오류가 없을 때). */
        private boolean layoutSeekingPossible() {
            return prepared && duration > 0 && error == null;
        }

        /**
         * 한 번 탭 (v1.0.10) — 단추를 먼저 보고, 단추가 아닌 곳이면
         * **가운데 1/3 = 위·아래 바 켜고 끄기**, 왼쪽/오른쪽 1/3 = 이전/다음이다.
         * 바가 숨은 상태에서도 같은 규칙이라 손이 헷갈리지 않는다.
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
                // 바가 숨은 상태 — 왼쪽 1/3 이전, 오른쪽 1/3 다음, 가운데 = 바 보이기
                int step = PhotoFit.third(x, 0f, getWidth());
                if (step < 0) {
                    next(-1);
                } else if (step > 0) {
                    next(1);
                } else {
                    showBars();
                }
                return;
            }
            // 바가 떠 있을 때 — 단추 먼저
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
                String label = state.nextSpeed();
                applySpeed();
                showBars();
                setMsgSafe("배속 " + label);
                return;
            }
            if (keyR[PlayerBars.RATIO].contains(x, y)) {
                String label = state.nextRatio();
                layoutVideo();
                showBars();
                setMsgSafe("비율 " + label);
                return;
            }
            if (keyR[PlayerBars.ROT].contains(x, y)) {
                int deg = state.nextRotation();
                layoutVideo();
                showBars();
                setMsgSafe("회전 " + deg + "°");
                return;
            }
            if (keyR[PlayerBars.VOL].contains(x, y)) {
                volumeStep(1);
                return;
            }
            if (keyR[PlayerBars.BRIGHT].contains(x, y)) {
                brightStep(1);
                return;
            }
            if (keyR[PlayerBars.LOCK].contains(x, y)) {
                setLocked(true);
                return;
            }
            if (keyR[PlayerBars.CLOSE].contains(x, y)) {      // v1.0.29 — [종료]
                if (listener != null) listener.onClose(index, pathNow());
                return;
            }
            // 시크바를 그냥 콕 눌렀을 때 — 그 자리로 이동
            if (layoutSeekingPossible() && seekR.contains(x, y)) {
                seekToFraction((x - seekR.left) / Math.max(1f, seekR.width()));
                showBars();
                return;
            }
            // 위·아래 바의 빈 자리 — 바 접기
            if (y < topBar.bottom || y > bottomBar.top) {
                toggleBars();
                return;
            }
            // 영상 화면 — 가운데 1/3 이면 즉시 접기, 좌·우 1/3 이면 이전/다음
            int step = PhotoFit.third(x, 0f, getWidth());
            if (step < 0) {
                next(-1);
            } else if (step > 0) {
                next(1);
            } else {
                toggleBars();
            }
        }

        private void setMsgSafe(String s) {
            if (layer != null) layer.setContentDescription(s);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (velocities != null) {
                velocities.recycle();
                velocities = null;
            }
            super.onDetachedFromWindow();
        }
    }
}
