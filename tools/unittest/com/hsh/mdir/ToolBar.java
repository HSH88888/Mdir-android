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
 *   1줄: 내장 외장 다운로드 사진 문서 최근 파일 최근폴더 연결 파일 정보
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
 * v1.0.20 툴바 — [순서 변경] 을 **3구역**으로 나눴다({@link #zone(int)}).
 *   · 구역 1 {@link #ZONE_TOP} = 늘 보이는 1열(TOP), 구역 2 {@link #ZONE_MORE} = [∨] 접히는 부분,
 *     구역 3 {@link #ZONE_BOTTOM} = 늘 보이는 보기 줄(BOTTOM).
 *   · 구역마다 단추가 정해져 있고, 흐름 차례는 늘 1열 → (펼쳤을 때) 접히는 부분 → 보기 줄이다.
 *
 * v1.0.22 툴바 — 구역 경계가 **사용자가 정한 칸 수**로 움직인다({@link #zoneCounts(int, int)}).
 *   · 구역별 칸 수 `[topCount, moreCount, bottomCount]`(기본 `[9, 16, 7]`, 합 32)를 차례(`bar_order`)와
 *     함께 저장한다(`bar_zone_counts`).
 *   · 차례 배열은 **한 줄기**이고, 앞 topCount 칸이 1열, 그다음 moreCount 칸이 [∨] 접히는 부분,
 *     나머지가 보기 줄이다 — 단추가 구역을 넘나들 수 있다({@link BarPrefs#moveAcrossZones}).
 *   · 접었을 때는 칸 수 기준으로 **접히는 부분 구역 자리만** 빠지고, 1열·보기 줄 단추는 그대로 나온다.
 *   · {@link #zone(int)}·{@link #zoneOf(String)} 은 **기본 배치**를 그대로 알려 준다(버튼 설정 목록·단위 시험).
 *
 * [파일 정보] 를 켜면 폭이 좁을 때는 패널 아래·키보드 위에 한 줄 상자로,
 * 폭이 충분할 때(v1.0.6)는 목록 오른쪽 세로 패널로 커서 항목의 아이콘·이름·경로·크기·날짜·권한을 보여 준다.
 *
 * v1.0.26 툴바 — 1열 `[최근 파일]` 바로 뒤에 **[최근폴더]**(파일이 최근에 바뀐 폴더)를 더했다.
 *   · 1열 단추가 8 → 9칸이 되어 구역별 칸 수 기본값도 `[9, 16, 7]`(합 32)로 올렸다.
 *   · 저장해 둔 차례에 없던 단추는 {@link BarPrefs#normalizeOrder} 가 **기본 앞 단추 뒤**에
 *     끼워 넣으므로, 예전에 [순서 변경]으로 차례를 바꿔 둔 기기에도 [최근 파일] 옆에 나온다.
 *
 * v1.0.29 툴바 — 사용자가 정한 이름·차례·키보드 (2026-12-15):
 *   · **[노트북] 단추를 없앴다** — [키보드] 하나로 4가지를 고른다(없음·기본·두 줄·쿼티, `MainActivity.keyboardMode`).
 *     (v1.0.30 에서 한손 3×4 박스 키보드를 없애고 그 자리에 [기본] = 파란 도스 기능키 줄을 두었다.)
 *   · 1열 이름을 붙여 쓴다: `최근 파일` → **최근파일**, `파일 정보` → **파일정보**.
 *     1열 차례도 사용자가 정한 대로 **내장 외장 최근파일 최근폴더 다운로드 사진 문서 연결 파일정보**.
 *   · 보기 줄 차례: **자세히 간단 아이콘 아·- 아·+ 가·- 가·+** — 크기 단추 넷을 아이콘 뒤에 모으고
 *     글자에 가운뎃점(`·`)을 넣어 두 글자 단추로 키웠다.
 *   · **[붙여넣기]** 를 [키보드] 바로 뒤(접히는 부분)에 더했다 — 클립보드에 담아 둔 항목을
 *     지금 폴더에 붙여 넣는다(`MainActivity.pasteClip`).
 *   · 단추 수는 32 그대로다(노트북 −1, 붙여넣기 +1) — 구역 칸 수 기본값 `[9, 16, 7]` 도 그대로.
 *   · 예전에 저장한 차례·숨김에 남은 옛 이름은 {@link #canonical} 이 새 이름으로 옮긴다.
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

    /** v1.0.29 — 클립보드에 담아 둔 항목을 지금 폴더에 붙여 넣는다. MORE 보다 먼저 선언한다. */
    static final String PASTE = "붙여넣기";

    /** 1열 — 저장소·폴더 이동 + 사진 바로 가기 + [연결] + [파일정보] 토글 (늘 보임).
     *  v1.0.29 — 사용자가 정한 차례·이름: 내장 외장 **최근파일 최근폴더** 다운로드 사진 문서 연결 **파일정보**. */
    static final String[] TOP = {"내장", "외장", "최근파일", "최근폴더", "다운로드", "사진", "문서", "연결", "파일정보"};

    /** [∨] 안 1줄 — 미디어 바로 가기와 파일·폴더 목록 (v1.0.12). */
    static final String[] MEDIA = {"사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더"};

    /**
     * [∨] 내림 버튼으로 넣고 빼는 줄들 — 미디어, 그리고 배치·환경 + [붙여넣기] + [버튼 설정] + [순서 변경].
     * v1.0.29 — [노트북] 을 빼고 그 자리에 [붙여넣기] 를 넣었다(클립보드 → 지금 폴더).
     */
    static final String[][] MORE = {
            MEDIA,
            {"1칸", "상·하", "좌·우", "테마", "키보드", PASTE, SETUP, ORDER},
    };

    /** 항목마다의 최소 폭 (dp) — 한글 두 자짜리 단추도 눌리게 34dp.
     *  (Dos.barButton 이 이 값으로 setMinimumWidth 를 하고, 시험도 같은 값을 쓴다.) */
    static final int MIN_WIDTH_DP = 34;

    /** 3줄 — 보기. 이것도 늘 보인다(사용자가 가장 많이 쓴다).
     *  v1.0.29 — 사용자가 정한 차례: 자세히 간단 아이콘 **아·- 아·+ 가·- 가·+** (가운뎃점). */
    static final String[] BOTTOM = {"자세히", "간단", "아이콘", "아·-", "아·+", "가·-", "가·+"};

    // ────────────────────────────────────── 옛 이름 → 새 이름 (v1.0.29)

    /**
     * v1.0.29 이전 저장값에 남아 있는 단추 이름과 그 새 이름.
     * `null` 은 **없어진 단추**라 저장값에서 버린다([노트북] — [키보드] 4종이 대신한다).
     *
     * 1열: `최근 파일` → `최근파일`, `파일 정보` → `파일정보` (사용자가 붙여 쓰기로 했다)
     * 보기: `아-` → `아·-`, `아+` → `아·+`, `가-` → `가·-`, `가+` → `가·+` (가운뎃점)
     */
    static final String[][] LEGACY = {
            {"최근 파일", "최근파일"},
            {"파일 정보", "파일정보"},
            {"아-", "아·-"},
            {"아+", "아·+"},
            {"가-", "가·-"},
            {"가+", "가·+"},
            {"노트북", null},
    };

    /**
     * 옛 이름을 새 이름으로 옮긴다 (v1.0.29). 없어진 단추면 `null`.
     * 그대로 쓰는 이름이면 받은 값을 그대로 돌려준다(공백은 다듬는다).
     */
    static String canonical(String name) {
        if (name == null) return null;
        String s = name.trim();
        for (String[] pair : LEGACY) {
            if (pair[0].equals(s)) return pair[1];
        }
        return s;
    }

    /** 이 이름이 v1.0.29 이전 이름인가 (저장값을 옮겼는지 시험에 쓴다). */
    static boolean isLegacy(String name) {
        if (name == null) return false;
        for (String[] pair : LEGACY) {
            if (pair[0].equals(name.trim())) return true;
        }
        return false;
    }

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

    // ────────────────────────────────────── 3구역 (v1.0.20)

    /**
     * 구역 1 — 늘 보이는 1열. {@link #TOP} 그대로.
     */
    static final int ZONE_TOP = 0;
    /** 구역 2 — [∨] 를 펼쳤을 때 접히는 부분({@link #MORE} 를 한 줄기로 편 것). */
    static final int ZONE_MORE = 1;
    /** 구역 3 — 늘 보이는 보기 줄 = 2열. {@link #BOTTOM} 그대로. */
    static final int ZONE_BOTTOM = 2;

    /** 구역 수. */
    static int zoneCount() {
        return 3;
    }

    /** 구역 이름 — [순서 변경] 창의 머리말. */
    static String zoneLabel(int zone) {
        if (zone == ZONE_TOP) return "늘 보이는 1열";
        if (zone == ZONE_MORE) return "[\u2228] 접히는 부분";
        if (zone == ZONE_BOTTOM) return "늘 보이는 2열 (보기)";
        return "";
    }

    /** 구역 안의 단추들 — 그 구역의 기본 차례. */
    static String[] zone(int zone) {
        if (zone == ZONE_TOP) return TOP.clone();
        if (zone == ZONE_BOTTOM) return BOTTOM.clone();
        if (zone == ZONE_MORE) {
            int n = 0;
            for (String[] row : MORE) n += row.length;
            String[] out = new String[n];
            int k = 0;
            for (String[] row : MORE) {
                for (String s : row) out[k++] = s;
            }
            return out;
        }
        return new String[0];
    }

    /** 이 단추가 속한 구역 — 없으면 -1. 단추 하나는 한 구역에만 있다. */
    static int zoneOf(String item) {
        if (item == null) return -1;
        for (int z = 0; z < zoneCount(); z++) {
            if (in(zone(z), item)) return z;
        }
        return -1;
    }

    /** 구역이 전체 차례에서 시작하는 자리 — 기본 차례(1열 → 접히는 부분 → 보기 줄) 기준. */
    static int zoneStart(int zone) {
        int n = 0;
        for (int z = 0; z < zone; z++) n += zone(z).length;
        return n;
    }

    /** 구역이 끝나는 다음 자리. */
    static int zoneEnd(int zone) {
        return zoneStart(zone) + zone(zone).length;
    }

    // ────────────────────────────────────── 사용자가 정한 구역별 칸 수 (v1.0.22)

    /** 구역별 칸 수 기본값 — 1열 9 · 접히는 부분 16 · 보기 줄 7 (합 32, v1.0.26 에 1열 8 → 9). */
    static final int[] ZONE_COUNTS_DEFAULT = {9, 16, 7};

    /**
     * 구역별 칸 수를 바로잡는다 — 구역 수만큼 맞추고(모자라면 기본값), 음수는 0 으로,
     * **합은 전체 칸 수와 꼭 같게** 한다. 모자라면 마지막 구역(보기 줄)이 늘고,
     * 넘치면 뒤 구역부터 깎는다. `counts` 가 null 이면 기본값에서 출발한다.
     *
     * 차례 배열은 늘 32칸(모든 단추, v1.0.26)이라 `total` 은 32 이지만, 단추가 늘어나도
     * 같은 규칙으로 맞도록 전체 칸 수를 인자로 받는다.
     */
    static int[] zoneCounts(int[] counts, int total) {
        int z = zoneCount();
        int[] out = new int[z];
        int sum = 0;
        for (int i = 0; i < z; i++) {
            int v = (counts != null && i < counts.length) ? counts[i] : ZONE_COUNTS_DEFAULT[i];
            if (v < 0) v = 0;
            out[i] = v;
            sum += v;
        }
        if (total < 0) total = 0;
        if (sum < total) {
            out[z - 1] += total - sum;
        } else if (sum > total) {
            int over = sum - total;
            for (int i = z - 1; i >= 0 && over > 0; i--) {
                int d = Math.min(out[i], over);
                out[i] -= d;
                over -= d;
            }
        }
        return out;
    }

    /**
     * 이 칸 수에서 구역이 시작하는 자리 — `counts` 기준. `zone` 이 범위 밖이면 전체 칸 수.
     */
    static int zoneStart(int[] counts, int zone) {
        int[] c = zoneCounts(counts, totalOf(counts));
        if (zone <= 0) return 0;
        int n = 0;
        for (int z = 0; z < zone && z < c.length; z++) n += c[z];
        return n;
    }

    /** 이 칸 수에서 구역이 끝나는 다음 자리. */
    static int zoneEnd(int[] counts, int zone) {
        int[] c = zoneCounts(counts, totalOf(counts));
        if (zone < 0) return 0;
        int n = 0;
        for (int z = 0; z <= zone && z < c.length; z++) n += c[z];
        return n;
    }

    /** 전체 차례에서 이 자리가 어느 구역인가 — 범위 밖이면 -1. */
    static int zoneOfIndex(int[] counts, int index) {
        int[] c = zoneCounts(counts, totalOf(counts));
        if (index < 0) return -1;
        int n = 0;
        for (int z = 0; z < c.length; z++) {
            n += c[z];
            if (index < n) return z;
        }
        return -1;
    }

    /** 전체 차례에서 이 자리가 그 구역 안에서 몇 번째인가 — 범위 밖이면 -1. */
    static int zoneLocal(int[] counts, int index) {
        int zone = zoneOfIndex(counts, index);
        if (zone < 0) return -1;
        return index - zoneStart(counts, zone);
    }

    /** 칸 수 배열의 합 — null 이면 0. */
    static int totalOf(int[] counts) {
        if (counts == null) return 0;
        int n = 0;
        for (int v : counts) n += Math.max(0, v);
        return n;
    }

    /** 툴바 단추 이름인가 ([버튼 설정]·[순서 변경] 포함). */
    static boolean isBarItem(String item) {
        return zoneOf(item) >= 0;
    }

    /** 옛 이름까지 받아들이는 단추인가 — 저장값을 읽을 때 쓴다 (v1.0.29). */
    static boolean accepts(String item) {
        String c = canonical(item);
        return c != null && zoneOf(c) >= 0;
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
     * 사용자가 정한 차례대로 흐름을 만든다 (v1.0.19 · 3구역 v1.0.20).
     *
     * 흐름은 늘 **1열 → (펼쳤을 때) 접히는 부분 → 보기 줄** 차례로 놓고, 구역 안에서만
     * 사용자 차례를 지킨다. 저장값이 구역을 넘어 뒤섞여 있어도(예전 `bar_order`) 구역 경계는
     * 지켜진다. 접었을 때는 [∨] 안 항목이 빠진다. `customOrder` 가 null/빈 값이면 기본 차례.
     */
    static String[] flowItems(boolean open, java.util.Set<String> hidden, String[] customOrder) {
        if (customOrder == null || customOrder.length == 0) return flowItems(open, hidden);
        java.util.LinkedHashSet<String> user = new java.util.LinkedHashSet<>();
        for (String s : customOrder) {
            if (s == null) continue;
            String name = canonical(s);                 // v1.0.29 — 옛 이름을 새 이름으로
            if (isBarItem(name)) user.add(name);
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int z = 0; z < zoneCount(); z++) {
            for (String s : user) {                 // 1) 그 구역 안의 사용자 차례
                if (zoneOf(s) == z) out.add(s);
            }
            for (String s : zone(z)) {              // 2) 저장값에 없던 단추는 구역 끝에
                if (!user.contains(s)) out.add(s);
            }
        }
        java.util.ArrayList<String> flow = new java.util.ArrayList<>();
        for (String s : out) {
            if (!open && inDropdown(s)) continue;   // 접으면 [∨] 안 단추는 빠진다
            if (isHidden(hidden, s)) continue;
            flow.add(s);
        }
        return flow.toArray(new String[0]);
    }

    /**
     * 사용자가 정한 차례·구역 칸 수 그대로 흐름을 만든다 (v1.0.22).
     *
     * 차례 배열을 **한 줄기 그대로** 놓고, 앞 `counts[0]` 칸이 1열 · 그다음 `counts[1]` 칸이
     * [∨] 접히는 부분 · 나머지가 보기 줄이다. 접었으면(`open == false`) **접히는 부분 자리만** 빠진다.
     * 그래서 단추를 접히는 부분으로 끌어다 놓으면 접힌 툴바에서는 사라지고, 1열로 끌어오면 다시 나온다.
     *
     * `customOrder` 가 null/빈 값이면 기본 차례({@link #flowItems(boolean, java.util.Set)}),
     * `counts` 가 null 이면 기본 칸 수 [9, 16, 7] 이다. 빠진 단추는 기본 앞 단추 뒤에 붙는다(v1.0.26).
     */
    static String[] flowItems(boolean open, java.util.Set<String> hidden,
                              String[] customOrder, int[] counts) {
        if (customOrder == null || customOrder.length == 0) return flowItems(open, hidden);
        java.util.LinkedHashSet<String> user = new java.util.LinkedHashSet<>();
        for (String s : customOrder) {
            if (s == null) continue;
            String name = canonical(s);                 // v1.0.29 — 옛 이름을 새 이름으로
            if (isBarItem(name)) user.add(name);
        }
        java.util.ArrayList<String> all = new java.util.ArrayList<>(user);
        for (String s : defaultOrder()) {
            if (!user.contains(s)) all.add(s);     // 빠진 단추는 뒤에 병합
        }
        int[] c = zoneCounts(counts, all.size());
        int moreFrom = zoneStart(c, ZONE_MORE);
        int moreTo = zoneEnd(c, ZONE_MORE);
        java.util.ArrayList<String> flow = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            String s = all.get(i);
            if (!open && i >= moreFrom && i < moreTo) continue;   // 접으면 접히는 부분 자리는 빠진다
            if (isHidden(hidden, s)) continue;
            flow.add(s);
        }
        return flow.toArray(new String[0]);
    }

    /** 이 항목이 차례에서 몇 번째인가 — 없으면 아주 큰 값(맨 뒤). */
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
