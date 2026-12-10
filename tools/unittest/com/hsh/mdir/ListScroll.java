package com.hsh.mdir;

/**
 * 패널 목록의 스크롤 위치 (v1.0.8) — 손가락 드래그·관성 플링이 쓰는 계산만 모은 순수 자바.
 *
 * `DirPanelView` 는 이 객체에 픽셀 단위 위치를 맡기고, 화면에는 {@link #top}(맨 윗줄 항목 번호)과
 * {@link #off}(그 줄에서 더 밀어 올린 픽셀)만큼 올려서 그린다. 덕분에 한 줄씩 딱딱 끊기지 않고
 * 손가락을 따라 부드럽게 움직인다.
 *
 *   · 자세히 보기: 한 줄에 항목 하나 — 항목 번호가 곧 줄 번호다.
 *   · 간단 보기(다단 열): 항목을 위에서 아래로 채우고 옆 열로 넘어가므로, 화면에 보이는 창은
 *     `top` 부터 `rows × cols` 개다. `top` 이 rows 의 배수가 아니어도 된다 — 손가락 스크롤은
 *     열 경계에 맞추지 않고 흐름 그대로 밀린다.
 *
 * `free` 는 "손가락으로 밀어서 보고 있는 중"이라는 표시다. 이때는 커서가 화면 밖으로 나가도
 * 강제로 되돌리지 않는다 (v1.0.8 요구). 키보드·명령으로 커서를 옮기면 {@link #followCursor} 가
 * 다시 커서를 따라간다.
 */
class ListScroll {

    /** 목록 항목 수. */
    int count;
    /** 화면에 보이는 줄 수. */
    int rows = 1;
    /** 화면에 보이는 열 수 (자세히 보기는 1). */
    int cols = 1;
    /** 한 줄 높이 (px). */
    int rowH = 1;
    /** 화면 맨 윗줄의 항목 번호. */
    int top;
    /** 그 줄에서 더 밀어 올린 픽셀 (0 ≤ off < rowH). */
    float off;
    /** 손가락 스크롤 중 — 커서를 화면에 붙잡지 않는다. */
    boolean free;

    void setCount(int n) {
        count = Math.max(0, n);
        clamp();
    }

    /** 보이는 크기가 바뀌었다 (회전·글자 크기·간단/자세히 전환). */
    void viewport(int rows, int cols, int rowH) {
        this.rows = Math.max(1, rows);
        this.cols = Math.max(1, cols);
        this.rowH = Math.max(1, rowH);
        clamp();
    }

    /** 화면에 한 번에 들어오는 항목 수. */
    int span() {
        return Math.max(1, rows) * Math.max(1, cols);
    }

    /** 맨 윗줄 항목 번호의 최댓값 — 이보다 내려가면 빈 화면이 된다. */
    int maxTop() {
        return Math.max(0, count - span());
    }

    /** 지금 위치를 픽셀로 (top × rowH + off). */
    float px() {
        return top * (float) Math.max(1, rowH) + off;
    }

    /** 밀 수 있는 마지막 픽셀. */
    float maxPx() {
        return maxTop() * (float) Math.max(1, rowH);
    }

    /** 줄 경계에 딱 맞춰 세운다 (커서 따라가기·키보드 이동). */
    void setTop(int t) {
        top = Math.max(0, Math.min(maxTop(), t));
        off = 0f;
    }

    /** 지금 픽셀 위치를 범위 안으로만 붙잡는다 — off 는 그대로 둔다. */
    void clamp() {
        byPixels(px());
    }

    /** 픽셀 위치로 옮긴다 — 범위를 넘으면 끝에서 멈춘다. */
    void byPixels(float p) {
        int rh = Math.max(1, rowH);
        float max = maxPx();
        float v = p;
        if (v < 0f) v = 0f;
        if (v > max) v = max;
        int t = (int) (v / rh);
        if (t > maxTop()) t = maxTop();
        if (t < 0) t = 0;
        float o = v - t * (float) rh;
        if (o < 0f) o = 0f;
        if (o > rh) o = rh;
        top = t;
        off = o;
    }

    /** 손가락이 dy 픽셀 움직였다 (위로 밀면 음수) — 내용은 그 반대로 따라간다. */
    void dragBy(float dy) {
        free = true;
        byPixels(px() - dy);
    }

    /** 키보드·명령으로 커서를 옮겼다 — 커서가 보이게 줄 경계로 맞춘다. */
    void followCursor(int cursor) {
        free = false;
        off = 0f;
        if (count <= 0) {
            top = 0;
            return;
        }
        int c = Math.max(0, Math.min(count - 1, cursor));
        if (c < top) top = c;
        if (c >= top + span()) top = c - span() + 1;
        if (top > maxTop()) top = maxTop();
        if (top < 0) top = 0;
    }

    /** 처음 상태로 — 폴더를 열거나 패널을 바꿀 때. */
    void reset() {
        top = 0;
        off = 0f;
        free = false;
    }

    /** 화면 y(px)가 몇 번째 줄인가 — bodyTop 은 머리줄 아래 첫 줄의 y. */
    int rowAt(float y, int bodyTop) {
        float v = (y - bodyTop + off) / (float) Math.max(1, rowH);
        int r = (int) Math.floor(v);
        if (r < 0) r = 0;
        return r;
    }
}
