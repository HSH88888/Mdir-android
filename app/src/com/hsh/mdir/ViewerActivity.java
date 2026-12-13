package com.hsh.mdir;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;

/** F3 보기 — UTF-8 줄 보기(줄 번호 포함)와 이미지. 이진 파일은 도스식 헥사 덤프. */
public class ViewerActivity extends Activity {

    private String path;
    private ScrollView scroller;
    private LinearLayout body;
    private TextView header;
    private int lineCount;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(Dos.BG);
        w.setNavigationBarColor(Dos.BG);

        path = getIntent() == null ? null : getIntent().getStringExtra("path");
        if (path == null) {
            finish();
            return;
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Dos.BG);
        int pad = Dos.dp(this, 4);
        col.setPadding(pad, pad, pad, pad);

        header = Dos.label(this, path, Dos.CYAN, 11f);
        header.setSingleLine(true);
        header.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout hb = new LinearLayout(this);
        hb.setOrientation(LinearLayout.HORIZONTAL);
        hb.setBackground(Dos.box(this, Dos.CYAN, Dos.BG, 1f));
        hb.setPadding(Dos.dp(this, 5), Dos.dp(this, 3), Dos.dp(this, 5), Dos.dp(this, 3));
        hb.addView(header, new LinearLayout.LayoutParams(-1, -2));
        col.addView(hb, new LinearLayout.LayoutParams(-1, -2));

        scroller = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(body);
        col.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout keys = new LinearLayout(this);
        keys.setOrientation(LinearLayout.HORIZONTAL);
        keys.setPadding(0, Dos.dp(this, 3), 0, 0);
        keys.addView(Dos.key(this, "\u25B2 위", new Runnable() {
            public void run() {
                scroller.scrollBy(0, -scroller.getHeight() * 2 / 3);
            }
        }), keyLp());
        keys.addView(Dos.key(this, "\u25BC 아래", new Runnable() {
            public void run() {
                scroller.scrollBy(0, scroller.getHeight() * 2 / 3);
            }
        }), keyLp());
        keys.addView(Dos.key(this, "맨 위", new Runnable() {
            public void run() {
                scroller.scrollTo(0, 0);
            }
        }), keyLp());
        keys.addView(Dos.key(this, "맨 끝", new Runnable() {
            public void run() {
                scroller.fullScroll(View.FOCUS_DOWN);
            }
        }), keyLp());
        keys.addView(Dos.key(this, "닫기 (F3)", new Runnable() {
            public void run() {
                finish();
            }
        }), keyLp());
        col.addView(keys, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Dos.BG);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        show();
    }

    private LinearLayout.LayoutParams keyLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = Dos.dp(this, 4);
        return p;
    }

    private static boolean isImage(String p) {
        String e = "";
        int dot = p.lastIndexOf('.');
        if (dot >= 0) e = p.substring(dot + 1).toLowerCase();
        switch (e) {
            case "jpg":
            case "jpeg":
            case "png":
            case "gif":
            case "bmp":
            case "webp":
            case "heic":
            case "heif":
            case "avif":
                return true;
            default:
                return false;
        }
    }

    private void show() {
        File f = new File(path);
        long size = f.length();
        if (isImage(path)) {
            showImage(f, size);
            return;
        }
        String json = MdirCore.readText(path, 262144);
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                error("보기 실패: " + o.optString("err"));
                return;
            }
            boolean binary = o.optBoolean("binary", false);
            boolean truncated = o.optBoolean("truncated", false);
            boolean lossy = o.optBoolean("lossy", false);
            String data = o.optString("data", "");
            header.setText(path + "   " + Dos.size(size));
            if (binary) {
                body.addView(hexDump(f));
                return;
            }
            if (lossy) {
                body.addView(Dos.label(this, "! UTF-8 이 아닌 글자가 있어 \uFFFD 로 표시했습니다", Dos.YELLOW, 11f));
            }
            if (truncated) {
                body.addView(Dos.label(this, "! 앞부분 256KB 만 표시합니다", Dos.YELLOW, 11f));
            }
            body.addView(lineView(data));
        } catch (Exception e) {
            error("보기 실패: " + e.getMessage());
        }
    }

    private View lineView(String text) {
        TextView tv = new TextView(this);
        tv.setTypeface(Dos.mono());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTextColor(Dos.WHITE);
        tv.setIncludeFontPadding(false);
        tv.setTextIsSelectable(true);

        String[] lines = text.split("\n", -1);
        lineCount = lines.length;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int max = Math.min(lines.length, 20000);
        for (int i = 0; i < max; i++) {
            int numStart = sb.length();
            String num = String.format("%5d ", i + 1);
            sb.append(num);
            sb.setSpan(new ForegroundColorSpan(Dos.PALE), numStart, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append(lines[i].replace("\t", "    "));
            if (i < max - 1) sb.append('\n');
        }
        if (max < lines.length) {
            sb.append("\n... ").append(String.valueOf(lines.length - max)).append("줄 더 있음");
        }
        tv.setText(sb);
        return tv;
    }

    private void showImage(File f, long size) {
        header.setText(path + "   " + Dos.size(size) + "   이미지");
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= screenW && sample < 8) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap bmp = ExifFix.upright(BitmapFactory.decodeFile(path, o2), path);   // v1.0.24 정방향
            if (bmp == null) {
                body.addView(Dos.label(this, "이미지를 열지 못했습니다 (형식 미지원일 수 있음)", Dos.YELLOW, 12f));
                return;
            }
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            body.addView(iv, new LinearLayout.LayoutParams(-1, -2));
            // 돌린 뒤 크기를 적는다 — 90° 사진은 가로·세로가 바뀐다.
            body.addView(Dos.label(this, bmp.getWidth() + " x " + bmp.getHeight() + " px", Dos.PALE, 10.5f));
        } catch (RuntimeException e) {
            body.addView(Dos.label(this, "이미지를 열지 못했습니다: " + e.getMessage(), Dos.YELLOW, 12f));
        }
    }

    /** 이진 파일은 도스 시절처럼 16바이트 헥사 덤프로 보여 준다(앞 2KB). */
    private View hexDump(File f) {
        StringBuilder sb = new StringBuilder();
        byte[] buf = new byte[2048];
        int got = 0;
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                got = in.read(buf);
            } finally {
                in.close();
            }
        } catch (Exception e) {
            sb.append("읽지 못했습니다: ").append(e.getMessage());
        }
        if (got < 0) got = 0;
        for (int i = 0; i < got; i += 16) {
            sb.append(String.format("%08X  ", i));
            StringBuilder ascii = new StringBuilder();
            for (int j = 0; j < 16; j++) {
                if (i + j < got) {
                    int v = buf[i + j] & 0xFF;
                    sb.append(String.format("%02X ", v));
                    ascii.append(v >= 32 && v < 127 ? (char) v : '.');
                } else {
                    sb.append("   ");
                }
                if (j == 7) sb.append(' ');
            }
            sb.append(" |").append(ascii).append("|\n");
        }
        if (got == 0) sb.append("(비어 있는 파일)");
        else sb.append("\n앞 2KB 만 표시합니다.");
        TextView tv = new TextView(this);
        tv.setTypeface(Dos.mono());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTextColor(Dos.PALE);
        tv.setText(sb.toString());
        tv.setTextIsSelectable(true);
        return tv;
    }

    private void error(String msg) {
        LinearLayout ll = new LinearLayout(this);
        ll.setGravity(Gravity.CENTER);
        TextView t = Dos.label(this, msg, Dos.YELLOW, 12f);
        ll.addView(t);
        body.addView(ll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    static {
        // 글꼴 미리 로드(모노스페이스 보장)
        Typeface.MONOSPACE.hashCode();
    }
}
