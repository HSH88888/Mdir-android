package com.hsh.mdir;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;

/**
 * [파일 정보] 오른쪽 창에 크게 보여 줄 사진 한 장 읽기 (v1.0.24).
 *
 * 목록 아이콘용 {@link ThumbCache}(긴 변 360px)를 그대로 늘리면 창을 넓힐수록 흐려지므로,
 * 이 창은 **창 크기에 맞춘 해상도**로 따로 읽는다(긴 변은 부르는 쪽이 정한다 — 최대 1280).
 *
 *  · EXIF 방향을 먼저 보정해 **정방향**으로 돌려 준다({@link ExifFix}) — 목록·크게 보기와 같은 방향.
 *  · 돌려 준 `w`·`h` 는 **정방향으로 본 원본 픽셀 크기**다 — Rust(`MdirCore.photoInfoFit`)에
 *    넘겨 자르지 않고 가장 넓게 들어가는 각도(0°/90°)와 표시 크기를 계산하게 한다.
 *  · 4000px 짜리 사진도 `inSampleSize` 로 줄여 읽고(디코딩한 긴 변이 요청한 값 이상이 되게),
 *    큰 그림은 RGB_565 로 받아 메모리를 절반으로 쓴다.
 *  · v1.0.24b — 영상(`.mp4` …)도 같은 방식으로 **첫 화면(1초 지점 프레임)** 을 읽는다
 *    ({@link #decodeVideo}) — 목록 아이콘과 같은 낱의 그림을 창 크기에 맞춰 크게 보여 준다.
 *  · 읽기는 부르는 쪽(FileInfoView)이 뒤쪽 실 하나에 맡기고, 다 읽으면 화면을 다시 그린다.
 */
final class PhotoPreview {

    /** 읽은 사진 — bmp 가 null 이면 err 에 이유가 있다. */
    static final class Shot {
        final Bitmap bmp;
        /** 정방향 원본 크기 (px). */
        final int w;
        /** 정방향 원본 크기 (px). */
        final int h;
        final String err;

        Shot(Bitmap b, int w, int h, String e) {
            bmp = b;
            this.w = w;
            this.h = h;
            err = e;
        }
    }

    /** 이 크기보다 긴 변이 큰 그림은 RGB_565(메모리 절반)로 읽는다. */
    private static final int RGB565_OVER_PX = 1100;

    /** 영상에서 집어 올 프레임 시각 — 목록 아이콘(`ThumbCache`)과 같은 1초 지점. */
    private static final long VIDEO_FRAME_US = 1_000_000L;

    private PhotoPreview() {
    }

    /**
     * 뒤쪽 실에서 부른다 — `maxSide` 는 디코딩한 그림의 긴 변 목표(px).
     * 정방향으로 돌린 그림과 정방향 원본 크기를 돌려준다.
     */
    static Shot decode(String path, int maxSide) {
        int want = maxSide < 64 ? 64 : maxSide;
        int rawW = 0;
        int rawH = 0;
        int orientation = ExifFix.NORMAL;
        try {
            BitmapFactory.Options bd = new BitmapFactory.Options();
            bd.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bd);
            rawW = bd.outWidth;
            rawH = bd.outHeight;
        } catch (RuntimeException e) {
            return new Shot(null, 0, 0, "사진을 읽지 못했습니다");
        }
        if (rawW <= 0 || rawH <= 0) return new Shot(null, 0, 0, "사진을 읽지 못했습니다");
        try {
            orientation = ExifFix.orientation(path);
        } catch (RuntimeException ignored) {
        }
        int[] uprightSize = ExifFix.size(orientation, rawW, rawH);
        try {
            int sample = 1;
            int longSide = Math.max(rawW, rawH);
            while (longSide / (sample * 2) >= want) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            // 큰 그림은 RGB_565 로 절반만 쓴다 (창에 작게 그리므로 눈에 띄지 않는다).
            o.inPreferredConfig = longSide / sample > RGB565_OVER_PX
                    ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeFile(path, o);
            if (b == null) return new Shot(null, uprightSize[0], uprightSize[1], "사진을 읽지 못했습니다");
            b = ExifFix.upright(b, orientation);
            return new Shot(b, uprightSize[0], uprightSize[1], null);
        } catch (OutOfMemoryError e) {
            return new Shot(null, uprightSize[0], uprightSize[1], "사진이 너무 큽니다");
        } catch (RuntimeException e) {
            return new Shot(null, uprightSize[0], uprightSize[1], "사진을 읽지 못했습니다");
        }
    }

    /**
     * 영상 첫 화면 (v1.0.24b) — `MediaMetadataRetriever` 로 1초 지점 프레임을 `maxSide` 크기로.
     *
     * 목록 아이콘(`ThumbCache.videoThumb`)과 **같은 낱의 그림**을 창 크기에 맞춰 크게 읽는다.
     * 화면이 돌아가 있는 영상(세로로 찍은 폰 영상)은 메타데이터의 회전 값을 적용해 바로 세운다.
     * 돌려 준 `w`·`h` 는 정방향으로 본 영상 크기다 — Rust 가 자르지 않는 맞춤을 계산한다.
     * 코덱을 못 읽거나 프레임이 없으면 bmp 가 null.
     */
    static Shot decodeVideo(String path, int maxSide) {
        int want = maxSide < 64 ? 64 : maxSide;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(path);
            int vw = metaInt(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            int vh = metaInt(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            int rot = metaInt(r, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            boolean turned = rot % 180 != 0;              // 90°/270° — 세로로 찍은 영상
            int w = turned ? vh : vw;                     // 정방향으로 본 크기
            int h = turned ? vw : vh;
            Bitmap b = null;
            try {
                b = r.getScaledFrameAtTime(VIDEO_FRAME_US,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC, want, want);
            } catch (RuntimeException ignored) {
            }
            if (b == null) {
                try {
                    b = r.getFrameAtTime(VIDEO_FRAME_US,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                } catch (RuntimeException ignored) {
                }
            }
            if (b == null) {
                return new Shot(null, Math.max(0, w), Math.max(0, h), "영상 첫 화면을 읽지 못했습니다");
            }
            if (rot % 360 != 0) b = rotate(b, rot);       // 프레임도 정방향으로
            if (w <= 0) w = b.getWidth();
            if (h <= 0) h = b.getHeight();
            return new Shot(b, w, h, null);
        } catch (OutOfMemoryError e) {
            return new Shot(null, 0, 0, "영상이 너무 큽니다");
        } catch (Throwable t) {           // 깨진 파일·모르는 코덱·권한
            return new Shot(null, 0, 0, "영상 첫 화면을 읽지 못했습니다");
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
            }
        }
    }

    /** 메타데이터 정수 하나 — 없으면 0. */
    private static int metaInt(MediaMetadataRetriever r, int key) {
        try {
            String s = r.extractMetadata(key);
            if (s == null || s.isEmpty()) return 0;
            return Integer.parseInt(s.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** 90·180·270 도 돌리기 (원본은 재활용). */
    private static Bitmap rotate(Bitmap b, int deg) {
        try {
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(deg);
            Bitmap out = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (out != b && !b.isRecycled()) {
                try {
                    b.recycle();
                } catch (RuntimeException ignored) {
                }
            }
            return out;
        } catch (OutOfMemoryError e) {
            return b;
        } catch (RuntimeException e) {
            return b;
        }
    }
}
