package com.hsh.mdir;

/**
 * `[파일 정보]` 인라인 영상의 **스피커 단추 자리** 계산 (v1.0.28) — 순수 자바라 `tools/unittest` 에서
 * 그대로 돌린다(Android 의존 없음). `InfoVideo` 가 이 값을 그대로 `FrameLayout` 여백에 넣는다.
 *
 * 사용자 요청(2026-12-14): `"[파일 정보] 안에서 영상이 바로 재생되는데 소리가 갑자기 나지 않게,
 * 처음엔 무음이 기본이고 스피커 모양 단추를 오른쪽 아래에 달아 줘."`
 *
 * 자리 규칙
 *   · 영상 상자(`boxNow`)의 **오른쪽 아래 모서리 안쪽**에 붙인다 — 상자를 살짝 띄워(4dp) 띄운다.
 *   · 단추 한 변은 **44dp**(안드로이드가 권하는 손가락 크기). 상자가 작으면(88dp 미만) 상자의 45%,
 *     그래도 36dp 아래로는 줄이지 않는다 — 접힌 폴드의 좁은 세로 패널에서도 누를 수 있게.
 *   · 경계선을 끌거나 화면을 돌려 상자가 바뀌면 이 계산을 **다시** 해서 따라간다.
 *   · 상자나 창 밖으로는 나가지 않는다(음수 여백 = 화면 밖으로 사라짐 방지).
 */
final class SpeakerGeom {

    /** 손가락에 편한 단추 한 변 (dp). */
    static final float TOUCH_DP = 44f;
    /** 아주 작은 미리보기에서도 이 아래로는 줄이지 않는다 (dp). */
    static final float MIN_DP = 36f;
    /** 영상 오른쪽·아래 모서리에서 띄우는 거리 (dp) — 영상 위에 살짝 얹힌 느낌. */
    static final float PAD_DP = 4f;

    private SpeakerGeom() {
    }

    /**
     * 상자 안에 들어가는 단추 한 변 (dp) — 44dp, 상자가 작으면 상자의 45%(하한 36dp).
     * 상자 크기가 0 이면 0(그리지 않는다).
     */
    static float sizeDp(float boxWDp, float boxHDp) {
        float box = Math.min(boxWDp, boxHDp);
        if (box <= 0f) return 0f;
        float dp = Math.min(TOUCH_DP, box * 0.45f);
        return Math.max(MIN_DP, dp);
    }

    /** 위 값을 px 로 — `density` 는 `DisplayMetrics.density`. */
    static int sizePx(float density, float boxWDp, float boxHDp) {
        float dp = sizeDp(boxWDp, boxHDp);
        if (dp <= 0f) return 0;
        return Math.max(1, Math.round(dp * Math.max(0.1f, density)));
    }

    /**
     * 영상 상자(px) 오른쪽 아래에 붙인 단추 자리 `{left, top, right, bottom}` (px).
     *
     * `hostW`·`hostH` 는 단추를 담는 창의 크기 — 0 이면(아직 배치 전) 창 밖으로 미는 보정만 건너뛴다.
     */
    static float[] rect(float boxL, float boxT, float boxR, float boxB,
                        int sizePx, int padPx, int hostW, int hostH) {
        float left = boxR - padPx - sizePx;
        float top = boxB - padPx - sizePx;
        if (left < boxL) left = boxL;               // 상자가 단추보다 작으면 상자 모서리에 맞춘다
        if (top < boxT) top = boxT;
        if (hostW > 0 && left + sizePx > hostW) left = hostW - sizePx;
        if (hostH > 0 && top + sizePx > hostH) top = hostH - sizePx;
        if (left < 0f) left = 0f;
        if (top < 0f) top = 0f;
        return new float[]{left, top, left + sizePx, top + sizePx};
    }

    /** 손가락 좌표가 단추 안인가 — 영상 탭(재생/일시정지)과 겹치지 않게 미리 본다. */
    static boolean hit(float x, float y, float l, float t, float r, float b) {
        return x >= l && x <= r && y >= t && y <= b;
    }

    /** 단추가 하는 일 — 접근성 설명·상태줄 안내에 쓴다. */
    static String label(boolean muted) {
        return muted ? "소리 켜기" : "소리 끄기";
    }
}
