package com.hsh.mdir;

import java.util.ArrayList;
import java.util.LinkedHashSet;

/**
 * 한쪽 패널의 상태. MDIR 의 패널 하나에 해당한다.
 *
 * 커서(cursor)는 화면 맨 윗줄(top) 기준으로 몇 번째 줄인지와 함께 관리한다.
 * 선택(marks)은 경로 문자열 집합이라, 다시 읽어도 선택이 유지된다.
 */
class Panel {

    static class Row {
        String name;
        String fullPath;
        boolean isDir;
        long size;
        long mtime;
        String ext = "";
        boolean hidden;
        /** 목록 맨 위의 ".." 항목 */
        boolean parent;
        /** F9 검색 결과에서 온 항목이면 검색 기준 폴더 */
        String fromRoot;

        String display() {
            return isDir && !parent ? name + "\\" : name;
        }
    }

    String path;
    ArrayList<Row> rows = new ArrayList<>();
    int cursor = 0;
    int top = 0;
    LinkedHashSet<String> marks = new LinkedHashSet<>();

    /** F9 검색 결과를 보여 주는 중인가. */
    boolean searchMode = false;
    String searchPattern = "";
    String searchRoot = "";

    /** `[최근 파일]` 목록을 보여 주는 중인가 (누르면 최신순으로 다시 훑는다). */
    boolean recentMode = false;

    Panel(String path) {
        this.path = norm(path);
    }

    /** 끝의 '/' 를 지운 경로 ("/" 는 그대로). */
    static String norm(String p) {
        if (p == null || p.isEmpty()) return "/";
        String s = p;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    Row current() {
        if (cursor < 0 || cursor >= rows.size()) return null;
        return rows.get(cursor);
    }

    int count() {
        return rows.size();
    }

    int dirCount() {
        int n = 0;
        for (Row r : rows) if (r.isDir && !r.parent) n++;
        return n;
    }

    int fileCount() {
        int n = 0;
        for (Row r : rows) if (!r.isDir) n++;
        return n;
    }

    void toggleMark() {
        Row r = current();
        if (r == null || r.parent) return;
        if (!marks.remove(r.fullPath)) marks.add(r.fullPath);
    }

    boolean isMarked(Row r) {
        return r.fullPath != null && marks.contains(r.fullPath);
    }

    /** 선택된 항목이 있으면 그 목록, 없으면 커서 항목 하나. */
    ArrayList<String> targets() {
        ArrayList<String> out = new ArrayList<>();
        if (!marks.isEmpty()) {
            out.addAll(marks);
            return out;
        }
        Row r = current();
        if (r != null && !r.parent) out.add(r.fullPath);
        return out;
    }

    /**
     * 간단 보기(다단 열)에서 커서를 열 하나 옆으로 옮긴다.
     * 항목은 위에서 아래로 채우고 다음 열로 넘어가므로, 한 열은 rows 개다.
     * 첫 열에서 ◀ 이면 그대로, 마지막 열에서 ▶ 이면 그대로 둔다.
     */
    void moveColumn(int dir, int rows) {
        int n = count();
        if (n == 0) return;
        int step = Math.max(1, rows);
        int totalCols = (n + step - 1) / step;
        int col = cursor / step;
        int row = cursor % step;
        col += dir;
        if (col < 0) col = 0;
        if (col > totalCols - 1) col = totalCols - 1;
        int idx = col * step + row;
        if (idx > n - 1) idx = n - 1;
        if (idx < 0) idx = 0;
        cursor = idx;
    }

    /**
     * 간단 보기에서 화면 맨 왼쪽 열을 고른다 — top 은 늘 rows 의 배수이고,
     * 커서가 보이는 열 안에 들어오게 한다.
     */
    void clampGrid(int rows, int cols) {
        int n = count();
        if (n == 0) {
            cursor = 0;
            top = 0;
            return;
        }
        int step = Math.max(1, rows);
        int visibleCols = Math.max(1, cols);
        if (cursor < 0) cursor = 0;
        if (cursor > n - 1) cursor = n - 1;
        int totalCols = (n + step - 1) / step;
        int curCol = cursor / step;
        int firstCol = top / step;
        if (curCol < firstCol) firstCol = curCol;
        if (curCol >= firstCol + visibleCols) firstCol = curCol - visibleCols + 1;
        int maxFirst = Math.max(0, totalCols - visibleCols);
        if (firstCol > maxFirst) firstCol = maxFirst;
        if (firstCol < 0) firstCol = 0;
        top = firstCol * step;
    }

    /** 화면 절반(한 페이지) 이동. */
    void page(int dir, int visibleRows) {
        int step = Math.max(1, visibleRows - 1);
        int n = rows.size();
        if (n == 0) return;
        cursor = Math.max(0, Math.min(n - 1, cursor + dir * step));
        if (cursor < top) top = cursor;
        if (cursor >= top + visibleRows) top = cursor - visibleRows + 1;
        if (top > Math.max(0, n - visibleRows)) top = Math.max(0, n - visibleRows);
    }

    String parentPath() {
        if (path == null) return "/";
        String p = norm(path);
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        int i = p.lastIndexOf('/');
        if (i <= 0) return "/";
        return p.substring(0, i);
    }

    static String join(String dir, String name) {
        if (dir.endsWith("/")) return dir + name;
        return dir + "/" + name;
    }
}
