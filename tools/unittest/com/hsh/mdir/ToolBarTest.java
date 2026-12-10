package com.hsh.mdir;

/**
 * ToolBar 단위 시험 — v1.0.6 상단 툴바 흐름 배치·[파일 정보] 오른쪽 패널 기하.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 항목은 한 줄기다 — 내장 외장 다운로드 … 파일 정보 / 1칸 … 노트북 / 가- … 간단.
 *   · 1·3줄(저장소 이동·보기)은 늘 흐름에 있고, 가운데 배치·환경 줄만 [∨] 로 넣고 뺀다.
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
        System.out.println("[항목 순서 — 한 줄기]");
        check("1줄 항목 순서", same(ToolBar.TOP, "내장", "외장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"),
                java.util.Arrays.toString(ToolBar.TOP));
        check("1줄 두 번째 칸이 외장", "외장".equals(ToolBar.TOP[1]), ToolBar.TOP[1]);
        check("3줄 항목 순서", same(ToolBar.BOTTOM, "가-", "가+", "글자", "자세히", "간단", "아이콘", "연결"),
                java.util.Arrays.toString(ToolBar.BOTTOM));
        check("2줄 칸 수", ToolBar.MORE.length == 1 && ToolBar.MORE[0].length == 6,
                "" + ToolBar.MORE.length);

        String[] folded = ToolBar.flowItems(false);
        check("접힘 = 1줄+3줄 (14칸)", folded.length == 14, "" + folded.length);
        check("접힘 첫 칸은 내장", folded[0].equals("내장"), folded[0]);
        check("접힘 끝 칸은 연결", folded[folded.length - 1].equals("연결"),
                folded[folded.length - 1]);
        check("접힘 — 간단 뒤가 아이콘", folded[11].equals("간단") && folded[12].equals("아이콘"),
                folded[11] + "/" + folded[12]);
        check("접힘에 배치·환경 없음", !ToolBar.inFolded("노트북"), "");

        String[] open = ToolBar.flowItems(true);
        check("펼침 = 20칸", open.length == 20, "" + open.length);
        check("펼침 — 파일 정보 뒤가 1칸", open[6].equals("파일 정보") && open[7].equals("1칸"),
                open[6] + "/" + open[7]);
        check("펼침 — 노트북 뒤가 가-", open[12].equals("노트북") && open[13].equals("가-"),
                open[12] + "/" + open[13]);

        for (String s : ToolBar.TOP) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("줄번호 0 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_TOP, "" + ToolBar.rowOf(s));
        }
        for (String s : ToolBar.BOTTOM) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("내림 영역에 없음 — " + s, !ToolBar.inDropdown(s), s);
        }
        for (String s : new String[]{"1칸", "상·하", "좌·우", "테마", "키보드", "노트북"}) {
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

        // 실제 화면 크기 — 접힘 380dp, 펼침 673dp. 버튼 폭은 글자 폭 근사(한글 12.5dp, 여백 12dp, 최소 34dp)
        int[] topW = {37, 37, 62, 37, 37, 63, 63};
        int[] moreW = {37, 49, 49, 62, 74, 86};
        int[] botW = {34, 34, 62, 49, 37};
        int[] foldedW = concat(topW, botW);
        int[] openW = concat(concat(topW, moreW), botW);
        check("접힘 374dp — 2줄", ToolBar.rowsIn(ToolBar.rowOfItems(foldedW, 3f, 374f, 37f)) == 2,
                "" + ToolBar.rowsIn(ToolBar.rowOfItems(foldedW, 3f, 374f, 37f)));
        check("펼침 374dp — 3줄", ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 374f, 37f)) == 3,
                "" + ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 374f, 37f)));
        check("펼침 667dp — 2줄 (오른쪽이 비지 않는다)",
                ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 667f, 37f)) == 2,
                "" + ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 667f, 37f)));
        check("펼침 667dp — 1줄은 아니다", ToolBar.rowsIn(ToolBar.rowOfItems(openW, 3f, 667f, 37f)) != 1, "");

        System.out.println("[파일 정보 — 오른쪽 세로 패널]");
        check("접힘 344dp 는 아래 상자", !ToolBar.infoSideAllowed(344f), "");
        check("폰 세로 411dp 는 아래 상자", !ToolBar.infoSideAllowed(411f), "");
        check("펼친 폴드 673dp 는 오른쪽 패널", ToolBar.infoSideAllowed(673f), "");
        check("가로 800dp 는 오른쪽 패널", ToolBar.infoSideAllowed(800f), "");
        check("세로 패널 폭 200dp", ToolBar.INFO_SIDE_DP == 200, "" + ToolBar.INFO_SIDE_DP);
        check("접힌 손잡이 폭 26dp", ToolBar.INFO_RAIL_DP == 26, "" + ToolBar.INFO_RAIL_DP);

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

        System.out.println();
        System.out.println("ToolBar: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    static int[] concat(int[] a, int[] b) {
        int[] out = new int[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
