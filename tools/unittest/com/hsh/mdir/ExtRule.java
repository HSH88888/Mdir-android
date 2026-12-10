package com.hsh.mdir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 외장 메모리(SD카드 · USB OTG) 관련 순수 자바 규칙 — v1.0.7.
 *
 * 안드로이드 의존이 없어 tools/unittest 에서 그대로 돌려 검사한다.
 * 실제 볼륨을 찾고 폴더 접근(SAF) 권한을 다루는 쪽은 {@link ExtStorage} 가 맡는다.
 *
 * · {@link #looksLikeVolumeId(String)}   /storage 아래 볼륨 ID 모양("1A2B-3C4D")
 * · {@link #isExternalPath(String)}      이 경로가 외장(SD·USB)인가 — 내장은 /storage/emulated/0
 * · {@link #volumeOf(String, List)}      이 경로가 어느 외장 볼륨 안인가
 * · {@link #sort(List, int, boolean)}    SAF 목록 정렬 — Rust 엔진 목록과 같은 순서 규칙
 * · {@link #treeLabel(String)}           content:// 트리 URI → 사람이 읽는 이름
 */
final class ExtRule {

    /** MdirCore.SORT_* 와 같은 값(여기서는 안드로이드 없이 쓰려고 다시 적는다). */
    static final int SORT_NAME = 0;
    static final int SORT_SIZE = 1;
    static final int SORT_TIME = 2;
    static final int SORT_EXT = 3;

    private ExtRule() {
    }

    // ────────────────────────────────────── 볼륨 이름 · 경로

    /** "1A2B-3C4D" 처럼 16진 4자 + '-' + 16진 4자 — SD카드·USB 볼륨 ID 모양. */
    static boolean looksLikeVolumeId(String name) {
        if (name == null || name.length() != 9) return false;
        if (name.charAt(4) != '-') return false;
        for (int i = 0; i < 9; i++) {
            if (i == 4) continue;
            char c = name.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
            if (!hex) return false;
        }
        return true;
    }

    /** 볼륨 설명을 못 읽었을 때 쓰는 이름. */
    static String fallbackLabel(String id) {
        if (id == null || id.trim().isEmpty()) return "외장 메모리";
        return "외장 메모리 " + id;
    }

    /**
     * 이 절대 경로가 외장 메모리(SD카드·USB OTG) 안인가.
     * 내장 저장소는 늘 /storage/emulated/0 이고, 외장은 /storage/&lt;볼륨ID&gt; 다.
     */
    static boolean isExternalPath(String path) {
        if (path == null || !path.startsWith("/storage/")) return false;
        String rest = path.substring("/storage/".length());
        int slash = rest.indexOf('/');
        String first = slash < 0 ? rest : rest.substring(0, slash);
        if (first.isEmpty()) return false;
        String low = first.toLowerCase(Locale.ROOT);
        if (low.equals("emulated") || low.equals("self") || low.equals("sdcard")) return false;
        if (low.startsWith("enc_")) return false;         // 암호화된 내장 저장소
        return true;
    }

    /** path 가 volumePaths 중 어느 것 안인가 — 가장 긴(가장 깊은) 볼륨. 없으면 null. */
    static String volumeOf(String path, List<String> volumePaths) {
        if (path == null || volumePaths == null) return null;
        String best = null;
        for (String root : volumePaths) {
            if (root == null || root.isEmpty()) continue;
            String r = root.endsWith("/") ? root.substring(0, root.length() - 1) : root;
            if (r.isEmpty()) continue;
            if (path.equals(r) || path.startsWith(r + "/")) {
                if (best == null || r.length() > best.length()) best = r;
            }
        }
        return best;
    }

    /** 볼륨 목록의 경로만 뽑는다 — {@link #volumeOf} 에 넘길 때. */
    static List<String> pathsOf(List<String> volumePaths) {
        return volumePaths == null ? new ArrayList<String>() : volumePaths;
    }

    // ────────────────────────────────────── SAF 트리 URI → 이름

    /**
     * content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ADownload
     *   → "1A2B-3C4D:Download"
     * 내장 저장소(primary)는 "내장:Download" 로 읽기 쉽게 바꾼다.
     */
    static String treeLabel(String treeUri) {
        if (treeUri == null || treeUri.isEmpty()) return "외장 메모리";
        String tail = treeUri;
        int i = tail.indexOf("/tree/");
        if (i >= 0) tail = tail.substring(i + 6);
        int q = tail.indexOf('?');
        if (q >= 0) tail = tail.substring(0, q);
        tail = decode(tail).replace('\\', '/');
        while (tail.endsWith("/")) tail = tail.substring(0, tail.length() - 1);
        if (tail.startsWith("primary:")) return "내장:" + tail.substring("primary:".length());
        if (tail.startsWith("primary")) return "내장";
        return tail.isEmpty() ? "외장 메모리" : tail;
    }

    /** %XX 만 풀어 주는 최소 디코더 (Uri 없이 시험하려고). */
    static String decode(String s) {
        if (s == null || s.indexOf('%') < 0) return s == null ? "" : s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int h = hex(s.charAt(i + 1));
                int l = hex(s.charAt(i + 2));
                if (h >= 0 && l >= 0) {
                    b.append((char) ((h << 4) | l));
                    i += 2;
                    continue;
                }
            }
            b.append(c);
        }
        return b.toString();
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        return -1;
    }

    // ────────────────────────────────────── 목록 정렬 (SAF 목록)

    /**
     * SAF(폴더 접근) 목록을 정렬한다 — Rust 엔진 목록과 같은 규칙:
     *   ".." 이 늘 맨 위, 그다음 폴더, 그다음 파일. 내림차순에서도 폴더가 먼저다.
     */
    static void sort(List<Panel.Row> rows, final int key, final boolean desc) {
        if (rows == null || rows.size() < 2) return;
        Collections.sort(rows, new Comparator<Panel.Row>() {
            public int compare(Panel.Row a, Panel.Row b) {
                int r = rank(a) - rank(b);
                if (r != 0) return r;
                int c;
                switch (key) {
                    case SORT_SIZE:
                        c = a.size < b.size ? -1 : (a.size == b.size ? 0 : 1);
                        break;
                    case SORT_TIME:
                        c = a.mtime < b.mtime ? -1 : (a.mtime == b.mtime ? 0 : 1);
                        break;
                    case SORT_EXT:
                        c = str(a.ext).compareTo(str(b.ext));
                        if (c == 0) c = byName(a, b);
                        break;
                    default:
                        c = byName(a, b);
                        break;
                }
                if (c != 0) return desc ? -c : c;
                return byName(a, b);      // 같은 값이면 이름 오름차순으로 안정되게
            }
        });
    }

    /** ".." 0, 폴더 1, 파일 2. */
    private static int rank(Panel.Row r) {
        if (r == null) return 3;
        if (r.parent) return 0;
        return r.isDir ? 1 : 2;
    }

    private static int byName(Panel.Row a, Panel.Row b) {
        String x = str(a.name);
        String y = str(b.name);
        int c = x.compareToIgnoreCase(y);
        return c != 0 ? c : x.compareTo(y);
    }

    private static String str(String s) {
        return s == null ? "" : s;
    }
}
