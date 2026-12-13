package com.hsh.mdir;

import java.util.Locale;

/**
 * 사진·음악·영상 미디어 규칙 (v1.0.12).
 *
 * 툴바의 `[사진파일]`·`[사진폴더]`·`[음악파일]`·`[음악폴더]`·`[영상파일]`·`[영상폴더]` 버튼과
 * 아이콘 타일·[파일 정보] 의 그림 종류를 한 곳에서 정한다.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌려 검사한다.
 * 확장자 목록은 Rust `mdir-core::media`(PHOTO_EXTS·AUDIO_EXTS·VIDEO_EXTS)와 같아야 하고,
 * 사진·동영상 목록은 {@link GalleryNav}·{@link MediaRule} 과도 맞춘다.
 */
final class MediaScan {

    /** 미디어 목록이 아니다. */
    static final int NONE = -1;
    /** 사진 (Rust `MediaKind::Photo`, Java `MdirCore.KIND_PHOTO` 와 같은 값). */
    static final int PHOTO = 0;
    /** 음악 (Rust `MediaKind::Audio`, Java `MdirCore.KIND_AUDIO`). */
    static final int AUDIO = 1;
    /** 영상 (Rust `MediaKind::Video`, Java `MdirCore.KIND_VIDEO`). */
    static final int VIDEO = 2;

    static final String[] PHOTO_EXTS = {
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif",
    };
    static final String[] AUDIO_EXTS = {
            "mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "wma",
    };
    static final String[] VIDEO_EXTS = {
            "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v",
    };

    // ── 타일·[파일 정보] 그림(미리보기) 종류 — ThumbCache 가 이 값으로 읽는 방법을 고른다.
    /** 작은 그림을 만들지 않는다 (도스 아이콘). */
    static final int T_NONE = -1;
    static final int T_PHOTO = 0;
    static final int T_VIDEO = 1;
    /** APK 실제 앱 아이콘 (AdaptiveIconDrawable 포함). */
    static final int T_APK = 2;
    /** PDF 첫 장. */
    static final int T_PDF = 3;
    /** 음악 파일에 박힌 앨범 아트. */
    static final int T_AUDIO = 4;

    /** `[사진파일]` 등이 한 번에 모으는 파일 수 — MediaStore 조회 상한과 같다. */
    static final int MAX_FILES = MediaStoreQuery.MAX_FILES;
    /** `[사진폴더]` 등이 한 번에 모으는 폴더 수. */
    static final int MAX_FOLDERS = MediaStoreQuery.MAX_FOLDERS;

    private MediaScan() {
    }

    /** 아는 미디어 종류인가. */
    static boolean isKind(int kind) {
        return kind == PHOTO || kind == AUDIO || kind == VIDEO;
    }

    /** 종류의 짧은 이름 — 상태줄·창 제목에 쓴다. */
    static String label(int kind) {
        switch (kind) {
            case PHOTO:
                return "사진";
            case AUDIO:
                return "음악";
            case VIDEO:
                return "영상";
            default:
                return "";
        }
    }

    /** 이 종류의 확장자 목록 (점 없이, 소문자). */
    static String[] exts(int kind) {
        switch (kind) {
            case PHOTO:
                return PHOTO_EXTS;
            case AUDIO:
                return AUDIO_EXTS;
            case VIDEO:
                return VIDEO_EXTS;
            default:
                return new String[0];
        }
    }

    /** 이름의 확장자(점 없이, 소문자). 없으면 "". */
    static String extOf(String pathOrName) {
        return MediaRule.extOf(pathOrName);
    }

    /** 이 이름이 고른 종류의 미디어 파일인가. */
    static boolean matches(int kind, String pathOrName) {
        String e = extOf(pathOrName);
        if (e.isEmpty()) return false;
        for (String x : exts(kind)) {
            if (x.equals(e)) return true;
        }
        return false;
    }

    /** 패널 머리줄·창 제목에 쓰는 목록 이름 — `[사진파일] 최신순` / `[사진폴더] 최근 사진이 든 순`. */
    static String title(int kind, boolean folders) {
        String l = label(kind);
        if (l.isEmpty()) return "";
        return folders ? "[" + l + "폴더] 최근 " + l + "이 든 순" : "[" + l + "파일] 최신순";
    }

    /** 스캔이 끝난 뒤 상태줄에 띄우는 말 — `[사진파일] 최신순 12개 — 최근에 고친 순`. */
    static String doneMessage(int kind, boolean folders, int count, boolean truncated) {
        return title(kind, folders) + " " + count + "개"
                + (truncated ? " · 훑는 도중 멈춤" : "");
    }

    /** 목록이 비었을 때 패널에 쓰는 말. */
    static String emptyText(int kind, boolean folders) {
        String l = label(kind);
        if (folders) return l + " 파일이 든 폴더가 없습니다";
        return l + " 파일이 없습니다";
    }

    /**
     * 타일·[파일 정보] 의 그림 종류 — 사진·동영상·APK·PDF·음악만 미리보기를 만든다.
     * 그 밖의 파일은 {@link #T_NONE}(도스 아이콘).
     */
    static int thumbKind(String pathOrName) {
        String e = extOf(pathOrName);
        if (e.isEmpty()) return T_NONE;
        if (e.equals("apk") || e.equals("xapk")) return T_APK;
        if (e.equals("pdf")) return T_PDF;
        if (matches(VIDEO, pathOrName)) return T_VIDEO;
        if (matches(PHOTO, pathOrName)) return T_PHOTO;
        if (matches(AUDIO, pathOrName)) return T_AUDIO;
        return T_NONE;
    }

    /** 그림 종류를 사람이 읽는 이름으로 (시험·안내용). */
    static String thumbKindName(int thumbKind) {
        switch (thumbKind) {
            case T_PHOTO:
                return "사진";
            case T_VIDEO:
                return "동영상";
            case T_APK:
                return "APK 아이콘";
            case T_PDF:
                return "PDF 첫 장";
            case T_AUDIO:
                return "앨범 아트";
            default:
                return "없음";
        }
    }

    /**
     * 저장소를 훑을 때(MediaStore 폴백) 건너뛰는 폴더인가 — Rust `media::skip_dir` 과 같은 규칙.
     * `Android` 아래 `data`·`obb`·`media` 는 앱 캐시가 수만 개씩 쌓이는 곳이라 통째로 건너뛴다.
     */
    static boolean skipDir(String parentName, String name, boolean showHidden) {
        if (!showHidden && name.startsWith(".")) return true;
        if ("Android".equals(parentName)
                && ("data".equals(name) || "obb".equals(name) || "media".equals(name))) return true;
        return "LOST.DIR".equals(name) || ".thumbnails".equals(name);
    }

    /** 소문자 비교용 (한글은 그대로). */
    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
