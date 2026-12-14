package com.hsh.mdir;

/**
 * SplitGeom 단위 시험 — 오른쪽 `[파일 정보]` 경계선 끌기 계산 (v1.0.24).
 *
 * 기본 폭은 화면 34%(240~300dp) 그대로, 하한 180dp, 상한 `min(480dp, 화면−240dp)`.
 * 끌기는 왼쪽으로 끌수록 넓어지고(dx<0), 두 번 탭(300ms 안)은 기본 폭으로 되돌린다.
 */
public class SplitGeomTest {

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
        System.out.println("[기본 폭 — 화면 34%, 240~300dp]");
        check("펼친 폴드 673dp → 240dp", SplitGeom.defaultDp(673f) == 240, "" + SplitGeom.defaultDp(673f));
        check("800dp → 272dp", SplitGeom.defaultDp(800f) == 272, "" + SplitGeom.defaultDp(800f));
        check("아주 넓은 1200dp → 300dp 상한", SplitGeom.defaultDp(1200f) == 300, "" + SplitGeom.defaultDp(1200f));
        check("630dp → 240dp (하한)", SplitGeom.defaultDp(630f) == 240, "" + SplitGeom.defaultDp(630f));

        System.out.println("[넓힐 수 있는 상한]");
        check("673dp → 433dp (화면−240)", SplitGeom.maxDp(673f) == 433, "" + SplitGeom.maxDp(673f));
        check("800dp → 480dp (절대 상한)", SplitGeom.maxDp(800f) == 480, "" + SplitGeom.maxDp(800f));
        check("560dp → 320dp", SplitGeom.maxDp(560f) == 320, "" + SplitGeom.maxDp(560f));
        check("아주 좁은 400dp 도 하한 밑으로는 안 간다", SplitGeom.maxDp(400f) >= SplitGeom.MIN_DP, "" + SplitGeom.maxDp(400f));

        System.out.println("[저장값 다듬기]");
        check("0 이면 기본", SplitGeom.clampDp(0, 673f) == 240, "" + SplitGeom.clampDp(0, 673f));
        check("음수도 기본", SplitGeom.clampDp(-50, 673f) == 240, "" + SplitGeom.clampDp(-50, 673f));
        check("저장한 340dp 은 그대로", SplitGeom.clampDp(340, 673f) == 340, "" + SplitGeom.clampDp(340, 673f));
        check("너무 좁은 100dp → 180dp", SplitGeom.clampDp(100, 673f) == 180, "" + SplitGeom.clampDp(100, 673f));
        check("너무 넓은 900dp → 상한", SplitGeom.clampDp(900, 673f) == 433, "" + SplitGeom.clampDp(900, 673f));
        check("화면이 좁아지면 상한도 따라 준다", SplitGeom.clampDp(420, 600f) == 360, "" + SplitGeom.clampDp(420, 600f));

        System.out.println("[끌기 — 왼쪽으로 끌면 넓어진다]");
        check("왼쪽 120px(3배율) → +40dp", SplitGeom.draggedDp(240, -120f, 3f) == 280, "" + SplitGeom.draggedDp(240, -120f, 3f));
        check("오른쪽 60px(3배율) → −20dp", SplitGeom.draggedDp(240, 60f, 3f) == 220, "" + SplitGeom.draggedDp(240, 60f, 3f));
        check("안 움직이면 그대로", SplitGeom.draggedDp(300, 0f, 2.5f) == 300, "");
        check("배율 0 이어도 터지지 않는다", SplitGeom.draggedDp(300, -10f, 0f) == 310, "" + SplitGeom.draggedDp(300, -10f, 0f));

        System.out.println("[dp ↔ px]");
        check("240dp × 3 = 720px", SplitGeom.toPx(240, 3f) == 720, "" + SplitGeom.toPx(240, 3f));
        check("720px ÷ 3 = 240dp", SplitGeom.toDp(720, 3f) == 240, "" + SplitGeom.toDp(720, 3f));
        check("0dp 도 1px (뷰 폭 0 방지)", SplitGeom.toPx(0, 3f) == 1, "" + SplitGeom.toPx(0, 3f));

        System.out.println("[두 번 탭]");
        check("300ms 안 → 두 번 탭", SplitGeom.doubleTap(1000L, 1200L), "");
        check("정확히 300ms → 두 번 탭", SplitGeom.doubleTap(1000L, 1300L), "");
        check("301ms → 아님", !SplitGeom.doubleTap(1000L, 1301L), "");
        check("처음 누름(0) → 아님", !SplitGeom.doubleTap(0L, 100L), "");
        check("거꾸로 된 시각 → 아님", !SplitGeom.doubleTap(2000L, 1000L), "");

        System.out.println("[안내 글자]");
        check("폭 안내", "파일 정보 폭 280dp".equals(SplitGeom.widthLabel(280)), SplitGeom.widthLabel(280));

        System.out.println("[손잡이 눈금 — v1.0.28 에 3줄 → 13줄]");
        check("눈금 13줄 (10줄 추가)", SplitGeom.TICKS == 13, "" + SplitGeom.TICKS);
        check("간격 4dp", Math.abs(SplitGeom.TICK_GAP_DP - 4f) < 0.01f, "" + SplitGeom.TICK_GAP_DP);
        check("세로 48dp 짜리 줄무늬", Math.abs(SplitGeom.tickSpanDp() - 48f) < 0.01f, "" + SplitGeom.tickSpanDp());
        check("첫 줄 −24dp", Math.abs(SplitGeom.tickOffsetDp(0) + 24f) < 0.01f, "" + SplitGeom.tickOffsetDp(0));
        check("한가운데 줄은 0 (정확히 중심)", Math.abs(SplitGeom.tickOffsetDp(6)) < 0.01f, "" + SplitGeom.tickOffsetDp(6));
        check("끝 줄 +24dp", Math.abs(SplitGeom.tickOffsetDp(12) - 24f) < 0.01f, "" + SplitGeom.tickOffsetDp(12));
        boolean ordered = true;
        for (int i = 1; i < SplitGeom.TICKS; i++) {
            if (SplitGeom.tickOffsetDp(i) - SplitGeom.tickOffsetDp(i - 1) < 3.99f) ordered = false;
        }
        check("줄마다 4dp 씩 아래로", ordered, "");
        check("안 끌 때 반폭 10dp", Math.abs(SplitGeom.tickHalfDp(false) - 10f) < 0.01f, "" + SplitGeom.tickHalfDp(false));
        check("끌 때 반폭 14dp (조금 길게)", Math.abs(SplitGeom.tickHalfDp(true) - 14f) < 0.01f, "" + SplitGeom.tickHalfDp(true));

        System.out.println();
        System.out.println("SplitGeom: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
