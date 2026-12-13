package com.hsh.mdir;

/**
 * SimpleColumns 단위 시험 (v1.0.14) — `간단` 보기 열 수 자동 조절.
 *
 * 사용자 요청을 그대로 검사한다:
 *   · 화면 폭 기준으로 최대 열 수를 고른다 (130dp 한 열, 2~4열).
 *   · 항목 수가 `보이는 줄 수 × (열 - 1)` 이하이면 그 열은 비므로 줄인다
 *     — 예: 18줄·22개면 3열 → 2열.
 *   · 1열에 다 들어가면 1열, 2열에 다 들어가면 2열 (가장 시원하고 안 잘림).
 *   · 3열 이상에서 평균 이름이 한 열 폭을 넘어 대부분 `…` 으로 잘리면 한 단계 줄인다.
 */
public class SimpleColumnsTest {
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
        System.out.println("[화면 폭 → 최대 열 수]");
        check("S25 세로 411dp → 3열", SimpleColumns.byWidth(411f) == 3, "" + SimpleColumns.byWidth(411f));
        check("2패널 절반 205dp → 2열", SimpleColumns.byWidth(205f) == 2, "" + SimpleColumns.byWidth(205f));
        check("아주 좁아도 2열", SimpleColumns.byWidth(120f) == 2, "" + SimpleColumns.byWidth(120f));
        check("아주 넓어도 4열", SimpleColumns.byWidth(1200f) == 4, "" + SimpleColumns.byWidth(1200f));
        check("한 열 폭 = 패널 폭 / 열 수",
                Math.abs(SimpleColumns.colWidth(411f, 3) - 137f) < 0.01f,
                "" + SimpleColumns.colWidth(411f, 3));
        check("열 0 이어도 1로 나눈다", SimpleColumns.colWidth(100f, 0) == 100f,
                "" + SimpleColumns.colWidth(100f, 0));

        System.out.println("[빈 열 방지 — 항목 수가 적으면 열을 줄인다]");
        check("18줄·22개·3열 → 2열 (3열째가 빈다)",
                SimpleColumns.compute(411f, 22, 18) == 2, "" + SimpleColumns.compute(411f, 22, 18));
        check("18줄·36개·3열 → 2열 (3열째가 딱 빈다)",
                SimpleColumns.compute(411f, 36, 18) == 2, "" + SimpleColumns.compute(411f, 36, 18));
        check("18줄·37개·3열 → 3열", SimpleColumns.compute(411f, 37, 18) == 3,
                "" + SimpleColumns.compute(411f, 37, 18));
        check("18줄·18개·3열 → 1열 (2·3열이 빈다)",
                SimpleColumns.compute(411f, 18, 18) == 1, "" + SimpleColumns.compute(411f, 18, 18));
        check("18줄·19개·3열 → 2열 (2열째까지 찬다)",
                SimpleColumns.compute(411f, 19, 18) == 2, "" + SimpleColumns.compute(411f, 19, 18));
        check("18줄·18개·2열 → 1열 (1열에 딱)",
                SimpleColumns.compute(205f, 18, 18) == 1, "" + SimpleColumns.compute(205f, 18, 18));
        check("18줄·10개·3열 → 1열 (1열에 다 들어간다)",
                SimpleColumns.compute(411f, 10, 18) == 1, "" + SimpleColumns.compute(411f, 10, 18));
        check("빈 폴더 → 1열", SimpleColumns.compute(411f, 0, 18) == 1, "" + SimpleColumns.compute(411f, 0, 18));
        check("18줄·100개 → 3열 그대로", SimpleColumns.compute(411f, 100, 18) == 3,
                "" + SimpleColumns.compute(411f, 100, 18));
        check("넓은 화면 4열·많은 항목 → 4열", SimpleColumns.compute(800f, 500, 18) == 4,
                "" + SimpleColumns.compute(800f, 500, 18));
        check("줄 수 0 이어도 터지지 않는다", SimpleColumns.compute(411f, 5, 0) >= 1,
                "" + SimpleColumns.compute(411f, 5, 0));

        System.out.println("[이름 길이 — 3열 이상에서 심하게 잘리면 한 단계]");
        check("3열·이름 200dp > 137dp → 2열",
                SimpleColumns.compute(411f, 100, 18, 200f) == 2,
                "" + SimpleColumns.compute(411f, 100, 18, 200f));
        check("3열·이름 120dp < 137dp → 3열 그대로",
                SimpleColumns.compute(411f, 100, 18, 120f) == 3,
                "" + SimpleColumns.compute(411f, 100, 18, 120f));
        check("2열에서 이름이 넘어도 더 줄이지 않는다 (1열까지는 안 내려간다)",
                SimpleColumns.compute(205f, 100, 18, 500f) == 2,
                "" + SimpleColumns.compute(205f, 100, 18, 500f));
        check("빈 열 규칙이 먼저 — 22개면 이름이 짧아도 2열",
                SimpleColumns.compute(411f, 22, 18, 10f) == 2,
                "" + SimpleColumns.compute(411f, 22, 18, 10f));
        check("4열·이름 김 → 3열 (한 단계만)",
                SimpleColumns.compute(800f, 500, 18, 300f) == 3,
                "" + SimpleColumns.compute(800f, 500, 18, 300f));
        check("이름 0dp(못 쟀다) → 그대로",
                SimpleColumns.compute(411f, 100, 18, 0f) == 3,
                "" + SimpleColumns.compute(411f, 100, 18, 0f));

        System.out.println("[경계 — 최소 1열, 최대 4열]");
        check("항상 1~4열", SimpleColumns.MIN == 1 && SimpleColumns.MAX == 4,
                SimpleColumns.MIN + "~" + SimpleColumns.MAX);
        check("한 열 최소 폭 130dp", Math.abs(SimpleColumns.MIN_COL_DP - 130f) < 0.01f,
                "" + SimpleColumns.MIN_COL_DP);

        System.out.println();
        System.out.println("SimpleColumns: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
