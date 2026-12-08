package com.hsh.mdir;

/**
 * 상단 툴바의 항목과 패널 배치 기하.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌려 검사한다.
 * (MainActivity 가 이 배열·계산을 그대로 써서 화면을 만들므로 시험이 실제 화면과 어긋나지 않는다.)
 *
 * v1.0.4 툴바 (사용자 최종 확정):
 *   1줄  내장 다운로드 사진 문서 최근 파일 [파일 정보]              … [∨]   ← 늘 보임
 *   2줄  1칸 상·하 좌·우 테마 키보드 노트북                          ← [∨] 로만 펼침
 *   3줄  가- 가+ 글자 N.N 자세히 간단                                 ← 늘 보임
 *   5줄  ! 모든 파일 접근 권한이 꺼져 있습니다 [모든 파일 권한 켜기]    ← 권한이 꺼졌을 때만
 *
 * [파일 정보] 를 켜면 패널 아래·키보드 위에 커서 항목의 아이콘·이름·경로·크기·날짜·권한 창이 붙는다.
 *
 * 1줄과 3줄은 늘 화면에 있고, [∨] 는 1줄 오른쪽 끝에 고정한다.
 * 줄마다 폭이 모자라면 가로로 밀어 눌러 쓸 수 있다(HorizontalScrollView).
 */
final class ToolBar {

    /** 1줄 — 저장소·폴더 이동 + [파일 정보] 토글 (늘 보임). */
    static final String[] TOP = {"내장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"};

    /** 2줄 — 배치·환경. [∨] 내림 버튼으로만 펼친다. */
    static final String[][] MORE = {
            {"1칸", "상·하", "좌·우", "테마", "키보드", "노트북"},
    };

    /** 3줄 — 보기. 이것도 늘 보인다(사용자가 가장 많이 쓴다). */
    static final String[] BOTTOM = {"가-", "가+", "글자", "자세히", "간단"};

    /** 줄 번호 — rowOf 가 돌려주는 값. */
    static final int ROW_TOP = 0;
    static final int ROW_MORE = 1;
    static final int ROW_BOTTOM = 2;
    static final int ROW_PERM = 3;

    /** 간단 보기에서 한 열에 필요한 최소 폭 (dp). */
    static final float MIN_COL_DP = 130f;

    private ToolBar() {
    }

    /** 지금 보이는 툴바 줄 수 — 접힘 2줄(1줄+3줄), 펼침 3줄. */
    static int rows(boolean open) {
        return open ? 3 : 2;
    }

    /** 1줄 오른쪽 고정 버튼의 글자 — 펼치면 접는 표시(▲), 접으면 내림 표시(∨). */
    static String toggleLabel(boolean open) {
        return open ? "\u25B2" : "\u25BC";
    }

    private static boolean in(String[] row, String item) {
        for (String s : row) {
            if (s.equals(item)) return true;
        }
        return false;
    }

    /** 늘 보이는 줄(1줄·3줄)에 이 항목이 있는가. */
    static boolean inFolded(String item) {
        return in(TOP, item) || in(BOTTOM, item);
    }

    /** [∨] 로 펼친 2줄에 이 항목이 있는가. */
    static boolean inDropdown(String item) {
        for (String[] row : MORE) {
            if (in(row, item)) return true;
        }
        return false;
    }

    /** 이 항목이 몇 번째 줄에 있는가 — ROW_TOP / ROW_MORE / ROW_BOTTOM, 없으면 -1. */
    static int rowOf(String item) {
        if (in(TOP, item)) return ROW_TOP;
        if (inDropdown(item)) return ROW_MORE;
        if (in(BOTTOM, item)) return ROW_BOTTOM;
        return -1;
    }

    // ────────────────────────────────────── 패널 배치 (1칸 크게 / 2패널)

    /**
     * 이 패널이 보이는가 — 1칸 크게에서는 활성 패널만 보이고 나머지는 완전히 숨긴다
     * (v1.0.3 은 비활성 패널이 2.6:1 가중치로 화면 아래 25% 를 계속 차지했다).
     */
    static boolean panelVisible(boolean single, int active, int i) {
        return !single || i == active;
    }

    /** 패널 i 의 가중치 — 1칸에서는 보이는 패널 합이 1.0 이 되어 전체를 100% 차지한다. */
    static float panelWeight(boolean single, int active, int i) {
        return panelVisible(single, active, i) ? 1f : 0f;
    }

    /** 두 패널 가운데 구분선 — 1칸에서는 그리지 않는다. */
    static boolean separatorVisible(boolean single) {
        return !single;
    }

    // ────────────────────────────────────── 간단 보기 열 수

    /** 간단 보기에서 이 폭(dp)에 들어가는 열 수 — 최소 2, 최대 4. */
    static int columnsForWidth(float widthDp) {
        int n = (int) (widthDp / MIN_COL_DP);
        if (n < 2) n = 2;
        if (n > 4) n = 4;
        return n;
    }
}
