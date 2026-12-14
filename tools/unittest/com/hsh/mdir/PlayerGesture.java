package com.hsh.mdir;

/**
 * 동영상 화면 **좌/우 절반 위아래 끌기** 계산 (v1.0.33) — `VideoPlayer` 가 쓰는 순수 자바 부분.
 *
 *  · 왼쪽 절반(x < 폭/2) 을 **위로 끌면 소리가 커지고**, 아래로 끌면 작아진다.
 *  · 오른쪽 절반(x ≥ 폭/2) 은 같은 방식으로 **밝기**를 만진다.
 *  · 잠금 상태에서는 아예 쓰지 않는다(끌어도 아무 일이 없다 — `VideoPlayer` 가 막는다).
 *  · 한 번 탭(제어 바 켜고 끄기)과 헷갈리지 않게, 손가락이 **터치 슬롭을 넘고 세로 이동이
 *    가로보다 클 때만** 끌기로 본다({@link #isDrag}).
 *
 * 화면 높이의 {@link #SPAN} 만큼 끌면 0% ↔ 100% 를 한 번에 지나간다 — 100dp 남짓 끌어도
 * 절반 넘게 움직여, 영상 위에서 손을 크게 흔들지 않아도 된다.
 *
 * 안드로이드 의존이 없어 JVM 단위 시험(`PlayerGestureTest`)이 그대로 검사한다.
 */
class PlayerGesture {

    /** 끌고 있지 않다. */
    static final int NONE = 0;
    /** 왼쪽 절반 — 소리. */
    static final int VOLUME = 1;
    /** 오른쪽 절반 — 밝기. */
    static final int BRIGHT = 2;

    /** 화면 높이의 이 비율만큼 끌면 0 → 100%. */
    static final float SPAN = 0.65f;
    /** 손가락이 이만큼(화면 높이 대비) 움직이면 1% 넘게 바뀐다 — 너무 둔하지 않게. */
    static final float MIN_SPAN = 0.25f;

    private PlayerGesture() {
    }

    /**
     * 이 자리를 끌면 무엇을 만지는가 — 왼쪽 절반은 소리({@link #VOLUME}),
     * 오른쪽 절반은 밝기({@link #BRIGHT}).
     */
    static int kind(float x, float width) {
        if (width <= 0f) return NONE;
        return x < width / 2f ? VOLUME : BRIGHT;
    }

    /**
     * 한 번 탭이 아니라 **끌기**인가 — 터치 슬롭(`slop`, px)을 넘고,
     * 세로 이동이 가로 이동보다 커야 한다(가로 끌기는 이제 아무것도 하지 않는다).
     */
    static boolean isDrag(float dx, float dy, float slop) {
        float ax = Math.abs(dx);
        float ay = Math.abs(dy);
        return ay > Math.max(0f, slop) && ay > ax;
    }

    /**
     * 끌어서 맞춘 비율(0~1). `start` 는 손을 댔을 때의 비율, `dy` 는 **위로 움직인 거리**
     * (누른 y − 지금 y, 위로 끌면 +)다. `height` 는 화면 높이(px).
     */
    static float slide(float start, float dy, float height) {
        float span = height * SPAN;
        if (span < height * MIN_SPAN) span = height * MIN_SPAN;
        if (span <= 0f) return clamp(start);
        return clamp(start + dy / span);
    }

    /** 0~1 사이로 가둔다. */
    static float clamp(float f) {
        if (f < 0f) return 0f;
        if (f > 1f) return 1f;
        return f;
    }
}
