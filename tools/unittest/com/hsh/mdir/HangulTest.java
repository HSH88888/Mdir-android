package com.hsh.mdir;

/** 두벌식 한글 조합기 시험 — Android 의존이 없어 JVM 에서 그대로 돌린다. */

public class HangulTest {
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

    static void eq(String keys, String want) {
        String got = Hangul.typeAll(keys);
        check(keys + " → " + want, want.equals(got), "got " + got);
    }

    public static void main(String[] args) {
        System.out.println("[음절 조합]");
        eq("dkssud", "안녕");
        eq("gksrmf", "한글");
        eq("rk", "가");
        eq("rkq", "갑");
        eq("rkqt", "값");
        eq("rkqtk", "갑사");
        eq("rhk", "과");
        eq("dhk", "와");
        eq("tlf", "실");
        eq("tkfk", "사라");
        eq("tkfkd", "사랑");
        eq("dkssud gksrmf", "안녕 한글");

        System.out.println("[숫자·부호·공백]");
        eq("rk1", "가1");
        eq("dkssud1", "안녕1");
        eq("a b", "ㅁ ㅠ");
        eq("tkfkd.gk", "사랑.하");

        System.out.println("[홀로 선 자모]");
        eq("r", "ㄱ");
        eq("k", "ㅏ");
        eq("rkr", "각");
        eq("rkrr", "각ㄱ");

        System.out.println("[키캡 자모]");
        check("q→ㅂ", Hangul.jamoLabel('q') == 'ㅂ', String.valueOf(Hangul.jamoLabel('q')));
        check("k→ㅏ", Hangul.jamoLabel('k') == 'ㅏ', String.valueOf(Hangul.jamoLabel('k')));
        check("d→ㅇ", Hangul.jamoLabel('d') == 'ㅇ', String.valueOf(Hangul.jamoLabel('d')));
        check("1→1", Hangul.jamoLabel('1') == '1', String.valueOf(Hangul.jamoLabel('1')));

        System.out.println();
        System.out.println("결과: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }
}
