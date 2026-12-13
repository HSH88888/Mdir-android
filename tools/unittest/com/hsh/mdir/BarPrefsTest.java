package com.hsh.mdir;

/**
 * BarPrefs 단위 시험 (v1.0.12 · v1.0.18) — [버튼 설정] 창의 목록과 저장 문자열.
 *
 * 사용자가 정한 규칙을 그대로 검사한다:
 *   · 저장소·미디어·배치·보기 단추는 모두 켜고 끌 수 있다 — 툴바 항목과 목록이 정확히 같다.
 *   · v1.0.18 — [글자]·[음성]을 뺐고 [연결] 은 저장소 묶음으로 올렸다.
 *   · [버튼 설정] 자신은 숨길 수 없다(끄면 다시 켤 길이 없어지므로).
 *   · 끈 이름만 쉼표로 이어 저장하고, 앱을 다시 켜도 그대로 돌아온다.
 */
public class BarPrefsTest {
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

    static boolean has(String[] arr, String s) {
        for (String x : arr) {
            if (x.equals(s)) return true;
        }
        return false;
    }

    static boolean same(String[] row, String... want) {
        if (row.length != want.length) return false;
        for (int i = 0; i < want.length; i++) {
            if (!want[i].equals(row[i])) return false;
        }
        return true;
    }

    public static void main(String[] args) {
        System.out.println("[목록 — 툴바 항목과 같다]");
        String[] hideable = BarPrefs.hideable();
        int barItems = ToolBar.TOP.length + ToolBar.BOTTOM.length;
        for (String[] row : ToolBar.MORE) barItems += row.length;
        check("숨길 수 있는 수 = 툴바 항목 - [버튼 설정] 1칸", hideable.length == barItems - 1,
                hideable.length + " vs " + (barItems - 1));
        for (String s : ToolBar.TOP) {
            check("1줄 — " + s, BarPrefs.isHideable(s), s);
        }
        for (String s : ToolBar.BOTTOM) {
            check("3줄 — " + s, BarPrefs.isHideable(s), s);
        }
        for (String[] row : ToolBar.MORE) {
            for (String s : row) {
                if (ToolBar.SETUP.equals(s)) continue;
                check("내림 — " + s, BarPrefs.isHideable(s), s);
            }
        }
        check("[버튼 설정] 은 숨길 수 없다", !BarPrefs.isHideable(ToolBar.SETUP), "");
        check("없는 이름", !BarPrefs.isHideable("없는버튼"), "");
        check("null", !BarPrefs.isHideable(null), "");
        check("미디어 6가지가 다 있다", has(hideable, "사진파일") && has(hideable, "사진폴더")
                && has(hideable, "음악파일") && has(hideable, "음악폴더")
                && has(hideable, "영상파일") && has(hideable, "영상폴더"), "");
        check("[연결] 은 숨길 수 있다 (저장소 묶음)", BarPrefs.isHideable("연결") && has(BarPrefs.GROUPS[0], "연결"),
                java.util.Arrays.toString(BarPrefs.GROUPS[0]));
        check("[글자] 는 목록에서 뺐다", !BarPrefs.isHideable("글자"), "");
        check("[음성] 은 목록에서 뺐다 (키보드 [음성 명령])", !BarPrefs.isHideable("음성"), "");
        check("보기 묶음 = 자세히 간단 아이콘 가- 가+ 아- 아+", same(BarPrefs.GROUPS[4],
                "보기", "자세히", "간단", "아이콘", "가-", "가+", "아-", "아+"),
                java.util.Arrays.toString(BarPrefs.GROUPS[4]));

        System.out.println("[저장 문자열]");
        check("빈 집합은 빈 문자열", "".equals(BarPrefs.encode(BarPrefs.showAll())), BarPrefs.encode(BarPrefs.showAll()));
        check("null 은 빈 문자열", "".equals(BarPrefs.encode(null)), "");
        java.util.LinkedHashSet<String> hid = new java.util.LinkedHashSet<>();
        hid.add("영상폴더");
        hid.add("음악");
        hid.add("사진");
        String enc = BarPrefs.encode(hid);
        check("차례가 안정적 (목록 차례)", "사진,음악,영상폴더".equals(enc), enc);
        java.util.LinkedHashSet<String> back = BarPrefs.decode(enc);
        check("되읽기 — 3개", back.size() == 3, "" + back.size());
        check("되읽기 — 내용", back.contains("사진") && back.contains("음악") && back.contains("영상폴더"), back.toString());
        check("모르는 이름은 버린다", BarPrefs.decode("사진,없는버튼,버튼 설정").size() == 1,
                BarPrefs.decode("사진,없는버튼,버튼 설정").toString());
        check("빈 문자열 되읽기", BarPrefs.decode("").isEmpty(), "");
        check("null 되읽기", BarPrefs.decode(null).isEmpty(), "");
        check("공백은 다듬는다", BarPrefs.decode(" 사진 , 음악 ").size() == 2,
                BarPrefs.decode(" 사진 , 음악 ").toString());
        check("같은 이름 두 번은 하나", BarPrefs.decode("사진,사진").size() == 1, "");

        System.out.println("[모두 보이기 / 모두 숨기기]");
        check("모두 보이기는 비어 있다", BarPrefs.showAll().isEmpty(), "");
        check("모두 숨기기는 전부", BarPrefs.hideAll().size() == hideable.length, "" + BarPrefs.hideAll().size());
        check("모두 숨겨도 [버튼 설정] 은 보인다", BarPrefs.isVisible(BarPrefs.hideAll(), ToolBar.SETUP), "");
        check("모두 숨기면 나머지는 안 보인다", !BarPrefs.isVisible(BarPrefs.hideAll(), "사진"), "");
        check("숨긴 수", BarPrefs.hiddenCount(hid) == 3, "" + BarPrefs.hiddenCount(hid));

        System.out.println("[상태줄 말]");
        check("숨긴 것 없음", BarPrefs.summary(BarPrefs.showAll()).contains("모든 버튼"), BarPrefs.summary(BarPrefs.showAll()));
        check("2개 숨김", BarPrefs.summary(BarPrefs.decode("사진,음악")).contains("2개"), BarPrefs.summary(BarPrefs.decode("사진,음악")));

        System.out.println("[툴바 흐름 — 끈 항목은 빠진다]");
        check("숨김 없으면 그대로", ToolBar.flowItems(false).length == ToolBar.flowItems(false, null).length, "");
        check("사진·문서를 끄면 2칸 줄어든다 (둘 다 1줄)",
                ToolBar.flowItems(false, BarPrefs.decode("사진,문서")).length == ToolBar.flowItems(false).length - 2,
                "" + ToolBar.flowItems(false, BarPrefs.decode("사진,문서")).length);
        check("음악은 ∨ 안이라 접힘에서 그대로 (펼치면 빠진다)",
                ToolBar.flowItems(false, BarPrefs.decode("음악")).length == ToolBar.flowItems(false).length
                        && ToolBar.flowItems(true, BarPrefs.decode("음악")).length
                        == ToolBar.flowItems(true).length - 1, "");
        check("끈 항목은 흐름에 없다", !has(ToolBar.flowItems(true, BarPrefs.decode("사진파일")), "사진파일"), "");
        check("펼치면 [버튼 설정] 은 남는다", has(ToolBar.flowItems(true, BarPrefs.hideAll()), ToolBar.SETUP), "");
        check("모두 끄고 펼치면 [버튼 설정] 하나",
                ToolBar.flowItems(true, BarPrefs.hideAll()).length == 1,
                "" + ToolBar.flowItems(true, BarPrefs.hideAll()).length);
        check("펼친 흐름도 끈 만큼 줄어든다",
                ToolBar.flowItems(true, BarPrefs.decode("사진,음악,영상")).length
                        == ToolBar.flowItems(true).length - 3,
                "" + ToolBar.flowItems(true, BarPrefs.decode("사진,음악,영상")).length);
        check("isHidden — [버튼 설정] 은 늘 false", !ToolBar.isHidden(BarPrefs.hideAll(), ToolBar.SETUP), "");
        check("isHidden — 사진", ToolBar.isHidden(BarPrefs.decode("사진"), "사진"), "");

        System.out.println();
        System.out.println("BarPrefs: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
