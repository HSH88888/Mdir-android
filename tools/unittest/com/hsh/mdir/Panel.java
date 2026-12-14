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
        /** v1.0.7 — SAF 목록에서 온 항목이면 그 document id (아니면 null). */
        String docId;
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

    /**
     * v1.0.26 — 그 목록이 `[최근폴더]`(파일이 최근에 바뀐 폴더 목록)인가.
     * `recentMode` 와 함께 쓰고, 머리줄·상태줄 이름만 `[최근폴더]` 로 바뀐다.
     */
    boolean recentFolders = false;

    // ── v1.0.12 미디어 목록
    /** `[사진파일]`·`[음악파일]`·`[영상파일]`·`[…폴더]` 목록을 보여 주는 중인가 — 종류. */
    int mediaKind = MediaScan.NONE;
    /** 고른 종류 파일이 든 폴더만 보여 주는가 (`[사진폴더]`). */
    boolean mediaFolders = false;

    /**
     * v1.0.15 — [🎤] 로 말해 찾은 결과를 보여 주는 중이면 그 설명("2000년대 · 동영상").
     * null 이면 말로 찾은 목록이 아니다(머리줄·빈 목록 안내에 쓴다).
     */
    String voiceLabel;

    /**
     * 최근 파일·미디어처럼 저장소를 훑은 결과를 보여 주는 중인가.
     * 참이면 [..]·Esc 로 닫고, 항목 이름은 기준 폴더부터의 상대 경로로 보여 준다.
     */
    boolean scanMode() {
        return recentMode || mediaKind != MediaScan.NONE;
    }

    /** 스캔 목록의 이름 — 상태줄·창에 붙인다 (아니면 ""). */
    String scanLabel() {
        if (recentMode) return recentFolders ? "[최근폴더]" : "[최근 파일]";
        if (mediaKind != MediaScan.NONE) return MediaScan.title(mediaKind, mediaFolders);
        return "";
    }

    /** 스캔 목록을 닫는다 — 평소 폴더 목록으로 돌아갈 때. 닫았으면 true. */
    boolean closeScan() {
        if (!scanMode()) return false;
        recentMode = false;
        recentFolders = false;
        mediaKind = MediaScan.NONE;
        mediaFolders = false;
        return true;
    }

    /** 말로 찾은 목록 표시를 지운다 (v1.0.15) — 폴더를 옮기거나 다시 읽을 때. */
    void clearVoice() {
        voiceLabel = null;
    }

    // ── v1.0.7 외장 메모리 폴더 접근(SAF) 모드
    //   safTree 가 있으면 path 는 화면에 보여 줄 이름("1A2B-3C4D/Download")이고,
    //   실제 목록은 safDocId 폴더를 안드로이드 폴더 접근(SAF)으로 읽는다.
    //   그때 Row.fullPath 에는 content:// URI 가 들어간다.
    /** 고른 폴더의 트리 URI — null 이면 평소의 절대 경로 목록. */
    String safTree;
    /** 그 트리의 맨 위 폴더 document id. */
    String safRoot;
    /** 지금 보고 있는 폴더의 document id. */
    String safDocId;
    /** 화면에 보여 줄 맨 위 이름 — "1A2B-3C4D". */
    String safLabel = "";
    /** 맨 위부터 지금 폴더까지 내려온 document id 들. */
    final ArrayList<String> safIds = new ArrayList<>();
    /** 그때 고른 폴더 이름들 — 화면 표시 경로에 쓴다. */
    final ArrayList<String> safNames = new ArrayList<>();

    Panel(String path) {
        this.path = norm(path);
    }

    /** 이 패널이 외장 메모리를 폴더 접근(SAF)으로 보고 있는가. */
    boolean safMode() {
        return safTree != null;
    }

    /** 폴더 접근 모드를 그만둔다 — 내장 메모리로 옮겨 갈 때. */
    void clearSaf() {
        safTree = null;
        safRoot = null;
        safDocId = null;
        safLabel = "";
        safIds.clear();
        safNames.clear();
    }

    /** SAF 모드의 화면 표시 경로 — "1A2B-3C4D/Download". */
    String safDisplayPath() {
        StringBuilder b = new StringBuilder(safLabel == null ? "외장 메모리" : safLabel);
        for (String n : safNames) b.append('/').append(n);
        return b.toString();
    }

    /** 지금 폴더의 한 단계 위 document id — 맨 위면 null. */
    String safParentDocId() {
        if (safIds.isEmpty()) return null;
        int n = safIds.size();
        return n >= 2 ? safIds.get(n - 2) : safRoot;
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
