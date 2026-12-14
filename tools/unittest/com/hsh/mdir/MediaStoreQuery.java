package com.hsh.mdir;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * `[사진파일]`·`[사진폴더]`·`[음악파일]`·`[음악폴더]`·`[영상파일]`·`[영상폴더]` 의
 * MediaStore 조회 결과 다듬기 (v1.0.13).
 *
 * 안드로이드 `MediaStore` 는 고른 종류(사진·음악·영상)의 파일을
 * `_data`(경로) · `_display_name` · `_size` · `date_modified`(초) 으로 `date_modified DESC`
 * 순서로 돌려준다. 이 클래스는 그 목록을 패널에 담을 두 가지 모양으로 바꾼다:
 *
 *   · {@link #fileRows(List)}   — 파일 그대로 최신순 ([사진파일])
 *   · {@link #folderRows(List, String)} — 그 종류 파일이 든 폴더만, 폴더 안 가장 최신 파일 순 ([사진폴더])
 *   · {@link #recentFolderRows(List, String)} — 파일이 추가·수정된 최신 폴더 순 ([최근폴더], v1.0.26)
 *
 * 구글 안드로이드에 기대지 않는 순수 자바라 `tools/unittest` 가 그대로 돌려 검사한다
 * (`ContentResolver.query` 는 `MainActivity` 가 하고, 여기서는 받아 온 목록만 다룬다).
 * 확장자 규칙은 {@link MediaRule}(= `MediaScan`) 과, 폴더 집계 방식은 Rust
 * `mdir-core::media::media_folders` 와 맞춘다 — 폴백(MediaStore 를 못 읽을 때)과
 * 결과 모양이 같아야 목록이 오락가락하지 않는다.
 */
final class MediaStoreQuery {

    /**
     * `[사진파일]` 등이 한 번에 담는 파일 수 — v1.0.24 에 20,000 → 100,000 으로 늘렸다.
     * 사진이 10만 장을 넘는 저장소(수년치 DCIM·백업 폴더)까지 목록에서 빠지지 않게.
     * Rust 폴백(`mdir-core::media::MAX_FILES`)도 같은 값이다.
     */
    static final int MAX_FILES = 100_000;
    /** `[사진폴더]` 등이 한 번에 담는 폴더 수 (Rust `media::MAX_FOLDERS` 와 같다). */
    static final int MAX_FOLDERS = 2_000;

    /** MediaStore 한 줄 — 파일 경로·이름·크기·수정 시각(유닉스 초). */
    static final class Entry {
        final String path;
        final String name;
        final long size;
        final long mtime;

        Entry(String path, String name, long size, long mtime) {
            this.path = path == null ? "" : path;
            this.name = (name == null || name.isEmpty()) ? nameOf(this.path) : name;
            this.size = size < 0 ? 0 : size;
            this.mtime = mtime < 0 ? 0 : mtime;
        }

        /** 이름의 확장자 (점 없이, 소문자). 없으면 "". */
        String ext() {
            return MediaRule.extOf(name.isEmpty() ? path : name);
        }
    }

    /** 폴더 한 줄 — 폴더 안 그 종류 파일 수와 가장 최신 파일 시각. */
    static final class Folder {
        final String path;
        final String name;
        int count;
        long mtime;

        Folder(String path, String name, int count, long mtime) {
            this.path = path;
            this.name = name;
            this.count = count;
            this.mtime = mtime;
        }
    }

    private MediaStoreQuery() {
    }

    /** 경로의 부모 폴더 — `/a/b/c.jpg` → `/a/b`. 부모가 없으면 `""`. */
    static String parentOf(String path) {
        if (path == null) return "";
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') end--;   // 끝의 `/` 는 이름이 아니다
        int slash = path.lastIndexOf('/', end - 1);
        if (slash <= 0) return "";                              // `/a` 의 부모는 `/` 하나뿐 — 목록에 넣지 않는다
        return path.substring(0, slash);
    }

    /** 경로의 마지막 이름 — `/a/b/c.jpg` → `c.jpg`. */
    static String nameOf(String path) {
        if (path == null) return "";
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') end--;
        int slash = path.lastIndexOf('/', end - 1);
        return end <= 0 ? "" : path.substring(slash + 1, end);
    }

    /**
     * `[최근 파일]` 에 넣어도 되는 경로인가 (v1.0.24) — Rust `recent.rs` 와 같은 규칙.
     *
     * MediaStore.Files 는 기기 안의 모든 파일을 돌려주므로, 사용자가 고른 것이 아닌 곳을 걸른다:
     *   · 숨김 폴더·숨김 파일 (이름이 `.` 로 시작 — `.thumbnails` 등)
     *   · `Android/data` · `Android/obb` (앱 내부 저장소)
     *   · `LOST.DIR` (휴지통)
     * 파일인지(폴더인지)는 부르는 쪽이 `File.isFile()` 로 본다.
     */
    static boolean recentAllowed(String path) {
        if (path == null || path.isEmpty()) return false;
        String[] seg = path.split("/");
        for (int i = 0; i < seg.length; i++) {
            String s = seg[i];
            if (s.isEmpty()) continue;
            if (s.startsWith(".")) return false;                 // 숨김 파일·폴더
            if (s.equals("LOST.DIR")) return false;              // 휴지통
            if (s.equals("Android") && i + 1 < seg.length) {
                String next = seg[i + 1];
                if (next.equals("data") || next.equals("obb")) return false;
            }
        }
        return true;
    }

    /**
     * 파일 목록 — 최신순(수정 시각 내림차순), 같은 시각이면 이름순.
     * 같은 경로가 두 번 나오면(여러 볼륨·여러 컬렉션) 하나만 남기고, `MAX_FILES` 에서 끊는다.
     */
    static ArrayList<Entry> fileRows(List<Entry> items) {
        ArrayList<Entry> rows = new ArrayList<Entry>();
        if (items == null) return rows;
        LinkedHashMap<String, Entry> uniq = new LinkedHashMap<String, Entry>();
        for (Entry e : items) {
            if (e == null || e.path.isEmpty()) continue;
            if (!uniq.containsKey(e.path)) uniq.put(e.path, e);
        }
        rows.addAll(uniq.values());
        sortNewestFirst(rows);
        if (rows.size() > MAX_FILES) rows.subList(MAX_FILES, rows.size()).clear();
        return rows;
    }

    /**
     * `[최근폴더]` 목록 (v1.0.26) — `MediaStore.Files` 에서 최신순으로 받은 항목을 부모 폴더별로
     * 모아 **가장 최근 파일이 추가·수정된 폴더 순**으로 돌려준다.
     *
     * [사진폴더] 의 {@link #folderRows} 와 같은 방식(부모 폴더별 파일 수·가장 최신 시각)이되,
     * 종류를 가리지 않고 `[최근 파일]` 과 같은 자리(`Android/data`·`Android/obb`·`LOST.DIR`·숨김)를
     * 건너뛴다 — {@link #recentAllowed}. 그래야 저장소를 통째로 훑은 목록이 사용자가 고른 곳만 남는다.
     */
    static ArrayList<Folder> recentFolderRows(List<Entry> items, String root) {
        ArrayList<Entry> keep = new ArrayList<Entry>();
        if (items != null) {
            for (Entry e : items) {
                if (e == null || e.path.isEmpty()) continue;
                if (!recentAllowed(e.path)) continue;
                keep.add(e);
            }
        }
        return folderRows(keep, root);
    }

    /**
     * 폴더 목록 — 그 종류 파일이 1개 이상 든 폴더만, 폴더 안 가장 최신 파일 시각 내림차순.
     * `root` 폴더 자체와 `root` 바로 아래 흩어진 파일의 부모는 넣지 않는다
     * (Rust `media_folders` 와 같은 규칙 — 맨 위로 돌아가는 것은 [..] 의 몫).
     */
    static ArrayList<Folder> folderRows(List<Entry> items, String root) {
        ArrayList<Folder> rows = new ArrayList<Folder>();
        if (items == null) return rows;
        String rootNorm = root == null ? "" : trimTrailingSlash(root);
        LinkedHashMap<String, Folder> agg = new LinkedHashMap<String, Folder>();
        for (Entry e : items) {
            if (e == null || e.path.isEmpty()) continue;
            String parent = parentOf(e.path);
            if (parent.isEmpty() || parent.equals(rootNorm)) continue;
            Folder f = agg.get(parent);
            if (f == null) {
                agg.put(parent, new Folder(parent, nameOf(parent), 1, e.mtime));
            } else {
                f.count++;
                if (e.mtime > f.mtime) f.mtime = e.mtime;
            }
        }
        rows.addAll(agg.values());
        sortNewestFirstFolders(rows);
        if (rows.size() > MAX_FOLDERS) rows.subList(MAX_FOLDERS, rows.size()).clear();
        return rows;
    }

    private static String trimTrailingSlash(String s) {
        int end = s.length();
        while (end > 1 && s.charAt(end - 1) == '/') end--;
        return s.substring(0, end);
    }

    /** 최신순 — 수정 시각 내림차순, 같으면 이름(소문자→원문) 오름차순, 마지막은 경로순. */
    static void sortNewestFirst(List<Entry> rows) {
        java.util.Collections.sort(rows, new java.util.Comparator<Entry>() {
            public int compare(Entry a, Entry b) {
                if (a.mtime != b.mtime) return a.mtime > b.mtime ? -1 : 1;
                int c = lower(a.name).compareTo(lower(b.name));
                if (c != 0) return c;
                c = a.name.compareTo(b.name);
                if (c != 0) return c;
                return a.path.compareTo(b.path);
            }
        });
    }

    /** 폴더도 같은 규칙 — 가장 최신 파일 시각 내림차순, 같으면 이름순. */
    static void sortNewestFirstFolders(List<Folder> rows) {
        java.util.Collections.sort(rows, new java.util.Comparator<Folder>() {
            public int compare(Folder a, Folder b) {
                if (a.mtime != b.mtime) return a.mtime > b.mtime ? -1 : 1;
                int c = lower(a.name).compareTo(lower(b.name));
                if (c != 0) return c;
                c = a.name.compareTo(b.name);
                if (c != 0) return c;
                return a.path.compareTo(b.path);
            }
        });
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
