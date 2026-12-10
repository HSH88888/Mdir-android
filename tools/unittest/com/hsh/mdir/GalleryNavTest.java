package com.hsh.mdir;

/**
 * GalleryNav 단위 시험 — 사진 넘기기 규칙 (v1.0.8).
 * 스와이프 임계값·끝 탭 구역·이전/다음 경계·1배 판정을 JVM 에서 그대로 검사한다.
 */
public class GalleryNavTest {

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
        System.out.println("[그림 확장자]");
        check("jpg", GalleryNav.isImage("a.jpg"), "");
        check("대문자 JPEG", GalleryNav.isImage("IMG_0001.JPEG"), "");
        check("경로에서 이름", GalleryNav.isImage("/storage/emulated/0/DCIM/b.png"), "");
        check("webp", GalleryNav.isImage("b.webp"), "");
        check("heic", GalleryNav.isImage("c.heic"), "");
        check("txt 는 아님", !GalleryNav.isImage("보고서.txt"), "");
        check("확장자 없음", !GalleryNav.isImage("README"), "");
        check("점으로 시작하는 숨김", !GalleryNav.isImage(".jpg"), "");
        check("null", !GalleryNav.isImage(null), "");
        check("ext 점 포함", GalleryNav.isImageExt(".PNG"), "");

        System.out.println("[이전·다음 경계]");
        check("다음", GalleryNav.next(1, 12) == 2, "" + GalleryNav.next(1, 12));
        check("마지막에서 다음 없음", GalleryNav.next(11, 12) == -1, "" + GalleryNav.next(11, 12));
        check("이전", GalleryNav.prev(3, 12) == 2, "" + GalleryNav.prev(3, 12));
        check("첫 장에서 이전 없음", GalleryNav.prev(0, 12) == -1, "" + GalleryNav.prev(0, 12));
        check("한 장뿐 — 양쪽 없음", GalleryNav.next(0, 1) == -1 && GalleryNav.prev(0, 1) == -1, "");
        check("빈 목록", GalleryNav.next(0, 0) == -1 && GalleryNav.prev(0, 0) == -1, "");
        check("clamp 아래", GalleryNav.clamp(-3, 12) == 0, "" + GalleryNav.clamp(-3, 12));
        check("clamp 위", GalleryNav.clamp(99, 12) == 11, "" + GalleryNav.clamp(99, 12));
        check("위치 글자", "3 / 12".equals(GalleryNav.label(2, 12)), GalleryNav.label(2, 12));
        check("빈 목록 글자", "0 / 0".equals(GalleryNav.label(0, 0)), GalleryNav.label(0, 0));

        System.out.println("[좌우 스와이프 — 1배일 때]");
        int w = 1000;
        check("왼쪽으로 20% = 다음", GalleryNav.swipeStep(-200f, w, 0f) == 1, "");
        check("오른쪽으로 20% = 이전", GalleryNav.swipeStep(200f, w, 0f) == -1, "");
        check("10% 만큼만 = 그대로", GalleryNav.swipeStep(-100f, w, 0f) == 0, "");
        check("짧아도 빠르게 = 다음", GalleryNav.swipeStep(-30f, w, -900f) == 1, "");
        check("짧아도 빠르게 = 이전", GalleryNav.swipeStep(30f, w, 900f) == -1, "");
        check("느리게 조금 = 그대로", GalleryNav.swipeStep(-60f, w, -100f) == 0, "");
        check("폭 0 이면 그대로", GalleryNav.swipeStep(-500f, 0, -3000f) == 0, "");

        System.out.println("[화면 좌우 끝 탭]");
        check("왼쪽 끝 = 이전", GalleryNav.edgeStep(50f, 0f, 1000f) == -1, "");
        check("오른쪽 끝 = 다음", GalleryNav.edgeStep(960f, 0f, 1000f) == 1, "");
        check("가운데 = 전체화면", GalleryNav.edgeStep(500f, 0f, 1000f) == 0, "");
        check("창이 여백 있을 때도 상대 위치", GalleryNav.edgeStep(120f, 100f, 800f) == -1, "");
        check("폭 0 이면 그대로", GalleryNav.edgeStep(10f, 0f, 0f) == 0, "");

        System.out.println("[1배 판정 — 확대 중이면 넘기지 않고 사진을 민다]");
        check("맞춤", GalleryNav.atFit(1f, 1f), "");
        check("살짝 (1.02배까지)", GalleryNav.atFit(1.02f, 1f), "");
        check("1.5배는 확대", !GalleryNav.atFit(1.5f, 1f), "");
        check("핀치 확대 후", !GalleryNav.atFit(2.5f, 1f), "");

        System.out.println();
        System.out.println("GalleryNav: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
