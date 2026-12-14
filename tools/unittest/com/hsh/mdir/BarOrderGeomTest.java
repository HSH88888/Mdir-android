package com.hsh.mdir;

/**
 * BarOrderGeom 단위 시험 (v1.0.22) — [순서 변경] 4열 격자의 자리 계산과 손가락 맞히기.
 *
 * 창(BarOrderDialog.Board)이 이 계산을 그대로 써서 판을 그리고 손가락을 받으므로,
 * 여기서 검사하는 값이 곧 화면에서 손가락이 잡는 칸·놓이는 자리다.
 *
 * 수치는 갤럭시 S25 세로 창의 실제 값에 가깝게 잡았다 —
 * 칸 88×50px, 간격 4px, 머리말 22px, 구역 사이 8px.
 */
public class BarOrderGeomTest {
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

    static BarOrderGeom.Geom g() {
        return new BarOrderGeom.Geom(88, 50, 4, 22, 8);
    }

    static boolean is(int[] got, int zone, int at) {
        return got != null && got.length == 2 && got[0] == zone && got[1] == at;
    }

    public static void main(String[] args) {
        BarOrderGeom.Geom g = g();
        int[] c = {8, 16, 7};

        System.out.println("[줄 수 — 4열]");
        check("8칸 = 2줄", BarOrderGeom.rowsOf(8) == 2, "" + BarOrderGeom.rowsOf(8));
        check("16칸 = 4줄", BarOrderGeom.rowsOf(16) == 4, "" + BarOrderGeom.rowsOf(16));
        check("7칸 = 2줄", BarOrderGeom.rowsOf(7) == 2, "" + BarOrderGeom.rowsOf(7));
        check("5칸 = 2줄", BarOrderGeom.rowsOf(5) == 2, "" + BarOrderGeom.rowsOf(5));
        check("1칸 = 1줄", BarOrderGeom.rowsOf(1) == 1, "" + BarOrderGeom.rowsOf(1));
        check("0칸도 1줄 (빈 슬롯)", BarOrderGeom.rowsOf(0) == 1, "" + BarOrderGeom.rowsOf(0));
        check("열은 4개", BarOrderGeom.COLS == 4, "" + BarOrderGeom.COLS);

        System.out.println("[구역 자리 — 기본 칸 수 8·16·7]");
        // 구역 높이 = 머리말 22 + 줄×50 + (줄-1)×4
        check("1열 높이 126", g.zoneHeight(c, 0) == 126, "" + g.zoneHeight(c, 0));
        check("접히는 부분 높이 234", g.zoneHeight(c, 1) == 234, "" + g.zoneHeight(c, 1));
        check("보기 줄 높이 126", g.zoneHeight(c, 2) == 126, "" + g.zoneHeight(c, 2));
        check("구역 위쪽 자리 0 / 134 / 376", g.zoneTop(c, 0) == 0 && g.zoneTop(c, 1) == 134
                && g.zoneTop(c, 2) == 376, g.zoneTop(c, 1) + "/" + g.zoneTop(c, 2));
        check("전체 높이 502 (마지막 여백은 뺀다)", g.contentHeight(c) == 502, "" + g.contentHeight(c));
        check("칸 자리 — 4열 간격", g.cellX(0) == 0 && g.cellX(1) == 92 && g.cellX(3) == 276,
                g.cellX(1) + "/" + g.cellX(3));
        check("칸 자리 — 둘째 줄", g.cellY(c, 0, 1) == 22 + 54, "" + g.cellY(c, 0, 1));
        check("0칸 구역도 1줄을 차지", g.zoneHeight(new int[]{8, 0, 23}, 1) == 72,
                "" + g.zoneHeight(new int[]{8, 0, 23}, 1));

        System.out.println("[손가락이 잡는 칸 — tileAt]");
        check("1열 첫 칸", is(g.tileAt(c, 44, 47), 0, 0), "");
        check("1열 넷째 칸", is(g.tileAt(c, 276 + 44, 47), 0, 3), "");
        check("1열 둘째 줄 첫 칸", is(g.tileAt(c, 44, 47 + 54), 0, 4), "");
        check("접히는 부분 첫 칸", is(g.tileAt(c, 44, 134 + 22 + 25), 1, 0), "");
        check("보기 줄 첫 칸", is(g.tileAt(c, 44, 376 + 22 + 25), 2, 0), "");
        check("머리말은 잡을 칸이 아니다", g.tileAt(c, 44, 10) == null, "");
        check("칸 사이 여백도 아니다", g.tileAt(c, 88, 47) == null, "");
        check("격자 밖", g.tileAt(c, 400, 47) == null, "");
        check("0칸 구역에는 잡을 칸이 없다", g.tileAt(new int[]{8, 0, 23}, 44, 134 + 22 + 25) == null, "");

        System.out.println("[놓일 자리 — insertAt]");
        check("칸 왼쪽 절반 → 그 칸 앞", is(g.insertAt(c, 10, 47), 0, 0), "");
        check("칸 오른쪽 절반 → 그 칸 다음", is(g.insertAt(c, 70, 47), 0, 1), "");
        check("넷째 칸 오른쪽 → 그 줄 끝", is(g.insertAt(c, 276 + 70, 47), 0, 4), "");
        check("머리말 → 그 구역 맨 앞", is(g.insertAt(c, 44, 140), 1, 0), "");
        check("첫 구역 위 → 첫 구역 맨 앞", is(g.insertAt(c, 44, -20), 0, 0), "");
        check("0칸 구역 → 그 구역 맨 앞", is(g.insertAt(new int[]{8, 0, 23}, 44, 134 + 30), 1, 0), "");
        check("마지막 구역 칸 줄 아래 → 맨 끝", is(g.insertAt(c, 10, 376 + 126 + 12), 2, 7), "");
        check("접히는 부분 셋째 줄 둘째 칸 오른쪽 → 10번째 자리",
                is(g.insertAt(c, 92 + 70, 134 + 22 + 2 * 54 + 25), 1, 10), "");
        check("칸 수를 넘는 자리는 칸 수로 자른다", is(g.insertAt(c, 10, 376 + 22 + 54 + 25), 2, 4), "");

        System.out.println("[잡기 → 놓기 — 자리 계산과 이동이 이어진다]");
        // 1열 첫 칸을 접히는 부분 셋째 줄 첫 칸의 오른쪽 절반에 놓는다
        float y = 134 + 22 + 2 * 54 + 25;
        int[] at = g.insertAt(c, 44 + 30, y);
        check("접히는 부분 셋째 줄 둘째 자리", is(at, 1, 9), at == null ? "null" : at[0] + "/" + at[1]);
        String[] order = ToolBar.defaultOrder();
        int[] counts = c.clone();
        int idx = BarPrefs.moveAcrossZones(order, counts, 0, at[0], at[1]);
        check("옮긴 자리 = 칸 수 기준 7 + 9", idx == 16, "" + idx);
        check("옮긴 단추가 그 자리에", order[16].equals("내장"), order[16]);
        check("칸 수 7 · 17 · 8 (합 32 — v1.0.26 단추 32개)", counts[0] == 7 && counts[1] == 17 && counts[2] == 8,
                counts[0] + "/" + counts[1] + "/" + counts[2]);
        check("새 칸 수에서도 같은 자리를 가리킨다", is(g.tileAt(counts, 44, y), 1, 8),
                "");

        // 0칸이 된 구역의 빈 슬롯에 다시 놓기
        int[] zero = {8, 0, 23};
        String[] o2 = ToolBar.defaultOrder();
        int idx2 = BarPrefs.moveAcrossZones(o2, zero, 3, 1, g.insertAt(zero, 44, 134 + 30)[1]);
        check("0칸 구역에 놓으면 그 구역 첫 칸", idx2 == 7 && zero[1] == 1, idx2 + "/" + zero[1]);
        check("0칸 구역이 1줄로 다시 생긴다", g.zoneHeight(zero, 1) == 72, "" + g.zoneHeight(zero, 1));

        // 칸 줄이 늘어 구역 아래 자리가 밀린다
        int[] wide = {7, 17, 7};
        check("접히는 부분 17칸은 5줄", BarOrderGeom.rowsOf(wide[1]) == 5, "" + BarOrderGeom.rowsOf(wide[1]));
        check("17칸이면 보기 줄이 한 줄(54px) 더 내려간다", g.zoneTop(wide, 2) == g.zoneTop(c, 2) + 54,
                g.zoneTop(wide, 2) + " vs " + g.zoneTop(c, 2));

        System.out.println();
        System.out.println("BarOrderGeom: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
