package com.hsh.mdir;

/**
 * PhotoBars 단위 시험 — 사진 뷰어 아래 2줄 단추 바 (v1.0.10 · v1.0.27 · v1.0.31).
 *
 * 사용자 요청: "하단 버튼 크기 대폭 확대 — 2줄로 나누고 키보드 버튼 수준(42~46dp 이상)으로,
 * 숫자(`99 / 2906`)가 절대 잘리지 않게." 이 시험은 자리 계산이 그 약속을 지키는지 본다.
 *
 * v1.0.27 사용자 요청: "2줄 맨 오른쪽에 [종료] 를 더해라. 여섯 칸이 되어도 접은 화면(374dp)에서
 * 글자가 잘리거나 겹치지 않게 균등/적절히 배분해라." → 2줄 폭은 글자 길이에 비례하는지,
 * 각 칸이 자기 글자를 담을 수 있는지를 본다.
 *
 * v1.0.31 사용자 요청: "[자동 꺼짐] 을 [자동 넘김] 으로, 양옆에 작은 [◀] [▶] 를 붙여 1초씩
 * 조절, 2줄 폭에 잘리지 않게." → 여덟 칸이 겹치지 않고, 화살표가 22dp 이상이며,
 * 가장 긴 글자(`자동 넘김 30초`)까지 366dp 창에서 9sp 이상으로 들어가는지 본다.
 */
public class PhotoBarsTest {

    static int pass = 0, fail = 0;

    /** 2줄에 그릴 수 있는 가장 긴 글자 조합 (v1.0.31). */
    static final String[] WIDEST = {
            "회전하기", "고정 ON", "자동맞춤 ON", "\u25C0", "자동 넘김 30초", "\u25B6", "전체", "종료"};

    static final int[] ROW2 = {PhotoBars.ROTATE, PhotoBars.LOCK, PhotoBars.AUTOFIT,
            PhotoBars.AUTO_MINUS, PhotoBars.AUTO, PhotoBars.AUTO_PLUS, PhotoBars.FULL, PhotoBars.CLOSE};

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

    /** 두 사각형이 겹치는가 (맞닿는 것은 겹침이 아니다). */
    static boolean overlap(float[] a, float[] b) {
        float ax2 = a[0] + a[2], ay2 = a[1] + a[3];
        float bx2 = b[0] + b[2], by2 = b[1] + b[3];
        return a[0] < bx2 - 0.01f && b[0] < ax2 - 0.01f
                && a[1] < by2 - 0.01f && b[1] < ay2 - 0.01f;
    }

    /** 이 칸이 글자를 그 크기(sp)로 담을 수 있는가 (단추 안쪽 여백 8dp 를 뺀 폭 기준). */
    static boolean holdsAt(float[] slot, float dp, String label, float sp) {
        float text = PhotoBars.emWidth(label) * sp * dp;
        return slot[2] >= text + 8f * dp - 0.01f;
    }

    /** 이 칸에서 글자가 쓸 수 있는 가장 큰 크기(sp) — navKey 는 9sp 아래로는 줄이지 않는다. */
    static float fitSp(float[] slot, float dp, String label) {
        float em = Math.max(0.001f, PhotoBars.emWidth(label));
        return (slot[2] - 8f * dp) / (em * dp);
    }

    public static void main(String[] args) {
        System.out.println("[바 높이 — 2줄 44dp + 안내 한 줄]");
        check("1dp=1px 일 때 106px", near(PhotoBars.footH(1f), 106f), "" + PhotoBars.footH(1f));
        check("밀도 2.75 → 291.5px", near(PhotoBars.footH(2.75f), 291.5f), "" + PhotoBars.footH(2.75f));
        check("단추 줄 높이가 42dp 이상", PhotoBars.ROW_DP >= 42f, "" + PhotoBars.ROW_DP);
        check("단추 줄 높이가 46dp 이하", PhotoBars.ROW_DP <= 46f, "" + PhotoBars.ROW_DP);

        // 접은 폴드8 화면 374dp — v1.0.24 부터 창이 화면 끝까지라 창 폭 ≈ 366dp
        float dp = 2.75f;                       // 폴드8 접은 화면 밀도
        float left = 100f;
        float top = 300f;
        float width = 366f * dp;                // 창 폭 366dp → px
        float[][] s = PhotoBars.slots(left, top, width, dp);

        System.out.println("[자리 — 11개, 두 줄 (2줄 여덟 칸)]");
        check("자리 11개", s.length == PhotoBars.COUNT, "" + s.length);
        check("2줄 단추 8개", PhotoBars.ROW2_COUNT == 8 && PhotoBars.COUNT == 11, "");
        check("2줄 맨 끝 자리가 [종료]", PhotoBars.CLOSE == PhotoBars.FULL + 1, "" + PhotoBars.CLOSE);
        check("[◀] [▶] 가 [자동 넘김] 양옆", PhotoBars.AUTO_MINUS + 1 == PhotoBars.AUTO
                && PhotoBars.AUTO + 1 == PhotoBars.AUTO_PLUS, "");
        boolean allIn = true;
        boolean allTall = true;
        for (float[] r : s) {
            if (r[0] < left - 0.01f || r[0] + r[2] > left + width + 0.01f) allIn = false;
            if (r[3] < 42f * dp) allTall = false;
        }
        check("모두 창 안에 있다", allIn, "");
        check("모두 42dp 이상 — 손가락 크기", allTall, "");
        check("1줄 높이 44dp", near(s[PhotoBars.PREV][3], 44f * dp), "" + s[PhotoBars.PREV][3]);

        float row1Y = s[PhotoBars.PREV][1];
        float row2Y = s[PhotoBars.ROTATE][1];
        check("1줄·2줄이 위아래로 나뉜다", near(row2Y - row1Y, (44f + 4f) * dp), (row2Y - row1Y) + "");
        check("1줄 세 단추가 같은 높이",
                near(s[PhotoBars.PREV][1], s[PhotoBars.NEXT][1])
                        && near(s[PhotoBars.PAGE][1], row1Y), "");
        boolean sameRow = true;
        for (int i : ROW2) if (!near(s[i][1], row2Y)) sameRow = false;
        check("2줄 여덟 단추가 같은 높이", sameRow, "");

        System.out.println("[겹침 없음 · 순서]");
        boolean anyOverlap = false;
        for (int i = 0; i < s.length; i++) {
            for (int j = i + 1; j < s.length; j++) {
                if (overlap(s[i], s[j])) anyOverlap = true;
            }
        }
        check("어느 두 단추도 겹치지 않는다", !anyOverlap, "");
        check("1줄 순서 이전 → 위치 → 다음",
                s[PhotoBars.PREV][0] < s[PhotoBars.PAGE][0]
                        && s[PhotoBars.PAGE][0] < s[PhotoBars.NEXT][0], "");
        boolean ordered = true;
        for (int i = 1; i < ROW2.length; i++) {
            if (!(s[ROW2[i - 1]][0] < s[ROW2[i]][0])) ordered = false;
        }
        check("2줄 순서 회전하기 → 고정 → 자동맞춤 → ◀ → 자동 넘김 → ▶ → 전체 → 종료", ordered, "");
        check("1줄 끝이 바 오른쪽 여백에 맞는다",
                near(s[PhotoBars.NEXT][0] + s[PhotoBars.NEXT][2], left + width - 4f * dp), "");
        check("2줄 끝([종료])이 바 오른쪽 여백에 맞는다",
                near(s[PhotoBars.CLOSE][0] + s[PhotoBars.CLOSE][2], left + width - 4f * dp), "");

        System.out.println("[숫자가 잘리지 않는 위치 칸]");
        float pageW = s[PhotoBars.PAGE][2] / dp;
        check("위치 칸 130dp 이상 (긴 숫자 자리)", pageW >= 130f, "" + pageW);
        check("위치 칸이 1줄에서 가장 넓다",
                s[PhotoBars.PAGE][2] > s[PhotoBars.PREV][2] && s[PhotoBars.PAGE][2] > s[PhotoBars.NEXT][2],
                pageW + " vs " + (s[PhotoBars.PREV][2] / dp));
        // 13sp 모노스페이스 글자 폭 ≈ 13 × 0.6 = 7.8dp — `2906 / 2906` 11자 ≈ 86dp
        check("`2906 / 2906`(≈86dp)가 여유 있게 들어간다", pageW > 86f + 8f, "" + pageW);

        System.out.println("[2줄 여덟 칸 — 글자 길이에 비례, 화살표는 최소 폭 (v1.0.31)]");
        check("자리 폭이 글자 길이를 따른다 — `자동 넘김` > `고정`",
                s[PhotoBars.AUTO][2] > s[PhotoBars.LOCK][2] + 8f * dp,
                (s[PhotoBars.AUTO][2] / dp) + " vs " + (s[PhotoBars.LOCK][2] / dp));
        check("두 글자 단추(`전체`·`종료`)는 짧게", s[PhotoBars.CLOSE][2] < s[PhotoBars.ROTATE][2], "");
        check("[◀]·[▶] 는 최소 22dp — 누를 수 있는 폭",
                s[PhotoBars.AUTO_MINUS][2] / dp >= PhotoBars.ARROW_MIN_DP - 0.01f
                        && s[PhotoBars.AUTO_PLUS][2] / dp >= PhotoBars.ARROW_MIN_DP - 0.01f,
                (s[PhotoBars.AUTO_MINUS][2] / dp) + " / " + (s[PhotoBars.AUTO_PLUS][2] / dp));
        float minText = 999f;
        for (int i : ROW2) {
            if (i == PhotoBars.AUTO_MINUS || i == PhotoBars.AUTO_PLUS) continue;
            minText = Math.min(minText, s[i][2] / dp);
        }
        check("글자 칸은 모두 29dp 이상", minText >= 29f, "" + minText);

        boolean fits = true;
        StringBuilder bad = new StringBuilder();
        for (int k = 0; k < ROW2.length; k++) {
            float sp = fitSp(s[ROW2[k]], dp, PhotoBars.ROW2_LABELS[k]);
            if (sp < 9f) {
                fits = false;
                bad.append(' ').append(PhotoBars.ROW2_LABELS[k]);
            }
        }
        check("366dp 창 — 기본 글자 여덟 개가 9sp 이상으로 다 들어간다", fits, bad.toString());

        // 가장 긴 글자 상태 — 회전하기 · 고정 ON · 자동맞춤 ON · ◀ · 자동 넘김 30초 · ▶ · 전체 · 종료
        float[][] ws = PhotoBars.slots(left, top, width, dp, WIDEST);
        StringBuilder badWide = new StringBuilder();
        float worstSp = 99f;
        for (int k = 0; k < ROW2.length; k++) {
            float sp = fitSp(ws[ROW2[k]], dp, WIDEST[k]);
            worstSp = Math.min(worstSp, sp);
            if (sp < 9f) badWide.append(' ').append(WIDEST[k]);
        }
        check("가장 긴 글자(`자동 넘김 30초`·`고정 ON`)도 366dp 에서 9sp 이상", badWide.length() == 0,
                badWide.toString() + " 최소 " + worstSp + "sp");
        float[][] ws411 = PhotoBars.slots(0f, 0f, 411f, 1f, WIDEST);
        float worst411 = 99f;
        for (int k = 0; k < ROW2.length; k++) {
            worst411 = Math.min(worst411, fitSp(ws411[ROW2[k]], 1f, WIDEST[k]));
        }
        check("가장 긴 상태라도 S25 폭 411dp 에서는 11sp 이상", worst411 >= 11f, "" + worst411);
        check("긴 글자 상태에서도 오른쪽 끝이 여백에 맞는다",
                near(ws[PhotoBars.CLOSE][0] + ws[PhotoBars.CLOSE][2], left + width - 4f * dp), "");
        check("긴 글자 상태에서도 겹치지 않는다",
                !overlap(ws[PhotoBars.FULL], ws[PhotoBars.CLOSE])
                        && !overlap(ws[PhotoBars.AUTO_MINUS], ws[PhotoBars.AUTO])
                        && !overlap(ws[PhotoBars.AUTO], ws[PhotoBars.AUTO_PLUS]), "");

        System.out.println("[글자 폭 재기 — 모노스페이스 칸(em)]");
        check("한글은 1em", near(PhotoBars.emWidth("종료"), 2f), "" + PhotoBars.emWidth("종료"));
        check("숫자·영문은 0.6em", near(PhotoBars.emWidth("270"), 1.8f), "" + PhotoBars.emWidth("270"));
        check("빈칸은 0.5em", near(PhotoBars.emWidth(" "), 0.5f), "" + PhotoBars.emWidth(" "));
        check("`회전 270°` = 2 + 0.5 + 1.8 + 0.6",
                near(PhotoBars.emWidth("회전 270\u00B0"), 4.9f), "" + PhotoBars.emWidth("회전 270\u00B0"));
        check("`자동 넘김 30초` = 2+0.5+2+0.5+1.2+1", near(PhotoBars.emWidth("자동 넘김 30초"), 7.2f),
                "" + PhotoBars.emWidth("자동 넘김 30초"));
        check("`회전하기` = 4em", near(PhotoBars.emWidth("회전하기"), 4f), "" + PhotoBars.emWidth("회전하기"));
        float[] w = PhotoBars.row2Weights(null);
        float sum = 0f;
        for (float v : w) sum += v;
        check("여덟 비율의 합이 1.0", near(sum, 1f), "" + sum);
        check("기본값과 같은 비율", near(w[0], PhotoBars.ROW2[0]) && near(w[7], PhotoBars.ROW2[7]), "");
        float[] wNull = PhotoBars.row2Weights(new String[]{null, null, null, null, null, null, null, null});
        check("비어 있는 글자는 기본 글자로 잰다", near(wNull[0], PhotoBars.ROW2[0])
                && near(wNull[7], PhotoBars.ROW2[7]), "" + wNull[7]);

        System.out.println("[아주 좁은·아주 넓은 창]");
        float[][] narrow = PhotoBars.slots(0f, 0f, 240f, 1f);
        boolean narrowOk = true;
        for (float[] r : narrow) {
            if (r[0] < -0.01f || r[0] + r[2] > 240.01f || r[2] <= 0f) narrowOk = false;
        }
        check("240dp 창에서도 자리가 창 안", narrowOk, "");
        float[][] wide = PhotoBars.slots(0f, 0f, 660f, 1f);
        check("660dp 창에서도 순서 유지",
                wide[PhotoBars.PREV][0] < wide[PhotoBars.NEXT][0]
                        && wide[PhotoBars.ROTATE][0] < wide[PhotoBars.FULL][0]
                        && wide[PhotoBars.FULL][0] < wide[PhotoBars.CLOSE][0], "");
        check("안내 줄 기준선이 바 안쪽", PhotoBars.hintBaseline(0f, 0f, 2f) < PhotoBars.footH(2f), "");

        System.out.println();
        System.out.println("PhotoBars: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
