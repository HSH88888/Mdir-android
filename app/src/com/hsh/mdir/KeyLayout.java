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
 * 좁은(접은) 화면에서는 부모 HorizontalScrollView 가 가로로 밀어 주며,
 * 처음에는 오른쪽 끝(엄지 구역)에서 시작한다 — 왼쪽으로 밀면 첫 칸의 PgUp·F1·F2 가 나온다.
 */
class KeyLayout {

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
