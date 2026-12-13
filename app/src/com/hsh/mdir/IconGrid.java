package com.hsh.mdir;

/**
 * 아이콘(격자) 보기의 계산 (v1.0.9, v1.0.14 자동 열 수) — `DirPanelView` 의 아이콘 모드와
 * `MainActivity` 의 툴바 `[아이콘]`·`[아-]`·`[아+]` 가 함께 쓴다.
 * 안드로이드 의존이 없어 JVM 단위 시험으로 검사한다.
 *
 *   · 열 수: 2열(아주 크게) · 3열(크게) · 4열(보통) · 5열(작게) · 6열(아주 작게) · 8열(빽빽)
 *   · **처음(자동)**: 사용자가 아직 열 수를 정하지 않았으면 화면 폭으로 계산한다 —
 *     보통 스마트폰 홈 화면 앱 아이콘 타일(약 {@link #TILE_DP}dp) 크기를 기준으로
 *     S25 세로(411dp) 4열 · 2칸 분할(200dp) 2열 · 가로 넓은 화면 6~8열.
 *   · 타일은 정사각에 가깝게 — 그림 상자(타일 폭) 위에 파일 이름 한 줄이 붙는다.
 *   · 핀치: 두 손가락을 벌리면 타일이 커지고(열 줄임), 오므리면 작아진다(열 늘림).
 *   · 스크롤은 **타일 한 줄** 단위 — 항목 번호 = 줄 × 열 + 칸.
 *
 * 화면 폭·여백·간격은 px 로 받는다 (밀도는 부르는 쪽이 곱해 넘긴다).
 */
class IconGrid {

    /** 고를 수 있는 열 수 — 순서대로 창에 나온다. */
    static final int[] COLS = {2, 3, 4, 5, 6, 8};
    /** 사용자가 아직 열 수를 정하지 않았다 — 화면 폭으로 자동 계산한다 (v1.0.14). */
    static final int AUTO = 0;
    /** 기준 타일 크기 (dp) — 보통 스마트폰 홈 화면 앱 아이콘 한 칸. */
    static final float TILE_DP = 95f;
    /** 이름 한 줄 높이 (dp) — 타일 아래. */
    static final float LABEL_DP = 14f;

    private IconGrid() {
    }

    static int count() {
        return COLS.length;
    }

    static int at(int i) {
        if (i < 0) return COLS[0];
        if (i >= COLS.length) return COLS[COLS.length - 1];
        return COLS[i];
    }

    /** 창에 그릴 글자 — `2열 (아주 크게)`. */
    static String optionLabel(int i) {
        switch (COLS[clampIndex(i)]) {
            case 2:
                return "2열 (아주 크게)";
            case 3:
                return "3열 (크게)";
            case 4:
                return "4열 (보통)";
            case 5:
                return "5열 (작게)";
            case 6:
                return "6열 (아주 작게)";
            default:
                return "8열 (빽빽)";
        }
    }

    static String[] optionLabels() {
        String[] out = new String[COLS.length];
        for (int i = 0; i < COLS.length; i++) out[i] = optionLabel(i);
        return out;
    }

    /**
     * 화면 폭만 보고 고르는 자동 열 수 (v1.0.14) — 타일 한 칸이 {@link #TILE_DP}dp 가 되도록
     * 폭을 나눈 뒤, 고를 수 있는 열 수(2·3·4·5·6·8) 가운데 그보다 크지 않은 가장 큰 값.
     *
     *   411dp(S25 세로) → 4열 · 200dp(2칸 분할) → 2열 · 600dp → 6열 · 800dp 이상 → 8열.
     */
    static int defaultColsForWidth(float widthDp) {
        if (widthDp <= 0f) return COLS[0];
        int n = (int) (widthDp / TILE_DP);
        int best = COLS[0];
        for (int c : COLS) {
            if (c <= n && c > best) best = c;
        }
        return best;
    }

    /** 저장된 열 수 → 지금 쓸 열 수 (`AUTO` 이거나 0 이하면 화면 폭으로 계산). */
    static int resolveCols(int cols, float widthDp) {
        return cols <= AUTO ? defaultColsForWidth(widthDp) : clampCols(cols);
    }

    static int clampIndex(int i) {
        if (i < 0) return 0;
        if (i >= COLS.length) return COLS.length - 1;
        return i;
    }

    /** 이 열 수에 가장 가까운 허용 열 수. */
    static int clampCols(int cols) {
        int best = COLS[0];
        int diff = Math.abs(cols - best);
        for (int c : COLS) {
            int d = Math.abs(cols - c);
            if (d < diff) {
                best = c;
                diff = d;
            }
        }
        return best;
    }

    /** 이 열 수가 허용 목록의 몇 번째인가 — 없으면 가장 가까운 것. */
    static int indexOf(int cols) {
        for (int i = 0; i < COLS.length; i++) {
            if (COLS[i] == cols) return i;
        }
        return indexOf(clampCols(cols));
    }

    /** 핀치로 열 수를 하나 옮긴다 — dir -1 = 더 크게(열 줄임), +1 = 더 작게(열 늘림). */
    static int zoom(int cols, int dir) {
        int i = indexOf(cols) + (dir > 0 ? 1 : dir < 0 ? -1 : 0);
        return at(i);
    }

    /** 이전/다음 열 수 — 창의 [◀][▶] 에 쓴다. */
    static int prevCols(int cols) {
        return zoom(cols, -1);
    }

    static int nextCols(int cols) {
        return zoom(cols, 1);
    }

    /** 타일 폭 (px) — 화면 폭에서 양끝 여백과 칸 사이 간격을 뺀다. */
    static float tileW(int viewW, float pad, float gap, int cols) {
        int c = Math.max(1, cols);
        float w = viewW - pad * 2 - gap * (c - 1);
        if (w < 1f) w = 1f;
        float t = w / c;
        return t < 1f ? 1f : t;
    }

    /** 그림 상자 높이 (px) — 타일 폭과 거의 같게(정사각). */
    static float thumbH(float tileW) {
        return Math.max(1f, tileW);
    }

    /** 타일 한 줄 높이 (px) — 그림 상자 + 이름 한 줄 + 아래 여백. */
    static float rowH(float tileW, float labelH, float gap) {
        return thumbH(tileW) + labelH + gap;
    }

    /** 화면에 보이는 타일 줄 수 — 최소 1. */
    static int rowsVisible(int bodyH, float rowH) {
        if (rowH <= 0f) return 1;
        int n = (int) (bodyH / rowH);
        return Math.max(1, n);
    }

    /** 항목 수 → 타일 줄 수. */
    static int rowCount(int items, int cols) {
        int c = Math.max(1, cols);
        return (items + c - 1) / c;
    }

    /** 줄·칸 → 항목 번호 (범위 밖이면 -1). */
    static int index(int row, int col, int cols, int items) {
        if (row < 0 || col < 0 || col >= Math.max(1, cols)) return -1;
        int i = row * Math.max(1, cols) + col;
        return i >= 0 && i < items ? i : -1;
    }

    /** 항목 번호 → 줄. */
    static int rowOf(int index, int cols) {
        return index / Math.max(1, cols);
    }

    /** 항목 번호 → 칸. */
    static int colOf(int index, int cols) {
        return index % Math.max(1, cols);
    }

    /** 그 줄의 첫 항목 번호 — 스크롤 위치(줄)를 항목 번호로 바꿀 때. */
    static int firstOfRow(int row, int cols) {
        return Math.max(0, row) * Math.max(1, cols);
    }

    /** 스크롤 위치(항목 번호) → 그 항목이 있는 줄. */
    static int rowAt(int topItem, int cols) {
        return Math.max(0, topItem) / Math.max(1, cols);
    }

    /** 커서가 보이도록 첫 줄을 고른다 — 지금 줄이 화면 밖이면 그 줄이 보이게. */
    static int firstRowFor(int cursor, int firstRow, int rowsVisible, int items, int cols) {
        int total = rowCount(items, cols);
        int vis = Math.max(1, rowsVisible);
        int cur = rowOf(Math.max(0, cursor), cols);
        int first = Math.max(0, firstRow);
        if (cur < first) first = cur;
        if (cur >= first + vis) first = cur - vis + 1;
        int max = Math.max(0, total - vis);
        if (first > max) first = max;
        if (first < 0) first = 0;
        return first;
    }

    /** 머리줄에 쓸 글자 — `1,204개 4열`. */
    static String headLabel(int items, int cols) {
        return items + "개 " + cols + "열";
    }
}
