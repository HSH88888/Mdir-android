package com.hsh.mdir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.io.File;
import java.util.Locale;

/**
 * [파일 정보] 창 — 좁은 화면에서는 패널 아래·키보드 위에 붙는 한 줄 상자(v1.0.4),
 * 폭이 충분한 화면(펼친 폴드·가로)에서는 목록 오른쪽 세로 패널(v1.0.6)로 그린다.
 *
 *   한 줄 상자(가로)                       오른쪽 세로 패널(vertical)
 *   ┌──────────────────────────────────┐  ┌────────────┐
 *   │  ┌──────┐  이름                     │  │  ┌──────┐  │
 *   │  │ 아이콘│  전체 경로                 │  │  │ 아이콘│  │
 *   │  │/썸네일│  종류 · 크기 (바이트)       │  │  └──────┘  │
 *   │  └──────┘  수정 시각 · 권한          │  │  이름       │
 *   └──────────────────────────────────┘  │  경로       │
 *                                          │  종류·크기  │
 *                                          │  수정·권한  │
 *                                          └────────────┘
 *
 * 아이콘은 폴더·APK·ZIP·PDF·문서·음악·영상·그림을 도스 느낌의 선으로 직접 그린다.
 * v1.0.12 — 사진·동영상뿐 아니라 APK 실제 아이콘·PDF 첫 장·음악 앨범 아트도
 * {@link ThumbCache} 가 뒤에서 읽어 아이콘 칸에 그린다(다 읽으면 invalidate 로 다시 그린다).
 *
 * v1.0.7 — 그림 파일의 썸네일(아이콘)을 탭하면 {@link ImagePopup} 이 그 사진을 크게 띄운다.
 * 썸네일 오른쪽 아래에 확대 표시(⤢)를 그려 눌러도 된다는 것을 알 수 있게 했다.
 */
class FileInfoView extends View {

    /** 썸네일 탭 — 이 파일을 크게 보여 달라. */
    interface OnImageTap {
        void onImageTap(String path, String name);
    }

    /** 썸네일을 만들 파일 크기 한계 — 이보다 크면 아이콘만 그린다. */
    private static final long THUMB_MAX_BYTES = 32L * 1024 * 1024;
    /** APK·PDF 는 아이콘·첫 장만 읽으면 되므로 조금 더 큰 파일도 받는다. */
    private static final long ARCHIVE_MAX_BYTES = 80L * 1024 * 1024;

    private static final int KIND_FOLDER = 0;
    private static final int KIND_APK = 1;
    private static final int KIND_ZIP = 2;
    private static final int KIND_PDF = 3;
    private static final int KIND_DOC = 4;
    private static final int KIND_TEXT = 5;
    private static final int KIND_IMAGE = 6;
    private static final int KIND_AUDIO = 7;
    private static final int KIND_VIDEO = 8;
    private static final int KIND_OTHER = 9;

    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String name = "";
    private String path = "";
    private String kindName = "";
    private String sizeText = "";
    private String permText = "";
    private long mtime;
    private int kind = KIND_OTHER;
    private Bitmap thumb;
    /** 지금 아이콘 칸에 그릴 미리보기의 그림 종류 ({@link MediaScan#T_NONE} 이면 도스 아이콘). */
    private int thumbKind = MediaScan.T_NONE;
    /** 그 미리보기의 파일 경로 — 늦게 읽힌 그림이 다른 항목에 붙지 않게 대조한다. */
    private String thumbPath;
    /** 두 패널·[파일 정보]가 함께 쓰는 작은 그림 캐시 (v1.0.12). */
    private final ThumbCache thumbs;
    /** 뒤에서 다 읽었을 때 — 지금 보고 있는 파일의 그림이면 다시 그린다. */
    private final ThumbCache.Ready thumbReady = new ThumbCache.Ready() {
        @Override
        public void onThumb(String path, Bitmap bmp) {
            if (path != null && path.equals(thumbPath)) {
                thumb = bmp;
                invalidate();
            }
        }
    };
    /** 세로 패널로 그리는가 — 펼친 폴드·가로 화면의 오른쪽 [파일 정보] (v1.0.6). */
    private boolean vertical;
    /** 지금 목록 글자 크기 (sp) — 이 창의 글자도 같은 배율로 키우고 줄인다 (v1.0.17). */
    private float textSp = InfoText.BASE_SP;
    /** 썸네일을 탭했을 때 알려 줄 곳 (v1.0.7). */
    private OnImageTap imageTap;
    /** 지금 그려진 아이콘(썸네일) 상자 — 탭 판정에 쓴다. */
    private final RectF iconBox = new RectF();

    FileInfoView(Context c) {
        super(c);
        thumbs = ThumbCache.shared(c);
        pText.setTypeface(Dos.mono());
        pText.setTextSize(Dos.sp(c, InfoText.NAME_SP));
        pLine.setStyle(Paint.Style.STROKE);
        pLine.setStrokeWidth(Math.max(1f, Dos.dp(c, 1f)));
        pFill.setStyle(Paint.Style.FILL);
        setBackgroundColor(Dos.BG);
        setClickable(true);
    }

    /** 썸네일 탭을 받을 곳을 정한다 — MainActivity 가 사진 크게 보기 팝업을 연다. */
    void setOnImageTap(OnImageTap l) {
        imageTap = l;
    }

    /** 지금 커서 항목이 그림 파일인가 (탭하면 크게 보기가 되는가). */
    boolean canZoom() {
        return kind == KIND_IMAGE;
    }

    /** 세로 패널 모드 — 아이콘을 위에, 이름·경로·종류·크기·수정·권한을 아래로 쌓는다. */
    void setVertical(boolean v) {
        vertical = v;
        invalidate();
    }

    /**
     * 목록 글자 크기(sp)를 알려 준다 (v1.0.17) — 이름·경로·종류·크기·수정·권한·힌트 글자가
     * {@link InfoText#scale} 배율로 함께 커지고 작아진다. [가-]/[가+]·핀치 때 부른다.
     */
    void setTextSp(float sp) {
        float v = Math.max(1f, sp);
        if (Math.abs(v - textSp) < 0.01f) return;
        textSp = v;
        invalidate();
    }

    /** 지금 이 창이 따르는 목록 글자 크기 (sp). */
    float textSp() {
        return textSp;
    }

    /** 커서가 가리키는 항목을 창에 채운다. r 이 null 이면 빈 상자를 그린다. */
    void setFile(Panel.Row r, String panelPath) {
        if (r == null) {
            name = "(항목 없음)";
            path = panelPath == null ? "" : panelPath;
            kindName = "";
            sizeText = "";
            permText = "";
            mtime = 0;
            kind = KIND_OTHER;
            thumb = null;
            thumbPath = null;
            thumbKind = MediaScan.T_NONE;
            invalidate();
            return;
        }
        name = r.display();
        path = r.fullPath != null ? r.fullPath : Panel.join(panelPath, r.name);
        mtime = r.mtime;
        thumb = null;
        thumbPath = null;
        thumbKind = MediaScan.T_NONE;
        if (r.parent) {
            kind = KIND_FOLDER;
            kindName = "상위 폴더";
            sizeText = "<UP>";
            permText = "";
        } else if (r.isDir) {
            kind = KIND_FOLDER;
            kindName = "폴더 (DIR)";
            sizeText = "<DIR>";
            permText = perms(path, true);
        } else {
            kind = kindOf(r.ext);
            kindName = kindLabel(kind, r.ext);
            sizeText = Dos.size(r.size) + " (" + String.format(Locale.KOREA, "%,d", r.size) + " 바이트)";
            permText = perms(path, false);
            // v1.0.12 — 사진·동영상·APK 실제 아이콘·PDF 첫 장·음악 앨범 아트를 같은 칸에 보여 준다.
            int tk = MediaScan.thumbKind(path);
            long limit = (tk == MediaScan.T_APK || tk == MediaScan.T_PDF)
                    ? ARCHIVE_MAX_BYTES : THUMB_MAX_BYTES;
            if (tk != MediaScan.T_NONE && r.size > 0 && r.size <= limit) {
                thumbKind = tk;
                thumbPath = path;
                thumb = thumbs.get(path);
                if (thumb == null) thumbs.request(path, tk, thumbReady);
            }
        }
        invalidate();
    }

    // ────────────────────────────────────── 종류

    private static int kindOf(String ext) {
        String e = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (e.equals("apk") || e.equals("aab") || e.equals("xapk")) return KIND_APK;
        if (e.equals("zip") || e.equals("tar") || e.equals("gz") || e.equals("7z") || e.equals("rar")) {
            return KIND_ZIP;
        }
        if (e.equals("pdf")) return KIND_PDF;
        if (e.equals("hwp") || e.equals("hwpx") || e.equals("doc") || e.equals("docx")
                || e.equals("xls") || e.equals("xlsx") || e.equals("ppt") || e.equals("pptx")
                || e.equals("odt")) {
            return KIND_DOC;
        }
        if (e.equals("txt") || e.equals("md") || e.equals("log") || e.equals("csv")
                || e.equals("json") || e.equals("xml") || e.equals("ini") || e.equals("sh")) {
            return KIND_TEXT;
        }
        if (e.equals("jpg") || e.equals("jpeg") || e.equals("png") || e.equals("gif")
                || e.equals("webp") || e.equals("bmp") || e.equals("heic") || e.equals("heif")) {
            return KIND_IMAGE;
        }
        if (e.equals("mp3") || e.equals("flac") || e.equals("m4a") || e.equals("wav")
                || e.equals("ogg") || e.equals("opus") || e.equals("aac")) {
            return KIND_AUDIO;
        }
        if (e.equals("mp4") || e.equals("mkv") || e.equals("avi") || e.equals("mov")
                || e.equals("webm") || e.equals("3gp") || e.equals("m4v")) {
            return KIND_VIDEO;
        }
        return KIND_OTHER;
    }

    private static String kindLabel(int kind, String ext) {
        String e = ext == null ? "" : ext.toUpperCase(Locale.ROOT);
        switch (kind) {
            case KIND_APK:
                return "안드로이드 앱 (APK)";
            case KIND_ZIP:
                return "압축 파일 (" + (e.isEmpty() ? "ZIP" : e) + ")";
            case KIND_PDF:
                return "PDF 문서";
            case KIND_DOC:
                return "문서 (" + (e.isEmpty() ? "DOC" : e) + ")";
            case KIND_TEXT:
                return "텍스트 (" + (e.isEmpty() ? "TXT" : e) + ")";
            case KIND_IMAGE:
                return "그림 (" + (e.isEmpty() ? "IMG" : e) + ")";
            case KIND_AUDIO:
                return "음악 (" + (e.isEmpty() ? "AUDIO" : e) + ")";
            case KIND_VIDEO:
                return "영상 (" + (e.isEmpty() ? "VIDEO" : e) + ")";
            default:
                return e.isEmpty() ? "파일" : "파일 (" + e + ")";
        }
    }

    /** 읽기/쓰기 권한 표시 — 폴더는 d 를 앞에 붙인다. */
    private static String perms(String path, boolean dir) {
        File f = new File(path);
        StringBuilder b = new StringBuilder();
        b.append(dir ? 'd' : '-');
        try {
            b.append(f.canRead() ? 'r' : '-');
            b.append(f.canWrite() ? 'w' : '-');
            b.append(f.canExecute() ? 'x' : '-');
        } catch (RuntimeException e) {
            b.append("---");
        }
        return b.toString();
    }

    // ────────────────────────────────────── 그리기

    @Override
    protected void onDraw(Canvas c) {
        if (vertical) {
            drawVertical(c);
        } else {
            drawHorizontal(c);
        }
    }

    /** 한 줄 상자 — 왼쪽 아이콘, 오른쪽에 이름·경로·종류·크기·수정·권한 네 줄. */
    private void drawHorizontal(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        int pad = Dos.dp(getContext(), 4);
        if (w <= pad * 2 || h <= pad * 2) return;

        // 테두리
        pLine.setColor(Dos.CYAN);
        float half = pLine.getStrokeWidth() / 2f;
        c.drawRect(half, half, w - half, h - half, pLine);

        // 아이콘 칸 — 정사각형
        int box = Math.min(h - pad * 2, Dos.dp(getContext(), 76));
        int ix = pad + Dos.dp(getContext(), 2);
        int iy = (h - box) / 2;
        iconBox.set(ix, iy, ix + box, iy + box);
        drawIcon(c, ix, iy, box);
        if (kind == KIND_IMAGE) zoomMark(c);

        // 글자 — 이름 / 경로 / 종류·크기 / 수정·권한
        float x = ix + box + Dos.dp(getContext(), 8);
        float maxW = w - x - pad - Dos.dp(getContext(), 2);
        float lineH = (h - pad * 2) / 4f;
        // 기준선은 이름(이 창에서 가장 큰 글자)의 글꼴 높이로 잡는다 (v1.0.17).
        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.NAME_SP, textSp)));
        float baseline = iy + (lineH - (pText.descent() + pText.ascent())) / 2f;

        pText.setColor(Dos.YELLOW);
        pText.setTextAlign(Paint.Align.LEFT);
        c.drawText(fit(name, maxW), x, baseline, pText);

        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.PATH_SP, textSp)));
        pText.setColor(Dos.PALE);
        c.drawText(fit(path, maxW), x, baseline + lineH, pText);

        pText.setColor(Dos.WHITE);
        String kindLine = kindName.isEmpty() ? "" : kindName;
        if (!sizeText.isEmpty()) kindLine = kindLine + "  ·  " + sizeText;
        c.drawText(fit(kindLine, maxW), x, baseline + lineH * 2, pText);

        StringBuilder meta = new StringBuilder();
        if (mtime > 0) meta.append("수정 ").append(Dos.date(mtime));
        if (!permText.isEmpty()) {
            if (meta.length() > 0) meta.append("   ");
            meta.append("권한 ").append(permText);
        }
        // 수정·권한 줄은 종류 줄과 같은 글자 크기(10sp 기준)를 쓴다 — 위에서 세팅한 크기가 이어진다.
        pText.setColor(Dos.PALE);
        c.drawText(fit(meta.toString(), maxW), x, baseline + lineH * 3, pText);
    }

    /**
     * 오른쪽 세로 패널 (v1.0.6) — 아이콘을 위에 두고 이름·경로·종류·크기·수정·권한을 아래로 쌓는다.
     * 폭이 좁으므로 긴 이름·경로는 여러 줄로 접고, 자리가 모자라면 그 자리에서 멈춘다.
     */
    private void drawVertical(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        int pad = Dos.dp(getContext(), 4);
        if (w <= pad * 2 || h <= pad * 2) return;

        // 테두리
        pLine.setColor(Dos.CYAN);
        float half = pLine.getStrokeWidth() / 2f;
        c.drawRect(half, half, w - half, h - half, pLine);

        float x = pad + Dos.dp(getContext(), 2);
        float maxW = w - x - pad - Dos.dp(getContext(), 2);
        if (maxW < Dos.dp(getContext(), 20)) return;

        // 아이콘 칸 — 위쪽 정사각형. v1.0.15 — 패널이 화면 맨 위부터 맨 아래까지 세로 100% 를
        //  쓰게 되어 자리가 넉넉하므로, 폭을 다 쓰고 세로도 남는 공간의 45% 까지 키운다
        //  (작은 패널에서는 예전처럼 56dp). 사진·영상 썸네일이 그만큼 크게 보인다.
        float availH = h - pad * 2f - Dos.dp(getContext(), 2);
        int box = Math.min(Math.round(maxW),
                Math.max(Dos.dp(getContext(), 56), Math.round(availH * 0.45f)));
        iconBox.set(x, pad + Dos.dp(getContext(), 2), x + box, pad + Dos.dp(getContext(), 2) + box);
        drawIcon(c, Math.round(x), pad + Dos.dp(getContext(), 2), box);
        if (kind == KIND_IMAGE) zoomMark(c);

        float y = pad + Dos.dp(getContext(), 2) + box + Dos.dp(getContext(), 6);
        float bottom = h - pad - Dos.dp(getContext(), 2);
        pText.setTextAlign(Paint.Align.LEFT);

        // 그림 파일이면 썸네일을 누르면 커진다는 것을 바로 아래에 적어 둔다 (v1.0.7)
        if (kind == KIND_IMAGE) {
            pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.HINT_SP, textSp)));
            pText.setColor(Dos.YELLOW);
            y = drawLines(c, java.util.Collections.singletonList("탭 = 사진 크게 보기"),
                    x, y, maxW, bottom);
            y += Dos.dp(getContext(), 3);
        }

        // 이름 (노랑, 최대 3줄)
        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.NAME_SP, textSp)));
        pText.setColor(Dos.YELLOW);
        y = drawLines(c, wrap(name, maxW, 3), x, y, maxW, bottom);
        y += Dos.dp(getContext(), 3);

        // 경로 (연한 시안, 최대 4줄)
        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.PATH_V_SP, textSp)));
        pText.setColor(Dos.PALE);
        y = drawLines(c, wrap(path, maxW, 4), x, y, maxW, bottom);
        y += Dos.dp(getContext(), 5);

        // 종류 (흰색) — 폭이 좁아 종류와 크기를 각각 한 덩이로 접는다
        pText.setTextSize(Dos.sp(getContext(), InfoText.sp(InfoText.META_SP, textSp)));
        pText.setColor(Dos.WHITE);
        y = drawLines(c, wrap(kindName, maxW, 3), x, y, maxW, bottom);
        y = drawLines(c, wrap(sizeText, maxW, 3), x, y, maxW, bottom);
        y += Dos.dp(getContext(), 5);

        // 수정 시각 · 권한 (연한 시안)
        pText.setColor(Dos.PALE);
        if (mtime > 0) {
            y = drawLines(c, wrap("수정 " + Dos.date(mtime), maxW, 2), x, y, maxW, bottom);
        }
        if (!permText.isEmpty()) {
            drawLines(c, wrap("권한 " + permText, maxW, 2), x, y, maxW, bottom);
        }
    }

    /** 줄 목록을 y 부터 한 줄씩 그리고 다음 y 를 돌려준다. 바닥을 넘으면 그만 그린다. */
    private float drawLines(Canvas c, java.util.List<String> lines, float x, float y,
                           float maxW, float bottom) {
        float lh = (pText.descent() - pText.ascent()) + Dos.dp(getContext(), 2);
        for (String ln : lines) {
            if (y + lh > bottom) break;
            c.drawText(ln, x, y - pText.ascent(), pText);
            y += lh;
        }
        return y;
    }

    /** 글자를 폭에 맞춰 접는다(한글은 글자 단위) — maxLines 를 넘으면 끝을 …로 줄인다. */
    private java.util.List<String> wrap(String s, float maxW, int maxLines) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (s == null || s.isEmpty() || maxW <= 0) return out;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (cur.length() > 0 && pText.measureText(cur.toString() + ch) > maxW) {
                out.add(cur.toString());
                cur.setLength(0);
                if (out.size() > maxLines) break;
            }
            cur.append(ch);
        }
        if (cur.length() > 0 && out.size() <= maxLines) out.add(cur.toString());
        if (out.size() > maxLines) {
            java.util.ArrayList<String> cut = new java.util.ArrayList<>(out.subList(0, maxLines));
            cut.set(maxLines - 1, fit(cut.get(maxLines - 1) + "\u2026", maxW));
            return cut;
        }
        return out;
    }

    private String fit(String s, float maxW) {
        if (s == null) return "";
        if (pText.measureText(s) <= maxW) return s;
        int n = s.length();
        while (n > 1) {
            String t = s.substring(0, n) + "\u2026";
            if (pText.measureText(t) <= maxW) return t;
            n--;
        }
        return "\u2026";
    }

    /** 아이콘 그리기 — 도스 선 느낌으로 종류별 모양. */
    private void drawIcon(Canvas c, int x, int y, int box) {
        float s = box / 16f;                 // 16칸 격자
        if (thumb != null && !thumb.isRecycled()) {
            // 실제 썸네일 — 상자 안에 비율 유지
            float bw = thumb.getWidth();
            float bh = thumb.getHeight();
            float k = Math.min((box - 2 * s) / bw, (box - 2 * s) / bh);
            float dw = bw * k;
            float dh = bh * k;
            float dx = x + (box - dw) / 2f;
            float dy = y + (box - dh) / 2f;
            pLine.setColor(Dos.CYAN);
            c.drawRect(x + s * 0.2f, y + s * 0.2f, x + box - s * 0.2f, y + box - s * 0.2f, pLine);
            c.drawBitmap(thumb, null, new RectF(dx, dy, dx + dw, dy + dh), null);
            return;
        }

        pLine.setColor(Dos.YELLOW);
        pFill.setColor(Dos.BG);
        float l = x + s * 1.0f, t = y + s * 0.6f, r = x + box - s * 0.8f, b = y + box - s * 0.6f;

        switch (kind) {
            case KIND_FOLDER: {
                // 폴더 — 위쪽 탭이 있는 사각형
                c.drawRect(l, t + s * 2.2f, r, b, pFill);
                c.drawRect(l, t + s * 2.2f, r, b, pLine);
                c.drawRect(l + s * 0.6f, t + s * 0.9f, l + s * 5.6f, t + s * 2.4f, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawLine(l, t + s * 4.6f, r, t + s * 4.6f, pLine);
                break;
            }
            case KIND_APK: {
                // 앱 — 상자 + 안테나
                c.drawRect(l + s, t + s * 2f, r - s, b, pFill);
                c.drawRect(l + s, t + s * 2f, r - s, b, pLine);
                c.drawCircle(x + box / 2f, t + s * 1.2f, s * 1.1f, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawLine(x + box / 2f - s * 2.2f, t + s * 5.4f, x + box / 2f + s * 2.2f, t + s * 5.4f, pLine);
                c.drawLine(x + box / 2f - s * 2.2f, t + s * 7.4f, x + box / 2f + s * 2.2f, t + s * 7.4f, pLine);
                label(c, "APK", x, y, box, s);
                break;
            }
            case KIND_ZIP: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                // 지퍼
                for (int i = 0; i < 5; i++) {
                    float yy = t + s * 2.2f + i * s * 1.5f;
                    c.drawRect(x + box / 2f - s * 0.9f, yy, x + box / 2f + s * 0.9f, yy + s * 0.8f, pLine);
                }
                label(c, "ZIP", x, y, box, s);
                break;
            }
            case KIND_PDF:
            case KIND_DOC:
            case KIND_TEXT:
            case KIND_OTHER: {
                // 종이 — 오른쪽 위 모서리를 접은 문서
                float fold = s * 3f;
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(l + s, t + s);
                p.lineTo(r - s - fold, t + s);
                p.lineTo(r - s, t + s + fold);
                p.lineTo(r - s, b);
                p.lineTo(l + s, b);
                p.close();
                c.drawPath(p, pFill);
                c.drawPath(p, pLine);
                c.drawLine(r - s - fold, t + s, r - s - fold, t + s + fold, pLine);
                c.drawLine(r - s - fold, t + s + fold, r - s, t + s + fold, pLine);
                if (kind == KIND_TEXT || kind == KIND_OTHER) {
                    pLine.setColor(Dos.CYAN);
                    for (int i = 0; i < 4; i++) {
                        float yy = t + s * 5.4f + i * s * 1.9f;
                        c.drawLine(l + s * 2.2f, yy, r - s * 2.4f, yy, pLine);
                    }
                } else {
                    label(c, kind == KIND_PDF ? "PDF" : (kind == KIND_DOC ? "DOC" : ""), x, y, box, s);
                }
                break;
            }
            case KIND_IMAGE: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                pLine.setColor(Dos.CYAN);
                c.drawCircle(l + s * 4.4f, t + s * 4.4f, s * 1.2f, pLine);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(l + s * 1.4f, b - s * 1.4f);
                p.lineTo(l + s * 5.4f, t + s * 7.6f);
                p.lineTo(l + s * 8.4f, b - s * 1.4f);
                p.moveTo(l + s * 6.4f, b - s * 1.4f);
                p.lineTo(l + s * 9.6f, t + s * 6.2f);
                p.lineTo(r - s * 1.4f, b - s * 1.4f);
                c.drawPath(p, pLine);
                break;
            }
            case KIND_AUDIO: {
                // 음표
                pLine.setColor(Dos.YELLOW);
                c.drawCircle(x + box * 0.36f, y + box * 0.70f, s * 2.0f, pLine);
                c.drawCircle(x + box * 0.66f, y + box * 0.62f, s * 2.0f, pLine);
                c.drawLine(x + box * 0.48f, y + box * 0.68f, x + box * 0.48f, y + box * 0.26f, pLine);
                c.drawLine(x + box * 0.78f, y + box * 0.60f, x + box * 0.78f, y + box * 0.20f, pLine);
                c.drawLine(x + box * 0.48f, y + box * 0.26f, x + box * 0.78f, y + box * 0.20f, pLine);
                break;
            }
            case KIND_VIDEO: {
                c.drawRect(l + s, t + s, r - s, b, pFill);
                c.drawRect(l + s, t + s, r - s, b, pLine);
                pLine.setColor(Dos.CYAN);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(x + box * 0.40f, y + box * 0.30f);
                p.lineTo(x + box * 0.40f, y + box * 0.70f);
                p.lineTo(x + box * 0.70f, y + box * 0.50f);
                p.close();
                c.drawPath(p, pLine);
                break;
            }
            default:
                break;
        }
    }

    /** 아이콘 아래(또는 위)에 붙는 짧은 글자 — APK / ZIP / PDF / DOC. */
    private void label(Canvas c, String s, int x, int y, int box, float grid) {
        if (s.isEmpty()) return;
        pText.setTextSize(Dos.sp(getContext(), InfoText.ICON_LABEL_SP));
        pText.setColor(Dos.YELLOW);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, x + box / 2f, y + box - grid * 1.6f, pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    /**
     * 그림 파일 썸네일 오른쪽 아래의 확대 표시(⤢) — v1.0.7.
     * 탭하면 사진이 크게 뜬다는 것을 알려 준다(아이콘 그림을 가리지 않게 작게).
     */
    private void zoomMark(Canvas c) {
        if (iconBox.width() <= 0) return;
        float s = Dos.dp(getContext(), 11);
        float r = iconBox.right - Dos.dp(getContext(), 1);
        float b = iconBox.bottom - Dos.dp(getContext(), 1);
        pFill.setColor(Dos.YELLOW);
        c.drawRect(r - s, b - s, r, b, pFill);
        pLine.setColor(Dos.BG);
        float in = Dos.dp(getContext(), 2.5f);
        c.drawLine(r - s + in, b - in, r - in, b - s + in, pLine);
        c.drawLine(r - s + in, b - in, r - s + in, b - in - in, pLine);
        c.drawLine(r - in, b - s + in, r - in - in, b - s + in, pLine);
    }

    /**
     * 썸네일 탭 — 그림 파일일 때만 크게 보기를 알린다 (v1.0.7).
     * 그 밖의 파일·폴더는 아무 일도 하지 않아 아래 목록 조작을 방해하지 않는다.
     */
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
            if (kind == KIND_IMAGE && imageTap != null && iconBox.width() > 0
                    && iconBox.contains(ev.getX(), ev.getY())) {
                imageTap.onImageTap(path, name);
            }
        }
        return true;
    }
}
