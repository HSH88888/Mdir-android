//! F3 보기: 텍스트(UTF-8) 줄 보기와 이미지 판별.

use std::fs;
use std::io::{Read, Seek, SeekFrom};
use std::path::Path;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;

#[derive(Debug)]
pub struct TextPreview {
    pub text: String,
    pub bytes: u64,
    /// 앞부분만 잘라서 읽었는지.
    pub truncated: bool,
    /// NUL 바이트가 있어 이진 파일로 판단.
    pub binary: bool,
    /// UTF-8 로 읽지 못해 깨진 글자를 바꿔 넣었는지.
    pub lossy: bool,
}

impl TextPreview {
    pub fn line_count(&self) -> usize {
        if self.text.is_empty() {
            0
        } else {
            self.text.split('\n').count()
        }
    }

    pub fn to_json(&self) -> String {
        json::ok_object(&[
            ("data", json::q(&self.text)),
            ("bytes", self.bytes.to_string()),
            ("truncated", self.truncated.to_string()),
            ("binary", self.binary.to_string()),
            ("lossy", self.lossy.to_string()),
            ("lines", self.line_count().to_string()),
        ])
    }
}

pub fn is_image_ext(ext: &str) -> bool {
    matches!(
        ext.to_ascii_lowercase().as_str(),
        "jpg" | "jpeg" | "png" | "gif" | "bmp" | "webp" | "heic" | "heif" | "avif"
    )
}

/// 앞 `max_bytes` 만 읽어 텍스트로 보여 준다. 이진 파일은 그 사실만 알린다.
pub fn read_text(path: &Path, max_bytes: usize) -> FsResult<TextPreview> {
    let mut f = fs::File::open(path).map_err(|e| {
        let mut err = FsError::from_io(&e);
        err.detail = path.to_string_lossy().to_string();
        err
    })?;
    let total = f.metadata().map(|m| m.len()).unwrap_or(0);
    if f.metadata().map(|m| m.is_dir()).unwrap_or(false) {
        return Err(FsError::detail(ErrKind::IsDir, path.to_string_lossy()));
    }

    let cap = max_bytes.max(1);
    let mut buf = Vec::with_capacity(cap.min(total as usize + 1));
    {
        let mut take = f.by_ref().take(cap as u64 + 1);
        take.read_to_end(&mut buf).map_err(|e| FsError::from_io(&e))?;
    }
    let truncated = buf.len() > cap || (total as usize) > cap;
    if buf.len() > cap {
        buf.truncate(cap);
        // 잘린 위치가 UTF-8 문자 중간이면 그 문자를 버린다.
        while !buf.is_empty() && std::str::from_utf8(&buf).is_err() {
            buf.pop();
        }
    }

    let binary = buf.iter().any(|b| *b == 0);
    if binary {
        return Ok(TextPreview {
            text: String::new(),
            bytes: total,
            truncated,
            binary: true,
            lossy: false,
        });
    }

    let mut text = match String::from_utf8(buf) {
        Ok(s) => s,
        Err(e) => String::from_utf8_lossy(e.as_bytes()).to_string(),
    };
    let lossy = text.contains('\u{FFFD}');
    if text.starts_with('\u{FEFF}') {
        text.remove(0);
    }
    // DOS 시절 뷰어처럼 CR 만 있는 파일도 줄바꿈으로.
    if text.contains('\r') && !text.contains("\r\n") {
        text = text.replace('\r', "\n");
    }

    Ok(TextPreview {
        text,
        bytes: total,
        truncated,
        binary: false,
        lossy,
    })
}

/// 파일 앞부분 몇 바이트(이미지 시그니처 판별용).
pub fn read_head(path: &Path, n: usize) -> FsResult<Vec<u8>> {
    let mut f = fs::File::open(path).map_err(|e| FsError::from_io(&e))?;
    f.seek(SeekFrom::Start(0)).ok();
    let mut buf = vec![0u8; n];
    let got = f.read(&mut buf).map_err(|e| FsError::from_io(&e))?;
    buf.truncate(got);
    Ok(buf)
}

/// 확장자 대신 파일 머리글자로 이미지인지 확인한다.
pub fn looks_like_image(head: &[u8]) -> bool {
    if head.len() >= 3 && head[0] == 0xFF && head[1] == 0xD8 && head[2] == 0xFF {
        return true; // jpeg
    }
    if head.len() >= 8 && head[..8] == [0x89, b'P', b'N', b'G', 0x0D, 0x0A, 0x1A, 0x0A] {
        return true; // png
    }
    if head.len() >= 6 && (&head[..6] == b"GIF87a" || &head[..6] == b"GIF89a") {
        return true;
    }
    if head.len() >= 2 && head[0] == b'B' && head[1] == b'M' {
        return true; // bmp
    }
    if head.len() >= 12 && &head[..4] == b"RIFF" && &head[8..12] == b"WEBP" {
        return true;
    }
    false
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn write_tmp(name: &str, data: &[u8]) -> std::path::PathBuf {
        let mut p = std::env::temp_dir();
        p.push(format!("mdir-text-{}-{}", std::process::id(), name));
        let mut f = fs::File::create(&p).unwrap();
        f.write_all(data).unwrap();
        p
    }

    #[test]
    fn reads_korean_text() {
        let p = write_tmp("k.txt", "첫 줄\n둘째 줄\n".as_bytes());
        let t = read_text(&p, 4096).unwrap();
        assert!(!t.binary);
        assert_eq!(t.line_count(), 3);
        assert!(t.text.starts_with("첫 줄"));
        let _ = fs::remove_file(p);
    }

    #[test]
    fn truncates_at_char_boundary() {
        let p = write_tmp("t.txt", "가나다라마바사".as_bytes());
        let t = read_text(&p, 7).unwrap();
        assert!(t.truncated);
        assert!(t.text == "가나" || t.text == "가나다");
        let _ = fs::remove_file(p);
    }

    #[test]
    fn detects_binary() {
        let p = write_tmp("b.bin", &[1, 0, 2, 0, 3]);
        let t = read_text(&p, 4096).unwrap();
        assert!(t.binary);
        let _ = fs::remove_file(p);
    }

    #[test]
    fn image_signatures() {
        assert!(looks_like_image(&[0xFF, 0xD8, 0xFF, 0xE0]));
        assert!(looks_like_image(&[0x89, b'P', b'N', b'G', 0x0D, 0x0A, 0x1A, 0x0A, 0]));
        assert!(!looks_like_image(b"hello"));
        assert!(is_image_ext("JPG"));
    }
}
