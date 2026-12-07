package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * 폴드8 반접힘(노트북 모드)에서 화면 아래 절반을 채우는 6행 풀 베이지 기계식 키보드.
 *
 *   ESC / F1~F10 / Del
 *   1~0 / BS
 *   Tab / Q~P / .. / PgUp
 *   전체 / A~L / Enter / PgDn
 *   ZIP / Z~M / . / Space / ▲ / Home
 *   한영 / 최근파일 / Space / End / ◀ ▼ ▶
 *
 * 이름입력·검색 다이얼로그가 열려 있으면 글쇠가 그 입력칸으로 들어간다.
 * `한영`을 켜면 두벌식 한글 자판이 되어 한글 음절로 조합된다.
 */
class FullKeyboard extends View {

    interface Listener {
        void onFullKey(String token);
    }

    static final String[][] TOKENS = {
            {"ESC", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "DEL"},
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "BS"},
            {"TAB", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "PARENT", "PGUP"},
            {"ALL", "A", "S", "D", "F", "G", "H", "J", "K", "L", "ENTER", "PGDN"},
            {"ZIP", "Z", "X", "C", "V", "B", "N", "M", "DOT", "SPACE", "UP", "HOME"},
            {"HANGEUL", "RECENT", "SPACE", "END", "LEFT", "DOWN", "RIGHT"},
    };

    private static final int PLATE = 0xFF221E19;
    private static final int PLATE_EDGE = 0xFF3A342B;

    private final Caps caps;
    private final Paint pPlate = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final int gap;
    private final float[][] weights = new float[TOKENS.length][];
    private final float[][] xs = new float[TOKENS.length][];
    private boolean korean;
    private float keyH;
    private int pressedRow = -1;
    private int pressedCol = -1;
    private Listener listener;

    FullKeyboard(Context c) {
        super(c);
        setClickable(true);
        setFocusable(false);
        caps = new Caps(c, 12f);
        pPlate.setStyle(Paint.Style.FILL);
        gap = Dos.dp(c, 4);
        for (int r = 0; r < TOKENS.length; r++) {
            float sum = 0;
            weights[r] = new float[TOKENS[r].length];
            for (int i = 0; i < TOKENS[r].length; i++) {
                float w = weight(TOKENS[r][i]);
                weights[r][i] = w;
                sum += w;
            }
            weights[r] = normalize(weights[r], sum);
            xs[r] = new float[TOKENS[r].length + 1];
        }
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    void setKorean(boolean on) {
        korean = on;
        invalidate();
    }

    boolean isKorean() {
        return korean;
    }

    private static float[] normalize(float[] w, float sum) {
        if (sum <= 0) return w;
        float[] o = new float[w.length];
        for (int i = 0; i < w.length; i++) o[i] = w[i] / sum;
        return o;
    }

    private int displayWidth(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            n += s.charAt(i) < 0x2000 ? 1 : 2;
        }
        return n;
    }

    /** 글쇠 폭 비율: 한 글자는 1, 긴 이름은 그만큼 넓게. */
    private float weight(String token) {
        String label = labelFor(token);
        int n = Math.max(1, displayWidth(label));
        if ("SPACE".equals(token)) return 2.6f;
        if ("HANGEUL".equals(token) || "RECENT".equals(token)) return 2.0f;
        if ("ALL".equals(token) || "ENTER".equals(token)) return 1.8f;
        return Math.max(0.95f, n * 0.52f + 0.5f);
    }

    String labelFor(String token) {
        if (token.length() == 1) {
            char ch = token.charAt(0);
            if (korean && Character.isLetter(ch)) return String.valueOf(Hangul.jamoLabel(ch));
            return token;
        }
        if ("TAB".equals(token)) return "Tab";
        if ("ESC".equals(token)) return "Esc";
        if ("DEL".equals(token)) return "Del";
        if ("BS".equals(token)) return "⌫";
        if ("ALL".equals(token)) return "전체";
        if ("RECENT".equals(token)) return "최근파일";
        if ("HANGEUL".equals(token)) return "한/영";
        if ("PARENT".equals(token)) return "..";
        if ("DOT".equals(token)) return ".";
        if ("SPACE".equals(token)) return "Space";
        if ("ENTER".equals(token)) return "Enter";
        if ("PGUP".equals(token)) return "PgUp";
        if ("PGDN".equals(token)) return "PgDn";
        if ("HOME".equals(token)) return "Home";
        if ("END".equals(token)) return "End";
        if ("UP".equals(token)) return "▲";
        if ("DOWN".equals(token)) return "▼";
        if ("LEFT".equals(token)) return "\u25C0";
        if ("RIGHT".equals(token)) return "\u25B6";
        if ("ZIP".equals(token)) return "ZIP";
        return token;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int rows = TOKENS.length;
        keyH = Math.max(Dos.dp(getContext(), 20), (h - gap * (rows + 1)) / (float) rows);
        for (int r = 0; r < rows; r++) {
            int n = TOKENS[r].length;
            float avail = w - gap * (n + 1);
            float x = gap;
            xs[r][0] = x;
            for (int i = 0; i < n; i++) {
                float kw = avail * weights[r][i];
                x += kw + gap;
                xs[r][i + 1] = x;
            }
        }
        float sp = keyH * 0.34f / getResources().getDisplayMetrics().scaledDensity;
        caps.setTextSp(Math.max(9f, Math.min(13f, sp)));
    }

    private float rowY(int r) {
        return gap + r * (keyH + gap);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        // 키보드 판(deck)
        rf.set(0, 0, getWidth(), getHeight());
        pPlate.setColor(PLATE);
        c.drawRoundRect(rf, Dos.dp(getContext(), 6), Dos.dp(getContext(), 6), pPlate);
        pPlate.setColor(PLATE_EDGE);
        c.drawRect(0, 0, getWidth(), Dos.dp(getContext(), 1), pPlate);

        for (int r = 0; r < TOKENS.length; r++) {
            for (int i = 0; i < TOKENS[r].length; i++) {
                String t = TOKENS[r][i];
                boolean down = pressedRow == r && pressedCol == i;
                boolean amber = "HANGEUL".equals(t) && korean;
                float x = xs[r][i];
                float kw = xs[r][i + 1] - x - gap;
                if (kw <= 0) continue;
                caps.draw(c, x, rowY(r), kw, keyH, labelFor(t), down, amber);
            }
        }
    }

    private int hitRow(float y) {
        for (int r = 0; r < TOKENS.length; r++) {
            float y0 = rowY(r);
            if (y >= y0 && y <= y0 + keyH) return r;
        }
        return -1;
    }

    private int hitCol(int r, float x) {
        int n = TOKENS[r].length;
        for (int i = 0; i < n; i++) {
            if (x >= xs[r][i] && x <= xs[r][i + 1]) return i;
        }
        // 마지막 키의 오른쪽 여백
        if (x > xs[r][n]) return n - 1;
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int r = hitRow(ev.getY());
                int col = r < 0 ? -1 : hitCol(r, ev.getX());
                if (r >= 0 && col >= 0) {
                    pressedRow = r;
                    pressedCol = col;
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int r = hitRow(ev.getY());
                int col = r < 0 ? -1 : hitCol(r, ev.getX());
                if (r != pressedRow || col != pressedCol) {
                    pressedRow = r;
                    pressedCol = col;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int r = hitRow(ev.getY());
                int col = r < 0 ? -1 : hitCol(r, ev.getX());
                if (r >= 0 && r == pressedRow && col == pressedCol && listener != null) {
                    listener.onFullKey(TOKENS[r][col]);
                }
                pressedRow = -1;
                pressedCol = -1;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressedRow = -1;
                pressedCol = -1;
                invalidate();
                return true;
            }
            default:
                return super.onTouchEvent(ev);
        }
    }
}
