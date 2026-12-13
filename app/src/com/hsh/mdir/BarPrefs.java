package com.hsh.mdir;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * [버튼 설정] 창의 목록과 저장 형식 (v1.0.12).
 *
 * 툴바의 항목을 네 묶음(저장소·미디어·배치·환경·보기)으로 보여 주고, 체크를 끈 항목 이름만
 * `SharedPreferences` 에 쉼표로 이어 저장한다(`barhidden`).
 * 이름 하나하나는 {@link ToolBar} 의 배열과 같아야 하고, 시험이 둘을 맞춰 본다.
 *
 * Android 에 의존하지 않는 순수 자바라서 tools/unittest 에서 그대로 돌린다.
 * [버튼 설정] 단추 자신은 숨길 수 없다 — 끄면 다시 켤 길이 없어지기 때문이다.
 *
 * v1.0.18 — [글자] 와 [🎤] 음성은 툴바에서 빠졌고(음성은 아래 도킹 키보드 [음성 명령] 키로),
 * [연결] 은 저장소 묶음(1줄)으로 올라가 여기서도 그 묶음에 둔다.
 */
final class BarPrefs {

    /**
     * 창에 차례로 보여 줄 묶음. 각 배열의 첫 칸은 묶음 이름이고 나머지가 항목이다.
     */
    static final String[][] GROUPS = {
            {"저장소", "내장", "외장", "다운로드", "문서", "최근 파일", "연결", "파일 정보"},
            {"미디어 — 바로 가기", "사진", "음악", "영상"},
            {"미디어 — 파일·폴더 목록", "사진파일", "사진폴더", "음악파일", "음악폴더", "영상파일", "영상폴더"},
            {"배치·환경", "1칸", "상·하", "좌·우", "테마", "키보드", "노트북"},
            {"보기", "자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"},
    };

    private BarPrefs() {
    }

    /** 숨길 수 있는 항목 이름 모두 — {@link ToolBar} 의 [버튼 설정] 을 뺀 전부. */
    static String[] hideable() {
        int n = 0;
        for (String[] g : GROUPS) n += g.length - 1;
        String[] out = new String[n];
        int k = 0;
        for (String[] g : GROUPS) {
            for (int i = 1; i < g.length; i++) out[k++] = g[i];
        }
        return out;
    }

    /** 이 이름이 [버튼 설정] 창에 있는가. */
    static boolean isHideable(String item) {
        if (item == null) return false;
        for (String s : hideable()) {
            if (s.equals(item)) return true;
        }
        return false;
    }

    /**
     * 숨긴 이름들을 저장 문자열로 — 쉼표로 잇고, {@link #hideable()} 차례로 안정되게 놓는다.
     * 모르는 이름과 [버튼 설정] 은 버린다.
     */
    static String encode(Set<String> hidden) {
        StringBuilder b = new StringBuilder();
        if (hidden == null) return "";
        for (String s : hideable()) {
            if (!hidden.contains(s)) continue;
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        return b.toString();
    }

    /** 저장 문자열을 숨긴 이름 집합으로 — 모르는 이름은 버린다. */
    static LinkedHashSet<String> decode(String s) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (s == null || s.isEmpty()) return out;
        for (String raw : s.split(",")) {
            String name = raw.trim();
            if (isHideable(name)) out.add(name);
        }
        return out;
    }

    /** 창에 그릴 체크 상태 — 숨긴 것이 아니면 켜짐. */
    static boolean isVisible(Set<String> hidden, String item) {
        return hidden == null || !hidden.contains(item);
    }

    /** 모두 보이기 — 숨긴 것을 하나도 남기지 않는다. */
    static LinkedHashSet<String> showAll() {
        return new LinkedHashSet<>();
    }

    /** 모두 숨기기 — [버튼 설정] 만 남는다(저장 형식은 그대로). */
    static LinkedHashSet<String> hideAll() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String s : hideable()) out.add(s);
        return out;
    }

    /** 숨긴 항목 수. */
    static int hiddenCount(Set<String> hidden) {
        return decode(encode(hidden)).size();
    }

    /** 상태줄에 띄우는 말. */
    static String summary(Set<String> hidden) {
        int n = hiddenCount(hidden);
        if (n == 0) return "툴바 버튼 설정 — 모든 버튼을 보입니다";
        return "툴바 버튼 설정 — " + n + "개를 숨겼습니다 (다시 [버튼 설정]에서 켤 수 있습니다)";
    }
}
