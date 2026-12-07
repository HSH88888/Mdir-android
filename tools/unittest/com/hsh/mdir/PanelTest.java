package com.hsh.mdir;

/** Panel 모델 단위 시험 — Android 의존이 없어 JVM 에서 그대로 돌린다. */

public class PanelTest {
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

    static Panel.Row row(String name, boolean dir, boolean parent) {
        Panel.Row r = new Panel.Row();
        r.name = name;
        r.isDir = dir;
        r.parent = parent;
        r.fullPath = parent ? null : Panel.join("/base", name);
        return r;
    }

    public static void main(String[] args) {
        System.out.println("[parentPath]");
        Panel p = new Panel("/storage/emulated/0");
        check("상위", "/storage/emulated".equals(p.parentPath()), p.parentPath());
        p = new Panel("/storage");
        check("한 단계", "/".equals(p.parentPath()), p.parentPath());
        p = new Panel("/");
        check("루트는 자기 자신", "/".equals(p.parentPath()), p.parentPath());
        p = new Panel("/storage/emulated/0/");
        check("끝 슬래시 무시", "/storage/emulated/0".equals(p.path), p.path);

        System.out.println("[join]");
        check("루트 결합", "/x".equals(Panel.join("/", "x")), Panel.join("/", "x"));
        check("보통 결합", "/a/b".equals(Panel.join("/a", "b")), Panel.join("/a", "b"));

        System.out.println("[targets]");
        p = new Panel("/base");
        p.rows.add(row("..", true, true));
        p.rows.add(row("폴더", true, false));
        p.rows.add(row("파일.txt", false, false));
        p.cursor = 0;
        check("커서가 .. 이면 대상 없음", p.targets().isEmpty(), p.targets().toString());
        p.cursor = 2;
        check("커서 항목 하나", p.targets().size() == 1
                && p.targets().get(0).endsWith("파일.txt"), p.targets().toString());
        p.toggleMark();
        check("선택하면 표시", p.marks.contains("/base/파일.txt"), p.marks.toString());
        p.toggleMark();
        check("다시 누르면 해제", p.marks.isEmpty(), p.marks.toString());
        p.cursor = 1;
        p.toggleMark();
        p.cursor = 2;
        p.toggleMark();
        check("여러 개 선택", p.targets().size() == 2, p.targets().toString());
        p.cursor = 0;
        check(".. 은 선택 불가", p.marks.size() == 2, p.marks.toString());

        System.out.println("[page]");
        p = new Panel("/base");
        for (int i = 0; i < 30; i++) p.rows.add(row("f" + i, false, false));
        p.cursor = 0;
        p.top = 0;
        p.page(1, 10);
        check("다음 페이지", p.cursor == 9, "cursor=" + p.cursor);
        check("화면 이동", p.top == 0, "top=" + p.top);
        p.page(1, 10);
        check("두 번째 페이지", p.cursor == 18, "cursor=" + p.cursor);
        p.page(1, 10);
        p.page(1, 10);
        check("끝에서 멈춤", p.cursor == 29, "cursor=" + p.cursor);
        p.page(-1, 10);
        check("위로", p.cursor == 20, "cursor=" + p.cursor);
        p.cursor = 0;
        p.page(-1, 10);
        check("처음에서 멈춤", p.cursor == 0, "cursor=" + p.cursor);

        System.out.println("[display]");
        check("폴더는 역슬래시", "폴더\\".equals(row("폴더", true, false).display()),
                row("폴더", true, false).display());
        check("파일은 이름만", "a.txt".equals(row("a.txt", false, false).display()),
                row("a.txt", false, false).display());
        check(".. 은 그대로", "..".equals(row("..", true, true).display()),
                row("..", true, true).display());

        System.out.println("[count]");
        p = new Panel("/base");
        p.rows.add(row("..", true, true));
        p.rows.add(row("d1", true, false));
        p.rows.add(row("d2", true, false));
        p.rows.add(row("f1", false, false));
        check("폴더 수(.. 제외)", p.dirCount() == 2, String.valueOf(p.dirCount()));
        check("파일 수", p.fileCount() == 1, String.valueOf(p.fileCount()));

        System.out.println();
        System.out.println("결과: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }
}
