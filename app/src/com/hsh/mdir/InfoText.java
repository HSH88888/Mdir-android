package com.hsh.mdir;

/**
 * [파일 정보] 창의 글자 크기·높이 계산 (v1.0.17) — 목록 글자 크기(`fontSp`)에 맞춰
 * 창 안의 이름·경로·종류·크기·수정·권한·힌트 글자와 가로 창 높이를 함께 키우고 줄인다.
 *
 * v1.0.16 까지는 [가-]/[가+]·핀치가 패널 목록에만 적용되고, 아래(또는 오른쪽) [파일 정보]
 * 창은 11.5sp·10sp·9.5sp·8.5sp 로 박혀 있어 글자 크기를 키워도 혼자 작게 남았다.
 *
 * 배율 = clamp(fontSp / 13.5sp, 0.75, 1.75) — 목록 기본값 13.5sp 가 배율 1 이다.
 * 안드로이드에 기대지 않는 순수 계산이라 JVM 단위 시험({@code InfoTextTest})으로 검사한다.
 */
class InfoText {

    /** 기준 글자 크기 (sp) — 목록 기본값 {@code MainActivity.FONT_SP_DEFAULT} 와 같다. */
    static final float BASE_SP = 13.5f;
    /** 배율 하한 — 9sp(목록 최소)도 0.667 이라 0.75 에서 멈춘다. */
    static final float MIN_SCALE = 0.75f;
    /** 배율 상한 — 27sp(목록 최대)는 2.0 이라 1.75 에서 멈춘다. */
    static final float MAX_SCALE = 1.75f;

    // ── 글자 크기 기준값 (sp, 배율 1 일 때) — v1.0.16 의 값 그대로
    /** 이름 — 노란 줄. */
    static final float NAME_SP = 11.5f;
    /** 경로 — 아래 가로 창에서 한 줄로 보이는 전체 경로. */
    static final float PATH_SP = 10f;
    /** 경로 — 오른쪽 세로 창(여러 줄로 접힌다). */
    static final float PATH_V_SP = 9.5f;
    /** 종류·크기·수정·권한. */
    static final float META_SP = 10f;
    /** 힌트 — `탭 = 사진 크게 보기`. */
    static final float HINT_SP = 8.5f;
    /** 가로 창 아이콘 안 확장자 글자 (APK·ZIP·PDF·DOC) — 아이콘 칸 크기는 그대로라 고정. */
    static final float ICON_LABEL_SP = 8.5f;

    // ── 가로 정보창 높이
    /** 가로 정보창 기준 높이 (dp) — 배율 1. */
    static final int BASE_H_DP = 92;
    /** 높이 배율 하한 — 글자가 작아도 네 줄이 뭉개지지 않게 너무 납작해지지 않는다. */
    static final float H_MIN = 0.85f;
    /** 높이 배율 상한 — 글자가 커도 목록 자리를 지나치게 먹지 않게. */
    static final float H_MAX = 1.5f;

    private InfoText() {
    }

    /** 글자 크기 배율 — {@link #MIN_SCALE}~{@link #MAX_SCALE}. */
    static float scale(float fontSp) {
        float s = fontSp / BASE_SP;
        if (!(s > 0f)) return 1f;           // 0·음수·NaN 방어
        if (s < MIN_SCALE) return MIN_SCALE;
        if (s > MAX_SCALE) return MAX_SCALE;
        return s;
    }

    /** 기준 글자 크기를 지금 목록 글자 크기에 맞춰 키운 값 (sp). */
    static float sp(float baseSp, float fontSp) {
        return baseSp * scale(fontSp);
    }

    /** 가로 정보창 높이 배율 — 글자 배율을 {@link #H_MIN}~{@link #H_MAX} 로 다듬은 값. */
    static float heightScale(float fontSp) {
        float s = scale(fontSp);
        if (s < H_MIN) return H_MIN;
        if (s > H_MAX) return H_MAX;
        return s;
    }

    /** 가로 정보창 높이 (dp) — 네 줄이 겹치지 않게 글자 크기를 따라 늘고 준다. */
    static int heightDp(float fontSp) {
        int h = Math.round(BASE_H_DP * heightScale(fontSp));
        return h < 1 ? 1 : h;
    }

    // ── 가로 정보창 아이콘·줄 간격 (v1.0.33 — 높이를 끌어 키울 수 있게 되었다)

    /** 아이콘 칸 기준 크기 (dp) — 배율 1, 예전 값 그대로. */
    static final int ICON_DP = 76;
    /** 높이를 키웠을 때 아이콘 칸이 커질 수 있는 배수 — 사진은 이만큼 큰 미리보기가 된다. */
    static final float ICON_MAX_SCALE = 1.8f;

    /** 아이콘 칸 기본 크기 (dp) — 글자 배율을 따라간다. */
    static int iconDp(float fontSp) {
        int v = Math.round(ICON_DP * heightScale(fontSp));
        return v < 1 ? 1 : v;
    }

    /** 아이콘 칸 최대 크기 (dp) — 높이를 끌어 키우면 이 크기까지만 커진다. */
    static int iconMaxDp(float fontSp) {
        float s = heightScale(fontSp);
        if (s < 1f) s = 1f;                 // 기본보다 작아도 키운 상자에서는 기본만큼은 보인다
        int v = Math.round(ICON_DP * s * ICON_MAX_SCALE);
        return v < 1 ? 1 : v;
    }

    /**
     * 가로 정보창의 줄 간격 상한 (dp) — 높이를 끌어 키워도 네 줄이 화면 끝까지 벌어지지 않게.
     * (이름 글자 크기의 2.1배 — 기본 높이 92dp 에서 실제로 쓰는 줄 간격과 같다)
     */
    static float lineMaxDp(float fontSp) {
        return Math.round(sp(NAME_SP, fontSp) * 2.1f * 10f) / 10f;
    }
}
