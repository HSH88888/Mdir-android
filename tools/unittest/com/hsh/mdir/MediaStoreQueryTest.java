package com.hsh.mdir;

import java.util.ArrayList;

/**
 * MediaStoreQuery 단위 시험 (v1.0.13) — 안드로이드 `MediaStore` 가 준 파일 목록을
 * 패널에 담을 두 모양(파일 목록·폴더 목록)으로 다듬는 규칙을 검사한다.
 *
 * 사용자가 정한 규칙:
 *   · 파일 = 최신순(수정 시각 내림차순), 같은 시각이면 이름순, 같은 경로는 하나만, 20,000개까지.
 *   · 폴더 = 그 종류 파일이 든 폴더만, 폴더 안 가장 최신 파일이 든 폴더부터, 2,000개까지.
 *   · 저장소 맨 위(`/storage/emulated/0`)에 흩어진 파일의 부모(저장소 자체)는 폴더 목록에 넣지 않는다
 *     (Rust `media_folders` 와 같은 규칙 — 맨 위로 돌아가는 것은 [..] 의 몫).
 */
public class MediaStoreQueryTest {
    static int pass = 0, fail = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            pass++;
            System.out.println("  OK   " + name);
        } else {
            fail++;
            System.out.println("  FAIL " + name + "  " + detail);
        }
    }

    static MediaStoreQuery.Entry entry(String path, String name, long size, long mtime) {
        return new MediaStoreQuery.Entry(path, name, size, mtime);
    }

    /** 목록을 "이름" 하나로 이어 붙여 비교한다. */
    static String names(java.util.List<MediaStoreQuery.Entry> rows) {
        StringBuilder b = new StringBuilder();
        for (MediaStoreQuery.Entry r : rows) {
            if (b.length() > 0) b.append(',');
            b.append(r.name);
        }
        return b.toString();
    }

    static String folderNames(java.util.List<MediaStoreQuery.Folder> rows) {
        StringBuilder b = new StringBuilder();
        for (MediaStoreQuery.Folder r : rows) {
            if (b.length() > 0) b.append(',');
            b.append(r.name).append(':').append(r.count);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        System.out.println("[상한 — 저장소 전체를 담을 만큼]");
        check("파일 100,000 (v1.0.24)", MediaStoreQuery.MAX_FILES == 100_000, "" + MediaStoreQuery.MAX_FILES);
        check("폴더 2,000", MediaStoreQuery.MAX_FOLDERS == 2_000, "" + MediaStoreQuery.MAX_FOLDERS);
        check("MediaScan 상한과 같다",
                MediaScan.MAX_FILES == MediaStoreQuery.MAX_FILES
                        && MediaScan.MAX_FOLDERS == MediaStoreQuery.MAX_FOLDERS, "");

        System.out.println("[최근 파일 거르기 (v1.0.24)]");
        check("보통 사진", MediaStoreQuery.recentAllowed("/storage/emulated/0/DCIM/Camera/a.jpg"), "");
        check("Download 문서", MediaStoreQuery.recentAllowed("/storage/emulated/0/Download/b.pdf"), "");
        check("숨김 폴더", !MediaStoreQuery.recentAllowed("/storage/emulated/0/.thumbnails/a.jpg"), "");
        check("숨김 파일", !MediaStoreQuery.recentAllowed("/storage/emulated/0/DCIM/.nomedia"), "");
        check("Android/data", !MediaStoreQuery.recentAllowed("/storage/emulated/0/Android/data/com.a/f.bin"), "");
        check("Android/obb", !MediaStoreQuery.recentAllowed("/storage/emulated/0/Android/obb/com.a/g.obb"), "");
        check("Android/media 는 넣는다 (앱이 만든 사진)",
                MediaStoreQuery.recentAllowed("/storage/emulated/0/Android/media/com.kakao/a.jpg"), "");
        check("LOST.DIR", !MediaStoreQuery.recentAllowed("/storage/emulated/0/LOST.DIR/1234"), "");
        check("이름에 Android 가 들어가도 폴더가 아니면 통과",
                MediaStoreQuery.recentAllowed("/storage/emulated/0/Download/Android_정리.zip"), "");
        check("빈 경로·null", !MediaStoreQuery.recentAllowed("") && !MediaStoreQuery.recentAllowed(null), "");

        System.out.println("[경로 쪼개기]");
        check("부모 — /a/b/c.jpg", "/a/b".equals(MediaStoreQuery.parentOf("/a/b/c.jpg")),
                MediaStoreQuery.parentOf("/a/b/c.jpg"));
        check("부모 — 끝에 / 가 붙으면 그 폴더의 부모", "/a".equals(MediaStoreQuery.parentOf("/a/b/")),
                MediaStoreQuery.parentOf("/a/b/"));
        check("부모 — 저장소 맨 위 파일은 \"\"", "".equals(MediaStoreQuery.parentOf("/사진.jpg")),
                MediaStoreQuery.parentOf("/사진.jpg"));
        check("부모 — 한 단계(/a)는 \"\"", "".equals(MediaStoreQuery.parentOf("/a")),
                MediaStoreQuery.parentOf("/a"));
        check("부모 — / 는 \"\"", "".equals(MediaStoreQuery.parentOf("/")), MediaStoreQuery.parentOf("/"));
        check("부모 — 빈 문자열", "".equals(MediaStoreQuery.parentOf("")), MediaStoreQuery.parentOf(""));
        check("부모 — null", "".equals(MediaStoreQuery.parentOf(null)), "");
        check("이름 — /a/b/c.jpg", "c.jpg".equals(MediaStoreQuery.nameOf("/a/b/c.jpg")),
                MediaStoreQuery.nameOf("/a/b/c.jpg"));
        check("이름 — /a/b/", "b".equals(MediaStoreQuery.nameOf("/a/b/")), MediaStoreQuery.nameOf("/a/b/"));
        check("이름 — 이름만", "c.jpg".equals(MediaStoreQuery.nameOf("c.jpg")), MediaStoreQuery.nameOf("c.jpg"));

        System.out.println("[파일 목록 — 최신순]");
        ArrayList<MediaStoreQuery.Entry> raw = new ArrayList<MediaStoreQuery.Entry>();
        raw.add(entry("/storage/emulated/0/DCIM/Camera/옛 사진.png", "옛 사진.png", 10, 100));
        raw.add(entry("/storage/emulated/0/DCIM/Camera/새 사진.jpg", "", 20, 900));
        raw.add(entry("/storage/emulated/0/Pictures/여행.heic", "여행.heic", 30, 400));
        raw.add(entry("/storage/emulated/0/Pictures/가족.webp", "가족.webp", 40, 300));
        ArrayList<MediaStoreQuery.Entry> files = MediaStoreQuery.fileRows(raw);
        check("최신순 4개", files.size() == 4, "" + files.size());
        check("순서 = 900·400·300·100", "새 사진.jpg,여행.heic,가족.webp,옛 사진.png".equals(names(files)),
                names(files));
        check("이름이 비면 경로에서 채운다", "새 사진.jpg".equals(files.get(0).name), files.get(0).name);
        check("경로 그대로", "/storage/emulated/0/DCIM/Camera/새 사진.jpg".equals(files.get(0).path),
                files.get(0).path);
        check("크기 그대로", files.get(0).size == 20 && files.get(3).size == 10, "");
        check("확장자 소문자", "png".equals(files.get(3).ext()), files.get(3).ext());
        check("heic 확장자", "heic".equals(files.get(1).ext()), files.get(1).ext());

        System.out.println("[파일 목록 — 같은 시각은 이름순, 같은 경로는 하나]");
        ArrayList<MediaStoreQuery.Entry> tie = new ArrayList<MediaStoreQuery.Entry>();
        tie.add(entry("/a/b.jpg", "b.jpg", 1, 500));
        tie.add(entry("/a/a.jpg", "a.jpg", 1, 500));
        tie.add(entry("/a/b.jpg", "b.jpg", 1, 500));   // 같은 경로 두 번
        tie.add(entry("", "", 0, 999));                  // 경로 없는 줄은 버린다
        tie.add(entry(null, null, -1, -1));              // null 경로도 버린다
        ArrayList<MediaStoreQuery.Entry> tieRows = MediaStoreQuery.fileRows(tie);
        check("2개", tieRows.size() == 2, "" + tieRows.size());
        check("같은 시각은 이름순", "a.jpg,b.jpg".equals(names(tieRows)), names(tieRows));
        MediaStoreQuery.Entry neg = new MediaStoreQuery.Entry("/a/neg.jpg", null, -5, -7);
        check("음수 크기·시각은 0", neg.size == 0 && neg.mtime == 0, neg.size + "/" + neg.mtime);
        check("이름이 null 이면 경로에서", "neg.jpg".equals(neg.name), neg.name);

        System.out.println("[파일 목록 — 100,000개에서 끊는다]");
        ArrayList<MediaStoreQuery.Entry> many = new ArrayList<MediaStoreQuery.Entry>();
        for (int i = 0; i < 100_005; i++) {
            many.add(entry("/p/" + i + ".jpg", i + ".jpg", 1, i));
        }
        ArrayList<MediaStoreQuery.Entry> cut = MediaStoreQuery.fileRows(many);
        check("100,000개", cut.size() == MediaStoreQuery.MAX_FILES, "" + cut.size());
        check("끊겨도 최신 것부터", "100004.jpg".equals(cut.get(0).name), cut.get(0).name);
        check("맨 끝은 5.jpg", "5.jpg".equals(cut.get(cut.size() - 1).name), cut.get(cut.size() - 1).name);

        System.out.println("[폴더 목록 — 폴더 안 가장 최신 파일 순]");
        String root = "/storage/emulated/0";
        ArrayList<MediaStoreQuery.Entry> fraw = new ArrayList<MediaStoreQuery.Entry>();
        fraw.add(entry(root + "/DCIM/Camera/a.jpg", "a.jpg", 1, 40));
        fraw.add(entry(root + "/DCIM/Camera/b.jpg", "b.jpg", 1, 30));
        fraw.add(entry(root + "/Pictures/여행/c.jpg", "c.jpg", 1, 10));
        fraw.add(entry(root + "/Pictures/여행/d.jpg", "d.jpg", 1, 90));
        fraw.add(entry(root + "/Download/e.jpg", "e.jpg", 1, 50));
        fraw.add(entry(root + "/맨 위 사진.jpg", "맨 위 사진.jpg", 1, 999));  // 저장소 맨 위 → 폴더 목록에서 뺀다
        ArrayList<MediaStoreQuery.Folder> folders = MediaStoreQuery.folderRows(fraw, root);
        check("폴더 3개", folders.size() == 3, folderNames(folders));
        check("순서 = 여행(90)·Download(50)·Camera(40)",
                "여행:2,Download:1,Camera:2".equals(folderNames(folders)), folderNames(folders));
        check("폴더 경로", (root + "/Pictures/여행").equals(folders.get(0).path), folders.get(0).path);
        check("폴더 이름", "여행".equals(folders.get(0).name), folders.get(0).name);

        System.out.println("[폴더 목록 — 같은 폴더는 하나로, 2,000개에서 끊는다]");
        ArrayList<MediaStoreQuery.Entry> same = new ArrayList<MediaStoreQuery.Entry>();
        same.add(entry("/r/한폴더/a.jpg", "a.jpg", 1, 10));
        same.add(entry("/r/한폴더/b.jpg", "b.jpg", 1, 20));
        same.add(entry("/r/한폴더/c.jpg", "c.jpg", 1, 5));
        ArrayList<MediaStoreQuery.Folder> one = MediaStoreQuery.folderRows(same, "/r");
        check("한 폴더", one.size() == 1, folderNames(one));
        check("파일 3개", one.get(0).count == 3, "" + one.get(0).count);
        check("가장 최신 20", one.get(0).mtime == 20, "" + one.get(0).mtime);

        ArrayList<MediaStoreQuery.Entry> fMany = new ArrayList<MediaStoreQuery.Entry>();
        for (int i = 0; i < 2_005; i++) {
            fMany.add(entry("/r/f" + i + "/a.jpg", "a.jpg", 1, i));
        }
        ArrayList<MediaStoreQuery.Folder> fCut = MediaStoreQuery.folderRows(fMany, "/r");
        check("2,000개", fCut.size() == MediaStoreQuery.MAX_FOLDERS, "" + fCut.size());
        check("끊겨도 최신 폴더부터", "f2004".equals(fCut.get(0).name), fCut.get(0).name);

        System.out.println("[최근폴더 — 파일이 바뀐 최신 폴더 순 (v1.0.26)]");
        ArrayList<MediaStoreQuery.Entry> rraw = new ArrayList<MediaStoreQuery.Entry>();
        rraw.add(entry(root + "/DCIM/Camera/new.jpg", "new.jpg", 10, 900));
        rraw.add(entry(root + "/Download/보고서.pdf", "보고서.pdf", 10, 800));
        rraw.add(entry(root + "/DCIM/Camera/old.jpg", "old.jpg", 10, 100));
        rraw.add(entry(root + "/Android/data/com.a/cache.bin", "cache.bin", 10, 999));   // 앱 내부 → 뺀다
        rraw.add(entry(root + "/.thumbnails/t.jpg", "t.jpg", 10, 998));                 // 숨김 → 뺀다
        rraw.add(entry(root + "/LOST.DIR/123", "123", 10, 997));                        // 휴지통 → 뺀다
        rraw.add(entry(root + "/맨 위.txt", "맨 위.txt", 10, 996));                      // 저장소 맨 위 → 뺀다
        rraw.add(entry(root + "/Music/a.mp3", "a.mp3", 10, 500));
        ArrayList<MediaStoreQuery.Folder> rec = MediaStoreQuery.recentFolderRows(rraw, root);
        check("최근폴더 — 걸러 낸 3곳을 빼고 3개", rec.size() == 3, folderNames(rec));
        check("최근폴더 — 최신 파일이 든 폴더부터 (Camera 900 · Download 800 · Music 500)",
                "Camera:2,Download:1,Music:1".equals(folderNames(rec)), folderNames(rec));
        check("최근폴더 — 폴더 경로·이름",
                (root + "/DCIM/Camera").equals(rec.get(0).path) && "Camera".equals(rec.get(0).name),
                rec.get(0).path);
        check("최근폴더 — 폴더 시각 = 폴더 안 가장 최신 파일", rec.get(0).mtime == 900, "" + rec.get(0).mtime);
        check("최근폴더 — Android/data·숨김·LOST.DIR 는 없다",
                !folderNames(rec).contains("data") && !folderNames(rec).contains("thumbnails")
                        && !folderNames(rec).contains("LOST"), folderNames(rec));
        check("최근폴더 — 빈 목록·null 도 안전",
                MediaStoreQuery.recentFolderRows(null, root).isEmpty()
                        && MediaStoreQuery.recentFolderRows(new ArrayList<MediaStoreQuery.Entry>(), root).isEmpty(), "");

        System.out.println();
        System.out.println("MediaStoreQuery: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
