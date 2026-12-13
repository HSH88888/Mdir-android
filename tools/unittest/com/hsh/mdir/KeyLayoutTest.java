package com.hsh.mdir;

/**
 * KeyLayout 단위 시험 — 2줄 도킹 키보드의 자리 (v1.0.9 · v1.0.18).
 *
 * 사용자 확정 배치 (v1.0.18 — 1행 2칸이 [F1 도움말] → [음성 명령]):
 *   1줄 [PgUp] [음성 명령] [F2 이름] [F3 보기] [F5 복사] [Space] [Tab] [▲] [ZIP]
 *   2줄 [PgDn] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [Enter] [◀] [▼] [▶]
 *
 * 이 시험은 그 자리와, [음성 명령] 이 들어오면서 빠진 F1·[..] 이 없는지, 나머지 키가 빠짐없이
 * 한 번씩만 있는지, 두 줄 길이가 같은지(그리기·터치 판정의 전제)를 본다.
 *
 * v1.0.19 — {@link KeyLayout#fit} 이 가용 폭에 맞춰 아홉 칸을 한 화면에 담는지도 본다.
 * 글자 폭은 실제 모노 글꼴(Noto Sans Mono CJK KR, ASCII 0.5em · 한글 1em)로 잰 값을
 * 같은 식으로 다시 계산해 넣는다 — 그래서 화면과 시험이 같은 수로 판단한다.
 */
public class KeyLayoutTest {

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
        System.out.println("[배치 기본]");
        check("두 줄", KeyLayout.rows() == 2, "" + KeyLayout.rows());
        check("한 줄 9칸", KeyLayout.cols() == 9, "" + KeyLayout.cols());
        check("배치가 온전하다 (중복·빈칸 없음)", KeyLayout.isValid(), "");

        System.out.println("[1행 — PgUp · 음성 명령]");
        check("1행 첫 칸 = PgUp", "PGUP".equals(KeyLayout.token(0, 0)), KeyLayout.token(0, 0));
        check("1행 첫 칸 글자 = PgUp", "PgUp".equals(KeyLayout.label(0, 0)), KeyLayout.label(0, 0));
        check("1행 2칸 토큰 = VOICE", "VOICE".equals(KeyLayout.token(0, 1)), KeyLayout.token(0, 1));
        check("1행 2칸 글자 = 음성 명령", "음성 명령".equals(KeyLayout.label(0, 1)), KeyLayout.label(0, 1));
        check("2행 첫 칸 = PgDn", "PGDN".equals(KeyLayout.token(1, 0)), KeyLayout.token(1, 0));
        check("2행 첫 칸 글자 = PgDn", "PgDn".equals(KeyLayout.label(1, 0)), KeyLayout.label(1, 0));
        check("PgUp 은 1행에만", KeyLayout.indexOf("PGUP") == 0, "" + KeyLayout.indexOf("PGUP"));
        check("PgDn 은 2행에만", KeyLayout.indexOf("PGDN") == 100, "" + KeyLayout.indexOf("PGDN"));
        check("VOICE 는 1행 2칸", KeyLayout.indexOf("VOICE") == 1, "" + KeyLayout.indexOf("VOICE"));

        System.out.println("[1행 나머지 — 사용자 확정 순서]");
        String[] row0 = {"PGUP", "VOICE", "F2", "F3", "F5", "SPACE", "TAB", "UP", "ZIP"};
        for (int c = 0; c < row0.length; c++) {
            check("1행 " + (c + 1) + "칸 = " + row0[c],
                    row0[c].equals(KeyLayout.token(0, c)), String.valueOf(KeyLayout.token(0, c)));
        }

        System.out.println("[2행 나머지 — 사용자 확정 순서]");
        String[] row1 = {"PGDN", "F6", "F7", "F8", "F9", "ENTER", "LEFT", "DOWN", "RIGHT"};
        for (int c = 0; c < row1.length; c++) {
            check("2행 " + (c + 1) + "칸 = " + row1[c],
                    row1[c].equals(KeyLayout.token(1, c)), String.valueOf(KeyLayout.token(1, c)));
        }

        System.out.println("[F1 을 뺐다 (도킹 키보드에는 없음)]");
        check("F1 토큰은 없다 (노트북 6행 키보드에만)", KeyLayout.indexOf("F1") < 0, "" + KeyLayout.indexOf("F1"));
        check("[..] (PARENT) 키는 없다", KeyLayout.indexOf("PARENT") < 0, "" + KeyLayout.indexOf("PARENT"));
        check("'..' 글자는 없다", !hasLabel(".."), "");
        check("키는 18개", 2 * KeyLayout.cols() == 18, "" + (2 * KeyLayout.cols()));

        System.out.println("[오른쪽 엄지 구역]");
        check("1행 끝 = ZIP", "ZIP".equals(KeyLayout.token(0, 8)), KeyLayout.token(0, 8));
        check("2행 끝 = ▶", "RIGHT".equals(KeyLayout.token(1, 8)), KeyLayout.token(1, 8));
        check("2행 끝 세 칸 = ◀ ▼ ▶", "LEFT".equals(KeyLayout.token(1, 6))
                && "DOWN".equals(KeyLayout.token(1, 7)), KeyLayout.token(1, 6) + KeyLayout.token(1, 7));
        check("1행 ▲ 는 8번째 칸", "UP".equals(KeyLayout.token(0, 7)), KeyLayout.token(0, 7));

        System.out.println("[글자]");        boolean labels = true;
        for (int r = 0; r < KeyLayout.rows(); r++) {
            for (int c = 0; c < KeyLayout.cols(); c++) {
                String s = KeyLayout.label(r, c);
                if (s == null || s.isEmpty()) labels = false;
            }
        }
        check("모든 칸에 글자", labels, "");
        check("범위 밖은 빈 문자열", "".equals(KeyLayout.token(5, 5))
                && "".equals(KeyLayout.label(-1, 0)), "");

        System.out.println("[한 화면 맞춤 — 가용 폭에 따라 (v1.0.19)]");
        // 글자 폭을 실제 모노 CJK 글꼴 식으로 잰다 (ASCII 0.5em · 그 밖 1em, 11sp 기준).
        float[] base = baseTextW();
        KeyLayout.Fit f411 = KeyLayout.fit(411f, 3f, 1f, base);
        KeyLayout.Fit f380 = KeyLayout.fit(380f, 3f, 1f, base);
        KeyLayout.Fit f300 = KeyLayout.fit(300f, 3f, 1f, base);
        KeyLayout.Fit f280 = KeyLayout.fit(280f, 3f, 1f, base);
        KeyLayout.Fit f800 = KeyLayout.fit(800f, 3f, 1f, base);

        float baseSum = KeyLayout.sumAt(0f, base, 1f) + 30f;
        check("기본(11sp·9dp·38dp)으로는 411dp 에서 넘친다 (예전 증상)", baseSum > 411f,
                "" + baseSum);
        check("411dp — 넘치지 않고 한 화면", !f411.scroll, "scroll=" + f411.scroll);
        check("411dp — 다 더한 폭이 가용 폭 이하", f411.totalW <= 411, "" + f411.totalW);
        check("411dp — 글자를 조금 줄인다 (10.5sp)", f411.fontSp == 10.5f, "" + f411.fontSp);
        check("411dp — 여백도 함께 줄어든다", f411.padDp < KeyLayout.PAD_DP
                && f411.padDp >= KeyLayout.PAD_DP_MIN, "" + f411.padDp);
        check("411dp — 아홉 칸", f411.cols() == 9, "" + f411.cols());
        check("411dp — 칸 폭 합 + 간격 = 가용 폭", Math.abs(sum(f411.colW) + 30f - 411f) < 0.01f,
                "" + (sum(f411.colW) + 30f));
        check("411dp — 칸이 좁아도 글자가 잘리지 않는다", textFits(f411, base), "");

        check("380dp — 한 화면", !f380.scroll && f380.totalW <= 380, "" + f380.totalW);
        check("380dp — 411dp 보다 글자가 작다 (10.0sp)", f380.fontSp == 10.0f
                && f380.fontSp < f411.fontSp, f380.fontSp + " vs " + f411.fontSp);
        check("380dp — 하한보다는 크다", f380.fontSp >= KeyLayout.FONT_SP_MIN, "" + f380.fontSp);
        check("380dp — 칸 폭 합 + 간격 = 가용 폭", Math.abs(sum(f380.colW) + 30f - 380f) < 0.01f,
                "" + (sum(f380.colW) + 30f));

        check("280dp — 하한으로도 못 들어가 가로 스와이프", f280.scroll, "scroll=" + f280.scroll);
        check("280dp — 글자·여백·최소 폭은 하한 그대로", f280.fontSp == KeyLayout.FONT_SP_MIN
                && f280.padDp == KeyLayout.PAD_DP_MIN && f280.colDp == KeyLayout.COL_DP_MIN,
                f280.fontSp + "/" + f280.padDp + "/" + f280.colDp);
        check("280dp — 키를 빼거나 줄이지 않고 폭을 넘긴다", f280.totalW > 280, "" + f280.totalW);
        check("280dp — 칸마다 최소 폭 26dp 이상", minCol(f280) >= 26f - 0.01f, "" + minCol(f280));
        check("300dp — 역시 하한 넘침(스와이프)", f300.scroll, "scroll=" + f300.scroll);

        check("넉넉한 800dp — 기본 글자 11sp 그대로", f800.fontSp == KeyLayout.FONT_SP
                && f800.padDp == KeyLayout.PAD_DP && f800.colDp == KeyLayout.COL_DP, "" + f800.fontSp);
        check("넉넉한 800dp — 남는 폭을 비례해 채운다", Math.abs(f800.totalW - 800) <= 1, "" + f800.totalW);
        check("넓은 화면이 좁은 화면보다 칸이 넓다", f800.colW[0] > f411.colW[0],
                f800.colW[0] + " vs " + f411.colW[0]);
        check("좁아질수록 글자가 작아진다", f411.fontSp > f380.fontSp && f380.fontSp > f280.fontSp,
                f411.fontSp + " > " + f380.fontSp + " > " + f280.fontSp);

        System.out.println("[한 화면 맞춤 — dp 배율]");
        float density = 2.625f;
        KeyLayout.Fit px411 = KeyLayout.fit(411f * density, 3f * density, density, px(base, density));
        check("px 로 재도 같은 글자 크기", px411.fontSp == f411.fontSp, px411.fontSp + " vs " + f411.fontSp);
        check("px 로 재도 한 화면", !px411.scroll && px411.totalW <= 411 * density + 1, "" + px411.totalW);
        check("px 칸 폭은 dp 칸 폭 × 배율", Math.abs(px411.colW[0] - f411.colW[0] * density) < 0.01f,
                px411.colW[0] + " vs " + f411.colW[0] * density);

        System.out.println("[한 화면 맞춤 — 경계]");
        check("가용 폭 0 이면 스와이프(예외 없음)", KeyLayout.fit(0f, 3f, 1f, base).scroll, "");
        check("아주 넓으면 글자를 키우지 않는다 (11sp 상한)",
                KeyLayout.fit(4000f, 3f, 1f, base).fontSp == 11f, "");
        check("줄임 정도 0 = 기본, 1 = 하한", KeyLayout.fontAt(0f) == 11f
                && KeyLayout.fontAt(1f) == 8.8f, KeyLayout.fontAt(0f) + "/" + KeyLayout.fontAt(1f));
        check("칸 최소 폭도 38 → 26dp", KeyLayout.colDpAt(0f) == 38f && KeyLayout.colDpAt(1f) == 26f,
                KeyLayout.colDpAt(0f) + "/" + KeyLayout.colDpAt(1f));

        System.out.println();
        System.out.println("KeyLayout: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    /** 두 줄 가운데 그 열에서 가장 긴 글자를 11sp(ASCII 0.5em · 그 밖 1em)로 잰 폭 (dp). */
    static float[] baseTextW() {
        float[] out = new float[KeyLayout.cols()];
        for (int c = 0; c < out.length; c++) {
            float w = 0f;
            for (int r = 0; r < KeyLayout.rows(); r++) {
                w = Math.max(w, textW(KeyLayout.label(r, c)));
            }
            out[c] = w;
        }
        return out;
    }

    static float textW(String s) {
        float w = 0f;
        for (int i = 0; i < s.length(); i++) {
            w += s.charAt(i) < 0x80 ? 5.5f : 11f;      // 11sp: ASCII 0.5em · 한글 1em
        }
        return w;
    }

    static float[] px(float[] dp, float density) {
        float[] out = new float[dp.length];
        for (int i = 0; i < dp.length; i++) out[i] = dp[i] * density;
        return out;
    }

    static float sum(float[] a) {
        float s = 0f;
        for (float v : a) s += v;
        return s;
    }

    static float minCol(KeyLayout.Fit f) {
        float m = Float.MAX_VALUE;
        for (float v : f.colW) m = Math.min(m, v);
        return m;
    }

    /** 칸마다 (글자 폭 × 글자 배율 + 여백) 이 칸 폭 안에 들어가는가 — 글자가 잘리지 않는지. */
    static boolean textFits(KeyLayout.Fit f, float[] baseDp) {
        for (int i = 0; i < baseDp.length; i++) {
            float text = baseDp[i] * (f.fontSp / KeyLayout.FONT_SP);
            if (text + f.padDp > f.colW[i] + 0.01f) return false;
        }
        return true;
    }

    static boolean hasLabel(String want) {
        for (int r = 0; r < KeyLayout.rows(); r++) {
            for (int c = 0; c < KeyLayout.cols(); c++) {
                if (want.equals(KeyLayout.label(r, c))) return true;
            }
        }
        return false;
    }
}
