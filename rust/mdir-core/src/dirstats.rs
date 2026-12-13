//! 폴더 하나의 **파일 개수 · 하위 폴더 개수 · 총 용량** (v1.0.25).
//!
//! [파일 정보] 창에서 커서가 폴더(`<DIR>`)에 서면 이 모듈이 그 폴더 아래를 전부 훑어
//! `파일 12개 · 폴더 3개 · 총 1.25 GB` 를 만든다. 큰 폴더(사진 수만 장)에서도 앱이 멈추지
//! 않도록 두 가지를 지킨다.
//!
//!   1. **멈춤** — `stop()` 이 true 를 돌려주면 다음 항목에서 곧바로 끝낸다(JNI 쪽 세대 번호).
//!      커서가 다른 항목으로 넘어가면 부르는 쪽이 false 를 돌려주게 바꾼다.
//!   2. **안전** — 심볼릭 링크는 따라가지 않는다(`symlink_metadata` 로만 본다). 링크 고리가
//!      있어도 끝나고, 없는 권한의 폴더는 세기만 하고 건너뛴 뒤 계속 간다. 깊이도 {@link MAX_DEPTH}
//!      에서 멈춘다.
//!
//! 세는 규칙
//!   · `files` — 보통 파일 개수 (숨김 파일도 센다 — 용량은 실제 쓰인 양이어야 한다)
//!   · `dirs`  — 기준 폴더 **아래의** 폴더 개수 (기준 폴더 자신은 빼고, 숨김 폴더도 센다)
//!   · `bytes` — 보통 파일 크기의 합 (링크·장치 파일은 세지 않는다)
//!
//! 오류는 `errors` 에 개수만 담고 계속 간다 — 읽지 못한 폴더 하나 때문에 값 전체를 버리지 않는다.

use std::fs;
use std::path::{Path, PathBuf};
use std::time::Instant;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

/// 이보다 깊은 폴더는 세지 않는다 — 깊은 트리에서도 끝나게 하는 안전선.
pub const MAX_DEPTH: u32 = 64;

/// 폴더 하나를 훑은 결과.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DirStats {
    pub root: String,
    /// 보통 파일 개수.
    pub files: u64,
    /// 기준 폴더 아래의 폴더 개수.
    pub dirs: u64,
    /// 보통 파일 크기의 합 (바이트).
    pub bytes: u64,
    /// 읽지 못해 건너뛴 항목·폴더 수.
    pub errors: u32,
    /// `stop()` 이 멈추라고 해서 중간에 끝났는가 — 이때 개수·용량은 덜 센 값이다.
    pub cancelled: bool,
    /// {@link MAX_DEPTH} 에 닿아 더 깊이 못 들어갔는가.
    pub limited: bool,
    /// 걸린 시간 (ms).
    pub ms: u64,
}

impl DirStats {
    pub fn to_json(&self) -> String {
        json::ok_object(&[
            ("root", json::q(&self.root)),
            ("files", self.files.to_string()),
            ("dirs", self.dirs.to_string()),
            ("bytes", self.bytes.to_string()),
            ("errors", self.errors.to_string()),
            ("cancelled", self.cancelled.to_string()),
            ("limited", self.limited.to_string()),
            ("ms", self.ms.to_string()),
        ])
    }
}

/// `root` 폴더 아래를 훑어 개수·용량을 센다.
///
/// `stop` 은 항목 하나를 볼 때마다 불린다 — true 를 돌려주면 그 자리에서 멈추고
/// `cancelled: true` 로 끝난다(커서가 다른 항목으로 넘어갔을 때).
pub fn stats(root: &str, stop: &dyn Fn() -> bool) -> FsResult<DirStats> {
    let started = Instant::now();
    let norm = normalize_path(root);
    let root_path = Path::new(&norm);

    let md = match fs::symlink_metadata(root_path) {
        Ok(m) => m,
        Err(e) => {
            let mut err = FsError::from_io(&e);
            if err.detail.is_empty() {
                err.detail = norm.clone();
            }
            return Err(err);
        }
    };
    if md.file_type().is_symlink() || !md.is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }

    let mut out = DirStats {
        root: norm.clone(),
        files: 0,
        dirs: 0,
        bytes: 0,
        errors: 0,
        cancelled: false,
        limited: false,
        ms: 0,
    };

    // 넓이 우선으로 훑는다 — 깊은 트리에서도 재귀 없이 돌아 panic 위험이 없다.
    let mut stack: Vec<(PathBuf, u32)> = vec![(root_path.to_path_buf(), 0)];
    while let Some((dir, depth)) = stack.pop() {
        let rd = match fs::read_dir(&dir) {
            Ok(v) => v,
            Err(_) => {
                out.errors = out.errors.saturating_add(1);
                continue;
            }
        };
        for item in rd {
            if stop() {
                out.cancelled = true;
                out.ms = started.elapsed().as_millis() as u64;
                return Ok(out);
            }
            let de = match item {
                Ok(v) => v,
                Err(_) => {
                    out.errors = out.errors.saturating_add(1);
                    continue;
                }
            };
            let path = de.path();
            let md = match fs::symlink_metadata(&path) {
                Ok(m) => m,
                Err(_) => {
                    out.errors = out.errors.saturating_add(1);
                    continue;
                }
            };
            let ft = md.file_type();
            if ft.is_symlink() {
                continue; // 고리·다른 볼륨으로 새지 않게 링크는 따라가지 않는다
            }
            if ft.is_dir() {
                out.dirs = out.dirs.saturating_add(1);
                if depth >= MAX_DEPTH {
                    out.limited = true;
                } else {
                    stack.push((path, depth + 1));
                }
            } else if ft.is_file() {
                out.files = out.files.saturating_add(1);
                out.bytes = out.bytes.saturating_add(md.len());
            }
        }
    }

    out.ms = started.elapsed().as_millis() as u64;
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;

    fn tmp(name: &str) -> PathBuf {
        let p = std::env::temp_dir().join(format!("mdir-dirstats-{}-{}", name, std::process::id()));
        let _ = fs::remove_dir_all(&p);
        fs::create_dir_all(&p).unwrap();
        p
    }

    #[test]
    fn counts_files_dirs_and_bytes() {
        let root = tmp("basic");
        fs::write(root.join("a.txt"), b"12345").unwrap();          // 5
        fs::write(root.join("b.bin"), b"abc").unwrap();            // 3
        fs::create_dir_all(root.join("하위/더깊이")).unwrap();
        fs::write(root.join("하위/한글.txt"), b"1234567").unwrap(); // 7
        fs::write(root.join("하위/더깊이/c.dat"), b"x").unwrap();   // 1
        // 숨김 파일·폴더도 센다 (용량은 실제 쓰인 양)
        fs::write(root.join(".숨김.txt"), b"12").unwrap();          // 2

        let s = stats(&root.to_string_lossy(), &|| false).unwrap();
        assert_eq!(s.files, 5);   // a.txt · b.bin · 하위/한글.txt · 하위/더깊이/c.dat · .숨김.txt
        assert_eq!(s.dirs, 2);      // 하위 · 하위/더깊이 (기준 폴더는 빼고)
        assert_eq!(s.bytes, 18);    // 5+3+7+1+2
        assert!(!s.cancelled);
        assert!(!s.limited);
        assert!(s.to_json().contains("\"ok\":true"));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn empty_folder_is_zero() {
        let root = tmp("empty");
        let s = stats(&root.to_string_lossy(), &|| false).unwrap();
        assert_eq!((s.files, s.dirs, s.bytes), (0, 0, 0));
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn stop_cancels_quickly() {
        let root = tmp("cancel");
        for i in 0..200 {
            fs::write(root.join(format!("f{}.txt", i)), b"1234567890").unwrap();
        }
        // 세 번째 항목에서 이미 멈춘다 → 전부 세지 못한 값으로 cancelled
        let n = std::cell::Cell::new(0u32);
        let s = stats(&root.to_string_lossy(), &|| {
            let v = n.get() + 1;
            n.set(v);
            v > 3
        })
        .unwrap();
        assert!(s.cancelled, "cancelled 여야 한다: {:?}", s);
        assert!(s.files < 200, "일부만 세야 한다: {:?}", s);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn symlink_loop_is_not_followed() {
        let root = tmp("loop");
        fs::create_dir_all(root.join("안")).unwrap();
        fs::write(root.join("안/t.txt"), b"1234").unwrap();
        #[cfg(unix)]
        {
            let _ = std::os::unix::fs::symlink(&root, root.join("안/고리"));
            let _ = std::os::unix::fs::symlink(root.join("안/t.txt"), root.join("파일링크"));
        }
        let s = stats(&root.to_string_lossy(), &|| false).unwrap();
        // 고리(안/고리 → root)를 따라가면 끝나지 않는다. 파일 링크도 세지 않는다.
        assert_eq!(s.dirs, 1);
        assert_eq!(s.files, 1);
        assert_eq!(s.bytes, 4);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn file_and_missing_path_are_not_dir() {
        let root = tmp("notdir");
        let f = root.join("x.txt");
        fs::write(&f, b"1").unwrap();
        assert!(stats(&f.to_string_lossy(), &|| false).is_err());
        assert!(stats("/no/such/dir/for/dirstats", &|| false).is_err());
        let _ = fs::remove_dir_all(&root);
    }
}
