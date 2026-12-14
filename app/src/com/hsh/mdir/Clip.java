package com.hsh.mdir;

import java.util.ArrayList;
import java.util.List;

/**
 * MDIR 클립보드 — 복사·잘라내기 해 둔 경로들 (v1.0.29).
 *
 * v1.0.28 까지는 `F5 복사`/`F6 이동` 이 **반대편 패널로 바로** 던지는 것뿐이라,
 * `1칸` 모드나 폴더를 옮겨 다니며 `복사 → 다른 폴더 → 붙여넣기` 를 할 수 없었다.
 * 이제 두 가지를 함께 둔다.
 *
 *   · F5/F6 창에서 [복사 실행]/[이동 실행] — 예전처럼 반대편 패널로 바로 (그대로)
 *   · F5/F6 창에서 **[클립보드에 담기]** — 경로만 담아 두고, 나중에 [붙여넣기] 로 지금 폴더에
 *
 * 안드로이드 의존이 없어 JVM 단위 시험(`ClipTest`)이 붙여넣기 규칙을 그대로 검사한다.
 * 실제 파일 작업(복사·이동)은 예전과 같이 Rust 엔진(`MdirCore.copy`·`moveItems`)이 한다.
 */
class Clip {

    /** 담긴 것이 없다. */
    static final int NONE = 0;
    /** 복사해 담았다 — 붙여넣어도 원본이 남는다. */
    static final int COPY = 1;
    /** 잘라내서 담았다 — 붙여넣으면 원본이 옮겨진다. */
    static final int CUT = 2;

    private final ArrayList<String> paths = new ArrayList<>();
    private int kind = NONE;

    /** 이 묶음이 잘라내기인가. */
    boolean isCut() {
        return kind == CUT;
    }

    /** 담긴 종류 — {@link #NONE}·{@link #COPY}·{@link #CUT}. */
    int kind() {
        return kind;
    }

    /** 담긴 개수. */
    int size() {
        return paths.size();
    }

    boolean isEmpty() {
        return paths.isEmpty();
    }

    /** 담기 — 빈 목록이면 클립보드를 비운다. */
    void set(List<String> list, boolean cut) {
        paths.clear();
        if (list != null) {
            for (String p : list) {
                if (p != null && !p.isEmpty() && !paths.contains(p)) paths.add(p);
            }
        }
        kind = paths.isEmpty() ? NONE : (cut ? CUT : COPY);
    }

    /** 비우기. */
    void clear() {
        paths.clear();
        kind = NONE;
    }

    /** 붙여넣을 경로들 — 담긴 차례 그대로. 고치지 않게 새 배열로 준다. */
    String[] paths() {
        return paths.toArray(new String[0]);
    }

    /** 클립보드에 담긴 항목 이름들 — 안내 문구용. */
    String names(int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < paths.size() && i < max; i++) {
            if (i > 0) b.append(", ");
            b.append(nameOf(paths.get(i)));
        }
        if (paths.size() > max) b.append(" ...");
        return b.toString();
    }

    /** 툴바 [붙여넣기] 단추 글자 — 담긴 것이 있으면 개수를 붙인다. */
    String buttonLabel() {
        return isEmpty() ? "붙여넣기" : pasteLabel(size(), isCut());
    }

    /** 롱탭 메뉴의 [붙여넣기] 글자. */
    String menuLabel() {
        return buttonLabel();
    }

    /**
     * 붙여넣기 단추 글자 — `붙여넣기 (3개)` / `붙여넣기 (3개 · 이동)`.
     * 잘라내기면 붙여넣은 뒤 원본이 사라지므로 `이동` 을 함께 적어 준다.
     */
    static String pasteLabel(int n, boolean cut) {
        if (n <= 0) return "붙여넣기";
        return "붙여넣기 (" + n + "개" + (cut ? " · 이동" : "") + ")";
    }

    /** F5/F6 창의 [클립보드에 담기] 단추 글자. */
    static String keepLabel(boolean copy, int n) {
        return (copy ? "복사" : "잘라내기") + "만 해 두기 (" + n + "개)";
    }

    /** 담았을 때의 안내 문구. */
    static String keptMessage(boolean copy, int n) {
        return (copy ? "복사" : "잘라내기") + " " + n + "개를 클립보드에 담았습니다"
                + " — 옮길 폴더로 가서 [붙여넣기] 를 누르면 됩니다";
    }

    /**
     * 이 위치에 붙여넣어도 되는가 — **폴더를 자기 안(또는 자기 자신)에** 붙여넣는 것은 막는다.
     * (그대로 두면 `A/A` 가 끝없이 생기거나 자기 자신을 덮어쓴다.)
     *
     * @param src     담아 둔 경로 하나
     * @param destDir 붙여넣을 폴더
     */
    static boolean allowed(String src, String destDir) {
        if (src == null || destDir == null) return false;
        String s = Panel.norm(src);
        String d = Panel.norm(destDir);
        if (s.equals(d)) return false;
        return !d.startsWith(s + "/");
    }

    /** 담아 둔 것 중 이 폴더에 못 넣는 것이 있는가 — 있으면 false(아무것도 하지 않는다). */
    boolean allAllowed(String destDir) {
        for (String p : paths) {
            if (!allowed(p, destDir)) return false;
        }
        return !isEmpty();
    }

    /** 경로의 파일 이름. */
    static String nameOf(String path) {
        if (path == null) return "";
        String s = path;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        int i = s.lastIndexOf('/');
        return i < 0 ? s : s.substring(i + 1);
    }
}
