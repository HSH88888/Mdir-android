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
}
