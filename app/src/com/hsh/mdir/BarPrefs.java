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
 *
 * v1.0.22 — 구역 경계를 **사용자가 정한 칸 수**로 옮긴다(`bar_zone_counts`).
 *   · 칸 수 `[topCount, moreCount, bottomCount]` 를 차례(`bar_order`)와 함께 저장·복원한다.
 *     기본 `[9, 16, 7]`, 합은 늘 전체 단추 수(32, v1.0.26)와 같다.
 *   · 차례 배열은 한 줄기이고 앞 topCount 칸이 1열, 그다음 moreCount 칸이 [∨] 접히는 부분,
 *     나머지가 보기 줄이다. 그래서 {@link #moveAcrossZones} 로 단추가 **구역을 넘나들 수 있다**.
 *   · 예전 저장값(`bar_order` 만 있고 `bar_zone_counts` 가 없음)은 기본 칸 수 [9, 16, 7] 로 읽고,
 *     구역 차례(1열 → 접히는 부분 → 보기 줄)로 다시 모은다(예전 동작 그대로).
 *
 * v1.0.26 — 1열에 [최근폴더] 가 생겨 단추가 32개가 됐다(기본 칸 수 `[9, 16, 7]`).
 * 저장된 차례에 없던 단추는 **기본 차례의 앞 단추 바로 뒤**에 끼워 넣는다 — 그래서
 * [순서 변경][버튼 설정]으로 차례를 바꿔 둔 기기에도 [최근폴더] 가 [최근 파일] 옆에 나온다.
 *
 * v1.0.29 — 이름·차례가 바뀌어도 저장값을 잃지 않는다:
 *   · {@code bar_order}·{@code barhidden} 에 남은 옛 이름(`최근 파일`·`파일 정보`·`가-`·`아+` 등)을
 *     {@link ToolBar#canonical} 로 새 이름으로 옮기고, 없어진 **[노트북]** 은 버린다.
 *   · 새 단추 **[붙여넣기]** 는 기본 차례에서 [키보드] 바로 뒤라, 예전 저장값에도 그 자리에 들어온다.
 *   · 단추 수는 32 그대로고 기본 칸 수 `[9, 16, 7]` 도 그대로다 — 예전에 저장한 칸 수를 그대로 쓴다.
 */
final class BarPrefs {

    /**
     * 창에 차례로 보여 줄 묶음. 각 배열의 첫 칸은 묶음 이름이고 나머지가 항목이다.
     */
    static final String[][] GROUPS = {
            {"저장소", "내장", "외장", "최근파일", "최근폴더", "다운로드", "문서", "연결", "파일정보"},
            {"미디어 — 바로 가기", "사진", "음악", "영상"},
            {"미디어 — 파일·폴더 목록", "사진파일", "사진폴더", "음악파일", "음악폴더", "영상파일", "영상폴더"},
            {"배치·환경", "1칸", "상·하", "좌·우", "테마", "키보드", ToolBar.PASTE},
            {"보기", "자세히", "간단", "아이콘", "아·-", "아·+", "가·-", "가·+"},
    };

    /** 사용자 지정 툴바 순서를 저장하는 열쇠 이름 — 순서는 `>` 로 잇는다. */
    static final String ORDER_KEY = "bar_order";
    static final char ORDER_SEP = '>';

    /** 구역별 칸 수를 저장하는 열쇠 이름 — `9,16,7` 처럼 쉼표로 잇는다 (v1.0.22). */
    static final String COUNTS_KEY = "bar_zone_counts";
    static final char COUNTS_SEP = ',';

    /**
     * v1.0.26 이전의 기본 칸 수 `8,16,7` — 1열 단추가 9칸이 되면서 새 기본은 `9,16,7` 이다.
     * 저장값이 **딱 예전 기본값**이면 사용자가 손대지 않은 것이므로 새 기본값으로 옮긴다
     * (그대로 두면 [최근폴더] 가 1열에서 밀려 [∨] 안으로 들어간다).
     */
    static final String OLD_DEFAULT_COUNTS = "8,16,7";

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
                String name = ToolBar.canonical(s);      // v1.0.29 — 옛 이름을 새 이름으로
                if (name != null && isBarItem(name)) user.add(name);
            }
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int z = 0; z < ToolBar.zoneCount(); z++) {
            java.util.ArrayList<String> zone = new java.util.ArrayList<>();
            for (String s : user) {
                if (ToolBar.zoneOf(s) == z) zone.add(s);
            }
            mergeMissing(zone, ToolBar.zone(z));
            out.addAll(zone);
        }
        return out.toArray(new String[0]);
    }

    /**
     * 빠진 단추를 **기본 차례의 앞 단추 바로 뒤**에 끼워 넣는다 (v1.0.26).
     *
     * 새로 생긴 단추(예: [최근폴더])가 예전 저장값에 없을 때 사용자가 보던 자리 옆에 오게 하려는 것이다
     * (예전에는 무조건 맨 뒤에 붙었고, 그래서 [최근 파일] 과 멀어졌다). 앞 단추가 `out` 에 없으면
     * (그 단추도 새것이거나 다른 구역으로 옮겨졌으면) 건너뛰고, 다음에 오는 기본 단추를 찾아 자리를 맞춘다.
     * 아무 앞 단추도 없으면 맨 뒤에 붙인다 — 어느 경우에도 단추를 잃지 않는다.
     */
    static void mergeMissing(java.util.ArrayList<String> out, String[] defaults) {
        if (out == null || defaults == null) return;
        LinkedHashSet<String> have = new LinkedHashSet<>(out);
        for (int d = 0; d < defaults.length; d++) {
            String want = defaults[d];
            if (have.contains(want)) continue;
            int at = -1;
            for (int p = d - 1; p >= 0; p--) {
                int idx = out.indexOf(defaults[p]);
                if (idx >= 0) {
                    at = idx + 1;
                    break;
                }
            }
            if (at < 0) at = out.size();
            out.add(at, want);
            have.add(want);
        }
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

    /**
     * 구역 칸 수와 함께 읽는 차례 (v1.0.22) — 칸 수가 저장돼 있으면 **한 줄기 그대로** 살린다.
     * 단추가 구역을 넘나들 수 있으므로 구역 차례로 다시 모으면 사용자가 옮겨 둔 자리가
     * 사라진다. `countsStr` 가 비었으면 예전 저장값이라 구역 차례로 다시 모은다.
     */
    static String[] decodeOrder(String s, String countsStr) {
        if (s == null || s.trim().isEmpty()) return ToolBar.defaultOrder();
        String[] raw = s.split(String.valueOf(ORDER_SEP));
        if (countsStr == null || countsStr.trim().isEmpty()) return normalizeOrder(raw);
        return normalizeOrder(raw, null);
    }

    /**
     * 차례를 바로잡는다 — 모르는 이름·중복은 버리고, **주어진 한 줄기 차례를 그대로 살린다**.
     * 빠진 단추만 기본 차례대로 뒤에 붙인다. 구역 경계는 칸 수가 정하므로 여기서 자리를 옮기지 않는다.
     */
    static String[] normalizeOrder(String[] in, int[] counts) {
        LinkedHashSet<String> user = new LinkedHashSet<>();
        if (in != null) {
            for (String s : in) {
                if (s == null) continue;
                String name = ToolBar.canonical(s);      // v1.0.29 — 옛 이름을 새 이름으로
                if (name != null && isBarItem(name)) user.add(name);
            }
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<>(user);
        mergeMissing(out, ToolBar.defaultOrder());   // 빠진 단추는 기본 앞 단추 뒤에 (v1.0.26)
        return out.toArray(new String[0]);
    }

    /** 차례를 칸 수와 함께 저장 문자열로 — 한 줄기 차례 그대로 `>` 로 잇는다. */
    static String encodeOrder(String[] order, int[] counts) {
        StringBuilder b = new StringBuilder();
        for (String s : normalizeOrder(order, counts)) {
            if (b.length() > 0) b.append(ORDER_SEP);
            b.append(s);
        }
        return b.toString();
    }

    /** 차례와 칸 수가 모두 기본값인가. */
    static boolean isDefault(String[] order, int[] counts) {
        return isDefaultOrder(order) && isDefaultCounts(counts);
    }

    // ──────────────────────────────────── 구역별 칸 수 (v1.0.22)

    /** 구역별 칸 수 기본값 — `[9, 16, 7]` (합 32). */
    static int[] defaultCounts() {
        return defaultCounts(ToolBar.defaultOrder().length);
    }

    /** 구역별 칸 수 기본값을 전체 칸 수에 맞춰 — 보통은 그대로 `[9, 16, 7]`. */
    static int[] defaultCounts(int total) {
        return ToolBar.zoneCounts(ToolBar.ZONE_COUNTS_DEFAULT, total);
    }

    /** 칸 수를 바로잡는다 — 음수 0, 합은 전체 칸 수와 꼭 같게. */
    static int[] sanitizeCounts(int[] counts, int total) {
        return ToolBar.zoneCounts(counts, total);
    }

    /** 칸 수를 저장 문자열로 — `9,16,7`. */
    static String encodeCounts(int[] counts) {
        int[] c = sanitizeCounts(counts, ToolBar.defaultOrder().length);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < c.length; i++) {
            if (i > 0) b.append(COUNTS_SEP);
            b.append(c[i]);
        }
        return b.toString();
    }

    /** 저장 문자열을 칸 수로 — 비었거나 모양이 틀리면 기본값. */
    static int[] decodeCounts(String s) {
        return decodeCounts(s, ToolBar.defaultOrder().length);
    }

    /** 저장 문자열을 칸 수로 — 비었거나 모양이 틀리면 기본값, 값은 바로잡는다. */
    static int[] decodeCounts(String s, int total) {
        if (s == null || s.trim().isEmpty()) return defaultCounts(total);
        if (OLD_DEFAULT_COUNTS.equals(s.replace(" ", ""))) return defaultCounts(total);   // v1.0.26 이전 기본값
        String[] parts = s.split(String.valueOf(COUNTS_SEP));
        if (parts.length != ToolBar.zoneCount()) return defaultCounts(total);
        int[] c = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                c[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                return defaultCounts(total);
            }
        }
        return sanitizeCounts(c, total);
    }

    /** 칸 수가 기본값([9, 16, 7])인가 — [기본 순서로] 를 흐리게 보일 때 쓴다. */
    static boolean isDefaultCounts(int[] counts) {
        int[] a = sanitizeCounts(counts, ToolBar.defaultOrder().length);
        int[] b = defaultCounts();
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) return false;
        }
        return true;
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

    /**
     * 구역 간 자유 이동 (v1.0.22) — 드래그한 단추를 **다른 구역으로도** 끼워 넣는다.
     *
     * `order` 는 한 줄기 차례(길이 31, {@link #normalizeOrder(String[], int[])} 를 거친 배열),
     * `counts` 는 구역별 칸 수다. `fromIdx` 의 단추를 빼서 `toZone` 의 `toLocalIdx` 자리에 끼운다.
     *
     *   · 같은 구역이면 칸 수는 그대로 두고 그 구역 안에서만 자리를 민다.
     *   · 다른 구역이면 `fromZone` 칸 수를 1 줄이고 `toZone` 칸 수를 1 늘린 뒤, 빼낸 차례에서
     *     `toZone` 의 새 시작 자리 + `toLocalIdx` 에 끼운다(사이 단추는 한 칸씩 밀린다).
     *
     * `toLocalIdx` 는 **그 구역 목록에서의 삽입 자리**(0 … 그 구역 마지막 칸)다. 같은 구역에서
     * 뒤로 옮길 때는 집은 단추를 뺀 뒤의 자리로 세므로 내부에서 하나 당긴다.
     * 배열 두 개를 **그 자리에서** 바꾸고, 새 자리(전체 차례의 인덱스)를 돌려준다.
     * 바꿀 것이 없거나 자리가 범위 밖이면 -1 이고 배열은 건드리지 않는다.
     */
    static int moveAcrossZones(String[] order, int[] counts, int fromIdx, int toZone, int toLocalIdx) {
        if (order == null || counts == null) return -1;
        int n = order.length;
        if (fromIdx < 0 || fromIdx >= n) return -1;
        if (toZone < 0 || toZone >= ToolBar.zoneCount()) return -1;
        int[] total = ToolBar.zoneCounts(counts, n);      // 합이 차례 길이와 맞는지 먼저 본다
        if (counts.length == total.length) System.arraycopy(total, 0, counts, 0, total.length);
        int fromZone = ToolBar.zoneOfIndex(total, fromIdx);
        if (fromZone < 0) return -1;
        int fromLocal = fromIdx - ToolBar.zoneStart(total, fromZone);
        int toLocal = Math.max(0, toLocalIdx);
        String moved = order[fromIdx];

        if (fromZone == toZone) {
            int targetLocal = toLocal > fromLocal ? toLocal - 1 : toLocal;
            int last = total[fromZone] - 1;
            if (targetLocal > last) targetLocal = last;
            int target = ToolBar.zoneStart(total, fromZone) + targetLocal;
            if (target == fromIdx) return fromIdx;        // 제자리 — 바뀌는 것 없음
            if (fromIdx < target) {
                System.arraycopy(order, fromIdx + 1, order, fromIdx, target - fromIdx);
            } else {
                System.arraycopy(order, target, order, target + 1, fromIdx - target);
            }
            order[target] = moved;
            return target;
        }

        // 다른 구역 — 칸 수를 옮기고, 빼낸 자리에서 다시 끼운다
        int[] next = total.clone();
        next[fromZone]--;
        next[toZone]++;
        int start = ToolBar.zoneStart(next, toZone);
        int maxLocal = next[toZone] - 1;
        if (toLocal > maxLocal) toLocal = maxLocal;
        int target = start + toLocal;
        String[] rest = new String[n - 1];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (i != fromIdx) rest[k++] = order[i];
        }
        for (int i = 0; i < target; i++) order[i] = rest[i];
        order[target] = moved;
        for (int i = target; i < n - 1; i++) order[i + 1] = rest[i];
        for (int i = 0; i < next.length; i++) counts[i] = next[i];
        return target;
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

    /**
     * 순서·칸 수 상태줄 말 (v1.0.22) — 지금 구역별 칸 수를 함께 보여 준다.
     * 어느 구역으로 옮겼는지 바로 알 수 있게 한다(접힌 툴바에서 단추가 사라져 보일 수 있다).
     */
    static String orderSummary(String[] order, int[] counts) {
        int[] c = sanitizeCounts(counts, ToolBar.defaultOrder().length);
        String zc = "1열 " + c[0] + "칸 · 접히는 부분 " + c[1] + "칸 · 보기 " + c[2] + "칸";
        if (isDefault(order, counts)) return "툴바 순서 — 기본 순서입니다 (" + zc + ")";
        return "툴바 순서 — 저장했습니다 (" + zc + ")";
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
            String name = ToolBar.canonical(raw);       // v1.0.29 — `최근 파일`·`가-` 같은 옛 이름
            if (name != null && isHideable(name)) out.add(name);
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
