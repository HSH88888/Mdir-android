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
 *
 * v1.0.21 — 4열 격자에서 손가락으로 끌어 놓는 삽입 이동 {@link BarPrefs#moveTo} 를 검사한다:
 *   앞/뒤로 꺼내 끼우면 사이 항목이 한 칸씩 밀리고, 다른 구역으로는 넘어가지 않는다.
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
        check("보기 묶음 = 자세히 간단 아이콘 아·- 아·+ 가·- 가·+ (v1.0.29)", same(BarPrefs.GROUPS[4],
                "보기", "자세히", "간단", "아이콘", "아·-", "아·+", "가·-", "가·+"),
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
        check("기본 순서 32칸", def.length == 32, "" + def.length);
        check("빈 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder(""), def), "");
        check("null 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder(null), def), "");
        check("공백 저장값 → 기본 순서", sameSeq(BarPrefs.decodeOrder("   "), def), "");
        check("기본 순서는 기본값이다", BarPrefs.isDefaultOrder(def), "");
        check("기본 순서 encode → decode 그대로", sameSeq(BarPrefs.decodeOrder(BarPrefs.encodeOrder(def)), def), "");
        check("encode 형식 — `>` 로 잇고 첫 칸은 내장", BarPrefs.encodeOrder(def).startsWith("내장>외장>")
                && BarPrefs.encodeOrder(def).split(">").length == 32, BarPrefs.encodeOrder(def));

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

        check("모르는 이름은 버린다", BarPrefs.normalizeOrder(new String[]{"없는버튼", "사진"}).length == 32,
                "" + BarPrefs.normalizeOrder(new String[]{"없는버튼", "사진"}).length);
        check("모르는 이름만 있으면 기본 순서", sameSeq(BarPrefs.normalizeOrder(new String[]{"없는버튼"}), def), "");
        check("중복은 하나로", firstTwice(new String[]{"사진", "사진"}).isEmpty(), firstTwice(new String[]{"사진", "사진"}));
        check("빠진 단추는 기본 앞 단추 뒤에 병합", BarPrefs.normalizeOrder(new String[]{"사진"})[0].equals("사진")
                && BarPrefs.normalizeOrder(new String[]{"사진"})[1].equals("문서"),
                java.util.Arrays.toString(BarPrefs.normalizeOrder(new String[]{"사진"})));
        check("null 은 기본 순서", sameSeq(BarPrefs.normalizeOrder(null), def), "");
        check("null 이름은 버린다", sameSeq(BarPrefs.normalizeOrder(new String[]{null, "사진"}),
                BarPrefs.normalizeOrder(new String[]{"사진"})), "");
        check("encode 도 바로잡는다 (중복·모르는 이름)",
                BarPrefs.encodeOrder(new String[]{"사진", "사진", "없는버튼"}).startsWith("사진>문서>"),
                BarPrefs.encodeOrder(new String[]{"사진", "사진", "없는버튼"}));

        check("순서 상태줄 — 기본", BarPrefs.orderSummary(def).contains("기본"), BarPrefs.orderSummary(def));
        check("순서 상태줄 — 지정", BarPrefs.orderSummary(swapped).contains("사용자 지정"),
                BarPrefs.orderSummary(swapped));

        System.out.println("[3구역 정규화 — v1.0.20]");
        check("구역 합 9 + 16 + 7 = 32", ToolBar.zone(ToolBar.ZONE_TOP).length
                + ToolBar.zone(ToolBar.ZONE_MORE).length + ToolBar.zone(ToolBar.ZONE_BOTTOM).length == 32, "");
        // 예전(한 줄기) 저장값이 구역을 넘어 뒤섬여 있어도 1열 → 접히는 부분 → 보기 줄로 바로 선다
        String[] mixed = {"아·+", "노트북", "내장"};
        String[] fixed = BarPrefs.normalizeOrder(mixed);
        check("뒤섬인 저장값 — 1열이 먼저 (내장)", fixed[0].equals("내장"), fixed[0]);
        check("뒤섬인 저장값 — 1열 나머지는 기본 차례", fixed[1].equals("외장") && fixed[8].equals("파일정보"),
                fixed[1] + "…" + fixed[8]);
        // v1.0.29 — [노트북] 은 없어진 단추라 저장값에서 버려지고, 접히는 부분은 기본 첫 칸(사진파일)이 된다.
        check("뒤섬인 저장값 — 없어진 [노트북] 은 버린다", !has(fixed, "노트북")
                && fixed[ToolBar.zoneStart(ToolBar.ZONE_MORE)].equals("사진파일"),
                fixed[ToolBar.zoneStart(ToolBar.ZONE_MORE)]);
        check("뒤섬인 저장값 — 아+ 는 보기 줄 첫 칸", fixed[ToolBar.zoneStart(ToolBar.ZONE_BOTTOM)].equals("아·+"),
                fixed[ToolBar.zoneStart(ToolBar.ZONE_BOTTOM)]);
        check("뒤섬인 저장값도 32칸", fixed.length == 32, "" + fixed.length);
        check("구역 안 차례는 지킨다 (사진·문서 순서)",
                BarPrefs.normalizeOrder(new String[]{"문서", "사진"})[0].equals("문서"),
                BarPrefs.normalizeOrder(new String[]{"문서", "사진"})[0]);

        // 움직임은 구역 안에서만
        check("move — 1열 끝은 더 못 내려간다", sameSeq(BarPrefs.move(def, 8, +1), def), "");
        check("move — 접히는 부분 첫 칸은 더 못 올라간다", sameSeq(BarPrefs.move(def, 9, -1), def), "");
        check("move — 보기 줄 첫 칸은 더 못 올라간다", sameSeq(BarPrefs.move(def, 25, -1), def), "");
        check("move — 보기 줄 끝은 더 못 내려간다", sameSeq(BarPrefs.move(def, 31, +1), def), "");
        check("move — 접히는 부분 안에서는 바뀐다", BarPrefs.move(def, 10, -1)[9].equals("사진폴더"),
                BarPrefs.move(def, 10, -1)[9]);
        check("canMove — 경계", !BarPrefs.canMove(def, 8, +1) && BarPrefs.canMove(def, 8, -1)
                && !BarPrefs.canMove(def, 9, -1) && BarPrefs.canMove(def, 9, +1) && !BarPrefs.canMove(def, 99, 1), "");
        check("0 이동은 그대로", sameSeq(BarPrefs.move(def, 3, 0), def), "");

        System.out.println("[4열 격자 드래그 — moveTo 삽입 이동 (v1.0.21)]");
        // 1열(0..7) 앞으로 — 집은 칸을 꺼내 사이를 오른쪽으로 밀고 목표 자리에 끼운다
        String[] a = def.clone();
        boolean okA = BarPrefs.moveTo(a, 5, 0);
        check("moveTo 뒤→앞 — 된다", okA, "");
        check("moveTo 뒤→앞 — 사진이 첫 칸 (def 의 5번째)", a[0].equals("사진"), a[0]);
        check("moveTo 뒤→앞 — 내장·외장·최근파일이 한 칸씩 밀린다",
                a[1].equals("내장") && a[2].equals("외장") && a[3].equals("최근파일"),
                a[1] + "," + a[2] + "," + a[3]);
        check("moveTo 뒤→앞 — 길이·나머지 그대로", a.length == 32 && a[4].equals("최근폴더") && a[5].equals("다운로드"),
                "" + a.length);

        // 앞으로 — 집은 칸을 꺼내 사이를 왼쪽으로 밀고 목표 자리에 끼운다
        String[] b = def.clone();
        boolean okB = BarPrefs.moveTo(b, 0, 3);
        check("moveTo 앞→뒤 — 된다", okB, "");
        check("moveTo 앞→뒤 — 내장이 네 번째 칸", b[3].equals("내장"), b[3]);
        check("moveTo 앞→뒤 — 외장·최근파일·최근폴더가 한 칸씩 올라온다",
                b[0].equals("외장") && b[1].equals("최근파일") && b[2].equals("최근폴더"),
                b[0] + "," + b[1] + "," + b[2]);

        // 삽입 이동은 한 칸 이웃도 바로 처리한다 (맞바꿈과 같은 결과)
        String[] c = def.clone();
        BarPrefs.moveTo(c, 1, 2);
        check("moveTo 이웃 한 칸 — 외장·최근파일이 바뀐다", c[1].equals("최근파일") && c[2].equals("외장"),
                c[1] + "," + c[2]);

        // 경계 — 같은 구역 끝↔끝, 자리 같음, 범위 밖
        String[] d = def.clone();
        check("moveTo 같은 자리는 false·무변경", !BarPrefs.moveTo(d, 4, 4) && sameSeq(d, def), "");
        check("moveTo 범위 밖은 false·무변경", !BarPrefs.moveTo(d, 0, 32) && !BarPrefs.moveTo(d, -1, 0)
                && sameSeq(d, def), "");

        // 타 구역 이동 차단 — 1열 ↔ 접히는 부분 ↔ 보기 줄
        String[] e = def.clone();
        check("moveTo 1열→접히는 부분 차단", !BarPrefs.moveTo(e, 0, 9) && sameSeq(e, def), "");
        check("moveTo 접히는 부분→1열 차단", !BarPrefs.moveTo(e, 9, 2) && sameSeq(e, def), "");
        check("moveTo 보기 줄→1열 차단", !BarPrefs.moveTo(e, 25, 10) && sameSeq(e, def), "");
        check("moveTo 접히는 부분 안에서는 된다",
                BarPrefs.moveTo(e, 9, 23) && e[23].equals("사진파일")
                        && e[9].equals("사진폴더") && e[22].equals("버튼 설정"),
                e[9] + "/" + e[22] + "/" + e[23]);
        check("moveTo — 차단된 뒤에도 길이 32", e.length == 32, "" + e.length);

        // 4열 격자 줄 수 — 8열 2줄 · 16열 4줄 · 7열 2줄 · 0열 1줄(빈 슬롯)
        check("격자 줄 수 9/16/7열 → 3/4/2줄", rowsOf(ToolBar.zone(ToolBar.ZONE_TOP).length) == 3
                && rowsOf(ToolBar.zone(ToolBar.ZONE_MORE).length) == 4
                && rowsOf(ToolBar.zone(ToolBar.ZONE_BOTTOM).length) == 2,
                rowsOf(ToolBar.zone(ToolBar.ZONE_MORE).length) + "");

        System.out.println("[구역 칸 수 — bar_zone_counts (v1.0.22)]");
        int[] dc = BarPrefs.defaultCounts();
        check("기본 칸 수 9 · 16 · 7", dc.length == 3 && dc[0] == 9 && dc[1] == 16 && dc[2] == 7,
                java.util.Arrays.toString(dc));
        check("기본 칸 수 합 = 단추 32개", ToolBar.totalOf(dc) == def.length,
                ToolBar.totalOf(dc) + " vs " + def.length);
        check("칸 수 저장 — `9,16,7`", "9,16,7".equals(BarPrefs.encodeCounts(dc)), BarPrefs.encodeCounts(dc));
        check("칸 수 되읽기", sameInts(BarPrefs.decodeCounts("7,18,7"), 7, 18, 7), "");
        check("예전 기본값 8,16,7 은 새 기본 9,16,7 로 (v1.0.26)", sameInts(BarPrefs.decodeCounts("8,16,7"), dc), "");
        check("빈 저장값 → 기본 칸 수", sameInts(BarPrefs.decodeCounts(""), dc), "");
        check("null 저장값 → 기본 칸 수", sameInts(BarPrefs.decodeCounts(null), dc), "");
        check("공백 저장값 → 기본 칸 수", sameInts(BarPrefs.decodeCounts("   "), dc), "");
        check("모양이 틀리면(2칸) 기본", sameInts(BarPrefs.decodeCounts("9,22"), dc), "");
        check("모양이 틀리면(4칸) 기본", sameInts(BarPrefs.decodeCounts("8,16,7,0"), dc), "");
        check("글자가 섞이면 기본", sameInts(BarPrefs.decodeCounts("8,x,7"), dc), "");
        check("띄여 써도 읽는다 (예전 기본값 → 새 기본)", sameInts(BarPrefs.decodeCounts(" 8 , 16 , 7 "), dc), "");
        check("0칸 구역도 그대로 (합은 32로)", sameInts(BarPrefs.decodeCounts("0,0,31"), 0, 0, 32), "");
        check("음수는 0", sameInts(BarPrefs.decodeCounts("-1,16,16"), 0, 16, 16), "");
        check("합이 모자라면 마지막 구역이 는다", sameInts(BarPrefs.decodeCounts("7,16,0"), 7, 16, 9), "");
        check("합이 넘치면 뒤 구역부터 깎는다", sameInts(BarPrefs.decodeCounts("8,20,7"), 8, 20, 4), "");
        check("칸 수 바로잘기 — 합이 늘 32", ToolBar.totalOf(BarPrefs.sanitizeCounts(new int[]{1, 2, 3}, 32)) == 32,
                java.util.Arrays.toString(BarPrefs.sanitizeCounts(new int[]{1, 2, 3}, 32)));
        check("기본 칸 수는 기본값이다", BarPrefs.isDefaultCounts(dc), "");
        check("9·15·8 은 기본값이 아니다", !BarPrefs.isDefaultCounts(new int[]{9, 15, 8}), "");
        check("기본 차례 + 기본 칸 수 = 기본", BarPrefs.isDefault(def, dc), "");
        check("차례는 기본이라도 칸 수가 다르면 기본이 아니다",
                !BarPrefs.isDefault(def, new int[]{8, 17, 7}), "");

        System.out.println("[구역을 넘는 이동 — moveAcrossZones (v1.0.22)]");
        String[] o1 = def.clone();
        int[] c1 = dc.clone();
        int i1 = BarPrefs.moveAcrossZones(o1, c1, 0, ToolBar.ZONE_MORE, 0);
        check("1열→접히는 부분 — 새 자리 8", i1 == 8, "" + i1);
        check("1열→접히는 부분 — 칸 수 8 · 17 · 7", sameInts(c1, 8, 17, 7), java.util.Arrays.toString(c1));
        check("1열→접히는 부분 — 접히는 부분 첫 칸이 내장", o1[8].equals("내장"), o1[8]);
        check("1열→접히는 부분 — 1열 끝은 파일 정보", o1[7].equals("파일정보"), o1[7]);
        check("1열→접히는 부분 — 그 뒤가 사진파일", o1[9].equals("사진파일"), o1[9]);
        check("1열→접히는 부분 — 단추 32개 그대로", o1.length == 32 && noDupes(o1), "" + o1.length);

        String[] o2 = def.clone();
        int[] c2 = dc.clone();
        int i2 = BarPrefs.moveAcrossZones(o2, c2, 9, ToolBar.ZONE_TOP, 8);
        check("접히는 부분→1열 끝 — 새 자리 8", i2 == 8, "" + i2);
        check("접히는 부분→1열 끝 — 칸 수 10 · 15 · 7", sameInts(c2, 10, 15, 7), java.util.Arrays.toString(c2));
        check("접히는 부분→1열 끝 — 1열 끝이 사진파일, 파일 정보는 한 칸 밀린다",
                o2[8].equals("사진파일") && o2[9].equals("파일정보"), o2[8] + "/" + o2[9]);

        String[] o3 = def.clone();
        int[] c3 = dc.clone();
        int i3 = BarPrefs.moveAcrossZones(o3, c3, 25, ToolBar.ZONE_TOP, 0);
        check("보기 줄→1열 맨 앞 — 새 자리 0", i3 == 0, "" + i3);
        check("보기 줄→1열 맨 앞 — 칸 수 10 · 16 · 6", sameInts(c3, 10, 16, 6), java.util.Arrays.toString(c3));
        check("보기 줄→1열 맨 앞 — 맨 앞이 자세하기", o3[0].equals("자세히") && o3[1].equals("내장"),
                o3[0] + "/" + o3[1]);

        String[] o4 = def.clone();
        int[] c4 = dc.clone();
        int i4 = BarPrefs.moveAcrossZones(o4, c4, 2, ToolBar.ZONE_BOTTOM, 3);
        check("1열→보기 줄 가운데 — 새 자리 27", i4 == 27, "" + i4);
        check("1열→보기 줄 가운데 — 칸 수 8 · 16 · 8", sameInts(c4, 8, 16, 8), java.util.Arrays.toString(c4));
        check("1열→보기 줄 가운데 — 보기의 네 번째 칸", o4[27].equals("최근파일") && o4[26].equals("아이콘")
                && o4[28].equals("아·-"), o4[26] + "/" + o4[27] + "/" + o4[28]);

        // 같은 구역 안에서는 칸 수가 그대로다
        String[] s1 = def.clone();
        int[] sc1 = dc.clone();
        int si1 = BarPrefs.moveAcrossZones(s1, sc1, 0, ToolBar.ZONE_TOP, 3);
        check("같은 구역 삽입 — 새 자리 2 (칸을 뺀 뒤 자리)", si1 == 2, "" + si1);
        check("같은 구역 삽입 — 외장·최근파일이 당겨지고 내장이 셋째", s1[0].equals("외장")
                && s1[1].equals("최근파일") && s1[2].equals("내장") && s1[3].equals("최근폴더"),
                s1[0] + "," + s1[1] + "," + s1[2] + "," + s1[3]);
        check("같은 구역 삽입 — 칸 수 그대로", sameInts(sc1, 9, 16, 7), java.util.Arrays.toString(sc1));

        String[] s2 = def.clone();
        check("같은 구역 제자리 — 바뀌는 것 없음", BarPrefs.moveAcrossZones(s2, dc.clone(), 3, ToolBar.ZONE_TOP, 3) == 3
                && sameSeq(s2, def), "");
        String[] s3 = def.clone();
        int[] sc3 = dc.clone();
        int si3 = BarPrefs.moveAcrossZones(s3, sc3, 1, ToolBar.ZONE_TOP, 8);
        check("같은 구역 맨 뒤로 — 1열 끝", si3 == 7 && s3[7].equals("외장"), si3 + "/" + s3[7]);

        // 0칸이 된 구역 — 다시 채울 수 있다
        String[] z1 = def.clone();
        int[] zc = new int[]{9, 0, 23};
        int zi = BarPrefs.moveAcrossZones(z1, zc, 0, ToolBar.ZONE_MORE, 0);
        check("0칸 구역으로 — 새 자리 8 (1열 끝 다음)", zi == 8, "" + zi);
        check("0칸 구역으로 — 칸 수 8 · 1 · 23", sameInts(zc, 8, 1, 23), java.util.Arrays.toString(zc));
        check("0칸 구역으로 — 그 구역이 내장 하나", z1[8].equals("내장"), z1[8]);
        int zj = BarPrefs.moveAcrossZones(z1, zc, 8, ToolBar.ZONE_TOP, 8);
        check("다시 0칸 — 새 자리 8", zj == 8, "" + zj);
        check("다시 0칸 — 칸 수 9 · 0 · 23", sameInts(zc, 9, 0, 23), java.util.Arrays.toString(zc));
        check("다시 0칸 — 단추는 하나도 잃지 않았다", z1.length == 32 && noDupes(z1), "");

        // 범위 밖·음수
        String[] b1 = def.clone();
        int[] bc = dc.clone();
        check("없는 구역(-1·3)은 -1", BarPrefs.moveAcrossZones(b1, bc, 0, -1, 0) == -1
                && BarPrefs.moveAcrossZones(b1, bc, 0, 3, 0) == -1 && sameSeq(b1, def), "");
        check("잘못된 자리(-1·32)는 -1", BarPrefs.moveAcrossZones(b1, bc, -1, 0, 0) == -1
                && BarPrefs.moveAcrossZones(b1, bc, 32, 0, 0) == -1 && sameSeq(b1, def), "");
        String[] b2 = def.clone();
        int[] bc2 = dc.clone();
        check("음수 자리는 맨 앞으로", BarPrefs.moveAcrossZones(b2, bc2, 5, ToolBar.ZONE_TOP, -3) == 0
                && b2[0].equals("사진"), b2[0]);
        check("차례·칸 수가 null 이면 -1", BarPrefs.moveAcrossZones(null, dc, 0, 0, 0) == -1
                && BarPrefs.moveAcrossZones(def.clone(), null, 0, 0, 0) == -1, "");

        // 저장·복원 — 차례와 칸 수를 함께
        String encOrder = BarPrefs.encodeOrder(o1, c1);
        String encCounts = BarPrefs.encodeCounts(c1);
        check("칸 수 저장값 — 8,17,7", "8,17,7".equals(encCounts), encCounts);
        check("차례 저장값은 한 줄기 그대로 (접히는 부분에 내장이 여덟째)",
                BarPrefs.decodeOrder(encOrder, encCounts)[8].equals("내장"),
                BarPrefs.decodeOrder(encOrder, encCounts)[8]);
        check("차례·칸 수 되읽기 그대로", sameSeq(BarPrefs.decodeOrder(encOrder, encCounts), o1)
                && sameInts(BarPrefs.decodeCounts(encCounts), c1), "");
        check("칸 수가 없는 예전 저장값은 구역 차례로 다시 모은다",
                BarPrefs.decodeOrder("아+>노트북>내장", "")[0].equals("내장"),
                BarPrefs.decodeOrder("아+>노트북>내장", "")[0]);
        check("칸 수가 있으면 옮긴 자리를 살린다",
                BarPrefs.decodeOrder("아+>노트북>내장", "8,16,7")[0].equals("아·+"),
                BarPrefs.decodeOrder("아+>노트북>내장", "8,16,7")[0]);
        check("한 줄기 정규화 — 빠진 단추는 앞 단추 뒤에 병합",
                BarPrefs.normalizeOrder(new String[]{"아·+", "노트북", "내장"}, dc).length == 32,
                "" + BarPrefs.normalizeOrder(new String[]{"아·+", "노트북", "내장"}, dc).length);

        // v1.0.26 — 예전 차례(최근폴더가 없던 저장값)에 새 단추가 [최근 파일] 바로 뒤로 들어온다
        StringBuilder oldEnc = new StringBuilder();
        for (String oldName : def) {
            if ("최근폴더".equals(oldName)) continue;
            if (oldEnc.length() > 0) oldEnc.append(BarPrefs.ORDER_SEP);
            oldEnc.append(oldName);
        }
        String[] migrated = BarPrefs.decodeOrder(oldEnc.toString(), "9,16,7");
        check("옛 차례(최근폴더 없음) → 32칸", migrated.length == def.length, "" + migrated.length);
        check("최근폴더가 최근 파일 바로 뒤", ToolBar.indexIn(migrated, "최근파일") + 1
                == ToolBar.indexIn(migrated, "최근폴더"), java.util.Arrays.toString(migrated));
        check("옛 차례는 1열 9칸 안에 그대로 (파일 정보가 아홉째)",
                ToolBar.zoneLocal(dc, ToolBar.indexIn(migrated, "파일정보")) == 8, "");

        // 상태줄
        check("상태줄 — 기본이면 기본이라고", BarPrefs.orderSummary(def, dc).contains("기본"),
                BarPrefs.orderSummary(def, dc));
        check("상태줄 — 지금 칸 수를 함께", BarPrefs.orderSummary(o1, c1).contains("접히는 부분 17칸"),
                BarPrefs.orderSummary(o1, c1));


        System.out.println();
        System.out.println("BarPrefs: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    /** 4열 격자 줄 수 — 창(BarOrderDialog)과 같은 식을 시험에서 쓴다. 0칸도 1줄(빈 슬롯). */
    static int rowsOf(int cells) {
        return (Math.max(1, cells) + 3) / 4;
    }

    /** 칸 수 배열이 기대값과 같은가. */
    static boolean sameInts(int[] a, int... want) {
        if (a == null || a.length != want.length) return false;
        for (int i = 0; i < want.length; i++) {
            if (a[i] != want[i]) return false;
        }
        return true;
    }

    /** 단추가 하나도 빠지거나 겹치지 않았는가. */
    static boolean noDupes(String[] order) {
        java.util.LinkedHashSet<String> s = new java.util.LinkedHashSet<>();
        for (String x : order) s.add(x);
        return s.size() == order.length && order.length == ToolBar.defaultOrder().length
                && s.containsAll(java.util.Arrays.asList(ToolBar.defaultOrder()));
    }

    /** 같은 이름이 두 번 들어가도 한 번만 남는가. */
    static String firstTwice(String[] in) {
        String[] out = BarPrefs.normalizeOrder(in);
        int n = 0;
        for (String s : out) {
            if ("사진".equals(s)) n++;
        }
        return n == 1 && out.length == 32 ? "" : ("사진 " + n + "번, 길이 " + out.length);
    }

    static boolean sameSeq(String[] a, String[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) return false;
        }
        return true;
    }
}
