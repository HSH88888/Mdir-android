package com.hsh.mdir;

/**
 * MediaRule 단위 시험 — 사진·동영상 구분과 같은 폴더 동영상 목록 (v1.0.9).
 *
 * 사진을 열면 [MDIR 사진 뷰어] ↔ [다른 앱으로 열기], 동영상을 열면
 * [MDIR 동영상 플레이어] ↔ [다른 앱으로 열기] 를 고르게 하는 판단과,
 * 플레이어의 이전/다음이 같은 폴더 목록 순서를 따르는지를 검사한다.
 */
public class MediaRuleTest {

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
        System.out.println("[동영상 확장자]");
        String[] vid = {"mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v"};
        for (String e : vid) {
            check(e, MediaRule.isVideo("a." + e), "");
        }
        check("대문자 MP4", MediaRule.isVideo("영상_0001.MP4"), "");
        check("경로에서 이름", MediaRule.isVideo("/storage/emulated/0/Movies/b.mkv"), "");
        check("mp3 는 동영상 아님", !MediaRule.isVideo("노래.mp3"), "");
        check("txt 는 아님", !MediaRule.isVideo("보고서.txt"), "");
        check("확장자 없음", !MediaRule.isVideo("README"), "");
        check("점으로 시작하는 숨김", !MediaRule.isVideo(".mp4"), "");
        check("null", !MediaRule.isVideo(null), "");

        System.out.println("[사진 확장자 — 사진 뷰어로]");
        String[] img = {"jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"};
        for (String e : img) {
            check(e, MediaRule.isImage("a." + e), "");
        }
        check("svg 는 사진 아님(다른 앱)", !MediaRule.isImage("icon.svg"), "");
        check("사진도 동영상도 아닌 것", !MediaRule.isMedia("보고서.pdf"), "");
        check("동영상은 미디어", MediaRule.isMedia("a.mp4"), "");

        System.out.println("[확장자 뽑기]");
        check("ext mp4", "mp4".equals(MediaRule.extOf("/a/b/C.MP4")), MediaRule.extOf("/a/b/C.MP4"));
        check("ext 없음", "".equals(MediaRule.extOf("/a/b/c")), MediaRule.extOf("/a/b/c"));
        check("숨김 이름", "".equals(MediaRule.extOf(".mp4")), MediaRule.extOf(".mp4"));
        check("이름 뽑기", "b.mp4".equals(MediaRule.nameOf("/a/b.mp4")), MediaRule.nameOf("/a/b.mp4"));

        System.out.println("[같은 폴더 동영상 목록 — 순서 그대로, 폴더 제외]");
        String[] paths = {
                "/d/..", "/d/영상", "/d/a.mp4", "/d/메모.txt", "/d/b.MKV",
                "/d/사진.jpg", "/d/c.webm", "/d/d.mp3",
        };
        boolean[] dirs = {true, true, false, false, false, false, false, false};
        String[] vids = MediaRule.videos(paths, dirs);
        check("동영상 3개", vids.length == 3, "" + vids.length);
        check("순서 유지", vids.length == 3
                && "/d/a.mp4".equals(vids[0]) && "/d/b.MKV".equals(vids[1])
                && "/d/c.webm".equals(vids[2]), java.util.Arrays.toString(vids));
        check("dirs 가 짧아도 견딤 (남은 항목은 파일로 본다)",
                MediaRule.videos(new String[]{"/d/a.mp4", "/d/b.mp4"},
                        new boolean[]{false}).length == 2, "");
        check("빈 목록", MediaRule.videos(new String[0], new boolean[0]).length == 0, "");
        check("null", MediaRule.videos(null, null).length == 0, "");

        System.out.println("[지금 파일의 자리]");
        check("경로로 찾기", MediaRule.indexOf(vids, "/d/b.MKV") == 1,
                "" + MediaRule.indexOf(vids, "/d/b.MKV"));
        check("이름으로 찾기 (대소문자 무시)", MediaRule.indexOf(vids, "b.mkv") == 1,
                "" + MediaRule.indexOf(vids, "b.mkv"));
        check("없는 파일", MediaRule.indexOf(vids, "/d/z.mp4") == -1,
                "" + MediaRule.indexOf(vids, "/d/z.mp4"));

        System.out.println("[이전·다음]");
        check("다음", PlayerState.step(0, 3, 1) == 1, "");
        check("마지막에서 다음 없음", PlayerState.step(2, 3, 1) == -1, "");
        check("이전", PlayerState.step(2, 3, -1) == 1, "");
        check("처음에서 이전 없음", PlayerState.step(0, 3, -1) == -1, "");
        check("한 개뿐", PlayerState.step(0, 1, 1) == -1 && PlayerState.step(0, 1, -1) == -1, "");
        check("위치 글자", "2 / 3".equals(PlayerState.count(1, 3)), PlayerState.count(1, 3));

        System.out.println();
        System.out.println("MediaRule: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
