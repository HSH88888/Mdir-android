//! F9 찾기: 하위 폴더 전체에서 이름으로 파일/폴더 검색.

use std::fs;
use std::path::Path;
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

#[derive(Debug, Clone)]
pub struct SearchItem {
    pub path: String,
    pub name: String,
    pub is_dir: bool,
    pub size: u64,
    pub mtime: i64,
}

#[derive(Debug)]
pub struct SearchReport {
    pub root: String,
    pub items: Vec<SearchItem>,
    pub scanned: usize,
    pub truncated: bool,
    pub errors: usize,
}

impl SearchReport {
    pub fn to_json(&self) -> String {
        let items: Vec<String> = self
            .items
            .iter()
            .map(|i| {
                format!(
                    "{{\"p\":{},\"n\":{},\"d\":{},\"s\":{},\"t\":{}}}",
                    json::q(&i.path),
                    json::q(&i.name),
                    if i.is_dir { "true" } else { "false" },
                    i.size,
                    i.mtime
                )
            })
            .collect();
        json::ok_object(&[
            ("root", json::q(&self.root)),
            ("items", json::arr(&items)),
            ("scanned", self.scanned.to_string()),
            ("truncated", self.truncated.to_string()),
            ("errors", self.errors.to_string()),
        ])
    }
}

/// `*`(여러 글자), `?`(한 글자) 와일드카드. 와일드카드가 없으면 부분 일치.
pub fn name_matches(name: &str, pattern: &str) -> bool {
    let n: Vec<char> = name.to_lowercase().chars().collect();
    let p: Vec<char> = pattern.trim().to_lowercase().chars().collect();
    if p.is_empty() {
        return true;
    }
    if !p.iter().any(|c| *c == '*' || *c == '?') {
        let ns: String = n.iter().collect();
        let ps: String = p.iter().collect();
        return ns.contains(&ps);
    }
    glob(&n, &p)
}

fn glob(name: &[char], pat: &[char]) -> bool {
    // 고전적인 되짚기 방식 O(n*m).
    let (mut ni, mut pi) = (0usize, 0usize);
    let (mut star, mut mark) = (None::<usize>, 0usize);
    while ni < name.len() {
        if pi < pat.len() && (pat[pi] == '?' || pat[pi] == name[ni]) {
            ni += 1;
            pi += 1;
        } else if pi < pat.len() && pat[pi] == '*' {
            star = Some(pi);
            mark = ni;
            pi += 1;
        } else if let Some(s) = star {
            pi = s + 1;
            mark += 1;
            ni = mark;
        } else {
            return false;
        }
    }
    while pi < pat.len() && pat[pi] == '*' {
        pi += 1;
    }
    pi == pat.len()
}

pub fn search(root: &str, pattern: &str, max: usize, show_hidden: bool) -> FsResult<SearchReport> {
    let norm = normalize_path(root);
    let root_path = Path::new(&norm);
    if !root_path.is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }
    let mut rep = SearchReport {
        root: norm.clone(),
        items: Vec::new(),
        scanned: 0,
        truncated: false,
        errors: 0,
    };
    walk(root_path, pattern, max.max(1), show_hidden, 0, &mut rep);
    rep.items.sort_by(|a, b| a.path.cmp(&b.path));
    Ok(rep)
}

fn walk(dir: &Path, pattern: &str, max: usize, show_hidden: bool, depth: u32, rep: &mut SearchReport) {
    if rep.items.len() >= max || depth > 32 {
        if rep.items.len() >= max {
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
        if rep.items.len() >= max {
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
        let is_dir = md.is_dir() && !md.file_type().is_symlink();
        if name_matches(&name, pattern) {
            let mtime = md
                .modified()
                .ok()
                .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                .map(|d| d.as_secs() as i64)
                .unwrap_or(0);
            rep.items.push(SearchItem {
                path: path.to_string_lossy().to_string(),
                name,
                is_dir,
                size: if is_dir { 0 } else { md.len() },
                mtime,
            });
        }
        if is_dir {
            walk(&path, pattern, max, show_hidden, depth + 1, rep);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn wildcards() {
        assert!(name_matches("보고서.hwp", "보고서"));
        assert!(name_matches("보고서.hwp", "*.hwp"));
        assert!(name_matches("보고서.HWP", "*.hwp"));
        assert!(name_matches("a.txt", "? .txt".replace(' ', "").as_str()));
        assert!(!name_matches("a.txt", "*.hwp"));
        assert!(name_matches("abc", "*"));
        assert!(name_matches("abc", "a*c"));
        assert!(!name_matches("abc", "a*d"));
    }

    #[test]
    fn searches_recursively_with_korean() {
        let root = std::env::temp_dir().join(format!("mdir-search-{}", std::process::id()));
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("사진/2026")).unwrap();
        fs::create_dir_all(root.join(".숨김")).unwrap();
        fs::write(root.join("사진/2026/바다.jpg"), b"x").unwrap();
        fs::write(root.join("사진/보고서.hwp"), b"y").unwrap();
        fs::write(root.join(".숨김/보고서.hwp"), b"z").unwrap();

        let r = search(&root.to_string_lossy(), "보고서", 50, false).unwrap();
        assert_eq!(r.items.len(), 1);
        assert!(r.items[0].path.ends_with("사진/보고서.hwp"));

        let r = search(&root.to_string_lossy(), "*.jpg", 50, false).unwrap();
        assert_eq!(r.items.len(), 1);

        let r = search(&root.to_string_lossy(), "보고서", 50, true).unwrap();
        assert_eq!(r.items.len(), 2);

        let _ = fs::remove_dir_all(root);
    }
}
