package com.hsh.mdir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * 베이지 기계식 키캡 하나를 그리는 도우미 (도킹 키보드·풀 키보드 공용).
 * 위에서 빛을 받은 입체 키캡: 아래 옆면 + 그라데이션 윗면 + 윗면 하이라이트.
 */
final class Caps {
    private static final int SIDE_AMBER = 0xFFB8871F;

    final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint side = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Context ctx;

    private Shader shader;
    private int shaderH = -1;

    Caps(Context c, float textSp) {
        ctx = c;
        text.setTypeface(Dos.mono());
        text.setTextSize(Dos.sp(c, textSp));
        text.setTextAlign(Paint.Align.CENTER);
        fill.setStyle(Paint.Style.FILL);
        side.setStyle(Paint.Style.FILL);
    }

    void setTextSp(float sp) {
        text.setTextSize(Dos.sp(ctx, sp));
        shader = null;
        shaderH = -1;
    }

    float measure(String s) {
        return text.measureText(s);
    }

    Paint.FontMetrics metrics() {
        return text.getFontMetrics();
    }

    private int dp(float v) {
        return Dos.dp(ctx, v);
    }

    /**
     * 키캡 하나. (x, y)는 키의 왼쪽 위, w·h는 키가 차지하는 칸(옆면까지 포함).
     */
    void draw(Canvas c, float x, float y, float w, float h, String label,
              boolean down, boolean amber) {
        float r = dp(4);
        float lift = dp(3);
        float capH = h - lift;
        float yy = y + (down ? dp(1) : 0);
        float liftNow = down ? dp(1) : lift;

        // 아래 옆면
        side.setColor(amber ? SIDE_AMBER : Dos.CAP_SIDE);
        rf.set(x, yy + liftNow, x + w, yy + capH + liftNow);
        c.drawRoundRect(rf, r, r, side);

        // 윗면 (그라데이션은 키 높이 기준 지역 좌표라, 캔버스를 옮겨 그린다)
        if (amber) {
            fill.setShader(null);
            fill.setColor(Dos.CAP_AMBER);
            rf.set(x, yy, x + w, yy + capH);
            c.drawRoundRect(rf, r, r, fill);
        } else if (down) {
            fill.setShader(null);
            fill.setColor(Dos.CAP_PRESS);
            rf.set(x, yy, x + w, yy + capH);
            c.drawRoundRect(rf, r, r, fill);
        } else {
            if (shader == null || shaderH != (int) capH) {
                shaderH = (int) capH;
                shader = new LinearGradient(0, 0, 0, capH,
                        Dos.CAP_TOP, Dos.CAP_LOW, Shader.TileMode.CLAMP);
            }
            c.save();
            c.translate(0, yy);
            fill.setShader(shader);
            rf.set(x, 0, x + w, capH);
            c.drawRoundRect(rf, r, r, fill);
            fill.setShader(null);
            c.restore();
        }

        // 윗면 하이라이트
        side.setColor(0x59FFFFFF);
        rf.set(x + dp(2), yy + dp(1), x + w - dp(2), yy + dp(1.8f));
        c.drawRoundRect(rf, dp(1), dp(1), side);

        Paint.FontMetrics fm = text.getFontMetrics();
        float baseline = yy + (capH - (fm.descent - fm.ascent)) / 2f - fm.ascent;
        text.setColor(Dos.CAP_TEXT);
        c.drawText(label, x + w / 2f, baseline, text);
    }

    /** 키캡 아래 옆면이 차지하는 높이. */
    int lift() {
        return dp(3);
    }
}
