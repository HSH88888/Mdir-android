package com.hsh.mdir;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

/**
 * 파일을 다른 앱으로 넘기는 Intent 를 만든다 — v1.0.5.
 *
 * Android 7(N) 부터 file:// 를 밖으로 내보내면 FileUriExposedException 이라,
 * {@link MdirProvider} 의 content:// URI 에 FLAG_GRANT_READ_URI_PERMISSION 을 붙여 넘긴다.
 * 어떤 파일을 어떤 앱으로 보낼지(확장자 → MIME)는 {@link OpenRule} 이 정한다.
 */
final class FileOpen {

    private FileOpen() {
    }

    /** content://com.hsh.mdir.files/p/&lt;경로&gt; */
    static Uri uriFor(String absPath) {
        return Uri.parse("content://" + OpenRule.AUTHORITY + OpenRule.uriPathOf(absPath));
    }

    /** 문서·사진·동영상 등 — 그 형식을 다루는 앱의 ACTION_VIEW 로 연다. */
    static Intent viewIntent(String absPath) {
        Intent it = new Intent(Intent.ACTION_VIEW);
        it.setDataAndType(uriFor(absPath), OpenRule.mimeOf(absPath));
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return it;
    }

    /** .apk — 안드로이드 패키지 설치기로 넘긴다. */
    static Intent installIntent(String absPath) {
        Uri u = uriFor(absPath);
        Intent it = new Intent(Intent.ACTION_VIEW);
        it.setDataAndType(u, OpenRule.MIME_APK);
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // 설치기(패키지 인스톨러)는 ClipData 에 실린 URI 로만 읽기 권한을 받아 가는 기기가 있다.
        it.setClipData(ClipData.newRawUri(nameOf(absPath), u));
        return it;
    }

    /** '출처를 알 수 없는 앱 설치' 가 이 앱에 허용되어 있는가. minSdk 30 이라 늘 API 가 있다. */
    static boolean unknownSourcesAllowed(Context c) {
        try {
            return c.getPackageManager().canRequestPackageInstalls();
        } catch (RuntimeException e) {
            return true;        // 물어볼 수 없으면 설치기를 그대로 불러 본다
        }
    }

    /**
     * 설정 > 앱 > MDIR > 출처를 알 수 없는 앱 설치 화면을 연다.
     *
     * @return 설정 화면을 열었으면 true — false 면 열 곳이 없으니 부른 쪽이 안내 문구만 남긴다
     */
    static boolean openUnknownSourcesSettings(Activity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.getPackageName())));
            return true;
        } catch (RuntimeException e) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES));
                return true;
            } catch (RuntimeException ignored) {
                return false;       // 설정 화면이 없는 기기
            }
        }
    }

    static String nameOf(String path) {
        int i = path == null ? -1 : path.lastIndexOf('/');
        return i < 0 ? String.valueOf(path) : path.substring(i + 1);
    }
}
