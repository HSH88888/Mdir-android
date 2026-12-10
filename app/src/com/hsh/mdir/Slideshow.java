package com.hsh.mdir;

/**
 * 사진 자동 넘김(슬라이드쇼) 규칙 (v1.0.8) — `ImagePopup` 이 쓰는 순수 자바 부분.
 *
 *   [자동] 을 누를 때마다 꺼짐 → 3초 → 5초 → 꺼짐 순서로 돈다.
 *   켜져 있으면 그 초마다 다음 장으로 넘어가고, 마지막 장에서는 멈춘다.
 *   사용자가 직접 넘기거나(스와이프·이전/다음·끝 탭) 확대하거나(핀치·두 번 탭)
 *   닫으면 멈춘다 — 화면이 저절로 넘어가 사용자를 놀라게 하지 않게.
 *
 * 화면 꺼짐 방지(setKeepScreenOn)는 "자동이 켜져 있는 동안"만 참이다.
 */
class Slideshow {

    /** [자동] 이 도는 간격 (ms). 0 = 꺼짐. */
    static final int[] INTERVALS = {0, 3000, 5000};

    private int at;

    /** 지금 간격 (ms). 0 이면 꺼짐. */
    int intervalMs() {
        return INTERVALS[at];
    }

    /** 켜져 있는가. */
    boolean on() {
        return intervalMs() > 0;
    }

    /** 화면 꺼짐 방지가 필요한가 — 켜져 있는 동안만. */
    boolean keepScreenOn() {
        return on();
    }

    /**
     * [자동] 을 눌렀다 — 꺼짐 → 3초 → 5초 → 꺼짐.
     * 새 간격(ms)을 돌려준다 (0 이면 방금 꺼졌다).
     */
    int cycle() {
        at = (at + 1) % INTERVALS.length;
        return intervalMs();
    }

    /** 멈춘다 — 다음에 누르면 다시 3초부터. */
    void stop() {
        at = 0;
    }

    /** 켜져 있는데 마지막 장에 닿았는가 — 이때 자동을 멈춘다. */
    static boolean atEnd(int index, int count) {
        return count <= 0 || index >= count - 1;
    }

    /** 지금 장에서 자동으로 넘어갈 다음 장 — 꺼져 있거나 마지막이면 -1. */
    int advance(int index, int count) {
        if (!on()) return -1;
        if (atEnd(index, count)) return -1;
        return GalleryNav.next(index, count);
    }

    /** 버튼에 그릴 글자 — `자동 꺼짐` / `자동 3초` / `자동 5초`. */
    String label() {
        int ms = intervalMs();
        if (ms <= 0) return "자동 꺼짐";
        return "자동 " + (ms / 1000) + "초";
    }

    /** 간격(ms)의 짧은 글자 — 시험·안내에 쓴다. */
    static String label(int ms) {
        if (ms <= 0) return "자동 꺼짐";
        return "자동 " + (ms / 1000) + "초";
    }
}
