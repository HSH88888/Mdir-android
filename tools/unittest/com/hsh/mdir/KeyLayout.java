package com.hsh.mdir;

/**
 * 2줄 도킹 베이지 키보드의 키 배치 (v1.0.8) — 화면을 그리는 `KeyDock` 과 단위 시험이 함께 쓴다.
 *
 *   1줄: [PgUp] [Tab] [F2 이름] [F3 보기] [F5 복사] [..] [Space] [Enter] [▲]
 *   2줄: [PgDn] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [ZIP] [◀] [▼] [▶]
 *
 * v1.0.8 에서 사용자 요청대로 **PgUp 을 1행 첫 칸**, **PgDn 을 2행 첫 칸**으로 옮겼다
 * (도스·PC 키보드처럼 PgUp 이 위 왼쪽, PgDn 이 그 아래). Enter 는 1행 Space 옆으로 올렸고,
 * 나머지 순서는 그대로다. 좁은(접은) 화면에서는 부모 HorizontalScrollView 가 가로로 밀어 주며,
 * 처음에는 오른쪽 끝(엄지 구역)에서 시작한다 — 왼쪽으로 밀면 첫 칸의 PgUp·PgDn 이 나온다.
 */
class KeyLayout {

    /** 키가 보내는 토큰 — `MainActivity.onPadKey` 가 받는다. */
    static final String[][] TOKENS = {
            {"PGUP", "TAB", "F2", "F3", "F5", "PARENT", "SPACE", "ENTER", "UP"},
            {"PGDN", "F6", "F7", "F8", "F9", "ZIP", "LEFT", "DOWN", "RIGHT"},
    };

    /** 키캡에 그리는 글자. */
    static final String[][] LABELS = {
            {"PgUp", "Tab", "F2 이름", "F3 보기", "F5 복사", "..", "Space", "Enter", "\u25B2"},
            {"PgDn", "F6 이동", "F7 새폴더", "F8 삭제", "F9 찾기", "ZIP", "\u25C0", "\u25BC", "\u25B6"},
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
