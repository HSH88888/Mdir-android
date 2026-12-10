package com.hsh.mdir;

/**
 * 동영상이 화면에 놓일 자리 (v1.0.11) — `VideoPlayer` 가 쓰는 순수 자바 부분.
 * 안드로이드에 기대지 않아 JVM 단위 시험(`VideoFitTest`)이 그대로 검사한다.
 *
 * 회전·반접힘으로 화면 크기가 바뀌면 `VideoPlayer` 는 이 함수로 자리를 **처음부터 다시 잰다**
 * (v1.0.10 까지는 이 계산이 `layoutVideo()` 안에 섞여 있어 크기·비율이 바뀔 때 0px·NaN 이
 * 섞이면 TextureView 의 행렬이 깨지며 재생이 멈추거나 강제 종료됐다).
 *
 *   위 바(제목·닫기) 높이 ───────────────  ← topPad 만큼 비운다
 *   ┌──────────────────────────────┐
 *   │            동영상             │  ← 남은 영역(areaH) 안에서 비율·회전에 맞춰 가운데
 *   └──────────────────────────────┘
 *   아래 바(시간·시크바·단추) 높이 ────────  ← botPad 만큼 비운다
 *
 * 돌려주는 값: `{x, y, w, h, areaTop, areaH}` (px) — x·y 는 겹침 판 기준 왼쪽·위.
 * 어느 값도 NaN·무한이 아니고, w·h 는 1px 보다 작지 않다(회전 도중 크기가 0 으로 들어와도 안전).
 */
class VideoFit {

    /** x — 겹침 판 왼쪽에서 떨어진 거리. */
    static final int X = 0;
    /** y — 겹침 판 위에서 떨어진 거리. */
    static final int Y = 1;
    /** 동영상 칸 폭 (회전 전 크기). */
    static final int W = 2;
    /** 동영상 칸 높이 (회전 전 크기). */
    static final int H = 3;
    /** 영상이 놓이는 영역의 위 (px). */
    static final int AREA_TOP = 4;
    /** 영상이 놓이는 영역의 높이 (px). */
    static final int AREA_H = 5;

    private VideoFit() {
    }

    /**
     * @param viewW    겹침 판 폭 (px)
     * @param viewH    겹침 판 높이 (px)
     * @param topPad   위 바 높이 (px)
     * @param botPad   아래 바 높이 (px)
     * @param ratio    {@link PlayerState#RATIO_FIT} …
     * @param videoW   동영상 원본 폭 (모르면 0)
     * @param videoH   동영상 원본 높이 (모르면 0)
     * @param rotation 0·90·180·270
     */
    static float[] place(float viewW, float viewH, float topPad, float botPad,
                         int ratio, int videoW, int videoH, int rotation) {
        float w = viewW > 0f ? viewW : 1f;
        float h = viewH > 0f ? viewH : 1f;
        float top = clampPad(topPad, h);
        float bot = clampPad(botPad, Math.max(0f, h - top));
        float areaH = Math.max(1f, h - top - bot);

        // 영역 안의 사각형 — 비율·회전 규칙은 PlayerState 가 잰다(같은 규칙을 두 곳에 두지 않는다).
        float[] r = PlayerState.rect(ratio, w, areaH, videoW, videoH, rotation);
        boolean side = PhotoFit.sideways(rotation);
        float preW = side ? r[3] : r[2];        // 돌리기 전 칸: 90°면 가로·세로가 뒤바뀐다
        float preH = side ? r[2] : r[3];
        if (!ok(preW) || !ok(preH) || preW < 1f || preH < 1f) {
            preW = w;                           // 잴 수 없으면 영역을 가득 — 0px 로 두지 않는다
            preH = areaH;
        }
        float cx = w / 2f;
        float cy = top + areaH / 2f;
        return new float[]{cx - preW / 2f, cy - preH / 2f, preW, preH, top, areaH};
    }

    /** 여백 — 화면보다 크게 들어와도 화면 밖으로 넘지 않게 자른다. */
    private static float clampPad(float pad, float max) {
        if (!ok(pad) || pad < 0f) return 0f;
        float m = max > 0f ? max : 0f;
        return pad > m ? m : pad;
    }

    /** 유한한 수인가 (NaN·무한 걸러 내기). */
    private static boolean ok(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }
}
