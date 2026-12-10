//! 사진·만화 갤러리 (v1.0.8) — 폴더 목록에서 그림 파일만 순서대로 추리고
//! 지금 사진을 기준으로 이전·다음 위치를 계산한다.
//!
//! Android 쪽 `ImagePopup` 은 이 목록과 위치를 받아 좌우 스와이프·끝 탭·자동 넘김으로
//! 사진을 넘긴다. 그림으로 여는 확장자는 `OpenRule`·`FileInfoView` 와 같은 규칙을 쓴다.

use crate::{base_name, json, normalize_path};

/// MDIR 이 그림으로 여는 확장자 — `OpenRule.mimeOf` · `FileInfoView.kindOf` 와 같다.
pub const IMAGE_EXTS: &[&str] = &[
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
];

/// 확장자(점 없이, 대소문자 무시)가 그림인가.
pub fn is_image_ext(ext: &str) -> bool {
    let e = ext.trim_start_matches('.').to_ascii_lowercase();
    !e.is_empty() && IMAGE_EXTS.iter().any(|x| *x == e)
}

/// 파일 이름이 그림인가 — 경로가 와도 마지막 이름으로 본다. `.jpg` 같은 숨김 파일은 아니다.
pub fn is_image_name(name: &str) -> bool {
    let base = base_name(&normalize_path(name));
    match base.rfind('.') {
        Some(0) | None => false,
        Some(i) => is_image_ext(&base[i + 1..]),
    }
}

/// 사진 한 장의 이웃 위치. `prev`/`next` 는 첫·마지막에서 None(더 넘길 곳 없음).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Neighbors {
    pub index: usize,
    pub count: usize,
    pub prev: Option<usize>,
    pub next: Option<usize>,
}

/// 그림 목록에서 `index` 위치의 이전·다음. 빈 목록이면 count 0, 둘 다 None.
pub fn neighbors(index: usize, count: usize) -> Neighbors {
    if count == 0 {
        return Neighbors {
            index: 0,
            count: 0,
            prev: None,
            next: None,
        };
    }
    let i = index.min(count - 1);
    Neighbors {
        index: i,
        count,
        prev: if i > 0 { Some(i - 1) } else { None },
        next: if i + 1 < count { Some(i + 1) } else { None },
    }
}

/// `index` 에서 delta 칸(±1…) 옮긴 위치. 목록 밖으로 나가면 None.
pub fn step(index: usize, count: usize, delta: i32) -> Option<usize> {
    if count == 0 {
        return None;
    }
    let i = index.min(count - 1) as i64 + delta as i64;
    if i < 0 || i >= count as i64 {
        None
    } else {
        Some(i as usize)
    }
}

/// 목록에서 그림 파일만 원래 순서 그대로 추린다 (폴더·`..` 는 뺀다).
pub fn images(paths: &[String], is_dir: &[bool]) -> Vec<String> {
    let mut out = Vec::with_capacity(paths.len());
    for (i, p) in paths.iter().enumerate() {
        if *is_dir.get(i).unwrap_or(&false) {
            continue;
        }
        if is_image_name(p) {
            out.push(p.clone());
        }
    }
    out
}

/// 지금 사진이 그림 목록의 몇 번째인가. 없으면 None.
///
/// 끝의 `/` 를 무시하고, 같은 경로가 아니면 파일 이름으로도 한 번 찾는다
/// (검색·최근 목록처럼 경로 표기가 조금 다른 경우).
pub fn index_of(images: &[String], current: &str) -> Option<usize> {
    let cur = normalize_path(current);
    for (i, p) in images.iter().enumerate() {
        if normalize_path(p) == cur {
            return Some(i);
        }
    }
    let cur_name = base_name(&cur).to_lowercase();
    if cur_name.is_empty() {
        return None;
    }
    for (i, p) in images.iter().enumerate() {
        if base_name(&normalize_path(p)).to_lowercase() == cur_name {
            return Some(i);
        }
    }
    None
}

/// 그림 목록 + 위치를 JSON 으로 — `{"ok":true,"images":[…],"index":n,"count":m,"prev":..,"next":..}`.
/// 지금 사진이 목록에 없으면 `"index":-1` 로 알려 준다(Java 쪽은 그때 한 장짜리로 연다).
pub fn to_json(images: &[String], index: Option<usize>, current: &str) -> String {
    let items: Vec<String> = images.iter().map(|p| json::q(p)).collect();
    match index {
        Some(i) => {
            let nav = neighbors(i, images.len());
            json::ok_object(&[
                ("images", json::arr(&items)),
                ("index", nav.index.to_string()),
                ("count", nav.count.to_string()),
                ("prev", nav.prev.map(|v| v.to_string()).unwrap_or_else(|| "null".to_string())),
                ("next", nav.next.map(|v| v.to_string()).unwrap_or_else(|| "null".to_string())),
                ("current", json::q(current)),
            ])
        }
        None => json::ok_object(&[
            ("images", json::arr(&items)),
            ("index", "-1".to_string()),
            ("count", images.len().to_string()),
            ("prev", "null".to_string()),
            ("next", "null".to_string()),
            ("current", json::q(current)),
        ]),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn v(names: &[&str]) -> Vec<String> {
        names.iter().map(|s| s.to_string()).collect()
    }

    #[test]
    fn image_ext_rules() {
        assert!(is_image_ext("jpg"));
        assert!(is_image_ext(".JPG"));
        assert!(is_image_ext("HeIc"));
        assert!(is_image_ext("webp"));
        assert!(!is_image_ext("txt"));
        assert!(!is_image_ext(""));
        assert!(!is_image_ext("jp"));
    }

    #[test]
    fn image_names() {
        assert!(is_image_name("사진.jpg"));
        assert!(is_image_name("/storage/emulated/0/DCIM/IMG_0001.JPEG"));
        assert!(is_image_name("만화 001.png"));
        assert!(!is_image_name("보고서.txt"));
        assert!(!is_image_name("폴더"));
        assert!(!is_image_name(".."));
        assert!(!is_image_name(".jpg")); // 이름 없는 숨김 파일
        assert!(!is_image_name(".hidden.jpg.png_backup"));
    }

    #[test]
    fn filters_only_images_in_order() {
        let paths = v(&[
            "/d/..",
            "/d/만화",
            "/d/001.png",
            "/d/메모.txt",
            "/d/002.jpg",
            "/d/003.gif",
            "/d/압축.zip",
        ]);
        let dirs = vec![true, true, false, false, false, false, false];
        let out = images(&paths, &dirs);
        assert_eq!(out, v(&["/d/001.png", "/d/002.jpg", "/d/003.gif"]));
    }

    #[test]
    fn filter_tolerates_short_dir_flags() {
        let paths = v(&["/d/a.png", "/d/b.png"]);
        let dirs = vec![false];
        assert_eq!(images(&paths, &dirs).len(), 2);
    }

    #[test]
    fn empty_list() {
        assert!(images(&[], &[]).is_empty());
        let n = neighbors(0, 0);
        assert_eq!(n.prev, None);
        assert_eq!(n.next, None);
        assert_eq!(step(0, 0, 1), None);
    }

    #[test]
    fn index_found_by_path_and_name() {
        let imgs = v(&["/d/001.png", "/d/002.jpg", "/d/003.png"]);
        assert_eq!(index_of(&imgs, "/d/002.jpg"), Some(1));
        assert_eq!(index_of(&imgs, "/d/002.jpg/"), Some(1));
        assert_eq!(index_of(&imgs, "002.JPG"), Some(1));
        assert_eq!(index_of(&imgs, "/other/009.png"), None);
    }

    #[test]
    fn neighbor_edges() {
        let first = neighbors(0, 3);
        assert_eq!((first.prev, first.next), (None, Some(1)));
        let mid = neighbors(1, 3);
        assert_eq!((mid.prev, mid.next), (Some(0), Some(2)));
        let last = neighbors(2, 3);
        assert_eq!((last.prev, last.next), (Some(1), None));
        // 범위를 넘긴 index 는 마지막으로 붙잡는다
        assert_eq!(neighbors(9, 3).index, 2);
    }

    #[test]
    fn stepping() {
        assert_eq!(step(0, 3, 1), Some(1));
        assert_eq!(step(2, 3, 1), None);
        assert_eq!(step(0, 3, -1), None);
        assert_eq!(step(1, 3, -1), Some(0));
        assert_eq!(step(1, 3, 2), None);
    }

    #[test]
    fn json_shape() {
        let imgs = v(&["/d/001.png", "/d/002.jpg"]);
        let j = to_json(&imgs, index_of(&imgs, "/d/002.jpg"), "/d/002.jpg");
        assert!(j.contains("\"ok\":true"), "{}", j);
        assert!(j.contains("\"index\":1"), "{}", j);
        assert!(j.contains("\"count\":2"), "{}", j);
        assert!(j.contains("\"next\":null"), "{}", j);
        assert!(j.contains("\"prev\":0"), "{}", j);
        let miss = to_json(&imgs, index_of(&imgs, "/d/x.png"), "/d/x.png");
        assert!(miss.contains("\"index\":-1"), "{}", miss);
    }
}
