package com.hsh.mdir;

/**
 * 사진 넘기기 계산 (v1.0.8) — `ImagePopup` 이 쓰는 순수 자바 부분.
 *
 * 그림 목록 자체(어떤 파일이 그림인가, 지금 사진이 몇 번째인가)는 Rust 엔진
 * (`mdir-core::gallery`)이 계산하고, 여기서는 그 목록 위에서의 이동 규칙만 다룬다.
 * 단위 시험(tools/unittest)이 이 클래스의 경계·임계값을 그대로 검사한다.
 */
class GalleryNav {

    /** MDIR 이 그림으로 여는 확장자 — `OpenRule`·`FileInfoView`·`gallery.rs` 와 같다. */
    static final String[] IMAGE_EXTS = {
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
    };

    /** 이만큼(폭 대비) 밀면 넘긴다. */
    static final float SWIPE_FRACTION = 0.18f;
    /** 이만큼 빠르게 튕기면(px/s) 짧게 밀어도 넘긴다. */
    static final float SWIPE_VELOCITY = 700f;
    /** 1배(맞춤)로 보는 중인가 — 이보다 확대하면 넘기기 대신 사진을 민다. */
    static final float FIT_TOLERANCE = 1.02f;
    /** 화면 좌우 끝 탭 구역 (폭 대비). */
    static final float EDGE_FRACTION = 0.15f;

    private GalleryNav() {
    }

    /** 파일 이름이 그림인가 (경로가 와도 마지막 이름으로 본다). */
    static boolean isImage(String name) {
        if (name == null) return false;
        String base = name;
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot <= 0 || dot + 1 >= base.length()) return false;
        return isImageExt(base.substring(dot + 1));
    }

    static boolean isImageExt(String ext) {
        if (ext == null) return false;
        String e = ext.startsWith(".") ? ext.substring(1) : ext;
        for (String x : IMAGE_EXTS) {
            if (x.equalsIgnoreCase(e)) return true;
        }
        return false;
    }

    /** 다음 장 — 마지막이면 -1 (자동 넘김은 여기서 멈춘다). */
    static int next(int index, int count) {
        return step(index, count, 1);
    }

    /** 이전 장 — 첫 장이면 -1. */
    static int prev(int index, int count) {
        return step(index, count, -1);
    }

    /** delta 칸 옮긴 위치 — 목록 밖이면 -1. */
    static int step(int index, int count, int delta) {
        if (count <= 0 || index < 0) return -1;
        int i = index + delta;
        if (i < 0 || i >= count) return -1;
        return i;
    }

    /** 목록 범위 안으로 붙잡는다 (빈 목록이면 0). */
    static int clamp(int index, int count) {
        if (count <= 0) return 0;
        if (index < 0) return 0;
        if (index > count - 1) return count - 1;
        return index;
    }

    /** `3 / 12` 처럼 보여 줄 위치 글자. */
    static String label(int index, int count) {
        if (count <= 0) return "0 / 0";
        return (clamp(index, count) + 1) + " / " + count;
    }

    /**
     * 1배에서 좌우로 민 결과 — +1 다음, -1 이전, 0 그대로.
     * dx 는 손가락이 움직인 거리(오른쪽이 +), velocity 도 같은 방향 기준(px/s).
     */
    static int swipeStep(float dx, int width, float velocity) {
        if (width <= 0) return 0;
        float limit = width * SWIPE_FRACTION;
        if (dx <= -limit || velocity <= -SWIPE_VELOCITY) return 1;    // 왼쪽으로 밀면 다음 장
        if (dx >= limit || velocity >= SWIPE_VELOCITY) return -1;     // 오른쪽으로 밀면 이전 장
        return 0;
    }

    /**
     * 화면 좌우 끝 탭 — -1 이전, +1 다음, 0 가운데(전체화면 토글).
     * left·width 는 사진이 그려지는 영역 기준이다.
     */
    static int edgeStep(float x, float left, float width) {
        if (width <= 0) return 0;
        float f = (x - left) / width;
        if (f < EDGE_FRACTION) return -1;
        if (f > 1f - EDGE_FRACTION) return 1;
        return 0;
    }

    /** 1배 맞춤으로 보는 중인가 — 확대 중이면 사진 미는 손짓이다. */
    static boolean atFit(float scale, float fit) {
        if (fit <= 0f) return true;
        return scale <= fit * FIT_TOLERANCE;
    }
}
