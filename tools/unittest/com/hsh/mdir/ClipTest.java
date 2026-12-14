package com.hsh.mdir;

/**
 * Clip 단위 시험 — 복사·잘라내기 클립보드와 붙여넣기 규칙 (v1.0.29).
 *
 * 사용자 요청: "복사하거나 잘라내기 해서 다른 폴더로 가서 붙여넣기를 하고 싶다 (1칸 모드에서도)".
 * 이 시험은 그 약속을 본다 — 담기·개수·잘라내기 표시·자기 안에 붙여넣기 막기.
 */
public class ClipTest {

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
        System.out.println("[담기 — 복사 / 잘라내기]");
        Clip c = new Clip();
        check("처음엔 비어 있다", c.isEmpty() && c.size() == 0 && c.kind() == Clip.NONE, "" + c.kind());
        check("빈 클립보드 단추 글자는 `붙여넣기`", "붙여넣기".equals(c.buttonLabel()), c.buttonLabel());

        java.util.ArrayList<String> two = new java.util.ArrayList<>();
        two.add("/storage/emulated/0/Download/a.txt");
        two.add("/storage/emulated/0/Download/b.txt");
        c.set(two, false);
        check("복사 2개 — 개수", c.size() == 2, "" + c.size());
        check("복사 2개 — 잘라내기 아님", !c.isCut() && c.kind() == Clip.COPY, "" + c.kind());
        check("단추 글자 `붙여넣기 (2개)`", "붙여넣기 (2개)".equals(c.buttonLabel()), c.buttonLabel());
        check("경로가 담긴 차례 그대로", c.paths()[0].endsWith("a.txt") && c.paths()[1].endsWith("b.txt"),
                java.util.Arrays.toString(c.paths()));

        c.set(two, true);
        check("잘라내기 — 표시", c.isCut() && c.kind() == Clip.CUT, "" + c.kind());
        check("잘라내기 단추 글자에 `이동`", c.buttonLabel().contains("이동"), c.buttonLabel());
        check("메뉴 글자도 같다", c.menuLabel().equals(c.buttonLabel()), c.menuLabel());

        System.out.println("[비우기·빈 목록]");
        c.clear();
        check("비우면 빈 클립보드", c.isEmpty() && c.kind() == Clip.NONE, "" + c.kind());
        c.set(new java.util.ArrayList<String>(), true);
        check("빈 목록을 담으면 비어 있다", c.isEmpty() && c.kind() == Clip.NONE, "" + c.kind());
        java.util.ArrayList<String> dup = new java.util.ArrayList<>();
        dup.add("/a/x");
        dup.add("/a/x");
        dup.add("");
        dup.add(null);
        c.set(dup, false);
        check("중복·빈 경로는 하나만", c.size() == 1, "" + c.size());

        System.out.println("[붙여넣기 규칙 — 자기 자신·자기 안은 막는다]");
        check("다른 폴더는 된다", Clip.allowed("/sdcard/A/f.txt", "/sdcard/B"), "");
        check("같은 폴더(자기 자신)는 안 된다", !Clip.allowed("/sdcard/A", "/sdcard/A"), "");
        check("자기 안의 폴더는 안 된다", !Clip.allowed("/sdcard/A", "/sdcard/A/sub"), "");
        check("이름이 비슷한 다른 폴더는 된다", Clip.allowed("/sdcard/A", "/sdcard/AB"), "");
        check("끝의 / 는 같은 폴더로 본다", !Clip.allowed("/sdcard/A/", "/sdcard/A"), "");
        check("null 은 안 된다", !Clip.allowed(null, "/sdcard/A") && !Clip.allowed("/sdcard/A", null), "");

        Clip c2 = new Clip();
        java.util.ArrayList<String> mix = new java.util.ArrayList<>();
        mix.add("/sdcard/A");
        mix.add("/sdcard/B/f.txt");
        c2.set(mix, false);
        check("한꺼번에 — 다 넣을 수 있으면 true", c2.allAllowed("/sdcard/C"), "");
        check("한꺼번에 — 하나라도 안 되면 false", !c2.allAllowed("/sdcard/A"), "");
        check("빈 클립보드는 붙여넣기 안 된다", !new Clip().allAllowed("/sdcard/C"), "");

        System.out.println("[안내 문구]");
        check("복사 안내", Clip.keptMessage(true, 3).contains("복사")
                && Clip.keptMessage(true, 3).contains("3개"), Clip.keptMessage(true, 3));
        check("잘라내기 안내", Clip.keptMessage(false, 3).contains("잘라내기"), Clip.keptMessage(false, 3));
        check("F5 창 단추 — 복사", Clip.keepLabel(true, 4).contains("복사")
                && Clip.keepLabel(true, 4).contains("4개"), Clip.keepLabel(true, 4));
        check("F5 창 단추 — 잘라내기", Clip.keepLabel(false, 4).contains("잘라내기"),
                Clip.keepLabel(false, 4));
        check("0개는 그냥 `붙여넣기`", "붙여넣기".equals(Clip.pasteLabel(0, false)), Clip.pasteLabel(0, false));

        System.out.println("[이름 뽑기]");
        check("이름", "f.txt".equals(Clip.nameOf("/sdcard/A/f.txt")), Clip.nameOf("/sdcard/A/f.txt"));
        check("끝 / 도 이름", "A".equals(Clip.nameOf("/sdcard/A/")), Clip.nameOf("/sdcard/A/"));
        c.set(two, false);
        check("이름 목록", c.names(6).contains("a.txt") && c.names(6).contains("b.txt"), c.names(6));
        check("많으면 ...", c.names(1).endsWith("..."), c.names(1));

        System.out.println();
        System.out.println("Clip: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
