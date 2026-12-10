import com.hsh.mdir.MdirCore;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 호스트(JVM)에서 libmdir.so 를 실제로 불러 JNI 다리와 엔진을 함께 시험한다.
 * Android 기기 없이도 Java↔Rust 경계(문자열, 배열, JSON)를 검증할 수 있다.
 */
public class JniTest {

    static int pass = 0;
    static int fail = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) {
            pass++;
            System.out.println("  OK   " + name);
        } else {
            fail++;
            System.out.println("  FAIL " + name + "  " + detail);
        }
    }

    static File tmp;

    public static void main(String[] args) throws Exception {
        tmp = Files.createTempDirectory("mdir-jni").toFile();
        System.out.println("임시폴더: " + tmp);

        System.out.println("[1] version");
        String v = MdirCore.version();
        check("version == 1.0.11", "1.0.11".equals(v), v);

        System.out.println("[2] list");
        File a = new File(tmp, "한글 폴더");
        check("mkdir", a.mkdir(), "");
        write(new File(a, "보고서.txt"), "첫 줄\n둘째 줄\n".getBytes(StandardCharsets.UTF_8));
        write(new File(a, "사진.jpg"), new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 1, 2});
        new File(a, "하위").mkdir();
        write(new File(tmp, ".숨김.txt"), "x".getBytes(StandardCharsets.UTF_8));

        String json = MdirCore.list(tmp.getAbsolutePath(), MdirCore.SORT_NAME, false, false);
        check("list ok", json.contains("\"ok\":true"), json);
        check("list has ..", json.contains("\"n\":\"..\""), json);
        check("list korean", json.contains("한글 폴더"), json);
        check("hidden excluded", !json.contains(".숨김"), json);
        String jsonH = MdirCore.list(tmp.getAbsolutePath(), MdirCore.SORT_NAME, false, true);
        check("hidden included", jsonH.contains(".숨김"), jsonH);
        write(new File(tmp, "z.txt"), "z".getBytes(StandardCharsets.UTF_8));
        String json2 = MdirCore.list(tmp.getAbsolutePath(), MdirCore.SORT_NAME, false, false);
        check("dir before file", json2.indexOf("한글 폴더") < json2.indexOf("z.txt"), json2);

        String bad = MdirCore.list("/no/such/dir", MdirCore.SORT_NAME, false, false);
        check("list error json", bad.contains("\"ok\":false") && bad.contains("\"err\""), bad);

        System.out.println("[3] readText");
        String t = MdirCore.readText(new File(a, "보고서.txt").getAbsolutePath(), 65536);
        check("readText korean", t.contains("첫 줄") && t.contains("\\n"), t);
        check("readText lines", t.contains("\"lines\":3"), t);
        String bin = MdirCore.readText(new File(a, "사진.jpg").getAbsolutePath(), 65536);
        check("binary flag", bin.contains("\"binary\":true"), bin);

        System.out.println("[4] copy / move");
        File dst = new File(tmp, "도착");
        check("mkdir dst", dst.mkdir(), "");
        String cp = MdirCore.copy(new String[]{a.getAbsolutePath()},
                dst.getAbsolutePath(), true);
        check("copy ok", cp.contains("\"ok\":true") && cp.contains("\"done\":1"), cp);
        check("copied korean file",
                new File(dst, "한글 폴더/보고서.txt").exists(), cp);

        File single = new File(tmp, "하나.txt");
        write(single, "1".getBytes(StandardCharsets.UTF_8));
        String mv = MdirCore.moveItems(new String[]{single.getAbsolutePath()},
                dst.getAbsolutePath(), true);
        check("move ok", mv.contains("\"done\":1"), mv);
        check("move removed src", !single.exists(), mv);
        check("move arrived", new File(dst, "하나.txt").exists(), mv);

        System.out.println("[5] rename / mkdir / delete");
        String rn = MdirCore.renameItem(new File(dst, "하나.txt").getAbsolutePath(), "둘.txt");
        check("rename ok", rn.contains("\"ok\":true") && rn.contains("둘.txt"), rn);
        String md = MdirCore.makeDir(tmp.getAbsolutePath(), "새 폴더");
        check("mkdir ok", md.contains("\"ok\":true"), md);
        String md2 = MdirCore.makeDir(tmp.getAbsolutePath(), "새 폴더");
        check("mkdir dup fails", md2.contains("\"ok\":false"), md2);

        String del = MdirCore.deleteItems(new String[]{dst.getAbsolutePath()});
        check("delete ok", del.contains("\"done\":1") && !dst.exists(), del);
        String delRoot = MdirCore.deleteItems(new String[]{"/"});
        check("delete / refused", delRoot.contains("\"done\":0"), delRoot);

        System.out.println("[6] search");
        String se = MdirCore.searchFiles(tmp.getAbsolutePath(), "*.txt", 100, false);
        check("search finds txt", se.contains("보고서.txt"), se);
        check("search root echo", se.contains("\"ok\":true"), se);

        System.out.println("[7] zip");
        File zdir = new File(tmp, "묶음");
        check("mkdir zdir", zdir.mkdir(), "");
        write(new File(zdir, "가.txt"), "가나다".getBytes(StandardCharsets.UTF_8));
        File zpath = new File(tmp, "묶음.zip");
        String zc = MdirCore.zipCreate(new String[]{zdir.getAbsolutePath()},
                tmp.getAbsolutePath(), zpath.getAbsolutePath(), 540);
        check("zip create", zc.contains("\"ok\":true") && zpath.exists(), zc);
        String zl = MdirCore.zipList(zpath.getAbsolutePath());
        check("zip list", zl.contains("묶음/가.txt"), zl);
        File zout = new File(tmp, "풀기");
        String ze = MdirCore.zipExtract(zpath.getAbsolutePath(), zout.getAbsolutePath());
        check("zip extract", ze.contains("\"ok\":true") && ze.contains("\"items\":1"), ze);
        check("zip content",
                new File(zout, "묶음/가.txt").exists(), ze);

        System.out.println("[8] 다중 선택(배열) 처리");
        File m1 = new File(tmp, "m1.txt");
        File m2 = new File(tmp, "m2.txt");
        write(m1, "a".getBytes(StandardCharsets.UTF_8));
        write(m2, "b".getBytes(StandardCharsets.UTF_8));
        File mdir = new File(tmp, "모음");
        check("mkdir 모음", mdir.mkdir(), "");
        String many = MdirCore.copy(new String[]{m1.getAbsolutePath(), m2.getAbsolutePath()},
                mdir.getAbsolutePath(), true);
        check("multi copy 2", many.contains("\"done\":2"), many);

        System.out.println("[9] recentFiles (최근 파일)");
        File rdir = new File(tmp, "최근");
        check("mkdir 최근", rdir.mkdir(), "");
        File newF = new File(rdir, "새파일.txt");
        File oldF = new File(rdir, "옛파일.txt");
        write(newF, "new".getBytes(StandardCharsets.UTF_8));
        write(oldF, "old".getBytes(StandardCharsets.UTF_8));
        Files.setLastModifiedTime(newF.toPath(),
                java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 60_000L));
        Files.setLastModifiedTime(oldF.toPath(),
                java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - 2L * 86_400_000L));
        File sysDir = new File(tmp, "Android/data/com.example");
        check("mkdir Android/data", sysDir.mkdirs(), "");
        write(new File(sysDir, "cache.bin"), "c".getBytes(StandardCharsets.UTF_8));
        String rec = MdirCore.recentFiles(tmp.getAbsolutePath(), 60);
        check("recent ok", rec.contains("\"ok\":true") && rec.contains("\"count\":"), rec);
        check("recent newest first",
                rec.indexOf("새파일.txt") > 0 && rec.indexOf("옛파일.txt") > 0
                        && rec.indexOf("새파일.txt") < rec.indexOf("옛파일.txt"), rec);
        check("recent skips Android/data", !rec.contains("cache.bin"), rec);
        String rec1 = MdirCore.recentFiles(tmp.getAbsolutePath(), 1);
        check("recent max 1", rec1.contains("\"count\":1"), rec1);
        String recBad = MdirCore.recentFiles("/no/such/dir", 60);
        check("recent bad root", recBad.contains("\"ok\":false"), recBad);

        System.out.println("[10] gallery (사진 넘기기 — v1.0.8)");
        File gdir = new File(tmp, "갤러리");
        check("mkdir 갤러리", gdir.mkdir(), "");
        String[] names = {"001.png", "메모.txt", "002.jpg", "하위", "003.JPEG", "압축.zip", "004.gif"};
        String[] gpaths = new String[names.length];
        boolean[] gdirs = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            gpaths[i] = new File(gdir, names[i]).getAbsolutePath();
            gdirs[i] = "하위".equals(names[i]);
            if (!gdirs[i]) write(new File(gdir, names[i]), new byte[]{1, 2, 3});
        }
        String gal = MdirCore.gallery(gpaths, gdirs, gpaths[4]);
        check("gallery ok", gal.contains("\"ok\":true"), gal);
        check("gallery only images", gal.contains("001.png") && gal.contains("003.JPEG")
                && !gal.contains("메모.txt") && !gal.contains("압축.zip"), gal);
        check("gallery skips dir", !gal.contains("하위"), gal);
        check("gallery index 2", gal.contains("\"index\":2"), gal);
        check("gallery count 4", gal.contains("\"count\":4"), gal);
        check("gallery prev 1", gal.contains("\"prev\":1"), gal);
        check("gallery next 3", gal.contains("\"next\":3"), gal);
        String galFirst = MdirCore.gallery(gpaths, gdirs, gpaths[0]);
        check("gallery first — prev null", galFirst.contains("\"index\":0")
                && galFirst.contains("\"prev\":null"), galFirst);
        String galLast = MdirCore.gallery(gpaths, gdirs, gpaths[6]);
        check("gallery last — next null", galLast.contains("\"index\":3")
                && galLast.contains("\"next\":null"), galLast);
        String galMiss = MdirCore.gallery(gpaths, gdirs, gpaths[1]);
        check("gallery non-image current → index -1", galMiss.contains("\"index\":-1"), galMiss);
        String galEmpty = MdirCore.gallery(new String[0], new boolean[0], "/x/none.jpg");
        check("gallery empty", galEmpty.contains("\"ok\":true") && galEmpty.contains("\"count\":0"),
                galEmpty);

        System.out.println("[11] photoRotation (사진 자동맞춤 — v1.0.10)");
        String land = MdirCore.photoRotation(1920, 1080, 1080, 1920);
        check("가로 사진 + 세로 화면 → deg 90", land.contains("\"deg\":90"), land);
        check("가로 사진 + 세로 화면 → ok", land.contains("\"ok\":true"), land);
        check("fill0 / fill90 함께", land.contains("\"fill0\"") && land.contains("\"fill90\""), land);
        String port = MdirCore.photoRotation(1080, 1920, 1080, 1920);
        check("세로 사진 + 세로 화면 → deg 0", port.contains("\"deg\":0"), port);
        String wide = MdirCore.photoRotation(1920, 1080, 2400, 1080);
        check("가로 사진 + 가로 화면 → deg 0", wide.contains("\"deg\":0"), wide);
        String sq = MdirCore.photoRotation(1000, 1000, 800, 600);
        check("정사각형 → deg 0 (돌리지 않음)", sq.contains("\"deg\":0"), sq);
        String zero = MdirCore.photoRotation(0, 0, 100, 100);
        check("크기 0 → 실패 JSON", zero.contains("\"ok\":false") && zero.contains("\"err\""), zero);
        String neg = MdirCore.photoRotation(-5, -5, 100, 100);
        check("음수도 실패 JSON (panic 없음)", neg.contains("\"ok\":false"), neg);

        System.out.println();
        System.out.println("결과: " + pass + " 통과, " + fail + " 실패");
        if (fail > 0) System.exit(1);
    }

    static void write(File f, byte[] data) throws Exception {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(data);
        } finally {
            o.close();
        }
    }
}
