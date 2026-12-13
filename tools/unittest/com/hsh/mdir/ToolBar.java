package com.hsh.mdir;

/**
 * 상단 툴바의 항목과 패널 배치 기하.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌려 검사한다.
 * (MainActivity 가 이 배열·계산을 그대로 써서 화면을 만들므로 시험이 실제 화면과 어긋나지 않는다.)
 *
 * v1.0.6 툴바 — 화면 가로 폭에 맞춰 스스로 줄을 바꾼다(FlowRow).
 *   내장 외장 다운로드 사진 문서 최근 파일 파일 정보  /  1칸 상·하 좌·우 테마 키보드 노트북  /  가- 가+ 글자 N.N 자세히 간단
 *   를 한 줄기로 놓고, 폭이 넓으면(펼친 화면·가로) 1~2줄로 위쪽부터 채우고,
 *   폭이 좁으면(접힘·세로) 2~3줄로 자연스럽게 내려간다. [∨] 는 첫 줄 오른쪽 끝에 고정한다.
 *
 *   · [∨] / [▲] — 가운데 배치·환경 항목(1칸 상·하 좌·우 테마 키보드 노트북)을 빼거나 넣는다.
 *     빼면 그만큼 줄이 줄어 목록이 넓어진다(v1.0.4 의 접힘과 같은 뜻).
 *   · 권한 안내 줄은 권한이 꺼졌을 때만 흐름 아래에 따로 붙는다.
 *
 * v1.0.9 툴바 — [자세히][간단] 옆에 **[아이콘 ▾]**(격자 보기·열 수 선택)과 **[연결]**(확장자별
 * 연결 프로그램 다시 정하기)을 더했다. 둘 다 늘 보이는 보기 줄에 있다.
 *
 * v1.0.14 툴바 — [아이콘] 창을 없애고 바로 켜고 끈다.
 *   · [아이콘] 을 누르면 목록 ↔ 아이콘 보기가 **바로** 바뀐다(예전엔 화면 가운데 큰 열 수 창).
 *   · 바로 옆에 **[아-] · [아+]** 를 두어 열 수를 즉석에서 바꾸고, [연결] 은 그 오른쪽에 둔다.
 *     아- = 타일 크게(8→6→5→4→3→2), 아+ = 타일 작게(2→3→4→5→6→8).
 *
 * v1.0.15 툴바 — 보기 줄 맨 끝에 **[🎤]** (말로 찾기·실행)를 더했다.
 *   · 글리프 하나짜리 좁은 단추(26dp)라, 갤럭시 S25 세로(405dp)에서도 툴바가 2줄 그대로다.
 *
 * v1.0.18 툴바 — 사용자 확정안대로 단추를 정리했다.
 *   · **[글자]** 표시(`글자 9.0`)를 없앴다 — 크기는 [가-]/[가+] 로 바꾸고 지금 값은 맨 아래
 *     상태줄(`자세히 글자 9.0`)에 그대로 나온다. 그만큼 보기 줄이 짧아졌다.
 *   · **[연결]** 을 보기 줄에서 1줄 맨 끝(`최근 파일` 바로 뒤)으로 올렸다 — 저장소 단추들과 함께.
 *   · **[가-] [가+] [아-] [아+]** 를 [아이콘] 옆 한 묶음으로 모았다.
 *   · **[🎤] 음성** 은 상단 툴바에서 빼고 **아래 도킹 키보드의 [음성 명령] 키** 로 옮겼다
 *     (`KeyLayout` 1행 2칸, v1.0.18).
 *
 *   1줄: 내장 외장 다운로드 사진 문서 최근 파일 연결 파일 정보
 *   보기 줄: 자세히 간단 아이콘 가- 가+ 아- 아+
 *   [∨] 안: 미디어 8칸 + 1칸 상·하 좌·우 테마 키보드 노트북 버튼 설정
 *
 * v1.0.19 툴바 — [∨] 안 배치·환경 줄 끝에 **[순서 변경]** 을 더했다([버튼 설정] 바로 뒤).
 *   · 누르면 도스 창이 열려 [▲]·[▼] 로 단추 차례를 한 칸씩 바꾼다(`BarOrderDialog`).
 *   · 바뀐 차례는 `bar_order` 에 저장되고(빠진 단추는 기본 차례대로 병합),
 *     {@link #flowItems(boolean, java.util.Set, String[])} 가 그 차례대로 흐름을 만든다.
 *     접었을 때는 [∨] 안 항목이 빠지므로 남은 항목끼리의 사용자 차례만 지킨다.
 *   · [버튼 설정] 처럼 숨기기 대상에서 빠져 늘 접근할 수 있다.
 *
 * [파일 정보] 를 켜면 폭이 좁을 때는 패널 아래·키보드 위에 한 줄 상자로,
 * 폭이 충분할 때(v1.0.6)는 목록 오른쪽 세로 패널로 커서 항목의 아이콘·이름·경로·크기·날짜·권한을 보여 준다.
 *
 * v1.0.12 툴바 — 사진·음악·영상 기능을 더했다.
 *   · 늘 보이는 1·3줄은 v1.0.11 그대로 둔다(그가 맞춰 둔 2줄 배치를 건드리지 않으려고).
 *   · [∨] 안에 미디어 8칸(사진파일·사진폴더·음악·음악파일·음악폴더·영상·영상파일·영상폴더)을
 *     한 줄 더 두고, 배치·환경 줄 끝에 [버튼 설정]을 넣었다(사진 바로 가기는 1줄에 그대로 있다).
 *   · [버튼 설정] 창에서 항목마다 켜고 끌 수 있어, `hidden` 에 든 이름은 흐름에서 빠진다.
 */
final class ToolBar {

    /** [버튼 설정] — 자신은 숨길 수 없다(끄면 다시 켤 길이 없어지므로). MORE 초기화보다 먼저 선언한다. */
    static final String SETUP = "버튼 설정";

    /**
     * [순서 변경] (v1.0.19) — 툴바 단추의 차례를 [▲]·[▼] 로 바꾸는 도스 창을 연다.
     * [버튼 설정] 바로 옆에 두고, 그와 마찬가지로 숨기기 대상에서 빠져 늘 접근할 수 있다.
     */
    static final String ORDER = "순서 변경";

    /** 1줄 — 저장소·폴더 이동 + 사진 바로 가기 + [연결] + [파일 정보] 토글 (늘 보임).
     *  v1.0.18 — [연결] 을 보기 줄에서 여기, `최근 파일` 바로 뒤로 올렸다. */
    static final String[] TOP = {"내장", "외장", "다운로드", "사진", "문서", "최근 파일", "연결", "파일 정보"};

    /** [∨] 안 1줄 — 미디어 바로 가기와 파일·폴더 목록 (v1.0.12). */
    static final String[] MEDIA = {"사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더"};

    /** [∨] 내림 버튼으로 넣고 빼는 줄들 — 미디어, 그리고 배치·환경 + [버튼 설정] + [순서 변경]. */
    static final String[][] MORE = {
            MEDIA,
            {"1칸", "상·하", "좌·우", "테마", "키보드", "노트북", SETUP, ORDER},
    };

    /** 항목마다의 최소 폭 (dp) — 한글 두 자짜리 단추도 눌리게 34dp.
     *  (Dos.barButton 이 이 값으로 setMinimumWidth 를 하고, 시험도 같은 값을 쓴다.) */
    static final int MIN_WIDTH_DP = 34;

    /** 3줄 — 보기. 이것도 늘 보인다(사용자가 가장 많이 쓴다).
     *  v1.0.18 — [글자] 표시와 [🎤] 음성, [연결] 을 뺐다. [아이콘] 옆에 [가-][가+][아-][아+] 를 모았다. */
    static final String[] BOTTOM = {"자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"};

    /** 항목 사이 간격 (dp) — MainActivity.barLp 의 rightMargin 과 같다. */
    static final float GAP_DP = 3f;

    /** 줄 번호 — rowOf 가 돌려주는 값(v1.0.6 은 흐름 배치라 참고용). */
    static final int ROW_TOP = 0;
    static final int ROW_MORE = 1;
    static final int ROW_BOTTOM = 2;
    static final int ROW_PERM = 3;

    /** 간단 보기에서 한 열에 필요한 최소 폭 (dp) — 계산은 {@link SimpleColumns}. */
    static final float MIN_COL_DP = SimpleColumns.MIN_COL_DP;

    // ────────────────────────────────────── [파일 정보] 오른쪽 세로 패널 (v1.0.6)

    /** 이 폭(dp) 이상이면 [파일 정보]를 오른쪽 세로 패널로 옮긴다 — 펼친 폴드·가로 화면. */
    static final float INFO_SIDE_MIN_DP = 560f;
    /** 오른쪽 세로 패널 폭의 기본 비율 — 화면 가로 폭의 약 34%. */
    static final float INFO_SIDE_RATIO = 0.34f;
    /** 오른쪽 세로 패널 폭의 하한·상한 (dp) — v1.0.15. */
    static final int INFO_SIDE_MIN_WIDTH_DP = 240;
    static final int INFO_SIDE_MAX_WIDTH_DP = 300;
    /** 접었을 때 남는 손잡이 폭 (dp) — 접기/펼치기 단추만 남는다. */
    static final int INFO_RAIL_DP = 26;

    private ToolBar() {
    }

    /**
     * 흐름에 놓이는 항목 순서 — 늘 보이는 1줄·3줄, 펼쳤으면 그 사이에 가운데 줄.
     * (폭에 따라 실제 줄 나눔은 {@link #rowOfItems} 가 정한다.)
     */
    static String[] flowItems(boolean open) {
        return flowItems(open, null);
    }

    /**
     * [버튼 설정] 에서 끈 항목(`hidden`)을 빼고 흐름 순서를 만든다.
     * `hidden` 이 null 이거나 비었으면 모든 항목이 나온다. [버튼 설정] 자신은 늘 남는다.
     */
    static String[] flowItems(boolean open, java.util.Set<String> hidden) {
        int more = 0;
        if (open) {
            for (String[] row : MORE) more += row.length;
        }
        String[] all = new String[TOP.length + more + BOTTOM.length];
        int n = 0;
        for (String s : TOP) all[n++] = s;
        if (open) {
            for (String[] row : MORE) {
                for (String s : row) all[n++] = s;
            }
        }
        for (String s : BOTTOM) all[n++] = s;
        if (hidden == null || hidden.isEmpty()) return all;
        int keep = 0;
        for (String s : all) {
            if (!isHidden(hidden, s)) keep++;
        }
        String[] out = new String[keep];
        int k = 0;
        for (String s : all) {
            if (!isHidden(hidden, s)) out[k++] = s;
        }
        return out;
    }

    /** 이 항목을 [버튼 설정] 에서 껐는가 ([버튼 설정] 자신은 늘 켜짐). */
    static boolean isHidden(java.util.Set<String> hidden, String item) {
        if (hidden == null || SETUP.equals(item) || ORDER.equals(item)) return false;
        return hidden.contains(item);
    }

    /**
     * 기본 순서 — 모든 단추를 한 줄기로 늘어놓은 차례 (v1.0.19).
     * 1줄 → (∨ 안) 미디어 · 배치·환경 · [버튼 설정] · [순서 변경] → 보기 줄.
     * [순서 변경] 창이 이 차례에서 출발하고, {@link BarPrefs#normalizeOrder} 가 빠진 단추를
     * 이 차례대로 채워 넣는다.
     */
    static String[] defaultOrder() {
        int more = 0;
        for (String[] row : MORE) more += row.length;
        String[] all = new String[TOP.length + more + BOTTOM.length];
        int n = 0;
        for (String s : TOP) all[n++] = s;
        for (String[] row : MORE) {
            for (String s : row) all[n++] = s;
        }
        for (String s : BOTTOM) all[n++] = s;
        return all;
    }

    /**
     * 사용자가 정한 차례대로 흐름을 만든다 (v1.0.19).
     *
     * 접었을 때는 [∨] 안 항목이 빠지므로, 남은 항목끼리의 사용자 차례만 유지한다.
     * `customOrder` 가 null/빈 값이면 기본 차례 그대로.
     */
    static String[] flowItems(boolean open, java.util.Set<String> hidden, String[] customOrder) {
        String[] all = flowItems(open, hidden);
        if (customOrder == null || customOrder.length == 0) return all;
        final String[] order = customOrder;
        String[] out = all.clone();
        // 안정 정렬 — 사용자 차례에 없는 항목은 뒤에 기본 차례대로 남는다.
        java.util.Arrays.sort(out, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                int ia = indexIn(order, a);
                int ib = indexIn(order, b);
                return ia - ib;
            }
        });
        return out;
    }

    /** 이 항목이 사용자 차례에서 몇 번째인가 — 없으면 아주 큰 값(맨 뒤). */
    static int indexIn(String[] order, String item) {
        if (order == null) return Integer.MAX_VALUE;
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(item)) return i;
        }
        return Integer.MAX_VALUE;
    }

    /** 늘 보이는 흐름(접힘)에 이 항목이 있는가. */
    static boolean inFolded(String item) {
        return in(TOP, item) || in(BOTTOM, item);
    }

    /** [∨] 로 펼친 가운데 줄에 이 항목이 있는가. */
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

    /** [∨] 오른쪽 고정 버튼의 글자 — 펼치면 접는 표시(▲), 접으면 펼침 표시(∨). */
    static String toggleLabel(boolean open) {
        return open ? "\u25B2" : "\u25BC";
    }

    private static boolean in(String[] row, String item) {
        for (String s : row) {
            if (s.equals(item)) return true;
        }
        return false;
    }

    // ────────────────────────────────────── 자동 줄바꿈 (v1.0.6)

    /**
     * 항목 폭들을 왼쪽부터 gap 간격으로 채우고, 폭을 넘으면 다음 줄로 내린다.
     *
     * @param widths  항목마다 잰 폭 (px)
     * @param gap     항목 사이 간격 (px)
     * @param avail   한 줄에 쓸 수 있는 폭 (px)
     * @param reserve 첫 줄 오른쪽에 고정하는 단추([∨])가 차지하는 폭 (px, 간격 포함)
     * @return 항목마다의 줄 번호 (0 부터)
     */
    static int[] rowOfItems(int[] widths, float gap, float avail, float reserve) {
        int[] out = new int[widths.length];
        if (widths.length == 0) return out;
        int row = 0;
        float x = 0f;
        for (int i = 0; i < widths.length; i++) {
            float w = widths[i];
            float limit = (row == 0 ? avail - reserve : avail);
            float need = x > 0f ? w + gap : w;
            if (x > 0f && x + need > limit) {
                row++;
                x = 0f;
                need = w;
            }
            out[i] = row;
            x += need;
        }
        return out;
    }

    /** 줄 번호 배열이 몇 줄인가 — 최소 1. */
    static int rowsIn(int[] rowOf) {
        int max = 0;
        for (int r : rowOf) {
            if (r > max) max = r;
        }
        return max + 1;
    }

    /**
     * 이 폭(dp)에서 [파일 정보]를 오른쪽 세로 패널로 둘 수 있는가.
     * 좁은(접힘·세로) 화면에서는 예전처럼 패널 아래 한 줄 상자로 둔다.
     */
    static boolean infoSideAllowed(float widthDp) {
        return widthDp >= INFO_SIDE_MIN_DP;
    }

    /**
     * 오른쪽 [파일 정보] 패널의 폭 (dp) — v1.0.15.
     *
     * 화면 가로 폭의 약 34% 를 쓰되 240dp 아래·300dp 위로는 가지 않는다.
     * (800dp 가로 → 272dp, 펼친 폴드 673dp → 240dp, 아주 넓은 화면 → 300dp)
     */
    static int infoSideWidthDp(float screenWidthDp) {
        int w = Math.round(screenWidthDp * INFO_SIDE_RATIO);
        if (w < INFO_SIDE_MIN_WIDTH_DP) w = INFO_SIDE_MIN_WIDTH_DP;
        if (w > INFO_SIDE_MAX_WIDTH_DP) w = INFO_SIDE_MAX_WIDTH_DP;
        return w;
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

    /**
     * 간단 보기에서 이 폭(dp)에 들어가는 열 수 — 최소 2, 최대 4.
     * 항목 수·이름 길이까지 보는 실제 계산은 {@link SimpleColumns#compute} 가 한다 (v1.0.14).
     */
    static int columnsForWidth(float widthDp) {
        return SimpleColumns.byWidth(widthDp);
    }
}
