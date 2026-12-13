//! `[사진파일]`·`[사진폴더]`·`[음악파일]`·`[영상파일]` … — 종류별 미디어 스캐너 (v1.0.12).
//!
//! `recent.rs` 와 같은 방식으로 저장소를 얕게(최대 [`MAX_DEPTH`] 단계) 훑되, 고른 종류의
//! 파일만 모은다. `Android/data`·`Android/obb`·숨김 폴더는 건너뛴다.
//!
//!   · [`media_files`]   — 해당 종류 **파일만** 수정 시각 최신순(내림차순)
//!   · [`media_folders`] — 해당 종류 파일이 1개 이상 든 **폴더만**, 폴더 안 가장 최신 파일의
//!                         수정 시각 내림차순 (폴더를 탭하면 그 폴더로 바로 간다)
//!
//! 사진·음악·영상 확장자는 Java 쪽 `MediaScan` 과 같아야 한다(JVM 시험이 둘을 맞춰 본다).

use std::collections::HashMap;
use std::fs;
use std::path::Path;
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

/// Java `MdirCore.KIND_PHOTO` 와 값이 같아야 한다.
pub const KIND_PHOTO: i32 = 0;
/// Java `MdirCore.KIND_AUDIO` 와 값이 같아야 한다.
pub const KIND_AUDIO: i32 = 1;
/// Java `MdirCore.KIND_VIDEO` 와 값이 같아야 한다.
pub const KIND_VIDEO: i32 = 2;

pub const PHOTO_EXTS: &[&str] = &["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif"];
pub const AUDIO_EXTS: &[&str] = &["mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "wma"];
pub const VIDEO_EXTS: &[&str] = &["mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v"];

/// 이보다 깊이 들어가지는 않는다.
const MAX_DEPTH: u32 = 10;
/// 이만큼 항목을 보면 멈춘다 (아주 큰 저장소에서도 몇 초 안에 끝나게).
/// v1.0.13 — MediaStore 를 못 읽을 때의 폴백이라 `DCIM`·`Pictures` 가 밀리지 않게 넉넉히 둔다.
const MAX_SCANNED: usize = 200_000;
/// 한 번에 돌려주는 파일·폴더 수의 기본값과 상한.
/// v1.0.24 — 파일 상한을 5,000 → 100,000 으로 늘렸다(Java `MediaStoreQuery.MAX_FILES` 와 같은 값).
const DEFAULT_FILES: usize = 500;
const MAX_FILES: usize = 100_000;
const DEFAULT_FOLDERS: usize = 300;
const MAX_FOLDERS: usize = 2_000;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MediaKind {
    Photo,
    Audio,
    Video,
}

impl MediaKind {
    /// Java `MdirCore.KIND_*` 값을 우리 종류로. 모르는 값이면 None.
    pub fn from_i32(v: i32) -> Option<MediaKind> {
        match v {
            KIND_PHOTO => Some(MediaKind::Photo),
            KIND_AUDIO => Some(MediaKind::Audio),
            KIND_VIDEO => Some(MediaKind::Video),
            _ => None,
        }
    }

    pub fn as_i32(self) -> i32 {
        match self {
            MediaKind::Photo => KIND_PHOTO,
            MediaKind::Audio => KIND_AUDIO,
            MediaKind::Video => KIND_VIDEO,
        }
    }

    /// 이 종류의 확장자들 (점 없이, 소문자).
    pub fn exts(self) -> &'static [&'static str] {
        match self {
            MediaKind::Photo => PHOTO_EXTS,
            MediaKind::Audio => AUDIO_EXTS,
            MediaKind::Video => VIDEO_EXTS,
        }
    }

    /// JSON·메시지에 쓰는 짧은 이름.
    pub fn key(self) -> &'static str {
        match self {
            MediaKind::Photo => "photo",
            MediaKind::Audio => "audio",
            MediaKind::Video => "video",
        }
    }

    /// 파일 이름이 이 종류인가 (확장자 비교는 대소문자를 가리지 않는다).
    pub fn matches(self, name: &str) -> bool {
        let e = ext_of(name);
        if e.is_empty() {
            return false;
        }
        self.exts().iter().any(|x| *x == e)
    }
}

fn ext_of(name: &str) -> String {
    match name.rfind('.') {
        Some(0) | None => String::new(),
        Some(i) => name[i + 1..].to_lowercase(),
    }
}

#[derive(Debug, Clone)]
pub struct MediaItem {
    pub path: String,
    pub name: String,
    pub size: u64,
    /// 유닉스 시간(초).
    pub mtime: i64,
    pub ext: String,
}

/// `media_files` 결과 — 파일만.
#[derive(Debug)]
pub struct MediaReport {
    pub root: String,
    pub kind: MediaKind,
    pub items: Vec<MediaItem>,
    pub scanned: usize,
    pub errors: usize,
    pub truncated: bool,
}

/// `media_folders` 결과 — 폴더만.
#[derive(Debug)]
pub struct FolderItem {
    pub path: String,
    pub name: String,
    /// 이 폴더 안에서 찾은 해당 종류 파일 수.
    pub count: usize,
    /// 그 중 가장 최신 파일의 수정 시각(초).
    pub mtime: i64,
}

#[derive(Debug)]
pub struct FolderReport {
    pub root: String,
    pub kind: MediaKind,
    pub items: Vec<FolderItem>,
    pub scanned: usize,
    pub errors: usize,
    pub truncated: bool,
}

impl MediaReport {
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
            ("kind", json::q(self.kind.key())),
            ("folders", "false".to_string()),
            ("items", json::arr(&items)),
            ("count", self.items.len().to_string()),
            ("scanned", self.scanned.to_string()),
            ("errors", self.errors.to_string()),
            ("truncated", self.truncated.to_string()),
        ])
    }
}

impl FolderReport {
    pub fn to_json(&self) -> String {
        let items: Vec<String> = self
            .items
            .iter()
            .map(|i| {
                format!(
                    "{{\"p\":{},\"n\":{},\"d\":true,\"s\":0,\"t\":{},\"x\":\"\",\"c\":{}}}",
                    json::q(&i.path),
                    json::q(&i.name),
                    i.mtime,
                    i.count
                )
            })
            .collect();
        json::ok_object(&[
            ("root", json::q(&self.root)),
            ("kind", json::q(self.kind.key())),
            ("folders", "true".to_string()),
            ("items", json::arr(&items)),
            ("count", self.items.len().to_string()),
            ("scanned", self.scanned.to_string()),
            ("errors", self.errors.to_string()),
            ("truncated", self.truncated.to_string()),
        ])
    }
}

/// 훑지 않는 폴더인가. 숨김 폴더와 `Android/data`, `Android/obb`, `Android/media` 는 제외한다.
/// (`Android/media` 아래에는 앱별 캐시·음성 파일이 수만 개씩 쌓이고, 그 안의 사진·영상은
///  MediaStore 가 따로 알려 주므로 폴백 스캐너에서는 통째로 건너뛴다 — v1.0.13)
fn skip_dir(parent_name: &str, name: &str, show_hidden: bool) -> bool {
    if !show_hidden && name.starts_with('.') {
        return true;
    }
    if parent_name == "Android" && (name == "data" || name == "obb" || name == "media") {
        return true;
    }
    if name == "LOST.DIR" || name == ".thumbnails" {
        return true;
    }
    false
}

/// 훑는 중에 만난 파일 하나 — 폴더로 모을 때 부모 경로도 필요하다.
struct Found {
    path: String,
    name: String,
    size: u64,
    mtime: i64,
    parent: String,
    parent_name: String,
}

struct WalkState {
    found: Vec<Found>,
    scanned: usize,
    errors: usize,
    truncated: bool,
}

fn walk(dir: &Path, parent_name: &str, kind: MediaKind, show_hidden: bool, depth: u32, st: &mut WalkState) {
    if depth > MAX_DEPTH {
        return;
    }
    if st.scanned >= MAX_SCANNED {
        st.truncated = true;
        return;
    }
    let rd = match fs::read_dir(dir) {
        Ok(v) => v,
        Err(_) => {
            st.errors += 1;
            return;
        }
    };
    let dir_path = dir.to_string_lossy().to_string();
    let dir_name = match dir.file_name() {
        Some(n) => n.to_string_lossy().to_string(),
        None => parent_name.to_string(),
    };
    for item in rd {
        if st.scanned >= MAX_SCANNED {
            st.truncated = true;
            return;
        }
        let de = match item {
            Ok(v) => v,
            Err(_) => {
                st.errors += 1;
                continue;
            }
        };
        let name = de.file_name().to_string_lossy().to_string();
        if !show_hidden && name.starts_with('.') {
            continue;
        }
        st.scanned += 1;
        let path = de.path();
        let md = match fs::symlink_metadata(&path) {
            Ok(m) => m,
            Err(_) => {
                st.errors += 1;
                continue;
            }
        };
        let is_link = md.file_type().is_symlink();
        let is_dir = md.is_dir() && !is_link;
        if is_dir {
            if skip_dir(&dir_name, &name, show_hidden) {
                continue;
            }
            walk(&path, &dir_name, kind, show_hidden, depth + 1, st);
            continue;
        }
        if is_link || !md.is_file() {
            continue;
        }
        if !kind.matches(&name) {
            continue;
        }
        let mtime = md
            .modified()
            .ok()
            .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0);
        st.found.push(Found {
            path: path.to_string_lossy().to_string(),
            name: name.clone(),
            size: md.len(),
            mtime,
            parent: dir_path.clone(),
            parent_name: dir_name.clone(),
        });
    }
}

fn check_root(root: &str) -> FsResult<String> {
    let norm = normalize_path(root);
    if !Path::new(&norm).is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }
    Ok(norm)
}

fn scan(root: &str, kind: MediaKind, show_hidden: bool) -> FsResult<(String, WalkState)> {
    let norm = check_root(root)?;
    let mut st = WalkState {
        found: Vec::new(),
        scanned: 0,
        errors: 0,
        truncated: false,
    };
    walk(Path::new(&norm), "", kind, show_hidden, 0, &mut st);
    Ok((norm, st))
}

/// `root` 아래에서 `kind` 종류 파일 `max` 개를 최신순으로 고른다.
pub fn media_files(root: &str, kind: MediaKind, max: usize, show_hidden: bool) -> FsResult<MediaReport> {
    let cap = if max == 0 { DEFAULT_FILES } else { max.min(MAX_FILES) };
    let (norm, st) = scan(root, kind, show_hidden)?;
    let mut items: Vec<MediaItem> = st
        .found
        .into_iter()
        .map(|f| {
            let ext = ext_of(&f.name);
            MediaItem {
                path: f.path,
                name: f.name,
                size: f.size,
                mtime: f.mtime,
                ext,
            }
        })
        .collect();
    // 최신순. 같은 시각이면 이름순(ㄱ…)으로 안정되게.
    items.sort_by(|a, b| {
        b.mtime
            .cmp(&a.mtime)
            .then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase()))
            .then_with(|| a.name.cmp(&b.name))
    });
    items.truncate(cap);
    Ok(MediaReport {
        root: norm,
        kind,
        items,
        scanned: st.scanned,
        errors: st.errors,
        truncated: st.truncated,
    })
}

/// `root` 아래에서 `kind` 종류 파일이 1개 이상 든 폴더를 최신 파일 순으로 고른다.
/// `root` 폴더 자체는 목록에 넣지 않는다(맨 위로 돌아가는 것은 [..] 의 몫).
pub fn media_folders(root: &str, kind: MediaKind, max: usize, show_hidden: bool) -> FsResult<FolderReport> {
    let cap = if max == 0 { DEFAULT_FOLDERS } else { max.min(MAX_FOLDERS) };
    let (norm, st) = scan(root, kind, show_hidden)?;
    let mut agg: HashMap<String, FolderItem> = HashMap::new();
    for f in st.found {
        if f.parent == norm {
            continue; // 저장소 맨 위에 흩어진 파일은 폴더 목록에 넣지 않는다
        }
        match agg.get_mut(&f.parent) {
            Some(it) => {
                it.count += 1;
                if f.mtime > it.mtime {
                    it.mtime = f.mtime;
                }
            }
            None => {
                agg.insert(
                    f.parent.clone(),
                    FolderItem {
                        path: f.parent,
                        name: f.parent_name,
                        count: 1,
                        mtime: f.mtime,
                    },
                );
            }
        }
    }
    let mut items: Vec<FolderItem> = agg.into_values().collect();
    items.sort_by(|a, b| {
        b.mtime
            .cmp(&a.mtime)
            .then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase()))
            .then_with(|| a.name.cmp(&b.name))
    });
    items.truncate(cap);
    Ok(FolderReport {
        root: norm,
        kind,
        items,
        scanned: st.scanned,
        errors: st.errors,
        truncated: st.truncated,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{Duration, SystemTime};

    fn touch(path: &Path, body: &str, secs_ago: u64) {
        fs::write(path, body.as_bytes()).unwrap();
        let t = SystemTime::now()
            .checked_sub(Duration::from_secs(secs_ago))
            .unwrap();
        let f = fs::OpenOptions::new().write(true).open(path).unwrap();
        f.set_modified(t).unwrap();
    }

    fn tmp(tag: &str) -> std::path::PathBuf {
        std::env::temp_dir().join(format!("mdir-media-{}-{}", tag, std::process::id()))
    }

    #[test]
    fn extension_rules() {
        for e in PHOTO_EXTS {
            assert!(MediaKind::Photo.matches(&format!("사진.{}", e)), "{}", e);
            assert!(!MediaKind::Audio.matches(&format!("사진.{}", e)), "{}", e);
            assert!(!MediaKind::Video.matches(&format!("사진.{}", e)), "{}", e);
        }
        assert!(MediaKind::Photo.matches("IMG_0001.JPG"));
        assert!(MediaKind::Photo.matches("a.HEIC"));
        assert!(MediaKind::Audio.matches("노래.WMA"));
        assert!(MediaKind::Audio.matches("voice.opus"));
        assert!(MediaKind::Video.matches("clip.M4V"));
        assert!(!MediaKind::Photo.matches("사진"));
        assert!(!MediaKind::Photo.matches(".jpg")); // 점으로 시작하는 이름은 확장자가 아니다
        assert!(!MediaKind::Audio.matches("문서.hwp"));
        assert_eq!(MediaKind::from_i32(0), Some(MediaKind::Photo));
        assert_eq!(MediaKind::from_i32(1), Some(MediaKind::Audio));
        assert_eq!(MediaKind::from_i32(2), Some(MediaKind::Video));
        assert_eq!(MediaKind::from_i32(3), None);
        assert_eq!(MediaKind::from_i32(-1), None);
        assert_eq!(MediaKind::Audio.as_i32(), 1);
        assert_eq!(MediaKind::Video.key(), "video");
    }

    #[test]
    fn files_only_that_kind_newest_first() {
        let root = tmp("files");
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("DCIM/Camera")).unwrap();
        fs::create_dir_all(root.join("Music")).unwrap();
        fs::create_dir_all(root.join("Movies")).unwrap();
        fs::create_dir_all(root.join("Android/data/com.example")).unwrap();
        fs::create_dir_all(root.join("Android/media/com.whatsapp")).unwrap();
        fs::create_dir_all(root.join(".hidden")).unwrap();

        touch(&root.join("DCIM/Camera/새 사진.jpg"), "a", 5);
        touch(&root.join("DCIM/Camera/옛 사진.PNG"), "b", 50);
        touch(&root.join("Music/노래.mp3"), "c", 10);
        touch(&root.join("Movies/영상.mp4"), "d", 3);
        touch(&root.join("Android/data/com.example/cache.jpg"), "e", 1);
        touch(&root.join("Android/media/com.whatsapp/사진.jpg"), "f", 1);
        touch(&root.join(".hidden/숨김.jpg"), "g", 2);
        touch(&root.join("DCIM/Camera/메모.txt"), "h", 1);

        let rep = media_files(&root.to_string_lossy(), MediaKind::Photo, 100, false).unwrap();
        let names: Vec<&str> = rep.items.iter().map(|i| i.name.as_str()).collect();
        assert_eq!(names, vec!["새 사진.jpg", "옛 사진.PNG"]);
        assert_eq!(rep.items[0].ext, "jpg");
        assert_eq!(rep.items[1].ext, "png"); // 확장자는 소문자로
        assert!(rep.items.windows(2).all(|w| w[0].mtime >= w[1].mtime));
        assert!(!rep.truncated);
        assert_eq!(rep.root, root.to_string_lossy());

        let audio = media_files(&root.to_string_lossy(), MediaKind::Audio, 100, false).unwrap();
        assert_eq!(audio.items.len(), 1);
        assert_eq!(audio.items[0].name, "노래.mp3");

        let video = media_files(&root.to_string_lossy(), MediaKind::Video, 100, false).unwrap();
        assert_eq!(video.items.len(), 1);
        assert_eq!(video.items[0].name, "영상.mp4");

        // 숨김을 보라고 해도 Android/data·Android/media 는 건너뛴다.
        let with_hidden = media_files(&root.to_string_lossy(), MediaKind::Photo, 100, true).unwrap();
        let hnames: Vec<&str> = with_hidden.items.iter().map(|i| i.name.as_str()).collect();
        assert_eq!(hnames, vec!["숨김.jpg", "새 사진.jpg", "옛 사진.PNG"]);

        // max 로 끊긴다.
        let two = media_files(&root.to_string_lossy(), MediaKind::Photo, 1, false).unwrap();
        assert_eq!(two.items.len(), 1);
        assert_eq!(two.items[0].name, "새 사진.jpg");

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn folders_only_with_that_kind_and_newest_first() {
        let root = tmp("folders");
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("Pictures/여행")).unwrap();
        fs::create_dir_all(root.join("Pictures/가족")).unwrap();
        fs::create_dir_all(root.join("Music")).unwrap();
        fs::create_dir_all(root.join("빈 폴더")).unwrap();

        touch(&root.join("Pictures/여행/a.jpg"), "a", 40);
        touch(&root.join("Pictures/여행/b.jpg"), "b", 30);
        touch(&root.join("Pictures/가족/c.jpg"), "c", 10);
        touch(&root.join("Music/노래.mp3"), "d", 5);
        touch(&root.join("맨 위 사진.jpg"), "e", 1); // 저장소 맨 위 — 폴더 목록에는 안 나온다

        let rep = media_folders(&root.to_string_lossy(), MediaKind::Photo, 100, false).unwrap();
        let names: Vec<&str> = rep.items.iter().map(|i| i.name.as_str()).collect();
        assert_eq!(names, vec!["가족", "여행"]);
        assert_eq!(rep.items[0].count, 1);
        assert_eq!(rep.items[1].count, 2);
        assert!(rep.items[0].path.ends_with("Pictures/가족"));
        assert!(rep.items[0].mtime > rep.items[1].mtime);

        let audio = media_folders(&root.to_string_lossy(), MediaKind::Audio, 100, false).unwrap();
        assert_eq!(audio.items.len(), 1);
        assert_eq!(audio.items[0].name, "Music");

        // 영상은 하나도 없다 — 빈 목록(오류 아님)
        let video = media_folders(&root.to_string_lossy(), MediaKind::Video, 100, false).unwrap();
        assert!(video.items.is_empty());
        assert!(!video.truncated);

        let one = media_folders(&root.to_string_lossy(), MediaKind::Photo, 1, false).unwrap();
        assert_eq!(one.items.len(), 1);
        assert_eq!(one.items[0].name, "가족");

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn json_shape() {
        let root = tmp("json");
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("DCIM")).unwrap();
        touch(&root.join("DCIM/a.jpg"), "a", 1);
        let f = media_files(&root.to_string_lossy(), MediaKind::Photo, 10, false).unwrap();
        let js = f.to_json();
        assert!(js.contains("\"ok\":true"));
        assert!(js.contains("\"folders\":false"));
        assert!(js.contains("\"kind\":\"photo\""));
        assert!(js.contains("\"d\":false"));
        assert!(js.contains("\"n\":\"a.jpg\""));
        assert!(js.contains("\"x\":\"jpg\""));

        let d = media_folders(&root.to_string_lossy(), MediaKind::Photo, 10, false).unwrap();
        let ds = d.to_json();
        assert!(ds.contains("\"folders\":true"));
        assert!(ds.contains("\"d\":true"));
        assert!(ds.contains("\"c\":1"));
        assert!(ds.contains("\"n\":\"DCIM\""));

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn missing_root_is_an_error() {
        assert!(media_files("/no/such/dir", MediaKind::Photo, 10, false).is_err());
        assert!(media_folders("/no/such/dir", MediaKind::Audio, 10, false).is_err());
    }
}
