//! 복사/이동/이름변경/새 폴더/삭제 — MDIR 의 다중 선택 연산.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::{base_name, is_protected_path, normalize_path};

const EXDEV: i32 = 18;

#[derive(Debug, Default, Clone)]
pub struct OpReport {
    pub done: usize,
    pub skipped: usize,
    pub bytes: u64,
    pub failed: Vec<(String, String)>,
}

impl OpReport {
    pub fn fail(&mut self, path: &str, msg: impl Into<String>) {
        self.failed.push((path.to_string(), msg.into()));
    }

    pub fn summary(&self, label: &str) -> String {
        if self.done == 0 && self.failed.is_empty() {
            return format!("{}: 대상 없음", label);
        }
        let mut s = format!("{} {}개 완료", label, self.done);
        if self.skipped > 0 {
            s.push_str(&format!(", {}개 건너뜀", self.skipped));
        }
        if !self.failed.is_empty() {
            let first = &self.failed[0];
            s.push_str(&format!(", {}개 실패 ({})", self.failed.len(), first.1));
        }
        s
    }

    pub fn to_json(&self, label: &str) -> String {
        let fails: Vec<String> = self
            .failed
            .iter()
            .map(|(p, e)| format!("{{\"p\":{},\"e\":{}}}", json::q(p), json::q(e)))
            .collect();
        json::ok_object(&[
            ("done", self.done.to_string()),
            ("skipped", self.skipped.to_string()),
            ("bytes", self.bytes.to_string()),
            ("failed", json::arr(&fails)),
            ("msg", json::q(&self.summary(label))),
        ])
    }
}

fn exdev(e: &io::Error) -> bool {
    e.raw_os_error() == Some(EXDEV)
}

/// `child` 가 `parent` 안(자기 자신 포함)인지.
fn is_within(parent: &Path, child: &Path) -> bool {
    child == parent || child.starts_with(parent)
}

fn file_name_of(p: &Path) -> FsResult<String> {
    match p.file_name() {
        Some(n) => Ok(n.to_string_lossy().to_string()),
        None => Err(FsError::detail(ErrKind::Invalid, p.to_string_lossy())),
    }
}

/// 같은 폴더에 겹치지 않는 이름을 만든다: `이름 (2).txt`
pub fn unique_name(dir: &str, name: &str) -> String {
    let d = normalize_path(dir);
    let candidate = format!("{}/{}", if d == "/" { "" } else { &d }, name);
    if !Path::new(&candidate).exists() {
        return name.to_string();
    }
    let (stem, ext) = match name.rfind('.') {
        Some(i) if i > 0 => (&name[..i], &name[i..]),
        _ => (name, ""),
    };
    let mut n = 2;
    loop {
        let cand = if ext.is_empty() {
            format!("{} ({})", stem, n)
        } else {
            format!("{} ({}){}", stem, n, ext)
        };
        let full = format!("{}/{}", if d == "/" { "" } else { &d }, cand);
        if !Path::new(&full).exists() {
            return cand;
        }
        n += 1;
        if n > 9999 {
            return cand;
        }
    }
}

fn check_src(src: &Path) -> FsResult<()> {
    match fs::symlink_metadata(src) {
        Ok(_) => Ok(()),
        Err(e) => {
            let mut err = FsError::from_io(&e);
            err.detail = format!("{}: {}", src.to_string_lossy(), err.detail);
            Err(err)
        }
    }
}

fn copy_file(src: &Path, dst: &Path) -> Result<u64, FsError> {
    fs::copy(src, dst).map_err(|e| {
        let mut err = FsError::from_io(&e);
        err.detail = format!("{}: {}", base_name(&src.to_string_lossy()), err.detail);
        err
    })
}

/// 파일 하나 또는 폴더 트리를 `dst` 로 복사한다. 반환값은 복사한 바이트 수.
fn copy_tree(src: &Path, dst: &Path, depth: u32) -> Result<u64, FsError> {
    if depth > 64 {
        return Err(FsError::detail(ErrKind::Invalid, "폴더가 너무 깊습니다"));
    }
    let md = fs::symlink_metadata(src).map_err(|e| FsError::from_io(&e))?;

    if md.file_type().is_symlink() {
        // MDIR/DOS 처럼 링크는 대상 내용을 그대로 복사한다.
        let target_md = fs::metadata(src).map_err(|_| {
            FsError::detail(ErrKind::NotFound, format!("링크 대상 없음: {}", src.to_string_lossy()))
        })?;
        if target_md.is_dir() {
            let real = fs::canonicalize(src).map_err(|e| FsError::from_io(&e))?;
            return copy_tree(&real, dst, depth + 1);
        }
        return copy_file(src, dst);
    }

    if md.is_dir() {
        if dst.exists() && !dst.is_dir() {
            return Err(FsError::detail(ErrKind::Exists, format!("같은 이름의 파일이 있음: {}", dst.to_string_lossy())));
        }
        fs::create_dir_all(dst).map_err(|e| FsError::from_io(&e))?;
        let mut total = 0u64;
        let rd = fs::read_dir(src).map_err(|e| FsError::from_io(&e))?;
        for item in rd {
            let de = item.map_err(|e| FsError::from_io(&e))?;
            let child_src = de.path();
            let child_dst = dst.join(de.file_name());
            total += copy_tree(&child_src, &child_dst, depth + 1)?;
        }
        Ok(total)
    } else {
        if dst.is_dir() {
            return Err(FsError::detail(ErrKind::Exists, format!("같은 이름의 폴더가 있음: {}", dst.to_string_lossy())));
        }
        copy_file(src, dst)
    }
}

/// 복사: 여러 항목을 `dst_dir` 안으로.
pub fn copy_many(srcs: &[String], dst_dir: &str, overwrite: bool) -> OpReport {
    let mut rep = OpReport::default();
    let dst_norm = normalize_path(dst_dir);
    let dst_root = Path::new(&dst_norm);
    if !dst_root.is_dir() {
        rep.fail(dst_dir, "도착 폴더가 아닙니다");
        return rep;
    }
    for s in srcs {
        let s_norm = normalize_path(s);
        let src = Path::new(&s_norm);
        if check_src(src).is_err() {
            rep.fail(s, "출발 항목을 찾을 수 없습니다");
            continue;
        }
        let name = match file_name_of(src) {
            Ok(n) => n,
            Err(e) => {
                rep.fail(s, e.message());
                continue;
            }
        };
        if src.parent() == Some(dst_root) {
            rep.fail(s, "출발과 도착 폴더가 같습니다");
            continue;
        }
        let dst = dst_root.join(&name);
        if is_within(src, &dst) && src.is_dir() {
            rep.fail(s, "자기 자신의 하위 폴더로는 복사할 수 없습니다");
            continue;
        }
        if dst.exists() && !overwrite {
            rep.skipped += 1;
            continue;
        }
        match copy_tree(src, &dst, 0) {
            Ok(bytes) => {
                rep.done += 1;
                rep.bytes += bytes;
            }
            Err(e) => rep.fail(s, e.message()),
        }
    }
    rep
}

fn move_file(src: &Path, dst: &Path) -> Result<u64, FsError> {
    match fs::rename(src, dst) {
        Ok(_) => Ok(0),
        Err(e) if exdev(&e) => {
            // 다른 볼륨(내장 ↔ SD카드): 복사 후 지우기.
            let bytes = copy_file(src, dst)?;
            fs::remove_file(src).map_err(|e2| {
                FsError::detail(ErrKind::Io, format!("복사는 했으나 원본 삭제 실패: {}", e2))
            })?;
            Ok(bytes)
        }
        Err(e) => Err(FsError::from_io(&e)),
    }
}

fn move_tree(src: &Path, dst: &Path, depth: u32) -> Result<u64, FsError> {
    if depth > 64 {
        return Err(FsError::detail(ErrKind::Invalid, "폴더가 너무 깊습니다"));
    }
    let md = fs::symlink_metadata(src).map_err(|e| FsError::from_io(&e))?;

    if md.is_dir() && !md.file_type().is_symlink() {
        if !dst.exists() {
            if let Ok(()) = fs::rename(src, dst).map(|_| ()) {
                return Ok(0);
            }
            // rename 실패(다른 볼륨 등) → 항목별 이동으로 내려간다.
            fs::create_dir_all(dst).map_err(|e| FsError::from_io(&e))?;
            let mut total = 0u64;
            let rd = fs::read_dir(src).map_err(|e| FsError::from_io(&e))?;
            for item in rd {
                let de = item.map_err(|e| FsError::from_io(&e))?;
                total += move_tree(&de.path(), &dst.join(de.file_name()), depth + 1)?;
            }
            fs::remove_dir(src).map_err(|e| FsError::from_io(&e))?;
            return Ok(total);
        }
        // 도착에 같은 이름의 폴더가 있으면 합친다.
        if !dst.is_dir() {
            return Err(FsError::detail(ErrKind::Exists, "도착에 같은 이름의 파일이 있음"));
        }
        let mut total = 0u64;
        let rd = fs::read_dir(src).map_err(|e| FsError::from_io(&e))?;
        for item in rd {
            let de = item.map_err(|e| FsError::from_io(&e))?;
            total += move_tree(&de.path(), &dst.join(de.file_name()), depth + 1)?;
        }
        fs::remove_dir(src).map_err(|e| FsError::from_io(&e))?;
        Ok(total)
    } else {
        if dst.is_dir() {
            return Err(FsError::detail(ErrKind::Exists, "도착에 같은 이름의 폴더가 있음"));
        }
        move_file(src, dst)
    }
}

/// 이동: 여러 항목을 `dst_dir` 안으로.
pub fn move_many(srcs: &[String], dst_dir: &str, overwrite: bool) -> OpReport {
    let mut rep = OpReport::default();
    let dst_norm = normalize_path(dst_dir);
    let dst_root = Path::new(&dst_norm);
    if !dst_root.is_dir() {
        rep.fail(dst_dir, "도착 폴더가 아닙니다");
        return rep;
    }
    for s in srcs {
        let s_norm = normalize_path(s);
        let src = Path::new(&s_norm);
        if check_src(src).is_err() {
            rep.fail(s, "출발 항목을 찾을 수 없습니다");
            continue;
        }
        if is_protected_path(s) {
            rep.fail(s, "시스템 폴더는 이동할 수 없습니다");
            continue;
        }
        let name = match file_name_of(src) {
            Ok(n) => n,
            Err(e) => {
                rep.fail(s, e.message());
                continue;
            }
        };
        if src.parent() == Some(dst_root) {
            rep.fail(s, "출발과 도착 폴더가 같습니다");
            continue;
        }
        let dst = dst_root.join(&name);
        if is_within(src, &dst) {
            rep.fail(s, "자기 자신의 하위 폴더로는 이동할 수 없습니다");
            continue;
        }
        if dst.exists() && !overwrite {
            rep.skipped += 1;
            continue;
        }
        match move_tree(src, &dst, 0) {
            Ok(bytes) => {
                rep.done += 1;
                rep.bytes += bytes;
            }
            Err(e) => rep.fail(s, e.message()),
        }
    }
    rep
}

fn remove_tree(p: &Path, depth: u32) -> Result<(), FsError> {
    if depth > 96 {
        return Err(FsError::detail(ErrKind::Invalid, "폴더가 너무 깊습니다"));
    }
    let md = fs::symlink_metadata(p).map_err(|e| FsError::from_io(&e))?;
    if md.file_type().is_symlink() || !md.is_dir() {
        return fs::remove_file(p).map_err(|e| FsError::from_io(&e));
    }
    // 읽기 전용 폴더에서도 지울 수 있게 권한을 풀어 본다.
    let _ = set_writable(p);
    let rd = fs::read_dir(p).map_err(|e| FsError::from_io(&e))?;
    for item in rd {
        let de = item.map_err(|e| FsError::from_io(&e))?;
        remove_tree(&de.path(), depth + 1)?;
    }
    fs::remove_dir(p).map_err(|e| FsError::from_io(&e))
}

fn set_writable(p: &Path) -> io::Result<()> {
    let md = fs::symlink_metadata(p)?;
    if md.is_dir() {
        let mut perm = md.permissions();
        #[allow(clippy::permissions_set_readonly_false)]
        perm.set_readonly(false);
        let _ = fs::set_permissions(p, perm);
    }
    Ok(())
}

/// 삭제: 여러 항목을 재귀 삭제.
pub fn delete_many(paths: &[String]) -> OpReport {
    let mut rep = OpReport::default();
    for s in paths {
        let s_norm = normalize_path(s);
        let p = Path::new(&s_norm);
        if is_protected_path(s) || file_name_of(p).is_err() {
            rep.fail(s, "시스템 폴더는 삭제할 수 없습니다");
            continue;
        }
        if fs::symlink_metadata(p).is_err() {
            rep.fail(s, "이미 없습니다");
            continue;
        }
        match remove_tree(p, 0) {
            Ok(()) => rep.done += 1,
            Err(e) => rep.fail(s, e.message()),
        }
    }
    rep
}

/// 이름 변경. 성공하면 새 경로를 돌려준다.
pub fn rename_entry(path: &str, new_name: &str) -> FsResult<String> {
    let path_norm = normalize_path(path);
    let p = Path::new(&path_norm);
    let name = new_name.trim();
    if name.is_empty() {
        return Err(FsError::detail(ErrKind::Invalid, "빈 이름"));
    }
    if name.contains('/') {
        return Err(FsError::detail(ErrKind::Invalid, "이름에 '/' 는 쓸 수 없습니다"));
    }
    if name == "." || name == ".." {
        return Err(FsError::detail(ErrKind::Invalid, "쓸 수 없는 이름입니다"));
    }
    let parent = match p.parent() {
        Some(d) => d.to_path_buf(),
        None => return Err(FsError::detail(ErrKind::Invalid, path)),
    };
    let dst = parent.join(name);
    if dst.exists() {
        return Err(FsError::detail(ErrKind::Exists, name));
    }
    fs::rename(p, &dst).map_err(|e| {
        if exdev(&e) {
            FsError::detail(ErrKind::Io, "이 볼륨에서는 이름을 바꿀 수 없습니다")
        } else {
            FsError::from_io(&e)
        }
    })?;
    Ok(dst.to_string_lossy().to_string())
}

/// 새 폴더 만들기. 성공하면 새 경로.
pub fn make_dir(parent: &str, name: &str) -> FsResult<String> {
    let parent_n = normalize_path(parent);
    let name = name.trim();
    if name.is_empty() {
        return Err(FsError::detail(ErrKind::Invalid, "빈 이름"));
    }
    if name.contains('/') {
        return Err(FsError::detail(ErrKind::Invalid, "이름에 '/' 는 쓸 수 없습니다"));
    }
    let dst: PathBuf = Path::new(&parent_n).join(name);
    if dst.exists() {
        return Err(FsError::detail(ErrKind::Exists, name));
    }
    fs::create_dir(&dst).map_err(|e| FsError::from_io(&e))?;
    Ok(dst.to_string_lossy().to_string())
}

/// 새 폴더 만들기(겹치면 `새 폴더 (2)`).
pub fn make_dir_unique(parent: &str, base: &str) -> FsResult<String> {
    let name = unique_name(parent, base);
    make_dir(parent, &name)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::list::{list_dir, ListOptions};

    fn tmpdir(tag: &str) -> PathBuf {
        let mut p = std::env::temp_dir();
        p.push(format!(
            "mdir-test-{}-{}-{}",
            tag,
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|d| d.as_nanos())
                .unwrap_or(0)
        ));
        fs::create_dir_all(&p).unwrap();
        p
    }

    #[test]
    fn copy_folder_with_korean_names() {
        let root = tmpdir("copy");
        let src = root.join("사진 모음");
        fs::create_dir_all(src.join("2026")).unwrap();
        fs::write(src.join("2026/한글 파일.txt"), b"hello").unwrap();
        fs::write(src.join("메모.txt"), "내용").unwrap();
        let dst = root.join("백업");
        fs::create_dir_all(&dst).unwrap();

        let rep = copy_many(&[src.to_string_lossy().to_string()], &dst.to_string_lossy(), true);
        assert_eq!(rep.done, 1, "failed={:?}", rep.failed);
        assert_eq!(fs::read(dst.join("사진 모음/2026/한글 파일.txt")).unwrap(), b"hello");
        assert_eq!(fs::read_to_string(dst.join("사진 모음/메모.txt")).unwrap(), "내용");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn move_then_listing_has_parent_entry() {
        let root = tmpdir("move");
        fs::write(root.join("a.txt"), b"1").unwrap();
        let sub = root.join("sub");
        fs::create_dir_all(&sub).unwrap();
        let rep = move_many(&[root.join("a.txt").to_string_lossy().to_string()], &sub.to_string_lossy(), true);
        assert_eq!(rep.done, 1);
        assert!(!root.join("a.txt").exists());
        assert!(sub.join("a.txt").exists());

        let l = list_dir(&sub.to_string_lossy(), &ListOptions::default()).unwrap();
        assert_eq!(l.entries[0].name, "..");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn refuses_copy_into_own_subfolder() {
        let root = tmpdir("self");
        let dir = root.join("d");
        fs::create_dir_all(dir.join("in")).unwrap();
        let rep = copy_many(&[dir.to_string_lossy().to_string()], &dir.join("in").to_string_lossy(), true);
        assert_eq!(rep.done, 0);
        assert!(!rep.failed.is_empty());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn overwrite_and_skip_rules() {
        let root = tmpdir("ow");
        let a = root.join("a.txt");
        fs::write(&a, b"new").unwrap();
        let dst = root.join("dst");
        fs::create_dir_all(&dst).unwrap();
        fs::write(dst.join("a.txt"), b"old").unwrap();

        let rep = copy_many(&[a.to_string_lossy().to_string()], &dst.to_string_lossy(), false);
        assert_eq!(rep.skipped, 1);
        assert_eq!(fs::read(dst.join("a.txt")).unwrap(), b"old");

        let rep = copy_many(&[a.to_string_lossy().to_string()], &dst.to_string_lossy(), true);
        assert_eq!(rep.done, 1);
        assert_eq!(fs::read(dst.join("a.txt")).unwrap(), b"new");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn delete_protected_path_is_refused() {
        let rep = delete_many(&["/".to_string(), "/storage/emulated/0".to_string()]);
        assert_eq!(rep.done, 0);
        assert_eq!(rep.failed.len(), 2);
    }

    #[test]
    fn rename_and_unique_name() {
        let root = tmpdir("ren");
        fs::write(root.join("a.txt"), b"1").unwrap();
        let newp = rename_entry(&root.join("a.txt").to_string_lossy(), "b.txt").unwrap();
        assert!(newp.ends_with("b.txt"));
        assert!(rename_entry(&newp, "b.txt").is_err());
        assert!(rename_entry(&newp, "x/y").is_err());

        fs::write(root.join("b.txt"), b"2").unwrap();
        assert_eq!(unique_name(&root.to_string_lossy(), "b.txt"), "b (2).txt");
        let _ = fs::remove_dir_all(root);
    }
}
