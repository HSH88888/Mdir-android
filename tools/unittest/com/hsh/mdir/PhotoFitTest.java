package com.hsh.mdir;

/**
 * PhotoFit 단위 시험 — 사진 회전·맞춤·패닝 한계·3등분 터치·자동맞춤 (v1.0.10).
 *
 * [회전] 은 0° → 90° → 180° → 270° → 0°. 90°·270° 에서는 사진의 가로·세로가 뒤바뀐 것으로
 * 보고 화면에 맞추며(세로 사진이 화면을 가로로 채운다), 확대해 밀 때의 한계도 그 크기로 잡는다.
 * 한 번 탭은 왼쪽 1/3 = 이전, 가운데 1/3 = 바 토글, 오른쪽 1/3 = 다음.
 */
public class PhotoFitTest {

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

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    public static void main(String[] args) {
        System.out.println("[회전 4단계]");
        check("0 → 90", PhotoFit.next(0) == 90, "" + PhotoFit.next(0));
        check("90 → 180", PhotoFit.next(90) == 180, "" + PhotoFit.next(90));
        check("180 → 270", PhotoFit.next(180) == 270, "" + PhotoFit.next(180));
        check("270 → 0", PhotoFit.next(270) == 0, "" + PhotoFit.next(270));
        check("음수도 정리", PhotoFit.next(-90) == 0, "" + PhotoFit.next(-90));
        check("각도 정리", PhotoFit.norm(450) == 90 && PhotoFit.norm(-90) == 270, "");
        check("90° 는 가로세로 바뀜", PhotoFit.sideways(90) && PhotoFit.sideways(270), "");
        check("0°·180° 는 그대로", !PhotoFit.sideways(0) && !PhotoFit.sideways(180), "");
        check("버튼 글자", "회전 180°".equals(PhotoFit.label(180)), PhotoFit.label(180));

        System.out.println("[맞춤 배율 — 세로 사진 1080×1920, 영역 1000×1600]");
        float f0 = PhotoFit.fit(1080, 1920, 1000f, 1600f, 0);
        check("0° = min(1000/1080, 1600/1920)", near(f0, Math.min(1000f / 1080f, 1600f / 1920f)),
                "" + f0);
        float f90 = PhotoFit.fit(1080, 1920, 1000f, 1600f, 90);
        check("90° = min(1000/1920, 1600/1080) = 가로에 꽉 참", near(f90, 1000f / 1920f),
                "" + f90);
        float f180 = PhotoFit.fit(1080, 1920, 1000f, 1600f, 180);
        check("180° 는 0° 와 같다", near(f180, f0), "" + f180);
        check("0° 일 때 세로가 영역보다 작다", 1920 * f0 <= 1600.01f, "" + (1920 * f0));
        check("90° 일 때 가로가 영역을 꽉 채운다", near(1920 * f90, 1000f), "" + (1920 * f90));
        check("90° 일 때 세로는 남는다 (레터박스)", 1080 * f90 < 1600f, "" + (1080 * f90));
        check("크기 0 이면 0", PhotoFit.fit(0, 1000, 100f, 100f, 0) == 0f, "");
        check("영역 0 이면 0", PhotoFit.fit(100, 100, 0f, 100f, 0) == 0f, "");

        System.out.println("[화면에 그려지는 크기]");
        float[] d0 = PhotoFit.drawn(1080, 1920, 0.5f, 0);
        check("0° = 540×960", near(d0[0], 540f) && near(d0[1], 960f), d0[0] + "x" + d0[1]);
        float[] d90 = PhotoFit.drawn(1080, 1920, 0.5f, 90);
        check("90° = 960×540 (뒤바뀜)", near(d90[0], 960f) && near(d90[1], 540f),
                d90[0] + "x" + d90[1]);
        float[] d270 = PhotoFit.drawn(1080, 1920, 0.5f, 270);
        check("270° = 960×540", near(d270[0], 960f) && near(d270[1], 540f),
                d270[0] + "x" + d270[1]);

        System.out.println("[패닝 한계 — 회전해도 넘치지 않는다]");
        float[] p0 = PhotoFit.clampPan(999f, -999f, 540f, 960f, 1000f, 1600f);
        check("작으면 가운데 고정", near(p0[0], 0f) && near(p0[1], 0f), p0[0] + "," + p0[1]);
        // 90° — 화면 1040×540(영역보다 조금 넓다), 영역 1000×1600 → 가로는 20px 씩, 세로는 0
        float[] p90 = PhotoFit.clampPan(500f, 500f, 1040f, 540f, 1000f, 1600f);
        check("90° 가로 한계 20px", near(p90[0], 20f), "" + p90[0]);
        check("90° 세로 한계 0", near(p90[1], 0f), "" + p90[1]);
        // 회전해도 사진이 영역보다 작으면 밀 수 없다 — 가운데 고정
        float[] pFit = PhotoFit.clampPan(500f, 500f, 960f, 540f, 1000f, 1600f);
        check("영역보다 작으면 가운데 고정 (90°)", near(pFit[0], 0f) && near(pFit[1], 0f),
                pFit[0] + "," + pFit[1]);
        // 확대 2배 — 화면 1080×1920, 영역 1000×1600 → 가로 40, 세로 160
        float[] pz = PhotoFit.clampPan(-9999f, 9999f, 1080f, 1920f, 1000f, 1600f);
        check("확대 시 가로 한계 40", near(pz[0], -40f), "" + pz[0]);
        check("확대 시 세로 한계 160", near(pz[1], 160f), "" + pz[1]);

        System.out.println("[3등분 터치 — 동영상 플레이어]");
        check("왼쪽 1/3 = 이전", PhotoFit.third(100f, 0f, 900f) == -1, "");
        check("가운데 = 바 토글", PhotoFit.third(450f, 0f, 900f) == 0, "");
        check("오른쪽 1/3 = 다음", PhotoFit.third(800f, 0f, 900f) == 1, "");
        check("경계 1/3 바로 앞", PhotoFit.third(299f, 0f, 900f) == -1, "");
        check("경계 1/3 바로 뒤", PhotoFit.third(301f, 0f, 900f) == 0, "");
        check("경계 2/3 바로 앞", PhotoFit.third(599f, 0f, 900f) == 0, "");
        check("경계 2/3 바로 뒤", PhotoFit.third(601f, 0f, 900f) == 1, "");
        check("창이 여백 있을 때도 상대 위치", PhotoFit.third(140f, 100f, 900f) == -1, "");
        check("폭 0 이면 가운데", PhotoFit.third(50f, 0f, 0f) == 0, "");
        check("구역 글자", "다음".equals(PhotoFit.thirdLabel(1))
                && "이전".equals(PhotoFit.thirdLabel(-1)), "");

        // v1.0.27 — 사진 크게 보기 한 번 탭: 양 끝 20% 만 이전/다음, 가운데 60% 는 바 토글
        System.out.println("[사진 탭 구역 — 양 끝 20% (v1.0.27)]");
        check("가장자리 비율 0.20", near(PhotoFit.PHOTO_EDGE, 0.2f), "" + PhotoFit.PHOTO_EDGE);
        check("왼쪽 끝 = 이전", PhotoFit.edgeZone(50f, 0f, 900f) == -1, "");
        check("오른쪽 끝 = 다음", PhotoFit.edgeZone(850f, 0f, 900f) == 1, "");
        check("예전 1/3 자리(300f)는 이제 가운데 — 넘기지 않는다",
                PhotoFit.edgeZone(300f, 0f, 900f) == 0, "");
        check("예전 오른쪽 1/3 자리(600f)도 가운데", PhotoFit.edgeZone(600f, 0f, 900f) == 0, "");
        check("경계 0.2 바로 앞(179f) = 이전", PhotoFit.edgeZone(179f, 0f, 900f) == -1, "");
        check("경계 0.2 바로 뒤(181f) = 가운데", PhotoFit.edgeZone(181f, 0f, 900f) == 0, "");
        check("경계 0.8 바로 앞(719f) = 가운데", PhotoFit.edgeZone(719f, 0f, 900f) == 0, "");
        check("경계 0.8 바로 뒤(721f) = 다음", PhotoFit.edgeZone(721f, 0f, 900f) == 1, "");
        check("창이 여백 있을 때도 상대 위치", PhotoFit.edgeZone(110f, 100f, 900f) == -1, "");
        check("양끝을 뺀 가운데가 60%",
                near((1f - PhotoFit.PHOTO_EDGE * 2f), 0.6f), "");
        check("폭 0 이면 가운데", PhotoFit.edgeZone(50f, 0f, 0f) == 0, "");

        System.out.println("[배율 글자]");
        check("1배", "확대 1.0×".equals(PhotoFit.zoomLabel(2f, 2f)), PhotoFit.zoomLabel(2f, 2f));
        check("2.5배", "확대 2.5×".equals(PhotoFit.zoomLabel(2.5f, 1f)),
                PhotoFit.zoomLabel(2.5f, 1f));


        System.out.println("[자동맞춤 — 여백 없이 꽉 차는 각도 (Rust 와 같은 규칙의 대체 계산)]");
        check("가로 사진 1920×1080, 세로 화면 1080×1920 → 90°",
                PhotoFit.bestDegrees(1920, 1080, 1080f, 1920f) == 90, "");
        check("세로 사진 1080×1920, 세로 화면 1080×1920 → 0°",
                PhotoFit.bestDegrees(1080, 1920, 1080f, 1920f) == 0, "");
        check("가로 사진, 가로 화면 → 0°",
                PhotoFit.bestDegrees(1920, 1080, 2400f, 1080f) == 0, "");
        check("정사각형은 돌리지 않는다 (배율 같으면 0°)",
                PhotoFit.bestDegrees(1000, 1000, 800f, 600f) == 0, "");
        check("파노라마 4000×1000, 세로 화면 → 90°",
                PhotoFit.bestDegrees(4000, 1000, 1080f, 1920f) == 90, "");
        check("크기 0 → 0°", PhotoFit.bestDegrees(0, 100, 100f, 100f) == 0, "");
        check("fill 90° 가 min(가로, 세로)",
                near(PhotoFit.fill(1920, 1080, 1080f, 1920f, 90), 1f), "");
        check("fill 0° 는 1080/1920",
                near(PhotoFit.fill(1920, 1080, 1080f, 1920f, 0), 0.5625f), "");

        System.out.println("[JNI JSON 읽기]");
        check("deg 90", PhotoFit.parseDeg("{\"ok\":true,\"deg\":90,\"fill0\":0.56}") == 90, "");
        check("deg 0", PhotoFit.parseDeg("{\"ok\":true,\"deg\":0}") == 0, "");
        check("deg 뒤 공백", PhotoFit.parseDeg("{\"deg\": 90}") == 90, "");
        check("실패 응답 → -1", PhotoFit.parseDeg("{\"ok\":false,\"err\":\"크기\"}") == -1, "");
        check("null → -1", PhotoFit.parseDeg(null) == -1, "");
        check("빈 글자 → -1", PhotoFit.parseDeg("") == -1, "");
        check("deg 가 숫자가 아니면 -1", PhotoFit.parseDeg("{\"deg\":x}") == -1, "");

        System.out.println("[고정 · 자동맞춤 단추 글자]");
        check("고정 OFF", "고정".equals(PhotoFit.lockLabel(false)), PhotoFit.lockLabel(false));
        check("고정 ON", "고정 ON".equals(PhotoFit.lockLabel(true)), PhotoFit.lockLabel(true));
        check("자동맞춤 OFF", "자동맞춤".equals(PhotoFit.autoFitLabel(false)), PhotoFit.autoFitLabel(false));
        check("자동맞춤 ON", "자동맞춤 ON".equals(PhotoFit.autoFitLabel(true)), PhotoFit.autoFitLabel(true));

        // ── v1.0.24 [파일 정보] 자르지 않는 맞춤 ──
        System.out.println("[자르지 않는 맞춤 — 가로 사진 1920×1080]");
        check("세로로 긴 창 250×400 → 90° (넓다)",
                PhotoFit.bestContainDegrees(1920, 1080, 250f, 400f) == 90, "");
        check("창을 넓히면(600×400) → 정방향",
                PhotoFit.bestContainDegrees(1920, 1080, 600f, 400f) == 0, "");
        check("세로 사진 1080×1920 은 정방향",
                PhotoFit.bestContainDegrees(1080, 1920, 250f, 400f) == 0, "");
        check("정사각 창에서는 돌리지 않는다",
                PhotoFit.bestContainDegrees(1920, 1080, 400f, 400f) == 0, "");
        check("정사각 사진도 그대로", PhotoFit.bestContainDegrees(1000, 1000, 250f, 400f) == 0, "");
        check("크기 0 → 0°", PhotoFit.bestContainDegrees(0, 0, 100f, 100f) == 0, "");
        check("contain 90° 는 min(250/1080, 400/1920) = 0.2083",
                near(PhotoFit.contain(1920, 1080, 250f, 400f, 90), 0.20833f), "");
        check("contain 0° 는 250/1920 = 0.1302",
                near(PhotoFit.contain(1920, 1080, 250f, 400f, 0), 0.13021f), "");
        int[] s90 = PhotoFit.containSize(1920, 1080, 250f, 400f, 90);
        check("containSize 90° = 225×400", s90[0] == 225 && s90[1] == 400, s90[0] + "×" + s90[1]);
        int[] s0 = PhotoFit.containSize(1920, 1080, 600f, 400f, 0);
        check("containSize 0° = 600×338", s0[0] == 600 && s0[1] == 338, s0[0] + "×" + s0[1]);
        int[] none = PhotoFit.containSize(0, 0, 0f, 0f, 0);
        check("자리 0 이면 0×0", none[0] == 0 && none[1] == 0, "");
        check("비율은 그대로 (225:400)",
                Math.abs((s90[0] / (float) s90[1]) - (900f / 1600f)) < 0.01f, "");

        System.out.println("[JSON 정수 읽기]");
        String fitJson = "{\"ok\":true,\"deg\":90,\"dw\":225,\"dh\":400,\"k\":0.208333}";
        check("dw 225", PhotoFit.parseInt(fitJson, "dw", -1) == 225, "");
        check("dh 400", PhotoFit.parseInt(fitJson, "dh", -1) == 400, "");
        check("deg 90", PhotoFit.parseInt(fitJson, "deg", -1) == 90, "");
        check("없는 열쇠 → 기본값", PhotoFit.parseInt(fitJson, "zz", 7) == 7, "");
        check("음수도 읽는다", PhotoFit.parseInt("{\"deg\":-90}", "deg", 0) == -90, "");
        check("숫자 아닌 값 → 기본값", PhotoFit.parseInt("{\"dw\":x}", "dw", 3) == 3, "");

        System.out.println();
        System.out.println("PhotoFit: " + pass + " OK, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
