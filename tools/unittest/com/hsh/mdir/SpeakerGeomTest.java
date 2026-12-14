package com.hsh.mdir;

/**
 * SpeakerGeom 단위 시험 — `[파일 정보]` 인라인 영상 스피커 단추 자리 (v1.0.28).
 *
 * 사용자 요청(2026-12-14): 영상 오른쪽 아래에 손가락으로 누를 수 있는 반투명 스피커 단추.
 *   · 한 변 44dp, 작은 미리보기에서는 상자의 45%(하한 36dp)
 *   · 영상 상자 오른쪽 아래 모서리에서 4dp 띄운 자리, 상자·창 밖으로 나가지 않는다
 *   · 경계선을 끄는 동안 상자가 계속 바뀌어도 매번 같은 규칙으로 다시 놓인다
 */
public class SpeakerGeomTest {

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
        System.out.println("[단추 크기 — 44dp, 작은 상자에서는 36dp 하한]");
        check("보통 미리보기 240×180dp → 44dp", near(SpeakerGeom.sizeDp(240f, 180f), 44f, 0.01f),
                "" + SpeakerGeom.sizeDp(240f, 180f));
        check("아주 큰 상자도 44dp 그대로", near(SpeakerGeom.sizeDp(600f, 500f), 44f, 0.01f),
                "" + SpeakerGeom.sizeDp(600f, 500f));
        check("좁은 세로 패널 100×80dp → 상자의 45%", near(SpeakerGeom.sizeDp(100f, 80f), 36f, 0.01f),
                "" + SpeakerGeom.sizeDp(100f, 80f));
        check("아주 작은 60×60dp 도 36dp 아래로는 안 간다", near(SpeakerGeom.sizeDp(60f, 60f), 36f, 0.01f),
                "" + SpeakerGeom.sizeDp(60f, 60f));
        check("가로·세로 중 짧은 쪽을 본다 (500×90dp → 40.5dp)",
                near(SpeakerGeom.sizeDp(500f, 90f), 40.5f, 0.01f), "" + SpeakerGeom.sizeDp(500f, 90f));
        check("상자가 0 이면 0 (그리지 않는다)", SpeakerGeom.sizeDp(0f, 0f) == 0f, "" + SpeakerGeom.sizeDp(0f, 0f));
        check("음수도 0", SpeakerGeom.sizeDp(-10f, 50f) == 0f, "" + SpeakerGeom.sizeDp(-10f, 50f));

        System.out.println("[px 로 — 밀도 2.625 (폴드8)]");
        check("44dp → 116px", SpeakerGeom.sizePx(2.625f, 240f, 180f) == 116,
                "" + SpeakerGeom.sizePx(2.625f, 240f, 180f));
        check("밀도 1.0 → 44px", SpeakerGeom.sizePx(1f, 240f, 180f) == 44,
                "" + SpeakerGeom.sizePx(1f, 240f, 180f));
        check("0 상자는 0px", SpeakerGeom.sizePx(2.625f, 0f, 0f) == 0,
                "" + SpeakerGeom.sizePx(2.625f, 0f, 0f));

        System.out.println("[자리 — 오른쪽 아래 모서리 안쪽, 4dp 띄움]");
        // 상자 (10,20)-(310,220), 단추 100px, 4dp=10px
        float[] r = SpeakerGeom.rect(10f, 20f, 310f, 220f, 100, 10, 400, 600);
        check("왼쪽 = 오른쪽 − 띄움 − 크기 (310−10−100=200)", near(r[0], 200f, 0.01f), "" + r[0]);
        check("위 = 아래 − 띄움 − 크기 (220−10−100=110)", near(r[1], 110f, 0.01f), "" + r[1]);
        check("오른쪽 = 왼쪽 + 크기", near(r[2], 300f, 0.01f), "" + r[2]);
        check("아래 = 위 + 크기", near(r[3], 210f, 0.01f), "" + r[3]);
        check("영상 상자 안에 들어간다", r[0] >= 10f && r[1] >= 20f && r[2] <= 310f && r[3] <= 220f,
                r[0] + "," + r[1] + "," + r[2] + "," + r[3]);

        System.out.println("[경계 — 작은 상자·창 밖으로 나가지 않는다]");
        float[] tiny = SpeakerGeom.rect(50f, 50f, 90f, 90f, 100, 10, 400, 600);
        check("상자가 단추보다 작으면 상자 모서리에 맞춘다", near(tiny[0], 50f, 0.01f) && near(tiny[1], 50f, 0.01f),
                tiny[0] + "," + tiny[1]);
        float[] edge = SpeakerGeom.rect(300f, 500f, 400f, 600f, 100, 10, 400, 600);
        check("창 오른쪽·아래 끝에서도 밖으로 안 나간다", near(edge[2], 400f, 0.01f) && near(edge[3], 600f, 0.01f),
                edge[2] + "," + edge[3]);
        float[] neg = SpeakerGeom.rect(-50f, -50f, 40f, 40f, 100, 10, 0, 0);
        check("음수 자리도 0 으로 (화면 밖으로 사라지지 않게)", neg[0] >= 0f && neg[1] >= 0f,
                neg[0] + "," + neg[1]);
        float[] before = SpeakerGeom.rect(10f, 20f, 310f, 220f, 100, 10, 0, 0);
        check("창 크기를 아직 모르면(0) 계산은 그대로", near(before[0], 200f, 0.01f) && near(before[1], 110f, 0.01f),
                before[0] + "," + before[1]);

        System.out.println("[손가락 맞히기 — 영상 탭과 겹치지 않게]");
        check("가운데는 단추", SpeakerGeom.hit(250f, 160f, r[0], r[1], r[2], r[3]), "");
        check("왼쪽 위 영상은 단추가 아니다", !SpeakerGeom.hit(20f, 30f, r[0], r[1], r[2], r[3]), "");
        check("모서리도 포함", SpeakerGeom.hit(r[2], r[3], r[0], r[1], r[2], r[3]), "");

        System.out.println("[접근성 설명]");
        check("무음이면 '소리 켜기'", "소리 켜기".equals(SpeakerGeom.label(true)), SpeakerGeom.label(true));
        check("켜짐이면 '소리 끄기'", "소리 끄기".equals(SpeakerGeom.label(false)), SpeakerGeom.label(false));

        System.out.println();
        System.out.println("SpeakerGeom: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }
}
