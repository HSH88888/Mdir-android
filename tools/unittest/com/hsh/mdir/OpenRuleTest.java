package com.hsh.mdir;

import java.util.ArrayList;
import java.util.List;

/**
 * OpenRule 단위 시험 — v1.0.5 의 '앱으로 열기 / APK 설치' 라우팅과 content:// URI 변환.
 *
 * 안드로이드 없이 JVM 에서 그대로 돈다(Intent 자체는 시험할 수 없으므로, 그 Intent 를 만드는
 * 재료인 kind·MIME·URI·위치 검사를 여기서 다 검사한다).
 */
public class OpenRuleTest {

    private static int passed = 0;
    private static final List<String> failed = new ArrayList<String>();

    private static void check(String name, boolean ok, String got) {
        if (ok) {
            passed++;
        } else {
            failed.add(name + "  (got: " + got + ")");
        }
    }

    private static void eq(String name, String want, String got) {
        check(name, want == null ? got == null : want.equals(got), got);
    }

    private static void eq(String name, int want, int got) {
        check(name, want == got, String.valueOf(got));
    }

    public static void main(String[] args) {
        kinds();
        extensions();
        mimes();
        uriRoundTrip();
        uriRejects();
        allowedRoots();
        System.out.println("── OpenRule  " + passed + " 통과, " + failed.size() + " 실패");
        for (String f : failed) System.out.println("   ✗ " + f);
        if (!failed.isEmpty()) System.exit(1);
    }

    // ── 1. 누르면 무엇을 할지

    private static void kinds() {
        eq("apk → 설치기", OpenRule.OPEN_INSTALL, OpenRule.kindOf("/storage/emulated/0/Download/MDIR_v1.0.5.apk"));
        eq("APK 대문자 → 설치기", OpenRule.OPEN_INSTALL, OpenRule.kindOf("/sdcard/APP.APK"));
        eq("zip → 내장 ZIP 창", OpenRule.OPEN_ZIP, OpenRule.kindOf("/storage/emulated/0/사진_모음.zip"));
        eq("ZIP 대문자 → 내장 ZIP 창", OpenRule.OPEN_ZIP, OpenRule.kindOf("/storage/emulated/0/A.ZIP"));
        eq("pdf → 다른 앱", OpenRule.OPEN_APP, OpenRule.kindOf("/storage/emulated/0/계약서.pdf"));
        eq("hwp → 다른 앱", OpenRule.OPEN_APP, OpenRule.kindOf("/storage/emulated/0/회칙.hwp"));
        eq("jpg → 다른 앱", OpenRule.OPEN_APP, OpenRule.kindOf("/storage/emulated/0/DCIM/a.jpg"));
        eq("확장자 없음 → 다른 앱", OpenRule.OPEN_APP, OpenRule.kindOf("/storage/emulated/0/README"));
        eq("이름 속 점(.hidden) → 확장자 없음", OpenRule.OPEN_APP, OpenRule.kindOf("/storage/emulated/0/.bashrc"));
        eq("폴더 이름의 점은 확장자가 아니다", OpenRule.OPEN_APP,
                OpenRule.kindOf("/storage/emulated/0/a.apk/b.txt"));
        eq("xapk 는 설치기가 아니라 앱으로", OpenRule.OPEN_APP,
                OpenRule.kindOf("/storage/emulated/0/Download/app.xapk"));
    }

    // ── 2. 확장자

    private static void extensions() {
        eq("ext 소문자", "pdf", OpenRule.ext("/a/b/C.PDF"));
        eq("ext 없음", "", OpenRule.ext("/a/b/c"));
        eq("ext 점으로 끝", "", OpenRule.ext("/a/b/c."));
        eq("ext 숨김 파일", "", OpenRule.ext("/a/b/.gitignore"));
        eq("ext null", "", OpenRule.ext(null));
        eq("ext 경로 속 점", "", OpenRule.ext("/a.b/c"));
        eq("ext 여러 점", "gz", OpenRule.ext("/a/b/backup.tar.GZ"));
    }

    // ── 3. MIME

    private static void mimes() {
        eq("pdf", "application/pdf", OpenRule.mimeOf("/a/x.pdf"));
        eq("hwp", "application/x-hwp", OpenRule.mimeOf("/a/x.hwp"));
        eq("hwpx", "application/hwp+zip", OpenRule.mimeOf("/a/x.hwpx"));
        eq("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                OpenRule.mimeOf("/a/x.docx"));
        eq("txt", "text/plain", OpenRule.mimeOf("/a/메모.txt"));
        eq("json", "application/json", OpenRule.mimeOf("/a/x.json"));
        eq("jpg", "image/jpeg", OpenRule.mimeOf("/a/x.jpg"));
        eq("jpeg", "image/jpeg", OpenRule.mimeOf("/a/x.JPEG"));
        eq("png", "image/png", OpenRule.mimeOf("/a/x.png"));
        eq("heic", "image/heic", OpenRule.mimeOf("/a/x.heic"));
        eq("mp4", "video/mp4", OpenRule.mimeOf("/a/x.mp4"));
        eq("mkv", "video/x-matroska", OpenRule.mimeOf("/a/x.mkv"));
        eq("mp3", "audio/mpeg", OpenRule.mimeOf("/a/x.mp3"));
        eq("m4a", "audio/mp4", OpenRule.mimeOf("/a/통화녹음.m4a"));
        eq("apk", OpenRule.MIME_APK, OpenRule.mimeOf("/a/x.apk"));
        eq("zip", "application/zip", OpenRule.mimeOf("/a/x.zip"));
        eq("모르는 확장자", OpenRule.MIME_OCTET, OpenRule.mimeOf("/a/x.qqq"));
        eq("확장자 없음", OpenRule.MIME_OCTET, OpenRule.mimeOf("/a/README"));
    }

    // ── 4. content:// 경로 왕복

    private static void uriRoundTrip() {
        String[] paths = {
                "/storage/emulated/0/Download/계약서.pdf",
                "/storage/emulated/0/Download/a b.txt",
                "/storage/emulated/0/Download/100%_완료.docx",
                "/storage/emulated/0/Download/a#b?c&d+e.hwp",
                "/storage/emulated/0/Download/사진 (1).jpg",
                "/storage/emulated/0/Download/1000원.hwpx",
                "/storage/emulated/0/Download/+.txt",
                "/storage/emulated/0/Download/a'b\"c.txt",
                "/storage/emulated/0/MDIR_v1.0.5.apk",
                "/storage/1234-ABCD/backup/카톡 백업.tar",
                "/data/data/com.hsh.mdir/files/tmp.pdf",
        };
        for (String p : paths) {
            String uriPath = OpenRule.uriPathOf(p);
            eq("URI 왕복 " + p, p, OpenRule.pathOfUri(uriPath));
            check("URI 는 /p/ 로 시작 " + p, uriPath.startsWith("/p/"), uriPath);
            String lastEnc = uriPath.substring(uriPath.lastIndexOf('/') + 1);
            String name = p.substring(p.lastIndexOf('/') + 1);
            eq("URI 마지막 조각 = 파일 이름 " + name, OpenRule.enc(name), lastEnc);
            check("URI 에 공백·한글이 그대로 남지 않는다 " + p,
                    uriPath.indexOf(' ') < 0 && uriPath.indexOf("계") < 0, uriPath);
        }
        eq("루트 경로", "/", OpenRule.pathOfUri(OpenRule.uriPathOf("/")));
        eq("uriPathOf(null) 은 /p", "/p", OpenRule.uriPathOf(null));
        eq("빈 경로는 루트처럼", "/p", OpenRule.uriPathOf(""));
        // 완성된 content:// 문자열 — MdirProvider 가 받는 모양 그대로
        String full = "content://" + OpenRule.AUTHORITY + OpenRule.uriPathOf("/storage/emulated/0/a b.pdf");
        eq("content:// 완성", "content://com.hsh.mdir.files/p/storage/emulated/0/a%20b.pdf", full);
    }

    // ── 5. 우리 URI 가 아니거나 위험한 URI

    private static void uriRejects() {
        eq("다른 authority 경로", null, OpenRule.pathOfUri("/q/storage/emulated/0/x"));
        eq("빈 문자열", null, OpenRule.pathOfUri(""));
        eq("p 만", "/", OpenRule.pathOfUri("/p"));
        eq(".. 조각", null, OpenRule.pathOfUri("/p/storage/../data/x"));
        eq("빈 조각", null, OpenRule.pathOfUri("/p/storage//x"));
        eq("인코딩된 ..", null, OpenRule.pathOfUri("/p/storage/%2E%2E/data"));
        eq("인코딩된 /", null, OpenRule.pathOfUri("/p/storage/a%2Fb"));
        eq("잘린 퍼센트", null, OpenRule.pathOfUri("/p/storage/a%2"));
        eq("이상한 퍼센트", null, OpenRule.pathOfUri("/p/storage/a%ZZ"));
        eq("null", null, OpenRule.pathOfUri(null));
        eq("인코딩 안 된 한글도 받아 준다", "/storage/emulated/0/한글.pdf",
                OpenRule.pathOfUri("/p/storage/emulated/0/한글.pdf"));
    }

    // ── 6. 다른 앱에 넘겨도 되는 위치

    private static void allowedRoots() {
        check("내장 저장소", OpenRule.underAllowedRoot("/storage/emulated/0/Download/a.pdf"), "no");
        check("SD 카드", OpenRule.underAllowedRoot("/storage/1234-ABCD/DCIM/a.jpg"), "no");
        check("미디어 raw", OpenRule.underAllowedRoot("/mnt/media_rw/1234-ABCD/a.jpg"), "no");
        check("앱 개인 폴더", OpenRule.underAllowedRoot("/data/data/com.hsh.mdir/files/a.pdf"), "no");
        check("상위로 빠져나가기", !OpenRule.underAllowedRoot("/storage/emulated/0/../data/data/x"), "yes");
        check("빈 조각", !OpenRule.underAllowedRoot("/storage//emulated/0/a"), "yes");
        check("상대 경로", !OpenRule.underAllowedRoot("storage/emulated/0/a"), "yes");
        check("루트", !OpenRule.underAllowedRoot("/"), "yes");
        check("남의 앱 폴더", !OpenRule.underAllowedRoot("/data/data/com.other/files/a"), "yes");
        check("시스템 경로", !OpenRule.underAllowedRoot("/system/build.prop"), "yes");
        check("null", !OpenRule.underAllowedRoot(null), "yes");
        check("빈 문자열", !OpenRule.underAllowedRoot(""), "yes");
        check("끝 슬래시", !OpenRule.underAllowedRoot("/storage/emulated/0/a/"), "yes");
        check("점 조각", !OpenRule.underAllowedRoot("/storage/emulated/0/./a"), "yes");
    }
}
