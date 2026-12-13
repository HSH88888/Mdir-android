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

        System.out.println("[간단 보기 다단 열 — moveColumn]");
        p = new Panel("/base");
        for (int i = 0; i < 25; i++) p.rows.add(row("f" + i, false, false));
        p.cursor = 2;
        p.moveColumn(1, 10);
        check("오른쪽 열로", p.cursor == 12, "cursor=" + p.cursor);
        p.moveColumn(1, 10);
        check("마지막 열", p.cursor == 22, "cursor=" + p.cursor);
        p.moveColumn(1, 10);
        check("끝 열에서 더 가면 그대로", p.cursor == 22, "cursor=" + p.cursor);
        p.moveColumn(-1, 10);
        check("왼쪽 열로", p.cursor == 12, "cursor=" + p.cursor);
        p.moveColumn(-1, 10);
        check("첫 열", p.cursor == 2, "cursor=" + p.cursor);
        p.moveColumn(-1, 10);
        check("첫 열보다 왼쪽은 없음", p.cursor == 2, "cursor=" + p.cursor);
        p.cursor = 24;
        p.moveColumn(1, 10);
        check("부분 열은 마지막 항목으로", p.cursor == 24, "cursor=" + p.cursor);
        p.rows.clear();
        p.cursor = 0;
        p.moveColumn(1, 10);
        check("빈 목록은 그대로", p.cursor == 0, "cursor=" + p.cursor);

        System.out.println("[간단 보기 다단 열 — clampGrid]");
        p = new Panel("/base");
        for (int i = 0; i < 25; i++) p.rows.add(row("f" + i, false, false));
        p.cursor = 0;
        p.top = 0;
        p.clampGrid(10, 2);
        check("첫 열부터", p.top == 0, "top=" + p.top);
        p.cursor = 12;
        p.clampGrid(10, 2);
        check("커서가 두 번째 열이면 첫 열 유지", p.top == 0, "top=" + p.top);
        p.cursor = 22;
        p.clampGrid(10, 2);
        check("세 번째 열로 가면 한 열 밀기", p.top == 10, "top=" + p.top);
        p.cursor = 0;
        p.clampGrid(10, 2);
        check("위로 돌아오면 원위치", p.top == 0, "top=" + p.top);
        p.cursor = 3;
        p.top = 20;
        p.clampGrid(10, 2);
        check("top 은 항상 줄 수의 배수", p.top % 10 == 0, "top=" + p.top);
        p.cursor = 0;
        p.rows.clear();
        p.top = 5;
        p.clampGrid(10, 2);
        check("빈 목록은 top 0", p.top == 0, "top=" + p.top);

        System.out.println("[스캔 목록 — 최근 파일·미디어 (v1.0.12)]");
        Panel sp = new Panel("/storage/emulated/0");
        check("처음엔 폴더 목록", !sp.scanMode(), "");
        check("스캔 이름 없음", "".equals(sp.scanLabel()), sp.scanLabel());
        sp.recentMode = true;
        check("최근 파일이면 스캔", sp.scanMode(), "");
        check("최근 파일 이름", "[최근 파일]".equals(sp.scanLabel()), sp.scanLabel());
        check("닫으면 참", sp.closeScan(), "");
        check("닫은 뒤 스캔 아님", !sp.scanMode() && !sp.recentMode, "");
        check("닫을 게 없으면 false", !sp.closeScan(), "");
        sp.mediaKind = MediaScan.PHOTO;
        check("사진파일이면 스캔", sp.scanMode(), "");
        check("사진파일 이름", MediaScan.title(MediaScan.PHOTO, false).equals(sp.scanLabel()), sp.scanLabel());
        sp.mediaFolders = true;
        check("사진폴더 이름", MediaScan.title(MediaScan.PHOTO, true).equals(sp.scanLabel()), sp.scanLabel());
        sp.mediaKind = MediaScan.AUDIO;
        check("음악으로 바뀌면 이름도 바뀐다", MediaScan.title(MediaScan.AUDIO, true).equals(sp.scanLabel()),
                sp.scanLabel());
        sp.mediaKind = MediaScan.NONE;
        sp.mediaFolders = false;
        check("미디어 아님이면 스캔 아님", !sp.scanMode(), "");
        sp.recentMode = true;
        sp.mediaKind = MediaScan.VIDEO;
        check("둘 다 켜지면 스캔", sp.scanMode(), "");
        sp.closeScan();
        check("닫으면 둘 다 꺼진다", !sp.recentMode && sp.mediaKind == MediaScan.NONE && !sp.mediaFolders, "");

        System.out.println();
        System.out.println("결과: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }
}
