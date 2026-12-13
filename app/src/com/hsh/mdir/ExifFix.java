package com.hsh.mdir;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.ExifInterface;

/**
 * 사진의 EXIF 방향(Orientation) 보정 (v1.0.24).
 *
 * 카톡·카메라로 찍은 사진은 픽셀은 눕혀서 저장하고 "이만큼 돌려서 보라"는 값을 EXIF 에 적어
 * 둔다(90°·180°·270°, 좌우·상하 반전). `BitmapFactory.decodeFile` 은 그 값을 무시하므로
 * 그대로 그리면 사진이 90° 누워 보인다.
 *
 * 이 클래스가 그 값을 읽어 **정방향 비트맵**으로 바꿔 준다.
 *   · 목록 아이콘({@link ThumbCache#photoThumb})·[파일 정보] 미리보기({@link PhotoPreview})
 *     ·사진 크게 보기({@link ImagePopup})·F3 내장 보기({@link ViewerActivity})가 모두 이걸 거친다.
 *   · EXIF 가 없거나 읽지 못하면(1 = 정상) 그대로 둔다 — 사진을 잘못 돌리지 않는다.
 *
 * 방향 값(EXIF Orientation):
 *   1 정상 · 2 좌우반전 · 3 180° · 4 상하반전
 *   5 90°+좌우반전 · 6 90° · 7 270°+좌우반전 · 8 270°
 */
final class ExifFix {

    /** EXIF 가 없을 때의 값 — 정상. */
    static final int NORMAL = ExifInterface.ORIENTATION_NORMAL;

    private ExifFix() {
    }

    /** 파일의 EXIF 방향 값 — 못 읽으면 {@link #NORMAL}. */
    static int orientation(String path) {
        if (path == null || path.isEmpty()) return NORMAL;
        try {
            ExifInterface e = new ExifInterface(path);
            int o = e.getAttributeInt(ExifInterface.TAG_ORIENTATION, NORMAL);
            return o >= 1 && o <= 8 ? o : NORMAL;
        } catch (Throwable t) {      // 없는 파일·EXIF 없는 형식·권한 — 정상으로 본다
            return NORMAL;
        }
    }

    /** 그 방향이 뜻하는 회전 각도 — 0 / 90 / 180 / 270. */
    static int degrees(int orientation) {
        switch (orientation) {
            case 6:
            case 5:
                return 90;
            case 3:
            case 4:
                return 180;
            case 8:
            case 7:
                return 270;
            default:
                return 0;
        }
    }

    /** 좌우·상하 반전이 섞여 있는가 (2·4·5·7). */
    static boolean mirrored(int orientation) {
        return orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7;
    }

    /** 가로·세로가 뒤바뀌는가 (90°·270° — 5·6·7·8). */
    static boolean swaps(int orientation) {
        return orientation >= 5;
    }

    /** 정방향으로 본 크기 `{가로, 세로}` — 90°·270° 는 뒤바뀐다. */
    static int[] size(int orientation, int w, int h) {
        if (swaps(orientation)) return new int[]{h, w};
        return new int[]{w, h};
    }

    /** 방향 값에 맞는 변환 행렬 — 정상(1)이면 null. */
    static Matrix matrix(int orientation) {
        Matrix m = new Matrix();
        switch (orientation) {
            case 2:
                m.setScale(-1f, 1f);                 // 좌우반전
                break;
            case 3:
                m.setRotate(180f);                   // 180°
                break;
            case 4:
                m.setScale(1f, -1f);                 // 상하반전
                break;
            case 5:
                m.setRotate(90f);                    // 90° + 좌우반전
                m.postScale(-1f, 1f);
                break;
            case 6:
                m.setRotate(90f);                    // 90°
                break;
            case 7:
                m.setRotate(270f);                   // 270° + 좌우반전
                m.postScale(-1f, 1f);
                break;
            case 8:
                m.setRotate(270f);                   // 270°
                break;
            default:
                return null;                         // 1 = 정상
        }
        return m;
    }

    /**
     * 비트맵을 정방향으로 — 원본은 그리기 전에 재활용한다(사진 몇 장을 넘겨도 메모리가 늘지 않게).
     * 정상이거나 실패하면 받은 비트맵을 그대로 돌려준다.
     */
    static Bitmap upright(Bitmap b, int orientation) {
        if (b == null) return null;
        Matrix m = matrix(orientation);
        if (m == null) return b;
        try {
            Bitmap out = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (out != b && !b.isRecycled()) {
                try {
                    b.recycle();
                } catch (RuntimeException ignored) {
                }
            }
            return out;
        } catch (OutOfMemoryError e) {
            return b;               // 돌리다 메모리가 모자라면 원본이라도 보여 준다
        } catch (RuntimeException e) {
            return b;
        }
    }

    /** 파일의 EXIF 를 읽어 정방향으로. */
    static Bitmap upright(Bitmap b, String path) {
        return upright(b, orientation(path));
    }
}
