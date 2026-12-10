package com.hsh.mdir;

/**
 * 사진 뷰어 아래 **2줄 단추 바**의 자리 계산 (v1.0.10) — `ImagePopup` 이 쓰는 순수 자바 부분.
 *
 * v1.0.9 까지는 아래 바가 한 줄(높이 23dp)에 단추가 몰려 있어 손가락으로 누르기 어렵고
 * `99 / 2906` 같은 위치 글자가 잘렸다. v1.0.10 부터는
 *
 *   1줄  [◀ 이전]        [3 / 12]        [다음 ▶]
 *   2줄  [회전 90°] [고정] [자동맞춤] [자동 5초] [전체]
 *
 * 로 나누고, 단추 높이를 **44dp**(키보드 단추 38dp 보다 큰 손가락 크기)로 키웠다.
 * 위치 칸은 가장 긴 글자(`2906 / 2906`)도 들어가는 폭을 준다 — 숫자가 잘리지 않는다.
 *
 * 자리 계산은 안드로이드에 기대지 않는다 — JVM 단위 시험(`PhotoBarsTest`)이
 * 높이·겹침·바깥으로 나감을 그대로 검사한다.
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

    /** 자리 번호 — {@link #slots} 가 이 순서로 돌려준다. */
    static final int PREV = 0;
    static final int PAGE = 1;
    static final int NEXT = 2;
    static final int ROTATE = 3;
    static final int LOCK = 4;
    static final int AUTOFIT = 5;
    static final int AUTO = 6;
    static final int FULL = 7;
    static final int COUNT = 8;

    /** 1줄 폭 비율 — 이전 / 위치 / 다음 (합 1.0). */
    static final float[] ROW1 = {0.29f, 0.42f, 0.29f};
    /** 2줄 폭 비율 — 회전 / 고정 / 자동맞춤 / 자동 / 전체 (합 1.0). */
    static final float[] ROW2 = {0.21f, 0.185f, 0.245f, 0.18f, 0.18f};

    private PhotoBars() {
    }

    /** 아래 바 전체 높이 (px) — 단추 2줄 + 사이 + 안내 한 줄. */
    static float footH(float dp) {
        return (ROW_DP * 2f + GAP_DP + HINT_DP) * dp;
    }

    /**
     * 단추 8개 자리 — `{x, y, w, h}` 씩. `left`·`top` 은 바의 왼쪽 위, `width` 는 바 폭,
     * `dp` 는 1dp 의 px 값(밀도)이다.
     */
    static float[][] slots(float left, float top, float width, float dp) {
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

        // 2줄 — 회전 / 고정 / 자동맞춤 / 자동 / 전체
        float y = top + rowH + gap;
        x = left + pad;
        float inner2 = Math.max(0f, avail - gap * (ROW2.length - 1));
        for (int i = 0; i < ROW2.length; i++) {
            float w = inner2 * ROW2[i];
            out[ROTATE + i] = new float[]{x, y, w, rowH};
            x += w + gap;
        }
        return out;
    }

    /** 안내 한 줄의 기준선 y — 바 아래 끝에서 조금 위. */
    static float hintBaseline(float left, float top, float dp) {
        return top + footH(dp) - 3f * dp;
    }
}
