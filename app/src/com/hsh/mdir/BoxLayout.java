package com.hsh.mdir;

/**
 * `[박스]` 키보드(오른쪽 아래 한손 3×4 베이지 기계식 키패드)의 배치 — v1.0.29.
 *
 *   ┌───────┬───────┬───────┐
 *   │ 음성   │   ▲   │ 상위.. │
 *   ├───────┼───────┼───────┤
 *   │   ◀   │ Enter │   ▶   │
 *   ├───────┼───────┼───────┤
 *   │ 보기   │   ▼   │ 복사   │
 *   ├───────┼───────┼───────┤
 *   │ 이름   │ 선택   │ 삭제   │
 *   └───────┴───────┴───────┘
 *
 * 왼쪽 두 칸 여백 없이 **오른쪽 아래**에 붙여, 폰을 든 오른손 엄지 하나로 방향·열기·복사·삭제를
 * 모두 짚을 수 있게 했다. 키캡은 두 줄 키보드와 같은 베이지 기계식(`Caps`)이다.
 *
 * 토큰은 두 줄 키보드와 **같은 이름**을 쓴다(`MainActivity.onPadKey` 가 그대로 받는다) —
 * 그래서 새 키를 배울 필요 없이 `음성·▲◀▼▶·Enter·상위·보기·복사·이름·선택·삭제` 만 늘었다.
 *
 * 안드로이드 의존이 없어 단위 시험(`BoxLayoutTest`)이 칸 수·토큰·자리 계산을 그대로 검사한다.
 * 그리는 쪽은 {@link BoxKeyboard} 다.
 */
final class BoxLayout {

    /** 키 하나의 최소 크기 (dp) — 엄지로 짚기 좋은 크기. */
    static final float KEY_DP = 42f;
    /** 키 사이 간격 (dp). */
    static final float GAP_DP = 3f;
    /** 판 좌우·위아래 여백 (dp). */
    static final float PAD_DP = 4f;
    /** 글자 크기 (sp). */
    static final float FONT_SP = 11f;

    /** 키가 보내는 토큰 — `MainActivity.onPadKey` 가 받는 이름과 같다. */
    static final String[][] TOKENS = {
            {"VOICE", "UP", "PARENT"},
            {"LEFT", "ENTER", "RIGHT"},
            {"F3", "DOWN", "F5"},
            {"F2", "SPACE", "F8"},
    };

    /** 키캡에 그리는 글자. */
    static final String[][] LABELS = {
            {"음성", "\u25B2", "상위.."},
            {"\u25C0", "Enter", "\u25B6"},
            {"보기", "\u25BC", "복사"},
            {"이름", "선택", "삭제"},
    };

    private BoxLayout() {
    }

    /** 줄 수 (4). */
    static int rows() {
        return TOKENS.length;
    }

    /** 한 줄 칸 수 (3). */
    static int cols() {
        return TOKENS[0].length;
    }

    /** 그 자리의 토큰 — 범위를 벗어나면 빈 문자열. */
    static String token(int row, int col) {
        if (row < 0 || row >= TOKENS.length) return "";
        if (col < 0 || col >= TOKENS[row].length) return "";
        return TOKENS[row][col];
    }

    /** 그 자리에 그릴 글자 — 없으면 빈 문자열. */
    static String label(int row, int col) {
        if (row < 0 || row >= LABELS.length) return "";
        if (col < 0 || col >= LABELS[row].length) return "";
        return LABELS[row][col];
    }

    /** 토큰이 몇 행 몇 칸인가 (`row * 10 + col`) — 없으면 -1. */
    static int indexOf(String token) {
        for (int r = 0; r < TOKENS.length; r++) {
            for (int c = 0; c < TOKENS[r].length; c++) {
                if (TOKENS[r][c].equals(token)) return r * 10 + c;
            }
        }
        return -1;
    }

    /** 판 전체 폭 (dp) — 세 칸 + 사이 간격 둘 + 좌우 여백. */
    static float widthDp() {
        return PAD_DP * 2f + cols() * KEY_DP + (cols() - 1) * GAP_DP;
    }

    /** 판 전체 높이 (dp) — 네 줄 + 사이 간격 셋 + 위아래 여백 (+ 키캡 아래 옆면 3dp). */
    static float heightDp() {
        return PAD_DP * 2f + rows() * KEY_DP + (rows() - 1) * GAP_DP + 3f;
    }

    /** 키 하나의 자리 `{x, y, w, h}` (dp) — 판 왼쪽 위가 (0, 0). */
    static float[] keyRect(int row, int col) {
        if (row < 0 || row >= rows() || col < 0 || col >= cols()) return new float[4];
        float x = PAD_DP + col * (KEY_DP + GAP_DP);
        float y = PAD_DP + row * (KEY_DP + GAP_DP);
        return new float[]{x, y, KEY_DP, KEY_DP};
    }

    /** (x, y) 가 몇 행 몇 칸인가 (`row * 10 + col`) — 없으면 -1. */
    static int hit(float x, float y) {
        for (int r = 0; r < rows(); r++) {
            float y0 = PAD_DP + r * (KEY_DP + GAP_DP);
            if (y < y0 || y > y0 + KEY_DP) continue;
            for (int c = 0; c < cols(); c++) {
                float x0 = PAD_DP + c * (KEY_DP + GAP_DP);
                if (x >= x0 && x <= x0 + KEY_DP) return r * 10 + c;
            }
        }
        return -1;
    }

    /** 배치가 온전한가 — 네 줄 길이가 같고 토큰·글자가 빠짐없이 겹치지 않는다. */
    static boolean isValid() {
        int n = cols();
        if (n <= 0) return false;
        for (int r = 0; r < TOKENS.length; r++) {
            if (TOKENS[r].length != n || LABELS[r].length != n) return false;
        }
        for (int r = 0; r < TOKENS.length; r++) {
            for (int c = 0; c < n; c++) {
                String t = TOKENS[r][c];
                if (t == null || t.isEmpty()) return false;
                if (label(r, c) == null || label(r, c).isEmpty()) return false;
                if (indexOf(t) != r * 10 + c) return false;   // 같은 토큰이 두 번 나온다
            }
        }
        return true;
    }
}
