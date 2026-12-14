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
        check("version == 1.0.29", "1.0.29".equals(v), v);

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

        System.out.println("[11b] photoInfoFit ([파일 정보] 자르지 않는 맞춤 — v1.0.24)");
        String info = MdirCore.photoInfoFit(1920, 1080, 250, 400);
        check("세로 창 + 가로 사진 → deg 90", info.contains("\"deg\":90"), info);
        check("표시 크기 225×400", info.contains("\"dw\":225") && info.contains("\"dh\":400"), info);
        check("k·k0·k90 함께", info.contains("\"k\":") && info.contains("\"k0\":")
                && info.contains("\"k90\":"), info);
        check("넓은 면적 비교 area0·area90", info.contains("\"area0\":35250")
                && info.contains("\"area90\":90000"), info);
        String infoWide = MdirCore.photoInfoFit(1920, 1080, 600, 400);
        check("창을 넓히면 → deg 0", infoWide.contains("\"deg\":0"), infoWide);
        check("넓은 창 표시 크기 600×338", infoWide.contains("\"dw\":600")
                && infoWide.contains("\"dh\":338"), infoWide);
        String infoPort = MdirCore.photoInfoFit(1080, 1920, 250, 400);
        check("세로 사진 → deg 0", infoPort.contains("\"deg\":0"), infoPort);
        String infoZero = MdirCore.photoInfoFit(0, 0, 100, 100);
        check("크기 0 → 실패 JSON", infoZero.contains("\"ok\":false")
                && infoZero.contains("\"err\""), infoZero);
        String infoNeg = MdirCore.photoInfoFit(-1, 1080, 100, 100);
        check("음수도 실패 JSON (panic 없음)", infoNeg.contains("\"ok\":false"), infoNeg);

        System.out.println("[12] mediaFiles / mediaFolders (사진·음악·영상 — v1.0.12)");
        File media = new File(tmp, "media");
        new File(media, "DCIM/Camera").mkdirs();
        new File(media, "Music").mkdirs();
        new File(media, "Movies").mkdirs();
        new File(media, "Android/data/com.example").mkdirs();
        new File(media, ".숨김").mkdirs();
        write(new File(media, "DCIM/Camera/예전.PNG"), new byte[]{4});
        Thread.sleep(1100);
        write(new File(media, "DCIM/Camera/최신.jpg"), new byte[]{1, 2, 3});
        write(new File(media, "Music/노래.mp3"), new byte[]{5});
        write(new File(media, "Music/앨범.flac"), new byte[]{6});
        write(new File(media, "Movies/영상.mp4"), new byte[]{7});
        write(new File(media, "Android/data/com.example/cache.jpg"), new byte[]{8});
        write(new File(media, ".숨김/숨은.jpg"), new byte[]{9});
        write(new File(media, "DCIM/Camera/메모.txt"), new byte[]{10});

        String photos = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_PHOTO, 50, false);
        check("mediaFiles 사진 ok", photos.contains("\"ok\":true"), photos);
        check("mediaFiles kind photo", photos.contains("\"kind\":\"photo\""), photos);
        check("mediaFiles folders=false", photos.contains("\"folders\":false"), photos);
        check("사진 2개만 (숨김·Android/data·다른 종류 제외)",
                photos.contains("\"count\":2"), photos);
        check("사진 최신순 — 최신이 앞",
                photos.indexOf("최신.jpg") < photos.indexOf("예전.PNG"), photos);
        check("사진 확장자 소문자", photos.contains("\"x\":\"png\""), photos);
        check("Android/data 사진 제외", !photos.contains("cache.jpg"), photos);
        check("숨김 폴더 사진 제외", !photos.contains("숨은.jpg"), photos);
        check("텍스트 제외", !photos.contains("메모.txt"), photos);

        String audios = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_AUDIO, 50, false);
        check("음악 2개", audios.contains("\"count\":2") && audios.contains("노래.mp3")
                && audios.contains("앨범.flac"), audios);
        check("음악 kind audio", audios.contains("\"kind\":\"audio\""), audios);

        String videos = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_VIDEO, 50, false);
        check("영상 1개", videos.contains("\"count\":1") && videos.contains("영상.mp4"), videos);

        String hidden = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_PHOTO, 50, true);
        check("숨김 보기 — 숨은.jpg 포함", hidden.contains("숨은.jpg"), hidden);
        check("숨김 보기에도 Android/data 는 제외", !hidden.contains("cache.jpg"), hidden);

        String capped = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_PHOTO, 1, false);
        check("max 로 끊기", capped.contains("\"count\":1"), capped);

        String folders = MdirCore.mediaFolders(media.getAbsolutePath(), MdirCore.KIND_PHOTO, 50, false);
        check("mediaFolders ok", folders.contains("\"ok\":true"), folders);
        check("mediaFolders folders=true", folders.contains("\"folders\":true"), folders);
        check("mediaFolders d:true", folders.contains("\"d\":true"), folders);
        check("사진 든 폴더 1개 (Camera)", folders.contains("\"count\":1")
                && folders.contains("Camera") && !folders.contains("Music"), folders);
        check("폴더 안 사진 수 c", folders.contains("\"c\":2"), folders);

        String af = MdirCore.mediaFolders(media.getAbsolutePath(), MdirCore.KIND_AUDIO, 50, false);
        check("음악 폴더 = Music", af.contains("Music") && af.contains("\"c\":2"), af);

        String vf = MdirCore.mediaFolders(media.getAbsolutePath(), MdirCore.KIND_VIDEO, 50, false);
        check("영상 폴더 = Movies", vf.contains("Movies"), vf);

        String badKind = MdirCore.mediaFiles(media.getAbsolutePath(), 9, 50, false);
        check("모르는 종류 → 오류 JSON", badKind.contains("\"ok\":false") && badKind.contains("\"err\""),
                badKind);
        String badKind2 = MdirCore.mediaFolders(media.getAbsolutePath(), -1, 50, false);
        check("모르는 종류(폴더) → 오류 JSON", badKind2.contains("\"ok\":false"), badKind2);
        String noRoot = MdirCore.mediaFiles("/no/such/dir", MdirCore.KIND_PHOTO, 50, false);
        check("없는 폴더 → 오류 JSON", noRoot.contains("\"ok\":false"), noRoot);
        String zeroMax = MdirCore.mediaFiles(media.getAbsolutePath(), MdirCore.KIND_PHOTO, 0, false);
        check("max 0 이면 기본값(500)으로 — 오류 아님", zeroMax.contains("\"ok\":true"), zeroMax);

        System.out.println("[13] interpretBrain / brainSearch (🎤 말로 찾기 — v1.0.15)");
        // 2026-12-13 16:27:56 KST
        long now = 1_797_146_876L;
        String p1 = MdirCore.interpretBrain("사진 파일만 검색해줘", now);
        check("사진 파일만 → media_files", p1.contains("\"action\":\"media_files\""), p1);
        check("사진 파일만 → kind photo", p1.contains("\"kind\":\"photo\""), p1);

        String p2 = MdirCore.interpretBrain("2000년대 동영상 파일만 찾아줘", now);
        check("2000년대 동영상 → smart_search", p2.contains("\"action\":\"smart_search\""), p2);
        check("2000년대 동영상 → kind video", p2.contains("\"kind\":\"video\""), p2);
        check("2000년대 시작 = 946652400", p2.contains("\"from\":946652400"), p2);
        check("2000년대 끝 = 1262271600", p2.contains("\"to\":1262271600"), p2);

        String p3 = MdirCore.interpretBrain("동영상 파일만 재생해줘", now);
        check("동영상 재생 → play_latest", p3.contains("\"action\":\"play_latest\""), p3);
        check("동영상 재생 → play true", p3.contains("\"play\":true"), p3);

        String p4 = MdirCore.interpretBrain("다운로드 열어줘", now);
        check("다운로드 열어줘 → open_dir", p4.contains("\"action\":\"open_dir\""), p4);
        check("다운로드 열어줘 → dir download", p4.contains("\"dir\":\"download\""), p4);

        String p5 = MdirCore.interpretBrain("용량 큰 영상", now);
        check("용량 큰 영상 → sizeMin 50MB", p5.contains("\"sizeMin\":52428800"), p5);

        String p6 = MdirCore.interpretBrain("ㅁㄷㅇ 찾아줘", now);
        check("ㅁㄷㅇ → keyword", p6.contains("\"keyword\":\"ㅁㄷㅇ\""), p6);

        String p7 = MdirCore.interpretBrain("크기순 정렬", now);
        check("크기순 정렬 → sort", p7.contains("\"action\":\"sort\"") && p7.contains("\"sort\":\"size_desc\""), p7);

        // Rust 가 직접 저장소를 훑는 폴백 — 기간·종류·이름
        File scan = new File(tmp, "두뇌");
        new File(scan, "Download").mkdirs();
        new File(scan, "DCIM").mkdirs();
        write(new File(scan, "DCIM/마이디어.jpg"), "x".getBytes(StandardCharsets.UTF_8));
        write(new File(scan, "DCIM/바다.jpg"), "x".getBytes(StandardCharsets.UTF_8));
        write(new File(scan, "Download/마이디어.apk"), "x".getBytes(StandardCharsets.UTF_8));
        write(new File(scan, "Download/보고서.hwp"), "x".getBytes(StandardCharsets.UTF_8));

        String s1 = MdirCore.brainSearch(scan.getAbsolutePath(), MdirCore.BRAIN_PHOTO, 0, 0, 0, 0, "", 50, false);
        check("brainSearch 사진 2개", s1.contains("\"count\":2"), s1);
        check("brainSearch 사진만", s1.contains("마이디어.jpg") && s1.contains("바다.jpg")
                && !s1.contains("보고서.hwp"), s1);

        String s2 = MdirCore.brainSearch(scan.getAbsolutePath(), MdirCore.BRAIN_ALL, 0, 0, 0, 0, "ㅁㄷㅇ", 50, false);
        check("brainSearch 초성 2개", s2.contains("\"count\":2"), s2);
        check("brainSearch 초성 = 마이디어 둘", s2.contains("마이디어.jpg") && s2.contains("마이디어.apk"), s2);

        String s3 = MdirCore.brainSearch(scan.getAbsolutePath(), MdirCore.BRAIN_ALL, 946652400L, 1262271600L,
                0, 0, "", 50, false);
        check("brainSearch 2000년대 → 0건", s3.contains("\"count\":0"), s3);

        String s4 = MdirCore.brainSearch("/no/such/dir", MdirCore.BRAIN_ALL, 0, 0, 0, 0, "", 10, false);
        check("brainSearch 없는 폴더 → 오류 JSON", s4.contains("\"ok\":false"), s4);

        String s5 = MdirCore.interpretBrain("", now);
        check("빈 문장 → unknown", s5.contains("\"unknown\":true"), s5);

        System.out.println("[dirStats] 폴더 개수·용량 (v1.0.25)");
        File ds = new File(tmp, "폴더통계");
        check("mkdir", new File(ds, "안/더").mkdirs(), "");
        write(new File(ds, "a.txt"), new byte[10]);
        write(new File(ds, "b.txt"), new byte[32]);
        write(new File(ds, "안/c.bin"), new byte[100]);
        write(new File(ds, "안/더/d.dat"), new byte[1000]);
        String d1 = MdirCore.dirStats(ds.getAbsolutePath(), 1L);
        check("dirStats ok", d1.contains("\"ok\":true"), d1);
        check("dirStats 파일 4개", d1.contains("\"files\":4"), d1);
        check("dirStats 폴더 2개", d1.contains("\"dirs\":2"), d1);
        check("dirStats 총 1142 바이트", d1.contains("\"bytes\":1142"), d1);
        check("dirStats cancelled false", d1.contains("\"cancelled\":false"), d1);
        check("dirStats 한글 경로", d1.contains("폴더통계"), d1);

        String d2 = MdirCore.dirStats(new File(ds, "a.txt").getAbsolutePath(), 2L);
        check("dirStats 파일 → 오류 JSON", d2.contains("\"ok\":false"), d2);
        String d3 = MdirCore.dirStats("/no/such/dir/at/all", 3L);
        check("dirStats 없는 폴더 → 오류 JSON", d3.contains("\"ok\":false"), d3);
        String d4 = MdirCore.dirStats(ds.getAbsolutePath(), 0L);
        check("dirStats gen 0 → 오류 JSON", d4.contains("\"ok\":false"), d4);

        // 넉넉한 폴더에서 세대 번호를 바꾸면 다음 항목에서 멈춘다 (커서가 떠난 상황)
        File big = new File(tmp, "큰폴더");
        big.mkdir();
        for (int i = 0; i < 400; i++) write(new File(big, "f" + i + ".txt"), new byte[i % 7]);
        final Thread stopper = new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(1);
                } catch (InterruptedException ignored) {
                }
                MdirCore.dirStatsCancel(4L);
            }
        });
        stopper.start();
        String d5 = MdirCore.dirStats(big.getAbsolutePath(), 4L);
        check("dirStats 넉넉한 폴더", d5.contains("\"ok\":true"), d5);
        check("dirStats 멈춤 응답 cancelled", d5.contains("\"cancelled\":true")
                || d5.contains("\"files\":400"), d5);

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
