//! v1.0.15 — 말로 시키는 파일 찾기·실행 두뇌 (순수 Rust, 외부 crate 없음).
//!
//! 툴바 [🎤] 로 들어온 한 문장을 읽어 **무엇을 할지**(`action`)와 **어떤 조건으로**
//! (`kind`·기간·크기·이름·정렬)를 정하고, 저장소를 훑어 조건에 맞는 파일을 골라 준다.
//! `Android`·`MediaStore` 를 모르는 순수 계산 + 파일 읽기만 하므로 JVM·호스트에서 그대로 시험한다.
//!
//! 읽는 말 (예):
//! ```text
//!   "사진 파일만 검색해줘"            → media_files  · photo
//!   "사진 폴더 보여줘"                → media_folders· photo
//!   "동영상 파일만 재생해줘"          → play_latest  · video   (조건에 맞는 최신 1개)
//!   "음악 틀어줘"                     → play_latest  · audio
//!   "2000년대 동영상 파일만 찾아줘"   → smart_search · video · 2000-01-01~2009-12-31 (KST)
//!   "어제 받은 apk"                   → smart_search · apk   · 어제
//!   "용량 큰 영상"                    → smart_search · video · 50MB 이상
//!   "2024년 사진"                     → smart_search · photo · 2024년
//!   "ㅁㄷㅇ 찾아줘"                   → smart_search · 초성 이름
//!   "다운로드 열어줘"                 → open_dir · download
//!   "사진 폴더 가줘"                  → open_dir · pictures
//!   "내장 메모리"                     → open_dir · root
//!   "크기순 정렬"                     → sort  · size_desc
//!   "아이콘 보기" / "간단 보기"       → view  · icons / simple
//! ```
//!
//! 날짜는 모두 **한국 시각(KST, UTC+9)** 기준이고, `mtime_from` 은 포함·`mtime_to` 는 미포함이다.
//! 이름 맞히기는 그냥 부분 일치에서 그치지 않고 **한글 초성**(`ㅁㄷㅇ` → `마이디어`)과
//! **한두 글자 오타**(편집 거리)까지 본 뒤 점수를 매겨, 가장 그럴듯한 파일을 위로 올린다.

use std::fs;
use std::path::Path;
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

/// 한국 시각 오프셋 (초).
pub const KST: i64 = 9 * 3600;

/// Java 숫자로 넘길 때 쓰는 `kind` 값 — `MdirCore.BRAIN_ALL` … 과 같아야 한다.
pub const K_ALL: i32 = 0;
pub const K_PHOTO: i32 = 1;
pub const K_VIDEO: i32 = 2;
pub const K_AUDIO: i32 = 3;
pub const K_APK: i32 = 4;
pub const K_DOC: i32 = 5;
pub const K_ZIP: i32 = 6;

/// 이보다 깊이 들어가지는 않는다 (`media.rs` 와 같다).
const MAX_DEPTH: u32 = 10;
/// 이만큼 항목을 보면 멈춘다 — 아주 큰 저장소에서도 몇 초 안에 끝나게.
const MAX_SCANNED: usize = 200_000;

pub const PHOTO_EXTS: &[&str] = &["jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif"];
pub const VIDEO_EXTS: &[&str] = &["mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v", "wmv", "flv", "ts", "mpg", "mpeg"];
pub const AUDIO_EXTS: &[&str] = &["mp3", "flac", "m4a", "aac", "ogg", "wav", "opus", "wma", "amr"];
pub const APK_EXTS: &[&str] = &["apk", "aab", "xapk", "apks"];
pub const DOC_EXTS: &[&str] = &[
    "pdf", "hwp", "hwpx", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "odt",
];
pub const ZIP_EXTS: &[&str] = &["zip", "tar", "gz", "7z", "rar", "alz", "egg"];

// ────────────────────────────────────────────── 결과 모양

/// 찾으려는 파일 종류.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Kind {
    All,
    Photo,
    Video,
    Audio,
    Apk,
    Doc,
    Zip,
}

impl Kind {
    pub fn as_i32(self) -> i32 {
        match self {
            Kind::All => K_ALL,
            Kind::Photo => K_PHOTO,
            Kind::Video => K_VIDEO,
            Kind::Audio => K_AUDIO,
            Kind::Apk => K_APK,
            Kind::Doc => K_DOC,
            Kind::Zip => K_ZIP,
        }
    }

    pub fn from_i32(v: i32) -> Kind {
        match v {
            K_PHOTO => Kind::Photo,
            K_VIDEO => Kind::Video,
            K_AUDIO => Kind::Audio,
            K_APK => Kind::Apk,
            K_DOC => Kind::Doc,
            K_ZIP => Kind::Zip,
            _ => Kind::All,
        }
    }

    pub fn key(self) -> &'static str {
        match self {
            Kind::All => "all",
            Kind::Photo => "photo",
            Kind::Video => "video",
            Kind::Audio => "audio",
            Kind::Apk => "apk",
            Kind::Doc => "doc",
            Kind::Zip => "zip",
        }
    }

    pub fn ko(self) -> &'static str {
        match self {
            Kind::All => "",
            Kind::Photo => "사진",
            Kind::Video => "동영상",
            Kind::Audio => "음악",
            Kind::Apk => "APK",
            Kind::Doc => "문서",
            Kind::Zip => "압축",
        }
    }

    fn exts(self) -> &'static [&'static str] {
        match self {
            Kind::All => &[],
            Kind::Photo => PHOTO_EXTS,
            Kind::Video => VIDEO_EXTS,
            Kind::Audio => AUDIO_EXTS,
            Kind::Apk => APK_EXTS,
            Kind::Doc => DOC_EXTS,
            Kind::Zip => ZIP_EXTS,
        }
    }

    /// 이 확장자(점 없이)가 그 종류인가.
    pub fn matches_ext(self, ext: &str) -> bool {
        if self == Kind::All {
            return true;
        }
        let e = ext.trim_start_matches('.').to_lowercase();
        self.exts().iter().any(|x| *x == e)
    }

    /// 파일 이름이 이 종류인가.
    pub fn matches_name(self, name: &str) -> bool {
        self.matches_ext(&ext_of(name))
    }
}

/// 하려는 일.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Action {
    MediaFiles,
    MediaFolders,
    PlayLatest,
    SmartSearch,
    OpenDir,
    Sort,
    View,
    None,
}

impl Action {
    pub fn key(self) -> &'static str {
        match self {
            Action::MediaFiles => "media_files",
            Action::MediaFolders => "media_folders",
            Action::PlayLatest => "play_latest",
            Action::SmartSearch => "smart_search",
            Action::OpenDir => "open_dir",
            Action::Sort => "sort",
            Action::View => "view",
            Action::None => "none",
        }
    }

    pub fn from_key(s: &str) -> Action {
        match s {
            "media_files" => Action::MediaFiles,
            "media_folders" => Action::MediaFolders,
            "play_latest" => Action::PlayLatest,
            "smart_search" => Action::SmartSearch,
            "open_dir" => Action::OpenDir,
            "sort" => Action::Sort,
            "view" => Action::View,
            _ => Action::None,
        }
    }
}

/// 정렬 힌트.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SortHint {
    None,
    NameAsc,
    SizeDesc,
    SizeAsc,
    TimeDesc,
    TimeAsc,
    ExtAsc,
}

impl SortHint {
    pub fn key(self) -> &'static str {
        match self {
            SortHint::None => "",
            SortHint::NameAsc => "name_asc",
            SortHint::SizeDesc => "size_desc",
            SortHint::SizeAsc => "size_asc",
            SortHint::TimeDesc => "time_desc",
            SortHint::TimeAsc => "time_asc",
            SortHint::ExtAsc => "ext_asc",
        }
    }

    pub fn from_key(s: &str) -> SortHint {
        match s {
            "name_asc" => SortHint::NameAsc,
            "size_desc" => SortHint::SizeDesc,
            "size_asc" => SortHint::SizeAsc,
            "time_desc" => SortHint::TimeDesc,
            "time_asc" => SortHint::TimeAsc,
            "ext_asc" => SortHint::ExtAsc,
            _ => SortHint::None,
        }
    }

    pub fn ko(self) -> &'static str {
        match self {
            SortHint::None => "",
            SortHint::NameAsc => "이름순",
            SortHint::SizeDesc => "큰 것부터",
            SortHint::SizeAsc => "작은 것부터",
            SortHint::TimeDesc => "최신순",
            SortHint::TimeAsc => "오래된순",
            SortHint::ExtAsc => "확장자순",
        }
    }
}

/// 보기 방식.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ViewHint {
    None,
    Icons,
    Simple,
    Detail,
}

impl ViewHint {
    pub fn key(self) -> &'static str {
        match self {
            ViewHint::None => "",
            ViewHint::Icons => "icons",
            ViewHint::Simple => "simple",
            ViewHint::Detail => "detail",
        }
    }

    pub fn from_key(s: &str) -> ViewHint {
        match s {
            "icons" => ViewHint::Icons,
            "simple" => ViewHint::Simple,
            "detail" => ViewHint::Detail,
            _ => ViewHint::None,
        }
    }
}

/// 두뇌가 내린 판단.
#[derive(Debug, Clone)]
pub struct BrainPlan {
    /// 시킨 그대로의 문장.
    pub query: String,
    pub action: Action,
    pub kind: Kind,
    /// 수정 시각 하한 (포함, 초).
    pub mtime_from: i64,
    /// 수정 시각 상한 (미포함, 초). 0 이면 제한 없음.
    pub mtime_to: i64,
    /// 파일 크기 하한 (바이트, 포함). 0 이면 제한 없음.
    pub size_min: u64,
    /// 파일 크기 상한 (바이트, 포함). 0 이면 제한 없음.
    pub size_max: u64,
    /// 이름에 남은 말 (초성·오타 허용).
    pub keyword: String,
    pub sort: SortHint,
    pub view: ViewHint,
    /// `open_dir` 이면 옮겨 갈 곳의 열쇠 — `download`·`dcim`·`pictures`·`music`·`movies`·
    /// `documents`·`root`·`external`.
    pub dir: String,
    /// 바로 열어 줄 파일이 필요하다(`play_latest`).
    pub play: bool,
    /// 상태줄·머리줄에 띄울 짧은 말 — "2000년대 · 동영상 · 최신순".
    pub label: String,
    /// 날짜 조건을 읽어 낸 말 그대로 — "2000년대"·"어제".
    pub date_label: String,
    /// 크기 조건을 읽어 낸 말 — "50MB 이상".
    pub size_label: String,
    /// 못 알아들은 문장인가 — 화면에서 안내를 띄운다.
    pub unknown: bool,
}

impl BrainPlan {
    fn new(query: &str) -> BrainPlan {
        BrainPlan {
            query: query.trim().to_string(),
            action: Action::None,
            kind: Kind::All,
            mtime_from: 0,
            mtime_to: 0,
            size_min: 0,
            size_max: 0,
            keyword: String::new(),
            sort: SortHint::None,
            view: ViewHint::None,
            dir: String::new(),
            play: false,
            label: String::new(),
            date_label: String::new(),
            size_label: String::new(),
            unknown: false,
        }
    }

    /// 기간 조건이 있는가.
    pub fn dated(&self) -> bool {
        self.mtime_from > 0 || self.mtime_to > 0
    }

    /// 크기 조건이 있는가.
    pub fn sized(&self) -> bool {
        self.size_min > 0 || self.size_max > 0
    }

    /// 이 파일이 조건에 맞는가 (이름·종류·기간·크기).
    pub fn accepts(&self, name: &str, size: u64, mtime: i64) -> bool {
        if !self.kind.matches_name(name) {
            return false;
        }
        if self.mtime_from > 0 && mtime < self.mtime_from {
            return false;
        }
        if self.mtime_to > 0 && mtime >= self.mtime_to {
            return false;
        }
        if self.size_min > 0 && size < self.size_min {
            return false;
        }
        if self.size_max > 0 && size > self.size_max {
            return false;
        }
        if !self.keyword.is_empty() && keyword_score(name, &self.keyword) <= 0 {
            return false;
        }
        true
    }

    /// Java 쪽 `BrainPlan` 이 읽는 JSON — 한 층짜리 평평한 개체.
    pub fn to_json(&self) -> String {
        json::ok_object(&[
            ("action", json::q(self.action.key())),
            ("kind", json::q(self.kind.key())),
            ("from", self.mtime_from.to_string()),
            ("to", self.mtime_to.to_string()),
            ("sizeMin", self.size_min.to_string()),
            ("sizeMax", self.size_max.to_string()),
            ("keyword", json::q(&self.keyword)),
            ("sort", json::q(self.sort.key())),
            ("view", json::q(self.view.key())),
            ("dir", json::q(&self.dir)),
            ("play", if self.play { "true" } else { "false" }.to_string()),
            ("label", json::q(&self.build_label())),
            ("dateLabel", json::q(&self.date_label)),
            ("sizeLabel", json::q(&self.size_label)),
            ("unknown", if self.unknown { "true" } else { "false" }.to_string()),
            ("query", json::q(&self.query)),
        ])
    }

    /// "2000년대 · 동영상 · 최신순" — 사람이 읽는 짧은 설명.
    pub fn build_label(&self) -> String {
        if self.action == Action::OpenDir {
            return format!("[{}] 폴더 열기", dir_ko(&self.dir));
        }
        if self.action == Action::Sort {
            return format!("{} 정렬", self.sort.ko());
        }
        if self.action == Action::View {
            return match self.view {
                ViewHint::Icons => "아이콘 보기".to_string(),
                ViewHint::Simple => "간단 보기".to_string(),
                _ => "자세히 보기".to_string(),
            };
        }
        let mut parts: Vec<String> = Vec::new();
        if !self.date_label.is_empty() {
            parts.push(self.date_label.clone());
        }
        if !self.size_label.is_empty() {
            parts.push(self.size_label.clone());
        }
        if !self.kind.ko().is_empty() {
            parts.push(self.kind.ko().to_string());
        }
        if !self.keyword.is_empty() {
            parts.push(format!("\"{}\"", self.keyword));
        }
        if !self.sort.ko().is_empty() && self.sort != SortHint::TimeDesc {
            parts.push(self.sort.ko().to_string());
        }
        if parts.is_empty() {
            return "전체".to_string();
        }
        parts.join(" · ")
    }
}

fn dir_ko(key: &str) -> &'static str {
    match key {
        "download" => "다운로드",
        "dcim" => "DCIM",
        "pictures" => "사진",
        "music" => "음악",
        "movies" => "영상",
        "documents" => "문서",
        "root" => "내장 메모리",
        "external" => "외장 메모리",
        _ => "폴더",
    }
}

fn ext_of(name: &str) -> String {
    match name.rfind('.') {
        Some(0) | None => String::new(),
        Some(i) => name[i + 1..].to_lowercase(),
    }
}

// ────────────────────────────────────────────── 날짜 계산 (KST)

/// 1970-01-01 부터의 날 수 → (연, 월, 일). Howard Hinnant 의 civil_from_days.
pub fn civil_from_days(z: i64) -> (i64, i64, i64) {
    let z = z + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 }.div_euclid(146_097);
    let doe = z - era * 146_097; // 0..146096
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365; // 0..399
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100); // 0..365
    let mp = (5 * doy + 2) / 153; // 0..11
    let d = doy - (153 * mp + 2) / 5 + 1; // 1..31
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    (if m <= 2 { y + 1 } else { y }, m, d)
}

/// (연, 월, 일) → 1970-01-01 부터의 날 수.
pub fn days_from_civil(y: i64, m: i64, d: i64) -> i64 {
    let y = if m <= 2 { y - 1 } else { y };
    let era = if y >= 0 { y } else { y - 399 }.div_euclid(400);
    let yoe = y - era * 400;
    let mp = if m > 2 { m - 3 } else { m + 9 };
    let doy = (153 * mp + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + doe - 719_468
}

/// 그 날 0시(한국 시각)의 유닉스 초.
pub fn kst_midnight(y: i64, m: i64, d: i64) -> i64 {
    days_from_civil(y, m, d) * 86_400 - KST
}

/// 한국 시각으로 본 그 순간의 (연, 월, 일).
pub fn kst_ymd(epoch: i64) -> (i64, i64, i64) {
    civil_from_days((epoch + KST).div_euclid(86_400))
}

fn day_start(epoch: i64) -> i64 {
    (epoch + KST).div_euclid(86_400) * 86_400 - KST
}

/// 1970-01-01 은 목요일 — 월요일부터 세는 요일 (0=월 … 6=일).
fn weekday_mon0(epoch: i64) -> i64 {
    (((epoch + KST).div_euclid(86_400)) + 3).rem_euclid(7)
}

fn this_monday(epoch: i64) -> i64 {
    day_start(epoch) - weekday_mon0(epoch) * 86_400
}

fn month_start(y: i64, m: i64) -> i64 {
    kst_midnight(y, m, 1)
}

fn add_months(y: i64, m: i64, n: i64) -> (i64, i64) {
    let total = (y * 12 + (m - 1)) + n;
    (total.div_euclid(12), total.rem_euclid(12) + 1)
}

const MB: u64 = 1024 * 1024;
const GB: u64 = 1024 * MB;

// ────────────────────────────────────────────── 문장 읽기

fn normalize(q: &str) -> String {
    let mut out = String::with_capacity(q.len() + 4);
    let mut last_space = true;
    for ch in q.chars() {
        let c = if ch.is_whitespace() { ' ' } else { ch };
        let drop = matches!(c, '?' | '!' | '.' | ',' | '"' | '\'' | '“' | '”' | '‘' | '’' | '~' | '(' | ')');
        let c = if drop { ' ' } else { c };
        if c == ' ' {
            if !last_space {
                out.push(' ');
            }
            last_space = true;
        } else {
            out.push(c);
            last_space = false;
        }
    }
    out.trim().to_lowercase()
}

/// 조사·어미를 떼어 낸 말 — "파일만" → "파일", "영상으로" → "영상".
fn strip_particle(t: &str) -> String {
    const SUFFIX: &[&str] = &[
        "으로서", "으로써", "에서는", "에게서", "이라고", "라고", "으로", "에서", "부터", "까지", "처럼",
        "보다", "만큼", "이나", "거나", "이랑", "랑", "와", "과", "을", "를", "이", "가", "은", "는", "의",
        "에", "로", "만", "도", "나", "요", "죠", "용",
    ];
    let chars: Vec<char> = t.chars().collect();
    if chars.len() <= 1 {
        return t.to_string();
    }
    for s in SUFFIX {
        let sc: Vec<char> = s.chars().collect();
        if chars.len() > sc.len() {
            let tail = &chars[chars.len() - sc.len()..];
            if tail == &sc[..] {
                // 한 글자짜리 말("가"·"이")은 떼지 않는다.
                return chars[..chars.len() - sc.len()].iter().collect();
            }
        }
    }
    t.to_string()
}

fn kind_of_word(w: &str) -> Option<Kind> {
    const PHOTO: &[&str] = &["사진", "그림", "이미지", "포토", "photo", "image", "picture", "캡처", "스샷"];
    const VIDEO: &[&str] = &["동영상", "영상", "비디오", "video", "무비", "영화", "movie"];
    const AUDIO: &[&str] = &["음악", "노래", "오디오", "music", "audio", "sound", "사운드"];
    const APK: &[&str] = &["apk", "앱", "어플", "애플리케이션", "프로그램", "설치파일"];
    const DOC: &[&str] = &[
        "문서", "한글파일", "워드", "엑셀", "피피티", "pdf", "doc", "hwp", "ppt", "xls", "텍스트",
    ];
    const ZIP: &[&str] = &["압축", "zip", "집파일", "묶음"];
    let has = |list: &[&str]| list.iter().any(|k| w.contains(k));
    if has(PHOTO) {
        return Some(Kind::Photo);
    }
    if has(VIDEO) {
        return Some(Kind::Video);
    }
    if has(AUDIO) {
        return Some(Kind::Audio);
    }
    if has(APK) {
        return Some(Kind::Apk);
    }
    if has(ZIP) {
        return Some(Kind::Zip);
    }
    if has(DOC) {
        return Some(Kind::Doc);
    }
    None
}

fn is_action_token(t: &str) -> bool {
    const WORDS: &[&str] = &[
        "찾아", "찾기", "찾는", "찾어", "검색", "검색해", "보여", "보기", "보여줘", "열어", "열기",
        "재생", "틀어", "틀자", "플레이", "play", "가줘", "가자", "이동", "들어가", "정렬", "정렬해",
        "보여줘요", "해줘", "줘", "open", "실행", "start", "아이콘", "간단", "자세히", "목록",
        "크기순", "용량순", "이름순", "날짜순", "최신순", "오래된순", "확장자순", "가나다순", "큰순",
        "작은순", "time", "size",
    ];
    WORDS.iter().any(|k| t.contains(k))
}

/// 폴더를 가리키는 말 — 이름으로 쓰지 않는다.
fn is_dir_word(t: &str) -> bool {
    const WORDS: &[&str] = &[
        "내장", "외장", "저장소", "루트", "최상위", "메모리", "다운로드", "download", "dcim", "디시",
        "카메라", "갤러리", "pictures", "music", "movies", "documents", "sd카드", "sd", "usb",
        "sdcard", "내장메모리", "외장메모리",
    ];
    WORDS.iter().any(|k| t.contains(k))
}

fn is_pure_number(t: &str) -> bool {
    !t.is_empty() && t.chars().all(|c| c.is_ascii_digit())
}

/// 날짜 말인가 — 기간 계산에서 따로 본다.
fn is_date_token(t: &str) -> bool {
    const WORDS: &[&str] = &[
        "오늘", "어제", "그제", "엊그제", "이번주", "이번", "지난주", "저번주", "지난", "이번달",
        "지난달", "올해", "작년", "최근", "일주일", "한달", "사흘", "이틀", "하루", "년대", "년",
        "월", "일", "방금", "아까", "새벽", "아침", "저녁",
    ];
    if WORDS.iter().any(|k| t.contains(k)) {
        return true;
    }
    // "2000년대"·"2024년"·"3일"·"10월"
    let head: String = t.chars().take_while(|c| c.is_ascii_digit()).collect();
    !head.is_empty()
}

/// 크기 말인가 — "100mb"·"1기가"·"큰".
fn is_size_token(t: &str) -> bool {
    const WORDS: &[&str] = &[
        "mb", "gb", "kb", "메가", "기가", "키로", "큰", "작은", "용량", "사이즈", "이상", "이하", "미만",
    ];
    WORDS.iter().any(|k| t.contains(k))
}

fn stop_word(t: &str) -> bool {
    const WORDS: &[&str] = &[
        "파일", "폴더", "디렉터리", "디렉토리", "것", "것들", "거", "좀", "있는", "없는", "모두", "전부",
        "다", "내", "나의", "내꺼", "받은", "받", "저장한", "만든", "찍은", "촬영한", "개", "정도",
        "그리고", "혹시", "제일", "가장", "너무", "아주", "엄청", "정말", "해", "하는", "한", "된",
        "으로", "중에", "중", "있어", "있나", "있니", "뭐", "무슨", "어떤", "좀더", "더",
    ];
    WORDS.contains(&t)
}

fn token_is_noise(t: &str) -> bool {
    t.is_empty()
        || is_pure_number(t)
        || stop_word(t)
        || kind_of_word(t).is_some()
        || is_date_token(t)
        || is_size_token(t)
        || is_action_token(t)
        || is_dir_word(t)
}

/// 문장에서 이름에 쓸 말만 남긴다.
fn extract_keyword(tokens: &[String]) -> String {
    let mut kept: Vec<String> = Vec::new();
    for t in tokens {
        let s = strip_particle(t);
        if token_is_noise(&s) {
            continue;
        }
        // 한 글자짜리는 이름으로 쓰기엔 너무 흔하다 (단, 초성 한 글자는 살린다).
        if s.chars().count() <= 1 && !is_chosung_only(&s) {
            continue;
        }
        if !kept.iter().any(|k| k == &s) {
            kept.push(s);
        }
    }
    kept.join(" ")
}

fn parse_number(t: &str) -> Option<f64> {
    let mut num = String::new();
    let mut dot = false;
    for ch in t.chars() {
        if ch.is_ascii_digit() {
            num.push(ch);
        } else if ch == '.' && !dot && !num.is_empty() {
            dot = true;
        } else {
            break;
        }
    }
    if num.is_empty() {
        return None;
    }
    num.parse::<f64>().ok()
}

/// 크기 말 읽기 — (하한, 상한, 읽은 말).
fn detect_size(norm: &str, tokens: &[String]) -> Option<(u64, u64, String)> {
    let mut min = 0u64;
    let mut max = 0u64;
    let mut label = String::new();

    for t in tokens {
        let s = strip_particle(t);
        let mult = if s.contains("gb") || s.contains("기가") {
            Some(GB)
        } else if s.contains("mb") || s.contains("메가") {
            Some(MB)
        } else if s.contains("kb") || s.contains("키로") {
            Some(1024u64)
        } else {
            None
        };
        if let Some(m) = mult {
            if let Some(n) = parse_number(&s) {
                if n > 0.0 && n < 100_000.0 {
                    let bytes = (n * m as f64).round() as u64;
                    let upper = s.contains("이하") || s.contains("미만") || s.contains("작") || s.contains("안쪽");
                    if upper {
                        max = bytes;
                        label = format!("{} 이하", human_size(bytes));
                    } else {
                        min = bytes;
                        label = format!("{} 이상", human_size(bytes));
                    }
                }
            }
        }
    }

    if min == 0 && max == 0 {
        let huge = norm.contains("아주 큰") || norm.contains("엄청 큰") || norm.contains("정말 큰")
            || norm.contains("아주큰") || norm.contains("엄청큰");
        let small = norm.contains("작은") || norm.contains("용량 작") || norm.contains("가벼운");
        if huge {
            min = 500 * MB;
            label = "500MB 이상".to_string();
        } else if small {
            max = 1 * MB;
            label = "1MB 이하".to_string();
        } else if norm.contains("큰") || norm.contains("용량") {
            min = 50 * MB;
            label = "50MB 이상".to_string();
        }
    }
    if min == 0 && max == 0 {
        None
    } else {
        Some((min, max, label))
    }
}

fn human_size(b: u64) -> String {
    if b >= GB && b % GB == 0 {
        format!("{}GB", b / GB)
    } else if b >= MB {
        format!("{}MB", b / MB)
    } else if b >= 1024 {
        format!("{}KB", b / 1024)
    } else {
        format!("{}B", b)
    }
}

/// 날짜 말 읽기 — (하한, 상한(미포함), 읽은 말).
fn detect_date(norm: &str, tokens: &[String], now: i64) -> Option<(i64, i64, String)> {
    let today = day_start(now);
    let (y, m, _d) = kst_ymd(now);

    // "2000년대" / "1990년대"
    for (i, t) in tokens.iter().enumerate() {
        let s = strip_particle(t);
        if s.ends_with("년대") {
            if let Some(n) = parse_number(&s) {
                let decade = (n as i64) / 10 * 10;
                if decade >= 1900 && decade <= 2090 {
                    let from = kst_midnight(decade, 1, 1);
                    let to = kst_midnight(decade + 10, 1, 1);
                    return Some((from, to, format!("{}년대", decade)));
                }
            }
        }
        // "20년대" 처럼 두 자리로 말한 경우
        if s.ends_with("년대") && i + 1 <= tokens.len() {
            if let Some(n) = parse_number(&s) {
                let n = n as i64;
                if n >= 0 && n < 100 {
                    let decade = 1900 + n / 10 * 10;
                    return Some((kst_midnight(decade, 1, 1), kst_midnight(decade + 10, 1, 1),
                                 format!("{}년대", decade)));
                }
            }
        }
    }

    // "2024년" / "2024" (네 자리)
    for t in tokens.iter() {
        let s = strip_particle(t);
        let num: String = s.chars().take_while(|c| c.is_ascii_digit()).collect();
        if num.len() == 4 {
            if let Ok(year) = num.parse::<i64>() {
                if (1900..=2100).contains(&year) && (s.contains('년') || s.chars().count() == 4) {
                    return Some((kst_midnight(year, 1, 1), kst_midnight(year + 1, 1, 1),
                                 format!("{}년", year)));
                }
            }
        }
    }

    // "이번주·지난주·저번주"
    if norm.contains("이번주") || norm.contains("이번 주") || norm.contains("금주") {
        let mon = this_monday(now);
        return Some((mon, mon + 7 * 86_400, "이번 주".to_string()));
    }
    if norm.contains("지난주") || norm.contains("저번주") || norm.contains("지난 주") {
        let mon = this_monday(now) - 7 * 86_400;
        return Some((mon, mon + 7 * 86_400, "지난 주".to_string()));
    }
    // "이번달·지난달"
    if norm.contains("이번달") || norm.contains("이번 달") || norm.contains("이번월") {
        let from = month_start(y, m);
        let (ny, nm) = add_months(y, m, 1);
        return Some((from, month_start(ny, nm), "이번 달".to_string()));
    }
    if norm.contains("지난달") || norm.contains("지난 달") || norm.contains("저번달") {
        let (py, pm) = add_months(y, m, -1);
        return Some((month_start(py, pm), month_start(y, m), "지난 달".to_string()));
    }
    // "올해·작년"
    if norm.contains("올해") || norm.contains("금년") {
        return Some((kst_midnight(y, 1, 1), kst_midnight(y + 1, 1, 1), format!("{}년", y)));
    }
    if norm.contains("작년") || norm.contains("지난해") {
        return Some((kst_midnight(y - 1, 1, 1), kst_midnight(y, 1, 1), format!("{}년", y - 1)));
    }
    // "오늘·어제·그제·엊그제"
    if norm.contains("오늘") || norm.contains("방금") || norm.contains("아까") {
        return Some((today, today + 86_400, "오늘".to_string()));
    }
    if norm.contains("어제") {
        return Some((today - 86_400, today, "어제".to_string()));
    }
    if norm.contains("엊그제") || norm.contains("그저께") {
        return Some((today - 2 * 86_400, today - 86_400, "그제".to_string()));
    }
    if norm.contains("그제") {
        return Some((today - 2 * 86_400, today - 86_400, "그제".to_string()));
    }

    // "최근 3일" / "최근 일주일" / "한달"
    let mut days: i64 = 0;
    if norm.contains("일주일") || norm.contains("1주일") || norm.contains("일 주일") {
        days = 7;
    } else if norm.contains("한달") || norm.contains("1개월") || norm.contains("한 달") {
        days = 30;
    } else if norm.contains("사흘") {
        days = 3;
    } else if norm.contains("이틀") {
        days = 2;
    } else if norm.contains("하루") {
        days = 1;
    }
    if days == 0 {
        // "최근 3일"·"3일 전"·"3일동안"
        for t in tokens.iter() {
            let s = strip_particle(t);
            if s.contains('일') || s.contains("day") {
                if let Some(n) = parse_number(&s) {
                    if n >= 1.0 && n <= 3650.0 {
                        days = n as i64;
                        break;
                    }
                }
            }
        }
    }
    if days > 0 {
        return Some((now - days * 86_400, now + 86_400, format!("최근 {}일", days)));
    }
    None
}

fn detect_sort(norm: &str) -> SortHint {
    if norm.contains("크기순") || norm.contains("용량순") || norm.contains("큰순") || norm.contains("큰 것부터")
        || norm.contains("큰것부터") {
        return SortHint::SizeDesc;
    }
    if norm.contains("작은순") || norm.contains("작은 것부터") {
        return SortHint::SizeAsc;
    }
    if norm.contains("이름순") || norm.contains("가나다") || norm.contains("이름 순") || norm.contains("이름대로") {
        return SortHint::NameAsc;
    }
    if norm.contains("오래된순") || norm.contains("오래된 순") || norm.contains("예전순") {
        return SortHint::TimeAsc;
    }
    if norm.contains("확장자순") || norm.contains("종류별") || norm.contains("형식별") {
        return SortHint::ExtAsc;
    }
    if norm.contains("최신순") || norm.contains("최근순") || norm.contains("날짜순") || norm.contains("시간순") {
        return SortHint::TimeDesc;
    }
    SortHint::None
}

fn detect_view(norm: &str) -> ViewHint {
    if norm.contains("아이콘") {
        return ViewHint::Icons;
    }
    if norm.contains("간단") {
        return ViewHint::Simple;
    }
    if norm.contains("자세히") || norm.contains("목록 보기") || norm.contains("목록보기") {
        return ViewHint::Detail;
    }
    ViewHint::None
}

fn detect_dir(norm: &str) -> Option<&'static str> {
    if norm.contains("다운로드") || norm.contains("다운 받") || norm.contains("다운받") || norm.contains("download") {
        return Some("download");
    }
    if norm.contains("dcim") || norm.contains("디시") || norm.contains("카메라") {
        return Some("dcim");
    }
    if norm.contains("사진") || norm.contains("그림") || norm.contains("pictures") || norm.contains("갤러리") {
        return Some("pictures");
    }
    if norm.contains("음악") || norm.contains("노래") || norm.contains("music") {
        return Some("music");
    }
    if norm.contains("영화") || norm.contains("동영상") || norm.contains("영상") || norm.contains("movies") {
        return Some("movies");
    }
    if norm.contains("문서") || norm.contains("documents") {
        return Some("documents");
    }
    if norm.contains("외장") || norm.contains("sd카드") || norm.contains("sd 카드") || norm.contains("usb") {
        return Some("external");
    }
    if norm.contains("내장") || norm.contains("저장소") || norm.contains("루트") || norm.contains("최상위")
        || norm.contains("메모리") || norm.contains("sdcard") {
        return Some("root");
    }
    None
}

fn wants_move(norm: &str) -> bool {
    norm.contains("열어") || norm.contains("열기") || norm.contains("가줘") || norm.contains("가자")
        || norm.contains("이동") || norm.contains("들어") || norm.contains("open") || norm.contains("보러")
        || norm.contains("접근")
}

fn wants_show(norm: &str) -> bool {
    norm.contains("보여") || norm.contains("찾") || norm.contains("검색") || norm.contains("목록")
}

fn wants_play(norm: &str) -> bool {
    norm.contains("재생") || norm.contains("틀어") || norm.contains("플레이") || norm.contains("play")
        || norm.contains("듣자") || norm.contains("듣기") || norm.contains("들려")
}

/// 한 문장 → 판단.
pub fn interpret(query: &str, now_epoch_secs: u64) -> BrainPlan {
    let now = now_epoch_secs as i64;
    let norm = normalize(query);
    let mut plan = BrainPlan::new(query);
    if norm.is_empty() {
        plan.unknown = true;
        plan.label = "알아듣지 못했습니다".to_string();
        return plan;
    }
    let tokens: Vec<String> = norm
        .split_whitespace()
        .map(|s| strip_particle(s))
        .filter(|s| !s.is_empty())
        .collect();

    // 종류
    for t in &tokens {
        if let Some(k) = kind_of_word(t) {
            plan.kind = k;
            break;
        }
    }
    // 기간·크기
    if let Some((from, to, lab)) = detect_date(&norm, &tokens, now) {
        plan.mtime_from = from;
        plan.mtime_to = to;
        plan.date_label = lab;
    }
    if let Some((min, max, lab)) = detect_size(&norm, &tokens) {
        plan.size_min = min;
        plan.size_max = max;
        plan.size_label = lab;
    }
    plan.sort = detect_sort(&norm);
    plan.view = detect_view(&norm);
    plan.keyword = extract_keyword(&tokens);

    let kind = plan.kind;
    let has_kind = kind != Kind::All;
    let has_folder_word = norm.contains("폴더") || norm.contains("디렉터리") || norm.contains("디렉토리");
    let wants_dir = detect_dir(&norm);
    let conditional = plan.dated() || plan.sized() || !plan.keyword.is_empty();

    // 1) 재생 — "동영상 재생해줘", "음악 틀어줘"
    if wants_play(&norm) {
        plan.action = Action::PlayLatest;
        plan.play = true;
        if plan.sort == SortHint::None {
            plan.sort = SortHint::TimeDesc;
        }
    } else if wants_dir.is_some() && wants_move(&norm) {
        // 2) "다운로드 열어줘", "사진 폴더 가줘" — 옮겨 가라는 말이 먼저다
        plan.action = Action::OpenDir;
        plan.dir = wants_dir.unwrap_or("").to_string();
        if has_kind {
            plan.kind = Kind::All; // 폴더로 가는 것이 먼저, 종류 조건은 버린다
        }
    } else if has_kind && has_folder_word {
        // 3) "사진 폴더 보여줘" · "음악 폴더"
        plan.action = Action::MediaFolders;
    } else if wants_dir.is_some() && !has_kind && !conditional {
        // 4) "내장 메모리" — 말만 던져도 그 폴더로 간다
        plan.action = Action::OpenDir;
        plan.dir = wants_dir.unwrap_or("").to_string();
    } else if plan.sort != SortHint::None && norm.contains("정렬") {
        // 5) "크기순 정렬"
        plan.action = Action::Sort;
    } else if plan.view != ViewHint::None && norm.contains("보기") {
        // 6) "아이콘 보기" / "간단 보기"
        plan.action = Action::View;
    } else if (plan.dated() || plan.sized() || has_kind || !plan.keyword.is_empty()) && wants_show(&norm) {
        plan.action = if conditional { Action::SmartSearch } else { Action::MediaFiles };
    } else if conditional {
        // "어제 받은 apk" 처럼 동사가 없어도 조건이 있으면 찾는다
        plan.action = Action::SmartSearch;
    } else if has_kind {
        // "사진" 한 마디
        plan.action = Action::MediaFiles;
    } else {
        plan.action = Action::None;
    }

    finish(plan, query)
}

fn finish(mut plan: BrainPlan, query: &str) -> BrainPlan {
    if plan.action == Action::OpenDir && plan.dir.is_empty() {
        plan.dir = "root".to_string();
    }
    if plan.action == Action::PlayLatest && plan.mtime_from == 0 {
        // "최근 것부터" — 최신 1개를 바로 연다
        plan.sort = SortHint::TimeDesc;
    }
    if plan.action == Action::None {
        plan.unknown = true;
        if plan.keyword.is_empty() && plan.kind == Kind::All {
            plan.label = "알아듣지 못했습니다".to_string();
        }
    }
    if plan.label.is_empty() {
        plan.label = plan.build_label();
    }
    if plan.label.trim().is_empty() {
        plan.label = query.trim().to_string();
    }
    let _ = query;
    plan
}

/// 해석만 해서 JSON 으로 (JNI `interpretBrain`).
pub fn interpret_json(query: &str, now_epoch_secs: u64) -> String {
    interpret(query, now_epoch_secs).to_json()
}

/// JNI 용 — 화면(Java)이 미리 풀어 낸 조건으로 '찾기' 계획을 만든다.
///
/// `MediaStore` 로 먼저 찾아 보고, 거기 없는 파일(`2000년대` 옛 파일·숨은 폴더 등)을
/// Rust 가 직접 훑을 때 쓴다. `size` 가 0 이면 제한 없음.
pub fn search_plan(
    kind: i32,
    mtime_from: i64,
    mtime_to: i64,
    size_min: i64,
    size_max: i64,
    keyword: &str,
) -> BrainPlan {
    let mut p = BrainPlan::new("");
    p.action = Action::SmartSearch;
    p.kind = Kind::from_i32(kind);
    p.mtime_from = mtime_from.max(0);
    p.mtime_to = mtime_to.max(0);
    p.size_min = if size_min > 0 { size_min as u64 } else { 0 };
    p.size_max = if size_max > 0 { size_max as u64 } else { 0 };
    p.keyword = keyword.trim().to_string();
    p.label = p.build_label();
    p
}

// ────────────────────────────────────────────── 초성·이름 맞히기

const CHO: [char; 19] = [
    'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ',
    'ㅌ', 'ㅍ', 'ㅎ',
];

/// 글자의 첫 소리만 남긴다 — "마이디어" → "ㅁㄷㅇ", "Mdir" → "mdir".
pub fn chosung(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for ch in s.chars() {
        let c = ch as u32;
        if (0xAC00..=0xD7A3).contains(&c) {
            let lead = ((c - 0xAC00) / 588) as usize;
            out.push(CHO[lead.min(18)]);
        } else if ch.is_ascii_alphanumeric() {
            out.push(ch.to_ascii_lowercase());
        } else if CHO.contains(&ch) {
            out.push(ch); // 이미 첫소리로 친 말("ㅁㄷㅇ")은 그대로 둔다
        }
        // 띄어쓰기·기호는 버린다
    }
    out
}

/// 첫소리 글자(ㄱ~ㅎ) 만으로 되어 있는가.
pub fn is_chosung_only(s: &str) -> bool {
    !s.is_empty() && s.chars().all(|c| CHO.contains(&c))
}

/// 첫소리를 조금 건너뛰어도 맞힌다 — "ㅁㄷㅇ" 이 "ㅁㅇㄷㅇ"(마이디어) 에 걸린다.
/// 건너뛴 글자는 말 길이 이하까지만 (너무 흩어진 이름은 안 걸리게).
pub fn chosung_close(name: &str, query: &str) -> bool {
    let q: Vec<char> = chosung(query).chars().collect();
    let n: Vec<char> = chosung(name).chars().collect();
    if q.len() < 2 || n.is_empty() {
        return false;
    }
    let mut qi = 0usize;
    let mut skipped = 0usize;
    let mut last: Option<usize> = None;
    for (i, c) in n.iter().enumerate() {
        if qi < q.len() && *c == q[qi] {
            if let Some(l) = last {
                let gap = i - l - 1;
                if gap > 1 {
                    return false;
                }
                skipped += gap;
            }
            last = Some(i);
            qi += 1;
        }
    }
    qi == q.len() && skipped <= q.len()
}

/// 초성으로 맞히기 — "ㅁㄷㅇ" 이 "마이디어.apk" 의 "ㅁㄷㅇ" 에 걸린다.
pub fn chosung_match(name: &str, query: &str) -> bool {
    let q = chosung(query);
    if q.is_empty() {
        return false;
    }
    // 한 글자 초성("ㅁ")은 너무 흔하다 — 두 글자부터 본다
    if is_chosung_only(query) && q.chars().count() < 2 {
        return false;
    }
    chosung(name).contains(&q)
}

/// 편집 거리 (한 두 글자 오타를 봐준다).
pub fn edit_distance(a: &str, b: &str) -> usize {
    let a: Vec<char> = a.chars().collect();
    let b: Vec<char> = b.chars().collect();
    if a.is_empty() {
        return b.len();
    }
    if b.is_empty() {
        return a.len();
    }
    let mut prev: Vec<usize> = (0..=b.len()).collect();
    let mut cur = vec![0usize; b.len() + 1];
    for i in 1..=a.len() {
        cur[0] = i;
        for j in 1..=b.len() {
            let cost = if a[i - 1] == b[j - 1] { 0 } else { 1 };
            cur[j] = (prev[j] + 1).min(cur[j - 1] + 1).min(prev[j - 1] + cost);
        }
        std::mem::swap(&mut prev, &mut cur);
    }
    prev[b.len()]
}

fn name_stem(name: &str) -> &str {
    match name.rfind('.') {
        Some(0) | None => name,
        Some(i) => &name[..i],
    }
}

/// 이름과 말 하나의 점수 — 0 이면 안 맞는다.
fn token_score(name: &str, token: &str) -> i32 {
    let nl = name.to_lowercase();
    let tl = token.to_lowercase();
    if tl.is_empty() {
        return 0;
    }
    let stem = name_stem(&nl).to_string();
    if nl == tl {
        return 100;
    }
    if stem == tl {
        return 95;
    }
    if stem.starts_with(&tl) {
        return 80 + (tl.chars().count() as i32).min(15);
    }
    if nl.contains(&tl) {
        return 65 + (tl.chars().count() as i32).min(15);
    }
    // 초성
    if (tl.chars().any(|c| (0xAC00..=0xD7A3).contains(&(c as u32))) || is_chosung_only(&tl))
        && chosung_match(name, &tl)
    {
        return 50;
    }
    if is_chosung_only(&tl) && chosung_close(name, &tl) {
        return 40;
    }
    // 오타 — 세 글자부터 한두 글자 틀려도 본다
    let n = tl.chars().count();
    if n >= 3 {
        let d = edit_distance(&stem, &tl);
        let limit = if n >= 8 { 2 } else { 1 };
        if d <= limit {
            return 30 - (d as i32) * 5;
        }
    }
    0
}

/// 이름이 말(여러 낱말)에 얼마나 맞는가 — 모든 낱말이 걸려야 하고, 점수는 합이다.
pub fn keyword_score(name: &str, keyword: &str) -> i32 {
    let kw = keyword.trim();
    if kw.is_empty() {
        return 1;
    }
    let mut total = 0;
    let mut any = false;
    for t in kw.split_whitespace() {
        let s = token_score(name, t);
        if s <= 0 {
            return 0;
        }
        total += s;
        any = true;
    }
    if any {
        total
    } else {
        0
    }
}

/// 이름이 말에 맞는가 (초성·오타 포함).
pub fn matches_name(name: &str, keyword: &str) -> bool {
    keyword_score(name, keyword) > 0
}

// ────────────────────────────────────────────── 저장소 훑기

#[derive(Debug, Clone)]
pub struct BrainItem {
    pub path: String,
    pub name: String,
    pub size: u64,
    pub mtime: i64,
    pub ext: String,
    pub score: i32,
}

#[derive(Debug)]
pub struct BrainReport {
    pub root: String,
    pub items: Vec<BrainItem>,
    pub scanned: usize,
    pub errors: usize,
    pub truncated: bool,
}

impl BrainReport {
    pub fn to_json(&self) -> String {
        let items: Vec<String> = self
            .items
            .iter()
            .map(|i| {
                format!(
                    "{{\"p\":{},\"n\":{},\"s\":{},\"t\":{},\"x\":{},\"sc\":{}}}",
                    json::q(&i.path),
                    json::q(&i.name),
                    i.size,
                    i.mtime,
                    json::q(&i.ext),
                    i.score
                )
            })
            .collect();
        json::ok_object(&[
            ("root", json::q(&self.root)),
            ("items", json::arr(&items)),
            ("count", self.items.len().to_string()),
            ("scanned", self.scanned.to_string()),
            ("truncated", self.truncated.to_string()),
            ("errors", self.errors.to_string()),
        ])
    }
}

/// `Android/data`·`Android/obb`·숨김 폴더는 건너뛴다 (`recent.rs`·`media.rs` 와 같은 규칙).
fn skip_dir_name(name: &str, show_hidden: bool) -> bool {
    if !show_hidden && name.starts_with('.') {
        return true;
    }
    matches!(name, "Android" | "LOST.DIR" | "lost+found")
}

fn is_skipped_path(p: &Path) -> bool {
    let s = p.to_string_lossy();
    s.ends_with("/Android/data") || s.ends_with("/Android/obb") || s.ends_with("/Android/media")
}

struct Scan<'a> {
    plan: &'a BrainPlan,
    max: usize,
    show_hidden: bool,
    items: Vec<BrainItem>,
    scanned: usize,
    errors: usize,
    truncated: bool,
}

impl<'a> Scan<'a> {
    fn walk(&mut self, dir: &Path, depth: u32) {
        if depth > MAX_DEPTH || self.truncated {
            return;
        }
        let rd = match fs::read_dir(dir) {
            Ok(v) => v,
            Err(_) => {
                self.errors += 1;
                return;
            }
        };
        for entry in rd {
            if self.scanned >= MAX_SCANNED {
                self.truncated = true;
                return;
            }
            let de = match entry {
                Ok(v) => v,
                Err(_) => {
                    self.errors += 1;
                    continue;
                }
            };
            self.scanned += 1;
            let name = de.file_name().to_string_lossy().to_string();
            let path = de.path();
            let md = match fs::symlink_metadata(&path) {
                Ok(m) => m,
                Err(_) => {
                    self.errors += 1;
                    continue;
                }
            };
            let is_dir = md.is_dir() && !md.file_type().is_symlink();
            if is_dir {
                if skip_dir_name(&name, self.show_hidden) {
                    continue;
                }
                if is_skipped_path(&path) {
                    continue;
                }
                self.walk(&path, depth + 1);
                continue;
            }
            if !self.show_hidden && name.starts_with('.') {
                continue;
            }
            let mtime = md
                .modified()
                .ok()
                .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                .map(|d| d.as_secs() as i64)
                .unwrap_or(0);
            let size = md.len();
            if !self.plan.accepts(&name, size, mtime) {
                continue;
            }
            let score = if self.plan.keyword.is_empty() {
                0
            } else {
                keyword_score(&name, &self.plan.keyword)
            };
            self.items.push(BrainItem {
                path: path.to_string_lossy().to_string(),
                name,
                size,
                mtime,
                ext: ext_of(&path.to_string_lossy()),
                score,
            });
            if self.items.len() >= self.max * 4 {
                self.truncated = true;
                return;
            }
        }
    }
}

/// 계획대로 저장소를 훑어 조건에 맞는 파일을 고른다.
pub fn search(root: &str, plan: &BrainPlan, max: usize, show_hidden: bool) -> FsResult<BrainReport> {
    let norm = normalize_path(root);
    let p = Path::new(&norm);
    if !p.is_dir() {
        return Err(FsError::detail(ErrKind::NotDir, norm));
    }
    let mut scan = Scan {
        plan,
        max: max.max(1),
        show_hidden,
        items: Vec::new(),
        scanned: 0,
        errors: 0,
        truncated: false,
    };
    scan.walk(p, 0);
    let mut items = scan.items;
    sort_items(&mut items, plan.sort);
    let truncated = scan.truncated || items.len() > scan.max;
    if items.len() > scan.max {
        items.truncate(scan.max);
    }
    Ok(BrainReport {
        root: norm,
        items,
        scanned: scan.scanned,
        errors: scan.errors,
        truncated,
    })
}

fn sort_items(items: &mut Vec<BrainItem>, sort: SortHint) {
    match sort {
        SortHint::NameAsc => items.sort_by(|a, b| a.name.to_lowercase().cmp(&b.name.to_lowercase())),
        SortHint::SizeDesc => items.sort_by(|a, b| b.size.cmp(&a.size).then(b.mtime.cmp(&a.mtime))),
        SortHint::SizeAsc => items.sort_by(|a, b| a.size.cmp(&b.size).then(b.mtime.cmp(&a.mtime))),
        SortHint::TimeAsc => items.sort_by(|a, b| a.mtime.cmp(&b.mtime)),
        SortHint::ExtAsc => items.sort_by(|a, b| {
            a.ext
                .cmp(&b.ext)
                .then(a.name.to_lowercase().cmp(&b.name.to_lowercase()))
        }),
        SortHint::TimeDesc | SortHint::None => items.sort_by(|a, b| {
            b.mtime
                .cmp(&a.mtime)
                .then(b.score.cmp(&a.score))
                .then(a.name.cmp(&b.name))
        }),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    /// 2026-12-13 16:27:56 KST.
    const NOW: u64 = 1_797_146_876;

    fn plan(q: &str) -> BrainPlan {
        interpret(q, NOW)
    }

    // ── 날짜 도우미

    #[test]
    fn civil_roundtrip() {
        assert_eq!(days_from_civil(1970, 1, 1), 0);
        assert_eq!(days_from_civil(2000, 1, 1), 10_957);
        assert_eq!(civil_from_days(0), (1970, 1, 1));
        assert_eq!(civil_from_days(10_957), (2000, 1, 1));
        assert_eq!(civil_from_days(days_from_civil(2024, 2, 29)), (2024, 2, 29));
    }

    #[test]
    fn kst_midnight_is_9h_before_utc() {
        // 2000-01-01 00:00 KST == 1999-12-31 15:00 UTC
        assert_eq!(kst_midnight(2000, 1, 1), 946_652_400);
        assert_eq!(kst_ymd(946_652_400), (2000, 1, 1));
    }

    #[test]
    fn now_is_the_day_we_think() {
        let (y, m, d) = kst_ymd(NOW as i64);
        assert_eq!((y, m, d), (2026, 12, 13));
    }

    // ── 의도

    #[test]
    fn photo_files_only() {
        let p = plan("사진 파일만 검색해줘");
        assert_eq!(p.action, Action::MediaFiles);
        assert_eq!(p.kind, Kind::Photo);
        assert!(p.keyword.is_empty());
        assert!(!p.dated());
    }

    #[test]
    fn photo_folder_show() {
        let p = plan("사진 폴더 보여줘");
        assert_eq!(p.action, Action::MediaFolders);
        assert_eq!(p.kind, Kind::Photo);
    }

    #[test]
    fn play_video_latest() {
        let p = plan("동영상 파일만 재생해줘");
        assert_eq!(p.action, Action::PlayLatest);
        assert_eq!(p.kind, Kind::Video);
        assert!(p.play);
        assert_eq!(p.sort, SortHint::TimeDesc);
    }

    #[test]
    fn play_music() {
        let p = plan("음악 틀어줘");
        assert_eq!(p.action, Action::PlayLatest);
        assert_eq!(p.kind, Kind::Audio);
    }

    #[test]
    fn noughties_video_search() {
        let p = plan("2000년대 동영상 파일만 찾아줘");
        assert_eq!(p.action, Action::SmartSearch);
        assert_eq!(p.kind, Kind::Video);
        assert_eq!(p.mtime_from, kst_midnight(2000, 1, 1));
        assert_eq!(p.mtime_to, kst_midnight(2010, 1, 1));
        assert!(p.keyword.is_empty());
        assert_eq!(p.date_label, "2000년대");
    }

    #[test]
    fn noughties_range_covers_2009_only() {
        let p = plan("2000년대 사진");
        assert_eq!(p.mtime_from, 946_652_400); // 2000-01-01 00:00 KST
        assert_eq!(p.mtime_to, 1_262_271_600); // 2010-01-01 00:00 KST
        // 2009-12-31 은 들어가고 2010-01-01 은 빠진다
        assert!(p.accepts("a.jpg", 1, 1_262_271_599));
        assert!(!p.accepts("a.jpg", 1, 1_262_271_600));
        assert!(!p.accepts("a.jpg", 1, 946_652_399));
    }

    #[test]
    fn year_2024() {
        let p = plan("2024년 사진");
        assert_eq!(p.action, Action::SmartSearch);
        assert_eq!(p.kind, Kind::Photo);
        assert_eq!(p.mtime_from, kst_midnight(2024, 1, 1));
        assert_eq!(p.mtime_to, kst_midnight(2025, 1, 1));
    }

    #[test]
    fn yesterday_apk() {
        let p = plan("어제 받은 apk");
        assert_eq!(p.action, Action::SmartSearch);
        assert_eq!(p.kind, Kind::Apk);
        let today = day_start(NOW as i64);
        assert_eq!(p.mtime_from, today - 86_400);
        assert_eq!(p.mtime_to, today);
        assert_eq!(p.date_label, "어제");
    }

    #[test]
    fn big_video() {
        let p = plan("용량 큰 영상");
        assert_eq!(p.action, Action::SmartSearch);
        assert_eq!(p.kind, Kind::Video);
        assert_eq!(p.size_min, 50 * MB);
        assert!(p.accepts("a.mp4", 60 * MB, NOW as i64));
        assert!(!p.accepts("a.mp4", 10 * MB, NOW as i64));
    }

    #[test]
    fn explicit_size_and_kind() {
        let p = plan("100MB 이상 pdf 찾아줘");
        assert_eq!(p.kind, Kind::Doc);
        assert_eq!(p.size_min, 100 * MB);
        assert_eq!(p.action, Action::SmartSearch);
    }

    #[test]
    fn open_download() {
        let p = plan("다운로드 열어줘");
        assert_eq!(p.action, Action::OpenDir);
        assert_eq!(p.dir, "download");
    }

    #[test]
    fn open_pictures_folder() {
        let p = plan("사진 폴더 가줘");
        assert_eq!(p.action, Action::OpenDir);
        assert_eq!(p.dir, "pictures");
    }

    #[test]
    fn open_internal_root() {
        let p = plan("내장 메모리");
        assert_eq!(p.action, Action::OpenDir);
        assert_eq!(p.dir, "root");
    }

    #[test]
    fn sort_by_size() {
        let p = plan("크기순 정렬");
        assert_eq!(p.action, Action::Sort);
        assert_eq!(p.sort, SortHint::SizeDesc);
    }

    #[test]
    fn view_icons_and_simple() {
        assert_eq!(plan("아이콘 보기").action, Action::View);
        assert_eq!(plan("아이콘 보기").view, ViewHint::Icons);
        assert_eq!(plan("간단 보기").view, ViewHint::Simple);
        assert_eq!(plan("자세히 보기").view, ViewHint::Detail);
    }

    #[test]
    fn chosung_query() {
        let p = plan("ㅁㄷㅇ 찾아줘");
        assert_eq!(p.action, Action::SmartSearch);
        assert_eq!(p.keyword, "ㅁㄷㅇ");
        assert!(matches_name("마이디어.apk", "ㅁㄷㅇ"));
        assert!(!matches_name("보고서.hwp", "ㅁㄷㅇ"));
    }

    // ── 초성·이름 맞히기

    #[test]
    fn chosung_extracts_initials() {
        assert_eq!(chosung("마이디어"), "ㅁㅇㄷㅇ");
        assert_eq!(chosung("Mdir"), "mdir");
        assert_eq!(chosung("바다 2026"), "ㅂㄷ2026");
        assert!(is_chosung_only("ㅁㄷㅇ"));
        assert!(!is_chosung_only("마이"));
    }

    #[test]
    fn chosung_matching() {
        assert!(chosung_match("마이디어.apk", "ㅁㅇㄷㅇ"));
        assert!(chosung_match("보고서.hwp", "ㅂㄱㅅ"));
        assert!(!chosung_match("사진.jpg", "ㅁㄷㅇ"));
        assert!(chosung_match("영상.mp4", "ㅇㅅ"));
        // 한 글자 초성은 너무 흔해 걸리지 않는다
        assert!(!chosung_match("마이디어.apk", "ㅁ"));
    }

    #[test]
    fn chosung_skips_a_vowel() {
        // "ㅁㄷㅇ" — 마이디어(ㅁㅇㄷㅇ) 처럼 한 글자 건너뛰어도 걸린다
        assert!(chosung_close("마이디어.apk", "ㅁㄷㅇ"));
        assert!(matches_name("마이디어.apk", "ㅁㄷㅇ"));
        assert!(!chosung_close("바닷가.jpg", "ㅁㄷㅇ"));
    }

    #[test]
    fn scores_prefer_exact_then_prefix() {
        let exact = keyword_score("보고서.hwp", "보고서");
        let prefix = keyword_score("보고서_최종.hwp", "보고서");
        let anywhere = keyword_score("2024_보고서.hwp", "보고서");
        assert!(exact > prefix, "{} vs {}", exact, prefix);
        assert!(prefix > anywhere, "{} vs {}", prefix, anywhere);
        assert_eq!(keyword_score("사진.jpg", "보고서"), 0);
    }

    #[test]
    fn typo_tolerated() {
        assert!(matches_name("보고서.hwp", "보고써"));
        assert!(matches_name("vacation.mp4", "vacaton"));
        assert!(!matches_name("보고서.hwp", "완전다른말"));
    }

    #[test]
    fn chosung_beats_nothing() {
        // 초성 검색이 부분 일치보다 낮은 점수라도 걸린다
        let s = keyword_score("마이디어.apk", "ㅁㄷㅇ");
        assert!(s > 0, "{}", s);
        assert!(s < keyword_score("마이디어.apk", "마이"));
    }

    #[test]
    fn multi_word_keyword_needs_all() {
        assert!(matches_name("고양이 사진 2024.jpg", "고양이 2024"));
        assert!(!matches_name("강아지 사진 2024.jpg", "고양이 2024"));
    }

    // ── 파일 훑기

    fn tmp_root(tag: &str) -> std::path::PathBuf {
        let root = std::env::temp_dir().join(format!("mdir-brain-{}-{}", std::process::id(), tag));
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("DCIM")).unwrap();
        fs::create_dir_all(root.join("Download")).unwrap();
        root
    }

    fn put(p: &Path, body: &str) {
        let mut f = fs::File::create(p).unwrap();
        f.write_all(body.as_bytes()).unwrap();
        let _ = f.flush();
    }

    #[test]
    fn search_finds_by_kind_and_name() {
        let root = tmp_root("kind");
        put(&root.join("DCIM/마이디어.jpg"), "x");
        put(&root.join("DCIM/바다.jpg"), "x");
        put(&root.join("Download/보고서.hwp"), "x");
        put(&root.join("Download/마이디어.apk"), "x");

        let p = plan("사진 파일만 검색해줘");
        let rep = search(&root.to_string_lossy(), &p, 100, false).unwrap();
        assert_eq!(rep.items.len(), 2, "{:?}", rep.items);

        let p = plan("ㅁㄷㅇ 찾아줘");
        let rep = search(&root.to_string_lossy(), &p, 100, false).unwrap();
        assert_eq!(rep.items.len(), 2, "{:?}", rep.items); // 마이디어.jpg + 마이디어.apk
        assert!(rep.items.iter().all(|i| i.name.contains("마이디어")));

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn search_respects_period_and_size() {
        let root = tmp_root("period");
        let f = root.join("DCIM/old.jpg");
        put(&f, "12345");
        // mtime 을 2005년으로 돌린다
        let t = std::time::SystemTime::UNIX_EPOCH + std::time::Duration::from_secs(1_113_000_000);
        set_mtime(&f, t);
        assert!(fs::metadata(&f).unwrap().modified().unwrap() >= t);

        let p = plan("2000년대 사진 찾아줘");
        let rep = search(&root.to_string_lossy(), &p, 100, false).unwrap();
        assert_eq!(rep.items.len(), 1, "{:?}", rep.items);

        let p = plan("2024년 사진 찾아줘");
        let rep = search(&root.to_string_lossy(), &p, 100, false).unwrap();
        assert!(rep.items.is_empty(), "{:?}", rep.items);

        let _ = fs::remove_dir_all(root);
    }

    /// 파일 수정 시각을 옮긴다 — 2000년대 파일을 시험하려고 (std `File::set_times`).
    fn set_mtime(p: &Path, t: std::time::SystemTime) {
        let f = fs::OpenOptions::new().write(true).open(p).unwrap();
        let times = fs::FileTimes::new().set_modified(t);
        f.set_times(times).unwrap();
    }

    #[test]
    fn accepts_filters_work() {
        let mut p = plan("2000년대 동영상 찾아줘");
        let in_range = kst_midnight(2005, 5, 5);
        assert!(p.accepts("옛날영상.mp4", 1, in_range));
        assert!(!p.accepts("옛날영상.jpg", 1, in_range)); // 종류
        assert!(!p.accepts("새영상.mp4", 1, kst_midnight(2024, 5, 5))); // 기간

        p = plan("용량 큰 영상");
        assert!(p.accepts("큰.mp4", 60 * MB, NOW as i64));
        assert!(!p.accepts("큰.mp4", 1 * MB, NOW as i64));
    }

    #[test]
    fn sort_hints_apply() {
        let root = tmp_root("sort");
        put(&root.join("DCIM/a.jpg"), "1");
        put(&root.join("DCIM/b.jpg"), "1234567890");
        let p = plan("사진 크기순 정렬");
        let mut rep = search(&root.to_string_lossy(), &p, 100, false).unwrap();
        sort_items(&mut rep.items, SortHint::SizeDesc);
        assert_eq!(rep.items[0].name, "b.jpg");
        sort_items(&mut rep.items, SortHint::SizeAsc);
        assert_eq!(rep.items[0].name, "a.jpg");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn play_latest_picks_newest() {
        let root = tmp_root("play");
        put(&root.join("DCIM/old.mp4"), "1");
        std::thread::sleep(std::time::Duration::from_millis(10));
        put(&root.join("DCIM/new.mp4"), "1");
        let p = plan("동영상 재생해줘");
        let rep = search(&root.to_string_lossy(), &p, 1, false).unwrap();
        assert_eq!(rep.items.len(), 1);
        assert_eq!(rep.items[0].name, "new.mp4");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn json_has_the_fields_java_reads() {
        let p = plan("2000년대 동영상 파일만 찾아줘");
        let js = p.to_json();
        assert!(js.starts_with("{\"ok\":true"));
        assert!(js.contains("\"action\":\"smart_search\""), "{}", js);
        assert!(js.contains("\"kind\":\"video\""), "{}", js);
        assert!(js.contains(&format!("\"from\":{}", kst_midnight(2000, 1, 1))), "{}", js);
        assert!(js.contains("\"label\":\"2000년대 · 동영상\""), "{}", js);
    }

    #[test]
    fn unknown_sentence_is_marked() {
        let p = plan("오늘 기분이 좋아");
        assert!(p.unknown || p.action == Action::SmartSearch);
    }

    #[test]
    fn empty_query_is_unknown() {
        let p = plan("   ");
        assert!(p.unknown);
        assert_eq!(p.action, Action::None);
    }

    #[test]
    fn this_week_and_last_week() {
        let p = plan("이번주 사진");
        assert_eq!(p.date_label, "이번 주");
        assert_eq!(p.mtime_from % 86_400, (-KST).rem_euclid(86_400));
        let p = plan("지난주 영상");
        assert_eq!(p.date_label, "지난 주");
        assert!(p.mtime_from < plan("이번주 사진").mtime_from);
    }

    #[test]
    fn recent_days() {
        let p = plan("최근 3일 사진");
        assert_eq!(p.mtime_from, NOW as i64 - 3 * 86_400);
        assert_eq!(p.date_label, "최근 3일");
        let p = plan("최근 일주일 apk");
        assert_eq!(p.date_label, "최근 7일");
    }

    #[test]
    fn search_plan_from_java_side() {
        let p = search_plan(K_VIDEO, 946_652_400, 1_262_271_600, 0, 0, "");
        assert_eq!(p.kind, Kind::Video);
        assert_eq!(p.action, Action::SmartSearch);
        assert!(p.accepts("old.mp4", 1, 1_100_000_000));
        assert!(!p.accepts("old.jpg", 1, 1_100_000_000));
        assert!(p.label.contains("동영상"), "{}", p.label);

        let p = search_plan(K_ALL, 0, 0, 0, 0, "ㅁㄷㅇ");
        assert!(p.accepts("마이디어.apk", 1, 1_700_000_000));
        assert!(!p.accepts("보고서.hwp", 1, 1_700_000_000));
    }

    #[test]
    fn today_only() {
        let p = plan("오늘 찍은 사진");
        let today = day_start(NOW as i64);
        assert_eq!(p.mtime_from, today);
        assert_eq!(p.mtime_to, today + 86_400);
        assert_eq!(p.date_label, "오늘");
    }
}
