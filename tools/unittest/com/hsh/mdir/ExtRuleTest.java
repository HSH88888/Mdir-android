package com.hsh.mdir;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ExtRule 단위 시험 — v1.0.7 외장 메모리(SAF) 순수 규칙.
 *
 * 검사하는 것:
 *   · 볼륨 ID 모양("1A2B-3C4D")과 내장/외장 경로 구분 — [외장] 단추의 켜짐 표시와 열기가 여기에 달렸다
 *   · 어느 볼륨 안인지 가장 깊은 볼륨으로 고르는가
 *   · 폴더 접근 URI 를 "1A2B-3C4D:Download" 처럼 읽기 쉽게 바꾸는가
 *   · SAF 목록 정렬 — ".." 맨 위, 폴더 먼저, 이름·크기·날짜·확장자 오름/내림
 */
public class ExtRuleTest {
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

    static Panel.Row row(String name, boolean dir, long size, long mtime, String ext) {
        Panel.Row r = new Panel.Row();
        r.name = name;
        r.isDir = dir;
        r.size = size;
        r.mtime = mtime;
        r.ext = ext;
        r.fullPath = "/storage/1A2B-3C4D/" + name;
        return r;
    }

    static Panel.Row parent() {
        Panel.Row r = new Panel.Row();
        r.name = "..";
        r.isDir = true;
        r.parent = true;
        return r;
    }

    static String names(List<Panel.Row> rows) {
        StringBuilder b = new StringBuilder();
        for (Panel.Row r : rows) {
            if (b.length() > 0) b.append(',');
            b.append(r.name);
        }
        return b.toString();
    }

    static List<Panel.Row> sample() {
        ArrayList<Panel.Row> rows = new ArrayList<>();
        rows.add(row("video.mp4", false, 900, 300, "mp4"));
        rows.add(row("b폴더", true, 0, 100, ""));
        rows.add(parent());
        rows.add(row("a폴더", true, 0, 200, ""));
        rows.add(row("note.txt", false, 10, 100, "txt"));
        rows.add(row("archive.zip", false, 500, 200, "zip"));
        return rows;
    }

    public static void main(String[] args) {
        System.out.println("[볼륨 ID 모양]");
        check("1A2B-3C4D 는 볼륨 ID", ExtRule.looksLikeVolumeId("1A2B-3C4D"), "");
        check("소문자도 볼륨 ID", ExtRule.looksLikeVolumeId("1a2b-3c4d"), "");
        check("숫자만도 볼륨 ID", ExtRule.looksLikeVolumeId("1234-5678"), "");
        check("emulated 는 아님", !ExtRule.looksLikeVolumeId("emulated"), "");
        check("붙임표 없으면 아님", !ExtRule.looksLikeVolumeId("1A2B3C4D"), "");
        check("길이가 틀리면 아님", !ExtRule.looksLikeVolumeId("1A2B-3C4"), "");
        check("16진이 아니면 아님", !ExtRule.looksLikeVolumeId("1A2B-3C4G"), "");
        check("null 은 아님", !ExtRule.looksLikeVolumeId(null), "");
        check("설명이 없으면 이름을 만든다", ExtRule.fallbackLabel("1A2B-3C4D").contains("1A2B-3C4D"),
                ExtRule.fallbackLabel("1A2B-3C4D"));

        System.out.println("[내장 / 외장 경로]");
        check("SD카드 뿌리", ExtRule.isExternalPath("/storage/1A2B-3C4D"), "");
        check("SD카드 안 폴더", ExtRule.isExternalPath("/storage/1A2B-3C4D/DCIM/사진.jpg"), "");
        check("USB 메모리", ExtRule.isExternalPath("/storage/2B3C-4D5E"), "");
        check("내장 뿌리는 외장 아님", !ExtRule.isExternalPath("/storage/emulated/0"), "");
        check("내장 안 폴더도 아님", !ExtRule.isExternalPath("/storage/emulated/0/Download"), "");
        check("/storage/self 도 아님", !ExtRule.isExternalPath("/storage/self/primary"), "");
        check("암호화 내장도 아님", !ExtRule.isExternalPath("/storage/enc_emulated/0"), "");
        check("/storage 뿌리는 아님", !ExtRule.isExternalPath("/storage"), "");
        check("/storage/ 도 아님", !ExtRule.isExternalPath("/storage/"), "");
        check("다른 곳은 아님", !ExtRule.isExternalPath("/data/data/com.hsh.mdir"), "");
        check("null 은 아님", !ExtRule.isExternalPath(null), "");

        System.out.println("[어느 볼륨 안인가]");
        List<String> vols = Arrays.asList("/storage/1A2B-3C4D", "/storage/2B3C-4D5E/");
        check("SD카드 안", "/storage/1A2B-3C4D".equals(
                ExtRule.volumeOf("/storage/1A2B-3C4D/Music/a.mp3", vols)), "");
        check("끝에 / 가 붙은 볼륨도 맞춘다", "/storage/2B3C-4D5E".equals(
                ExtRule.volumeOf("/storage/2B3C-4D5E/x", vols)), "");
        check("뿌리 자체도 맞춘다", "/storage/1A2B-3C4D".equals(
                ExtRule.volumeOf("/storage/1A2B-3C4D", vols)), "");
        check("내장은 어느 볼륨도 아님", ExtRule.volumeOf("/storage/emulated/0/DCIM", vols) == null, "");
        check("비슷한 이름은 아님", ExtRule.volumeOf("/storage/1A2B-3C4D-OLD/x", vols) == null, "");

        System.out.println("[폴더 접근 URI → 이름]");
        check("SD카드 트리",
                "1A2B-3C4D:Download".equals(ExtRule.treeLabel(
                        "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ADownload")),
                ExtRule.treeLabel("content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ADownload"));
        check("내장 트리는 내장: 으로",
                "내장:DCIM".equals(ExtRule.treeLabel(
                        "content://com.android.externalstorage.documents/tree/primary%3ADCIM")),
                ExtRule.treeLabel("content://com.android.externalstorage.documents/tree/primary%3ADCIM"));
        check("트리 뿌리만 있으면 볼륨 이름",
                "1A2B-3C4D".equals(ExtRule.treeLabel(
                        "content://com.android.externalstorage.documents/tree/1A2B-3C4D")),
                ExtRule.treeLabel("content://com.android.externalstorage.documents/tree/1A2B-3C4D"));
        check("null 은 기본 이름", "외장 메모리".equals(ExtRule.treeLabel(null)), ExtRule.treeLabel(null));
        check("%20 도 푼다", "1A2B-3C4D:my docs".equals(ExtRule.treeLabel(
                "content://x/tree/1A2B-3C4D%3Amy%20docs")),
                ExtRule.treeLabel("content://x/tree/1A2B-3C4D%3Amy%20docs"));

        System.out.println("[SAF 목록 정렬 — 이름]");
        List<Panel.Row> a = sample();
        ExtRule.sort(a, ExtRule.SORT_NAME, false);
        check("이름 오름: .. 폴더 먼저 이름순", "..,a폴더,b폴더,archive.zip,note.txt,video.mp4".equals(names(a)),
                names(a));
        List<Panel.Row> d = sample();
        ExtRule.sort(d, ExtRule.SORT_NAME, true);
        check("이름 내림: .. 은 맨 위, 폴더 먼저", "..,b폴더,a폴더,video.mp4,note.txt,archive.zip".equals(names(d)),
                names(d));

        System.out.println("[SAF 목록 정렬 — 크기·날짜·확장자]");
        List<Panel.Row> s = sample();
        ExtRule.sort(s, ExtRule.SORT_SIZE, false);
        check("크기 오름: 폴더 다음 작은 파일부터",
                "..,a폴더,b폴더,note.txt,archive.zip,video.mp4".equals(names(s)), names(s));
        List<Panel.Row> t = sample();
        ExtRule.sort(t, ExtRule.SORT_TIME, true);
        check("날짜 내림: 폴더 먼저(최근 폴더부터), 파일은 최근부터",
                "..,a폴더,b폴더,video.mp4,archive.zip,note.txt".equals(names(t)), names(t));
        List<Panel.Row> e = sample();
        ExtRule.sort(e, ExtRule.SORT_EXT, false);
        check("확장자 오름: 폴더 다음 mp4, txt, zip",
                "..,a폴더,b폴더,video.mp4,note.txt,archive.zip".equals(names(e)), names(e));

        List<Panel.Row> empty = new ArrayList<>();
        ExtRule.sort(empty, ExtRule.SORT_NAME, false);
        check("빈 목록도 견딘다", empty.isEmpty(), "");
        List<Panel.Row> one = new ArrayList<>();
        one.add(parent());
        ExtRule.sort(one, ExtRule.SORT_NAME, false);
        check("한 개도 견딘다", one.size() == 1 && one.get(0).parent, "");

        System.out.println();
        System.out.println("ExtRule: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
