package com.hsh.mdir;

/**
 * IconGrid 단위 시험 — [아이콘 ▾] 격자 보기의 열 수·타일 기하·스크롤 (v1.0.9).
 *
 * 사용자 요청: [아이콘 ▾] 창에서 2·3·4·5·6·8열을 바로 고르고, 고른 열 수에 맞춰 타일이
 * 커졌다 작아진다. 두 손가락 핀치로도 열 수가 바뀌고, 한 손가락 스크롤·관성은 그대로다.
 */
public class IconGridTest {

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

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    public static void main(String[] args) {
        System.out.println("[열 수 여섯 가지]");
        check("여섯 가지", IconGrid.count() == 6, "" + IconGrid.count());
        check("2열 = 아주 크게", "2열 (아주 크게)".equals(IconGrid.optionLabel(0)), IconGrid.optionLabel(0));
        check("3열 = 크게", "3열 (크게)".equals(IconGrid.optionLabel(1)), IconGrid.optionLabel(1));
        check("4열 = 보통", "4열 (보통)".equals(IconGrid.optionLabel(2)), IconGrid.optionLabel(2));
        check("5열 = 작게", "5열 (작게)".equals(IconGrid.optionLabel(3)), IconGrid.optionLabel(3));
        check("6열 = 아주 작게", "6열 (아주 작게)".equals(IconGrid.optionLabel(4)), IconGrid.optionLabel(4));
        check("8열 = 빽빽", "8열 (빽빽)".equals(IconGrid.optionLabel(5)), IconGrid.optionLabel(5));
        check("글자 여섯 줄", IconGrid.optionLabels().length == 6, "");
        check("자동은 0", IconGrid.AUTO == 0, "" + IconGrid.AUTO);
        check("기준 타일 95dp", near(IconGrid.TILE_DP, 95f), "" + IconGrid.TILE_DP);

        System.out.println("[자동 열 수 — 화면 폭 기준 (v1.0.14)]");
        check("S25 세로 411dp → 4열", IconGrid.defaultColsForWidth(411f) == 4,
                "" + IconGrid.defaultColsForWidth(411f));
        check("2칸 분할 200dp → 2열", IconGrid.defaultColsForWidth(200f) == 2,
                "" + IconGrid.defaultColsForWidth(200f));
        check("좌·우 절반 205dp → 2열", IconGrid.defaultColsForWidth(205f) == 2,
                "" + IconGrid.defaultColsForWidth(205f));
        check("갤럭시 폴드 펼침 673dp → 6열", IconGrid.defaultColsForWidth(673f) == 6,
                "" + IconGrid.defaultColsForWidth(673f));
        check("가로 800dp → 8열", IconGrid.defaultColsForWidth(800f) == 8,
                "" + IconGrid.defaultColsForWidth(800f));
        check("아주 넓어도 8열", IconGrid.defaultColsForWidth(2000f) == 8,
                "" + IconGrid.defaultColsForWidth(2000f));
        check("아주 좁아도 2열", IconGrid.defaultColsForWidth(120f) == 2,
                "" + IconGrid.defaultColsForWidth(120f));
        check("폭 0 → 2열", IconGrid.defaultColsForWidth(0f) == 2, "" + IconGrid.defaultColsForWidth(0f));
        check("허용 목록 안의 값만 (2·3·4·5·6·8)",
                IconGrid.indexOf(IconGrid.defaultColsForWidth(380f)) >= 0, "");
        check("자동(0) → 폭으로 계산", IconGrid.resolveCols(IconGrid.AUTO, 411f) == 4,
                "" + IconGrid.resolveCols(IconGrid.AUTO, 411f));
        check("직접 고른 6열은 그대로", IconGrid.resolveCols(6, 411f) == 6,
                "" + IconGrid.resolveCols(6, 411f));
        check("직접 고른 7열은 6열로 다듬기", IconGrid.resolveCols(7, 411f) == 6,
                "" + IconGrid.resolveCols(7, 411f));

        System.out.println("[열 수 다듬기]");
        check("7 → 6 또는 8? 가장 가까운 6", IconGrid.clampCols(7) == 6, "" + IconGrid.clampCols(7));
        check("1 → 2", IconGrid.clampCols(1) == 2, "" + IconGrid.clampCols(1));
        check("99 → 8", IconGrid.clampCols(99) == 8, "" + IconGrid.clampCols(99));
        check("4 그대로", IconGrid.clampCols(4) == 4, "" + IconGrid.clampCols(4));
        check("5의 자리 = 3", IconGrid.indexOf(5) == 3, "" + IconGrid.indexOf(5));
        check("번호 밖 → 끝", IconGrid.at(-1) == 2 && IconGrid.at(9) == 8, "");

        System.out.println("[핀치 — 벌리면 커지고(열 줄임) 오므리면 작아진다]");
        check("4열에서 벌리면 3열", IconGrid.zoom(4, -1) == 3, "" + IconGrid.zoom(4, -1));
        check("4열에서 오므리면 5열", IconGrid.zoom(4, 1) == 5, "" + IconGrid.zoom(4, 1));
        check("2열에서 더 벌려도 2열", IconGrid.zoom(2, -1) == 2, "" + IconGrid.zoom(2, -1));
        check("8열에서 더 오므려도 8열", IconGrid.zoom(8, 1) == 8, "" + IconGrid.zoom(8, 1));
        check("이전 열 수", IconGrid.prevCols(5) == 4, "" + IconGrid.prevCols(5));
        check("다음 열 수", IconGrid.nextCols(5) == 6, "" + IconGrid.nextCols(5));

        System.out.println("[타일 폭 — 열이 많을수록 작다]");
        float w4 = IconGrid.tileW(1000, 8f, 6f, 4);
        float w6 = IconGrid.tileW(1000, 8f, 6f, 6);
        check("4열 타일 폭", near(w4, (1000 - 16 - 18) / 4f), "" + w4);
        check("6열 타일 폭", near(w6, (1000 - 16 - 30) / 6f), "" + w6);
        check("6열이 더 작다", w6 < w4, w6 + " < " + w4);
        check("한 줄 합이 화면 폭과 같다", near(w4 * 4 + 6 * 3 + 16, 1000f), "" + (w4 * 4 + 18 + 16));
        check("폭이 0 이어도 1px", IconGrid.tileW(0, 8f, 6f, 8) >= 1f, "" + IconGrid.tileW(0, 8f, 6f, 8));
        check("그림 상자 = 정사각", near(IconGrid.thumbH(120f), 120f), "" + IconGrid.thumbH(120f));
        check("줄 높이 = 그림+이름+간격", near(IconGrid.rowH(120f, 14f, 6f), 140f), "" + IconGrid.rowH(120f, 14f, 6f));

        System.out.println("[보이는 줄 수]");
        check("600px / 140px = 4줄", IconGrid.rowsVisible(600, 140f) == 4, "" + IconGrid.rowsVisible(600, 140f));
        check("작아도 1줄", IconGrid.rowsVisible(50, 140f) == 1, "" + IconGrid.rowsVisible(50, 140f));
        check("높이 0 이어도 1줄", IconGrid.rowsVisible(0, 140f) == 1, "");

        System.out.println("[항목 번호 ↔ 줄·칸]");
        check("101개 4열 = 26줄", IconGrid.rowCount(101, 4) == 26, "" + IconGrid.rowCount(101, 4));
        check("100개 4열 = 25줄", IconGrid.rowCount(100, 4) == 25, "" + IconGrid.rowCount(100, 4));
        check("빈 목록 = 0줄", IconGrid.rowCount(0, 4) == 0, "" + IconGrid.rowCount(0, 4));
        check("2줄 3칸 = 11번", IconGrid.index(2, 3, 4, 100) == 11, "" + IconGrid.index(2, 3, 4, 100));
        check("범위 밖 = -1", IconGrid.index(0, 4, 4, 100) == -1, "" + IconGrid.index(0, 4, 4, 100));
        check("마지막 칸 밖 = -1", IconGrid.index(25, 0, 4, 100) == -1, "" + IconGrid.index(25, 0, 4, 100));
        check("11번의 줄 = 2", IconGrid.rowOf(11, 4) == 2, "" + IconGrid.rowOf(11, 4));
        check("11번의 칸 = 3", IconGrid.colOf(11, 4) == 3, "" + IconGrid.colOf(11, 4));
        check("3줄 첫 항목 = 12", IconGrid.firstOfRow(3, 4) == 12, "" + IconGrid.firstOfRow(3, 4));
        check("13번은 3줄", IconGrid.rowAt(13, 4) == 3, "" + IconGrid.rowAt(13, 4));

        System.out.println("[커서가 보이게 하는 첫 줄]");
        check("커서 5, 첫 줄 0, 3줄 보임 → 0",
                IconGrid.firstRowFor(5, 0, 3, 100, 4) == 0, "" + IconGrid.firstRowFor(5, 0, 3, 100, 4));
        check("커서 40(10줄), 첫 줄 0, 3줄 보임 → 8",
                IconGrid.firstRowFor(40, 0, 3, 100, 4) == 8, "" + IconGrid.firstRowFor(40, 0, 3, 100, 4));
        check("커서 4(1줄), 첫 줄 10 → 1",
                IconGrid.firstRowFor(4, 10, 3, 100, 4) == 1, "" + IconGrid.firstRowFor(4, 10, 3, 100, 4));
        check("끝에서는 빈 화면이 생기지 않는다 (100개·4열·3줄 → 22)",
                IconGrid.firstRowFor(99, 30, 3, 100, 4) == 22, "" + IconGrid.firstRowFor(99, 30, 3, 100, 4));
        check("머리줄 글자", "1,2".equals("1,2") && IconGrid.headLabel(1204, 4).equals("1204개 4열"),
                IconGrid.headLabel(1204, 4));

        System.out.println("[이름 두 줄 (v1.0.16)]");
        check("이름 줄 수 = 2", IconGrid.LABEL_LINES == 2, "" + IconGrid.LABEL_LINES);
        check("이름 영역 = 두 줄 + 여백", near(IconGrid.labelH(14f), 30.1f), "" + IconGrid.labelH(14f));
        check("둘째 줄은 한 줄 + 여백만큼 내려간다", near(IconGrid.lineTop(14f, 1), 16.1f), "" + IconGrid.lineTop(14f, 1));
        check("첫 줄은 꼭대기", near(IconGrid.lineTop(14f, 0), 0f), "" + IconGrid.lineTop(14f, 0));
        check("둘째 줄 바닥 = 이름 영역 바닥",
                near(IconGrid.lineTop(14f, 1) + 14f, IconGrid.labelH(14f)),
                "" + (IconGrid.lineTop(14f, 1) + 14f));
        check("두 줄 줄 높이 = 그림 + 이름 영역 + 간격",
                near(IconGrid.rowH(120f, IconGrid.labelH(14f), 6f), 156.1f),
                "" + IconGrid.rowH(120f, IconGrid.labelH(14f), 6f));
        check("600px 에 두 줄 줄 높이 156.1px → 3줄 (한 줄 140px 때는 4줄)",
                IconGrid.rowsVisible(600, IconGrid.rowH(120f, IconGrid.labelH(14f), 6f)) == 3
                        && IconGrid.rowsVisible(600, IconGrid.rowH(120f, 14f, 6f)) == 4,
                "" + IconGrid.rowsVisible(600, IconGrid.rowH(120f, IconGrid.labelH(14f), 6f)));

        System.out.println("[이름 줄바꿈 — 글자당 10px · 폭 100px = 10자]");
        IconGrid.Width w10 = new IconGrid.Width() {
            @Override
            public float of(String s) {
                return s.length() * 10f;
            }
        };
        String[] r0 = IconGrid.wrapName(null, 100f, w10);
        check("null 은 빈 두 줄", r0.length == 2 && r0[0].isEmpty() && r0[1].isEmpty(), "");
        String[] r1 = IconGrid.wrapName("a.txt", 100f, w10);
        check("짧은 이름은 한 줄", "a.txt".equals(r1[0]) && r1[1].isEmpty(), r1[0] + " / " + r1[1]);
        String[] r2 = IconGrid.wrapName("0123456789", 100f, w10);
        check("꽉 차는 10자도 한 줄", "0123456789".equals(r2[0]) && r2[1].isEmpty(), r2[0] + " / " + r2[1]);
        String[] r3 = IconGrid.wrapName("0123456789a", 100f, w10);
        check("11자는 두 줄 (둘째 줄 … 없음)", "0123456789".equals(r3[0]) && "a".equals(r3[1]),
                r3[0] + " / " + r3[1]);
        String[] r4 = IconGrid.wrapName("Download/A/WalkieTalkie.apk", 100f, w10);
        check("경로는 / 에서 나누고 둘째 줄만 …", "Download/".equals(r4[0]) && "A/WalkieT\u2026".equals(r4[1]),
                r4[0] + " / " + r4[1]);
        String[] r5 = IconGrid.wrapName("Annual Report 2026 Final.pdf", 100f, w10);
        check("공백에서 나누고 둘째 줄은 …", "Annual".equals(r5[0]) && "Report 20\u2026".equals(r5[1]),
                r5[0] + " / " + r5[1]);
        String[] r6 = IconGrid.wrapName("MyDocumentsReport2026.pdf", 100f, w10);
        check("경계가 없으면 글자 사이에서 나눔", "MyDocument".equals(r6[0]) && "sReport20\u2026".equals(r6[1]),
                r6[0] + " / " + r6[1]);
        String[] r7 = IconGrid.wrapName("사진모음보관함", 100f, w10);
        check("한글도 10자씩", "사진모음보관함".equals(r7[0]) && r7[1].isEmpty(), r7[0] + " / " + r7[1]);
        String[] r8 = IconGrid.wrapName("0123456789", 10f, w10);
        check("한 글자 폭이면 … 하나", "0".equals(r8[0]) && "\u2026".equals(r8[1]), r8[0] + " / " + r8[1]);
        String[] r9 = IconGrid.wrapName("a b", 20f, w10);
        check("경계에서 잘라도 첫 줄은 빈 글자가 아니다", !r9[0].isEmpty(), r9[0] + " / " + r9[1]);
        String[] all = {"Download/A/WalkieTalkie.apk", "Annual Report 2026 Final.pdf",
                "MyDocumentsReport2026.pdf", "0123456789abcdefghij", "a", "사진모음보관함2026년"};
        boolean fits = true;
        boolean twoMax = true;
        for (String nm : all) {
            String[] ls = IconGrid.wrapName(nm, 100f, w10);
            if (ls.length != 2) twoMax = false;
            for (String ln : ls) if (ln.length() * 10f > 100f) fits = false;
        }
        check("어떤 이름도 두 줄을 넘지 않는다", twoMax, "");
        check("어떤 줄도 타일 폭을 넘지 않는다", fits, "");

        System.out.println("[타일 이름 글자 크기 — 목록 글자 크기를 따라간다 (v1.0.17)]");
        check("상한 비율 = 0.24", near(IconGrid.NAME_MAX_RATIO, 0.24f), "" + IconGrid.NAME_MAX_RATIO);
        check("바닥 = 12dp", near(IconGrid.NAME_MIN_DP, 12f), "" + IconGrid.NAME_MIN_DP);
        check("줄 높이 비율 = 1.25", near(IconGrid.LINE_RATIO, 1.25f), "" + IconGrid.LINE_RATIO);
        // tileW 100px → 상한 24px (바닥 12px 보다 크다)
        check("기본 13.5px · 타일 100px → 13.5 (글자 크기를 그대로 따른다)",
                near(IconGrid.nameSize(13.5f, 100f, 12f), 13.5f), "" + IconGrid.nameSize(13.5f, 100f, 12f));
        check("27px · 타일 100px → 타일 상한 24",
                near(IconGrid.nameSize(27f, 100f, 12f), 24f), "" + IconGrid.nameSize(27f, 100f, 12f));
        check("9px · 타일 100px → 9 (작아질 때도 따라간다)",
                near(IconGrid.nameSize(9f, 100f, 12f), 9f), "" + IconGrid.nameSize(9f, 100f, 12f));
        check("27px · 타일 40px → 바닥 12 (너무 좁으면 12 에서 멈춤)",
                near(IconGrid.nameSize(27f, 40f, 12f), 12f), "" + IconGrid.nameSize(27f, 40f, 12f));
        check("13.5px · 타일 40px → 12 (좁은 타일은 12 로 올린다)",
                near(IconGrid.nameSize(13.5f, 40f, 12f), 12f), "" + IconGrid.nameSize(13.5f, 40f, 12f));
        check("글자가 커지면 타일 이름도 커진다 (12.5 → 16.9)",
                IconGrid.nameLineH(IconGrid.nameSize(18f, 200f, 12f))
                        > IconGrid.nameLineH(IconGrid.nameSize(13.5f, 200f, 12f)), "");
        check("5열 타일 79px · 13.5px → 13.5 (5열에서도 글자가 커진다)",
                near(IconGrid.nameSize(13.5f, 79f, 12f), 13.5f), "" + IconGrid.nameSize(13.5f, 79f, 12f));
        check("8열 타일 48px · 27px → 12 (좁은 타일은 12 에서 안전)",
                near(IconGrid.nameSize(27f, 48f, 12f), 12f), "" + IconGrid.nameSize(27f, 48f, 12f));
        check("이름 한 줄 높이 = 글자 × 1.25", near(IconGrid.nameLineH(16f), 20f),
                "" + IconGrid.nameLineH(16f));
        check("한 줄 높이도 최소 1px", IconGrid.nameLineH(0f) >= 1f, "" + IconGrid.nameLineH(0f));
        check("이름 영역 · 줄 높이 · 타일 줄 높이가 값으로 이어진다",
                near(IconGrid.rowH(100f, IconGrid.labelH(IconGrid.nameLineH(13.5f)), 4f),
                        100f + IconGrid.labelH(IconGrid.nameLineH(13.5f)) + 4f), "");
        check("글자가 커지면 타일 한 줄도 높아져 보이는 줄이 줄어든다",
                IconGrid.rowsVisible(500, IconGrid.rowH(100f,
                        IconGrid.labelH(IconGrid.nameLineH(IconGrid.nameSize(27f, 100f, 12f))), 4f))
                        < IconGrid.rowsVisible(500, IconGrid.rowH(100f,
                        IconGrid.labelH(IconGrid.nameLineH(IconGrid.nameSize(13.5f, 100f, 12f))), 4f)),
                "");

        System.out.println();
        System.out.println("IconGrid: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
