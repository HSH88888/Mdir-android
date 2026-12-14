package com.hsh.mdir;

/**
 * PlayerBars 단위 시험 — 동영상 플레이어 아래 제어 바 (v1.0.10).
 *
 * 사용자 요청: "하단 버튼들이 너무 작아 손으로 누를 수 없다 — 키보드 버튼 크기(44~48dp)로 키우고,
 * 접은 화면(380dp)에서도 잘리거나 뭉개지지 않게 줄을 적절히 나눠라." 이 시험이 그 약속을 본다.
 */
public class PlayerBarsTest {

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

    static boolean overlap(float[] a, float[] b) {
        float ax2 = a[0] + a[2], ay2 = a[1] + a[3];
        float bx2 = b[0] + b[2], by2 = b[1] + b[3];
        return a[0] < bx2 - 0.01f && b[0] < ax2 - 0.01f
                && a[1] < by2 - 0.01f && b[1] < ay2 - 0.01f;
    }

    public static void main(String[] args) {
        System.out.println("[단추 높이 — 44~48dp]");
        check("단추 높이 46dp", near(PlayerBars.KEY_DP, 46f), "" + PlayerBars.KEY_DP);
        check("44dp 이상", PlayerBars.KEY_DP >= 44f, "");
        check("48dp 이하", PlayerBars.KEY_DP <= 48f, "");

        System.out.println("[접은 화면 380dp — 4칸씩 3줄]");
        check("칸 수 4", PlayerBars.columns(380f, 1f) == 4, "" + PlayerBars.columns(380f, 1f));
        check("줄 수 3", PlayerBars.rows(380f, 1f) == 3, "" + PlayerBars.rows(380f, 1f));
        int[] per = PlayerBars.perRow(380f, 1f);
        // v1.0.29 — [종료] 가 더해져 단추가 12개가 됐다 (4칸씩 4·4·4).
        check("줄마다 4·4·4칸", per.length == 3 && per[0] == 4 && per[1] == 4 && per[2] == 4,
                per[0] + "," + per[1] + "," + per[2]);

        System.out.println("[펼친·가로 화면 673dp — 6칸씩 2줄]");
        check("칸 수 6", PlayerBars.columns(673f, 1f) == 6, "" + PlayerBars.columns(673f, 1f));
        check("줄 수 2", PlayerBars.rows(673f, 1f) == 2, "" + PlayerBars.rows(673f, 1f));
        check("넓은 화면이 더 낮다", PlayerBars.bottomHeight(673f, 1f) < PlayerBars.bottomHeight(380f, 1f),
                PlayerBars.bottomHeight(673f, 1f) + " vs " + PlayerBars.bottomHeight(380f, 1f));

        System.out.println("[아주 좁은 화면도 3칸은 지킨다]");
        check("240dp → 3칸", PlayerBars.columns(240f, 1f) == 3, "" + PlayerBars.columns(240f, 1f));
        check("아주 넓어도 6칸까지", PlayerBars.columns(1200f, 1f) == 6, "" + PlayerBars.columns(1200f, 1f));

        // 접은 폴드8 380dp × 620dp
        float dp = 2.75f;                       // 폴드8 접은 화면 밀도
        float w = 380f * dp;                    // 380dp → px
        float h = 620f * dp;
        float bh = PlayerBars.bottomHeight(w, dp);
        float keysTop = h - bh + PlayerBars.keysTop(0f, dp);
        float[][] k = PlayerBars.keys(0f, w, keysTop, dp);

        System.out.println("[단추 자리 — 12개([종료] 포함), 모두 손가락 크기, 겹침 없음]");
        check("자리 12개", k.length == PlayerBars.COUNT && k.length == 12, "" + k.length);
        boolean tall = true;
        boolean inside = true;
        for (float[] r : k) {
            if (r[3] < 44f * dp) tall = false;
            if (r[0] < -0.01f || r[0] + r[2] > w + 0.01f) inside = false;
            if (r[1] < keysTop - 0.01f || r[1] + r[3] > h + 0.01f) inside = false;
        }
        check("모두 44dp(px " + (44 * dp) + ") 이상", tall, "");
        check("모두 화면 안", inside, "");
        boolean anyOverlap = false;
        for (int i = 0; i < k.length; i++) {
            for (int j = i + 1; j < k.length; j++) {
                if (overlap(k[i], k[j])) anyOverlap = true;
            }
        }
        check("어느 두 단추도 겹치지 않는다", !anyOverlap, "");
        check("1줄 높이 = 46dp", near(k[PlayerBars.PREV][3], 46f * dp), "" + k[PlayerBars.PREV][3]);
        check("3줄이 위에서 아래로", k[PlayerBars.PREV][1] < k[PlayerBars.BACK10][1]
                && k[PlayerBars.BACK10][1] < k[PlayerBars.ROT][1], "");
        check("마지막 줄 아래가 화면 안",
                k[PlayerBars.BRIGHT][1] + k[PlayerBars.BRIGHT][3] <= h + 0.01f, "");
        // v1.0.29 — 맨 끝 [종료] 는 마지막 줄 맨 오른쪽
        check("[종료] 가 맨 끝 칸", PlayerBars.CLOSE == PlayerBars.COUNT - 1, "" + PlayerBars.CLOSE);
        check("[종료] 는 밝기와 같은 줄·오른쪽", near(k[PlayerBars.CLOSE][1], k[PlayerBars.BRIGHT][1])
                && k[PlayerBars.CLOSE][0] > k[PlayerBars.BRIGHT][0], "");

        System.out.println("[잘리지 않는 폭]");
        float minW = 999f;
        for (float[] r : k) minW = Math.min(minW, r[2] / dp);
        check("가장 좁은 단추 85dp 이상 (`+10초`·`밝기 60%`가 들어간다)", minW >= 85f, "" + minW);
        // 12.5sp 모노스페이스 ≈ 글자당 7.5dp — 가장 긴 글자 `⏸ 일시정지`(6자) ≈ 45dp
        check("가장 긴 글자(≈45dp)보다 넓다", minW > 45f + 8f, "" + minW);

        System.out.println("[아래 바 높이 — 영상 자리를 너무 먹지 않게]");
        float bhDp = bh / dp;
        check("380dp 화면에서 190dp 안쪽", bhDp < 190f, "" + bhDp);
        check("620dp 화면의 1/3 미만", bhDp < 620f / 3f, "" + bhDp);
        check("시간·시크바·단추가 모두 들어간다",
                near(bhDp, (5 + 13 + 16 + 4) + 3 * 46 + 2 * 4 + 5), "" + bhDp);

        System.out.println("[시크바 자리]");
        float[] sk = PlayerBars.seek(0f, h - bh, w, dp);
        check("시크바가 아래 바 안", sk[1] >= h - bh - 0.01f && sk[1] + sk[3] <= h + 0.01f, "");
        check("시크바 손가락 자리 16dp", near(sk[3] / dp, 16f), "" + (sk[3] / dp));
        check("시크바 폭이 화면 폭 − 여백", near(sk[2] / dp, w / dp - 10f), "" + (sk[2] / dp));
        check("단추 줄이 시크바 아래", keysTop >= sk[1] + sk[3] - 0.01f, "");

        System.out.println();
        System.out.println("PlayerBars: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
