package com.hsh.mdir;

/**
 * 사진 자동 넘김(슬라이드쇼) 규칙 (v1.0.8 → v1.0.31) — `ImagePopup` 이 쓰는 순수 자바 부분.
 *
 *   v1.0.8  [자동] 을 누를 때마다 꺼짐 → 3초 → 5초 → 꺼짐으로 돌았다.
 *   v1.0.31 [자동 넘김] 을 누르면 **기본 3초**로 켜지고, 켜져 있을 때 다시 누르면 꺼진다.
 *           켜져 있는 동안 양옆 **[◀] [▶]** 를 누르면 간격이 **1초씩** 줄거나 늘어나며
 *           (1초 ~ 30초), 지금 기다리는 타이머도 그 자리에서 새 간격으로 다시 걸린다.
 *           꺼져 있으면 조절할 간격이 없으므로 [◀] [▶] 는 눌리지 않는다(단추도 어둡다).
 *
 *   켜져 있으면 그 초마다 다음 장으로 넘어가고, 마지막 장에서는 멈춘다.
 *   사용자가 직접 넘기거나(스와이프·이전/다음·끝 탭) 확대하거나(핀치·두 번 탭)
 *   닫으면 멈춘다 — 화면이 저절로 넘어가 사용자를 놀라게 하지 않게.
 *
 * 화면 꺼짐 방지(setKeepScreenOn)는 "켜져 있는 동안"만 참이다.
 */
class Slideshow {

    /** [자동 넘김] 을 처음 켤 때의 간격 — 기본 3초 (v1.0.31). */
    static final int DEFAULT_MS = 3000;
    /** 가장 짧게 조절할 수 있는 간격 — 1초. */
    static final int MIN_MS = 1000;
    /** 가장 길게 조절할 수 있는 간격 — 30초. */
    static final int MAX_MS = 30000;
    /** [◀] · [▶] 한 번에 바뀌는 간격 — 1초. */
    static final int STEP_MS = 1000;

    /** 지금 간격 (ms). 0 이면 꺼짐. */
    private int ms;

    /** 지금 간격 (ms). 0 이면 꺼짐. */
    int intervalMs() {
        return ms;
    }

    /** 켜져 있는가. */
    boolean on() {
        return ms > 0;
    }

    /** 화면 꺼짐 방지가 필요한가 — 켜져 있는 동안만. */
    boolean keepScreenOn() {
        return on();
    }

    /**
     * [자동 넘김] 을 눌렀다 — 꺼져 있으면 **기본 3초**로 켜지고, 켜져 있으면 꺼진다.
     * 누른 뒤의 간격(ms)을 돌려준다 (0 이면 방금 꺼졌다).
     */
    int toggle() {
        ms = on() ? 0 : DEFAULT_MS;
        return ms;
    }

    /**
     * [◀](-1) · [▶](+1) — 간격을 1초씩 줄이거나 늘린다 (1초 ~ 30초).
     * 꺼져 있으면 아무것도 하지 않고 0 을 돌려준다. 바뀐 간격(ms)을 돌려준다.
     */
    int bump(int dir) {
        if (!on() || dir == 0) return ms;
        int next = ms + (dir > 0 ? STEP_MS : -STEP_MS);
        if (next < MIN_MS) next = MIN_MS;
        if (next > MAX_MS) next = MAX_MS;
        ms = next;
        return ms;
    }

    /** 멈춘다 — 다음에 켜면 다시 기본 3초부터. */
    void stop() {
        ms = 0;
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

    /** 버튼에 그릴 글자 — 꺼짐 `자동 넘김` / 켜짐 `자동 넘김 3초`. */
    String label() {
        return label(ms);
    }

    /** 간격(ms)의 글자 — 시험·안내에 쓴다. */
    static String label(int ms) {
        if (ms <= 0) return "자동 넘김";
        return "자동 넘김 " + (ms / 1000) + "초";
    }
}
