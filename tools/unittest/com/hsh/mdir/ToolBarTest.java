package com.hsh.mdir;

/**
 * ToolBar 단위 시험 — v1.0.6 상단 툴바 흐름 배치·[파일 정보] 오른쪽 패널 기하,
 * v1.0.12 사진·음악·영상 단추와 [버튼 설정] 로 끈 항목 빼기, v1.0.18 툴바 정리.
 *
 * 사용자가 정한 규칙을 그대로 검사한다 (v1.0.18):
 *   · 1줄 — 내장 외장 다운로드 사진 문서 최근 파일 최근폴더 연결 파일 정보
 *   · 보기 줄 — 자세히 간단 아이콘 가- 가+ 아- 아+  ([글자] 표시와 [🎤] 는 없다)
 *   · [∨] 안 — 미디어 8칸 + 1칸 상·하 좌·우 테마 키보드 노트북 버튼 설정
 *   · 화면 폭에 맞춰 줄이 바뀐다 — 넓으면 1~2줄, 좁으면 2~3줄 ([∨] 단추 폭은 첫 줄에서 뺀다).
 *   · 폭 560dp 이상이면 [파일 정보]를 오른쪽 세로 패널로 둔다.
 *   · 1칸 크게에서는 활성 패널만 남고 나머지는 완전히 숨는다(가중치 합 100%).
 */
public class ToolBarTest {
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

    static boolean same(String[] row, String... want) {
        if (row.length != want.length) return false;
        for (int i = 0; i < want.length; i++) {
            if (!want[i].equals(row[i])) return false;
        }
        return true;
    }

    static boolean sameSeq(String[] a, String[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) return false;
        }
        return true;
    }

    static String rows(int[] rowOf) {
        StringBuilder b = new StringBuilder();
        int cur = -1;
        for (int r : rowOf) {
            if (r != cur) {
                if (cur >= 0) b.append(" | ");
                cur = r;
            }
            b.append(r);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        System.out.println("[항목 순서 — 한 줄기] (v1.0.18 배치)");
        check("1줄 — 내장 외장 최근파일 최근폴더 다운로드 사진 문서 연결 파일정보 (v1.0.29)", same(ToolBar.TOP,
                "내장", "외장", "최근파일", "최근폴더", "다운로드", "사진", "문서", "연결", "파일정보"),
                java.util.Arrays.toString(ToolBar.TOP));
        check("최근폴더는 최근파일 바로 뒤 (v1.0.29)", ToolBar.indexIn(ToolBar.TOP, "최근파일") + 1
                == ToolBar.indexIn(ToolBar.TOP, "최근폴더"), java.util.Arrays.toString(ToolBar.TOP));
        check("1줄 첫 칸이 내장", "내장".equals(ToolBar.TOP[0]), ToolBar.TOP[0]);
        check("1줄 끝이 파일정보 (붙여 씀)", "파일정보".equals(ToolBar.TOP[ToolBar.TOP.length - 1]),
                ToolBar.TOP[ToolBar.TOP.length - 1]);
        check("보기 줄 — 자세히 간단 아이콘 아·- 아·+ 가·- 가·+ (v1.0.29)", same(ToolBar.BOTTOM, "자세히", "간단",
                "아이콘", "아·-", "아·+", "가·-", "가·+"), java.util.Arrays.toString(ToolBar.BOTTOM));
        check("[글자] 표시가 없다", !ToolBar.inFolded("글자") && !ToolBar.inDropdown("글자"),
                "" + ToolBar.rowOf("글자"));
        check("툴바에 [음성] 이 없다 (키보드로 옮김)", !ToolBar.inFolded("음성") && !ToolBar.inDropdown("음성"),
                "" + ToolBar.rowOf("음성"));
        check("내림 두 줄", ToolBar.MORE.length == 2, "" + ToolBar.MORE.length);
        check("내림 1줄 = 미디어 8가지", same(ToolBar.MEDIA, "사진파일", "사진폴더", "음악",
                "음악파일", "음악폴더", "영상", "영상파일", "영상폴더"), java.util.Arrays.toString(ToolBar.MEDIA));
        check("내림 2줄 = 배치·환경 + [붙여넣기] + [버튼 설정] + [순서 변경] (노트북 없음, v1.0.29)",
                same(ToolBar.MORE[1], "1칸", "상·하", "좌·우", "테마", "키보드", ToolBar.PASTE,
                        "버튼 설정", "순서 변경"), java.util.Arrays.toString(ToolBar.MORE[1]));
        check("[노트북] 단추가 없다 (v1.0.29)", !ToolBar.isBarItem("노트북")
                && ToolBar.zoneOf("노트북") < 0, java.util.Arrays.toString(ToolBar.defaultOrder()));
        check("[붙여넣기] 는 [키보드] 바로 뒤", ToolBar.indexIn(ToolBar.MORE[1], "키보드") + 1
                == ToolBar.indexIn(ToolBar.MORE[1], ToolBar.PASTE), java.util.Arrays.toString(ToolBar.MORE[1]));
        check("내림 묶음에 둘 다 있다", ToolBar.inDropdown(ToolBar.SETUP) && ToolBar.inDropdown(ToolBar.ORDER), "");
        check("[순서 변경] 은 [버튼 설정] 바로 옆", ToolBar.MORE[1][ToolBar.MORE[1].length - 2].equals(ToolBar.SETUP)
                && ToolBar.MORE[1][ToolBar.MORE[1].length - 1].equals(ToolBar.ORDER),
                java.util.Arrays.toString(ToolBar.MORE[1]));
        check("[순서 변경] 은 숨길 수 없다", !ToolBar.isHidden(hiddenAll(), ToolBar.ORDER), "");
        check("[순서 변경] 은 접힌 흐름에 없다 (∨ 안)", !ToolBar.inFolded(ToolBar.ORDER), "");
        check("접힌 16칸은 그대로", ToolBar.flowItems(false).length == 16, "" + ToolBar.flowItems(false).length);

        String[] folded = ToolBar.flowItems(false);
        check("접힘 = 1줄(9) + 보기 줄(7) = 16칸", folded.length == 16, "" + folded.length);
        check("접힘 첫 칸은 내장", folded[0].equals("내장"), folded[0]);
        check("접힘 3칸째가 최근폴더 (내장·외장·최근파일 뒤)", folded[3].equals("최근폴더"), folded[3]);
        check("접힘 8칸째가 파일정보", folded[8].equals("파일정보"), folded[8]);
        check("접힘 — 파일정보 뒤가 자세히 (보기 줄 시작)", folded[9].equals("자세히"), folded[9]);
        check("접힘 — 간단 뒤가 아이콘", folded[10].equals("간단") && folded[11].equals("아이콘"),
                folded[10] + "/" + folded[11]);
        check("접힘 — 아이콘 바로 뒤가 아·-·아·+", folded[12].equals("아·-") && folded[13].equals("아·+"),
                folded[12] + "/" + folded[13]);
        check("접힘 — 아·+ 뒤가 가·-·가·+", folded[14].equals("가·-") && folded[15].equals("가·+"),
                folded[14] + "/" + folded[15]);
        check("접힘 끝 칸은 가·+", folded[15].equals("가·+"), folded[15]);
        check("접힘에 배치·환경 없음", !ToolBar.inFolded("키보드") && !ToolBar.inFolded(ToolBar.PASTE), "");
        check("접힘이 미디어 목록 없음", !ToolBar.inFolded("사진파일"), "");
        check("접힘에 사진 바로 가기", ToolBar.inFolded("사진"), "");
        check("접힘이 [버튼 설정] 없음 (∨ 안)", !ToolBar.inFolded(ToolBar.SETUP), "");

        String[] open = ToolBar.flowItems(true);
        check("펼침 = 16 + 내림 16 = 32칸", open.length == 32, "" + open.length);
        check("펼침 — 파일정보 뒤가 사진파일", open[8].equals("파일정보") && open[9].equals("사진파일"),
                open[8] + "/" + open[9]);
        check("펼침 — 영상폴더 뒤가 1칸", open[16].equals("영상폴더") && open[17].equals("1칸"),
                open[16] + "/" + open[17]);
        check("펼침 — 마지막 배치·환경은 [붙여넣기], 그 뒤가 [버튼 설정]",
                open[22].equals(ToolBar.PASTE) && open[23].equals("버튼 설정"), open[22] + "/" + open[23]);
        check("펼침 — [버튼 설정] 뒤가 [순서 변경]", open[23].equals("버튼 설정") && open[24].equals("순서 변경"),
                open[23] + "/" + open[24]);
        check("펼침 — [순서 변경] 뒤가 자세히", open[25].equals("자세히"), open[25]);
        check("펼침 — 아이콘 뒤가 아·-", open[27].equals("아이콘") && open[28].equals("아·-"),
                open[27] + "/" + open[28]);
        check("펼침 — 맨 끝이 가·+", open[open.length - 1].equals("가·+"), open[open.length - 1]);
        check("[연결] 은 늘 보인다 (접힘)", ToolBar.inFolded("연결"), "");
        check("[연결] 은 내림 영역에 없다", !ToolBar.inDropdown("연결"), "");
        check("줄번호 0 — 연결", ToolBar.rowOf("연결") == ToolBar.ROW_TOP, "" + ToolBar.rowOf("연결"));
        check("[연결] 은 보기 줄에 없다", ToolBar.rowOf("자세히") != ToolBar.rowOf("연결"), "");

        for (String s : ToolBar.TOP) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("줄번호 0 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_TOP, "" + ToolBar.rowOf(s));
        }
        for (String s : ToolBar.BOTTOM) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("내림 영역에 없음 — " + s, !ToolBar.inDropdown(s), s);
        }
        for (String s : new String[]{"1칸", "상·하", "좌·우", "테마", "키보드", ToolBar.PASTE,
                "사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더",
                ToolBar.SETUP, ToolBar.ORDER}) {
            check("내림 영역에 있음 — " + s, ToolBar.inDropdown(s), s);
            check("접힘 흐름에는 없음 — " + s, !ToolBar.inFolded(s), s);
        }
        check("없는 이름은 -1", ToolBar.rowOf("없는버튼") == -1, "" + ToolBar.rowOf("없는버튼"));
        check("접힘은 ∨", "\u25BC".equals(ToolBar.toggleLabel(false)), ToolBar.toggleLabel(false));
        check("펼침은 ▲", "\u25B2".equals(ToolBar.toggleLabel(true)), ToolBar.toggleLabel(true));

        System.out.println("[자동 줄바꿈 — 폭에 따라]");
        // 폭 100, 간격 10, [∨] 예약 30 → 첫 줄 70, 다음 줄 100
        int[] w3 = {40, 20, 25, 30};
        int[] r3 = ToolBar.rowOfItems(w3, 10f, 100f, 30f);
        check("40 + 20 은 첫 줄(70 한계)", r3[0] == 0 && r3[1] == 0, rows(r3));
        check("다음 25 는 넘쳐 2줄", r3[2] == 1, rows(r3));
        check("30 — 둘째 줄에 붙음(100 한계)", r3[3] == 1, rows(r3));
        check("줄 수 2", ToolBar.rowsIn(r3) == 2, "" + ToolBar.rowsIn(r3));

        // 아주 넓으면 모두 한 줄
        int[] wide = ToolBar.rowOfItems(new int[]{40, 40, 40, 40}, 3f, 900f, 37f);
        check("넓은 폭은 1줄", ToolBar.rowsIn(wide) == 1, rows(wide));

        // 항목 하나가 줄보다 커도 무한 반복 없이 제 줄에 놓인다
        int[] big = ToolBar.rowOfItems(new int[]{500, 20}, 3f, 100f, 0f);
        check("줄보다 큰 항목도 1줄에", ToolBar.rowsIn(big) == 2, rows(big));

        // 빈 흐름
        check("빈 흐름은 1줄", ToolBar.rowsIn(ToolBar.rowOfItems(new int[0], 3f, 100f, 0f)) == 1, "");

        // 실제 화면 크기 — 접힘 374dp, 펼침 667dp. 버튼 폭은 글자 폭 근사(한글 12.5dp · ASCII 7.5dp + 여백 12dp, 최소 34dp)
        int[] foldedW = widthsOf(ToolBar.flowItems(false));
        int[] openW = widthsOf(ToolBar.flowItems(true));
        int folded374 = ToolBar.rowsIn(ToolBar.rowOfItems(foldedW, 3f, 374f, 37f));
        int folded405 = ToolBar.rowsIn(ToolBar.rowOfItems(foldedW, 3f, 405f, 37f));
        int open374 = ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 374f, 37f));
        int open667 = ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 667f, 37f));
        // v1.0.29 — 보기 줄 단추를 키우라고 가운뎃점을 넣어 두 글자로 만들었더니(아·- 가·+),
        // 405dp 에서 2줄 → 3줄로 한 줄 늘었다. 단추가 커진 만큼 생긴 자리다(폭 계산은 그대로).
        check("접힘 405dp(갤럭시 S25 세로) — 3줄 (단추를 키워 v1.0.28 의 2줄에서 한 줄 늘었다)", folded405 == 3, "" + folded405);
        check("접힘 374dp(접힌 폴드) — 3줄", folded374 == 3, "" + folded374);
        check("펼침 374dp — 6줄 (∨ 를 펼치면 좁은 화면은 6줄)", open374 == 6, "" + open374);
        check("펼침 667dp — 3줄", open667 == 3, "" + open667);
        check("넓을수록 줄이 줄어든다", open667 < open374, open667 + " vs " + open374);

        System.out.println("[파일 정보 — 오른쪽 세로 패널]");
        check("접힘 344dp 는 아래 상자", !ToolBar.infoSideAllowed(344f), "");
        check("폰 세로 411dp 는 아래 상자", !ToolBar.infoSideAllowed(411f), "");
        check("펼친 폴드 673dp 는 오른쪽 패널", ToolBar.infoSideAllowed(673f), "");
        check("가로 800dp 는 오른쪽 패널", ToolBar.infoSideAllowed(800f), "");
        check("접힌 손잡이 폭 26dp", ToolBar.INFO_RAIL_DP == 26, "" + ToolBar.INFO_RAIL_DP);

        // v1.0.15 — 오른쪽 패널 폭 = 화면 가로 폭의 약 34%, 240~300dp 로 자른다
        check("가로 800dp → 272dp (34%)", ToolBar.infoSideWidthDp(800f) == 272,
                "" + ToolBar.infoSideWidthDp(800f));
        check("펼친 폴드 673dp → 240dp (하한)", ToolBar.infoSideWidthDp(673f) == 240,
                "" + ToolBar.infoSideWidthDp(673f));
        check("아주 넓은 1200dp → 300dp (상한)", ToolBar.infoSideWidthDp(1200f) == 300,
                "" + ToolBar.infoSideWidthDp(1200f));
        check("모든 폭에서 240~300dp", ToolBar.infoSideWidthDp(560f) >= 240
                && ToolBar.infoSideWidthDp(2000f) <= 300, "");
        check("왼쪽 목록이 패널보다 넓다 (800dp)", 800 - ToolBar.infoSideWidthDp(800f) > ToolBar.infoSideWidthDp(800f),
                "");

        System.out.println("[1칸 크게 = 패널 하나가 100%]");
        check("활성 패널 보임", ToolBar.panelVisible(true, 0, 0), "");
        check("비활성 패널 숨김", !ToolBar.panelVisible(true, 0, 1), "");
        check("B 활성 — B 보임", ToolBar.panelVisible(true, 1, 1), "");
        check("B 활성 — A 숨김", !ToolBar.panelVisible(true, 1, 0), "");
        float sum = ToolBar.panelWeight(true, 0, 0) + ToolBar.panelWeight(true, 0, 1);
        check("가중치 합 1.0 (전체 차지)", Math.abs(sum - 1.0f) < 0.0001f, "" + sum);
        check("숨은 패널 가중치 0", ToolBar.panelWeight(true, 0, 1) == 0f,
                "" + ToolBar.panelWeight(true, 0, 1));
        check("1칸엔 구분선 없음", !ToolBar.separatorVisible(true), "");

        System.out.println("[2패널 = 반씩]");
        check("2패널 둘 다 보임", ToolBar.panelVisible(false, 0, 0) && ToolBar.panelVisible(false, 0, 1), "");
        check("2패널 가중치 1:1", ToolBar.panelWeight(false, 0, 0) == 1f
                && ToolBar.panelWeight(false, 0, 1) == 1f, "");
        check("2패널엔 구분선", ToolBar.separatorVisible(false), "");

        System.out.println("[간단 보기 열 수 — 패널 폭이 바뀌면 따라온다]");
        check("2패널 절반 폭(205dp)은 2열", ToolBar.columnsForWidth(205f) == 2,
                "" + ToolBar.columnsForWidth(205f));
        check("1칸 전체 폭(411dp)은 3열", ToolBar.columnsForWidth(411f) == 3,
                "" + ToolBar.columnsForWidth(411f));
        check("아주 좁아도 최소 2열", ToolBar.columnsForWidth(120f) == 2,
                "" + ToolBar.columnsForWidth(120f));
        check("아주 넓어도 최대 4열", ToolBar.columnsForWidth(1200f) == 4,
                "" + ToolBar.columnsForWidth(1200f));

        System.out.println("[사용자 지정 순서 — v1.0.19]");
        String[] def = ToolBar.defaultOrder();
        check("기본 순서 = 모든 단추 32개", def.length == 32, "" + def.length);
        check("기본 순서 첫 칸 = 내장, 끝 칸 = 가·+", def[0].equals("내장")
                && def[def.length - 1].equals("가·+"), def[0] + "…" + def[def.length - 1]);
        check("기본 순서에 [버튼 설정]·[순서 변경]", ToolBar.indexIn(def, ToolBar.SETUP) >= 0
                && ToolBar.indexIn(def, ToolBar.ORDER) >= 0, "");
        check("모르는 이름은 맨 뒤", ToolBar.indexIn(def, "없는버튼") == Integer.MAX_VALUE, "");
        check("순서 없음(null) = 기본 그대로", sameSeq(ToolBar.flowItems(true, null, null), ToolBar.flowItems(true)), "");
        check("순서 없음(빈 값) = 기본 그대로", sameSeq(ToolBar.flowItems(false, null, new String[0]),
                ToolBar.flowItems(false)), "");

        // [파일 정보] 를 맨 앞으로 올린 차례
        String[] moved = BarPrefs.move(ToolBar.defaultOrder(), 7, -7);
        check("move 한 번은 한 칸만", BarPrefs.move(def, 1, -1)[0].equals("외장"),
                BarPrefs.move(def, 1, -1)[0]);
        String[] fi = new String[def.length];
        fi[0] = "파일정보";
        int k = 1;
        for (String s : def) {
            if (!s.equals("파일정보")) fi[k++] = s;
        }
        String[] foldedCustom = ToolBar.flowItems(false, null, fi);
        check("접힘 — 사용자 차례대로 [파일 정보] 가 맨 앞", foldedCustom[0].equals("파일정보"), foldedCustom[0]);
        check("접힘 — 두 번째가 내장", foldedCustom[1].equals("내장"), foldedCustom[1]);
        check("접힘 — 칸 수는 그대로 16", foldedCustom.length == 16, "" + foldedCustom.length);
        check("접힘 — [∨] 안 항목은 안 나온다", !has(foldedCustom, "노트북")
                && !has(foldedCustom, ToolBar.SETUP) && !has(foldedCustom, ToolBar.ORDER), "");
        String[] openCustom = ToolBar.flowItems(true, null, fi);
        check("펼침 — 사용자 차례대로 [파일 정보] 가 맨 앞", openCustom[0].equals("파일정보"), openCustom[0]);
        check("펼침 — 32칸 그대로", openCustom.length == 32, "" + openCustom.length);

        // [아+] 를 맨 앞으로 — v1.0.20 부터는 구역을 넘지 못하므로 보기 줄 맨 앞이 된다
        String[] plus = new String[def.length];
        plus[0] = "아·+";
        k = 1;
        for (String s : def) {
            if (!s.equals("아·+")) plus[k++] = s;
        }
        check("접힘 — 1열은 그대로 내장이 맨 앞", ToolBar.flowItems(false, null, plus)[0].equals("내장"),
                ToolBar.flowItems(false, null, plus)[0]);
        check("접힘 — [아+] 는 보기 줄 맨 앞(10칸째)", ToolBar.flowItems(false, null, plus)[9].equals("아·+"),
                ToolBar.flowItems(false, null, plus)[9]);
        check("접힘 — [아+] 뒤가 자세히", ToolBar.flowItems(false, null, plus)[10].equals("자세히"),
                ToolBar.flowItems(false, null, plus)[10]);
        check("펼침 — [아+] 는 보기 줄 맨 앞(26칸째)", ToolBar.flowItems(true, null, plus)[25].equals("아·+"),
                ToolBar.flowItems(true, null, plus)[25]);

        // 숨김과 순서를 함께 쓴다
        String[] hiddenCustom = ToolBar.flowItems(false, BarPrefs.decode("사진"), fi);
        check("숨김 + 순서 — [파일 정보] 먼저, 사진은 없다", hiddenCustom[0].equals("파일정보")
                && !has(hiddenCustom, "사진"), java.util.Arrays.toString(hiddenCustom));
        check("숨김 + 순서 — 15칸", hiddenCustom.length == 15, "" + hiddenCustom.length);

        // 빠진 단추는 구역 끝에 병합 (새 단추가 생겨도 잃지 않는다)
        String[] partial = {"테마", "내장"};
        String[] merged = BarPrefs.normalizeOrder(partial);
        check("병합 — 1열 단추가 1열 자리에", merged[0].equals("내장"), merged[0]);
        check("병합 — 1열 나머지는 기본 차례", merged[1].equals("외장"), merged[1]);
        check("병합 — 테마는 접히는 부분 맨 앞", merged[ToolBar.zoneStart(ToolBar.ZONE_MORE)].equals("테마"),
                merged[ToolBar.zoneStart(ToolBar.ZONE_MORE)]);
        check("병합 — 빠진 단추가 모두 (32칸)", merged.length == 32, "" + merged.length);
        check("순서에 없는 단추도 흐름에서 빠지지 않는다",
                ToolBar.flowItems(true, null, partial).length == 32, "" + ToolBar.flowItems(true, null, partial).length);

        System.out.println("[3구역 — 1열 · 접히는 부분 · 보기 줄 (v1.0.20)]");
        check("구역은 3개", ToolBar.zoneCount() == 3, "" + ToolBar.zoneCount());
        check("구역 1 = 늘 보이는 1열 9칸", same(ToolBar.zone(ToolBar.ZONE_TOP), ToolBar.TOP) && ToolBar.TOP.length == 9,
                java.util.Arrays.toString(ToolBar.zone(ToolBar.ZONE_TOP)));
        check("구역 3 = 늘 보이는 2열(보기) 7칸", same(ToolBar.zone(ToolBar.ZONE_BOTTOM), ToolBar.BOTTOM),
                java.util.Arrays.toString(ToolBar.zone(ToolBar.ZONE_BOTTOM)));
        String[] more = ToolBar.zone(ToolBar.ZONE_MORE);
        check("구역 2 = [∨] 접히는 부분 16칸", more.length == 16, "" + more.length);
        check("구역 2 첫 칸 = 사진파일, 끝 칸 = 순서 변경", more[0].equals("사진파일")
                && more[more.length - 1].equals(ToolBar.ORDER), more[0] + "…" + more[more.length - 1]);
        check("구역 2 에 [버튼 설정]·[순서 변경]", has(more, ToolBar.SETUP) && has(more, ToolBar.ORDER), "");
        check("구역 이름 — 1열", "늘 보이는 1열".equals(ToolBar.zoneLabel(ToolBar.ZONE_TOP)),
                ToolBar.zoneLabel(ToolBar.ZONE_TOP));
        check("구역 이름 — 접히는 부분", "[\u2228] 접히는 부분".equals(ToolBar.zoneLabel(ToolBar.ZONE_MORE)),
                ToolBar.zoneLabel(ToolBar.ZONE_MORE));
        check("구역 이름 — 2열", "늘 보이는 2열 (보기)".equals(ToolBar.zoneLabel(ToolBar.ZONE_BOTTOM)),
                ToolBar.zoneLabel(ToolBar.ZONE_BOTTOM));
        check("zoneOf — 내장 0 · 테마 1 · 아+ 2", ToolBar.zoneOf("내장") == ToolBar.ZONE_TOP
                && ToolBar.zoneOf("테마") == ToolBar.ZONE_MORE
                && ToolBar.zoneOf("아·+") == ToolBar.ZONE_BOTTOM,
                ToolBar.zoneOf("내장") + "/" + ToolBar.zoneOf("테마") + "/" + ToolBar.zoneOf("아·+"));
        check("zoneOf — 없는 이름·null 은 -1", ToolBar.zoneOf("없는버튼") == -1
                && ToolBar.zoneOf(null) == -1, "");
        check("구역 시작 — 0 / 9 / 25", ToolBar.zoneStart(0) == 0 && ToolBar.zoneStart(1) == 9
                && ToolBar.zoneStart(2) == 25, ToolBar.zoneStart(1) + "/" + ToolBar.zoneStart(2));
        check("구역 끝 — 9 / 25 / 32", ToolBar.zoneEnd(0) == 9 && ToolBar.zoneEnd(1) == 25
                && ToolBar.zoneEnd(2) == 32, ToolBar.zoneEnd(1) + "/" + ToolBar.zoneEnd(2));
        check("구역 길이 합 = 기본 순서 32칸", more.length + ToolBar.TOP.length + ToolBar.BOTTOM.length
                == ToolBar.defaultOrder().length, "");
        boolean overlap = false;
        for (String s : more) {
            if (ToolBar.inFolded(s)) overlap = true;   // 1열·보기 줄과 겹치면 안 된다
        }
        check("단추는 한 구역에만 — 접히는 부분이 1·2열과 안 겹친다", !overlap, "");
        check("사진 바로 가기는 1열에만", ToolBar.zoneOf("사진") == ToolBar.ZONE_TOP
                && !has(more, "사진"), "" + ToolBar.zoneOf("사진"));

        // 움직임은 구역 안에서만 — 경계에서는 그대로
        check("1열 끝 [파일 정보] 는 아래로 못 감", sameSeq(BarPrefs.move(def, 8, +1), def), "");
        check("접히는 부분 첫 칸은 위로 못 감", sameSeq(BarPrefs.move(def, 9, -1), def), "");
        check("보기 줄 첫 칸은 위로 못 감", sameSeq(BarPrefs.move(def, 25, -1), def), "");
        check("접히는 부분 안에서는 움직인다", BarPrefs.move(def, 10, -1)[9].equals("사진폴더"),
                BarPrefs.move(def, 10, -1)[9]);
        check("canMove — 1열 끝은 아래로 false", !BarPrefs.canMove(def, 8, +1), "");
        check("canMove — 1열 끝은 위로 true", BarPrefs.canMove(def, 8, -1), "");
        check("canMove — 보기 줄 끝은 아래로 false", !BarPrefs.canMove(def, 31, +1), "");

        // 거꾸로 저장해도 구역 차례(1열 → 접히는 부분 → 보기 줄)는 바로 선다
        String[] rev = new String[def.length];
        k = 0;
        for (int i = def.length - 1; i >= 0; i--) rev[k++] = def[i];
        String[] revFlow = ToolBar.flowItems(true, null, rev);
        check("거꾸로 저장해도 1열이 먼저", revFlow[0].equals("파일정보") && revFlow[8].equals("내장"),
                revFlow[0] + "…" + revFlow[8]);
        check("거꾸로 저장해도 접히는 부분이 그다음", revFlow[9].equals(ToolBar.ORDER), revFlow[9]);
        check("거꾸로 저장해도 보기 줄이 끝", revFlow[25].equals("가·+") && revFlow[31].equals("자세히"),
                revFlow[25] + "/" + revFlow[31]);

        System.out.println("[구역 칸 수로 흐르는 툴바 — v1.0.22]");
        int[] c = zoneCountsDefault();
        check("기본 칸 수 = 9 · 16 · 7", c[0] == 9 && c[1] == 16 && c[2] == 7, java.util.Arrays.toString(c));
        check("칸 수 합 = 단추 32", ToolBar.totalOf(c) == def.length, ToolBar.totalOf(c) + "");
        check("칸 수 기준 구역 시작 — 0 / 9 / 25", ToolBar.zoneStart(c, 0) == 0
                && ToolBar.zoneStart(c, 1) == 9 && ToolBar.zoneStart(c, 2) == 25,
                ToolBar.zoneStart(c, 1) + "/" + ToolBar.zoneStart(c, 2));
        check("칸 수 기준 구역 끝 — 9 / 25 / 32", ToolBar.zoneEnd(c, 0) == 9
                && ToolBar.zoneEnd(c, 1) == 25 && ToolBar.zoneEnd(c, 2) == 32, "");
        check("칸 수 기준 구역 — 경계 자리", ToolBar.zoneOfIndex(c, 0) == ToolBar.ZONE_TOP
                && ToolBar.zoneOfIndex(c, 8) == ToolBar.ZONE_TOP
                && ToolBar.zoneOfIndex(c, 9) == ToolBar.ZONE_MORE
                && ToolBar.zoneOfIndex(c, 24) == ToolBar.ZONE_MORE
                && ToolBar.zoneOfIndex(c, 25) == ToolBar.ZONE_BOTTOM
                && ToolBar.zoneOfIndex(c, 31) == ToolBar.ZONE_BOTTOM,
                ToolBar.zoneOfIndex(c, 9) + "/" + ToolBar.zoneOfIndex(c, 25));
        check("칸 수 기준 구역 — 범위 밖은 -1", ToolBar.zoneOfIndex(c, -1) == -1
                && ToolBar.zoneOfIndex(c, 32) == -1, "");
        check("구역 안 자리 — 9→0 · 25→0 · 31→6", ToolBar.zoneLocal(c, 9) == 0
                && ToolBar.zoneLocal(c, 25) == 0 && ToolBar.zoneLocal(c, 31) == 6, "");

        // 0칸 구역 — 구역 자리가 당겨진다
        int[] noMore = ToolBar.zoneCounts(new int[]{9, 0, 23}, 32);
        check("0칸이면 그 구역 뒤가 바로 시작", ToolBar.zoneStart(noMore, ToolBar.ZONE_MORE) == 9
                && ToolBar.zoneEnd(noMore, ToolBar.ZONE_MORE) == 9
                && ToolBar.zoneStart(noMore, ToolBar.ZONE_BOTTOM) == 9, "");
        check("0칸이면 9번 자리는 보기 줄", ToolBar.zoneOfIndex(noMore, 9) == ToolBar.ZONE_BOTTOM, "");
        check("모자란 칸 수는 마지막 구역으로 — 9·16·6 → 7 로 는다",
                ToolBar.zoneCounts(new int[]{9, 16, 6}, 32)[2] == 7, "");
        check("넘치는 칸 수는 뒤 구역부터 깜는다", ToolBar.zoneCounts(new int[]{9, 20, 7}, 32)[2] == 3, "");
        check("null 칸 수는 기본값", sameIntsArr(ToolBar.zoneCounts(null, 32), c), "");

        // 1열 단추를 접히는 부분으로 옮긴 차례
        String[] o = def.clone();
        int[] oc = c.clone();
        int moved1 = BarPrefs.moveAcrossZones(o, oc, 0, ToolBar.ZONE_MORE, 0);
        check("1열→접히는 부분 — 자리 8", moved1 == 8, "" + moved1);
        String[] foldO = ToolBar.flowItems(false, null, o, oc);
        check("접힘 — 내장이 빠져 15칸", foldO.length == 15 && !has(foldO, "내장"),
                "" + foldO.length);
        check("접힘 — 첫 칸은 외장", foldO[0].equals("외장"), foldO[0]);
        check("접힘 — 파일 정보 뒤가 바로 자세히 (접히는 부분이 빠졌다)",
                foldO[7].equals("파일정보") && foldO[8].equals("자세히"),
                foldO[7] + "/" + foldO[8]);
        String[] openO = ToolBar.flowItems(true, null, o, oc);
        check("펼침 — 32칸 그대로", openO.length == 32, "" + openO.length);
        check("펼침 — 파일 정보 뒤가 내장 (접히는 부분 첫 칸)", openO[7].equals("파일정보")
                && openO[8].equals("내장"), openO[7] + "/" + openO[8]);
        check("펼침 — 내장 뒤가 사진파일", openO[9].equals("사진파일"), openO[9]);

        // 보기 줄 단추를 1열로 끌어오면 접훈 툴바에 나타난다
        String[] o2 = def.clone();
        int[] c2 = c.clone();
        BarPrefs.moveAcrossZones(o2, c2, 25, ToolBar.ZONE_TOP, 0);
        String[] fold2 = ToolBar.flowItems(false, null, o2, c2);
        check("보기 줄→1열 — 접힘이 16칸 (1열 10 + 보기 6)", fold2.length == 16, "" + fold2.length);
        check("보기 줄→1열 — 첫 칸이 자세히", fold2[0].equals("자세히"), fold2[0]);
        check("보기 줄→1열 — 보기 줄 끝은 가·+", fold2[15].equals("가·+"), fold2[15]);

        // 0칸 구역은 접혀도 아무것도 빼지 않는다
        check("접히는 부분 0칸이면 접힘이 32칸", ToolBar.flowItems(false, null, def,
                new int[]{9, 0, 23}).length == 32, "" + ToolBar.flowItems(false, null, def, new int[]{9, 0, 23}).length);
        check("1열 0칸이면 접힘이 보기 줄만", ToolBar.flowItems(false, null, def, new int[]{0, 0, 32}).length == 32,
                "" + ToolBar.flowItems(false, null, def, new int[]{0, 0, 32}).length);
        check("모든 칸이 1열이면 접힘도 32칸", ToolBar.flowItems(false, null, def,
                new int[]{32, 0, 0}).length == 32, "");

        // 칸 수를 안 주면 예전 그대로 — 4인자와 3인자가 같은 흐름
        check("칸 수 null = 3인자 그대로 (접힘)", sameSeq(ToolBar.flowItems(false, null, def, null),
                ToolBar.flowItems(false, null, def)), "");
        check("기본 칸 수 = 3인자 그대로 (펌침)", sameSeq(ToolBar.flowItems(true, null, def, c),
                ToolBar.flowItems(true, null, def)), "");
        check("차례가 비면 칸 수를 줘도 기본 흐름", sameSeq(ToolBar.flowItems(false, null, null,
                new int[]{0, 31, 0}), ToolBar.flowItems(false)), "");

        // 숨김과 칸 수를 함께 쓴다
        String[] hid = ToolBar.flowItems(false, BarPrefs.decode("외장"), def, c);
        check("숨김 + 칸 수 — 15칸, 첫 칸 내장·둘째 최근파일 (외장을 숨김)", hid.length == 15
                && hid[0].equals("내장") && hid[1].equals("최근파일"), "" + hid.length);


        System.out.println();
        System.out.println("ToolBar: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    static boolean has(String[] arr, String s) {
        for (String x : arr) {
            if (x.equals(s)) return true;
        }
        return false;
    }

    /** 기본 구역 칸 수 — BarPrefs.defaultCounts() 와 같은 값. */
    static int[] zoneCountsDefault() {
        return ToolBar.zoneCounts(ToolBar.ZONE_COUNTS_DEFAULT, ToolBar.defaultOrder().length);
    }

    static boolean sameIntsArr(int[] a, int[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) return false;
        }
        return true;
    }

    /** 모든 단추를 숨긴 집합 — [버튼 설정]·[순서 변경] 도 들어 있지만 둘은 늘 보인다. */
    static java.util.Set<String> hiddenAll() {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String s : ToolBar.defaultOrder()) out.add(s);
        return out;
    }

    /**
     * 버튼 폭 근사 — 글자 폭(한글 12.5dp · ASCII 7.5dp, 도스 MONOSPACE 12.5sp) + 좌우 여백 12dp, 최소 34dp.
     * v1.0.14 — ASCII 와 한글을 나눠 잰다(예전엔 모두 13dp 로 잡아 한글을 실제보다 크게 보았다).
     */
    static int[] widthsOf(String[] items) {
        int[] out = new int[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = Math.max(ToolBar.MIN_WIDTH_DP, Math.round(textW(items[i]) + 12));
        }
        return out;
    }

    static float textW(String s) {
        // v1.0.15 — 글자 하나(코드 포인트)를 한 칸으로 센다. 🎤 같은 그림 글자는 UTF-16 으로
        // 두 칸이지만 화면에는 한 글자로 그려지므로, 그대로 세면 폭을 두 배로 잡는다.
        float w = 0f;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            w += cp < 0x80 ? 7.5f : 12.5f;
            i += Character.charCount(cp);
        }
        return w;
    }
}
