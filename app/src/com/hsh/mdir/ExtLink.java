package com.hsh.mdir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 확장자별 연결 프로그램 기억 (v1.0.9 → v1.0.29) — 파일을 열 때 고른
 * [MDIR 보기 / 다른 앱] 을 확장자마다 저장하고, [연결] 창에서 다시 바꾼다.
 * 안드로이드 의존이 없어 JVM 단위 시험으로 검사한다.
 *
 *   jpg  → MDIR 사진 뷰어
 *   txt  → MDIR 보기(내장 줄 보기)
 *   pdf  → 다른 앱 (com.sec.android.app.samsungapps 처럼 **패키지까지** 기억)
 *
 * 저장 문자열은 `jpg=1;pdf=3:com.foo.bar` 처럼 확장자=선택 쌍을 세미콜론으로 잇는다.
 *   · 1 = MDIR 뷰어/플레이어/내장 보기   · 2 = 다른 앱으로 열기(앱을 안 고름)
 *   · 3 = 다른 앱 + 패키지명(다음부터 그 앱으로 바로)
 * 확장자는 점을 빼고 소문자로 맞춘다 — JPG 와 jpg 는 같은 것으로 본다.
 *
 * v1.0.29 — 사진·동영상뿐 아니라 **모든 확장자**를 기억한다. MDIR 이 스스로 보여 줄 수 있는
 * 형식(사진·동영상·글)은 [MDIR 보기] 를 고를 수 있고, 나머지(pdf·hwp·mp3 등)는 다른 앱으로
 * 연다. 그 형식을 여는 앱이 여럿이면 고른 앱의 패키지명까지 기억해 다음부터 바로 그 앱으로 간다.
 */
class ExtLink {

    /** 기억 없음 — 열 때마다 선택 창을 띄운다. */
    static final int NONE = 0;
    /** MDIR 사진 뷰어 / 동영상 플레이어 / 내장 보기로 연다. */
    static final int MDIR = 1;
    /** 다른 앱(ACTION_VIEW)으로 연다 — 어느 앱인지는 안 고름. */
    static final int APP = 2;
    /** 다른 앱 + 패키지명까지 기억한다 (v1.0.29). */
    static final int APP_PKG = 3;

    /** 선택 값과 패키지명을 가르는 글자 — `pdf=3:com.foo.bar`. */
    static final char PKG_SEP = ':';

    /**
     * MDIR 내장 보기로 볼 수 있는 **글** 확장자 (v1.0.29) — `ViewerActivity` 가 줄·헥사로 보여 준다.
     * 사진·동영상은 {@link MediaRule} 이 따로 판단한다.
     */
    static final String[] TEXT_EXTS = {
            "txt", "log", "md", "markdown", "json", "xml", "yml", "yaml", "toml", "ini", "cfg", "conf",
            "csv", "tsv", "html", "htm", "css", "js", "py", "java", "c", "h", "cpp", "cc", "rs", "go",
            "kt", "sh", "bat", "srt", "smi", "properties", "gitignore", "gradle", "sql", "patch", "diff",
    };

    private final LinkedHashMap<String, Integer> map = new LinkedHashMap<>();
    /** 확장자 → 고른 앱의 패키지명 (APP_PKG 일 때만). */
    private final LinkedHashMap<String, String> pkgs = new LinkedHashMap<>();

    /** 저장 문자열을 읽는다 — 틀린 조각은 조용히 건너뛴다. */
    static ExtLink decode(String s) {
        ExtLink e = new ExtLink();
        if (s == null || s.isEmpty()) return e;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0 || eq + 1 >= part.length()) continue;
            String ext = normExt(part.substring(0, eq));
            String right = part.substring(eq + 1).trim();
            int sep = right.indexOf(PKG_SEP);
            String num = sep < 0 ? right : right.substring(0, sep);
            String pkg = sep < 0 ? "" : right.substring(sep + 1).trim();
            int choice;
            try {
                choice = Integer.parseInt(num.trim());
            } catch (NumberFormatException ex) {
                continue;
            }
            if (ext.isEmpty()) continue;
            if (choice == MDIR || choice == APP) {
                e.map.put(ext, choice);
            } else if (choice == APP_PKG && !pkg.isEmpty()) {
                e.map.put(ext, APP_PKG);
                e.pkgs.put(ext, pkg);
            }
        }
        return e;
    }

    /** 저장 문자열로 — 기억이 없으면 "". */
    String encode() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> en : map.entrySet()) {
            if (b.length() > 0) b.append(';');
            b.append(en.getKey()).append('=').append(en.getValue());
            if (en.getValue() == APP_PKG) {
                String pkg = pkgs.get(en.getKey());
                if (pkg != null && !pkg.isEmpty()) b.append(PKG_SEP).append(pkg);
            }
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

    /** 기억해 둔 앱의 패키지명 — 없으면 null. */
    String packageOf(String ext) {
        return pkgs.get(normExt(ext));
    }

    /** 같은 확장자에 다른 값을 다시 기억시키면 나중 값이 이긴다. */
    void put(String ext, int choice) {
        String e = normExt(ext);
        if (e.isEmpty() || choice != MDIR && choice != APP) return;
        map.remove(e);
        pkgs.remove(e);
        map.put(e, choice);
    }

    /** 다른 앱 + 패키지명까지 기억한다 (v1.0.29). */
    void putApp(String ext, String packageName) {
        String e = normExt(ext);
        if (e.isEmpty()) return;
        if (packageName == null || packageName.trim().isEmpty()) {
            put(ext, APP);
            return;
        }
        map.remove(e);
        pkgs.remove(e);
        map.put(e, APP_PKG);
        pkgs.put(e, packageName.trim());
    }

    /** 한 확장자의 기억을 지운다 — 다음부터 다시 묻는다. 지웠으면 true. */
    boolean clear(String ext) {
        String e = normExt(ext);
        pkgs.remove(e);
        return map.remove(e) != null;
    }

    /** 모두 지운다 — 기억해 둔 확장자 수를 돌려준다. */
    int clearAll() {
        int n = map.size();
        map.clear();
        pkgs.clear();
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

    /** 기억한 확장자 수만큼의 줄 — `.jpg  →  MDIR 사진 뷰어`. */
    String[] summaryLines() {
        List<String> exts = sortedExts();
        String[] out = new String[exts.size()];
        for (int i = 0; i < exts.size(); i++) {
            String e = exts.get(i);
            out[i] = "  ." + e + "  \u2192  " + label(e);
        }
        return out;
    }

    /** 그 확장자의 선택을 사람이 읽는 말로 — `MDIR 사진 뷰어` · `다른 앱 (com.foo)` · `열 때 묻기`. */
    String label(String ext) {
        String e = normExt(ext);
        int choice = get(e);
        if (choice == APP_PKG) {
            String pkg = packageOf(e);
            return "다른 앱" + (pkg == null || pkg.isEmpty() ? "" : " · " + pkg);
        }
        return label(choice, MediaRule.isVideo("a." + e));
    }

    /**
     * 선택의 글자 — 사진이면 `MDIR 사진 뷰어`, 동영상이면 `MDIR 동영상 플레이어`, 글·기타면 `MDIR 보기`.
     * 기억 없음은 `열 때 묻기`.
     */
    static String label(int choice, boolean video) {
        if (choice == MDIR) return video ? "MDIR 동영상 플레이어" : "MDIR 사진 뷰어";
        if (choice == APP) return "다른 앱으로 열기";
        return "열 때 묻기";
    }

    /** 경로에 맞는 선택의 글자 — 글·기타 파일은 `MDIR 보기` 로 나온다 (v1.0.29). */
    static String labelFor(int choice, String path) {
        if (choice == MDIR) {
            if (MediaRule.isVideo(path)) return "MDIR 동영상 플레이어";
            if (MediaRule.isImage(path)) return "MDIR 사진 뷰어";
            return "MDIR 보기";
        }
        if (choice == APP) return "다른 앱으로 열기";
        return "열 때 묻기";
    }

    /** 선택 창의 단추 글자 — `[MDIR 사진 뷰어]` · `[MDIR 보기]`. */
    static String buttonLabel(boolean video) {
        return video ? "[MDIR 동영상 플레이어]" : "[MDIR 사진 뷰어]";
    }

    /** 선택 창의 단추 글자 — 그 파일에 맞게 (v1.0.29). */
    static String buttonLabelFor(String path) {
        if (MediaRule.isVideo(path)) return "[MDIR 동영상 플레이어]";
        if (MediaRule.isImage(path)) return "[MDIR 사진 뷰어]";
        return "[MDIR 보기]";
    }

    /** 선택 창의 첫 단추가 무엇을 하는지(0)를 선택 값으로. */
    static int choiceOfButton(int index) {
        if (index == 0) return MDIR;
        if (index == 1) return APP;
        return NONE;
    }

    /** MDIR 이 스스로 보여 줄 수 있는 형식인가 — 사진·동영상 또는 글 (v1.0.29). */
    static boolean mdirViewable(String pathOrName) {
        if (pathOrName == null) return false;
        if (MediaRule.isMedia(pathOrName)) return true;
        String e = extOf(pathOrName);
        if (e.isEmpty()) return false;
        for (String x : TEXT_EXTS) {
            if (x.equals(e)) return true;
        }
        return false;
    }

    /** MDIR 보기 단추를 보일 형식인가 — 위와 같다(읽기 좋게 이름만 다르다). */
    static boolean showsMdirButton(String pathOrName) {
        return mdirViewable(pathOrName);
    }
}
