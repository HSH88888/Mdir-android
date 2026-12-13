package com.hsh.mdir;

/**
 * MediaScan 단위 시험 (v1.0.12) — 사진·음악·영상 확장자와 타일 그림 종류.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 사진 = jpg jpeg png webp gif bmp heic heif, 음악 = mp3 flac m4a aac ogg wav opus wma,
 *     영상 = mp4 mkv webm mov avi 3gp m4v (Rust `mdir-core::media` 와 같은 목록).
 *   · 종류 값은 Rust `MediaKind`·Java `MdirCore.KIND_*` 와 같다 (0·1·2).
 *   · 타일 그림은 사진·동영상·APK 아이콘·PDF 첫 장·앨범 아트만 만들고 나머지는 도스 아이콘.
 */
public class MediaScanTest {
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

    static boolean same(String[] got, String... want) {
        if (got.length != want.length) return false;
        for (int i = 0; i < want.length; i++) {
            if (!want[i].equals(got[i])) return false;
        }
        return true;
    }

    public static void main(String[] args) {
        System.out.println("[종류 값 — Rust·JNI 와 같다]");
        check("사진 = 0", MediaScan.PHOTO == 0, "" + MediaScan.PHOTO);
        check("음악 = 1", MediaScan.AUDIO == 1, "" + MediaScan.AUDIO);
        check("영상 = 2", MediaScan.VIDEO == 2, "" + MediaScan.VIDEO);
        check("없음 = -1", MediaScan.NONE == -1, "" + MediaScan.NONE);
        check("아는 종류", MediaScan.isKind(MediaScan.PHOTO) && MediaScan.isKind(MediaScan.AUDIO)
                && MediaScan.isKind(MediaScan.VIDEO), "");
        check("모르는 종류", !MediaScan.isKind(MediaScan.NONE) && !MediaScan.isKind(3), "");

        System.out.println("[확장자 목록]");
        check("사진 8가지", same(MediaScan.PHOTO_EXTS, "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"),
                java.util.Arrays.toString(MediaScan.PHOTO_EXTS));
        check("음악 8가지", same(MediaScan.AUDIO_EXTS, "mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "wma"),
                java.util.Arrays.toString(MediaScan.AUDIO_EXTS));
        check("영상 7가지", same(MediaScan.VIDEO_EXTS, "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v"),
                java.util.Arrays.toString(MediaScan.VIDEO_EXTS));

        System.out.println("[종류 판별]");
        for (String e : MediaScan.PHOTO_EXTS) {
            check("사진 — ." + e, MediaScan.matches(MediaScan.PHOTO, "IMG_0001." + e), e);
            check("사진 아님 — 음악 ." + e, !MediaScan.matches(MediaScan.AUDIO, "a." + e), e);
            check("사진 아님 — 영상 ." + e, !MediaScan.matches(MediaScan.VIDEO, "a." + e), e);
        }
        for (String e : MediaScan.AUDIO_EXTS) {
            check("음악 — ." + e, MediaScan.matches(MediaScan.AUDIO, "노래." + e), e);
        }
        for (String e : MediaScan.VIDEO_EXTS) {
            check("영상 — ." + e, MediaScan.matches(MediaScan.VIDEO, "clip." + e), e);
        }
        check("대문자 확장자", MediaScan.matches(MediaScan.PHOTO, "A.JPG")
                && MediaScan.matches(MediaScan.AUDIO, "B.WMA")
                && MediaScan.matches(MediaScan.VIDEO, "C.M4V"), "");
        check("확장자 없음", !MediaScan.matches(MediaScan.PHOTO, "사진"), "");
        check("점으로 시작", !MediaScan.matches(MediaScan.PHOTO, ".jpg"), "");
        check("폴더 경로에서 확장자", MediaScan.matches(MediaScan.PHOTO, "/DCIM/Camera/a.jpg"), "");
        check("다른 확장자", !MediaScan.matches(MediaScan.PHOTO, "문서.hwp"), "");

        System.out.println("[GalleryNav·MediaRule 과 같은 규칙]");
        for (String e : MediaScan.PHOTO_EXTS) {
            check("GalleryNav 사진 — " + e, GalleryNav.isImage("a." + e), e);
        }
        for (String e : MediaScan.VIDEO_EXTS) {
            check("MediaRule 동영상 — " + e, MediaRule.isVideo("a." + e), e);
        }
        for (String e : MediaScan.AUDIO_EXTS) {
            check("음악은 사진·동영상이 아님 — " + e,
                    !GalleryNav.isImage("a." + e) && !MediaRule.isVideo("a." + e), e);
        }

        System.out.println("[타일 그림 종류]");
        check("APK", MediaScan.thumbKind("/Download/Mdir.apk") == MediaScan.T_APK, "");
        check("APK 대문자", MediaScan.thumbKind("A.APK") == MediaScan.T_APK, "");
        check("XAPK", MediaScan.thumbKind("A.xapk") == MediaScan.T_APK, "");
        check("PDF", MediaScan.thumbKind("/Download/보고서.pdf") == MediaScan.T_PDF, "");
        check("사진", MediaScan.thumbKind("a.jpg") == MediaScan.T_PHOTO, "");
        check("사진 HEIC", MediaScan.thumbKind("a.heic") == MediaScan.T_PHOTO, "");
        check("동영상", MediaScan.thumbKind("a.mp4") == MediaScan.T_VIDEO, "");
        check("음악", MediaScan.thumbKind("a.flac") == MediaScan.T_AUDIO, "");
        check("문서는 없음", MediaScan.thumbKind("a.hwp") == MediaScan.T_NONE, "");
        check("확장자 없음", MediaScan.thumbKind("README") == MediaScan.T_NONE, "");
        check("없는 경로", MediaScan.thumbKind(null) == MediaScan.T_NONE, "");
        check("그림 종류 이름", "APK 아이콘".equals(MediaScan.thumbKindName(MediaScan.T_APK))
                && "없음".equals(MediaScan.thumbKindName(MediaScan.T_NONE)), "");

        System.out.println("[목록 이름·안내말]");
        check("사진파일 제목", "[사진파일] 최신순".equals(MediaScan.title(MediaScan.PHOTO, false)),
                MediaScan.title(MediaScan.PHOTO, false));
        check("사진폴더 제목", "[사진폴더] 최근 사진이 든 순".equals(MediaScan.title(MediaScan.PHOTO, true)),
                MediaScan.title(MediaScan.PHOTO, true));
        check("음악파일 제목", "[음악파일] 최신순".equals(MediaScan.title(MediaScan.AUDIO, false)),
                MediaScan.title(MediaScan.AUDIO, false));
        check("영상폴더 제목", "[영상폴더] 최근 영상이 든 순".equals(MediaScan.title(MediaScan.VIDEO, true)),
                MediaScan.title(MediaScan.VIDEO, true));
        check("끝난 말 — 파일", MediaScan.doneMessage(MediaScan.PHOTO, false, 12, false)
                .startsWith("[사진파일] 최신순 12개"), MediaScan.doneMessage(MediaScan.PHOTO, false, 12, false));
        check("끝난 말 — 폴더", MediaScan.doneMessage(MediaScan.VIDEO, true, 3, false)
                .startsWith("[영상폴더] 최근 영상이 든 순 3개"),
                MediaScan.doneMessage(MediaScan.VIDEO, true, 3, false));
        check("멈춤 표시", MediaScan.doneMessage(MediaScan.AUDIO, false, 500, true).contains("멈춤"), "");
        check("빈 목록 — 파일", "음악 파일이 없습니다".equals(MediaScan.emptyText(MediaScan.AUDIO, false)),
                MediaScan.emptyText(MediaScan.AUDIO, false));
        check("빈 목록 — 폴더", "영상 파일이 든 폴더가 없습니다".equals(MediaScan.emptyText(MediaScan.VIDEO, true)),
                MediaScan.emptyText(MediaScan.VIDEO, true));

        System.out.println("[훑지 않는 폴더]");
        check("Android/data", MediaScan.skipDir("Android", "data", false), "");
        check("Android/obb", MediaScan.skipDir("Android", "obb", false), "");
        check("Android/media 도 건너뛴다", MediaScan.skipDir("Android", "media", false), "");
        check("Download/data 는 본다", !MediaScan.skipDir("Download", "data", false), "");
        check("숨김 폴더", MediaScan.skipDir("", ".thumbnails", false), "");
        check("숨김 보기", !MediaScan.skipDir("", ".내폴더", true), "");
        check("LOST.DIR", MediaScan.skipDir("", "LOST.DIR", false), "");

        System.out.println("[한 번에 모으는 수]");
        check("파일 100,000 (v1.0.24)", MediaScan.MAX_FILES == 100_000, "" + MediaScan.MAX_FILES);
        check("폴더 2,000", MediaScan.MAX_FOLDERS == 2_000, "" + MediaScan.MAX_FOLDERS);

        System.out.println();
        System.out.println("MediaScan: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
