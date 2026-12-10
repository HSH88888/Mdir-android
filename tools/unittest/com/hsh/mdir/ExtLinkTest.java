package com.hsh.mdir;

/**
 * ExtLink 단위 시험 — 확장자별 연결 프로그램 기억 (v1.0.9).
 *
 * 사용자 요청: 사진·동영상을 열 때 [MDIR 뷰어/플레이어] ↔ [다른 앱으로 열기] 를 고르고
 * "늘 이렇게 열기"를 고르면 그 확장자에 기억해 두며, [연결] 창에서 하나씩/모두 다시 초기화한다.
 */
public class ExtLinkTest {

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

    public static void main(String[] args) {
        System.out.println("[처음에는 기억이 없다 — 열 때 묻는다]");
        ExtLink e = ExtLink.decode(null);
        check("빈 기억", e.isEmpty() && e.size() == 0, "" + e.size());
        check("jpg = 묻기", e.get("jpg") == ExtLink.NONE, "" + e.get("jpg"));
        check("빈 저장 문자열", "".equals(e.encode()), e.encode());
        check("줄 없음", e.summaryLines().length == 0, "" + e.summaryLines().length);

        System.out.println("[기억하기]");
        e.put("jpg", ExtLink.MDIR);
        e.put("mp4", ExtLink.APP);
        check("jpg = MDIR", e.get("jpg") == ExtLink.MDIR, "" + e.get("jpg"));
        check("mp4 = 다른 앱", e.get("mp4") == ExtLink.APP, "" + e.get("mp4"));
        check("png 는 아직 묻기", e.get("png") == ExtLink.NONE, "" + e.get("png"));
        check("두 개", e.size() == 2, "" + e.size());
        check("저장 문자열", "jpg=1;mp4=2".equals(e.encode()), e.encode());

        System.out.println("[확장자 정리 — 점·대소문자]");
        check("앞의 점", e.get(".jpg") == ExtLink.MDIR, "" + e.get(".jpg"));
        check("대문자", e.get("JPG") == ExtLink.MDIR, "" + e.get("JPG"));
        e.put(".MP4", ExtLink.MDIR);
        check("대문자로 다시 기억 → 값이 바뀐다", e.get("mp4") == ExtLink.MDIR, "" + e.get("mp4"));
        check("중복은 안 늘어난다", e.size() == 2, "" + e.size());

        System.out.println("[잘못된 값은 기억하지 않는다]");
        ExtLink bad = ExtLink.decode("");
        bad.put("jpg", ExtLink.NONE);
        bad.put("", ExtLink.MDIR);
        bad.put(null, ExtLink.MDIR);
        check("NONE·빈 확장자·null 은 무시", bad.isEmpty(), "" + bad.size());

        System.out.println("[저장 문자열 읽기 — 틀린 조각은 건너뛴다]");
        ExtLink d = ExtLink.decode("jpg=1;garbage;=2;png=9;mp4=2;webp=x;");
        check("jpg 살아남음", d.get("jpg") == ExtLink.MDIR, "" + d.get("jpg"));
        check("mp4 살아남음", d.get("mp4") == ExtLink.APP, "" + d.get("mp4"));
        check("값 9 는 버림", d.get("png") == ExtLink.NONE, "" + d.get("png"));
        check("webp 는 버림", d.get("webp") == ExtLink.NONE, "" + d.get("webp"));
        check("두 개만", d.size() == 2, "" + d.size());
        check("다시 저장해도 같은 값", "jpg=1;mp4=2".equals(d.encode()), d.encode());

        System.out.println("[하나씩 초기화 / 모두 초기화]");
        check("png 지우기 — 없던 것", !d.clear("png"), "");
        check("jpg 지우기", d.clear("jpg"), "");
        check("jpg 는 이제 묻기", d.get("jpg") == ExtLink.NONE, "" + d.get("jpg"));
        check("하나 남음", d.size() == 1, "" + d.size());
        int n = d.clearAll();
        check("모두 지운 수", n == 1, "" + n);
        check("이제 비었다", d.isEmpty(), "" + d.size());

        System.out.println("[보여 줄 줄 — 정렬·글자]");
        ExtLink s = ExtLink.decode("webp=2;mp4=1;jpg=1;mov=1");
        String[] lines = s.summaryLines();
        check("네 줄", lines.length == 4, "" + lines.length);
        check("정렬 순서 (jpg, mov, mp4, webp)",
                "jpg".equals(s.sortedExts().get(0)) && "webp".equals(s.sortedExts().get(3)),
                java.util.Arrays.toString(s.sortedExts().toArray()));
        check("사진 줄 = MDIR 사진 뷰어", lines[0].contains("MDIR 사진 뷰어"), lines[0]);
        check("동영상 줄 = MDIR 동영상 플레이어", lines[2].contains("MDIR 동영상 플레이어"), lines[2]);
        check("다른 앱 줄", lines[3].contains("다른 앱으로 열기"), lines[3]);

        System.out.println("[단추 글자 ↔ 선택 값]");
        check("사진 단추", "[MDIR 사진 뷰어]".equals(ExtLink.buttonLabel(false)),
                ExtLink.buttonLabel(false));
        check("동영상 단추", "[MDIR 동영상 플레이어]".equals(ExtLink.buttonLabel(true)),
                ExtLink.buttonLabel(true));
        check("0번 단추 = MDIR", ExtLink.choiceOfButton(0) == ExtLink.MDIR, "");
        check("1번 단추 = 다른 앱", ExtLink.choiceOfButton(1) == ExtLink.APP, "");
        check("2번 단추(취소) = 기억 안 함", ExtLink.choiceOfButton(2) == ExtLink.NONE, "");
        check("글자 — 묻기", "열 때 묻기".equals(ExtLink.label(ExtLink.NONE, false)), "");
        check("글자 — 사진", "MDIR 사진 뷰어".equals(ExtLink.label(ExtLink.MDIR, false)), "");
        check("글자 — 동영상", "MDIR 동영상 플레이어".equals(ExtLink.label(ExtLink.MDIR, true)), "");

        System.out.println("[이름에서 확장자]");
        check("경로", "jpg".equals(ExtLink.extOf("/a/b/C.JPG")), ExtLink.extOf("/a/b/C.JPG"));
        check("점으로 시작", "".equals(ExtLink.extOf(".mp4")), ExtLink.extOf(".mp4"));
        check("확장자 없음", "".equals(ExtLink.extOf("README")), ExtLink.extOf("README"));

        System.out.println();
        System.out.println("ExtLink: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
