//! 디렉토리 목록 조회, 정렬, 숨김 파일 처리.

use std::cmp::Ordering;
use std::fs;
use std::path::Path;
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::{normalize_path, parent_path, SortKey};

#[derive(Debug, Clone)]
pub struct Entry {
    pub name: String,
    pub is_dir: bool,
    pub size: u64,
    /// 유닉스 시간(초). 표시 형식은 Android 쪽에서 기기 시간대로 만든다.
    pub mtime: i64,
    pub hidden: bool,
    pub symlink: bool,
    /// 심볼릭 링크인데 대상이 없음.
    pub broken: bool,
    pub ext: String,
}

impl Entry {
    pub fn ext_of(name: &str) -> String {
        let base = match name.rfind('/') {
            Some(i) => &name[i + 1..],
            None => name,
        };
        match base.rfind('.') {
            Some(0) | None => String::new(),
            Some(i) => base[i + 1..].to_lowercase(),
        }
    }

    pub fn is_zip(&self) -> bool {
        self.ext == "zip"
    }

    fn to_json(&self) -> String {
        format!(
            "{{\"n\":{},\"d\":{},\"s\":{},\"t\":{},\"h\":{},\"l\":{},\"b\":{},\"x\":{}}}",
            json::q(&self.name),
            if self.is_dir { "true" } else { "false" },
            self.size,
            self.mtime,
            if self.hidden { "true" } else { "false" },
            if self.symlink { "true" } else { "false" },
            if self.broken { "true" } else { "false" },
            json::q(&self.ext),
        )
    }
}

#[derive(Debug, Clone)]
pub struct ListOptions {
    pub sort: SortKey,
    pub desc: bool,
    pub show_hidden: bool,
}

impl Default for ListOptions {
    fn default() -> Self {
        ListOptions {
            sort: SortKey::Name,
            desc: false,
            show_hidden: false,
        }
    }
}

#[derive(Debug)]
pub struct Listing {
    pub path: String,
    pub parent: Option<String>,
    pub entries: Vec<Entry>,
    pub warnings: Vec<String>,
    pub dirs: usize,
    pub files: usize,
}

impl Listing {
    pub fn to_json(&self) -> String {
        let mut items = Vec::with_capacity(self.entries.len());
        for e in &self.entries {
            items.push(e.to_json());
        }
        let body = json::ok_object(&[
            ("path", json::q(&self.path)),
            ("parent", json::opt_q(self.parent.as_deref())),
            ("entries", json::arr(&items)),
            ("dirs", self.dirs.to_string()),
            ("files", self.files.to_string()),
            ("warnings", json::arr(&self.warnings.iter().map(|w| json::q(w)).collect::<Vec<_>>())),
        ]);
        body
    }
}

fn mtime_of(md: &fs::Metadata) -> i64 {
    match md.modified() {
        Ok(t) => match t.duration_since(UNIX_EPOCH) {
            Ok(d) => d.as_secs() as i64,
            Err(_) => 0,
        },
        Err(_) => 0,
    }
}

fn metadata_of(path: &Path) -> (Option<fs::Metadata>, bool, bool) {
    // (따라간 메타데이터, 심볼릭링크 여부, 깨진 링크 여부)
    let link_md = match fs::symlink_metadata(path) {
        Ok(m) => m,
        Err(_) => return (None, false, false),
    };
    if link_md.file_type().is_symlink() {
        match fs::metadata(path) {
            Ok(m) => (Some(m), true, false),
            Err(_) => (Some(link_md), true, true),
        }
    } else {
        (Some(link_md), false, false)
    }
}

/// 폴더 목록을 읽는다. `..` 항목을 맨 위에 넣고 폴더 우선으로 정렬한다.
pub fn list_dir(path: &str, opt: &ListOptions) -> FsResult<Listing> {
    let norm = normalize_path(path);
    let p = Path::new(&norm);

    let md = fs::metadata(p).map_err(|e| {
        let mut err = FsError::from_io(&e);
        err.detail = format!("{}: {}", norm, e);
        err
    })?;
    if !md.is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }

    let mut out: Vec<Entry> = Vec::new();
    let mut warnings: Vec<String> = Vec::new();

    if let Some(parent) = parent_path(&norm) {
        out.push(Entry {
            name: "..".to_string(),
            is_dir: true,
            size: 0,
            mtime: 0,
            hidden: false,
            symlink: false,
            broken: false,
            ext: String::new(),
        });
        let _ = parent;
    }

    let rd = fs::read_dir(p).map_err(|e| {
        let mut err = FsError::from_io(&e);
        err.detail = format!("{}: {}", norm, e);
        err
    })?;

    for item in rd {
        let de = match item {
            Ok(v) => v,
            Err(e) => {
                warnings.push(format!("항목을 읽지 못함: {}", e));
                continue;
            }
        };
        let name = de.file_name().to_string_lossy().to_string();
        if !opt.show_hidden && name.starts_with('.') {
            continue;
        }
        let full = de.path();
        let (meta, symlink, broken) = metadata_of(&full);
        let (is_dir, size, mtime) = match &meta {
            Some(m) => (m.is_dir(), if m.is_dir() { 0 } else { m.len() }, mtime_of(m)),
            None => (false, 0, 0),
        };
        out.push(Entry {
            name: name.clone(),
            is_dir,
            size,
            mtime,
            hidden: name.starts_with('.'),
            symlink,
            broken,
            ext: Entry::ext_of(&name),
        });
    }

    sort_entries(&mut out, opt);

    let dirs = out.iter().filter(|e| e.is_dir && e.name != "..").count();
    let files = out.iter().filter(|e| !e.is_dir).count();

    Ok(Listing {
        path: norm.clone(),
        parent: parent_path(&norm),
        entries: out,
        warnings,
        dirs,
        files,
    })
}

/// 정렬: `..` 는 항상 맨 위, 폴더가 파일보다 먼저.
pub fn sort_entries(entries: &mut [Entry], opt: &ListOptions) {
    entries.sort_by(|a, b| {
        if a.name == ".." && b.name != ".." {
            return Ordering::Less;
        }
        if b.name == ".." && a.name != ".." {
            return Ordering::Greater;
        }
        if a.is_dir != b.is_dir {
            return if a.is_dir { Ordering::Less } else { Ordering::Greater };
        }
        let mut o = match opt.sort {
            SortKey::Size => a.size.cmp(&b.size),
            SortKey::Time => a.mtime.cmp(&b.mtime),
            SortKey::Ext => a.ext.cmp(&b.ext).then_with(|| name_cmp(&a.name, &b.name)),
            SortKey::Name => name_cmp(&a.name, &b.name),
        };
        if o == Ordering::Equal && opt.sort != SortKey::Name {
            o = name_cmp(&a.name, &b.name);
        }
        if opt.desc {
            o.reverse()
        } else {
            o
        }
    });
}

fn name_cmp(a: &str, b: &str) -> Ordering {
    let la = a.to_lowercase();
    let lb = b.to_lowercase();
    la.cmp(&lb).then_with(|| a.cmp(b))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ext_rules() {
        assert_eq!(Entry::ext_of("a.txt"), "txt");
        assert_eq!(Entry::ext_of("A.JPG"), "jpg");
        assert_eq!(Entry::ext_of(".bashrc"), "");
        assert_eq!(Entry::ext_of("noext"), "");
        assert_eq!(Entry::ext_of("a.b.c"), "c");
    }

    #[test]
    fn sort_dir_first_name() {
        let mut v = vec![
            mk("b.txt", false, 10, 5),
            mk("A폴더", true, 0, 1),
            mk("a.txt", false, 3, 9),
            mk("..", true, 0, 0),
            mk("가나.txt", false, 1, 2),
        ];
        sort_entries(&mut v, &ListOptions::default());
        let names: Vec<&str> = v.iter().map(|e| e.name.as_str()).collect();
        assert_eq!(names, vec!["..", "A폴더", "a.txt", "b.txt", "가나.txt"]);
    }

    #[test]
    fn sort_size_desc() {
        let mut v = vec![mk("a", false, 1, 0), mk("b", false, 9, 0), mk("c", false, 5, 0)];
        sort_entries(
            &mut v,
            &ListOptions {
                sort: SortKey::Size,
                desc: true,
                show_hidden: false,
            },
        );
        let sizes: Vec<u64> = v.iter().map(|e| e.size).collect();
        assert_eq!(sizes, vec![9, 5, 1]);
    }

    fn mk(name: &str, is_dir: bool, size: u64, mtime: i64) -> Entry {
        Entry {
            name: name.to_string(),
            is_dir,
            size,
            mtime,
            hidden: name.starts_with('.'),
            symlink: false,
            broken: false,
            ext: Entry::ext_of(name),
        }
    }
}
