package com.hsh.mdir;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 다른 앱에 파일 하나를 읽기 전용으로 내주는 최소 ContentProvider — v1.0.5.
 *
 * AndroidX 를 쓰지 않는 앱이라 FileProvider 대신 직접 만들었다. 하는 일은 셋뿐이다.
 *   · {@link #openFile}  content://com.hsh.mdir.files/p/&lt;경로&gt; 를 실제 파일로 열어 준다(읽기 전용)
 *   · {@link #getType}   그 파일의 MIME
 *   · {@link #query}     이름·크기(OpenableColumns) — 받는 앱이 파일명·크기를 보여 줄 때 쓴다
 * 쓰기(insert/update/delete)는 모두 막는다. 넘긴 파일을 다른 앱이 고쳐 쓰지 못하게 하기 위해서다.
 *
 * AndroidManifest: exported="false" + grantUriPermissions="true" — 우리가 FLAG_GRANT_READ_URI_PERMISSION
 * 으로 알려 준 앱만, 그 URI 하나만 읽을 수 있다. 위치 검사는 {@link OpenRule#underAllowedRoot} 가 한다.
 */
public class MdirProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        return true;
    }

    /** URI → 실제 파일. 우리 형식이 아니거나 넘겨도 안 되는 위치면 FileNotFoundException. */
    private File fileFor(Uri uri) throws FileNotFoundException {
        if (uri == null) throw new FileNotFoundException("uri 없음");
        String path = OpenRule.pathOfUri(uri.getEncodedPath());
        if (path == null) throw new FileNotFoundException("MDIR URI 가 아닙니다: " + uri);
        if (!OpenRule.underAllowedRoot(path)) throw new FileNotFoundException("넘길 수 없는 위치: " + path);
        File f = new File(path);
        if (!f.exists()) throw new FileNotFoundException("파일이 없습니다: " + path);
        if (f.isDirectory()) throw new FileNotFoundException("폴더는 넘기지 않습니다: " + path);
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        // 넘겨받은 앱이 'w' 로 열어도 읽기 전용으로만 열어 준다 — 원본을 고쳐 쓰지 못하게.
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        try {
            return OpenRule.mimeOf(fileFor(uri).getAbsolutePath());
        } catch (FileNotFoundException e) {
            return OpenRule.MIME_OCTET;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        File f;
        try {
            f = fileFor(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            else row[i] = null;
        }
        c.addRow(row);
        return c;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("MDIR 는 읽기 전용입니다");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("MDIR 는 읽기 전용입니다");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("MDIR 는 읽기 전용입니다");
    }
}
