package com.hsh.mdir;

/**
 * BarPrefs 단위 시험 (v1.0.12 · v1.0.18) — [버튼 설정] 창의 목록과 저장 문자열.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 저장소·미디어·배치·보기 단추는 모두 켜고 끌 수 있다 — 툴바 항목과 목록이 정확히 같다.
 *   · v1.0.18 — [글자]·[음성]을 뺐고 [연결] 은 저장소 묶음으로 올렸다.
 *   · [버튼 설정] 자신은 숨길 수 없다(끄면 다시 켤 길이 없어지므로).
 *   · 끈 이름만 쉼표로 이어 저장하고, 앱을 다시 켜도 그대로 돌아온다.
 *
 * v1.0.19 — [순서 변경] 창이 쓰는 `bar_order` (사용자 지정 툴바 순서) encode/decode/초기화.
 *   [순서 변경] 도 [버튼 설정] 처럼 숨기기 대상이 아니다. 단추가 새로 생겨도
 *   저장해 둔 순서에서 잃지 않도록 빠진 이름은 기본 차례대로 병합한다.
 */
public class BarPrefsTest {
    static int pass = 0, fail = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            pass++;
            System.out.println("  OK   " + name);
        } else {
            fail++;
            System.out.println("  FAIL " + name + "  " + detail);
        }
    }

    static boolean has(String[] arr, String s) {
        for (String x : arr) {
            if (x.equals(s)) return true;
        }
        return false;
    }

    static boolean same(String[] row, String... want) {
        if (row.length != want.length) return false;
        for (int i = 0; i < want.length; i++) {
            if (!want[i].equals(row[i])) return false;
        }
        return true;
    }

    public static void main(String[] args) {
        System.out.println("[목록 — 툴바 항목과 같다]");
        String[] hideable = BarPrefs.hideable();
        int barItems = ToolBar.TOP.length + ToolBar.BOTTOM.length;
        for (String[] row : ToolBar.MORE) barItems += row.length;
        check("숨길 수 있는 수 = 툴바 항목 - [버튼 설정]·[순서 변경] 2칸", hideable.length == barItems - 2,
                hideable.length + " vs " + (barItems - 2));
        for (String s : ToolBar.TOP) {
            check("1줄 — " + s, BarPrefs.isHideable(s), s);
        }
        for (String s : ToolBar.BOTTOM) {
            check("3줄 — " + s, BarPrefs.isHideable(s), s);
        }
        for (String[] row : ToolBar.MORE) {
            for (String s : row) {
                if (ToolBar.SETUP.equals(s) || ToolBar.ORDER.equals(s)) continue;
                check("내림 — " + s, BarPrefs.isHideable(s), s);
            }
        }
        check("[버튼 설정] 은 숨길 수 없다", !BarPrefs.isHideable(ToolBar.SETUP), "");
        check("[순서 변경] 도 숨길 수 없다", !BarPrefs.isHideable(ToolBar.ORDER), "");
        check("[순서 변경] 은 툴바 단추다", BarPrefs.isBarItem(ToolBar.ORDER), "");
        check("없는 이름", !BarPrefs.isHideable("없는버튼"), "");
        check("null", !BarPrefs.isHideable(null), "");
        check("미디어 6가지가 다 있다", has(hideable, "사진파일") && has(hideable, "사진폴더")
                && has(hideable, "음악파일") && has(hideable, "음악폴더")
                && has(hideable, "영상파일") && has(hideable, "영상폴더"), "");
        check("[연결] 은 숨길 수 있다 (저장소 묶음)", BarPrefs.isHideable("연결") && has(BarPrefs.GROUPS[0], "연결"),
                java.util.Arrays.toString(BarPrefs.GROUPS[0]));
        check("[글자] 는 목록에서 뺐다", !BarPrefs.isHideable("글자"), "");
        check("[음성] 은 목록에서 뺐다 (키보드 [음성 명령])", !BarPrefs.isHideable("음성"), "");
        check("보기 묶음 = 자세히 간단 아이콘 가- 가+ 아- 아+", same(BarPrefs.GROUPS[4],
                "보기", "자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"),
                java.util.Arrays.toString(BarPrefs.GROUPS[4]));

        System.out.println("[저장 문자열]");
        check("빈 집합은 빈 문자열", "".equals(BarPrefs.encode(BarPrefs.showAll())), BarPrefs.encode(BarPrefs.showAll()));
        check("null 은 빈 문자열", "".equals(BarPrefs.encode(null)), "");
        java.util.LinkedHashSet<String> hid = new java.util.LinkedHashSet<>();
        hid.add("영상폴더");
        hid.add("음악");
        hid.add("사진");
        String enc = BarPrefs.encode(hid);
        check("차례가 안정적 (목록 차례)", "사진,음악,영상폴더".equals(enc), enc);
        java.util.LinkedHashSet<String> back = BarPrefs.decode(enc);
        check("되읽기 — 3개", back.size() == 3, "" + back.size());
        check("되읽기 — 내용", back.contains("사진") && back.contains("음악") && back.contains("영상폴더"), back.toString());
        check("모르는 이름은 버린다", BarPrefs.decode("사진,없는버튼,버튼 설정").size() == 1,
                BarPrefs.decode("사진,없는버튼,버튼 설정").toString());
        check("빈 문자열 되읽기", BarPrefs.decode("").isEmpty(), "");
        check("null 되읽기", BarPrefs.decode(null).isEmpty(), "");
        check("공백은 다듬는다", BarPrefs.decode(" 사진 , 음악 ").size() == 2,
                BarPrefs.decode(" 사진 , 음악 ").toString());
        check("같은 이름 두 번은 하나", BarPrefs.decode("사진,사진").size() == 1, "");

        System.out.println("[모두 보이기 / 모두 숨기기]");
        check("모두 보이기는 비어 있다", BarPrefs.showAll().isEmpty(), "");
        check("모두 숨기기는 전부", BarPrefs.hideAll().size() == hideable.length, "" + BarPrefs.hideAll().size());
        check("모두 숨겨도 [버튼 설정] 은 보인다", BarPrefs.isVisible(BarPrefs.hideAll(), ToolBar.SETUP), "");
        check("모두 숨기면 나머지는 안 보인다", !BarPrefs.isVisible(BarPrefs.hideAll(), "사진"), "");
        check("숨긴 수", BarPrefs.hiddenCount(hid) == 3, "" + BarPrefs.hiddenCount(hid));

        System.out.println("[상태줄 말]");
        check("숨긴 것 없음", BarPrefs.summary(BarPrefs.showAll()).contains("모든 버튼"), BarPrefs.summary(BarPrefs.showAll()));
        check("2개 숨김", BarPrefs.summary(BarPrefs.decode("사진,음악")).contains("2개"), BarPrefs.summary(BarPrefs.decode("사진,음악")));

        System.out.println("[툴바 흐름 — 끈 항목은 빠진다]");
        check("숨김 없으면 그대로", ToolBar.flowItems(false).length == ToolBar.flowItems(false, null).length, "");
        check("사진·문서를 끄면 2칸 줄어든다 (둘 다 1줄)",
                ToolBar.flowItems(false, BarPrefs.decode("사진,문서")).length == ToolBar.flowItems(false).length - 2,
                "" + ToolBar.flowItems(false, BarPrefs.decode("사진,문서")).length);
        check("음악은 ∨ 안이라 접힘에서 그대로 (펼치면 빠진다)",
                ToolBar.flowItems(false, BarPrefs.decode("음악")).length == ToolBar.flowItems(false).length
                        && ToolBar.flowItems(true, BarPrefs.decode("음악")).length
                        == ToolBar.flowItems(true).length - 1, "");
        check("끈 항목은 흐름에 없다", !has(ToolBar.flowItems(true, BarPrefs.decode("사진파일")), "사진파일"), "");
        check("펼치면 [버튼 설정] 은 남는다", has(ToolBar.flowItems(true, BarPrefs.hideAll()), ToolBar.SETUP), "");
        check("[버튼 설정]·[순서 변경] 은 늘 남는다 — 모두 끄고 펼치면 둘",
                ToolBar.flowItems(true, BarPrefs.hideAll()).length == 2
                        && has(ToolBar.flowItems(true, BarPrefs.hideAll()), ToolBar.ORDER),
                "" + ToolBar.flowItems(true, BarPrefs.hideAll()).length);
        check("펼친 흐름도 끈 만큼 줄어든다",
                ToolBar.flowItems(true, BarPrefs.decode("사진,음악,영상")).length
                        == ToolBar.flowItems(true).length - 3,
                "" + ToolBar.flowItems(true, BarPrefs.decode("사진,음악,영상")).length);
        check("isHidden — [버튼 설정] 은 늘 false", !ToolBar.isHidden(BarPrefs.hideAll(), ToolBar.SETUP), "");
        check("isHidden — 사진", ToolBar.isHidden(BarPrefs.decode("사진"), "사진"), "");

        System.out.println("[사용자 지정 순서 — bar_order (v1.0.19)]");
        String[] def = ToolBar.defaultOrder();
        check("기본 순서 31칸", def.length == 31, "" + def.length);
        check("빈 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder(""), def), "");
        check("null 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder(null), def), "");
        check("공백 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder("   "), def), "");
        check("기본 순서는 기본값이다", BarPrefs.isDefaultOrder(def), "");
        check("기본 순서 encode → decode 그대로", sameSeq(BarPrefs.decodeOrder(BarPrefs.encodeOrder(def)), def), "");
        check("encode 형식 — `>` 로 잇고 첫 칸은 내장", BarPrefs.encodeOrder(def).startsWith("내장>외장>")
                && BarPrefs.encodeOrder(def).split(">").length == 31, BarPrefs.encodeOrder(def));

        String[] swapped = BarPrefs.move(def, 1, -1);
        check("move 위로 — 내장·외장이 바뀐다", "외장".equals(swapped[0]) && "내장".equals(swapped[1]),
                swapped[0] + "/" + swapped[1]);
        check("move 아래로 — 되돌아온다", sameSeq(BarPrefs.move(swapped, 0, +1), def), "");
        check("move 첫 칸 위로는 그대로", sameSeq(BarPrefs.move(def, 0, -1), def), "");
        check("move 끝 칸 아래로는 그대로", sameSeq(BarPrefs.move(def, def.length - 1, +1), def), "");
        check("move 범위 밖은 그대로", sameSeq(BarPrefs.move(def, 99, -1), def), "");
        check("바뀐 순서는 기본값이 아니다", !BarPrefs.isDefaultOrder(swapped), "");
        check("저장 → 되읽기 그대로 (바뀐 순서)", sameSeq(BarPrefs.decodeOrder(BarPrefs.encodeOrder(swapped)), swapped), "");
        check("저장값 앞머리에 바뀐 차례", BarPrefs.encodeOrder(swapped).startsWith("외장>내장>"),
                BarPrefs.encodeOrder(swapped));

        check("[기본 순서로] 는 기본 차례", sameSeq(BarPrefs.resetOrder(), def), "");
        check("초기화 뒤는 기본값", BarPrefs.isDefaultOrder(BarPrefs.resetOrder()), "");

        check("모르는 이름은 버린다", BarPrefs.normalizeOrder(new String[]{"없는버튼", "사진"}).length == 31,
                "" + BarPrefs.normalizeOrder(new String[]{"없는버튼", "사진"}).length);
        check("모르는 이름만 있으면 기본 순서", sameSeq(BarPrefs.normalizeOrder(new String[]{"없는버튼"}), def), "");
        check("중복은 하나로", firstTwice(new String[]{"사진", "사진"}).isEmpty(), firstTwice(new String[]{"사진", "사진"}));
        check("빠진 단추는 뒤에 병합", BarPrefs.normalizeOrder(new String[]{"사진"})[0].equals("사진")
                && BarPrefs.normalizeOrder(new String[]{"사진"})[1].equals("내장"),
                java.util.Arrays.toString(BarPrefs.normalizeOrder(new String[]{"사진"})));
        check("null 은 기본 순서", sameSeq(BarPrefs.normalizeOrder(null), def), "");
        check("null 이름은 버린다", sameSeq(BarPrefs.normalizeOrder(new String[]{null, "사진"}),
                BarPrefs.normalizeOrder(new String[]{"사진"})), "");
        check("encode 도 바로잡는다 (중복·모르는 이름)",
                BarPrefs.encodeOrder(new String[]{"사진", "사진", "없는버튼"}).startsWith("사진>내장>"),
                BarPrefs.encodeOrder(new String[]{"사진", "사진", "없는버튼"}));

        check("순서 상태줄 — 기본", BarPrefs.orderSummary(def).contains("기본"), BarPrefs.orderSummary(def));
        check("순서 상태줄 — 지정", BarPrefs.orderSummary(swapped).contains("사용자 지정"),
                BarPrefs.orderSummary(swapped));

        System.out.println("[3구역 정규화 — v1.0.20]");
        check("구역 합 8 + 16 + 7 = 31", ToolBar.zone(ToolBar.ZONE_TOP).length
                + ToolBar.zone(ToolBar.ZONE_MORE).length + ToolBar.zone(ToolBar.ZONE_BOTTOM).length == 31, "");
        // 예전(한 줄기) 저장값이 구역을 넘어 뒤섬여 있어도 1열 → 접히는 부분 → 보기 줄로 바로 선다
        String[] mixed = {"아+", "노트북", "내장"};
        String[] fixed = BarPrefs.normalizeOrder(mixed);
        check("뒤섬인 저장값 — 1열이 먼저 (내장)", fixed[0].equals("내장"), fixed[0]);
        check("뒤섬인 저장값 — 1열 나머지는 기본 차례", fixed[1].equals("외장") && fixed[7].equals("파일 정보"),
                fixed[1] + "…" + fixed[7]);
        check("뒤섬인 저장값 — 노트북은 접히는 부분 첫 칸", fixed[ToolBar.zoneStart(ToolBar.ZONE_MORE)].equals("노트북"),
                fixed[ToolBar.zoneStart(ToolBar.ZONE_MORE)]);
        check("뒤섬인 저장값 — 아+ 는 보기 줄 첫 칸", fixed[ToolBar.zoneStart(ToolBar.ZONE_BOTTOM)].equals("아+"),
                fixed[ToolBar.zoneStart(ToolBar.ZONE_BOTTOM)]);
        check("뒤섬인 저장값도 31칸", fixed.length == 31, "" + fixed.length);
        check("구역 안 차례는 지킨다 (사진·문서 순서)",
                BarPrefs.normalizeOrder(new String[]{"문서", "사진"})[0].equals("문서"),
                BarPrefs.normalizeOrder(new String[]{"문서", "사진"})[0]);

        // 움직임은 구역 안에서만
        check("move — 1열 끝은 더 못 내려간다", sameSeq(BarPrefs.move(def, 7, +1), def), "");
        check("move — 접히는 부분 첫 칸은 더 못 올라간다", sameSeq(BarPrefs.move(def, 8, -1), def), "");
        check("move — 보기 줄 첫 칸은 더 못 올라간다", sameSeq(BarPrefs.move(def, 24, -1), def), "");
        check("move — 보기 줄 끝은 더 못 내려간다", sameSeq(BarPrefs.move(def, 30, +1), def), "");
        check("move — 접히는 부분 안에서는 바뀐다", BarPrefs.move(def, 9, -1)[8].equals("사진폴더"),
                BarPrefs.move(def, 9, -1)[8]);
        check("canMove — 경계", !BarPrefs.canMove(def, 7, +1) && BarPrefs.canMove(def, 7, -1)
                && !BarPrefs.canMove(def, 8, -1) && BarPrefs.canMove(def, 8, +1) && !BarPrefs.canMove(def, 99, 1), "");
        check("0 이동은 그대로", sameSeq(BarPrefs.move(def, 3, 0), def), "");

        System.out.println();
        System.out.println("BarPrefs: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    /** 같은 이름이 두 번 들어가도 한 번만 남는가. */
    static String firstTwice(String[] in) {
        String[] out = BarPrefs.normalizeOrder(in);
        int n = 0;
        for (String s : out) {
            if ("사진".equals(s)) n++;
        }
        return n == 1 && out.length == 31 ? "" : ("사진 " + n + "번, 길이 " + out.length);
    }

    static boolean sameSeq(String[] a, String[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) return false;
        }
        return true;
    }
}
