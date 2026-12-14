package com.hsh.mdir;

/**
 * InfoText 단위 시험 — [파일 정보] 창이 목록 글자 크기(fontSp)를 따라가는 배율과
 * 가로 창 높이 계산 (v1.0.17).
 *
 * 사용자 요청: [가-]/[가+]·핀치로 글자 크기를 바꿀 때 패널 목록뿐 아니라 아이콘 보기 타일
 * 이름과 아래/오른쪽 [파일 정보] 창의 글자도 같이 커지고 작아져야 한다.
 */
public class InfoTextTest {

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
        System.out.println("[기준값 — v1.0.16 의 글자 크기 그대로]");
        check("기준 13.5sp", near(InfoText.BASE_SP, 13.5f), "" + InfoText.BASE_SP);
        check("이름 11.5sp", near(InfoText.NAME_SP, 11.5f), "" + InfoText.NAME_SP);
        check("경로(가로) 10sp", near(InfoText.PATH_SP, 10f), "" + InfoText.PATH_SP);
        check("경로(세로) 9.5sp", near(InfoText.PATH_V_SP, 9.5f), "" + InfoText.PATH_V_SP);
        check("종류·크기·수정·권한 10sp", near(InfoText.META_SP, 10f), "" + InfoText.META_SP);
        check("힌트 8.5sp", near(InfoText.HINT_SP, 8.5f), "" + InfoText.HINT_SP);
        check("가로 창 기준 높이 92dp", InfoText.BASE_H_DP == 92, "" + InfoText.BASE_H_DP);

        System.out.println("[배율 — 기본 13.5sp 가 1]");
        check("13.5sp → 1.0", near(InfoText.scale(13.5f), 1f), "" + InfoText.scale(13.5f));
        check("9sp → 하한 0.75", near(InfoText.scale(9f), 0.75f), "" + InfoText.scale(9f));
        check("10.5sp → 0.778", near(InfoText.scale(10.5f), 10.5f / 13.5f), "" + InfoText.scale(10.5f));
        check("18sp → 1.333", near(InfoText.scale(18f), 18f / 13.5f), "" + InfoText.scale(18f));
        check("27sp → 상한 1.75", near(InfoText.scale(27f), 1.75f), "" + InfoText.scale(27f));
        check("0sp 도 1.0 (0 나눗셈 방어)", near(InfoText.scale(0f), 1f), "" + InfoText.scale(0f));
        check("음수도 1.0", near(InfoText.scale(-5f), 1f), "" + InfoText.scale(-5f));
        check("배율은 커질수록 커진다", InfoText.scale(9f) < InfoText.scale(13.5f)
                && InfoText.scale(13.5f) < InfoText.scale(27f), "");

        System.out.println("[글자 크기 = 기준값 × 배율]");
        check("기본에서 이름은 11.5sp 그대로", near(InfoText.sp(InfoText.NAME_SP, 13.5f), 11.5f), "");
        check("최대(27sp)에서 이름 11.5 × 1.75 = 20.125", near(InfoText.sp(InfoText.NAME_SP, 27f), 20.125f),
                "" + InfoText.sp(InfoText.NAME_SP, 27f));
        check("최소(9sp)에서 경로 10 × 0.75 = 7.5", near(InfoText.sp(InfoText.PATH_SP, 9f), 7.5f),
                "" + InfoText.sp(InfoText.PATH_SP, 9f));
        check("힌트 8.5 × 1.75 = 14.875", near(InfoText.sp(InfoText.HINT_SP, 27f), 14.875f),
                "" + InfoText.sp(InfoText.HINT_SP, 27f));
        check("글자 크기가 커지면 모든 줄이 같이 커진다", InfoText.sp(InfoText.PATH_V_SP, 27f)
                > InfoText.sp(InfoText.PATH_V_SP, 13.5f)
                && InfoText.sp(InfoText.META_SP, 27f) > InfoText.sp(InfoText.META_SP, 13.5f), "");

        System.out.println("[가로 정보창 높이]");
        check("높이 배율 하한 0.85", near(InfoText.H_MIN, 0.85f), "" + InfoText.H_MIN);
        check("높이 배율 상한 1.5", near(InfoText.H_MAX, 1.5f), "" + InfoText.H_MAX);
        check("13.5sp → 92dp (기존 그대로)", InfoText.heightDp(13.5f) == 92, "" + InfoText.heightDp(13.5f));
        check("27sp → 138dp (92 × 1.5)", InfoText.heightDp(27f) == 138, "" + InfoText.heightDp(27f));
        check("9sp → 78dp (92 × 0.85)", InfoText.heightDp(9f) == 78, "" + InfoText.heightDp(9f));
        check("18sp → 123dp (92 × 1.333)", InfoText.heightDp(18f) == 123, "" + InfoText.heightDp(18f));
        check("글자가 커지면 높이도 커진다 (네 줄이 겹치지 않게)", InfoText.heightDp(9f) < InfoText.heightDp(13.5f)
                && InfoText.heightDp(13.5f) < InfoText.heightDp(27f), "");
        check("높이는 늘 1dp 이상", InfoText.heightDp(0f) >= 1, "" + InfoText.heightDp(0f));
        check("높이 배율은 글자 배율을 다듬은 값", near(InfoText.heightScale(27f), 1.5f)
                && near(InfoText.heightScale(9f), 0.85f), "");

        System.out.println("[v1.0.33 — 높이를 키웠을 때 아이콘·줄 간격]");
        check("아이콘 기준 76dp (배율 1)", InfoText.iconDp(13.5f) == 76, "" + InfoText.iconDp(13.5f));
        check("글자가 커지면 아이콘도 커진다", InfoText.iconDp(27f) > InfoText.iconDp(13.5f), "");
        check("27sp 아이콘 114dp (76 × 1.5)", InfoText.iconDp(27f) == 114, "" + InfoText.iconDp(27f));
        check("아이콘 최대 = 기본 × 1.8",
                near(InfoText.iconMaxDp(13.5f), 137f) && near(InfoText.ICON_MAX_SCALE, 1.8f),
                "" + InfoText.iconMaxDp(13.5f));
        check("최대는 기본보다 크다", InfoText.iconMaxDp(9f) > InfoText.iconDp(9f), "");
        check("줄 간격 상한 = 이름 글자 × 2.1 (13.5sp → 24.15dp)",
                near(InfoText.lineMaxDp(13.5f), (float) Math.round(11.5f * 2.1f * 10f) / 10f),
                "" + InfoText.lineMaxDp(13.5f));
        check("기본 높이(92dp)의 줄 간격보다 크거나 같다 — 기본 모양이 그대로",
                InfoText.lineMaxDp(13.5f) >= (92f - 8f) / 4f - 0.01f, "" + InfoText.lineMaxDp(13.5f));
        check("글자가 커지면 줄 간격 상한도 커진다",
                InfoText.lineMaxDp(27f) > InfoText.lineMaxDp(13.5f), "");

        System.out.println();
        System.out.println("InfoText: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
