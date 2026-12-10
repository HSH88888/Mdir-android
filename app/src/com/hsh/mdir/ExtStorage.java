package com.hsh.mdir;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 외장 메모리(SD카드 · USB OTG) 찾기와 폴더 접근(SAF) — v1.0.7.
 *
 * 두 길을 다 쓴다:
 *   ① 모든 파일 접근 권한(MANAGE_EXTERNAL_STORAGE)이 켜져 있으면 StorageManager 가 알려 주는
 *      /storage/&lt;볼륨ID&gt; 를 그대로 연다 — 목록·복사·이동·삭제가 내장 메모리와 똑같이
 *      Rust 엔진(MdirCore)으로 된다. 그래서 [외장] 은 먼저 이 길을 본다.
 *   ② 그 길이 막혔을 때(권한이 꺼졌거나 기기가 직접 접근을 막을 때)는 안드로이드 폴더 선택
 *      (ACTION_OPEN_DOCUMENT_TREE)으로 권한을 받아 SAF 로 연다 — 둘러보기·열기·새 폴더·
 *      이름 바꾸기·삭제가 된다. 받아 둔 URI 는 mdir_prefs["exttree"] 에 남겨 다음부터 바로 연다.
 *
 * 순수 규칙(볼륨 ID 모양·외장 경로 판정·정렬)은 {@link ExtRule} 에 있다.
 */
final class ExtStorage {

    static final String PREF = "mdir_prefs";
    static final String KEY_TREE = "exttree";

    /** 외장 볼륨 하나. */
    static final class Volume {
        final String id;
        final String label;
        final String path;
        final boolean removable;
        final boolean mounted;
        final boolean readable;

        Volume(String id, String label, String path, boolean removable, boolean mounted,
               boolean readable) {
            this.id = id;
            this.label = label;
            this.path = path;
            this.removable = removable;
            this.mounted = mounted;
            this.readable = readable;
        }

        /** 단추에 넣을 짧은 이름 — "SD카드" / "USB 메모리 1A2B-3C4D". */
        String shortLabel() {
            if (path == null) return label;
            String idText = new File(path).getName();
            if (label.contains(idText)) return label;
            return label + " " + idText;
        }

        /** 안내 줄에 넣을 경로. */
        String describePath() {
            return path == null ? "(경로를 알 수 없음)" : path;
        }
    }

    /** SAF 폴더의 항목 하나. */
    static final class Item {
        String name;
        String docId;
        String uri;
        String ext;
        boolean dir;
        long size;
        long mtime;      // 초 (Panel.Row 와 같다)
    }

    private ExtStorage() {
    }

    // ────────────────────────────────────── 볼륨 찾기

    /**
     * 꽂혀 있는 외장 볼륨 목록 — 내장 저장소(primary)는 [내장] 단추가 맡으므로 뺀다.
     */
    static List<Volume> volumes(Context c) {
        ArrayList<Volume> out = new ArrayList<>();
        StorageManager sm = null;
        try {
            sm = (StorageManager) c.getSystemService(Context.STORAGE_SERVICE);
        } catch (RuntimeException ignored) {
        }
        if (sm != null) {
            List<StorageVolume> list = null;
            try {
                list = sm.getStorageVolumes();
            } catch (RuntimeException ignored) {
            }
            if (list != null) {
                for (StorageVolume sv : list) {
                    if (sv == null) continue;
                    boolean primary;
                    try {
                        primary = sv.isPrimary();
                    } catch (RuntimeException e) {
                        primary = false;
                    }
                    if (primary) continue;
                    File dir = null;
                    try {
                        dir = sv.getDirectory();
                    } catch (RuntimeException ignored) {
                    }
                    String path = dir == null ? null : dir.getAbsolutePath();
                    String state = null;
                    try {
                        state = sv.getState();
                    } catch (RuntimeException ignored) {
                    }
                    boolean mounted = state == null || Environment.MEDIA_MOUNTED.equals(state);
                    String label = null;
                    try {
                        CharSequence d = sv.getDescription(c);
                        label = d == null ? null : d.toString();
                    } catch (RuntimeException ignored) {
                    }
                    String id = null;
                    try {
                        id = sv.getUuid();
                    } catch (RuntimeException ignored) {
                    }
                    if (id == null || id.trim().isEmpty()) {
                        id = path == null ? "?" : new File(path).getName();
                    }
                    if (label == null || label.trim().isEmpty()) label = ExtRule.fallbackLabel(id);
                    boolean removable;
                    try {
                        removable = sv.isRemovable();
                    } catch (RuntimeException e) {
                        removable = true;
                    }
                    boolean readable = path != null && mounted && new File(path).canRead();
                    out.add(new Volume(id, label.trim(), path, removable, mounted, readable));
                }
            }
        }
        if (out.isEmpty()) {
            // StorageManager 가 알려 주지 않는 기기 — /storage 아래 볼륨 ID 모양 폴더를 직접 본다.
            File st = new File("/storage");
            String[] names = null;
            try {
                names = st.list();
            } catch (RuntimeException ignored) {
            }
            if (names != null) {
                Arrays.sort(names);
                for (String n : names) {
                    if (!ExtRule.looksLikeVolumeId(n)) continue;
                    File f = new File(st, n);
                    out.add(new Volume(n, ExtRule.fallbackLabel(n), f.getAbsolutePath(),
                            true, true, f.canRead()));
                }
            }
        }
        return out;
    }

    /** 직접 열 수 있는(readable) 외장 볼륨만. */
    static List<Volume> readyVolumes(Context c) {
        ArrayList<Volume> out = new ArrayList<>();
        for (Volume v : volumes(c)) {
            if (v.readable && v.path != null) out.add(v);
        }
        return out;
    }

    // ────────────────────────────────────── 폴더 접근(SAF) 권한

    /** 예전에 받아 둔 폴더 접근 URI — 지금도 권한이 살아 있을 때만 돌려준다. */
    static String savedTree(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String s = p.getString(KEY_TREE, null);
        if (s == null || s.isEmpty()) return null;
        if (!hasPermission(c, s)) {
            p.edit().remove(KEY_TREE).apply();
            return null;
        }
        return s;
    }

    /** 이 트리 URI 의 읽기 권한을 아직 들고 있는가. */
    static boolean hasPermission(Context c, String treeUri) {
        if (treeUri == null) return false;
        try {
            for (UriPermission up : c.getContentResolver().getPersistedUriPermissions()) {
                if (up.isReadPermission() && treeUri.equals(up.getUri().toString())) return true;
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    /** 안드로이드 폴더 선택 창(ACTION_OPEN_DOCUMENT_TREE) 인텐트. */
    static Intent treeIntent() {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        return it;
    }

    /** 고른 폴더의 권한을 오래도록 받아 두고 mdir_prefs 에 적어 둔다. 실패하면 null. */
    static String takeTree(Context c, Uri uri) {
        if (uri == null) return null;
        ContentResolver cr = c.getContentResolver();
        boolean taken = false;
        try {
            cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            taken = true;
        } catch (RuntimeException e) {
            // 쓰기 권한 없이 읽기만 준 경우가 있다 — 읽기만으로 다시 시도한다.
            try {
                cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                taken = true;
            } catch (RuntimeException e2) {
                taken = false;
            }
        }
        if (!taken) return null;
        String s = uri.toString();
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_TREE, s).apply();
        return s;
    }

    /** 받아 둔 폴더 접근을 잊는다(권한도 놓는다). */
    static void forgetTree(Context c) {
        String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_TREE, null);
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY_TREE).apply();
        if (s == null) return;
        try {
            c.getContentResolver().releasePersistableUriPermission(Uri.parse(s),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (RuntimeException ignored) {
        }
    }

    /** 트리 URI 의 맨 위 폴더 document id. */
    static String rootDocId(String treeUri) {
        try {
            return DocumentsContract.getTreeDocumentId(Uri.parse(treeUri));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** document id → content:// (트리 안) URI 문자열. */
    static String docUri(String treeUri, String docId) {
        if (treeUri == null || docId == null) return null;
        try {
            return DocumentsContract.buildDocumentUriUsingTree(Uri.parse(treeUri), docId).toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** URI 문자열 → document id. 우리 형식이 아니면 null. */
    static String docIdOf(String docUri) {
        if (docUri == null) return null;
        try {
            return DocumentsContract.getDocumentId(Uri.parse(docUri));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 화면에 보여 줄 이름 — "1A2B-3C4D:Download". */
    static String treeLabel(String treeUri) {
        return ExtRule.treeLabel(treeUri);
    }

    // ────────────────────────────────────── SAF 목록 · 고치기

    /** 한 폴더의 바로 아래 항목들. 폴더를 못 열면 예외. */
    static ArrayList<Item> children(Context c, String treeUri, String docId) throws Exception {
        if (treeUri == null || docId == null) throw new Exception("폴더 위치를 알 수 없습니다");
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                Uri.parse(treeUri), docId);
        ArrayList<Item> out = new ArrayList<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(childrenUri, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            }, null, null, null);
            if (cur == null) throw new Exception("이 폴더를 열 수 없습니다");
            while (cur.moveToNext()) {
                String id = cur.getString(0);
                String name = cur.getString(1);
                if (id == null || name == null) continue;
                Item it = new Item();
                it.docId = id;
                it.name = name;
                it.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(cur.getString(2));
                it.size = cur.isNull(3) ? 0L : cur.getLong(3);
                it.mtime = cur.isNull(4) ? 0L : cur.getLong(4) / 1000L;
                it.ext = OpenRule.ext(name);
                it.uri = docUri(treeUri, id);
                out.add(it);
            }
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** SAF 항목들을 지운다. 결과는 MdirCore 와 같은 모양의 JSON. */
    static String delete(Context c, String[] docUris) {
        int ok = 0;
        String firstErr = null;
        for (String u : docUris) {
            try {
                if (DocumentsContract.deleteDocument(c.getContentResolver(), Uri.parse(u))) {
                    ok++;
                } else if (firstErr == null) {
                    firstErr = nameOf(u) + " — 지우지 못했습니다";
                }
            } catch (Exception e) {
                if (firstErr == null) firstErr = nameOf(u) + " — " + shortMsg(e);
            }
        }
        if (ok > 0) return okJson(ok + "개 삭제했습니다", ok, firstErr);
        return failJson(firstErr == null ? "지울 항목이 없습니다" : firstErr);
    }

    /** SAF 폴더에 새 폴더. */
    static String makeDir(Context c, String parentDocUri, String name) {
        try {
            Uri created = DocumentsContract.createDocument(c.getContentResolver(),
                    Uri.parse(parentDocUri), DocumentsContract.Document.MIME_TYPE_DIR, name);
            if (created == null) return failJson("폴더를 만들지 못했습니다");
            return okJson("폴더를 만들었습니다 — " + name, 1, null);
        } catch (Exception e) {
            return failJson(shortMsg(e));
        }
    }

    /** SAF 항목 이름 바꾸기. */
    static String rename(Context c, String docUri, String newName) {
        try {
            Uri renamed = DocumentsContract.renameDocument(c.getContentResolver(),
                    Uri.parse(docUri), newName);
            if (renamed == null) return failJson("이름을 바꾸지 못했습니다");
            return okJson("이름을 바꿨습니다 — " + newName, 1, null);
        } catch (Exception e) {
            return failJson(shortMsg(e));
        }
    }

    // ────────────────────────────────────── 도우미

    private static String nameOf(String uri) {
        String id = docIdOf(uri);
        if (id == null) return uri == null ? "" : uri;
        int i = id.lastIndexOf('/');
        int c = id.lastIndexOf(':');
        int cut = Math.max(i, c);
        return cut < 0 ? id : id.substring(cut + 1);
    }

    private static String shortMsg(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) return e.getClass().getSimpleName();
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }

    /** {"ok":true,"msg":"…"} / {"ok":false,"err":"…"} — showOpResult 가 읽는 모양. */
    private static String okJson(String msg, int count, String warn) {
        StringBuilder b = new StringBuilder("{\"ok\":true");
        if (msg != null) b.append(",\"msg\":\"").append(esc(msg)).append('"');
        if (warn != null) {
            b.append(",\"failed\":[{\"e\":\"").append(esc(warn)).append("\"}]");
        }
        b.append(",\"n\":").append(count).append('}');
        return b.toString();
    }

    private static String failJson(String err) {
        return "{\"ok\":false,\"err\":\"" + esc(err == null ? "알 수 없는 오류" : err) + "\"}";
    }

    private static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"':
                    b.append("\\\"");
                    break;
                case '\\':
                    b.append("\\\\");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    b.append("\\r");
                    break;
                case '\t':
                    b.append("\\t");
                    break;
                default:
                    if (ch < 0x20) {
                        b.append(String.format(Locale.US, "\\u%04x", (int) ch));
                    } else {
                        b.append(ch);
                    }
            }
        }
        return b.toString();
    }
}
