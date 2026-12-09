package com.hsh.mdir;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * 상단 툴바의 자동 줄바꿈 상자 (v1.0.6).
 *
 * 항목을 왼쪽부터 한 줄기로 놓고, 화면 가로 폭에 맞춰 스스로 줄을 바꾼다.
 *   · 펼친 폴드·가로 화면처럼 폭이 넓으면 → 1~2줄로 위쪽부터 채운다(오른쪽이 비지 않는다).
 *   · 접힘·세로 화면처럼 좁으면 → 2~3줄로 자연스럽게 내려간다.
 * 줄 나눔 규칙 자체는 {@link ToolBar#rowOfItems} 에 있고(tools/unittest 가 같은 식을 검사한다),
 * 이 ViewGroup 은 자식을 재어 그 결과대로 놓기만 한다.
 *
 * [∨] 같은 오른쪽 고정 단추는 {@link #setTrailing} 으로 첫 줄 오른쪽 끝에 붙인다.
 * 그 폭만큼 첫 줄에 쓸 수 있는 폭이 줄어, 항목이 단추를 밀어내거나 겹치지 않는다.
 */
class BarFlow extends ViewGroup {

    private final int gap;
    private final List<View> items = new ArrayList<>();
    private View trailing;
    private int rowH;
    private int[] rowOf = new int[0];
    private int rows = 1;

    BarFlow(Context c) {
        super(c);
        gap = Dos.dp(c, ToolBar.GAP_DP);
    }

    /** 한 줄 높이 (dp) — MainActivity.BAR_ROW_DP. */
    void setRowHeightDp(int dp) {
        rowH = Dos.dp(getContext(), dp);
        requestLayout();
    }

    /** 툴바 항목 하나를 흐름에 더한다(왼쪽부터). */
    void addItem(View v) {
        items.add(v);
        addView(v);
    }

    /** 첫 줄 오른쪽 끝에 고정할 단추([∨]/[▲]) — 없으면 null. */
    void setTrailing(View v) {
        trailing = v;
        if (v != null) addView(v);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected boolean checkLayoutParams(LayoutParams p) {
        return p != null;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int wMode = MeasureSpec.getMode(wSpec);
        int availW = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
        int row = Math.max(rowH, Dos.dp(getContext(), 34));

        int arrowW = 0;
        if (trailing != null) {
            trailing.measure(MeasureSpec.makeMeasureSpec(Math.max(0, availW), MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(row, MeasureSpec.AT_MOST));
            arrowW = trailing.getMeasuredWidth();
        }

        int[] widths = new int[items.size()];
        int childH = 0;
        for (int i = 0; i < items.size(); i++) {
            View c = items.get(i);
            int cw = wMode == MeasureSpec.UNSPECIFIED
                    ? MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                    : MeasureSpec.makeMeasureSpec(Math.max(0, availW), MeasureSpec.AT_MOST);
            c.measure(cw, MeasureSpec.makeMeasureSpec(row, MeasureSpec.AT_MOST));
            widths[i] = c.getMeasuredWidth();
            childH = Math.max(childH, c.getMeasuredHeight());
        }

        // 폭이 정해지지 않은 경우(드물다)에는 잰 폭을 다 더해 한 줄로 둔다.
        if (availW <= 0) {
            for (int wd : widths) availW += wd + gap;
        }
        float reserve = trailing == null ? 0f : arrowW + gap;
        rowOf = ToolBar.rowOfItems(widths, gap, availW, reserve);
        rows = ToolBar.rowsIn(rowOf);

        int needH = Math.max(row, childH) * rows + getPaddingTop() + getPaddingBottom();
        int w = MeasureSpec.getSize(wSpec);
        if (wMode == MeasureSpec.UNSPECIFIED) {
            int total = 0;
            for (int x : widths) total += x + gap;
            w = total + getPaddingLeft() + getPaddingRight()
                    + (trailing == null ? 0 : arrowW + gap);
        }
        setMeasuredDimension(w, resolveSize(needH, hSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (rowOf.length != items.size()) return;   // 아직 재지 않았다
        int left = getPaddingLeft();
        int right = r - l - getPaddingRight();
        int arrowW = trailing == null ? 0 : trailing.getMeasuredWidth();
        int step = rows <= 0 ? getHeight() : (b - t - getPaddingTop() - getPaddingBottom()) / rows;
        if (step <= 0) step = rowH;

        int row = 0;
        int x = left;
        for (int i = 0; i < items.size(); i++) {
            if (rowOf[i] != row) {
                row = rowOf[i];
                x = left;
            }
            View c = items.get(i);
            int cw = c.getMeasuredWidth();
            int ch = c.getMeasuredHeight();
            int top = getPaddingTop() + row * step + Math.max(0, (step - ch) / 2);
            c.layout(x, top, x + cw, top + ch);
            x += cw + gap;
        }

        if (trailing != null) {
            int ch = trailing.getMeasuredHeight();
            int top = getPaddingTop() + Math.max(0, (step - ch) / 2);
            int tx = Math.max(left, right - arrowW);
            trailing.layout(tx, top, tx + arrowW, top + ch);
        }
    }
}
