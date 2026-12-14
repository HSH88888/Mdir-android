package com.hsh.mdir;

/**
 * Slideshow 단위 시험 — 자동 사진 넘김 규칙 (v1.0.8 → v1.0.31).
 *
 * v1.0.31 — [자동 넘김] 을 누르면 **기본 3초**로 켜지고, 다시 누르면 꺼진다.
 * 켜져 있는 동안 [◀](-1)·[▶](+1) 로 1초씩 조절(1초~30초), 꺼져 있으면 조절 없음.
 * 마지막 장에서 멈춤, 화면 꺼짐 방지는 켜져 있는 동안만.
 * 화면 쪽(ImagePopup)은 이 규칙대로 Handler 예약만 하므로 여기서 규칙을 확정해 둔다.
 */
public class SlideshowTest {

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
        System.out.println("[처음에는 꺼짐]");
        Slideshow s = new Slideshow();
        check("간격 0", s.intervalMs() == 0, "" + s.intervalMs());
        check("꺼져 있음", !s.on(), "");
        check("화면 꺼짐 방지 없음", !s.keepScreenOn(), "");
        check("글자 = 자동 넘김", "자동 넘김".equals(s.label()), s.label());

        System.out.println("[[◀][▶] 는 꺼져 있으면 아무것도 하지 않는다]");
        check("꺼짐 + ◀ = 그대로", s.bump(-1) == 0 && !s.on(), "" + s.intervalMs());
        check("꺼짐 + ▶ = 그대로", s.bump(+1) == 0 && !s.on(), "" + s.intervalMs());

        System.out.println("[[자동 넘김] 을 누르면 기본 3초로 켜진다 (v1.0.31)]");
        check("1번 = 3초", s.toggle() == 3000, "" + s.intervalMs());
        check("켜짐", s.on(), "");
        check("화면 꺼짐 방지 ON", s.keepScreenOn(), "");
        check("글자 = 자동 넘김 3초", "자동 넘김 3초".equals(s.label()), s.label());
        check("2번 = 꺼짐 (5초로 넘어가지 않는다)", s.toggle() == 0 && !s.on(), "" + s.intervalMs());
        check("화면 꺼짐 방지 OFF", !s.keepScreenOn(), "");
        check("다시 켜면 또 3초", s.toggle() == 3000, "" + s.intervalMs());

        System.out.println("[▶ = 1초 늘리기 · ◀ = 1초 줄이기 (1초~30초)]");
        check("▶ = 4초", s.bump(+1) == 4000, "" + s.intervalMs());
        check("글자 = 자동 넘김 4초", "자동 넘김 4초".equals(s.label()), s.label());
        check("◀ = 3초", s.bump(-1) == 3000, "" + s.intervalMs());
        check("◀ = 2초", s.bump(-1) == 2000, "" + s.intervalMs());
        check("◀ = 1초", s.bump(-1) == 1000, "" + s.intervalMs());
        check("1초에서 더 줄지 않는다", s.bump(-1) == Slideshow.MIN_MS, "" + s.intervalMs());
        for (int i = 0; i < 40; i++) s.bump(+1);
        check("30초에서 더 늘지 않는다", s.intervalMs() == Slideshow.MAX_MS, "" + s.intervalMs());
        check("글자 = 자동 넘김 30초", "자동 넘김 30초".equals(s.label()), s.label());
        check("조절한 간격은 켜져 있는 동안 유지", s.on() && s.intervalMs() == 30000, "" + s.intervalMs());

        System.out.println("[stop·다시 켜기는 기본 3초부터]");
        s.stop();
        check("stop 뒤 꺼짐", !s.on() && s.intervalMs() == 0, "" + s.intervalMs());
        check("다시 누르면 3초", s.toggle() == Slideshow.DEFAULT_MS, "" + s.intervalMs());

        System.out.println("[자동으로 넘어갈 다음 장]");
        s = new Slideshow();
        check("꺼져 있으면 넘기지 않음", s.advance(0, 5) == -1, "");
        s.toggle();                      // 3초
        check("0 → 1", s.advance(0, 5) == 1, "" + s.advance(0, 5));
        check("3 → 4", s.advance(3, 5) == 4, "" + s.advance(3, 5));
        check("마지막에서는 없음", s.advance(4, 5) == -1, "" + s.advance(4, 5));
        check("한 장뿐이면 없음", s.advance(0, 1) == -1, "");
        check("빈 목록", s.advance(0, 0) == -1, "");
        check("atEnd 마지막", Slideshow.atEnd(4, 5), "");
        check("atEnd 마지막 아님", !Slideshow.atEnd(3, 5), "");
        check("atEnd 빈 목록", Slideshow.atEnd(0, 0), "");

        System.out.println("[넘겨도 멈추지 않는 경우 — 자동이 스스로 넘길 때]");
        s = new Slideshow();
        s.toggle();
        int i = 0;
        int hops = 0;
        while (true) {
            int n = s.advance(i, 4);
            if (n < 0) break;
            i = n;
            hops++;
            if (hops > 10) break;
        }
        check("3번 넘어가 마지막에서 멈춤", hops == 3 && i == 3, hops + " / " + i);

        System.out.println("[글자]");
        check("3000 → 자동 넘김 3초", "자동 넘김 3초".equals(Slideshow.label(3000)), Slideshow.label(3000));
        check("12000 → 자동 넘김 12초", "자동 넘김 12초".equals(Slideshow.label(12000)), Slideshow.label(12000));
        check("30000 → 자동 넘김 30초", "자동 넘김 30초".equals(Slideshow.label(30000)), Slideshow.label(30000));
        check("0 → 자동 넘김", "자동 넘김".equals(Slideshow.label(0)), Slideshow.label(0));

        System.out.println();
        System.out.println("Slideshow: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
