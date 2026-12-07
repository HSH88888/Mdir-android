package com.hsh.mdir;

/**
 * 순수 Rust 엔진(libmdir.so, rust/mdir-core)과 이어지는 다리.
 * 모든 함수는 JSON 문자열을 돌려준다: {"ok":true,...} 또는 {"ok":false,"err":"..."}
 */
public final class MdirCore {

    static {
        System.loadLibrary("mdir");
    }

    public static final int SORT_NAME = 0;
    public static final int SORT_SIZE = 1;
    public static final int SORT_TIME = 2;
    public static final int SORT_EXT = 3;

    private MdirCore() {
    }

    public static native String version();

    public static native String list(String path, int sort, boolean desc, boolean showHidden);

    public static native String copy(String[] srcs, String dst, boolean overwrite);

    public static native String moveItems(String[] srcs, String dst, boolean overwrite);

    public static native String deleteItems(String[] paths);

    public static native String renameItem(String path, String newName);

    public static native String makeDir(String parent, String name);

    public static native String readText(String path, int maxBytes);

    public static native String searchFiles(String root, String pattern, int max, boolean showHidden);

    /** [최근 파일] — root 의 사용자 폴더를 훑어 최근에 고친 파일 최대 max 개. */
    public static native String recentFiles(String root, int max);

    public static native String zipCreate(String[] srcs, String base, String out, int tzMinutes);

    public static native String zipExtract(String zipPath, String dst);

    public static native String zipList(String zipPath);
}
