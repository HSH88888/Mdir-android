package com.hsh.mdir;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 정통 MDIR III 도스 색/글꼴/모양 도우미. */
final class Dos {
    // ── 색 (MDIR III 코발트 블루 팔레트)
    static final int BG = 0xFF0000AA;
    static final int CYAN = 0xFF00FFFF;
    static final int YELLOW = 0xFFFFFF55;
    static final int WHITE = 0xFFFFFFFF;
    static final int BLACK = 0xFF000000;
    static final int CURSOR_BG = 0xFF00AAAA;
    static final int DIM = 0xFF006A6A;
    static final int PALE = 0xFF55FFFF;

    private static final ThreadLocal<SimpleDateFormat> DATE_FMT =
            new ThreadLocal<SimpleDateFormat>() {
                @Override
                protected SimpleDateFormat initialValue() {
                    return new SimpleDateFormat("yy-MM-dd HH:mm", Locale.KOREA);
                }
            };

    private Dos() {
    }

    static Typeface mono() {
        return Typeface.MONOSPACE;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static float sp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                c.getResources().getDisplayMetrics());
    }

    static GradientDrawable solid(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        return d;
    }

    /** 1dp 직선 테두리 상자. */
    static GradientDrawable box(Context c, int stroke, int fill, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        d.setCornerRadius(0f);
        return d;
    }

    static TextView label(Context c, String text, int color, float sizeSp) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(color);
        t.setTypeface(mono());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** 도스 기능키 모양 버튼. */
    static TextView key(Context c, String text, final Runnable action) {
        TextView t = label(c, text, YELLOW, 13.5f);
        t.setBackground(box(c, YELLOW, BG, 1f));
        int px = dp(c, 10);
        int py = dp(c, 7);
        t.setPadding(px, py, px, py);
        t.setMinimumHeight(dp(c, 38));
        t.setMinimumWidth(dp(c, 42));
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action != null) action.run();
            }
        });
        return t;
    }

    static String size(long bytes) {
        if (bytes < 1024) return bytes + "B";
        double v = bytes / 1024.0;
        if (v < 1024) return String.format(Locale.US, "%.0fK", v);
        v /= 1024.0;
        if (v < 1024) return String.format(Locale.US, "%.1fM", v);
        v /= 1024.0;
        if (v < 1024) return String.format(Locale.US, "%.1fG", v);
        return String.format(Locale.US, "%.1fT", v / 1024.0);
    }

    static String date(long secs) {
        if (secs <= 0) return "";
        try {
            return DATE_FMT.get().format(new Date(secs * 1000L));
        } catch (RuntimeException e) {
            return "";
        }
    }

    static String freeSpace(String path) {
        try {
            android.os.StatFs st = new android.os.StatFs(path);
            return size(st.getAvailableBytes());
        } catch (RuntimeException e) {
            return "?";
        }
    }

    static Drawable transparent() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x00000000);
        return d;
    }
}
