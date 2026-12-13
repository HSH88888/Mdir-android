package com.hsh.mdir;

/**
 * ToolBar 단위 시험 — v1.0.6 상단 툴바 흐름 배치·[파일 정보] 오른쪽 패널 기하,
 * v1.0.12 사진·음악·영상 단추와 [버튼 설정] 로 끈 항목 빼기.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 항목은 한 줄기다 — 내장 외장 다운로드 사진 음악 영상 문서 최근 파일 파일 정보
 *     / (∨ 안) 사진파일 … 영상폴더 · 1칸 … 노트북 / 가- … 연결 · 버튼 설정.
 *   · 1·3줄(저장소·미디어 바로 가기·보기)은 늘 흐름에 있고, [∨] 로 가운데 줄만 넣고 뺀다.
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
        check("1줄 항목 순서 (v1.0.11 그대로)", same(ToolBar.TOP, "내장", "외장", "다운로드", "사진",
                "문서", "최근 파일", "파일 정보"), java.util.Arrays.toString(ToolBar.TOP));
        check("1줄 두 번째 칸이 외장", "외장".equals(ToolBar.TOP[1]), ToolBar.TOP[1]);
        check("3줄 항목 순서 (v1.0.15 — 끝에 [🎤] 음성)", same(ToolBar.BOTTOM, "가-", "가+", "글자", "자세히",
                "간단", "아이콘", "아-", "아+", "연결", "음성"), java.util.Arrays.toString(ToolBar.BOTTOM));
        check("내림 두 줄", ToolBar.MORE.length == 2, "" + ToolBar.MORE.length);
        check("내림 1줄 = 미디어 8가지", same(ToolBar.MEDIA, "사진파일", "사진폴더", "음악",
                "음악파일", "음악폴더", "영상", "영상파일", "영상폴더"), java.util.Arrays.toString(ToolBar.MEDIA));
        check("내림 2줄 = 배치·환경 6가지 + [버튼 설정]", same(ToolBar.MORE[1], "1칸", "상·하", "좌·우",
                "테마", "키보드", "노트북", "버튼 설정"), java.util.Arrays.toString(ToolBar.MORE[1]));

        String[] folded = ToolBar.flowItems(false);
        check("접힘 = 1줄(7) + 3줄(10) = 17칸", folded.length == 17, "" + folded.length);
        check("접힘 첫 칸은 내장", folded[0].equals("내장"), folded[0]);
        check("접힘 끝 칸은 [🎤] 음성", folded[folded.length - 1].equals("음성"),
                folded[folded.length - 1]);
        check("접힘 — 간단 뒤가 아이콘", folded[11].equals("간단") && folded[12].equals("아이콘"),
                folded[11] + "/" + folded[12]);
        check("접힘 — 아이콘 뒤가 아-·아+ (바로 옆)", folded[13].equals("아-") && folded[14].equals("아+"),
                folded[13] + "/" + folded[14]);
        check("접힘 — 아+ 뒤가 연결 (연결은 그 오른쪽)", folded[15].equals("연결"), folded[15]);
        check("접힘 끝 칸은 [🎤] 음성", folded[16].equals("음성"), folded[16]);
        check("접힘에 배치·환경 없음", !ToolBar.inFolded("노트북"), "");
        check("접힘이 미디어 목록 없음", !ToolBar.inFolded("사진파일"), "");
        check("접힘에 사진 바로 가기", ToolBar.inFolded("사진"), "");
        check("접힘이 [버튼 설정] 없음 (∨ 안)", !ToolBar.inFolded(ToolBar.SETUP), "");

        String[] open = ToolBar.flowItems(true);
        check("펼침 = 17 + 내림 15 = 32칸", open.length == 32, "" + open.length);
        check("펼침 — 파일 정보 뒤가 사진파일", open[6].equals("파일 정보") && open[7].equals("사진파일"),
                open[6] + "/" + open[7]);
        check("펼침 — 영상폴더 뒤가 1칸", open[14].equals("영상폴더") && open[15].equals("1칸"),
                open[14] + "/" + open[15]);
        check("펼침 — 노트북 뒤가 [버튼 설정]", open[20].equals("노트북") && open[21].equals("버튼 설정"),
                open[20] + "/" + open[21]);
        check("펼침 — [버튼 설정] 뒤가 가-", open[22].equals("가-"), open[22]);
        check("[🎤] 음성은 늘 보인다 (접힘)", ToolBar.inFolded("음성"), "");
        check("[🎤] 음성이 내림 영역에 없다", !ToolBar.inDropdown("음성"), "");
        check("줄번호 2 — 음성", ToolBar.rowOf("음성") == ToolBar.ROW_BOTTOM, "" + ToolBar.rowOf("음성"));
        check("펼침 — 아이콘 뒤가 아-", open[27].equals("아이콘") && open[28].equals("아-"),
                open[27] + "/" + open[28]);
        check("펼침 — 맨 끝이 [🎤] 음성", open[31].equals("음성"), open[31]);

        for (String s : ToolBar.TOP) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("줄번호 0 — " + s, ToolBar.rowOf(s) == ToolBar.ROW_TOP, "" + ToolBar.rowOf(s));
        }
        for (String s : ToolBar.BOTTOM) {
            check("늘 보임 — " + s, ToolBar.inFolded(s), s);
            check("내림 영역에 없음 — " + s, !ToolBar.inDropdown(s), s);
        }
        for (String s : new String[]{"1칸", "상·하", "좌·우", "테마", "키보드", "노트북",
                "사진파일", "사진폴더", "음악", "음악파일", "음악폴더", "영상", "영상파일", "영상폴더",
                ToolBar.SETUP}) {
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
        check("접힘 405dp(갤럭시 S25 세로) — 2줄 ([🎤] 를 더해도 그대로)", folded405 == 2, "" + folded405);
        check("접힘 374dp(접힌 폴드) — 3줄", folded374 == 3, "" + folded374);
        check("펼침 374dp — 5줄", open374 == 5, "" + open374);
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

        System.out.println();
        System.out.println("ToolBar: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    /**
     * 버튼 폭 근사 — 글자 폭(한글 12.5dp · ASCII 7.5dp, 도스 MONOSPACE 12.5sp) + 좌우 여백 12dp, 최소 34dp.
     * v1.0.14 — ASCII 와 한글을 나눠 잰다(예전엔 모두 13dp 로 잡아 한글을 실제보다 크게 보았다).
     */
    static int[] widthsOf(String[] items) {
        int[] out = new int[items.length];
        for (int i = 0; i < items.length; i++) {
            // v1.0.15 — [🎤] 는 글리프 하나짜리 좁은 단추(최소 26dp), 나머지는 34dp
            out[i] = Math.max(ToolBar.minWidthDp(items[i]),
                    Math.round(textW(ToolBar.textOf(items[i])) + 12));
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
