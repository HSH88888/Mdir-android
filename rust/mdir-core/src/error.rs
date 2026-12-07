//! 오류 종류와 한국어 메시지.

use std::io;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ErrKind {
    NotFound,
    Permission,
    NotDir,
    IsDir,
    Exists,
    Invalid,
    Io,
}

impl ErrKind {
    pub fn base_message(self) -> &'static str {
        match self {
            ErrKind::NotFound => "파일이나 폴더를 찾을 수 없습니다",
            ErrKind::Permission => "접근 권한이 없습니다",
            ErrKind::NotDir => "폴더가 아닙니다",
            ErrKind::IsDir => "폴더입니다",
            ErrKind::Exists => "같은 이름이 이미 있습니다",
            ErrKind::Invalid => "잘못된 경로입니다",
            ErrKind::Io => "입출력 오류",
        }
    }
}

#[derive(Debug, Clone)]
pub struct FsError {
    pub kind: ErrKind,
    pub detail: String,
}

impl FsError {
    pub fn new(kind: ErrKind) -> FsError {
        FsError {
            kind,
            detail: String::new(),
        }
    }

    pub fn detail(kind: ErrKind, detail: impl Into<String>) -> FsError {
        FsError {
            kind,
            detail: detail.into(),
        }
    }

    /// 상태줄에 짧게 보여 줄 메시지.
    pub fn message(&self) -> String {
        if self.detail.is_empty() {
            self.kind.base_message().to_string()
        } else {
            format!("{} ({})", self.kind.base_message(), self.detail)
        }
    }

    /// os error 를 사용자 메시지로 옮긴다.
    pub fn from_io(e: &io::Error) -> FsError {
        let kind = match e.kind() {
            io::ErrorKind::NotFound => ErrKind::NotFound,
            io::ErrorKind::PermissionDenied => ErrKind::Permission,
            io::ErrorKind::AlreadyExists => ErrKind::Exists,
            io::ErrorKind::InvalidInput | io::ErrorKind::InvalidData => ErrKind::Invalid,
            _ => ErrKind::Io,
        };
        // 이미 "오류" 문구가 들어 있는 하위 오류는 그대로 쓰는 편이 정확할 때가 있다.
        let raw = e.to_string();
        let detail = if raw.trim().is_empty() {
            String::new()
        } else {
            raw
        };
        FsError { kind, detail }
    }

    /// errno 를 직접 볼 때 (예: EXDEV 18).
    pub fn raw_os(e: &io::Error) -> i32 {
        e.raw_os_error().unwrap_or(0)
    }
}

pub type FsResult<T> = Result<T, FsError>;
