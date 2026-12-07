//! `[최근 파일]`: 사용자 폴더를 훑어 최근에 고친 파일 최대 N개를 고른다.
//!
//! `/storage/emulated/0` 아래의 사용자 폴더(Download, Documents, Pictures, DCIM,
//! Movies, Music, KakaoTalk ...)를 얕게 훑되, 안드로이드 시스템 폴더
//! (`Android/data`, `Android/obb`)와 숨김 폴더는 건너뛴다.
//! 결과는 수정한 시각 내림차순이고, 폴더가 아니라 파일만 담는다.

use std::fs;
use std::path::Path;
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

/// 이보다 깊이 들어가지는 않는다 (사용자 폴더 안의 몇 단계까지).
const MAX_DEPTH: u32 = 8;
/// 이만큼 항목을 보면 멈춘다 (아주 큰 저장소에서도 몇 초 안에 끝나게).
const MAX_SCANNED: usize = 40_000;

#[derive(Debug, Clone)]
pub struct RecentItem {
    pub path: String,
    pub name: String,
    pub size: u64,
    /// 유닉스 시간(초).
    pub mtime: i64,
    pub ext: String,
}

#[derive(Debug)]
pub struct RecentReport {
    pub root: String,
    pub items: Vec<RecentItem>,
    pub scanned: usize,
    pub errors: usize,
    /// 항목 수 한도(MAX_SCANNED)에 걸려 중간에 멈췄는가.
    pub truncated: bool,
}

impl RecentReport {
    pub fn to_json(&self) -> String {
        let items: Vec<String> = self
            .items
            .iter()
            .map(|i| {
                format!(
                    "{{\"p\":{},\"n\":{},\"d\":false,\"s\":{},\"t\":{},\"x\":{}}}",
                    json::q(&i.path),
                    json::q(&i.name),
                    i.size,
                    i.mtime,
                    json::q(&i.ext)
                )
            })
            .collect();
        json::ok_object(&[
            ("root", json::q(&self.root)),
            ("items", json::arr(&items)),
            ("count", self.items.len().to_string()),
            ("scanned", self.scanned.to_string()),
            ("errors", self.errors.to_string()),
            ("truncated", self.truncated.to_string()),
        ])
    }
}

/// 훑지 않는 폴더인가. 숨김 폴더와 `Android/data`, `Android/obb` 는 제외한다.
fn skip_dir(parent_name: &str, name: &str, show_hidden: bool) -> bool {
    if !show_hidden && name.starts_with('.') {
        return true;
    }
    if parent_name == "Android" && (name == "data" || name == "obb") {
        return true;
    }
    // 휴지통·캐시처럼 사용자가 고른 파일이 아닌 곳
    if name == "LOST.DIR" || name == ".thumbnails" {
        return true;
    }
    false
}

fn ext_of(name: &str) -> String {
    match name.rfind('.') {
        Some(0) | None => String::new(),
        Some(i) => name[i + 1..].to_lowercase(),
    }
}

/// `root` 아래 사용자 폴더에서 최근에 고친 파일 `max` 개를 고른다.
pub fn recent_files(root: &str, max: usize, show_hidden: bool) -> FsResult<RecentReport> {
    let norm = normalize_path(root);
    let p = Path::new(&norm);
    if !p.is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }
    let cap = if max == 0 { 60 } else { max.min(1000) };
    let mut rep = RecentReport {
        root: norm.clone(),
        items: Vec::new(),
        scanned: 0,
        errors: 0,
        truncated: false,
    };

    walk(p, "", show_hidden, 0, &mut rep);

    // 최신순. 같은 시각이면 이름순(ㄱ…)으로 안정되게.
    rep.items.sort_by(|a, b| {
        b.mtime
            .cmp(&a.mtime)
            .then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase()))
            .then_with(|| a.name.cmp(&b.name))
    });
    rep.items.truncate(cap);
    Ok(rep)
}

fn walk(dir: &Path, dir_name: &str, show_hidden: bool, depth: u32, rep: &mut RecentReport) {
    if depth > MAX_DEPTH || rep.scanned >= MAX_SCANNED {
        if rep.scanned >= MAX_SCANNED {
            rep.truncated = true;
        }
        return;
    }
    let rd = match fs::read_dir(dir) {
        Ok(v) => v,
        Err(_) => {
            rep.errors += 1;
            return;
        }
    };
    for item in rd {
        if rep.scanned >= MAX_SCANNED {
            rep.truncated = true;
            return;
        }
        let de = match item {
            Ok(v) => v,
            Err(_) => {
                rep.errors += 1;
                continue;
            }
        };
        let name = de.file_name().to_string_lossy().to_string();
        if !show_hidden && name.starts_with('.') {
            continue;
        }
        rep.scanned += 1;
        let path = de.path();
        let md = match fs::symlink_metadata(&path) {
            Ok(m) => m,
            Err(_) => {
                rep.errors += 1;
                continue;
            }
        };
        let is_link = md.file_type().is_symlink();
        let is_dir = md.is_dir() && !is_link;
        if is_dir {
            if skip_dir(dir_name, &name, show_hidden) {
                continue;
            }
            walk(&path, &name, show_hidden, depth + 1, rep);
            continue;
        }
        if is_link || !md.is_file() {
            continue;
        }
        let mtime = md
            .modified()
            .ok()
            .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0);
        rep.items.push(RecentItem {
            path: path.to_string_lossy().to_string(),
            name: name.clone(),
            size: md.len(),
            mtime,
            ext: ext_of(&name),
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs::File;
    use std::time::{Duration, SystemTime};

    fn touch(path: &Path, body: &str, secs_ago: u64) {
        fs::write(path, body.as_bytes()).unwrap();
        let t = SystemTime::now()
            .checked_sub(Duration::from_secs(secs_ago))
            .unwrap();
        let f = fs::OpenOptions::new().write(true).open(path).unwrap();
        f.set_modified(t).unwrap();
    }

    #[test]
    fn newest_first_and_system_folders_skipped() {
        let root = std::env::temp_dir().join(format!("mdir-recent-{}", std::process::id()));
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("Download/하위")).unwrap();
        fs::create_dir_all(root.join("DCIM")).unwrap();
        fs::create_dir_all(root.join("Android/data/com.example")).unwrap();
        fs::create_dir_all(root.join("Android/obb")).unwrap();
        fs::create_dir_all(root.join(".thumbnails")).unwrap();

        touch(&root.join("Download/하위/새로.hwp"), "a", 10);
        touch(&root.join("DCIM/IMG_0001.jpg"), "b", 20);
        touch(&root.join("Download/보고서.pdf"), "c", 30);
        touch(&root.join("Android/data/com.example/cache.bin"), "d", 1);
        touch(&root.join("Android/obb/game.obb"), "e", 2);
        touch(&root.join(".thumbnails/thumb.jpg"), "f", 3);

        let rep = recent_files(&root.to_string_lossy(), 60, false).unwrap();
        let names: Vec<&str> = rep.items.iter().map(|i| i.name.as_str()).collect();
        assert_eq!(names, vec!["새로.hwp", "IMG_0001.jpg", "보고서.pdf"]);
        assert_eq!(rep.items[0].ext, "hwp");
        assert!(rep.items.windows(2).all(|w| w[0].mtime >= w[1].mtime));

        let rep3 = recent_files(&root.to_string_lossy(), 2, false).unwrap();
        assert_eq!(rep3.items.len(), 2);
        assert_eq!(rep3.items[0].name, "새로.hwp");

        // 숨김을 보라고 해도 .thumbnails 는 건너뛴다.
        let rep_h = recent_files(&root.to_string_lossy(), 60, true).unwrap();
        assert!(!rep_h.items.iter().any(|i| i.name == "thumb.jpg"));

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn missing_root_is_an_error() {
        let r = recent_files("/no/such/dir", 60, false);
        assert!(r.is_err());
    }
}
