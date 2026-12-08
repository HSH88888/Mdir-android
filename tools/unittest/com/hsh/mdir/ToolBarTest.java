package com.hsh.mdir;

/**
 * ToolBar 단위 시험 — v1.0.4 상단 툴바 구성과 1칸 크게 패널 기하.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 1줄(내장 다운로드 사진 문서 최근 파일)과 3줄(가- 가+ 글자 자세히 간단)은 늘 보인다.
 *   · 2줄(1칸 상·하 좌·우 테마 키보드 노트북)만 [∨] 로 펼친다 — 1줄과 3줄 사이에 들어간다.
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

    public static void main(String[] args) {
        System.out.println("[늘 보이는 줄 — 접힘 2줄 / 펼침 3줄]");
        check("접힘은 2줄", ToolBar.rows(false) == 2, "" + ToolBar.rows(false));
        check("펼치면 3줄", ToolBar.rows(true) == 3, "" + ToolBar.rows(true));

        System.out.println("[1줄 — 저장소·폴더 이동]");
        check("1줄 항목 순서", same(ToolBar.TOP, "내장", "다운로드", "사진", "문서", "최근 파일", "파일 정보"),
                java.util.Arrays.toString(ToolBar.TOP));
        check("파일 정보 토글이 1줄에 있다", ToolBar.rowOf("파일 정보") == ToolBar.ROW_TOP,
                "" + ToolBar.rowOf("파일 정보"));
        for (String s : ToolBar.TOP) {
            check("1줄 늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("1줄 줄번호 0 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_TOP, "" + ToolBar.rowOf(s));
        }

        System.out.println("[3줄 — 보기 (내림 버튼에 넣지 않는다)]");
        check("3줄 항목 순서", same(ToolBar.BOTTOM, "가-", "가+", "글자", "자세히", "간단"),
                java.util.Arrays.toString(ToolBar.BOTTOM));
        for (String s : ToolBar.BOTTOM) {
            check("3줄 늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("3줄은 내림 영역에 없음 — " + s, !ToolBar.inDropdown(s), s);
            check("3줄 줄번호 2 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_BOTTOM, "" + ToolBar.rowOf(s));
        }

        System.out.println("[2줄 — [∨] 로만 펼치는 배치·환경]");
        String[] more = {"1칸", "상·하", "좌·우", "테마", "키보드", "노트북"};
        check("2줄 칸 수", ToolBar.MORE.length == 1 && ToolBar.MORE[0].length == 6,
                "" + ToolBar.MORE.length);
        for (String s : more) {
            check("내림 영역에 있음 — " + s, ToolBar.inDropdown(s), s);
            check("접힘 줄에는 없음 — " + s, !ToolBar.inFolded(s), s);
            check("줄번호 1 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_MORE, "" + ToolBar.rowOf(s));
        }
        check("없는 이름은 -1", ToolBar.rowOf("없는버튼") == -1, "" + ToolBar.rowOf("없는버튼"));
        check("접힘은 ∨", "\u25BC".equals(ToolBar.toggleLabel(false)), ToolBar.toggleLabel(false));
        check("펼침은 ▲", "\u25B2".equals(ToolBar.toggleLabel(true)), ToolBar.toggleLabel(true));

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
}
