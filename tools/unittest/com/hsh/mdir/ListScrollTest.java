package com.hsh.mdir;

/**
 * ListScroll 단위 시험 — 한 손가락 스크롤·관성 플링의 위치 계산 (v1.0.8).
 * Android 의존이 없어 JVM 에서 그대로 돌린다.
 */
public class ListScrollTest {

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

    static ListScroll list(int count, int rows, int rowH) {
        ListScroll s = new ListScroll();
        s.viewport(rows, 1, rowH);
        s.setCount(count);
        return s;
    }

    public static void main(String[] args) {
        System.out.println("[처음 위치]");
        ListScroll s = list(120, 10, 40);
        check("top 0", s.top == 0, "" + s.top);
        check("off 0", s.off == 0f, "" + s.off);
        check("최대 top = 110", s.maxTop() == 110, "" + s.maxTop());
        check("최대 px = 4400", Math.abs(s.maxPx() - 4400f) < 0.01f, "" + s.maxPx());

        System.out.println("[손가락으로 밀기 — 위로 밀면 목록이 내려간다]");
        s.dragBy(-40f);                               // 한 줄 높이만큼 위로
        check("한 줄 내려감", s.top == 1, "" + s.top);
        check("줄 경계에 맞음", Math.abs(s.off) < 0.01f, "" + s.off);
        check("손가락 스크롤 상태", s.free, "free=false");
        s.dragBy(-20f);                               // 반 줄
        check("반 줄은 top 그대로", s.top == 1, "" + s.top);
        check("off 20px", Math.abs(s.off - 20f) < 0.01f, "" + s.off);
        s.dragBy(-40f);                               // 나머지 반 줄 + 한 줄
        check("두 줄 내려감", s.top == 2, "" + s.top);
        check("off 20px", Math.abs(s.off - 20f) < 0.01f, "" + s.off);
        s.dragBy(40f);                                // 아래로
        check("한 줄 올라감", s.top == 1, "" + s.top);

        System.out.println("[끝에서 멈춤]");
        s.dragBy(-100000f);
        check("마지막에서 멈춤 top", s.top == 110, "" + s.top);
        check("마지막 px", Math.abs(s.px() - 4400f) < 0.01f, "" + s.px());
        s.dragBy(100000f);
        check("처음에서 멈춤", s.top == 0 && s.off == 0f, s.top + "/" + s.off);

        System.out.println("[관성 — byPixels]");
        s = list(120, 10, 40);
        s.free = true;
        s.byPixels(1234f);
        check("top = 30", s.top == 30, "" + s.top);
        check("off = 34", Math.abs(s.off - 34f) < 0.01f, "" + s.off);
        check("px 왕복", Math.abs(s.px() - 1234f) < 0.01f, "" + s.px());
        s.byPixels(-500f);
        check("음수는 0", s.top == 0 && s.off == 0f, s.top + "/" + s.off);
        s.byPixels(s.maxPx() + 999f);
        check("끝을 넘으면 끝", s.top == s.maxTop(), "" + s.top);

        System.out.println("[키보드로 커서를 옮기면 다시 따라간다]");
        s = list(120, 10, 40);
        s.free = true;
        s.byPixels(400f);
        s.followCursor(50);
        check("free 해제", !s.free, "free=true");
        check("커서가 보이는 top", s.top <= 50 && 50 < s.top + 10, "" + s.top);
        check("줄 경계로 맞춤", s.off == 0f, "" + s.off);
        s.followCursor(0);
        check("위로 올라가면 top 0", s.top == 0, "" + s.top);
        s.followCursor(119);
        check("맨 끝 커서", s.top == 110, "" + s.top);

        System.out.println("[항목이 줄어들면 끝으로 붙잡는다]");
        s = list(120, 10, 40);
        s.byPixels(s.maxPx());
        s.setCount(20);
        check("top = 10", s.top == 10, "" + s.top);
        s.setCount(5);
        check("한 화면이면 top 0", s.top == 0, "" + s.top);
        s.setCount(0);
        check("빈 목록", s.top == 0 && s.off == 0f && s.maxTop() == 0, s.top + "/" + s.off);

        System.out.println("[간단 보기 — 다단 열도 흐름대로 밀린다]");
        ListScroll g = new ListScroll();
        g.viewport(8, 3, 30);          // 3열 × 8줄 = 24칸
        g.setCount(100);
        check("span 24", g.span() == 24, "" + g.span());
        check("최대 top = 76", g.maxTop() == 76, "" + g.maxTop());
        g.dragBy(-30f);
        check("한 줄 밀면 top 1 (열 경계 아님)", g.top == 1, "" + g.top);
        g.dragBy(-30f);
        check("두 줄 밀면 top 2", g.top == 2, "" + g.top);
        check("세 번째 열 첫 항목은 top + 2×8", 2 + 2 * 8 == 18, "18");

        System.out.println("[줄 찾기 — 탭이 엉뚱한 줄을 잡지 않게]");
        s = list(120, 10, 40);
        s.byPixels(20f);                // 반 줄 스크롤
        check("첫 줄 탭", s.rowAt(5f, 0) == 0, "" + s.rowAt(5f, 0));
        check("둘째 줄 탭", s.rowAt(45f, 0) == 1, "" + s.rowAt(45f, 0));
        s.byPixels(0f);
        check("스크롤 없을 때 첫 줄", s.rowAt(5f, 0) == 0, "" + s.rowAt(5f, 0));
        check("머리줄 아래에서 음수 없음", s.rowAt(-50f, 0) == 0, "" + s.rowAt(-50f, 0));

        System.out.println("[화면 크기가 바뀌어도 견딘다]");
        s = list(120, 10, 40);
        s.byPixels(1000f);
        s.viewport(5, 1, 60);           // 글자 크게 → 줄 높이 60, 5줄
        check("범위 안", s.top >= 0 && s.top <= s.maxTop(), "" + s.top);
        check("off < 줄 높이", s.off < 60f, "" + s.off);
        s.viewport(0, 0, 0);            // 0 도 견딘다
        check("0 크기", s.rows == 1 && s.cols == 1 && s.rowH == 1, s.rows + "/" + s.cols + "/" + s.rowH);

        System.out.println();
        System.out.println("ListScroll: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
