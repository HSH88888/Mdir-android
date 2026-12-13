package com.hsh.mdir;

/**
 * 2줄 도킹 베이지 키보드의 키 배치 (v1.0.9) — 화면을 그리는 `KeyDock` 과 단위 시험이 함께 쓴다.
 *
 *   1줄: [PgUp] [음성 명령] [F2 이름] [F3 보기] [F5 복사] [Space] [Tab] [▲] [ZIP]
 *   2줄: [PgDn] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [Enter] [◀] [▼] [▶]
 *
 * v1.0.9 에서 사용자 요청대로 **1행 2칸에 [F1 도움말]** 을 넣고 **[..]** 을 뺐다
 * (상위 폴더는 목록 맨 위의 `..` 줄과 [◀]·뒤로 가기로 간다). PgUp·PgDn 은 1·2행 첫 칸,
 * `▲◀▼▶` 와 Space·Tab·Enter·ZIP 은 오른손 엄지 구역에 모았다.
 *
 * v1.0.18 — 1행 2칸의 **[F1 도움말]** 을 **[음성 명령]** 으로 바꿀다(토큰은 `VOICE`,
 * 상단 툴바의 [🎤] 를 옮겨 온 것이다 — `MainActivity.onPadKey` 가 `startVoice()` 를 부른다).
 * F1 도움말은 노트북 모드 6행 풀 키보드(`FullKeyboard`)에 그대로 남아 있고,
 * 도움말 창은 거기서 F1 을 누르면 연다.
 *
 * v1.0.19 — 9칸이 **한 화면에 쏙 들어가도록** 가용 폭에 맞춰 스스로 줄인다({@link #fit}).
 *   기본은 글자 11sp·칸 여백 9dp·칸 최소 폭 38dp 인데, 갤럭시 S25 세로(약 411dp)에서는
 *   그대로 두면 오른쪽 [ZIP]·[▶] 가 20~30dp 잘렸다. 그래서 가용 폭이 모자라면
 *   글자 11 → 8.8sp, 여백 9 → 4dp, 칸 최소 폭 38 → 26dp 까지 **비례해서** 줄여
 *   한 화면에 담고, 하한으로도 안 들어가는 아주 좁은 화면(접힌 폴드 300dp 이하)에서만
 *   부모 HorizontalScrollView 의 가로 스와이프에 맡긴다.
 *
 *   fit(가용 폭, 칸 사이 간격, dp 배율, 글자 폭[]) → 칸 폭·글자 크기
 *   는 Android 를 모르는 순수 계산이라 tools/unittest 가 411dp·380dp·280dp 에서 그대로 검사한다.
 */
class KeyLayout {

    // ────────────────────────────────────── 9칸 한 화면 맞춤 (v1.0.19)

    /** 글자 크기 — 기본 11sp, 하한 8.8sp. */
    static final float FONT_SP = 11f;
    static final float FONT_SP_MIN = 8.8f;
    /** 한 칸 안의 좌우 여백 — 기본 9dp, 하한 4dp. */
    static final float PAD_DP = 9f;
    static final float PAD_DP_MIN = 4f;
    /** 한 칸의 최소 폭 — 기본 38dp, 하한 26dp. */
    static final float COL_DP = 38f;
    static final float COL_DP_MIN = 26f;

    /** 한 화면 맞춤 결과 — 칸 폭(px)과 그 칸에 맞춘 글자 크기. */
    static final class Fit {
        /** 칸마다의 폭 (px). */
        final float[] colW;
        /** 글자 크기 (sp). */
        final float fontSp;
        /** 칸 안 좌우 여백 (dp). */
        final float padDp;
        /** 칸 최소 폭 (dp). */
        final float colDp;
        /** 얼마나 줄였나 — 0 = 기본 그대로, 1 = 하한. */
        final float shrink;
        /** 칸 + 간격을 다 더한 폭 (px, 올림). */
        final int totalW;
        /** 하한으로도 가용 폭에 못 들어간다 — 부모가 가로로 밀어야 한다. */
        final boolean scroll;
        /** 맞출 때 쓴 가용 폭 (px). */
        final int availW;

        Fit(float[] colW, float fontSp, float padDp, float colDp, float shrink,
            int totalW, boolean scroll, int availW) {
            this.colW = colW;
            this.fontSp = fontSp;
            this.padDp = padDp;
            this.colDp = colDp;
            this.shrink = shrink;
            this.totalW = totalW;
            this.scroll = scroll;
            this.availW = availW;
        }

        int cols() {
            return colW.length;
        }
    }

    /**
     * 가용 폭에 맞는 칸 폭·글자 크기를 낸다 (v1.0.19).
     *
     * @param availW    부모 뷰가 내준 가로 폭 (px) — 여백 없이 칸 전체가 쓸 수 있는 폭
     * @param gapPx     칸 사이 간격 (px) — 칸 수 + 1 만큼 들어간다
     * @param density   dp → px 배율
     * @param baseTextW 칸마다 가장 긴 글자의 폭 (px, **기본 글자 크기 11sp 로 잰 값**)
     *
     * 규칙:
     *   1. 기본(11sp·9dp·38dp)으로 다 들어가면 그대로 두고 남는 폭을 비례해 넓힌다 — 예전과 같다.
     *   2. 모자라면 세 값을 0~1 로 함께 줄여(비례) 딱 들어가는 지점을 찾는다.
     *      글자 폭은 글자 크기에 비례하므로 미리 잰 값을 그 배율로 곱해 쓴다.
     *   3. 하한(8.8sp·4dp·26dp)으로도 안 들어가면 하한 값 그대로 두고 `scroll = true` — 가로 스와이프.
     */
    static Fit fit(float availW, float gapPx, float density, float[] baseTextW) {
        int n = baseTextW == null ? 0 : baseTextW.length;
        float[] w = new float[n];
        float gaps = gapPx * (n + 1);
        float room = availW - gaps;

        float baseSum = 0f;
        for (int i = 0; i < n; i++) {
            w[i] = colAt(0f, baseTextW[i], density);
            baseSum += w[i];
        }
        if (baseSum > 0f && room >= baseSum) {
            float k = room / baseSum;
            for (int i = 0; i < n; i++) w[i] *= k;
            return new Fit(w, FONT_SP, PAD_DP, COL_DP, 0f,
                    (int) Math.ceil(room + gaps), false, Math.round(availW));
        }

        if (n == 0 || room <= 0f || sumAt(1f, baseTextW, density) > room) {
            // 하한으로도 못 들어간다 — 하한 값 그대로 두고 가로 스와이프에 맡긴다.
            float[] fw = new float[n];
            for (int i = 0; i < n; i++) fw[i] = colAt(1f, baseTextW[i], density);
            return new Fit(fw, FONT_SP_MIN, PAD_DP_MIN, COL_DP_MIN, 1f,
                    (int) Math.ceil(sumOf(fw) + gaps), true, Math.round(availW));
        }

        // 줄이는 정도 s 를 0~1 사이에서 이분 탐색 — 들어가는 가장 큰 글자(가장 작은 s).
        float lo = 0f, hi = 1f;
        for (int it = 0; it < 32; it++) {
            float mid = (lo + hi) / 2f;
            if (sumAt(mid, baseTextW, density) <= room) hi = mid;
            else lo = mid;
        }
        float s = hi;
        float sum = 0f;
        for (int i = 0; i < n; i++) {
            w[i] = colAt(s, baseTextW[i], density);
            sum += w[i];
        }
        if (sum > 0f) {
            float k = room / sum;          // 딱 맞춰 남는 폭을 없앤다
            for (int i = 0; i < n; i++) w[i] *= k;
        }
        float fontSp = fontAt(s);
        return new Fit(w, fontSp, padAt(s), colDpAt(s), s,
                (int) Math.ceil(room + gaps), false, Math.round(availW));
    }

    /** 줄이는 정도 s 일 때의 글자 크기 (sp) — 0.1sp 로 내림해 반올림으로 넘치지 않게. */
    static float fontAt(float s) {
        float sp = FONT_SP - (FONT_SP - FONT_SP_MIN) * s;
        return (float) (Math.floor(sp * 10f) / 10f);   // 0.1sp 내림 — 넘치지 않게
    }

    /** 줄이는 정도 s 일 때의 칸 여백 (dp). */
    static float padAt(float s) {
        return PAD_DP - (PAD_DP - PAD_DP_MIN) * s;
    }

    /** 줄이는 정도 s 일 때의 칸 최소 폭 (dp). */
    static float colDpAt(float s) {
        return COL_DP - (COL_DP - COL_DP_MIN) * s;
    }

    /** 줄이는 정도 s 일 때 한 칸의 폭 (px) — 최소 폭과 (글자 폭 + 여백) 중 큰 쪽. */
    static float colAt(float s, float baseTextW, float density) {
        float text = baseTextW * (FONT_SP - (FONT_SP - FONT_SP_MIN) * s) / FONT_SP;
        return Math.max(colDpAt(s) * density, text + padAt(s) * density);
    }

    /** 줄이는 정도 s 일 때 아홉 칸 폭의 합 (px). */
    static float sumAt(float s, float[] baseTextW, float density) {
        float sum = 0f;
        for (float t : baseTextW) sum += colAt(s, t, density);
        return sum;
    }

    private static float sumOf(float[] w) {
        float sum = 0f;
        for (float t : w) sum += t;
        return sum;
    }

    /** 키가 보내는 토큰 — `MainActivity.onPadKey` 가 받는다. */
    static final String[][] TOKENS = {
            {"PGUP", "VOICE", "F2", "F3", "F5", "SPACE", "TAB", "UP", "ZIP"},
            {"PGDN", "F6", "F7", "F8", "F9", "ENTER", "LEFT", "DOWN", "RIGHT"},
    };

    /** 키캡에 그리는 글자. */
    static final String[][] LABELS = {
            {"PgUp", "음성 명령", "F2 이름", "F3 보기", "F5 복사", "Space", "Tab", "\u25B2", "ZIP"},
            {"PgDn", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "Enter", "\u25C0", "\u25BC", "\u25B6"},
    };

    private KeyLayout() {
    }

    /** 한 줄의 칸 수 (두 줄이 같다). */
    static int cols() {
        return TOKENS[0].length;
    }

    static int rows() {
        return TOKENS.length;
    }

    /** 그 자리의 토큰 — 범위를 벗어나면 빈 문자열. */
    static String token(int row, int col) {
        if (row < 0 || row >= TOKENS.length) return "";
        if (col < 0 || col >= TOKENS[row].length) return "";
        return TOKENS[row][col];
    }

    /** 그 자리에 그릴 글자 — 없으면 토큰을 그대로. */
    static String label(int row, int col) {
        if (row < 0 || row >= LABELS.length) return "";
        if (col < 0 || col >= LABELS[row].length) return "";
        return LABELS[row][col];
    }

    /** 그 열에서 가장 긴 글자 (칸 너비 계산에 쓴다). */
    static String widestLabel(int col) {
        String out = "";
        for (int r = 0; r < LABELS.length; r++) {
            String s = label(r, col);
            if (s.length() > out.length()) out = s;
        }
        return out;
    }

    /** 토큰이 몇 행 몇 칸인가 — 없으면 -1. */
    static int indexOf(String token) {
        for (int r = 0; r < TOKENS.length; r++) {
            for (int c = 0; c < TOKENS[r].length; c++) {
                if (TOKENS[r][c].equals(token)) return r * 100 + c;
            }
        }
        return -1;
    }

    /** 배치가 온전한가 — 두 줄 길이가 같고, 토큰·글자가 빠짐없이 겹치지 않는다. */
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
                if (indexOf(t) != r * 100 + c) return false;   // 같은 토큰이 두 번 나온다
            }
        }
        return true;
    }
}
