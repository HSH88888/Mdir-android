package com.hsh.mdir;

/**
 * InfoGeom 단위 시험 — 아래 [파일 정보] 상자 높이 조절 (v1.0.33).
 *
 * 사용자 확정 사항: "오른쪽 세로 패널의 SplitHandle 과 같은 방식으로 아래 [파일 정보] 위 경계선에도
 * 위아래 드래그 손잡이를 붙이고, 조절한 높이는 저장하며, 두 번 탭하면 기본 높이로 돌아간다."
 */
public class InfoGeomTest {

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

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    public static void main(String[] args) {
        System.out.println("[손잡이·한계]");
        check("손잡이 12dp", InfoGeom.HANDLE_DP == 12, "" + InfoGeom.HANDLE_DP);
        check("하한 56dp", InfoGeom.MIN_DP == 56, "" + InfoGeom.MIN_DP);
        check("상한 360dp", InfoGeom.MAX_DP == 360, "" + InfoGeom.MAX_DP);
        check("위 목록에 160dp 는 남긴다", InfoGeom.LIST_MIN_DP == 160, "" + InfoGeom.LIST_MIN_DP);

        System.out.println("[화면 높이에 따른 상한]");
        check("620dp → 360dp (MAX 가 먼저)", InfoGeom.maxDp(620f) == 360, "" + InfoGeom.maxDp(620f));
        check("500dp → 340dp (목록 160 남김)", InfoGeom.maxDp(500f) == 340, "" + InfoGeom.maxDp(500f));
        check("380dp → 220dp", InfoGeom.maxDp(380f) == 220, "" + InfoGeom.maxDp(380f));
        check("아주 낮은 화면도 하한 56dp", InfoGeom.maxDp(180f) == 56, "" + InfoGeom.maxDp(180f));

        System.out.println("[저장값 맞추기 — 0 이면 기본]");
        check("저장값 0 → 기본 92dp", InfoGeom.clampDp(0, 620f, 92) == 92, "" + InfoGeom.clampDp(0, 620f, 92));
        check("저장값 0 · 글자 큼 → 기본 138dp", InfoGeom.clampDp(0, 620f, 138) == 138, "");
        check("저장값 120 은 그대로", InfoGeom.clampDp(120, 620f, 92) == 120, "");
        check("너무 큰 저장값은 상한으로", InfoGeom.clampDp(900, 620f, 92) == 360, "");
        check("너무 작은 저장값은 하한으로", InfoGeom.clampDp(10, 620f, 92) == 56, "");
        check("낮은 화면에서는 화면에 맞춰 줄인다", InfoGeom.clampDp(300, 400f, 92) == 240, "");

        System.out.println("[끌기 — 위로 끌면 커진다]");
        // 밀도 2.75, 위로 100px = 36.4dp
        check("92dp 에서 위로 100px → 128dp", InfoGeom.draggedDp(92, -100f, 2.75f) == 128,
                "" + InfoGeom.draggedDp(92, -100f, 2.75f));
        check("92dp 에서 아래로 100px → 56dp", InfoGeom.draggedDp(92, 100f, 2.75f) == 56,
                "" + InfoGeom.draggedDp(92, 100f, 2.75f));
        check("안 움직이면 그대로", InfoGeom.draggedDp(92, 0f, 2.75f) == 92, "");
        check("밀도 0 이어도 터지지 않는다", InfoGeom.draggedDp(92, -50f, 0f) == 142,
                "" + InfoGeom.draggedDp(92, -50f, 0f));

        System.out.println("[저장값 — 기본과 같으면 0]");
        check("기본 그대로면 0", InfoGeom.savedDp(92, 92) == 0, "" + InfoGeom.savedDp(92, 92));
        check("바꿨으면 그 값", InfoGeom.savedDp(150, 92) == 150, "" + InfoGeom.savedDp(150, 92));

        System.out.println("[안내 글자]");
        check("`파일 정보 높이 150dp`", "파일 정보 높이 150dp".equals(InfoGeom.label(150)),
                InfoGeom.label(150));
        check("두 번 탭 간격은 세로 패널과 같다",
                InfoGeom.DOUBLE_TAP_MS == SplitGeom.DOUBLE_TAP_MS, "" + InfoGeom.DOUBLE_TAP_MS);

        System.out.println();
        System.out.println("InfoGeom: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
