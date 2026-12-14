//! MDIR v1.0.5 파일 엔진 (순수 Rust, 외부 crate 의존 없음).
//!
//! 정통 도스 MDIR III 의 2패널 조작에 필요한 모든 파일 연산을 담는다.
//! Android 쪽(`mdir-jni`)과 명령줄 예제(`examples/`)가 같은 코드를 쓴다.

pub mod brain;
pub mod dirstats;
pub mod error;
pub mod gallery;
pub mod json;
pub mod list;
pub mod media;
pub mod ops;
pub mod photo;
pub mod recent;
pub mod search;
pub mod text;
pub mod zip;

pub use error::{ErrKind, FsError, FsResult};

/// 앱·엔진 버전.
pub const VERSION: &str = "1.0.32";

/// 정렬 기준 (Java 쪽 `MdirCore.SORT_*` 와 값이 같아야 한다).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SortKey {
    Name = 0,
    Size = 1,
    Time = 2,
    Ext = 3,
}

impl SortKey {
    pub fn from_i32(v: i32) -> SortKey {
        match v {
            1 => SortKey::Size,
            2 => SortKey::Time,
            3 => SortKey::Ext,
            _ => SortKey::Name,
        }
    }
}

/// 경로 문자열을 정규화한다. 끝의 '/' 를 지우고, 빈 문자열은 "/" 로 본다.
pub fn normalize_path(p: &str) -> String {
    let t = p.trim();
    if t.is_empty() {
        return "/".to_string();
    }
    let mut s = t.to_string();
    while s.len() > 1 && s.ends_with('/') {
        s.pop();
    }
    s
}

/// 두 경로를 잇는다. `base` 가 "/" 이면 중복 '/' 를 만들지 않는다.
pub fn join_path(base: &str, name: &str) -> String {
    let b = normalize_path(base);
    if b == "/" {
        format!("/{}", name)
    } else {
        format!("{}/{}", b, name)
    }
}

/// 경로의 마지막 요소 이름.
pub fn base_name(p: &str) -> String {
    let n = normalize_path(p);
    if n == "/" {
        return "/".to_string();
    }
    match n.rfind('/') {
        Some(i) => n[i + 1..].to_string(),
        None => n,
    }
}

/// 상위 폴더. 루트면 None.
pub fn parent_path(p: &str) -> Option<String> {
    let n = normalize_path(p);
    if n == "/" {
        return None;
    }
    match n.rfind('/') {
        Some(0) => Some("/".to_string()),
        Some(i) => Some(n[..i].to_string()),
        None => Some("/".to_string()),
    }
}

/// 지우면 안 되는 시스템 경로인지 검사한다 (실수로 저장소 전체를 지우는 것을 막는다).
pub fn is_protected_path(p: &str) -> bool {
    let n = normalize_path(p);
    matches!(
        n.as_str(),
        "/" | "/storage" | "/storage/emulated" | "/storage/emulated/0" | "/sdcard" | "/mnt" | "/system" | "/data"
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn path_helpers() {
        assert_eq!(normalize_path("/a/b/"), "/a/b");
        assert_eq!(normalize_path(""), "/");
        assert_eq!(normalize_path("/"), "/");
        assert_eq!(join_path("/", "x"), "/x");
        assert_eq!(join_path("/a/b", "x"), "/a/b/x");
        assert_eq!(base_name("/a/b.txt"), "b.txt");
        assert_eq!(base_name("/"), "/");
        assert_eq!(parent_path("/a"), Some("/".to_string()));
        assert_eq!(parent_path("/a/b"), Some("/a".to_string()));
        assert_eq!(parent_path("/"), None);
        assert!(is_protected_path("/storage/emulated/0/"));
        assert!(!is_protected_path("/storage/emulated/0/Download"));
    }
}
