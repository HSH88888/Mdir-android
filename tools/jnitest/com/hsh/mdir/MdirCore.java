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

    // ── v1.0.12 미디어 종류 (`mdir-core::media::MediaKind` 와 값이 같아야 한다)
    public static final int KIND_PHOTO = 0;
    public static final int KIND_AUDIO = 1;
    public static final int KIND_VIDEO = 2;

    // ── v1.0.15 두뇌가 고르는 파일 종류 (`mdir-core::brain::K_*` 와 값이 같아야 한다)
    public static final int BRAIN_ALL = 0;
    public static final int BRAIN_PHOTO = 1;
    public static final int BRAIN_VIDEO = 2;
    public static final int BRAIN_AUDIO = 3;
    public static final int BRAIN_APK = 4;
    public static final int BRAIN_DOC = 5;
    public static final int BRAIN_ZIP = 6;

    private MdirCore() {
    }

    public static native String version();

    public static native String list(String path, int sort, boolean desc, boolean showHidden);

    /**
     * 그림 갤러리(v1.0.8) — 목록에서 그림 파일만 순서대로 추리고 지금 사진의 위치를 계산한다.
     * `{"ok":true,"images":[…절대경로…],"index":n,"count":m,"prev":..,"next":..}`
     * 지금 사진이 목록에 없으면 `"index":-1`.
     */
    public static native String gallery(String[] paths, boolean[] isDir, String current);

    /**
     * 사진 [자동맞춤](v1.0.10) — 사진 `(pw, ph)` 를 뷰어 영역 `(vw, vh)` 에 여백 없이 가장 크게
     * 채우는 회전 각도(0 또는 90)를 순수 Rust(`mdir-core::photo`)가 고른다.
     * `{"ok":true,"deg":90,"fill0":0.56,"fill90":1.0}` — 크기가 잘못되면 `{"ok":false,"err":…}`.
     */
    public static native String photoRotation(int pw, int ph, int vw, int vh);

    /**
     * [파일 정보] 사진 맞춤(v1.0.24) — 사진을 **자르지 않고** 창에 가장 넓게 들어가는
     * 각도(0 또는 90)와 그때 화면에 차지하는 크기를 순수 Rust(`mdir-core::photo`)가 고른다.
     * `{"ok":true,"deg":90,"dw":225,"dh":400,"k":…,"k0":…,"k90":…,"area0":…,"area90":…}`
     */
    public static native String photoInfoFit(int pw, int ph, int vw, int vh);

    public static native String copy(String[] srcs, String dst, boolean overwrite);

    public static native String moveItems(String[] srcs, String dst, boolean overwrite);

    public static native String deleteItems(String[] paths);

    public static native String renameItem(String path, String newName);

    public static native String makeDir(String parent, String name);

    public static native String readText(String path, int maxBytes);

    public static native String searchFiles(String root, String pattern, int max, boolean showHidden);

    /** [최근 파일] — root 의 사용자 폴더를 훑어 최근에 고친 파일 최대 max 개. */
    public static native String recentFiles(String root, int max);

    /**
     * `[사진파일]`·`[음악파일]`·`[영상파일]` (v1.0.12) — root 를 훑어 고른 종류 파일만
     * 수정 시각 최신순으로. `{"ok":true,"kind":"photo","folders":false,"items":[…],"count":n}`
     */
    public static native String mediaFiles(String root, int kind, int max, boolean showHidden);

    /**
     * `[사진폴더]`·`[음악폴더]`·`[영상폴더]` (v1.0.12) — 그 종류 파일이 1개 이상 든 폴더만,
     * 폴더 안 가장 최신 파일 순으로. 항목은 `{"p":경로,"n":이름,"d":true,"t":시각,"c":파일수}`.
     */
    public static native String mediaFolders(String root, int kind, int max, boolean showHidden);

    public static native String zipCreate(String[] srcs, String base, String out, int tzMinutes);

    public static native String zipExtract(String zipPath, String dst);

    public static native String zipList(String zipPath);

    /**
     * v1.0.15 — 말 한 마디를 두뇌(`mdir-core::brain`)가 읽어 판단 결과를 돌려준다.
     * `{"ok":true,"action":"smart_search","kind":"video","from":946652400,"to":1262271600,
     *   "sizeMin":0,"sizeMax":0,"keyword":"","sort":"time_desc","view":"","dir":"",
     *   "play":false,"label":"2000년대 · 동영상","unknown":false}`
     */
    public static native String interpretBrain(String query, long nowSecs);

    /**
     * 폴더 개수·용량 (v1.0.25) — `path` 폴더 아래를 재귀적으로 훑어
     * `{"ok":true,"root":"…","files":12,"dirs":3,"bytes":1234,"errors":0,
     *   "cancelled":false,"limited":false,"ms":35}`.
     *
     * `gen` 은 부르는 쪽이 매기는 번호다(1 이상, 부를 때마다 새로). 이 번호의 계산이 도는 동안
     * {@link #dirStatsCancel(long)} 이 불리거나 더 큰 번호로 다시 부르면 다음 항목에서 멈추고
     * `"cancelled":true` 로 돌아온다.
     */
    public static native String dirStats(String path, long gen);

    /** 돌고 있는 폴더 개수·용량 계산을 멈춘다 (v1.0.25) — 그 `gen` 이 아직 재는 중일 때만. */
    public static native void dirStatsCancel(long gen);

    /**
     * v1.0.15 — 두뇌가 고른 조건으로 저장소를 직접 훑는다 (MediaStore 에 없는 파일 폴백).
     * 기간은 초(`from` 포함·`to` 미포함), 크기는 바이트(0 이면 제한 없음), 이름은 초성·오타 허용.
     * `{"ok":true,"items":[{"p","n","s","t","x","sc"}],"count":n,"scanned":n,"truncated":false}`
     */
    public static native String brainSearch(String root, int kind, long mtimeFrom, long mtimeTo,
                                            long sizeMin, long sizeMax, String keyword, int max,
                                            boolean showHidden);
}
