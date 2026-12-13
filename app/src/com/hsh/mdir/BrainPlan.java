package com.hsh.mdir;

/**
 * v1.0.15 — 두뇌(`mdir-core::brain`)가 내린 판단을 담는 그릇.
 *
 * Rust 가 돌려주는 한 층짜리 JSON 을 그대로 읽는다:
 *
 * <pre>
 * {"ok":true,"action":"smart_search","kind":"video","from":946652400,"to":1262271600,
 *  "sizeMin":0,"sizeMax":0,"keyword":"","sort":"time_desc","view":"","dir":"",
 *  "play":false,"label":"2000년대 · 동영상","dateLabel":"2000년대","sizeLabel":"",
 *  "unknown":false,"query":"2000년대 동영상 파일만 찾아줘"}
 * </pre>
 *
 * Android 에 기대지 않는 순수 자바다 — `org.json` 을 쓰지 않고 이 작은 형식만 직접 읽어,
 * tools/unittest(JVM)에서도 그대로 시험한다.
 */
final class BrainPlan {

    // ── 의도 (`mdir-core::brain::Action`)
    static final String MEDIA_FILES = "media_files";
    static final String MEDIA_FOLDERS = "media_folders";
    static final String PLAY_LATEST = "play_latest";
    static final String SMART_SEARCH = "smart_search";
    static final String OPEN_DIR = "open_dir";
    static final String SORT = "sort";
    static final String VIEW = "view";
    static final String NONE = "none";

    /** 두뇌가 고른 일. */
    String action = NONE;
    /** `all`·`photo`·`video`·`audio`·`apk`·`doc`·`zip`. */
    String kind = "all";
    /** 수정 시각 하한 (포함, 초). 0 이면 제한 없음. */
    long from = 0;
    /** 수정 시각 상한 (미포함, 초). 0 이면 제한 없음. */
    long to = 0;
    /** 파일 크기 하한 (바이트). 0 이면 제한 없음. */
    long sizeMin = 0;
    /** 파일 크기 상한 (바이트). 0 이면 제한 없음. */
    long sizeMax = 0;
    /** 이름에 남은 말 — 초성·오타 허용. */
    String keyword = "";
    /** `name_asc`·`size_desc`·`size_asc`·`time_desc`·`time_asc`·`ext_asc`. */
    String sort = "";
    /** `icons`·`simple`·`detail`. */
    String view = "";
    /** `open_dir` 이면 옮겨 갈 곳 — `download`·`dcim`·`pictures`·`music`·`movies`·
     *  `documents`·`root`·`external`. */
    String dir = "";
    /** 상태줄·머리줄에 띄울 짧은 말 — "2000년대 · 동영상". */
    String label = "";
    String dateLabel = "";
    String sizeLabel = "";
    /** 바로 열어 줄 파일이 필요하다 (`play_latest`). */
    boolean play;
    /** 못 알아들은 문장. */
    boolean unknown;
    /** 시킨 그대로의 문장. */
    String query = "";

    private BrainPlan() {
    }

    /** Rust 가 준 JSON 을 읽는다. 깨졌거나 `ok` 가 아니면 null. */
    static BrainPlan parse(String json) {
        if (json == null) return null;
        BrainPlan p = new BrainPlan();
        int i = 0;
        int n = json.length();
        boolean ok = false;
        boolean bad = false;
        while (i < n) {
            int k = json.indexOf('"', i);
            if (k < 0) break;
            String key = readString(json, k);
            if (key == null) {
                bad = true;
                break;
            }
            i = skipToColon(json, k);
            if (i < 0) {
                bad = true;
                break;
            }
            i++; // ':'
            i = skipSpace(json, i);
            if (i >= n) {
                bad = true;
                break;
            }
            char c = json.charAt(i);
            if (c == '"') {
                String v = readString(json, i);
                if (v == null) {
                    bad = true;
                    break;
                }
                i = skipToComma(json, i);   // 아래 공통 꼬리에서 처리
                if ("action".equals(key)) p.action = v;
                else if ("kind".equals(key)) p.kind = v;
                else if ("keyword".equals(key)) p.keyword = v;
                else if ("sort".equals(key)) p.sort = v;
                else if ("view".equals(key)) p.view = v;
                else if ("dir".equals(key)) p.dir = v;
                else if ("label".equals(key)) p.label = v;
                else if ("dateLabel".equals(key)) p.dateLabel = v;
                else if ("sizeLabel".equals(key)) p.sizeLabel = v;
                else if ("query".equals(key)) p.query = v;
            } else if (json.startsWith("true", i) || json.startsWith("false", i)) {
                boolean v = json.startsWith("true", i);
                if ("play".equals(key)) p.play = v;
                else if ("unknown".equals(key)) p.unknown = v;
                else if ("ok".equals(key)) ok = v;
                i = i + (v ? 4 : 5);
            } else {
                long v = 0;
                boolean neg = false;
                int start = i;
                if (c == '-') {
                    neg = true;
                    i++;
                }
                while (i < n && json.charAt(i) >= '0' && json.charAt(i) <= '9') {
                    v = v * 10 + (json.charAt(i) - '0');
                    i++;
                }
                if (i == start || (neg && i == start + 1)) {
                    bad = true;
                    break;
                }
                if (neg) v = -v;
                if ("from".equals(key)) p.from = v;
                else if ("to".equals(key)) p.to = v;
                else if ("sizeMin".equals(key)) p.sizeMin = v;
                else if ("sizeMax".equals(key)) p.sizeMax = v;
            }
            i = skipToComma(json, i);
            while (i < n && (json.charAt(i) == ',' || json.charAt(i) == ' ' || json.charAt(i) == '\n')) i++;
        }
        if (bad || !ok) return null;
        if (p.label.isEmpty()) p.label = p.query;
        return p;
    }

    private static int skipSpace(String s, int i) {
        while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == '\n' || s.charAt(i) == '\r'
                || s.charAt(i) == '\t')) i++;
        return i;
    }

    /** `"` 로 시작하는 문자열을 읽어 내용을 돌려준다 — `\"`·`\\`·`\n` 만 푼다. */
    private static String readString(String s, int quote) {
        if (quote >= s.length() || s.charAt(quote) != '"') return null;
        StringBuilder b = new StringBuilder();
        int i = quote + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') return b.toString();
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(i + 1);
                if (e == 'n') b.append('\n');
                else if (e == 't') b.append('\t');
                else if (e == 'r') b.append('\r');
                else if (e == 'u' && i + 5 < s.length()) {
                    try {
                        b.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                        i += 6;
                        continue;
                    } catch (NumberFormatException ignored) {
                        b.append(e);
                    }
                } else b.append(e);
                i += 2;
                continue;
            }
            b.append(c);
            i++;
        }
        return null;
    }

    private static int skipToColon(String s, int from) {
        int i = s.indexOf(':', from + 1);
        return i;
    }

    private static int skipToComma(String s, int from) {
        int i = from;
        boolean inStr = false;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (inStr) {
                if (c == '\\') i++;
                else if (c == '"') inStr = false;
            } else if (c == '"') {
                inStr = true;
            } else if (c == ',') {
                return i;
            }
            i++;
        }
        return i;
    }

    // ────────────────────────────────────── 쓰는 쪽 도우미

    /** `MdirCore.BRAIN_*` 값. */
    int kindCode() {
        return kindCode(kind);
    }

    static int kindCode(String kind) {
        if ("photo".equals(kind)) return MdirCore.BRAIN_PHOTO;
        if ("video".equals(kind)) return MdirCore.BRAIN_VIDEO;
        if ("audio".equals(kind)) return MdirCore.BRAIN_AUDIO;
        if ("apk".equals(kind)) return MdirCore.BRAIN_APK;
        if ("doc".equals(kind)) return MdirCore.BRAIN_DOC;
        if ("zip".equals(kind)) return MdirCore.BRAIN_ZIP;
        return MdirCore.BRAIN_ALL;
    }

    /** 사진·영상·음악 — MediaStore 가 바로 아는 종류. */
    boolean mediaKind() {
        return "photo".equals(kind) || "video".equals(kind) || "audio".equals(kind);
    }

    /** 두뇌가 고른 조건으로 파일을 찾는 일인가. */
    boolean isSearch() {
        return MEDIA_FILES.equals(action) || SMART_SEARCH.equals(action) || PLAY_LATEST.equals(action);
    }

    /** 기간 조건이 있는가. */
    boolean dated() {
        return from > 0 || to > 0;
    }

    /** 크기 조건이 있는가. */
    boolean sized() {
        return sizeMin > 0 || sizeMax > 0;
    }

    /**
     * `open_dir` 이 옮겨 갈 실제 경로 — `root` 는 내장 메모리 맨 위(`/storage/emulated/0`).
     * 모르는 열쇠나 `external` 이면 null (외장은 [외장] 단추로만 연다).
     */
    String dirPath(String root) {
        if (dir.isEmpty() || root == null) return null;
        if ("root".equals(dir)) return root;
        if ("download".equals(dir)) return join(root, "Download");
        if ("dcim".equals(dir)) return join(root, "DCIM");
        if ("pictures".equals(dir)) return join(root, "Pictures");
        if ("music".equals(dir)) return join(root, "Music");
        if ("movies".equals(dir)) return join(root, "Movies");
        if ("documents".equals(dir)) return join(root, "Documents");
        return null;
    }

    /** 폴더 열쇠의 한국어 이름. */
    static String dirLabel(String key) {
        if ("download".equals(key)) return "다운로드";
        if ("dcim".equals(key)) return "DCIM";
        if ("pictures".equals(key)) return "사진";
        if ("music".equals(key)) return "음악";
        if ("movies".equals(key)) return "영상";
        if ("documents".equals(key)) return "문서";
        if ("root".equals(key)) return "내장 메모리";
        if ("external".equals(key)) return "외장 메모리";
        return "폴더";
    }

    /** 머리줄·상태줄에 쓸 말 — 두뇌가 준 label, 없으면 문장 그대로. */
    String describe() {
        if (label != null && !label.isEmpty()) return label;
        return query == null ? "" : query;
    }

    /**
     * F9 찾기 입력창에 쓴 말이 '자연어 명령'인가 (v1.0.15).
     *
     * 두 낱말 이상이거나 시키는 말(찾아·재생·틀어·열어·보여·정렬·검색…)이 들어 있으면
     * 두뇌에 넘기고, "보고서" 처럼 낱말 하나만 치면 예전대로 지금 폴더에서 이름을 찾는다.
     */
    static boolean looksLikeCommand(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty()) return false;
        if (t.indexOf('*') >= 0 || t.indexOf('?') >= 0) return false;   // 와일드카드는 늘 이름 찾기
        if (t.indexOf(' ') >= 0) return true;
        return t.contains("재생") || t.contains("틀어") || t.contains("찾아") || t.contains("보여")
                || t.contains("열어") || t.contains("정렬") || t.contains("보기") || t.contains("검색")
                || t.contains("가줘") || t.contains("찾기");
    }

    private static String join(String a, String b) {
        if (a.endsWith("/")) return a + b;
        return a + "/" + b;
    }

    /**
     * 두뇌가 고른 순서로 줄을 세운다 — "크기순"·"이름순" 처럼 말했을 때.
     * 정한 것이 없으면 최신순(수정 시각 내림차순)이다.
     */
    static void sortRows(java.util.List<Panel.Row> rows, String sort) {
        if (rows == null || rows.size() < 2) return;
        java.util.Comparator<Panel.Row> c;
        if ("name_asc".equals(sort)) {
            c = new java.util.Comparator<Panel.Row>() {
                public int compare(Panel.Row a, Panel.Row b) {
                    return a.name.toLowerCase().compareTo(b.name.toLowerCase());
                }
            };
        } else if ("size_desc".equals(sort) || "size_asc".equals(sort)) {
            final boolean desc = "size_desc".equals(sort);
            c = new java.util.Comparator<Panel.Row>() {
                public int compare(Panel.Row a, Panel.Row b) {
                    int r = a.size < b.size ? -1 : (a.size > b.size ? 1 : 0);
                    if (r == 0) r = a.mtime < b.mtime ? -1 : (a.mtime > b.mtime ? 1 : 0);
                    return desc ? -r : r;
                }
            };
        } else if ("time_asc".equals(sort)) {
            c = new java.util.Comparator<Panel.Row>() {
                public int compare(Panel.Row a, Panel.Row b) {
                    return a.mtime < b.mtime ? -1 : (a.mtime > b.mtime ? 1 : 0);
                }
            };
        } else if ("ext_asc".equals(sort)) {
            c = new java.util.Comparator<Panel.Row>() {
                public int compare(Panel.Row a, Panel.Row b) {
                    int r = a.ext.toLowerCase().compareTo(b.ext.toLowerCase());
                    if (r == 0) r = a.name.toLowerCase().compareTo(b.name.toLowerCase());
                    return r;
                }
            };
        } else {
            c = new java.util.Comparator<Panel.Row>() {
                public int compare(Panel.Row a, Panel.Row b) {
                    int r = a.mtime < b.mtime ? 1 : (a.mtime > b.mtime ? -1 : 0);
                    if (r == 0) r = a.name.compareTo(b.name);
                    return r;
                }
            };
        }
        java.util.Collections.sort(rows, c);
    }
}
