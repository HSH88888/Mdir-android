package com.hsh.mdir;

/**
 * `간단` 보기의 열 수 계산 (v1.0.14) — 순수 자바라 `tools/unittest` 에서 그대로 돌린다.
 *
 * v1.0.13 까지는 {@link ToolBar#columnsForWidth} 가 화면 폭만 130dp 로 나눠 무조건
 * 2~4열을 골랐다. 그래서 항목이 몇 개 없어도 오른쪽에 **빈 열**이 남고, 이름이 길어도
 * 3열로 밀어 넣어 대부분 `…` 으로 잘렸다.
 *
 * v1.0.14 규칙
 *   1. 화면 폭 기준 최대 열 수 — 130dp 한 열로 2~4열.
 *   2. **빈 열 방지** — 항목 수가 `보이는 줄 수 × (열 - 1)` 이하이면 그 열은 비므로 하나 줄인다.
 *      (예: 18줄이 보이고 22개면 3열째가 비어 3열 → 2열. 1열에 다 들어가면 1열까지.)
 *   3. **이름 길이** — 3열 이상에서 상위 항목들의 평균 이름 폭이 한 열 폭을 넘겨 대부분
 *      `…` 으로 잘리면 한 단계(3열 → 2열)만 줄여 이름이 읽히게 한다.
 *
 * 열 폭은 패널 폭을 열 수로 나눈 값이고, 이름 폭·줄 수는 부르는 쪽(DirPanelView)이 잰다.
 */
final class SimpleColumns {

    /** 한 열에 필요한 최소 폭 (dp). */
    static final float MIN_COL_DP = 130f;
    /** 간단 보기의 최대 열 수. */
    static final int MAX = 4;
    /** 간단 보기의 최소 열 수 — 1열에 다 들어가는 몇 개뿐이면 1열이 가장 시원하다. */
    static final int MIN = 1;

    private SimpleColumns() {
    }

    /** 화면 폭만 보고 고르는 열 수 — 최소 2, 최대 4 (v1.0.13 과 같은 값). */
    static int byWidth(float widthDp) {
        int n = (int) (widthDp / MIN_COL_DP);
        if (n < 2) n = 2;
        if (n > MAX) n = MAX;
        return n;
    }

    /** 한 열의 폭 (dp) — 화면 폭을 열 수로 나눈 값. */
    static float colWidth(float widthDp, int cols) {
        int c = Math.max(1, cols);
        return Math.max(1f, widthDp) / c;
    }

    /** 빈 열 방지 — 항목 수가 `줄 × (열 - 1)` 이하이면 열을 하나 줄인다. */
    static int fitItems(int cols, int itemsCount, int rowsVisible) {
        int c = Math.max(MIN, cols);
        int rows = Math.max(1, rowsVisible);
        while (c > MIN && itemsCount <= rows * (c - 1)) c--;
        return c;
    }

    /**
     * 이름 길이 — 3열 이상에서 평균 이름 폭이 한 열 폭을 넘으면(대부분 `…` 으로 잘림)
     * 한 단계만 줄인다.
     */
    static int fitNames(int cols, float widthDp, float nameDp) {
        int c = Math.max(MIN, cols);
        if (c >= 3 && nameDp > colWidth(widthDp, c)) c--;
        return c;
    }

    /** 폭·항목 수만으로 — 빈 열을 막는다. */
    static int compute(float widthDp, int itemsCount, int rowsVisible) {
        return fitItems(byWidth(widthDp), itemsCount, rowsVisible);
    }

    /** 폭·항목 수·평균 이름 폭으로 — 빈 열과 이름 잘림을 함께 막는다. */
    static int compute(float widthDp, int itemsCount, int rowsVisible, float nameDp) {
        return fitNames(compute(widthDp, itemsCount, rowsVisible), widthDp, nameDp);
    }
}
