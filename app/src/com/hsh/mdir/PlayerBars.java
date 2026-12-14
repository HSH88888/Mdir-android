package com.hsh.mdir;

/**
 * 동영상 플레이어 **아래 제어 바**의 자리 계산 (v1.0.10) — `VideoPlayer` 가 쓰는 순수 자바 부분.
 *
 * v1.0.9 까지는 아래 바 단추가 22dp 높이에 글자 9sp 로 두 줄에 빽빽해 손가락으로 누를 수 없었다.
 * v1.0.10 부터는 단추 높이를 **46dp**(키보드 단추 38dp 보다 큰 손가락 크기)로 키우고,
 * 화면 폭에 따라 한 줄에 놓는 칸 수를 바꾼다 — 접은 화면(380dp)은 4칸씩 3줄,
 * 펼친·가로 화면(600dp 이상)은 6칸씩 2줄이라 어느 쪽도 잘리거나 뭉개지지 않는다.
 *
 *   시간 0:12 / 3:45
 *   ━━━━━●━━━━━━━━━━━━━━━━
 *   [◀ 이전] [⏸ 일시정지] [다음 ▶] [잠금]
 *   [-10초] [+10초] [배속 1.0x] [비율 맞춤]
 *   [회전 0°] [소리 8/15] [밝기 60%] [종료]
 *
 * v1.0.29 — 단추를 11 → **12칸**으로 늘려 맨 끝에 **[종료]** 를 넣었다(사진 뷰어의 [종료] 와 같은 뜻).
 * 칸 수·줄 수는 폭에서 다시 세므로(4칸씩 3줄 / 6칸씩 2줄) 좁은 화면에서도 잘리지 않는다.
 *
 * 자리 계산은 안드로이드에 기대지 않는다 — JVM 단위 시험(`PlayerBarsTest`)이
 * 높이·겹침·바깥으로 나감을 그대로 검사한다.
 */
class PlayerBars {

    /** 단추 한 줄 높이 (dp) — 44~48dp 사이의 손가락 크기. */
    static final float KEY_DP = 46f;
    /** 단추 사이·줄 사이 (dp). */
    static final float GAP_DP = 4f;
    /** 바 좌우·위아래 여백 (dp). */
    static final float PAD_DP = 5f;
    /** 위 바(제목·닫기) 높이 (dp). */
    static final float TOP_DP = 34f;
    /** 시간 글자 한 줄 (dp). */
    static final float TIME_DP = 13f;
    /** 시크바 손가락 자리 높이 (dp) — 그려지는 막대는 이 안 가운데에 얇게. */
    static final float SEEK_DP = 16f;
    /** 한 칸이 이보다 좁으면 글자가 뭉개진다 — 이 폭을 기준으로 칸 수를 줄인다 (dp). */
    static final float MIN_CELL_DP = 88f;
    /** 한 줄 최대 칸 수 — 펼친 화면에서도 이보다 넓히지 않는다. */
    static final int MAX_COLS = 6;
    /** 한 줄 최소 칸 수 — 아주 좁아도 세 칸은 유지한다. */
    static final int MIN_COLS = 3;

    /** 단추 자리 번호 — {@link #keys} 가 이 순서로 돌려준다. */
    static final int PREV = 0;
    static final int PLAY = 1;
    static final int NEXT = 2;
    static final int LOCK = 3;
    static final int BACK10 = 4;
    static final int FWD10 = 5;
    static final int SPEED = 6;
    static final int RATIO = 7;
    static final int ROT = 8;
    static final int VOL = 9;
    static final int BRIGHT = 10;
    /** v1.0.29 — 맨 끝 **[종료]** (사진 뷰어처럼 눈에 띄는 큰 단추). */
    static final int CLOSE = 11;
    static final int COUNT = 12;

    private PlayerBars() {
    }

    /** 한 줄에 놓는 칸 수 — 폭이 넓을수록 많이. */
    static int columns(float width, float dp) {
        float avail = width - PAD_DP * dp * 2f;
        float cell = MIN_CELL_DP * dp;
        float gap = GAP_DP * dp;
        int c = (int) Math.floor((avail + gap) / (cell + gap));
        if (c < MIN_COLS) c = MIN_COLS;
        if (c > MAX_COLS) c = MAX_COLS;
        return c;
    }

    /** 단추 줄 수 — 11개를 칸 수로 나눈 올림. */
    static int rows(float width, float dp) {
        int c = columns(width, dp);
        return (COUNT + c - 1) / c;
    }

    /** 위 바 높이 (px). */
    static float topHeight(float dp) {
        return TOP_DP * dp;
    }

    /** 아래 바 전체 높이 (px) — 시간·시크바·단추 줄 전부. */
    static float bottomHeight(float width, float dp) {
        int rows = rows(width, dp);
        return (PAD_DP * 2f + TIME_DP + SEEK_DP + GAP_DP) * dp
                + rows * KEY_DP * dp
                + (rows - 1) * GAP_DP * dp;
    }

    /** 시크바 손가락 자리 `{x, y, w, h}` — 아래 바 맨 위(시간 줄 아래). */
    static float[] seek(float left, float barTop, float width, float dp) {
        float pad = PAD_DP * dp;
        float y = barTop + (PAD_DP + TIME_DP) * dp;
        return new float[]{left + pad, y, Math.max(0f, width - pad * 2f), SEEK_DP * dp};
    }

    /** 단추 줄이 시작하는 y — 시크바 자리 아래. */
    static float keysTop(float barTop, float dp) {
        return barTop + (PAD_DP + TIME_DP + SEEK_DP + GAP_DP) * dp;
    }

    /**
     * 단추 11개 자리 — `{x, y, w, h}` 씩. `left`·`width` 는 바의 왼쪽·폭,
     * `keysTop` 은 {@link #keysTop} 이 준 첫 줄 y 다. 각 줄은 남는 칸을 그 줄 폭에
     * 고르게 나눠 채운다(마지막 줄이 비어 보이지 않게).
     */
    static float[][] keys(float left, float width, float keysTop, float dp) {
        int cols = columns(width, dp);
        float pad = PAD_DP * dp;
        float gap = GAP_DP * dp;
        float rowH = KEY_DP * dp;
        float avail = Math.max(0f, width - pad * 2f);
        float[][] out = new float[COUNT][4];
        int i = 0;
        int row = 0;
        while (i < COUNT) {
            int n = Math.min(cols, COUNT - i);
            float cell = (avail - gap * (n - 1)) / Math.max(1, n);
            float y = keysTop + row * (rowH + gap);
            float x = left + pad;
            for (int k = 0; k < n; k++) {
                out[i] = new float[]{x, y, Math.max(0f, cell), rowH};
                x += cell + gap;
                i++;
            }
            row++;
        }
        return out;
    }

    /** 그 줄의 칸 수 — 시험·안내에 쓴다. */
    static int[] perRow(float width, float dp) {
        int cols = columns(width, dp);
        int rows = rows(width, dp);
        int[] out = new int[rows];
        int left = COUNT;
        for (int r = 0; r < rows; r++) {
            int n = Math.min(cols, left);
            out[r] = n;
            left -= n;
        }
        return out;
    }
}
