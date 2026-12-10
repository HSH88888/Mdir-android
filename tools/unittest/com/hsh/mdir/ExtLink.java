package com.hsh.mdir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 확장자별 연결 프로그램 기억 (v1.0.9) — 사진·동영상을 열 때 고른 [이번만 / 늘 이렇게 열기]를
 * 확장자마다 저장하고, [연결] 창에서 다시 바꾼다. 안드로이드 의존이 없어 JVM 단위 시험으로 검사한다.
 *
 *   jpg  → MDIR 사진 뷰어
 *   mp4  → 다른 앱
 *
 * 저장 문자열은 `jpg=1;png=2` 처럼 확장자=선택 쌍을 세미콜론으로 잇는다.
 *   · 1 = MDIR 뷰어/플레이어   · 2 = 다른 앱으로 열기   · (없음) = 물어본다
 * 확장자는 점을 빼고 소문자로 맞춘다 — JPG 와 jpg 는 같은 것으로 본다.
 * 사진·동영상이 아닌 형식(pdf·hwp·zip 등)은 이 기억을 쓰지 않고 예전처럼 바로 다른 앱으로 넘긴다.
 */
class ExtLink {

    /** 기억 없음 — 열 때마다 선택 창을 띄운다. */
    static final int NONE = 0;
    /** MDIR 사진 뷰어 / 동영상 플레이어로 연다. */
    static final int MDIR = 1;
    /** 다른 앱(ACTION_VIEW)으로 연다. */
    static final int APP = 2;

    private final LinkedHashMap<String, Integer> map = new LinkedHashMap<>();

    /** 저장 문자열을 읽는다 — 틀린 조각은 조용히 건너뛴다. */
    static ExtLink decode(String s) {
        ExtLink e = new ExtLink();
        if (s == null || s.isEmpty()) return e;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0 || eq + 1 >= part.length()) continue;
            String ext = normExt(part.substring(0, eq));
            int choice;
            try {
                choice = Integer.parseInt(part.substring(eq + 1).trim());
            } catch (NumberFormatException ex) {
                continue;
            }
            if (ext.isEmpty() || choice != MDIR && choice != APP) continue;
            e.map.put(ext, choice);
        }
        return e;
    }

    /** 저장 문자열로 — 기억이 없으면 "". */
    String encode() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> en : map.entrySet()) {
            if (b.length() > 0) b.append(';');
            b.append(en.getKey()).append('=').append(en.getValue());
        }
        return b.toString();
    }

    /** 확장자 정리 — 앞의 점을 빼고 소문자로. */
    static String normExt(String ext) {
        if (ext == null) return "";
        String e = ext.trim();
        while (e.startsWith(".")) e = e.substring(1);
        return e.toLowerCase(Locale.ROOT);
    }

    /** 이름·경로에서 확장자를 뽑아 정리한다. */
    static String extOf(String pathOrName) {
        return normExt(MediaRule.extOf(pathOrName));
    }

    /** 이 확장자에 기억된 선택 — 없으면 {@link #NONE}. */
    int get(String ext) {
        String e = normExt(ext);
        Integer v = map.get(e);
        return v == null ? NONE : v;
    }

    /** 같은 확장자에 다른 값을 다시 기억시키면 나중 값이 이긴다. */
    void put(String ext, int choice) {
        String e = normExt(ext);
        if (e.isEmpty() || choice != MDIR && choice != APP) return;
        map.remove(e);
        map.put(e, choice);
    }

    /** 한 확장자의 기억을 지운다 — 다음부터 다시 묻는다. 지웠으면 true. */
    boolean clear(String ext) {
        return map.remove(normExt(ext)) != null;
    }

    /** 모두 지운다 — 기억해 둔 확장자 수를 돌려준다. */
    int clearAll() {
        int n = map.size();
        map.clear();
        return n;
    }

    int size() {
        return map.size();
    }

    boolean isEmpty() {
        return map.isEmpty();
    }

    /** 기억해 둔 확장자 (기억한 순서). */
    List<String> exts() {
        return new ArrayList<>(map.keySet());
    }

    /** 정렬한 확장자 — [연결] 창에서 보여 줄 순서. */
    List<String> sortedExts() {
        List<String> out = new ArrayList<>(map.keySet());
        Collections.sort(out);
        return out;
    }

    /** 기억한 확장자 수만큼의 줄 — `jpg → MDIR 사진 뷰어`. */
    String[] summaryLines() {
        List<String> exts = sortedExts();
        String[] out = new String[exts.size()];
        for (int i = 0; i < exts.size(); i++) {
            String e = exts.get(i);
            out[i] = "  ." + e + "  \u2192  " + label(get(e), MediaRule.isVideo("a." + e));
        }
        return out;
    }

    /**
     * 선택의 글자 — 사진이면 `MDIR 사진 뷰어`, 동영상이면 `MDIR 동영상 플레이어`.
     * 기억 없음은 `열 때 묻기`.
     */
    static String label(int choice, boolean video) {
        if (choice == MDIR) return video ? "MDIR 동영상 플레이어" : "MDIR 사진 뷰어";
        if (choice == APP) return "다른 앱으로 열기";
        return "열 때 묻기";
    }

    /** 선택 창의 단추 글자 — `[MDIR 사진 뷰어]`. */
    static String buttonLabel(boolean video) {
        return video ? "[MDIR 동영상 플레이어]" : "[MDIR 사진 뷰어]";
    }

    /** 선택 창의 첫 단추가 무엇을 하는지(0)를 선택 값으로. */
    static int choiceOfButton(int index) {
        if (index == 0) return MDIR;
        if (index == 1) return APP;
        return NONE;
    }
}
