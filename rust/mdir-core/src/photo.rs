//! 사진 자동 맞춤 (v1.0.10) — 사진 크기 `(pw, ph)` 와 뷰어 영역 `(vw, vh)` 를 비교해
//! **여백 없이 가장 크게 꽉 차는 회전 각도(0° 또는 90°)** 를 고른다.
//!
//! Android 쪽 `ImagePopup` 의 `[자동맞춤]` 이 이 판단을 JNI(`MdirCore.photoRotation`)로 부른다.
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

    #[test]
    fn degrees_other_than_90_are_treated_as_odd() {
        // 180° 는 0° 와, 270° 는 90° 와 같은 크기다.
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 180), fill_scale(1920, 1080, 1080, 1920, 0)));
        assert!(near(fill_scale(1920, 1080, 1080, 1920, 270), fill_scale(1920, 1080, 1080, 1920, 90)));
    }
}
