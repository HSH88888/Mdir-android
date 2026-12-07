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
