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

    /**
     * v1.0.29 — 그 파일을 열 수 있는 **특정 앱**으로 보내는 Intent (패키지명까지 기억한 경우).
     */
    static Intent viewIntentFor(String absPath, String packageName) {
        Intent it = viewIntent(absPath);
        if (packageName != null && !packageName.isEmpty()) it.setPackage(packageName);
        return it;
    }

    /** 이 형식을 여는 앱 하나 — [다른 앱 선택] 목록의 한 줄 (v1.0.29). */
    static final class AppChoice {
        final String packageName;
        final String label;

        AppChoice(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

    /**
     * 이 파일을 열 수 있는 설치 앱 목록 — 자기 자신(MDIR)과 중복 패키지는 뺐다 (v1.0.29).
     * 같은 MIME 을 두 앱이 받으면 둘 다 나오고, 고른 앱의 패키지를 기억할 수 있다.
     */
    static java.util.List<AppChoice> viewApps(Context c, String absPath) {
        java.util.ArrayList<AppChoice> out = new java.util.ArrayList<>();
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            java.util.List<android.content.pm.ResolveInfo> list =
                    pm.queryIntentActivities(viewIntent(absPath), 0);
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            for (android.content.pm.ResolveInfo ri : list) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(c.getPackageName()) || !seen.add(pkg)) continue;
                CharSequence lab = ri.loadLabel(pm);
                String name = lab == null ? pkg : lab.toString().trim();
                if (name.isEmpty()) name = pkg;
                out.add(new AppChoice(pkg, name));
            }
        } catch (RuntimeException ignored) {
            // 물어볼 수 없으면 빈 목록 — 부른 쪽이 '앱이 없다' 로 안내한다
        }
        return out;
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
