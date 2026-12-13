package com.hsh.mdir;

/**
 * KeyLayout 단위 시험 — 2줄 도킹 키보드의 자리 (v1.0.9 · v1.0.18).
 *
 * 사용자 확정 배치 (v1.0.18 — 1행 2칸이 [F1 도움말] → [음성 명령]):
 *   1줄 [PgUp] [음성 명령] [F2 이름] [F3 보기] [F5 복사] [Space] [Tab] [▲] [ZIP]
 *   2줄 [PgDn] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [Enter] [◀] [▼] [▶]
 *
 * 이 시험은 그 자리와, [음성 명령] 이 들어오면서 빠진 F1·[..] 이 없는지, 나머지 키가 빠짐없이
 * 한 번씩만 있는지, 두 줄 길이가 같은지(그리기·터치 판정의 전제)를 본다.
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

        System.out.println("[1행 — PgUp · 음성 명령]");
        check("1행 첫 칸 = PgUp", "PGUP".equals(KeyLayout.token(0, 0)), KeyLayout.token(0, 0));
        check("1행 첫 칸 글자 = PgUp", "PgUp".equals(KeyLayout.label(0, 0)), KeyLayout.label(0, 0));
        check("1행 2칸 토큰 = VOICE", "VOICE".equals(KeyLayout.token(0, 1)), KeyLayout.token(0, 1));
        check("1행 2칸 글자 = 음성 명령", "음성 명령".equals(KeyLayout.label(0, 1)), KeyLayout.label(0, 1));
        check("2행 첫 칸 = PgDn", "PGDN".equals(KeyLayout.token(1, 0)), KeyLayout.token(1, 0));
        check("2행 첫 칸 글자 = PgDn", "PgDn".equals(KeyLayout.label(1, 0)), KeyLayout.label(1, 0));
        check("PgUp 은 1행에만", KeyLayout.indexOf("PGUP") == 0, "" + KeyLayout.indexOf("PGUP"));
        check("PgDn 은 2행에만", KeyLayout.indexOf("PGDN") == 100, "" + KeyLayout.indexOf("PGDN"));
        check("VOICE 는 1행 2칸", KeyLayout.indexOf("VOICE") == 1, "" + KeyLayout.indexOf("VOICE"));

        System.out.println("[1행 나머지 — 사용자 확정 순서]");
        String[] row0 = {"PGUP", "VOICE", "F2", "F3", "F5", "SPACE", "TAB", "UP", "ZIP"};
        for (int c = 0; c < row0.length; c++) {
            check("1행 " + (c + 1) + "칸 = " + row0[c],
                    row0[c].equals(KeyLayout.token(0, c)), String.valueOf(KeyLayout.token(0, c)));
        }

        System.out.println("[2행 나머지 — 사용자 확정 순서]");
        String[] row1 = {"PGDN", "F6", "F7", "F8", "F9", "ENTER", "LEFT", "DOWN", "RIGHT"};
        for (int c = 0; c < row1.length; c++) {
            check("2행 " + (c + 1) + "칸 = " + row1[c],
                    row1[c].equals(KeyLayout.token(1, c)), String.valueOf(KeyLayout.token(1, c)));
        }

        System.out.println("[F1 을 뺐다 (도킹 키보드에는 없음)]");
        check("F1 토큰은 없다 (노트북 6행 키보드에만)", KeyLayout.indexOf("F1") < 0, "" + KeyLayout.indexOf("F1"));
        check("[..] (PARENT) 키는 없다", KeyLayout.indexOf("PARENT") < 0, "" + KeyLayout.indexOf("PARENT"));
        check("'..' 글자는 없다", !hasLabel(".."), "");
        check("키는 18개", 2 * KeyLayout.cols() == 18, "" + (2 * KeyLayout.cols()));

        System.out.println("[오른쪽 엄지 구역]");
        check("1행 끝 = ZIP", "ZIP".equals(KeyLayout.token(0, 8)), KeyLayout.token(0, 8));
        check("2행 끝 = ▶", "RIGHT".equals(KeyLayout.token(1, 8)), KeyLayout.token(1, 8));
        check("2행 끝 세 칸 = ◀ ▼ ▶", "LEFT".equals(KeyLayout.token(1, 6))
                && "DOWN".equals(KeyLayout.token(1, 7)), KeyLayout.token(1, 6) + KeyLayout.token(1, 7));
        check("1행 ▲ 는 8번째 칸", "UP".equals(KeyLayout.token(0, 7)), KeyLayout.token(0, 7));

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

    static boolean hasLabel(String want) {
        for (int r = 0; r < KeyLayout.rows(); r++) {
            for (int c = 0; c < KeyLayout.cols(); c++) {
                if (want.equals(KeyLayout.label(r, c))) return true;
            }
        }
        return false;
    }
}
