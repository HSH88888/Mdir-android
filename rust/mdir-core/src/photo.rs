//! 사진 자동 맞춤 (v1.0.10) — 사진 크기 `(pw, ph)` 와 뷰어 영역 `(vw, vh)` 를 비교해
//! **여백 없이 가장 크게 꽉 차는 회전 각도(0° 또는 90°)** 를 고른다.
//!
//! Android 쪽 `ImagePopup` 의 `[자동맞춤]` 이 이 판단을 JNI(`MdirCore.photoRotation`)로 부른다.
//!
//! v1.0.24 — 같은 파일에 **자르지 않는(contain) 맞춤**을 더했다. 오른쪽 `[파일 정보]` 창은
//! 사진을 잘라 내면 안 되므로(`[자동맞춤]` 의 fill 과 반대), 원본 비율 그대로 넣으면서
//! **0° 와 90° 중 화면에 더 넓게(면적이 크게) 들어가는 쪽**을 고른다
//! (세로로 긴 정보 창에 가로 사진이 오면 90° 로 돌려 세로를 꽉 채우는 편이 두 배 넘게 크다).
//! JNI `MdirCore.photoInfoFit` → `{"ok":true,"deg":90,"dw":225,"dh":400,"k":…,"k0":…,"k90":…}`.
//!  - 90°·270° 는 사진의 가로·세로가 뒤바뀐 것이라 크기가 같다 → 0° 와 90° 만 따지면 된다.
//!  - 화면에 맞추는 배율은 `min(vw/w, vh/h)` 이므로, 0° 와 90° 중 배율이 큰 쪽이
//!    여백(레터박스)을 가장 적게 남기고 꽉 찬다.
//!  - 배율이 같으면(정사각형 사진 등) 원래 방향 0° 를 고른다 — 괜히 돌리지 않는다.
//!  - 크기가 0 이면 판단할 수 없으므로 0° (JNI 는 `{"ok":false,...}` 를 돌려준다).

use crate::json;

/// 사진을 `deg`(0 또는 90)로 돌렸을 때 화면에 차는 배율. 크기가 0 이면 0.
pub fn fill_scale(pw: u32, ph: u32, vw: u32, vh: u32, deg: u32) -> f64 {
    if pw == 0 || ph == 0 || vw == 0 || vh == 0 {
        return 0.0;
    }
    let (w, h) = if deg % 180 == 90 { (ph, pw) } else { (pw, ph) };
    let sx = vw as f64 / w as f64;
    let sy = vh as f64 / h as f64;
    if sx < sy {
        sx
    } else {
        sy
    }
}

/// 여백 없이 가장 크게 꽉 차는 각도 — 0 또는 90. 배율이 같으면 0.
pub fn best_rotation(pw: u32, ph: u32, vw: u32, vh: u32) -> u32 {
    let f0 = fill_scale(pw, ph, vw, vh, 0);
    let f90 = fill_scale(pw, ph, vw, vh, 90);
    // 부동소수 오차로 같은 값이 미세하게 갈리는 것을 막는다.
    if f90 > f0 * (1.0 + 1e-9) {
        90
    } else {
        0
    }
}

/// `{"ok":true,"deg":90,"fill0":0.562500,"fill90":1.000000}` — JNI 가 그대로 돌려준다.
/// (화면을 꽉 채우는 = 잘라 내는 쪽이다. 자르지 않는 쪽은 [`contain_json`].)
pub fn rotation_json(pw: u32, ph: u32, vw: u32, vh: u32) -> String {
    if pw == 0 || ph == 0 || vw == 0 || vh == 0 {
        return json::err_object("사진이나 화면 크기가 0 입니다");
    }
    let deg = best_rotation(pw, ph, vw, vh);
    json::ok_object(&[
        ("deg", deg.to_string()),
        ("fill0", format!("{:.6}", fill_scale(pw, ph, vw, vh, 0))),
        ("fill90", format!("{:.6}", fill_scale(pw, ph, vw, vh, 90))),
    ])
}

// ──────────────────────────────────────── 자르지 않는 맞춤 (v1.0.24)

/// 사진을 `deg`(0 또는 90)로 돌렸을 때 **자르지 않고** 영역 안에 들어가는 배율.
///
/// `min(vw/w, vh/h)` 이므로 사진 전체가 보이고, 남는 쪽은 여백이 된다(contain).
/// 크기가 0 이면 0.
pub fn contain_scale(pw: u32, ph: u32, vw: u32, vh: u32, deg: u32) -> f64 {
    if pw == 0 || ph == 0 || vw == 0 || vh == 0 {
        return 0.0;
    }
    let (w, h) = if deg % 180 == 90 { (ph, pw) } else { (pw, ph) };
    let sx = vw as f64 / w as f64;
    let sy = vh as f64 / h as f64;
    if sx < sy {
        sx
    } else {
        sy
    }
}

/// 자르지 않고 **화면에 가장 넓게(면적 최대)** 들어가는 각도 — 0 또는 90.
///
/// 들어간 사진의 면적은 `pw·ph·k²` 이므로 배율 `k` 가 큰 쪽이 곧 넓은 쪽이다.
/// 배율이 같으면 0° (괜히 돌리지 않는다).
pub fn contain_rotation(pw: u32, ph: u32, vw: u32, vh: u32) -> u32 {
    let k0 = contain_scale(pw, ph, vw, vh, 0);
    let k90 = contain_scale(pw, ph, vw, vh, 90);
    if k90 > k0 * (1.0 + 1e-9) {
        90
    } else {
        0
    }
}

/// 돌린 뒤 화면에 실제로 차지하는 크기 `(가로, 세로)` (px, 반올림·최소 1).
/// 자리가 없으면 `(0, 0)`.
pub fn contain_size(pw: u32, ph: u32, vw: u32, vh: u32, deg: u32) -> (u32, u32) {
    let k = contain_scale(pw, ph, vw, vh, deg);
    if k <= 0.0 {
        return (0, 0);
    }
    let (w, h) = if deg % 180 == 90 { (ph, pw) } else { (pw, ph) };
    let dw = (w as f64 * k).round() as u32;
    let dh = (h as f64 * k).round() as u32;
    (dw.max(1), dh.max(1))
}

/// 자른 면적 — 두 각도를 견줄 때 쓴다(px², 정수로 반올림).
pub fn contain_area(pw: u32, ph: u32, vw: u32, vh: u32, deg: u32) -> u64 {
    let (dw, dh) = contain_size(pw, ph, vw, vh, deg);
    dw as u64 * dh as u64
}

/// `{"ok":true,"deg":90,"dw":225,"dh":400,"k":0.208333,"k0":0.130208,"k90":0.208333,
///   "area0":35156,"area90":90000}` — 오른쪽 [파일 정보] 가 그대로 쓴다.
/// `dw`·`dh` 는 **돌린 뒤** 화면에 차지하는 크기다.
pub fn contain_json(pw: u32, ph: u32, vw: u32, vh: u32) -> String {
    if pw == 0 || ph == 0 || vw == 0 || vh == 0 {
        return json::err_object("사진이나 창 크기가 0 입니다");
    }
    let deg = contain_rotation(pw, ph, vw, vh);
    let (dw, dh) = contain_size(pw, ph, vw, vh, deg);
    json::ok_object(&[
        ("deg", deg.to_string()),
        ("dw", dw.to_string()),
        ("dh", dh.to_string()),
        ("k", format!("{:.6}", contain_scale(pw, ph, vw, vh, deg))),
        ("k0", format!("{:.6}", contain_scale(pw, ph, vw, vh, 0))),
        ("k90", format!("{:.6}", contain_scale(pw, ph, vw, vh, 90))),
        ("area0", contain_area(pw, ph, vw, vh, 0).to_string()),
        ("area90", contain_area(pw, ph, vw, vh, 90).to_string()),
    ])
}

#[cfg(test)]
mod tests {
    use super::*;

    /// 배율 비교 — 1e-9 안이면 같은 값으로 본다.
    fn near(a: f64, b: f64) -> bool {
        (a - b).abs() < 1e-9
    }

    #[test]
    fn landscape_photo_in_portrait_viewer_turns_90() {
        // 가로 사진 1920×1080, 세로 화면 1080×1920 → 90° 로 돌려야 꽉 찬다.
        assert_eq!(best_rotation(1920, 1080, 1080, 1920), 90);
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 90), 1.0));
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 0), 1080.0 / 1920.0));
    }

    #[test]
    fn portrait_photo_in_portrait_viewer_stays() {
        assert_eq!(best_rotation(1080, 1920, 1080, 1920), 0);
        assert!(near(fill_scale(1080, 1920, 1080, 1920, 0), 1.0));
    }

    #[test]
    fn landscape_photo_in_landscape_viewer_stays() {
        assert_eq!(best_rotation(1920, 1080, 2400, 1080), 0);
        assert_eq!(best_rotation(1080, 1920, 2400, 1080), 90);
    }

    #[test]
    fn square_photo_is_not_rotated() {
        // 배율이 같으면 0° — 괜히 돌리지 않는다.
        assert_eq!(best_rotation(1000, 1000, 800, 600), 0);
        assert_eq!(best_rotation(1000, 1000, 600, 800), 0);
        assert!(near(
            fill_scale(1000, 1000, 800, 600, 0),
            fill_scale(1000, 1000, 800, 600, 90)
        ));
    }

    #[test]
    fn panorama_in_portrait_viewer_turns_90() {
        // 아주 긴 파노라마 4000×1000, 세로 화면 1080×1920 → 90° 가 더 크다.
        assert_eq!(best_rotation(4000, 1000, 1080, 1920), 90);
        assert!(fill_scale(4000, 1000, 1080, 1920, 90) > fill_scale(4000, 1000, 1080, 1920, 0));
    }

    #[test]
    fn same_aspect_fills_without_rotation() {
        // 화면과 사진 비율이 같으면 0° 로 여백 없이 꽉 찬다.
        assert_eq!(best_rotation(1600, 900, 1280, 720), 0);
        assert!(near(fill_scale(1600, 900, 1280, 720, 0), 0.8));
        // 90° 로 돌리면 오히려 작아진다(가로로 긴 사진을 세로로 세우므로).
        assert!(fill_scale(1600, 900, 1280, 720, 90) < fill_scale(1600, 900, 1280, 720, 0));
    }

    #[test]
    fn zero_sizes_are_safe() {
        assert_eq!(best_rotation(0, 100, 100, 100), 0);
        assert_eq!(best_rotation(100, 0, 100, 100), 0);
        assert_eq!(best_rotation(100, 100, 0, 100), 0);
        assert_eq!(best_rotation(100, 100, 100, 0), 0);
        assert!(near(fill_scale(0, 0, 0, 0, 0), 0.0));
        let j = rotation_json(0, 0, 100, 100);
        assert!(j.contains("\"ok\":false"), "{}", j);
        assert!(j.contains("\"err\""), "{}", j);
    }

    #[test]
    fn rotation_json_reports_both_scales() {
        let j = rotation_json(1920, 1080, 1080, 1920);
        assert!(j.contains("\"ok\":true"), "{}", j);
        assert!(j.contains("\"deg\":90"), "{}", j);
        assert!(j.contains("\"fill0\":0.562500"), "{}", j);
        assert!(j.contains("\"fill90\":1.000000"), "{}", j);
        let p = rotation_json(1080, 1920, 1080, 1920);
        assert!(p.contains("\"deg\":0"), "{}", p);
    }

    // ── v1.0.24 자르지 않는 맞춤 ──

    #[test]
    fn contain_landscape_in_portrait_panel_turns_90() {
        // 세로로 긴 [파일 정보] 창 250×400 에 가로 사진 1920×1080.
        //  0°  : min(250/1920, 400/1080) = 0.1302 → 250×141, 면적 35,156
        //  90° : min(250/1080, 400/1920) = 0.2083 → 225×400, 면적 90,000
        assert_eq!(contain_rotation(1920, 1080, 250, 400), 90);
        assert!(contain_scale(1920, 1080, 250, 400, 90) > contain_scale(1920, 1080, 250, 400, 0));
        let (dw, dh) = contain_size(1920, 1080, 250, 400, 90);
        assert_eq!((dw, dh), (225, 400));
        assert_eq!(contain_area(1920, 1080, 250, 400, 90), 90_000);
        assert_eq!(contain_area(1920, 1080, 250, 400, 0), 35_250);
    }

    #[test]
    fn contain_landscape_in_widened_panel_stays_upright() {
        // 경계선을 끌어 창을 가로로 넓히면(600×400) 정방향이 훨씬 넓다.
        assert_eq!(contain_rotation(1920, 1080, 600, 400), 0);
        let (dw, dh) = contain_size(1920, 1080, 600, 400, 0);
        assert_eq!((dw, dh), (600, 338));
        assert!(contain_area(1920, 1080, 600, 400, 0) > contain_area(1920, 1080, 600, 400, 90));
    }

    #[test]
    fn contain_portrait_photo_in_portrait_panel_stays() {
        assert_eq!(contain_rotation(1080, 1920, 250, 400), 0);
        let (dw, dh) = contain_size(1080, 1920, 250, 400, 0);
        assert_eq!((dw, dh), (225, 400));
        // 세로 사진을 90° 돌리면 오히려 작아진다.
        assert!(contain_scale(1080, 1920, 250, 400, 90) < contain_scale(1080, 1920, 250, 400, 0));
    }

    #[test]
    fn contain_square_box_never_rotates() {
        // 창이 정사각형이면 두 각도의 배율이 s/max(pw,ph) 로 같다 — 돌리지 않는다.
        assert_eq!(contain_rotation(1920, 1080, 400, 400), 0);
        assert_eq!(contain_rotation(1080, 1920, 400, 400), 0);
        assert_eq!(contain_rotation(1000, 1000, 400, 400), 0);
        assert_eq!(contain_rotation(1000, 1000, 250, 400), 0);
    }

    #[test]
    fn contain_keeps_original_ratio() {
        // 어떤 각도로 넣어도 가로:세로 비는 원본과 같다(반올림 오차 ±1px).
        let (dw, dh) = contain_size(1600, 900, 250, 400, 90);
        let r = dw as f64 / dh as f64;
        let want = 900.0 / 1600.0;
        assert!((r - want).abs() < 0.01, "{} vs {}", r, want);
        let (dw0, dh0) = contain_size(1600, 900, 600, 400, 0);
        assert!((dw0 as f64 / dh0 as f64 - 1600.0 / 900.0).abs() < 0.01);
    }

    #[test]
    fn contain_json_reports_choice() {
        let j = contain_json(1920, 1080, 250, 400);
        assert!(j.contains("\"ok\":true"), "{}", j);
        assert!(j.contains("\"deg\":90"), "{}", j);
        assert!(j.contains("\"dw\":225"), "{}", j);
        assert!(j.contains("\"dh\":400"), "{}", j);
        assert!(j.contains("\"area90\":90000"), "{}", j);
        let e = contain_json(0, 0, 100, 100);
        assert!(e.contains("\"ok\":false"), "{}", e);
    }

    #[test]
    fn contain_zero_sizes_are_safe() {
        assert_eq!(contain_rotation(0, 100, 100, 100), 0);
        assert_eq!(contain_size(100, 100, 0, 100, 0), (0, 0));
        assert_eq!(contain_area(100, 100, 0, 0, 0), 0);
        assert!(near(contain_scale(0, 0, 0, 0, 0), 0.0));
    }

    #[test]
    fn degrees_other_than_90_are_treated_as_odd() {
        // 180° 는 0° 와, 270° 는 90° 와 같은 크기다.
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 180), fill_scale(1920, 1080, 1080, 1920, 0)));
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 270), fill_scale(1920, 1080, 1080, 1920, 90)));
    }
}
