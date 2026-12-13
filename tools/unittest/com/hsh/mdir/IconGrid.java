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
 *   · 타일은 정사각에 가깝게 — 그림 상자(타일 폭) 아래에 파일 이름이 두 줄까지 붙는다 (v1.0.16).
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
    /** 이름 한 줄 높이의 기준 (dp) — 글자 크기를 모를 때 쓰는 옛 값 (v1.0.16 까지). */
    static final float LABEL_DP = 14f;
    /**
     * 이름 글자 크기의 타일 폭 상한 비율 (v1.0.17) — 타일 폭의 24%.
     * 5·6·8열처럼 타일이 좁을 때 글자가 한 줄에 두세 자만 들어가 깨지는 것을 막는다.
     */
    static final float NAME_MAX_RATIO = 0.24f;
    /** 이름 글자 크기의 바닥 (dp) — 타일이 아주 좁아도 이보다 작게는 하지 않는다 (v1.0.17). */
    static final float NAME_MIN_DP = 12f;
    /** 이름 한 줄 높이 = 글자 크기 × 1.25 (v1.0.17). */
    static final float LINE_RATIO = 1.25f;
    /**
     * 타일 아래 이름 줄 수 (v1.0.16) — 긴 이름이 `Download/A/Walkie...` 처럼 한 줄에서
     * 잘리지 않도록 두 줄까지 보여 준다.
     */
    static final int LABEL_LINES = 2;
    /** 낱말이 어색하게 끊기지 않도록 여기서 먼저 나눠 본다 — 경로·확장자·공백. */
    private static final String BREAK_CHARS = " /\\-_.()·,";

    /** 글자 폭을 재는 함수 — 안드로이드는 Paint, JVM 시험은 글자당 고정 폭. */
    interface Width {
        float of(String s);
    }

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

    /**
     * 타일 아래 이름 글자 크기 (px) — **목록 글자 크기(fontSp)를 따라 커지고 작아진다** (v1.0.17).
     *
     * v1.0.16 까지는 이름 줄 높이가 14dp 로 고정이라 12sp 를 넘으면 글씨가 더 커지지 않았다.
     * 이제 `textPx`(글자 크기)를 그대로 쓰되, 타일이 좁을 때를 위해 타일 폭의
     * {@link #NAME_MAX_RATIO}배를 상한으로 둔다(최소 {@code minPx} = 12dp).
     */
    static float nameSize(float textPx, float tileWpx, float minPx) {
        float cap = Math.max(minPx, tileWpx * NAME_MAX_RATIO);
        float v = Math.min(textPx, cap);
        return v < 1f ? 1f : v;
    }

    /** 이름 한 줄 높이 (px) — 글자 크기 × {@link #LINE_RATIO}. */
    static float nameLineH(float nameSizePx) {
        return Math.max(1f, nameSizePx * LINE_RATIO);
    }

    /**
     * 타일 한 줄 높이 (px) — 그림 상자 + 이름 영역(두 줄) + 아래 여백.
     * `labelH` 는 {@link #labelH(float)} 로 잰 이름 영역 높이다 (v1.0.16).
     */
    static float rowH(float tileW, float labelH, float gap) {
        return thumbH(tileW) + labelH + gap;
    }

    /** 이름 영역 높이 (px) — 두 줄 높이 + 두 줄 사이 여백 (v1.0.16). */
    static float labelH(float lineH) {
        float l = Math.max(1f, lineH);
        return l * LABEL_LINES + labelGap(lineH);
    }

    /** 두 줄 사이 여백 (px) — 한 줄 높이의 15%, 최소 1px. */
    static float labelGap(float lineH) {
        return Math.max(1f, Math.max(1f, lineH) * 0.15f);
    }

    /** k 줄째의 윗변 y (이름 영역 꼭대기에서 잰 값) — 1줄 이름도 늘 같은 자리에 붙는다. */
    static float lineTop(float lineH, int k) {
        float l = Math.max(1f, lineH);
        return Math.max(0, k) * (l + labelGap(lineH));
    }

    /**
     * 타일 아래 이름을 최대 두 줄로 나눈다 (v1.0.16).
     *
     * 반환은 늘 두 칸이다 — `[0]` 첫 줄, `[1]` 둘째 줄 (한 줄에 들어가면 `[1]` 은 빈 글자).
     *   · 폭 안에 들어가면 그대로 한 줄.
     *   · 넘치면 경로·확장자·공백 경계에서 먼저 나누고, 경계가 없으면 글자 사이에서 나눈다.
     *   · 둘째 줄도 넘칠 때만 끝을 `…` 로 줄인다.
     */
    static String[] wrapName(String name, float maxW, Width w) {
        String[] out = {"", ""};
        if (name == null || name.length() == 0) return out;
        if (maxW <= 0f || w == null) {
            out[0] = name;
            return out;
        }
        if (w.of(name) <= maxW) {
            out[0] = name;
            return out;
        }
        int cut = breakIndex(name, maxW, w);
        if (cut <= 0) {
            out[0] = ellipsize(name, maxW, w);
            return out;
        }
        out[0] = trimRight(name.substring(0, cut));
        out[1] = ellipsize(trimLeft(name.substring(cut)), maxW, w);
        return out;
    }

    /** 첫 줄에서 자를 자리 — 폭에 들어가는 가장 긴 앞부분, 가까운 경계가 있으면 그곳. */
    static int breakIndex(String s, float maxW, Width w) {
        if (s == null || s.length() == 0) return 0;
        int fit = 0;
        for (int i = 1; i <= s.length(); i++) {
            if (w.of(s.substring(0, i)) <= maxW) fit = i;
            else break;
        }
        if (fit <= 0) return 0;
        if (fit >= s.length()) return s.length();
        // 경계(공백·/·.·-·_)가 가까이 있으면 거기서 나눈다 — 낱말 중간에서 끊기지 않게.
        for (int j = fit; j > Math.max(1, fit - 6); j--) {
            if (BREAK_CHARS.indexOf(s.charAt(j - 1)) >= 0
                    && trimRight(s.substring(0, j)).length() > 0) {
                return j;
            }
        }
        return fit;
    }

    /** 폭에 맞게 끝을 `…` 로 줄인다 — 폭이 아주 좁으면 `…` 하나. */
    static String ellipsize(String s, float maxW, Width w) {
        if (s == null) return "";
        if (w == null || maxW <= 0f) return s;
        if (w.of(s) <= maxW) return s;
        for (int n = s.length() - 1; n > 0; n--) {
            String t = trimRight(s.substring(0, n)) + "\u2026";
            if (t.length() > 1 && w.of(t) <= maxW) return t;
        }
        return "\u2026";
    }

    static String trimRight(String s) {
        int n = s == null ? 0 : s.length();
        while (n > 0 && s.charAt(n - 1) == ' ') n--;
        return n <= 0 ? "" : s.substring(0, n);
    }

    static String trimLeft(String s) {
        int i = 0;
        int n = s == null ? 0 : s.length();
        while (i < n && s.charAt(i) == ' ') i++;
        return i >= n ? "" : s.substring(i);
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
