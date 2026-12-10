package com.hsh.mdir;

/**
 * 사진·동영상 파일 규칙 (v1.0.9) — 목록에서 사진·동영상을 열 때 어느 뷰어로 보낼지 정하고,
 * 같은 폴더의 동영상 목록(이전·다음)을 추린다. 안드로이드 의존이 없어 JVM 단위 시험으로 검사한다.
 *
 * · 사진: jpg jpeg png webp gif bmp heic heif  ({@link GalleryNav} 와 같은 목록)
 * · 동영상: mp4 mkv webm mov avi 3gp m4v
 *
 * 사진 목록은 Rust 엔진(`mdir-core::gallery`)이 추리지만, 동영상은 이 클래스가 목록 순서 그대로
 * 추린다 — 뷰어가 지금 보고 있는 폴더의 순서를 그대로 따라가면 이전·다음이 자연스럽다.
 */
class MediaRule {

    /** MDIR 이 동영상으로 여는 확장자 — `OpenRule.mimeOf` 의 영상 항목과 같다. */
    static final String[] VIDEO_EXTS = {
            "mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v",
    };

    private MediaRule() {
    }

    /** 경로·이름의 확장자(점 없이, 소문자). 없으면 "". */
    static String extOf(String pathOrName) {
        if (pathOrName == null) return "";
        String base = pathOrName;
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot <= 0 || dot + 1 >= base.length()) return "";
        return base.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    /** 이름이 동영상인가. */
    static boolean isVideo(String pathOrName) {
        String e = extOf(pathOrName);
        if (e.isEmpty()) return false;
        for (String x : VIDEO_EXTS) {
            if (x.equals(e)) return true;
        }
        return false;
    }

    /** 이름이 사진인가 (GalleryNav 와 같은 규칙). */
    static boolean isImage(String pathOrName) {
        return GalleryNav.isImage(pathOrName);
    }

    /** 목록에서 사진도 동영상도 아닌 파일 — 그 밖의 형식은 예전처럼 다른 앱으로 넘긴다. */
    static boolean isMedia(String pathOrName) {
        return isImage(pathOrName) || isVideo(pathOrName);
    }

    /** 목록에서 동영상만 원래 순서 그대로 추린다 (폴더·`..` 는 뺀다). */
    static String[] videos(String[] paths, boolean[] dirs) {
        if (paths == null) return new String[0];
        int n = paths.length;
        String[] out = new String[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (dirs != null && i < dirs.length && dirs[i]) continue;
            if (isVideo(paths[i])) out[k++] = paths[i];
        }
        String[] trimmed = new String[k];
        System.arraycopy(out, 0, trimmed, 0, k);
        return trimmed;
    }

    /** 지금 파일이 목록의 몇 번째인가 — 없으면 -1. 경로가 다르면 파일 이름으로 한 번 더 찾는다. */
    static int indexOf(String[] list, String current) {
        if (list == null || current == null) return -1;
        for (int i = 0; i < list.length; i++) {
            if (current.equals(list[i])) return i;
        }
        String name = nameOf(current).toLowerCase(java.util.Locale.ROOT);
        if (name.isEmpty()) return -1;
        for (int i = 0; i < list.length; i++) {
            if (nameOf(list[i]).toLowerCase(java.util.Locale.ROOT).equals(name)) return i;
        }
        return -1;
    }

    static String nameOf(String path) {
        if (path == null) return "";
        int i = path.lastIndexOf('/');
        return i < 0 ? path : path.substring(i + 1);
    }
}
