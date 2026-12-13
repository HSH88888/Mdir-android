package com.hsh.mdir;

import java.util.Locale;

/**
 * 폴더 하나의 개수·용량 (v1.0.25) — Rust `MdirCore.dirStats` 가 돌려준 JSON 을 읽어
 * [파일 정보] 창에 쓸 두 줄로 바꾼다. 안드로이드에 기대지 않는 순수 계산이라
 * JVM 단위 시험({@code DirStatsTest})으로 그대로 검사한다.
 *
 *   JSON  {"ok":true,"root":"/sdcard/DCIM","files":1234,"dirs":12,"bytes":5234567890,...}
 *   줄1    파일 1,234개 · 폴더 12개
 *   줄2    총 4.88 GB
 */
final class DirStats {

    /** 보통 파일 개수. */
    final long files;
    /** 기준 폴더 아래의 폴더 개수. */
    final long dirs;
    /** 파일 크기의 합 (바이트). */
    final long bytes;
    /** 읽지 못해 건너뛴 항목 수. */
    final long errors;
    /** 중간에 멈춘 값인가 — 참이면 개수·용량이 덜 센 값이다(화면에 쓰지 않는다). */
    final boolean cancelled;
    /** 깊이 제한에 닿았는가 — 참이면 더 깊은 폴더는 세지 않았다. */
    final boolean limited;

    private DirStats(long files, long dirs, long bytes, long errors,
                     boolean cancelled, boolean limited) {
        this.files = files;
        this.dirs = dirs;
        this.bytes = bytes;
        this.errors = errors;
        this.cancelled = cancelled;
        this.limited = limited;
    }

    /**
     * JNI JSON 을 읽는다. `"ok":false`(읽기 실패)이거나 JSON 이 아니면 null —
     * 부르는 쪽이 안내 문구를 고른다.
     */
    static DirStats parse(String json) {
        if (json == null) return null;
        if (!json.contains("\"ok\":true")) return null;
        return new DirStats(
                number(json, "files", 0),
                number(json, "dirs", 0),
                number(json, "bytes", 0),
                number(json, "errors", 0),
                json.contains("\"cancelled\":true"),
                json.contains("\"limited\":true"));
    }

    /** `파일 1,234개 · 폴더 12개`. */
    String countText() {
        return String.format(Locale.KOREA, "파일 %,d개 · 폴더 %,d개", files, dirs);
    }

    /** `총 4.88 GB` — 크기에 맞춰 B / KB / MB / GB / TB. */
    String sizeText() {
        return "총 " + size(bytes);
    }

    /**
     * 바이트를 사람이 읽는 크기로 — 1024 미만은 `N B`, 그 위는 소수 한 자리(KB·MB),
     * 1GB 부터는 소수 두 자리(GB·TB). 단위는 1024 로 올린다.
     */
    static String size(long bytes) {
        if (bytes < 0) bytes = 0;
        if (bytes < 1024L) return bytes + " B";
        double v = bytes / 1024.0;
        if (v < 1024.0) return String.format(Locale.KOREA, "%.1f KB", v);
        v /= 1024.0;
        if (v < 1024.0) return String.format(Locale.KOREA, "%.1f MB", v);
        v /= 1024.0;
        if (v < 1024.0) return String.format(Locale.KOREA, "%.2f GB", v);
        return String.format(Locale.KOREA, "%.2f TB", v / 1024.0);
    }

    /**
     * JSON 에서 정수 필드 하나를 읽는다 (`"bytes":5234567890` → 5234567890).
     * 용량이 int 를 넘으므로 long 으로 읽는다. 없거나 읽을 수 없으면 `def`.
     */
    static long number(String json, String key, long def) {
        if (json == null || key == null || key.isEmpty()) return def;
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return def;
        int c = json.indexOf(':', i + key.length() + 2);
        if (c < 0) return def;
        int j = c + 1;
        while (j < json.length() && (json.charAt(j) == ' ' || json.charAt(j) == '\t')) j++;
        int start = j;
        if (j < json.length() && (json.charAt(j) == '-' || json.charAt(j) == '+')) j++;
        while (j < json.length() && json.charAt(j) >= '0' && json.charAt(j) <= '9') j++;
        if (j == start) return def;
        try {
            return Long.parseLong(json.substring(start, j));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
