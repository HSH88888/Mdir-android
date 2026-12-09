package com.hsh.mdir;

import java.io.ByteArrayOutputStream;
import java.io.UnsupportedEncodingException;
import java.util.Locale;

/**
 * 파일을 &quot;안드로이드 앱으로 열기&quot; 하는 규칙 — 안드로이드 의존이 없어 JVM 단위 시험
 * (tools/unittest/OpenRuleTest) 으로 그대로 검사한다. v1.0.5.
 *
 * · {@link #kindOf(String)}       .apk → 패키지 설치기 · .zip → 내장 ZIP 창 · 그 밖 → 다른 앱(ACTION_VIEW)
 * · {@link #mimeOf(String)}       확장자 → MIME (모르면 application/octet-stream)
 * · {@link #uriPathOf(String)}    절대 경로 → content:// 경로(&quot;/p/…&quot;) — 조각마다 퍼센트 인코딩
 * · {@link #pathOfUri(String)}    content:// 경로 → 절대 경로 (형식이 틀리면 null)
 * · {@link #underAllowedRoot(String)}  다른 앱에 넘겨도 되는 위치인가 (.. 로 빠져나가기 차단)
 *
 * content:// 의 authority 는 {@link #AUTHORITY}, 실제로 파일을 내주는 쪽은 {@link MdirProvider} 다.
 */
final class OpenRule {

    /** 내장 ZIP 목록 창으로 간다. */
    static final int OPEN_ZIP = 0;
    /** 안드로이드 패키지 설치기로 넘긴다. */
    static final int OPEN_INSTALL = 1;
    /** 그 형식을 다루는 다른 앱(ACTION_VIEW)으로 넘긴다. */
    static final int OPEN_APP = 2;

    /** {@link MdirProvider} 의 authority — AndroidManifest 의 android:authorities 와 같아야 한다. */
    static final String AUTHORITY = "com.hsh.mdir.files";
    /** content:// 경로의 첫 조각 — 없으면 우리 URI 가 아니다. */
    static final String URI_ROOT = "p";

    static final String MIME_APK = "application/vnd.android.package-archive";
    static final String MIME_OCTET = "application/octet-stream";

    /** 다른 앱에 넘길 수 있는 위치 — 사용자 저장소와 이 앱의 개인 폴더. */
    private static final String[] ALLOWED_ROOTS = {
            "/storage/",
            "/mnt/media_rw/",
            "/data/data/com.hsh.mdir/",
            "/data/user/0/com.hsh.mdir/",
            "/data/user_de/0/com.hsh.mdir/",
    };

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private OpenRule() {
    }

    // ────────────────────────────────────────── 확장자 · 종류

    /** 경로의 확장자(점 제외·소문자). 없거나 &quot;.bashrc&quot; 처럼 점으로 시작하면 &quot;&quot;. */
    static String ext(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot < slash || dot == path.length() - 1) return "";
        if (dot == slash + 1) return "";           // "/a/.hidden" — 확장자가 아니라 숨김 이름
        return path.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 이 파일을 누르면(Enter·한 번 더 탭) 무엇을 할지. */
    static int kindOf(String path) {
        String e = ext(path);
        if (e.equals("zip")) return OPEN_ZIP;
        if (e.equals("apk")) return OPEN_INSTALL;
        return OPEN_APP;
    }

    /** 확장자 → MIME. 다루는 앱이 없으면 ACTION_VIEW 가 실패해 내장 보기로 돌아온다. */
    static String mimeOf(String path) {
        switch (ext(path)) {
            // 문서
            case "pdf":
                return "application/pdf";
            case "hwp":
                return "application/x-hwp";
            case "hwpx":
                return "application/hwp+zip";
            case "doc":
                return "application/msword";
            case "docx":
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "xls":
                return "application/vnd.ms-excel";
            case "xlsx":
                return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "ppt":
                return "application/vnd.ms-powerpoint";
            case "pptx":
                return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case "odt":
                return "application/vnd.oasis.opendocument.text";
            case "ods":
                return "application/vnd.oasis.opendocument.spreadsheet";
            case "epub":
                return "application/epub+zip";
            // 글
            case "txt":
            case "log":
            case "ini":
            case "cfg":
            case "md":
            case "csv":
            case "tsv":
            case "py":
            case "java":
            case "c":
            case "h":
            case "cpp":
            case "rs":
            case "go":
            case "kt":
            case "sh":
            case "bat":
            case "yaml":
            case "yml":
            case "toml":
                return "text/plain";
            case "json":
                return "application/json";
            case "xml":
                return "text/xml";
            case "html":
            case "htm":
                return "text/html";
            case "css":
                return "text/css";
            case "js":
                return "text/javascript";
            case "srt":
                return "application/x-subrip";
            // 그림
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "png":
                return "image/png";
            case "gif":
                return "image/gif";
            case "bmp":
                return "image/bmp";
            case "webp":
                return "image/webp";
            case "heic":
                return "image/heic";
            case "heif":
                return "image/heif";
            case "avif":
                return "image/avif";
            case "svg":
                return "image/svg+xml";
            case "tif":
            case "tiff":
                return "image/tiff";
            // 영상
            case "mp4":
                return "video/mp4";
            case "m4v":
                return "video/x-m4v";
            case "mkv":
                return "video/x-matroska";
            case "avi":
                return "video/x-msvideo";
            case "mov":
                return "video/quicktime";
            case "wmv":
                return "video/x-ms-wmv";
            case "flv":
                return "video/x-flv";
            case "webm":
                return "video/webm";
            case "ts":
                return "video/mp2t";
            case "3gp":
                return "video/3gpp";
            // 소리
            case "mp3":
                return "audio/mpeg";
            case "m4a":
                return "audio/mp4";
            case "aac":
                return "audio/aac";
            case "wav":
                return "audio/x-wav";
            case "flac":
                return "audio/flac";
            case "ogg":
                return "audio/ogg";
            case "opus":
                return "audio/opus";
            case "amr":
                return "audio/amr";
            case "wma":
                return "audio/x-ms-wma";
            // 압축 · 앱 · 글꼴
            case "apk":
                return MIME_APK;
            case "zip":
                return "application/zip";
            case "7z":
                return "application/x-7z-compressed";
            case "rar":
                return "application/vnd.rar";
            case "tar":
                return "application/x-tar";
            case "gz":
            case "tgz":
                return "application/gzip";
            case "ttf":
                return "font/ttf";
            case "otf":
                return "font/otf";
            default:
                return MIME_OCTET;
        }
    }

    // ────────────────────────────────────────── content:// 경로

    /** 절대 경로 → 우리 content:// 의 경로 부분(&quot;/p/sdcard/…&quot;). 조각마다 퍼센트 인코딩한다. */
    static String uriPathOf(String absPath) {
        StringBuilder sb = new StringBuilder("/").append(URI_ROOT);
        String p = absPath == null ? "/" : absPath;
        for (String seg : p.split("/")) {
            if (seg.isEmpty()) continue;
            sb.append('/').append(enc(seg));
        }
        return sb.toString();
    }

    /** content:// 의 (인코딩된) 경로 → 절대 경로. 우리 형식이 아니면 null. */
    static String pathOfUri(String uriPath) {
        if (uriPath == null) return null;
        String p = uriPath.startsWith("/") ? uriPath.substring(1) : uriPath;
        if (p.equals(URI_ROOT)) return "/";
        if (!p.startsWith(URI_ROOT + "/")) return null;
        String rest = p.substring(URI_ROOT.length() + 1);
        StringBuilder sb = new StringBuilder();
        for (String raw : rest.split("/", -1)) {
            if (raw.isEmpty()) return null;        // "//" — 우리가 만드는 URI 에는 없다
            String seg = dec(raw);
            if (seg == null || seg.isEmpty()) return null;
            if (seg.equals(".") || seg.equals("..")) return null;
            if (seg.indexOf('/') >= 0 || seg.indexOf('\0') >= 0) return null;
            sb.append('/').append(seg);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    // ────────────────────────────────────────── 넘겨도 되는 위치인가

    /**
     * 다른 앱에 파일을 내줄 수 있는 위치인가.
     * 절대 경로이고, &quot;.&quot;·&quot;..&quot;·빈 조각이 없고, 사용자 저장소나 이 앱의 폴더 아래여야 한다.
     */
    static boolean underAllowedRoot(String path) {
        if (path == null || path.length() < 2 || path.charAt(0) != '/') return false;
        String[] segs = path.split("/", -1);
        if (segs.length == 0 || !segs[0].isEmpty()) return false;
        for (int i = 1; i < segs.length; i++) {
            String s = segs[i];
            if (s.isEmpty() || s.equals(".") || s.equals("..")) return false;
        }
        for (String root : ALLOWED_ROOTS) {
            if (path.startsWith(root)) return true;
        }
        return false;
    }

    // ────────────────────────────────────────── 퍼센트 인코딩 (UTF-8)

    /** RFC 3986 비예약 문자만 남기고 모두 %XX 로. java.net.URLEncoder 의 '+'·공백 차이를 피하려고 직접 쓴다. */
    static String enc(String s) {
        if (s == null) return "";
        byte[] b;
        try {
            b = s.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            return "";
        }
        StringBuilder sb = new StringBuilder(b.length + 8);
        for (byte v : b) {
            int c = v & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~') {
                sb.append((char) c);
            } else {
                sb.append('%').append(HEX[c >> 4]).append(HEX[c & 0x0F]);
            }
        }
        return sb.toString();
    }

    /** %XX 를 풀어 UTF-8 문자열로. 형식이 틀리면 null. */
    static String dec(String s) {
        if (s == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); ) {
            char c = s.charAt(i);
            if (c == '%') {
                if (i + 2 >= s.length()) return null;
                int h = hexVal(s.charAt(i + 1));
                int l = hexVal(s.charAt(i + 2));
                if (h < 0 || l < 0) return null;
                out.write((h << 4) | l);
                i += 3;
            } else {
                int cp = s.codePointAt(i);
                byte[] b;
                try {
                    b = new String(Character.toChars(cp)).getBytes("UTF-8");
                } catch (UnsupportedEncodingException e) {
                    return null;
                }
                out.write(b, 0, b.length);
                i += Character.charCount(cp);
            }
        }
        try {
            return new String(out.toByteArray(), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return null;
        }
    }

    private static int hexVal(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        return -1;
    }
}
