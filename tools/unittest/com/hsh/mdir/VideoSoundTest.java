package com.hsh.mdir;

/**
 * VideoSound 단위 시험 — `[파일 정보]` 인라인 영상 소리 상태 (v1.0.28).
 *
 * 사용자 요청(2026-12-14): `"영상이 바로 재생될 때 소리가 갑자기 나지 않게, 처음엔 무음이 기본이고
 * 스피커 단추로 켜고 끄게."`
 *   · 처음은 늘 무음(0f)
 *   · 단추를 탭하면 0f ↔ 1f
 *   · 다른 파일·멈춤 뒤에는 다시 무음
 */
public class VideoSoundTest {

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

    static boolean near(float a, float b, float tol) {
        return Math.abs(a - b) <= tol;
    }

    public static void main(String[] args) {
        System.out.println("[처음 — 무음]");
        VideoSound s = new VideoSound();
        check("처음부터 무음", s.muted(), "" + s.muted());
        check("처음 소리 크기 0f", near(s.volume(), 0f, 0.0001f), "" + s.volume());

        System.out.println("[스피커 단추 — 무음 ↔ 소리]");
        check("한 번 탭 → 소리 켜짐", !s.toggle(), "" + s.muted());
        check("켜짐의 소리 크기 1f", near(s.volume(), 1f, 0.0001f), "" + s.volume());
        check("두 번 탭 → 다시 무음", s.toggle(), "" + s.muted());
        check("무음의 소리 크기 0f", near(s.volume(), 0f, 0.0001f), "" + s.volume());
        check("세 번 탭 → 켜짐", !s.toggle(), "" + s.muted());

        System.out.println("[다른 파일·멈춤 — 다시 무음]");
        s.reset();
        check("reset 뒤 무음", s.muted() && near(s.volume(), 0f, 0.0001f), "" + s.muted());
        s.toggle();
        s.reset();
        s.reset();
        check("여러 번 reset 해도 무음", s.muted(), "" + s.muted());
        check("reset 은 무음 값을 유지한다", near(s.volume(), VideoSound.OFF, 0.0001f), "" + s.volume());

        System.out.println("[상태 줄 안내]");
        check("무음 안내에 '무음'", VideoSound.message(true).indexOf("무음") >= 0, VideoSound.message(true));
        check("켜짐 안내에 '소리 켜짐'", VideoSound.message(false).indexOf("소리 켜짐") >= 0, VideoSound.message(false));

        System.out.println();
        System.out.println("VideoSound: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }
}
