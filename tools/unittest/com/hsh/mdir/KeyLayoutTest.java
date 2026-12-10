package com.hsh.mdir;

/**
 * KeyLayout 단위 시험 — 2줄 도킹 키보드의 자리 (v1.0.8).
 *
 * 사용자 요청: **1행 첫 칸 = PgUp**, **2행 첫 칸 = PgDn**. 이 시험은 그 자리와
 * 나머지 키가 빠짐없이 한 번씩만 있는지, 두 줄 길이가 같은지(그리기·터치 판정의 전제)를 본다.
 */
public class KeyLayoutTest {

    static int pass = 0, fail = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            pass++;
            System.out.println("  OK   " + name);
        } else {
            fail++;
            System.out.println("  FAIL " + name + "  " + detail);
        }
    }

    public static void main(String[] args) {
        System.out.println("[배치 기본]");
        check("두 줄", KeyLayout.rows() == 2, "" + KeyLayout.rows());
        check("한 줄 9칸", KeyLayout.cols() == 9, "" + KeyLayout.cols());
        check("배치가 온전하다 (중복·빈칸 없음)", KeyLayout.isValid(), "");

        System.out.println("[사용자 요청 — PgUp/PgDn 자리]");
        check("1행 첫 칸 = PgUp", "PGUP".equals(KeyLayout.token(0, 0)), KeyLayout.token(0, 0));
        check("1행 첫 칸 글자 = PgUp", "PgUp".equals(KeyLayout.label(0, 0)), KeyLayout.label(0, 0));
        check("2행 첫 칸 = PgDn", "PGDN".equals(KeyLayout.token(1, 0)), KeyLayout.token(1, 0));
        check("2행 첫 칸 글자 = PgDn", "PgDn".equals(KeyLayout.label(1, 0)), KeyLayout.label(1, 0));
        check("PgUp 은 1행에만", KeyLayout.indexOf("PGUP") == 0, "" + KeyLayout.indexOf("PGUP"));
        check("PgDn 은 2행에만", KeyLayout.indexOf("PGDN") == 100, "" + KeyLayout.indexOf("PGDN"));

        System.out.println("[나머지 키가 그대로 있는가]");
        String[] need = {"TAB", "F2", "F3", "F5", "PARENT", "SPACE", "ENTER", "UP",
                "F6", "F7", "F8", "F9", "ZIP", "LEFT", "DOWN", "RIGHT"};
        boolean all = true;
        StringBuilder missing = new StringBuilder();
        for (String t : need) {
            if (KeyLayout.indexOf(t) < 0) {
                all = false;
                missing.append(t).append(' ');
            }
        }
        check("18개 키 모두 있음", all, missing.toString());
        check("키는 18개", 2 * KeyLayout.cols() == 18, "" + (2 * KeyLayout.cols()));

        System.out.println("[오른쪽 엄지 구역]");
        check("1행 끝 = ▲", "UP".equals(KeyLayout.token(0, 8)), KeyLayout.token(0, 8));
        check("2행 끝 = ▶", "RIGHT".equals(KeyLayout.token(1, 8)), KeyLayout.token(1, 8));
        check("2행 끝 세 칸 = ◀ ▼ ▶", "LEFT".equals(KeyLayout.token(1, 6))
                && "DOWN".equals(KeyLayout.token(1, 7)), KeyLayout.token(1, 6) + KeyLayout.token(1, 7));

        System.out.println("[글자]");
        boolean labels = true;
        for (int r = 0; r < KeyLayout.rows(); r++) {
            for (int c = 0; c < KeyLayout.cols(); c++) {
                String s = KeyLayout.label(r, c);
                if (s == null || s.isEmpty()) labels = false;
            }
        }
        check("모든 칸에 글자", labels, "");
        check("범위 밖은 빈 문자열", "".equals(KeyLayout.token(5, 5))
                && "".equals(KeyLayout.label(-1, 0)), "");

        System.out.println();
        System.out.println("KeyLayout: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
