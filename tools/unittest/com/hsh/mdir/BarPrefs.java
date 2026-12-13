package com.hsh.mdir;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * [버튼 설정] 창의 목록과 저장 형식 (v1.0.12).
 *
 * 툴바의 항목을 네 묶음(저장소·미디어·배치·환경·보기)으로 보여 주고, 체크를 끈 항목 이름만
 * `SharedPreferences` 에 쉼표로 이어 저장한다(`barhidden`).
 * 이름 하나하나는 {@link ToolBar} 의 배열과 같아야 하고, 시험이 둘을 맞춰 본다.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌린다.
 * [버튼 설정] 단추 자신은 숨길 수 없다 — 끄면 다시 켤 길이 없어지기 때문이다.
 *
 * v1.0.18 — [글자] 와 [🎤] 음성은 툴바에서 빠졌고(음성은 아래 도킹 키보드 [음성 명령] 키로),
 * [연결] 은 저장소 묶음(1줄)으로 올라가 여기서도 그 묶음에 둔다.
 *
 * v1.0.19 — [순서 변경] 창이 쓰는 **사용자 지정 툴바 순서**를 함께 다룬다(`bar_order`).
 * 단추 이름을 `>` 로 이어 저장하고, 읽울 때는 빠진 단추(나중에 새로 생긴 단추 포함)를
 * 기본 차례대로 뒤에 붙여 **유실되지 않게 병합**한다.
 *
 * v1.0.20 — 순서를 **3구역**으로 나눴다({@link ToolBar#zone(int)}). 저장값이 예전처럼
 * 구역을 넘어 뒤섞여 있어도 {@link #normalizeOrder} 가 1열 → 접히는 부분 → 보기 줄 차례로
 * 다시 모으고, {@link #move} 는 **구역 안에서만** 한 칸씩 옮긴다(경계를 넘지 않는다).
 *
 * v1.0.21 — 창이 4열 버튼 격자 + 손가락 드래그 앤 드롭이 되면서 {@link #moveTo} 가 생겼다.
 * 한 칸씩 맞바꾸는 {@link #move} 와 달리, 집은 단추를 **목표 자리에 끼워 넣고 사이를 민다**
 * (스마트폰 홈화면과 같은 삽입 이동). 구역을 넘는 이동은 여기서도 막는다.
 */
final class BarPrefs {

    /**
     * 창에 차례로 보여 줄 묶음. 각 배열의 첫 칸은 묶음 이름이고 나머지가 항목이다.
     */
    static final String[][] GROUPS = {
            {"저장소", "내장", "외장", "다운로드", "문서", "최근 파일", "연결", "파일 정보"},
            {"미디어 — 바로 가기", "사진", "음악", "영상"},
            {"미디어 — 파일·폴더 목록", "사진파일", "사진폴더", "음악파일", "음악폴더", "영상파일", "영상폴더"},
            {"배치·환경", "1칸", "상·하", "좌·우", "테마", "키보드", "노트북"},
            {"보기", "자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"},
    };

    /** 사용자 지정 툴바 순서를 저장하는 열쇠 이름 — 순서는 `>` 로 잇는다. */
    static final String ORDER_KEY = "bar_order";
    static final char ORDER_SEP = '>';

    private BarPrefs() {
    }

    // ──────────────────────────────────── 사용자 지정 툴바 순서 (v1.0.19)

    /** 툴바 단추 이름인가 ([버튼 설정]·[순서 변경] 포함). */
    static boolean isBarItem(String item) {
        return ToolBar.isBarItem(item);
    }

    /**
     * 순서를 바로잡는다 — 모르는 이름과 중복은 버리고, **구역 차례(1열 → 접히는 부분 → 보기 줄)**
     * 으로 모은다. 구역 안에서는 저장된 사용자 차례를 지키고, 빠진 단추는 기본 차례대로
     * 그 구역 끝에 병합한다. 그래서 나중에 단추가 새로 생겨도 잃지 않고,
     * 예전(한 줄기) 저장값이 구역을 넘어 뒤섞여 있어도 경계가 바로 선다.
     */
    static String[] normalizeOrder(String[] in) {
        LinkedHashSet<String> user = new LinkedHashSet<>();
        if (in != null) {
            for (String s : in) {
                if (s == null) continue;
                String name = s.trim();
                if (isBarItem(name)) user.add(name);
            }
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int z = 0; z < ToolBar.zoneCount(); z++) {
            for (String s : user) {
                if (ToolBar.zoneOf(s) == z) out.add(s);
            }
            for (String s : ToolBar.zone(z)) {
                if (!user.contains(s)) out.add(s);
            }
        }
        return out.toArray(new String[0]);
    }

    /** 사용자 순서를 저장 문자열로 — 바로잡은 뒤 `>` 로 잇는다. */
    static String encodeOrder(String[] order) {
        StringBuilder b = new StringBuilder();
        for (String s : normalizeOrder(order)) {
            if (b.length() > 0) b.append(ORDER_SEP);
            b.append(s);
        }
        return b.toString();
    }

    /** 저장 문자열을 사용자 순서로 — 비었으면 기본 순서, 빠진 단추는 병합. */
    static String[] decodeOrder(String s) {
        if (s == null || s.trim().isEmpty()) return ToolBar.defaultOrder();
        return normalizeOrder(s.split(String.valueOf(ORDER_SEP)));
    }

    /** 기본 순서로 되돌리기 — [기본 순서로] 단추가 쓴다. */
    static String[] resetOrder() {
        return ToolBar.defaultOrder();
    }

    /** 사용자 순서가 기본 순서와 같은가 — [기본 순서로] 를 흐리게 보일 때 쓴다. */
    static boolean isDefaultOrder(String[] order) {
        String[] a = normalizeOrder(order);
        String[] b = ToolBar.defaultOrder();
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) return false;
        }
        return true;
    }

    /**
     * 한 단추를 위(-1)·아래(+1)로 한 칸 옮긴 새 순서 — 끝이거나 **구역 경계**면 그대로.
     * 창의 [▲]·[▼] 와 단위 시험이 같은 함수를 쓴다.
     */
    static String[] move(String[] order, int index, int delta) {
        String[] a = normalizeOrder(order);
        if (index < 0 || index >= a.length || delta == 0) return a;
        int zone = ToolBar.zoneOf(a[index]);
        if (zone < 0) return a;
        int to = index + delta;
        if (to < ToolBar.zoneStart(zone) || to > ToolBar.zoneEnd(zone) - 1) return a;
        String t = a[index];
        a[index] = a[to];
        a[to] = t;
        return a;
    }

    /**
     * 드래그 앤 드롭 **삽입 이동** (v1.0.21) — `order[from]` 을 꺼내 `to` 자리에 끼워 넣고
     * 사이 항목들을 한 칸씩 민다. `from`·`to` 가 **같은 구역**일 때만 움직이고(구역 경계를 넘지
     * 않는다), 다른 구역이거나 자리가 같으면 false 를 돌려주고 배열을 건드리지 않는다.
     *
     * `order` 는 {@link #normalizeOrder} 를 거친 배열이어야 한다(창은 늘 그 배열로 시작한다).
     * 배열을 **그 자리에서** 바꾸므로, 창은 새 배열을 만들지 않고 바로 다시 그린다.
     */
    static boolean moveTo(String[] order, int from, int to) {
        if (order == null) return false;
        if (from < 0 || to < 0 || from >= order.length || to >= order.length) return false;
        if (from == to) return false;
        int zoneFrom = ToolBar.zoneOf(order[from]);
        int zoneTo = ToolBar.zoneOf(order[to]);
        if (zoneFrom < 0 || zoneFrom != zoneTo) return false;   // 다른 구역으로는 못 넘어간다
        String moved = order[from];
        if (from < to) {
            System.arraycopy(order, from + 1, order, from, to - from);   // 왼쪽으로 한 칸씩
        } else {
            System.arraycopy(order, to, order, to + 1, from - to);       // 오른쪽으로 한 칸씩
        }
        order[to] = moved;
        return true;
    }

    /** 그 자리의 단추를 위(-1)·아래(+1)로 옮길 수 있는가 — 구역 경계를 넘지는 않는다. */
    static boolean canMove(String[] order, int index, int delta) {
        String[] a = normalizeOrder(order);
        if (index < 0 || index >= a.length) return false;
        int zone = ToolBar.zoneOf(a[index]);
        if (zone < 0) return false;
        int to = index + delta;
        return to >= ToolBar.zoneStart(zone) && to <= ToolBar.zoneEnd(zone) - 1;
    }

    /** 순서 상태줄 말. */
    static String orderSummary(String[] order) {
        if (isDefaultOrder(order)) return "툴바 순서 — 기본 순서입니다";
        return "툴바 순서 — 사용자 지정 순서로 저장했습니다 (1열·보기 줄·접히는 부분 각각)";
    }

    /** 숨길 수 있는 항목 이름 모두 — {@link ToolBar} 의 [버튼 설정] 을 뺀 전부. */
    static String[] hideable() {
        int n = 0;
        for (String[] g : GROUPS) n += g.length - 1;
        String[] out = new String[n];
        int k = 0;
        for (String[] g : GROUPS) {
            for (int i = 1; i < g.length; i++) out[k++] = g[i];
        }
        return out;
    }

    /** 이 이름이 [버튼 설정] 창에 있는가. */
    static boolean isHideable(String item) {
        if (item == null) return false;
        for (String s : hideable()) {
            if (s.equals(item)) return true;
        }
        return false;
    }

    /**
     * 숨긴 이름들을 저장 문자열로 — 쉼표로 잇고, {@link #hideable()} 차례로 안정되게 놓는다.
     * 모르는 이름과 [버튼 설정] 은 버린다.
     */
    static String encode(Set<String> hidden) {
        StringBuilder b = new StringBuilder();
        if (hidden == null) return "";
        for (String s : hideable()) {
            if (!hidden.contains(s)) continue;
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        return b.toString();
    }

    /** 저장 문자열을 숨긴 이름 집합으로 — 모르는 이름은 버린다. */
    static LinkedHashSet<String> decode(String s) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (s == null || s.isEmpty()) return out;
        for (String raw : s.split(",")) {
            String name = raw.trim();
            if (isHideable(name)) out.add(name);
        }
        return out;
    }

    /** 창에 그릴 체크 상태 — 숨긴 것이 아니면 켜짐. */
    static boolean isVisible(Set<String> hidden, String item) {
        return hidden == null || !hidden.contains(item);
    }

    /** 모두 보이기 — 숨긴 것을 하나도 남기지 않는다. */
    static LinkedHashSet<String> showAll() {
        return new LinkedHashSet<>();
    }

    /** 모두 숨기기 — [버튼 설정] 만 남는다(저장 형식은 그대로). */
    static LinkedHashSet<String> hideAll() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String s : hideable()) out.add(s);
        return out;
    }

    /** 숨긴 항목 수. */
    static int hiddenCount(Set<String> hidden) {
        return decode(encode(hidden)).size();
    }

    /** 상태줄에 띄우는 말. */
    static String summary(Set<String> hidden) {
        int n = hiddenCount(hidden);
        if (n == 0) return "툴바 버튼 설정 — 모든 버튼을 보입니다";
        return "툴바 버튼 설정 — " + n + "개를 숨겼습니다 (다시 [버튼 설정]에서 켤 수 있습니다)";
    }
}
