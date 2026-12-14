package com.hsh.mdir;

/**
 * 사진 뷰어 아래 **2줄 단추 바**의 자리 계산 (v1.0.10 → v1.0.31) — `ImagePopup` 이 쓰는 순수 자바 부분.
 *
 * v1.0.9 까지는 아래 바가 한 줄(높이 23dp)에 단추가 몰려 있어 손가락으로 누르기 어렵고
 * `99 / 2906` 같은 위치 글자가 잘렸다. v1.0.10 부터는
 *
 *   1줄  [◀ 이전]        [3 / 12]        [다음 ▶]
 *   2줄  [회전하기] [고정] [자동맞춤] [◀] [자동 넘김 3초] [▶] [전체] [종료]
 *
 * 로 나누고, 단추 높이를 **44dp**(키보드 단추 38dp 보다 큰 손가락 크기)로 키웠다.
 * 위치 칸은 가장 긴 글자(`2906 / 2906`)도 들어가는 폭을 준다 — 숫자가 잘리지 않는다.
 *
 * v1.0.27 — 2줄 맨 오른쪽에 **[종료]** 를 더해 여섯 칸이 됐다. 여섯 칸을 똑같이 나누면
 * `자동맞춤 ON` 같은 긴 글자가 접은 화면(374dp)에서 잘리므로, 2줄 폭은
 * **글자 길이에 비례**해 나눈다({@link #row2Weights}) — 긴 글자는 넓게, `전체`·`종료` 같은
 * 두 글자는 좁게. 그래도 모자라면 `ImagePopup.navKey` 가 글자를 9sp 까지 줄여 맞춘다.
 *
 * v1.0.31 — [자동 꺼짐] 이 **[자동 넘김]** 이 되고, 그 **양옆에 작은 [◀] [▶]** 가 붙어
 * 여덟 칸이 됐다(자동 넘김 간격을 1초씩 조절). 화살표는 글자가 한 글자라 비례로 두면
 * 16dp 남짓으로 너무 좁으므로 **22dp 로 고정**하고({@link #ARROW_MIN_DP}), 남은 폭을
 * 글자 칸 여섯이 글자 길이에 비례해 나눈다 — 겹치지도 넘치지도 않는다.
 *
 * 자리 계산은 안드로이드에 기대지 않는다 — JVM 단위 시험(`PhotoBarsTest`)이
 * 높이·겹침·바깥으로 나감·글자 폭을 그대로 검사한다.
 */
class PhotoBars {

    /** 단추 한 줄 높이 (dp) — 키보드 단추(38dp)보다 큰 44dp. */
    static final float ROW_DP = 44f;
    /** 단추 사이·줄 사이 (dp). */
    static final float GAP_DP = 4f;
    /** 바 좌우 여백 (dp). */
    static final float PAD_DP = 4f;
    /** 맨 아래 안내 한 줄 (dp). */
    static final float HINT_DP = 14f;
    /** v1.0.31 — [◀] · [▶] 는 이보다 좁아지지 않는다 (dp). */
    static final float ARROW_MIN_DP = 22f;

    /** 자리 번호 — {@link #slots} 가 이 순서로 돌려준다. */
    static final int PREV = 0;
    static final int PAGE = 1;
    static final int NEXT = 2;
    static final int ROTATE = 3;
    static final int LOCK = 4;
    static final int AUTOFIT = 5;
    /** v1.0.31 — 자동 넘김 간격을 1초 줄이는 [◀]. */
    static final int AUTO_MINUS = 6;
    static final int AUTO = 7;
    /** v1.0.31 — 자동 넘김 간격을 1초 늘리는 [▶]. */
    static final int AUTO_PLUS = 8;
    static final int FULL = 9;
    /** v1.0.27 — 2줄 맨 오른쪽 [종료]. */
    static final int CLOSE = 10;
    static final int COUNT = 11;

    /** 2줄 단추 수 — 회전하기 · 고정 · 자동맞춤 · ◀ · 자동 넘김 · ▶ · 전체 · 종료. */
    static final int ROW2_COUNT = 8;

    /** 2줄 안에서 [◀]·[▶] 의 자리(0부터) — 최소 폭을 보장하는 칸. */
    private static final int[] ROW2_ARROWS = {AUTO_MINUS - ROTATE, AUTO_PLUS - ROTATE};

    /** 1줄 폭 비율 — 이전 / 위치 / 다음 (합 1.0). */
    static final float[] ROW1 = {0.29f, 0.42f, 0.29f};

    /**
     * 2줄 폭 비율 (글자를 모를 때의 기본값) — 회전하기 / 고정 / 자동맞춤 / ◀ / 자동 넘김 /
     * ▶ / 전체 / 종료.
     * 실제로는 `ImagePopup` 이 지금 글자를 넘겨 {@link #row2Weights} 로 잰 값을 쓴다.
     */
    static final float[] ROW2 = {0.18675f, 0.10643f, 0.18675f, 0.05020f, 0.20683f, 0.05020f, 0.10643f, 0.10643f};

    /** 2줄 기본 글자 — 자리만 잴 때(시험·미리보기) 쓴다. */
    static final String[] ROW2_LABELS = {"회전하기", "고정", "자동맞춤", "\u25C0", "자동 넘김", "\u25B6", "전체", "종료"};

    /**
     * 단추마다 글자 폭에 더해 주는 여백(em) — 좌우 테두리 안쪽 여백(8dp)과 조금의 숨통.
     * 2줄 폭 비율을 잴 때 쓴다.
     */
    static final float KEEP_EM = 0.65f;

    private PhotoBars() {
    }

    /** 아래 바 전체 높이 (px) — 단추 2줄 + 사이 + 안내 한 줄. */
    static float footH(float dp) {
        return (ROW_DP * 2f + GAP_DP + HINT_DP) * dp;
    }

    /** 단추 11개 자리 — 2줄은 기본 글자({@link #ROW2_LABELS}) 기준. */
    static float[][] slots(float left, float top, float width, float dp) {
        return slots(left, top, width, dp, ROW2_LABELS);
    }

    /**
     * 단추 11개 자리 — `{x, y, w, h}` 씩. `left`·`top` 은 바의 왼쪽 위, `width` 는 바 폭,
     * `dp` 는 1dp 의 px 값(밀도), `row2Labels` 는 지금 2줄에 그릴 글자 여덟 개
     * (`자동 넘김 30초`·`고정 ON` 처럼 상태에 따라 길이가 바뀐다)다.
     */
    static float[][] slots(float left, float top, float width, float dp, String[] row2Labels) {
        float pad = PAD_DP * dp;
        float gap = GAP_DP * dp;
        float rowH = ROW_DP * dp;
        float avail = Math.max(0f, width - pad * 2f);
        float[][] out = new float[COUNT][4];

        // 1줄 — 이전 / 위치 / 다음
        float x = left + pad;
        float inner1 = Math.max(0f, avail - gap * (ROW1.length - 1));
        for (int i = 0; i < ROW1.length; i++) {
            float w = inner1 * ROW1[i];
            out[i] = new float[]{x, top, w, rowH};
            x += w + gap;
        }

        // 2줄 — 회전하기 / 고정 / 자동맞춤 / ◀ / 자동 넘김 / ▶ / 전체 / 종료
        //   [◀] [▶] 는 22dp 로 고정하고, 남은 폭을 글자 칸 여섯이 글자 길이에 비례해 나눈다.
        float y = top + rowH + gap;
        x = left + pad;
        float[] share = row2Weights(row2Labels);
        float inner2 = Math.max(0f, avail - gap * (ROW2_COUNT - 1));
        float arrowW = Math.min(ARROW_MIN_DP * dp, inner2 / (float) ROW2_COUNT);
        float textInner = Math.max(0f, inner2 - arrowW * 2f);
        float textShare = 0f;
        for (int i = 0; i < ROW2_COUNT; i++) if (!isArrow(i)) textShare += share[i];
        float[] w = new float[ROW2_COUNT];
        for (int i = 0; i < ROW2_COUNT; i++) {
            w[i] = isArrow(i) ? arrowW
                    : (textShare > 0f ? textInner * share[i] / textShare : 0f);
        }
        for (int i = 0; i < ROW2_COUNT; i++) {
            out[ROTATE + i] = new float[]{x, y, w[i], rowH};
            x += w[i] + gap;
        }
        return out;
    }

    /** 2줄에서 이 자리가 화살표([◀]·[▶])인가 (0부터). */
    private static boolean isArrow(int i) {
        for (int a : ROW2_ARROWS) if (a == i) return true;
        return false;
    }

    /**
     * 2줄 폭 비율 — 글자 폭(em) + {@link #KEEP_EM} 에 비례한다(합 1.0).
     *
     *   `자동 넘김 30초`(7.2em) 는 넓게, `◀`·`▶`(0.6em) 는 좁게 — 여덟 칸을 똑같이 나누면
     *   접은 화면에서 긴 글자만 잘리기 때문이다. 화살표의 최소 폭은 {@link #slots} 가 따로 지킨다.
     */
    static float[] row2Weights(String[] labels) {
        float[] need = new float[ROW2_COUNT];
        float sum = 0f;
        for (int i = 0; i < ROW2_COUNT; i++) {
            String s = (labels != null && i < labels.length && labels[i] != null)
                    ? labels[i] : ROW2_LABELS[i];
            need[i] = emWidth(s) + KEEP_EM;
            sum += need[i];
        }
        float[] out = new float[ROW2_COUNT];
        if (sum <= 0f) {
            System.arraycopy(ROW2, 0, out, 0, ROW2_COUNT);
            return out;
        }
        for (int i = 0; i < ROW2_COUNT; i++) out[i] = need[i] / sum;
        return out;
    }

    /** 글자 폭을 모노스페이스 칸(em)으로 센 값 — 한글 1 · 숫자·영문 0.6 · 빈칸 0.5. */
    static float emWidth(String s) {
        if (s == null) return 0f;
        float w = 0f;
        for (int i = 0; i < s.length(); i++) w += charEm(s.charAt(i));
        return w;
    }

    /** 한 글자의 폭(em) — 한글·한자·전각은 1, 그 밖(숫자·영문·`°`·`·`·`◀`)은 0.6. */
    static float charEm(char ch) {
        if (ch == ' ') return 0.5f;
        boolean wide = (ch >= 0xAC00 && ch <= 0xD7A3)      // 한글 음절
                || (ch >= 0x3131 && ch <= 0x318E)           // 한글 자모
                || (ch >= 0x4E00 && ch <= 0x9FFF)           // 한자
                || (ch >= 0xFF01 && ch <= 0xFF60);          // 전각 기호
        return wide ? 1f : 0.6f;
    }

    /** 안내 한 줄의 기준선 y — 바 아래 끝에서 조금 위. */
    static float hintBaseline(float left, float top, float dp) {
        return top + footH(dp) - 3f * dp;
    }
}
