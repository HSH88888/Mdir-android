package com.hsh.mdir;

/**
 * BrainPlan 단위 시험 (v1.0.15) — 두뇌(Rust `mdir-core::brain`)가 준 JSON 을 화면이 읽는 부분.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · "2000년대 동영상"·"어제 받은 apk" 처럼 말하면 그 조건(종류·기간·크기·이름)이 그대로 들어온다.
 *   · 폴더 열기는 `다운로드`·`사진`·`내장 메모리` 같은 말을 실제 경로로 바꾼다.
 *   · 정렬·보기·재생 같은 일은 따로 표시해, 화면이 곧바로 실행할 수 있게 한다.
 *   · 이름이 깨진 JSON 이 오면 null 로 돌려주어 화면이 조용히 넘어간다.
 */
public class BrainPlanTest {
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

    /** Rust `brain::interpret("2000년대 동영상 파일만 찾아줘")` 가 실제로 내놓는 JSON. */
    static final String VIDEO_2000 = "{\"ok\":true,\"action\":\"smart_search\",\"kind\":\"video\","
            + "\"from\":946652400,\"to\":1262271600,\"sizeMin\":0,\"sizeMax\":0,\"keyword\":\"\","
            + "\"sort\":\"time_desc\",\"view\":\"\",\"dir\":\"\",\"play\":false,"
            + "\"label\":\"2000년대 · 동영상\",\"dateLabel\":\"2000년대\",\"sizeLabel\":\"\","
            + "\"unknown\":false,\"query\":\"2000년대 동영상 파일만 찾아줘\"}";

    static final String DOWNLOAD = "{\"ok\":true,\"action\":\"open_dir\",\"kind\":\"all\","
            + "\"from\":0,\"to\":0,\"sizeMin\":0,\"sizeMax\":0,\"keyword\":\"\",\"sort\":\"\","
            + "\"view\":\"\",\"dir\":\"download\",\"play\":false,\"label\":\"[다운로드] 폴더 열기\","
            + "\"dateLabel\":\"\",\"sizeLabel\":\"\",\"unknown\":false,\"query\":\"다운로드 열어줘\"}";

    static final String CHOSUNG = "{\"ok\":true,\"action\":\"smart_search\",\"kind\":\"all\","
            + "\"from\":0,\"to\":0,\"sizeMin\":0,\"sizeMax\":0,\"keyword\":\"ㅁㄷㅇ\",\"sort\":\"\","
            + "\"view\":\"\",\"dir\":\"\",\"play\":false,\"label\":\"\\\"ㅁㄷㅇ\\\"\","
            + "\"dateLabel\":\"\",\"sizeLabel\":\"\",\"unknown\":false,\"query\":\"ㅁㄷㅇ 찾아줘\"}";

    public static void main(String[] args) {
        System.out.println("[읽기 — 2000년대 동영상]");
        BrainPlan p = BrainPlan.parse(VIDEO_2000);
        check("JSON 을 읽는다", p != null, "");
        if (p != null) {
            check("일 = smart_search", BrainPlan.SMART_SEARCH.equals(p.action), p.action);
            check("종류 = video", "video".equals(p.kind), p.kind);
            check("2000-01-01 00:00 KST (946652400)", p.from == 946_652_400L, "" + p.from);
            check("2010-01-01 00:00 KST (1262271600)", p.to == 1_262_271_600L, "" + p.to);
            check("기간 조건 있음", p.dated(), "");
            check("크기 조건 없음", !p.sized(), "");
            check("이름 조건 없음", p.keyword.isEmpty(), p.keyword);
            check("찾기 일이다", p.isSearch(), p.action);
            check("MediaStore 종류다", p.mediaKind(), p.kind);
            check("B·R·A·I·N 코드 = 영상", p.kindCode() == MdirCore.BRAIN_VIDEO, "" + p.kindCode());
            check("설명 = 2000년대 · 동영상", "2000년대 · 동영상".equals(p.describe()), p.describe());
            check("날짜 말 = 2000년대", "2000년대".equals(p.dateLabel), p.dateLabel);
            check("재생 아님", !p.play, "");
            check("못 알아들음 아님", !p.unknown, "");
        }

        System.out.println("[읽기 — 폴더 열기]");
        BrainPlan d = BrainPlan.parse(DOWNLOAD);
        check("action = open_dir", d != null && BrainPlan.OPEN_DIR.equals(d.action), d == null ? "null" : d.action);
        check("찾기 일이 아니다", d != null && !d.isSearch(), "");
        check("다운로드 경로", d != null && ("/storage/emulated/0/Download").equals(d.dirPath("/storage/emulated/0")),
                d == null ? "null" : String.valueOf(d.dirPath("/storage/emulated/0")));
        check("끝 슬래시 루트도 견딘다", d != null
                && ("/storage/emulated/0/Download").equals(d.dirPath("/storage/emulated/0/")), "");
        check("열쇠 이름", "다운로드".equals(BrainPlan.dirLabel("download")), BrainPlan.dirLabel("download"));

        System.out.println("[읽기 — 초성]");
        BrainPlan c = BrainPlan.parse(CHOSUNG);
        check("이름 = ㅁㄷㅇ", c != null && "ㅁㄷㅇ".equals(c.keyword), c == null ? "null" : c.keyword);
        check("종류 = all", c != null && "all".equals(c.kind), c == null ? "null" : c.kind);
        check("코드 = 전체", c != null && c.kindCode() == MdirCore.BRAIN_ALL, "");
        check("설명에 따옴표", c != null && c.describe().equals("\"ㅁㄷㅇ\""), c == null ? "null" : c.describe());

        System.out.println("[읽기 — 기타]");
        check("null 은 null", BrainPlan.parse(null) == null, "");
        check("빈 문자열은 null", BrainPlan.parse("") == null, "");
        check("ok=false 는 null", BrainPlan.parse("{\"ok\":false,\"err\":\"x\"}") == null, "");
        check("깨진 JSON 은 null", BrainPlan.parse("{\"ok\":true,\"action\"") == null, "");

        BrainPlan s = BrainPlan.parse("{\"ok\":true,\"action\":\"sort\",\"kind\":\"all\",\"sort\":\"size_desc\","
                + "\"label\":\"큰 것부터 정렬\"}");
        check("정렬 계획", s != null && BrainPlan.SORT.equals(s.action) && "size_desc".equals(s.sort), "");
        check("정렬은 찾기 일이 아니다", s != null && !s.isSearch(), "");

        BrainPlan v = BrainPlan.parse("{\"ok\":true,\"action\":\"view\",\"view\":\"icons\",\"label\":\"아이콘 보기\"}");
        check("보기 계획", v != null && "icons".equals(v.view), "");

        BrainPlan play = BrainPlan.parse("{\"ok\":true,\"action\":\"play_latest\",\"kind\":\"video\",\"play\":true,"
                + "\"sort\":\"time_desc\",\"label\":\"동영상\"}");
        check("재생 계획", play != null && play.play && BrainPlan.PLAY_LATEST.equals(play.action), "");
        check("재생도 찾기 일이다", play != null && play.isSearch(), "");

        System.out.println("[폴더 열쇠 → 경로]");
        String root = "/storage/emulated/0";
        check("root", root.equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"root\"}").dirPath(root)), "");
        check("dcim", (root + "/DCIM").equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"dcim\"}").dirPath(root)), "");
        check("pictures", (root + "/Pictures").equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"pictures\"}").dirPath(root)), "");
        check("music", (root + "/Music").equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"music\"}").dirPath(root)), "");
        check("movies", (root + "/Movies").equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"movies\"}").dirPath(root)), "");
        check("documents", (root + "/Documents").equals(BrainPlan.parse("{\"ok\":true,\"dir\":\"documents\"}").dirPath(root)), "");
        check("external 은 null (외장 단추로만)", BrainPlan.parse("{\"ok\":true,\"dir\":\"external\"}").dirPath(root) == null, "");
        check("모르는 열쇠는 null", BrainPlan.parse("{\"ok\":true,\"dir\":\"??\"}").dirPath(root) == null, "");

        System.out.println("[F9 입력창 — 자연어 명령인가]");
        check("사진 파일만 → 명령", BrainPlan.looksLikeCommand("사진 파일만"), "");
        check("2000년대 동영상 → 명령", BrainPlan.looksLikeCommand("2000년대 동영상"), "");
        check("음악 틀어줘 → 명령", BrainPlan.looksLikeCommand("음악틀어줘"), "");
        check("보고서 → 이름 찾기", !BrainPlan.looksLikeCommand("보고서"), "");
        check("*.jpg → 이름 찾기", !BrainPlan.looksLikeCommand("*.jpg"), "");
        check("와일드카드는 늘 이름 찾기", !BrainPlan.looksLikeCommand("보고서* 찾아"), "");
        check("빈 말은 명령 아님", !BrainPlan.looksLikeCommand("   "), "");
        check("null 도 견딘다", !BrainPlan.looksLikeCommand(null), "");

        System.out.println("[결과 정렬]");
        java.util.ArrayList<Panel.Row> rows = new java.util.ArrayList<>();
        rows.add(row("가.mp4", 300, 1_700_000_300L));
        rows.add(row("나.mp4", 100, 1_700_000_100L));
        rows.add(row("다.mp4", 200, 1_700_000_200L));

        BrainPlan.sortRows(rows, "size_desc");
        check("크기 큰 것부터", rows.get(0).name.equals("가.mp4") && rows.get(2).name.equals("나.mp4"),
                rows.get(0).name + "," + rows.get(2).name);
        BrainPlan.sortRows(rows, "size_asc");
        check("크기 작은 것부터", rows.get(0).name.equals("나.mp4"), rows.get(0).name);
        BrainPlan.sortRows(rows, "name_asc");
        check("이름순 (가나다)", rows.get(0).name.equals("가.mp4") && rows.get(1).name.equals("나.mp4"),
                rows.get(0).name + "," + rows.get(1).name);
        BrainPlan.sortRows(rows, "time_asc");
        check("오래된 것부터", rows.get(0).name.equals("나.mp4"), rows.get(0).name);
        BrainPlan.sortRows(rows, "");
        check("기본은 최신순", rows.get(0).name.equals("가.mp4"), rows.get(0).name);
        BrainPlan.sortRows(null, "size_desc");
        check("null 목록도 견딘다", true, "");
        java.util.ArrayList<Panel.Row> one = new java.util.ArrayList<>();
        one.add(row("하나.mp4", 1, 1));
        BrainPlan.sortRows(one, "size_desc");
        check("한 개는 그대로", one.get(0).name.equals("하나.mp4"), "");

        System.out.println();
        System.out.println("BrainPlan: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }

    static Panel.Row row(String name, long size, long mtime) {
        Panel.Row r = new Panel.Row();
        r.name = name;
        r.size = size;
        r.mtime = mtime;
        r.ext = "mp4";
        return r;
    }
}
