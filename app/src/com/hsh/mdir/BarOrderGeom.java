package com.hsh.mdir;

/**
 * [순서 변경] 창의 4열 격자 기하 (v1.0.22) — 구역별 칸 수가 정한 자리 계산과 손가락 맞히기.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌린다.
 * 창({@link BarOrderDialog})이 이 계산을 그대로 써서 판을 그리고 손가락을 받으므로,
 * 시험이 실제 화면과 어긋나지 않는다.
 *
 * 격자는 구역마다 **머리말 한 줄 + 4열 칸들**이고, 구역 사이에 여백이 있다.
 *   ┌ 머리말(22dp) ─────────────────┐
 *   │ [0][1][2][3]                   │  ← tileH
 *   │ [4][5]                         │
 *   └────────────────────────────┘  ← zoneGap
 *
 * 칸 수가 0 인 구역도 **1줄 높이의 빈 슬롯**을 차지한다(`이 구역으로 끌어다 놓기`).
 * 그래서 칸 수가 바뀌면 머리말 아래 자리가 통째로 밀리고, 이 계산이 매번 다시 나온다.
 */
final class BarOrderGeom {

    /** 격자 열 수 — 창과 같다(4열). */
    static final int COLS = 4;

    /** 칸 수가 몇 줄이 되는가 — 0칸도 1줄(빈 슬롯). */
    static int rowsOf(int cells) {
        return (Math.max(1, cells) + COLS - 1) / COLS;
    }

    /**
     * 한 크기의 격자 — 칸 폭·높이와 사이 여백(px). 창이 한 번 만들어 계속 쓴다.
     */
    static final class Geom {
        final int tileW;
        final int tileH;
        final int gap;
        final int headerH;
        final int zoneGap;

        Geom(int tileW, int tileH, int gap, int headerH, int zoneGap) {
            this.tileW = Math.max(1, tileW);
            this.tileH = Math.max(1, tileH);
            this.gap = Math.max(0, gap);
            this.headerH = Math.max(0, headerH);
            this.zoneGap = Math.max(0, zoneGap);
        }

        /** 칸 하나의 왼쪽 자리 — 열 번호(0…3). */
        int cellX(int col) {
            return col * (tileW + gap);
        }

        /** 칸 하나의 위쪽 자리 — 구역과 그 구역 안 줄 번호. 칸 수가 바뀌면 구역 위쪽 자리도 바뀐다. */
        int cellY(int[] counts, int zone, int row) {
            return zoneTop(counts, zone) + headerH + row * (tileH + gap);
        }

        /** 이 구역이 차지하는 높이 — 머리말 + 줄들 + 줄 사이. */
        int zoneHeight(int[] counts, int zone) {
            int rows = rowsOf(count(counts, zone));
            return headerH + rows * tileH + (rows - 1) * gap;
        }

        /** 이 구역의 위쪽 자리 — 앞 구역들의 높이 + 구역 사이 여백. */
        int zoneTop(int[] counts, int zone) {
            int y = 0;
            int zones = counts == null ? 0 : counts.length;
            for (int z = 0; z < zone && z < zones; z++) {
                y += zoneHeight(counts, z) + zoneGap;
            }
            return y;
        }

        /** 격자 전체 높이 — 마지막 구역 뒤의 여백은 빼다. */
        int contentHeight(int[] counts) {
            int zones = counts == null ? 0 : counts.length;
            if (zones == 0) return tileH;
            int y = 0;
            for (int z = 0; z < zones; z++) y += zoneHeight(counts, z) + zoneGap;
            return Math.max(tileH, y - zoneGap);
        }

        /**
         * 이 자리가 어느 구역인가 — 머리말·줄 사이·빈 구역 모두 그 구역으로 센다.
         * 첫 구역보다 위면 첫 구역, 마지막 구역보다 아래면 마지막 구역.
         */
        int zoneAt(int[] counts, float y) {
            int zones = counts == null ? 0 : counts.length;
            if (zones == 0) return -1;
            for (int z = 0; z < zones; z++) {
                if (y < zoneTop(counts, z) + zoneHeight(counts, z)) return z;
            }
            return zones - 1;
        }

        /**
         * 이 자리에 놓인 칸 — {구역, 그 구역 안 자리}, 없으면 null.
         * 손가락을 잡을 때만 쓴다(머리말·빈 슬롯·여백은 잡을 칸이 아니다).
         */
        int[] tileAt(int[] counts, float x, float y) {
            if (counts == null) return null;
            for (int z = 0; z < counts.length; z++) {
                int n = count(counts, z);
                for (int i = 0; i < n; i++) {
                    int tx = cellX(i % COLS);
                    int ty = cellY(counts, z, i / COLS);
                    if (x >= tx && x < tx + tileW && y >= ty && y < ty + tileH) {
                        return new int[]{z, i};
                    }
                }
            }
            return null;
        }

        /**
         * 이 자리가 가리키는 **삽입 자리** — {구역, 그 구역 목록에서의 자리(0…칸 수)}.
         *
         *   · 칸의 오른쪽 절반이면 그 칸 **다음**에, 왼쪽 절반이면 그 칸 **앞**에 넣는다.
         *   · 머리말이거나 0칸 구역의 빈 슬롯이면 그 구역 **맨 앞**.
         *   · 마지막 구역 아래(격자 밖)면 마지막 구역 **맨 끝**.
         */
        int[] insertAt(int[] counts, float x, float y) {
            int z = zoneAt(counts, y);
            if (z < 0) return null;
            int n = count(counts, z);
            if (n <= 0) return new int[]{z, 0};
            int tilesTop = zoneTop(counts, z) + headerH;
            if (y < tilesTop) return new int[]{z, 0};          // 머리말 — 그 구역 맨 앞
            int rows = rowsOf(n);
            int blockBottom = tilesTop + rows * tileH + (rows - 1) * gap;
            if (y >= blockBottom) return new int[]{z, n};       // 칸 줄 아래 — 그 구역 맨 끝
            int pitch = tileH + gap;
            int row = pitch <= 0 ? 0 : (int) ((y - tilesTop) / (float) pitch);
            if (row < 0) row = 0;
            if (row > rows - 1) row = rows - 1;
            int col = (int) ((x + gap / 2f) / (float) (tileW + gap));
            if (col < 0) col = 0;
            if (col > COLS - 1) col = COLS - 1;
            int local = row * COLS + col;
            if (x > cellX(col) + tileW / 2f) local++;          // 오른쪽 절반 — 그 다음
            if (local < 0) local = 0;
            if (local > n) local = n;
            return new int[]{z, local};
        }

        private static int count(int[] counts, int zone) {
            if (counts == null || zone < 0 || zone >= counts.length) return 0;
            return Math.max(0, counts[zone]);
        }
    }

    private BarOrderGeom() {
    }
}
