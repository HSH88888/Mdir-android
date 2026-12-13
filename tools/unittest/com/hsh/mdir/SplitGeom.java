package com.hsh.mdir;

/**
 * 오른쪽 `[파일 정보]` 폭 조절 계산 (v1.0.24) — 순수 자바라 `tools/unittest` 에서 그대로 돌린다.
 *
 * 목록과 `[파일 정보]` 사이의 **얇은 경계선(스플리터)을 좌우로 끌어** 창 폭을 바꾼다.
 *   · 기본 폭은 그대로 — 화면 가로의 34%, 240~300dp (`ToolBar.infoSideWidthDp`).
 *   · 좁힐 수 있는 하한 180dp — 이보다 좁으면 이름·경로가 두 글자씩 끊긴다.
 *   · 넓힐 수 있는 상한은 `min(480dp, 화면 폭 − 240dp)` — 왼쪽 목록이 240dp 아래로
 *     내려가 목록이 쓸모없어지지 않게 한다(접힌 폴드 673dp → 433dp, 800dp → 480dp).
 *   · 경계선을 두 번 탭하면 기본 폭으로 돌아간다(`doubleTap`).
 *
 * 폭은 dp 로 저장한다(`SharedPreferences` `infosidew`) — 화면을 돌려도 같은 물리 폭을 지킨다.
 */
final class SplitGeom {

    /** 경계선 손잡이 폭 (dp) — 잡기 쉽고 목록을 가리지 않게. */
    static final int HANDLE_DP = 10;
    /** 좁힐 수 있는 하한 (dp). */
    static final int MIN_DP = 180;
    /** 넓힐 수 있는 상한 (dp). */
    static final int MAX_DP = 480;
    /** 넓힌 뒤에도 왼쪽 목록에 남겨 둘 폭 (dp). */
    static final int LEFT_MIN_DP = 240;
    /** 두 번 탭으로 보는 간격 (ms). */
    static final long DOUBLE_TAP_MS = 300L;

    private SplitGeom() {
    }

    /** 기본 폭 (dp) — 화면 가로의 34%, 240~300dp. */
    static int defaultDp(float screenWidthDp) {
        return ToolBar.infoSideWidthDp(screenWidthDp);
    }

    /** 넓힐 수 있는 상한 (dp) — 480dp 와 `화면 − 240dp` 중 작은 쪽. */
    static int maxDp(float screenWidthDp) {
        int w = Math.round(screenWidthDp);
        int room = w - LEFT_MIN_DP;
        int max = Math.min(MAX_DP, room);
        if (max < MIN_DP) max = MIN_DP;      // 아주 좁은 화면에서도 하한은 지킨다
        return max;
    }

    /** 저장해 둔 폭을 지금 화면에 맞춘다 — 0 이하면 기본 폭. */
    static int clampDp(int dp, float screenWidthDp) {
        int want = dp > 0 ? dp : defaultDp(screenWidthDp);
        int min = MIN_DP;
        int max = maxDp(screenWidthDp);
        if (max < min) max = min;
        if (want < min) want = min;
        if (want > max) want = max;
        return want;
    }

    /** 끌어서 정한 폭 — 왼쪽으로 끌면(dx<0) 넓어진다. */
    static int draggedDp(int startDp, float dxPx, float density) {
        float d = density > 0f ? density : 1f;
        return Math.round(startDp - dxPx / d);
    }

    /** dp → px (반올림, 최소 1). */
    static int toPx(int dp, float density) {
        float d = density > 0f ? density : 1f;
        return Math.max(1, Math.round(dp * d));
    }

    /** px → dp (반올림). */
    static int toDp(int px, float density) {
        float d = density > 0f ? density : 1f;
        return Math.round(px / d);
    }

    /** 두 번 탭인가 — 앞의 뗀 시각과 지금 누른 시각의 차이만 본다(움직임은 부르는 쪽이 본다). */
    static boolean doubleTap(long prevUpMs, long nowMs) {
        if (prevUpMs <= 0L) return false;
        long dt = nowMs - prevUpMs;
        return dt >= 0L && dt <= DOUBLE_TAP_MS;
    }

    /** 안내 글자 — 끌어서 정한 폭을 알려 준다. */
    static String widthLabel(int dp) {
        return "파일 정보 폭 " + dp + "dp";
    }
}
