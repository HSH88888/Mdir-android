package com.hsh.mdir;

/**
 * BoxLayout 단위 시험 — [박스] 키보드(오른손 한손 3×4)의 배치 (v1.0.29).
 *
 * 사용자가 정한 키 순서를 그대로 본다:
 *   [음성] [▲] [상위..] / [◀] [Enter] [▶] / [보기] [▼] [복사] / [이름] [선택] [삭제]
 */
public class BoxLayoutTest {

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
        System.out.println("[칸 — 4줄 × 3칸]");
        check("4줄", BoxLayout.rows() == 4, "" + BoxLayout.rows());
        check("3칸", BoxLayout.cols() == 3, "" + BoxLayout.cols());
        check("배치가 온전하다", BoxLayout.isValid(), "");

        System.out.println("[사용자가 정한 글자]");
        check("1행 = 음성 · ▲ · 상위..", "\uC74C\uC131".equals(BoxLayout.label(0, 0))
                && "\u25B2".equals(BoxLayout.label(0, 1)) && "상위..".equals(BoxLayout.label(0, 2)),
                BoxLayout.label(0, 0) + "/" + BoxLayout.label(0, 1) + "/" + BoxLayout.label(0, 2));
        check("2행 = ◀ · Enter · ▶", "\u25C0".equals(BoxLayout.label(1, 0))
                && "Enter".equals(BoxLayout.label(1, 1)) && "\u25B6".equals(BoxLayout.label(1, 2)),
                BoxLayout.label(1, 0) + "/" + BoxLayout.label(1, 1) + "/" + BoxLayout.label(1, 2));
        check("3행 = 보기 · ▼ · 복사", "보기".equals(BoxLayout.label(2, 0))
                && "\u25BC".equals(BoxLayout.label(2, 1)) && "복사".equals(BoxLayout.label(2, 2)),
                BoxLayout.label(2, 0) + "/" + BoxLayout.label(2, 1) + "/" + BoxLayout.label(2, 2));
        check("4행 = 이름 · 선택 · 삭제", "이름".equals(BoxLayout.label(3, 0))
                && "선택".equals(BoxLayout.label(3, 1)) && "삭제".equals(BoxLayout.label(3, 2)),
                BoxLayout.label(3, 0) + "/" + BoxLayout.label(3, 1) + "/" + BoxLayout.label(3, 2));

        System.out.println("[토큰 — onPadKey 가 아는 이름]");
        check("12개 모두 다른 토큰", BoxLayout.TOKENS.length * BoxLayout.cols() == 12, "");
        for (String t : new String[]{"VOICE", "UP", "PARENT", "LEFT", "ENTER", "RIGHT",
                "F3", "DOWN", "F5", "F2", "SPACE", "F8"}) {
            check("토큰 있음 — " + t, BoxLayout.indexOf(t) >= 0, "" + BoxLayout.indexOf(t));
        }
        check("VOICE 는 1행 1칸", BoxLayout.indexOf("VOICE") == 0, "" + BoxLayout.indexOf("VOICE"));
        check("F8(삭제) 은 4행 3칸 (3*10+2 = 32)", BoxLayout.indexOf("F8") == 32, "" + BoxLayout.indexOf("F8"));
        check("없는 토큰은 -1", BoxLayout.indexOf("NOPE") == -1, "" + BoxLayout.indexOf("NOPE"));
        check("범위 밖은 빈 글자", "".equals(BoxLayout.token(9, 9)) && "".equals(BoxLayout.label(-1, 0)), "");

        System.out.println("[자리 — 판 크기·키 자리·손가락 맞히기]");
        check("판 폭 = 여백2 + 키3 + 간격2", Math.abs(BoxLayout.widthDp()
                - (BoxLayout.PAD_DP * 2f + 3 * BoxLayout.KEY_DP + 2 * BoxLayout.GAP_DP)) < 0.01f,
                "" + BoxLayout.widthDp());
        check("판 높이 = 여백2 + 키4 + 간격3 + 옆면 3", Math.abs(BoxLayout.heightDp()
                - (BoxLayout.PAD_DP * 2f + 4 * BoxLayout.KEY_DP + 3 * BoxLayout.GAP_DP + 3f)) < 0.01f,
                "" + BoxLayout.heightDp());
        check("폰 폭(411dp)보다 좁다 — 한손", BoxLayout.widthDp() < 200f, "" + BoxLayout.widthDp());
        float[] r00 = BoxLayout.keyRect(0, 0);
        check("첫 키는 왼쪽 위 여백 자리", Math.abs(r00[0] - BoxLayout.PAD_DP) < 0.01f
                && Math.abs(r00[1] - BoxLayout.PAD_DP) < 0.01f, r00[0] + "," + r00[1]);
        float[] r11 = BoxLayout.keyRect(1, 1);
        check("키 크기는 KEY_DP", Math.abs(r11[2] - BoxLayout.KEY_DP) < 0.01f, "" + r11[2]);
        check("키 높이 42dp — 손가락 크기", BoxLayout.KEY_DP >= 40f, "" + BoxLayout.KEY_DP);

        int hit = BoxLayout.hit(BoxLayout.PAD_DP + 1f, BoxLayout.PAD_DP + 1f);
        check("첫 키를 짚으면 0", hit == 0, "" + hit);
        hit = BoxLayout.hit(BoxLayout.PAD_DP + 2 * (BoxLayout.KEY_DP + BoxLayout.GAP_DP) + 1f,
                BoxLayout.PAD_DP + 3 * (BoxLayout.KEY_DP + BoxLayout.GAP_DP) + 1f);
        check("오른쪽 아래는 마지막 칸(32)", hit == 32, "" + hit);
        check("빈 자리(간격)는 -1", BoxLayout.hit(0f, 0f) == -1, "" + BoxLayout.hit(0f, 0f));
        check("판 밖은 -1", BoxLayout.hit(999f, 999f) == -1, "" + BoxLayout.hit(999f, 999f));

        System.out.println();
        System.out.println("BoxLayout: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
