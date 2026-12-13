package com.hsh.mdir;

/**
 * {@link DirStats} 단위 시험 — JVM 에서 그대로 돈다(안드로이드 없음).
 */
public class DirStatsTest {

    static int pass = 0;
    static int fail = 0;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) {
            pass++;
            System.out.println("  OK   " + name);
        } else {
            fail++;
            System.out.println("  FAIL " + name + "  want=" + want + " got=" + got);
        }
    }

    public static void main(String[] args) {
        System.out.println("── DirStats (폴더 개수·용량 표시)");

        DirStats s = DirStats.parse("{\"ok\":true,\"root\":\"/sdcard/DCIM\",\"files\":1234,"
                + "\"dirs\":12,\"bytes\":5234567890,\"errors\":0,\"cancelled\":false,"
                + "\"limited\":false,\"ms\":35}");
        eq("parse null 아님", true, s != null);
        eq("files", 1234L, s == null ? 0L : s.files);
        eq("dirs", 12L, s == null ? 0L : s.dirs);
        eq("bytes (int 넘는 값)", 5234567890L, s == null ? 0L : s.bytes);
        eq("cancelled", false, s == null || s.cancelled);
        eq("countText", "파일 1,234개 · 폴더 12개", s == null ? "" : s.countText());
        eq("sizeText", "총 4.88 GB", s == null ? "" : s.sizeText());

        eq("빈 폴더", "파일 0개 · 폴더 0개",
                text(DirStats.parse("{\"ok\":true,\"files\":0,\"dirs\":0,\"bytes\":0}")));
        eq("취소된 응답 cancelled",
                true, DirStats.parse("{\"ok\":true,\"files\":3,\"cancelled\":true}").cancelled);
        eq("깊이 제한 limited",
                true, DirStats.parse("{\"ok\":true,\"files\":3,\"limited\":true}").limited);
        eq("실패 응답 → null", null, DirStats.parse("{\"ok\":false,\"err\":\"폴더가 아닙니다\"}"));
        eq("JSON 아님 → null", null, DirStats.parse("폴더가 아닙니다"));
        eq("null → null", null, DirStats.parse(null));

        eq("0 B", "0 B", DirStats.size(0));
        eq("1023 → B", "1023 B", DirStats.size(1023));
        eq("1 KB", "1.0 KB", DirStats.size(1024));
        eq("1 MB", "1.0 MB", DirStats.size(1024L * 1024));
        eq("1 GB", "1.00 GB", DirStats.size(1024L * 1024 * 1024));
        eq("1 TB", "1.00 TB", DirStats.size(1024L * 1024 * 1024 * 1024));
        eq("반올림 1.5 KB", "1.5 KB", DirStats.size(1536));
        eq("음수 방어", "0 B", DirStats.size(-5));

        eq("number 없는 키 → 기본값", 7L, DirStats.number("{\"files\":1}", "bytes", 7));
        eq("number 공백 뒤 값", 42L, DirStats.number("{\"files\": 42}", "files", 0));
        eq("number 숫자 아님 → 기본값", 3L, DirStats.number("{\"files\":\"x\"}", "files", 3));

        System.out.println("── 결과: 통과 " + pass + " · 실패 " + fail);
        if (fail > 0) System.exit(1);
    }

    static String text(DirStats s) {
        return s == null ? "" : s.countText();
    }
}
