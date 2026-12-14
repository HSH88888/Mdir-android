package com.hsh.mdir;

/**
 * 아래 `[파일 정보]` 상자 **높이 조절** 계산 (v1.0.33) — 순수 자바라 `tools/unittest` 에서 그대로 돌린다.
 *
 * 좁은 화면(접힌 폴드·세로)에서는 `[파일 정보]` 가 목록 아래 한 줄 상자로 들어간다. v1.0.32 까지는
 * 높이가 {@link InfoText#heightDp} 하나로 박혀 있어 사용자가 늘리거나 줄일 수 없었다.
 * v1.0.33 부터는 상자 **위 경계선 손잡이**를 위아래로 끌어 높이를 바꾸고, 두 번 탭하면 기본으로 돌아간다.
 *
 *   · 하한 {@link #MIN_DP} — 네 줄(이름·경로·종류·수정)과 아이콘이 뭉개지지 않는 높이.
 *   · 상한 {@link #MAX_DP} 와 `화면 높이 − {@link #LIST_MIN_DP}` 중 작은 쪽 — 위 목록이
 *     손가락으로 쓸 수 있는 높이를 남겨 둔다(접힌 폴드 620dp → 360dp, 500dp → 340dp).
 *   · 기본값은 글자 크기를 따라가는 {@link InfoText#heightDp} 이고, 저장값이 0 이면 그 기본을 쓴다.
 *     그래서 [가+]/[가-] 로 글자를 키워도 한 번도 안 끈 사람은 예전처럼 자동으로 맞는다.
 *   · 높이는 dp 로 저장한다(`SharedPreferences` `infoBottomDp`) — 화면을 돌려도 같은 물리 높이.
 *
 * 위로 끌면(dy<0) **커진다** — 손잡이가 상자 위에 있으니 손가락을 따라 경계선이 올라가는 셈이다.
 */
final class InfoGeom {

    /** 손잡이 높이 (dp) — 잡기 쉽고 목록을 가리지 않게. */
    static final int HANDLE_DP = 12;
    /** 좁힐 수 있는 하한 (dp) — 네 줄 + 아이콘. */
    static final int MIN_DP = 56;
    /** 넓힐 수 있는 상한 (dp). */
    static final int MAX_DP = 360;
    /** 키운 뒤에도 위 목록에 남겨 둘 높이 (dp). */
    static final int LIST_MIN_DP = 160;
    /** 두 번 탭으로 보는 간격 (ms) — 세로 패널 손잡이({@link SplitGeom})와 같다. */
    static final long DOUBLE_TAP_MS = SplitGeom.DOUBLE_TAP_MS;

    private InfoGeom() {
    }

    /** 키울 수 있는 상한 (dp) — {@link #MAX_DP} 와 `화면 높이 − {@link #LIST_MIN_DP}` 중 작은 쪽. */
    static int maxDp(float screenHeightDp) {
        int h = Math.round(screenHeightDp);
        int room = h - LIST_MIN_DP;
        int max = Math.min(MAX_DP, room);
        if (max < MIN_DP) max = MIN_DP;     // 아주 낮은 화면에서도 하한은 지킨다
        return max;
    }

    /** 저장해 둔 높이를 지금 화면에 맞춘다 — 0 이하면 기본 높이({@code defaultDp}). */
    static int clampDp(int saved, float screenHeightDp, int defaultDp) {
        int want = saved > 0 ? saved : (defaultDp > 0 ? defaultDp : MIN_DP);
        int max = maxDp(screenHeightDp);
        if (want < MIN_DP) want = MIN_DP;
        if (want > max) want = max;
        return want;
    }

    /** 끌어서 정한 높이 — 위로 끌면(dyPx<0) 커진다. */
    static int draggedDp(int startDp, float dyPx, float density) {
        float d = density > 0f ? density : 1f;
        return Math.round(startDp - dyPx / d);
    }

    /** 지금 높이가 기본값과 같은가 — 같으면 저장값을 0 으로 두어 글자 크기를 따라가게 한다. */
    static int savedDp(int shownDp, int defaultDp) {
        return shownDp == defaultDp ? 0 : shownDp;
    }

    /** 안내 글자 — 끌어서 정한 높이를 알려 준다. */
    static String label(int dp) {
        return "파일 정보 높이 " + dp + "dp";
    }
}
