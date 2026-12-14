package com.hsh.mdir;

/**
 * `[파일 정보]` 인라인 영상의 **소리 상태** (v1.0.28) — 순수 자바라 `tools/unittest` 에서 그대로 돌린다.
 *
 * 사용자 요청(2026-12-14): `"[파일 정보]에서 영상이 바로 재생될 때 소리가 나면 놀라니까, 처음엔
 * 무음이 기본이고 스피커 모양 단추로 켜고 끄게 해 줘."`
 *
 * 규칙
 *   · 처음 상태는 늘 **무음**({@link #OFF}) — 목록을 훑기만 해도 소리가 나지 않는다.
 *   · 다른 파일로 커서를 옮기거나 재생을 멈추면 `reset()` — 다음 영상도 다시 무음으로 시작한다.
 *   · 스피커 단추를 탭하면 `toggle()` — 무음 ↔ 소리({@link #ON}).
 *     영상 자체를 탭하면 예전 그대로 재생/일시정지다(소리 상태는 건드리지 않는다).
 *
 * 값은 `MediaPlayer.setVolume(left, right)` 에 그대로 넣는다.
 */
final class VideoSound {

    /** 무음 — MediaPlayer 에 주는 소리 크기. */
    static final float OFF = 0f;
    /** 소리 켜짐 — 원래 크기. */
    static final float ON = 1f;

    /** 지금 무음인가. 처음엔 참. */
    private boolean muted = true;

    boolean muted() {
        return muted;
    }

    /** 지금 넣을 소리 크기 — 무음 0f, 켜짐 1f. */
    float volume() {
        return muted ? OFF : ON;
    }

    /** 스피커 단추 — 무음 ↔ 소리. 바뀐 상태(무음인가)를 돌려준다. */
    boolean toggle() {
        muted = !muted;
        return muted;
    }

    /** 새 영상·멈춤 — 다시 무음으로. */
    void reset() {
        muted = true;
    }

    /** 상태줄에 짧게 알릴 한 줄. */
    static String message(boolean muted) {
        return muted
                ? "무음 — 오른쪽 아래 스피커 단추를 누르면 소리가 납니다"
                : "소리 켜짐 — 스피커 단추를 다시 누르면 무음";
    }
}
