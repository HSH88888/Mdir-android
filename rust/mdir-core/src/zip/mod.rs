//! ZIP 압축/풀기 — 순수 Rust 구현 (CRC32, DEFLATE 직접 구현).
//!
//! · 만들기: 고정 허프만 DEFLATE, 큰 파일은 무압축 + 데이터 기술자로 흘려 쓴다.
//! · 풀기: ZIP64 를 제외한 표준 ZIP(중앙 디렉토리 기준), 경로 탈출(zip-slip) 차단.

pub mod crc;
pub mod deflate;
pub mod inflate;

use std::fs::{self, File};
use std::io::{BufWriter, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use crate::error::{ErrKind, FsError, FsResult};
use crate::json;
use crate::normalize_path;

const SIG_LOCAL: u32 = 0x0403_4b50;
const SIG_CENTRAL: u32 = 0x0201_4b50;
const SIG_EOCD: u32 = 0x0605_4b50;
const SIG_DESC: u32 = 0x0807_4b50;

/// 이 크기보다 큰 파일은 메모리에 올리지 않고 무압축으로 흘려 쓴다.
const IN_MEMORY_LIMIT: u64 = 8 * 1024 * 1024;
/// 풀 때 한 항목의 최대 크기.
const EXTRACT_LIMIT: u64 = 512 * 1024 * 1024;

#[derive(Debug, Clone)]
pub struct ZipItem {
    pub name: String,
    pub size: u64,
    pub compressed: u64,
    pub is_dir: bool,
    pub mtime: i64,
}

#[derive(Debug, Default)]
pub struct ZipReport {
    pub items: usize,
    pub bytes: u64,
    pub skipped: usize,
    pub failed: Vec<(String, String)>,
    pub out: String,
}

impl ZipReport {
    pub fn to_json(&self, label: &str) -> String {
        let fails: Vec<String> = self
            .failed
            .iter()
            .map(|(p, e)| format!("{{\"p\":{},\"e\":{}}}", json::q(p), json::q(e)))
            .collect();
        let mut msg = format!("{} {}개 완료", label, self.items);
        if self.skipped > 0 {
            msg.push_str(&format!(", {}개 건너뜀", self.skipped));
        }
        if !self.failed.is_empty() {
            msg.push_str(&format!(", {}개 실패 ({})", self.failed.len(), self.failed[0].1));
        }
        json::ok_object(&[
            ("items", self.items.to_string()),
            ("bytes", self.bytes.to_string()),
            ("skipped", self.skipped.to_string()),
            ("failed", json::arr(&fails)),
            ("out", json::q(&self.out)),
            ("msg", json::q(&msg)),
        ])
    }
}

// ---------------------------------------------------------------- 시간

fn civil_from_days(z: i64) -> (i64, u32, u32) {
    let z = z + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = (z - era * 146_097) as u64;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe as i64 + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (if m <= 2 { y + 1 } else { y }, m, d)
}

/// 유닉스 초 → (DOS 시각, DOS 날짜). `tz_min` 은 분 단위 시간대 보정.
fn dos_datetime(secs: i64, tz_min: i32) -> (u16, u16) {
    let local = secs + (tz_min as i64) * 60;
    if local <= 0 {
        return (0, (1 << 5) | 1); // 1980-01-01 00:00
    }
    let days = local.div_euclid(86_400);
    let rem = local.rem_euclid(86_400);
    let (y, m, d) = civil_from_days(days);
    let year = y.clamp(1980, 2107) as u16;
    let hh = (rem / 3600) as u16;
    let mm = ((rem % 3600) / 60) as u16;
    let ss = ((rem % 60) / 2) as u16;
    let date = ((year - 1980) << 9) | (m as u16) << 5 | (d as u16);
    let time = (hh << 11) | (mm << 5) | ss;
    (time, date)
}

fn mtime_secs(md: &fs::Metadata) -> i64 {
    md.modified()
        .ok()
        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

// ---------------------------------------------------------------- 쓰기

struct ZipOut {
    w: BufWriter<File>,
    off: u64,
}

impl ZipOut {
    fn new(f: File) -> ZipOut {
        ZipOut {
            w: BufWriter::new(f),
            off: 0,
        }
    }
    fn bytes(&mut self, b: &[u8]) -> std::io::Result<()> {
        self.w.write_all(b)?;
        self.off += b.len() as u64;
        Ok(())
    }
    fn u16(&mut self, v: u16) -> std::io::Result<()> {
        self.bytes(&v.to_le_bytes())
    }
    fn u32(&mut self, v: u32) -> std::io::Result<()> {
        self.bytes(&v.to_le_bytes())
    }
}

struct Pending {
    name: Vec<u8>,
    method: u16,
    crc: u32,
    csize: u32,
    usize_: u32,
    time: u16,
    date: u16,
    offset: u32,
    is_dir: bool,
}

/// 항목 수집: (실제 경로, ZIP 내부 이름, 폴더인지, 수정시각)
fn collect(srcs: &[String], base: &str) -> Vec<(PathBuf, String, bool, i64)> {
    let mut out = Vec::new();
    let base_n = normalize_path(base);
    for s in srcs {
        let p = PathBuf::from(normalize_path(s));
        let md = match fs::symlink_metadata(&p) {
            Ok(m) => m,
            Err(_) => continue,
        };
        let name = p
            .file_name()
            .map(|n| n.to_string_lossy().to_string())
            .unwrap_or_else(|| "item".to_string());
        let is_dir = md.is_dir() && !md.file_type().is_symlink();
        // 기본 폴더 기준 상대 경로
        let full = p.to_string_lossy().to_string();
        let rel = if full.starts_with(&format!("{}/", base_n)) {
            full[base_n.len() + 1..].to_string()
        } else {
            name.clone()
        };
        let rel = rel.replace('\\', "/");
        if is_dir {
            out.push((p.clone(), format!("{}/", rel.trim_end_matches('/')), true, mtime_secs(&md)));
            walk_dir(&p, &format!("{}/", rel.trim_end_matches('/')), &mut out, 0);
        } else {
            out.push((p, rel, false, mtime_secs(&md)));
        }
    }
    out
}

fn walk_dir(dir: &Path, prefix: &str, out: &mut Vec<(PathBuf, String, bool, i64)>, depth: u32) {
    if depth > 48 {
        return;
    }
    let rd = match fs::read_dir(dir) {
        Ok(v) => v,
        Err(_) => return,
    };
    let mut items: Vec<_> = rd.filter_map(|e| e.ok()).collect();
    items.sort_by_key(|e| e.file_name());
    for de in items {
        let p = de.path();
        let md = match fs::symlink_metadata(&p) {
            Ok(m) => m,
            Err(_) => continue,
        };
        let name = de.file_name().to_string_lossy().to_string();
        let rel = format!("{}{}", prefix, name);
        let is_dir = md.is_dir() && !md.file_type().is_symlink();
        if is_dir {
            out.push((p.clone(), format!("{}/", rel), true, mtime_secs(&md)));
            walk_dir(&p, &format!("{}/", rel), out, depth + 1);
        } else {
            out.push((p, rel, false, mtime_secs(&md)));
        }
    }
}

/// ZIP 만들기. 성공하면 보고서의 `out` 에 만들어진 경로가 들어간다.
pub fn create(srcs: &[String], base: &str, out_path: &str, tz_min: i32) -> FsResult<ZipReport> {
    let items = collect(srcs, base);
    if items.is_empty() {
        return Err(FsError::detail(ErrKind::NotFound, "압축할 항목이 없습니다"));
    }
    if items.len() > 65_000 {
        return Err(FsError::detail(ErrKind::Invalid, "항목이 너무 많습니다(65000개 초과)"));
    }
    let out_n = normalize_path(out_path);
    let f = File::create(&out_n).map_err(|e| FsError::from_io(&e))?;
    let mut z = ZipOut::new(f);
    let mut pending: Vec<Pending> = Vec::with_capacity(items.len());
    let mut rep = ZipReport {
        out: out_n.clone(),
        ..Default::default()
    };
    let io_err = |e: std::io::Error| FsError::detail(ErrKind::Io, e.to_string());

    for (path, rel, is_dir, mtime) in items {
        let (time, date) = dos_datetime(mtime, tz_min);
        let name = rel.as_bytes().to_vec();
        let offset = z.off as u32;
        if is_dir {
            z.u32(SIG_LOCAL).map_err(io_err)?;
            z.u16(20).map_err(io_err)?;
            z.u16(0x0800).map_err(io_err)?; // UTF-8
            z.u16(0).map_err(io_err)?; // store
            z.u16(time).map_err(io_err)?;
            z.u16(date).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u16(name.len() as u16).map_err(io_err)?;
            z.u16(0).map_err(io_err)?;
            z.bytes(&name).map_err(io_err)?;
            pending.push(Pending {
                name,
                method: 0,
                crc: 0,
                csize: 0,
                usize_: 0,
                time,
                date,
                offset,
                is_dir: true,
            });
            continue;
        }

        let md = match fs::metadata(&path) {
            Ok(m) => m,
            Err(_) => {
                rep.failed.push((rel.clone(), "파일을 읽을 수 없습니다".into()));
                continue;
            }
        };
        let size = md.len();

        if size <= IN_MEMORY_LIMIT {
            let data = match fs::read(&path) {
                Ok(d) => d,
                Err(_) => {
                    rep.failed.push((rel.clone(), "파일을 읽을 수 없습니다".into()));
                    continue;
                }
            };
            let crc = crc::crc32(&data);
            let comp = deflate::deflate(&data);
            let (method, body) = if comp.len() < data.len() {
                (8u16, comp)
            } else {
                (0u16, data.clone())
            };
            z.u32(SIG_LOCAL).map_err(io_err)?;
            z.u16(20).map_err(io_err)?;
            z.u16(0x0800).map_err(io_err)?;
            z.u16(method).map_err(io_err)?;
            z.u16(time).map_err(io_err)?;
            z.u16(date).map_err(io_err)?;
            z.u32(crc).map_err(io_err)?;
            z.u32(body.len() as u32).map_err(io_err)?;
            z.u32(data.len() as u32).map_err(io_err)?;
            z.u16(name.len() as u16).map_err(io_err)?;
            z.u16(0).map_err(io_err)?;
            z.bytes(&name).map_err(io_err)?;
            z.bytes(&body).map_err(io_err)?;
            pending.push(Pending {
                name,
                method,
                crc,
                csize: body.len() as u32,
                usize_: data.len() as u32,
                time,
                date,
                offset,
                is_dir: false,
            });
            rep.items += 1;
            rep.bytes += data.len() as u64;
        } else {
            // 큰 파일: 무압축 + 데이터 기술자(크기를 미리 모른다).
            z.u32(SIG_LOCAL).map_err(io_err)?;
            z.u16(20).map_err(io_err)?;
            z.u16(0x0808).map_err(io_err)?; // UTF-8 | descriptor
            z.u16(0).map_err(io_err)?;
            z.u16(time).map_err(io_err)?;
            z.u16(date).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u32(0).map_err(io_err)?;
            z.u16(name.len() as u16).map_err(io_err)?;
            z.u16(0).map_err(io_err)?;
            z.bytes(&name).map_err(io_err)?;

            let mut fr = match File::open(&path) {
                Ok(f) => f,
                Err(_) => {
                    rep.failed.push((rel.clone(), "파일을 열 수 없습니다".into()));
                    continue;
                }
            };
            let mut crc = 0u32;
            let mut total = 0u64;
            let mut buf = vec![0u8; 1 << 20];
            let mut bad = false;
            loop {
                let got = match fr.read(&mut buf) {
                    Ok(0) => break,
                    Ok(g) => g,
                    Err(_) => {
                        bad = true;
                        break;
                    }
                };
                crc = crc::crc32_update(crc, &buf[..got]);
                total += got as u64;
                if z.bytes(&buf[..got]).is_err() {
                    bad = true;
                    break;
                }
            }
            if bad || total > u32::MAX as u64 {
                rep.failed.push((rel.clone(), "파일이 너무 크거나 읽기 실패".into()));
                continue;
            }
            z.u32(SIG_DESC).map_err(io_err)?;
            z.u32(crc).map_err(io_err)?;
            z.u32(total as u32).map_err(io_err)?;
            z.u32(total as u32).map_err(io_err)?;
            pending.push(Pending {
                name,
                method: 0,
                crc,
                csize: total as u32,
                usize_: total as u32,
                time,
                date,
                offset,
                is_dir: false,
            });
            rep.items += 1;
            rep.bytes += total;
        }
    }

    if pending.is_empty() {
        return Err(FsError::detail(ErrKind::Invalid, "압축할 수 있는 항목이 없습니다"));
    }

    // 중앙 디렉토리
    let cd_start = z.off as u32;
    for p in &pending {
        z.u32(SIG_CENTRAL).map_err(io_err)?;
        z.u16(0x031E).map_err(io_err)?; // made by: unix, 3.0
        z.u16(20).map_err(io_err)?;
        z.u16(if p.is_dir { 0x0800 } else { 0x0800 }).map_err(io_err)?;
        z.u16(p.method).map_err(io_err)?;
        z.u16(p.time).map_err(io_err)?;
        z.u16(p.date).map_err(io_err)?;
        z.u32(p.crc).map_err(io_err)?;
        z.u32(p.csize).map_err(io_err)?;
        z.u32(p.usize_).map_err(io_err)?;
        z.u16(p.name.len() as u16).map_err(io_err)?;
        z.u16(0).map_err(io_err)?; // extra
        z.u16(0).map_err(io_err)?; // comment
        z.u16(0).map_err(io_err)?; // disk
        z.u16(0).map_err(io_err)?; // internal attr
        let ext: u32 = if p.is_dir {
            (0o40755u32 << 16) | 0x10
        } else {
            0o100644u32 << 16
        };
        z.u32(ext).map_err(io_err)?;
        z.u32(p.offset).map_err(io_err)?;
        z.bytes(&p.name).map_err(io_err)?;
    }
    let cd_size = z.off as u32 - cd_start;
    z.u32(SIG_EOCD).map_err(io_err)?;
    z.u16(0).map_err(io_err)?;
    z.u16(0).map_err(io_err)?;
    z.u16(pending.len() as u16).map_err(io_err)?;
    z.u16(pending.len() as u16).map_err(io_err)?;
    z.u32(cd_size).map_err(io_err)?;
    z.u32(cd_start).map_err(io_err)?;
    z.u16(0).map_err(io_err)?;
    z.w.flush().map_err(io_err)?;

    Ok(rep)
}

// ---------------------------------------------------------------- 읽기

fn read_u16(b: &[u8], o: usize) -> u16 {
    u16::from_le_bytes([b[o], b[o + 1]])
}
fn read_u32(b: &[u8], o: usize) -> u32 {
    u32::from_le_bytes([b[o], b[o + 1], b[o + 2], b[o + 3]])
}

fn find_eocd(tail: &[u8], tail_start: u64) -> Option<u64> {
    if tail.len() < 22 {
        return None;
    }
    let mut i = tail.len() - 22;
    loop {
        if read_u32(tail, i) == SIG_EOCD {
            return Some(tail_start + i as u64);
        }
        if i == 0 {
            return None;
        }
        i -= 1;
    }
}

/// ZIP 안의 항목 목록.
pub fn list(zip_path: &str) -> FsResult<Vec<ZipItem>> {
    let p = normalize_path(zip_path);
    let mut f = File::open(&p).map_err(|e| FsError::from_io(&e))?;
    let len = f.metadata().map_err(|e| FsError::from_io(&e))?.len();
    if len < 22 {
        return Err(FsError::detail(ErrKind::Invalid, "ZIP 파일이 아닙니다"));
    }
    let tail_len = len.min(70_000) as usize;
    let mut tail = vec![0u8; tail_len];
    f.seek(SeekFrom::Start(len - tail_len as u64))
        .map_err(|e| FsError::from_io(&e))?;
    f.read_exact(&mut tail).map_err(|e| FsError::from_io(&e))?;
    let eocd = match find_eocd(&tail, len - tail_len as u64) {
        Some(o) => o,
        None => return Err(FsError::detail(ErrKind::Invalid, "ZIP 중앙 디렉토리를 찾지 못했습니다")),
    };
    let ei = (eocd - (len - tail_len as u64)) as usize;
    let count = read_u16(&tail, ei + 10) as usize;
    let cd_size = read_u32(&tail, ei + 12) as u64;
    let cd_off = read_u32(&tail, ei + 16) as u64;
    if cd_off + cd_size > len {
        return Err(FsError::detail(ErrKind::Invalid, "ZIP 중앙 디렉토리 위치가 잘못되었습니다"));
    }
    let mut cd = vec![0u8; cd_size as usize];
    f.seek(SeekFrom::Start(cd_off)).map_err(|e| FsError::from_io(&e))?;
    f.read_exact(&mut cd).map_err(|e| FsError::from_io(&e))?;

    let mut out = Vec::with_capacity(count);
    let mut o = 0usize;
    for _ in 0..count {
        if o + 46 > cd.len() || read_u32(&cd, o) != SIG_CENTRAL {
            break;
        }
        let method = read_u16(&cd, o + 10);
        let time = read_u16(&cd, o + 12);
        let date = read_u16(&cd, o + 14);
        let csize = read_u32(&cd, o + 20) as u64;
        let usize_ = read_u32(&cd, o + 24) as u64;
        let nlen = read_u16(&cd, o + 28) as usize;
        let elen = read_u16(&cd, o + 30) as usize;
        let clen = read_u16(&cd, o + 32) as usize;
        let name_start = o + 46;
        if name_start + nlen > cd.len() {
            break;
        }
        let name = String::from_utf8_lossy(&cd[name_start..name_start + nlen]).to_string();
        let is_dir = name.ends_with('/');
        let mtime = dos_to_unix(date, time);
        out.push(ZipItem {
            name,
            size: usize_,
            compressed: csize,
            is_dir,
            mtime,
        });
        o = name_start + nlen + elen + clen;
        let _ = method;
    }
    Ok(out)
}

fn dos_to_unix(date: u16, time: u16) -> i64 {
    let y = 1980 + ((date >> 9) as i64 & 0x7F);
    let m = ((date >> 5) & 0x0F) as i64;
    let d = (date & 0x1F) as i64;
    let hh = (time >> 11) as i64;
    let mm = ((time >> 5) & 0x3F) as i64;
    let ss = ((time & 0x1F) * 2) as i64;
    if m < 1 || m > 12 || d < 1 || d > 31 {
        return 0;
    }
    // civil → days
    let yy = if m <= 2 { y - 1 } else { y };
    let era = if yy >= 0 { yy } else { yy - 399 } / 400;
    let yoe = yy - era * 400;
    let mp = if m > 2 { m - 3 } else { m + 9 };
    let doy = (153 * mp + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    let days = era * 146_097 + doe - 719_468;
    days * 86_400 + hh * 3600 + mm * 60 + ss
}

fn safe_rel(name: &str) -> Option<String> {
    let n = name.replace('\\', "/");
    let n = n.trim_start_matches('/');
    if n.is_empty() {
        return None;
    }
    for part in n.split('/') {
        if part == ".." || part == "." {
            return None;
        }
        if part.contains(':') && part.len() <= 3 {
            return None;
        }
    }
    Some(n.to_string())
}

/// ZIP 풀기. `dst` 폴더 안에 원래 구조대로 푼다.
pub fn extract(zip_path: &str, dst: &str) -> FsResult<ZipReport> {
    let zp = normalize_path(zip_path);
    let dst_n = normalize_path(dst);
    let items = list(&zp)?;
    if items.is_empty() {
        return Err(FsError::detail(ErrKind::Invalid, "비어 있는 ZIP 입니다"));
    }
    fs::create_dir_all(&dst_n).map_err(|e| FsError::from_io(&e))?;

    let mut f = File::open(&zp).map_err(|e| FsError::from_io(&e))?;
    let len = f.metadata().map_err(|e| FsError::from_io(&e))?.len();
    let tail_len = len.min(70_000) as usize;
    let mut tail = vec![0u8; tail_len];
    f.seek(SeekFrom::Start(len - tail_len as u64)).map_err(|e| FsError::from_io(&e))?;
    f.read_exact(&mut tail).map_err(|e| FsError::from_io(&e))?;
    let eocd = match find_eocd(&tail, len - tail_len as u64) {
        Some(o) => o,
        None => return Err(FsError::detail(ErrKind::Invalid, "ZIP 중앙 디렉토리를 찾지 못했습니다")),
    };
    let ei = (eocd - (len - tail_len as u64)) as usize;
    let count = read_u16(&tail, ei + 10) as usize;
    let cd_size = read_u32(&tail, ei + 12) as u64;
    let cd_off = read_u32(&tail, ei + 16) as u64;
    let mut cd = vec![0u8; cd_size as usize];
    f.seek(SeekFrom::Start(cd_off)).map_err(|e| FsError::from_io(&e))?;
    f.read_exact(&mut cd).map_err(|e| FsError::from_io(&e))?;

    let mut rep = ZipReport {
        out: dst_n.clone(),
        ..Default::default()
    };
    let mut o = 0usize;
    for _ in 0..count {
        if o + 46 > cd.len() || read_u32(&cd, o) != SIG_CENTRAL {
            break;
        }
        let method = read_u16(&cd, o + 10);
        let crc_expect = read_u32(&cd, o + 16);
        let csize = read_u32(&cd, o + 20) as u64;
        let usize_ = read_u32(&cd, o + 24) as u64;
        let nlen = read_u16(&cd, o + 28) as usize;
        let elen = read_u16(&cd, o + 30) as usize;
        let clen = read_u16(&cd, o + 32) as usize;
        let lho = read_u32(&cd, o + 42) as u64;
        let name_start = o + 46;
        if name_start + nlen > cd.len() {
            break;
        }
        let raw_name = String::from_utf8_lossy(&cd[name_start..name_start + nlen]).to_string();
        o = name_start + nlen + elen + clen;

        let rel = match safe_rel(&raw_name) {
            Some(r) => r,
            None => {
                rep.skipped += 1;
                continue;
            }
        };
        let dest = Path::new(&dst_n).join(&rel);
        if raw_name.ends_with('/') || usize_ == 0 && rel.ends_with('/') {
            let _ = fs::create_dir_all(&dest);
            continue;
        }
        if let Some(parent) = dest.parent() {
            let _ = fs::create_dir_all(parent);
        }

        if usize_ > EXTRACT_LIMIT || csize > EXTRACT_LIMIT {
            rep.failed.push((rel.clone(), "항목이 너무 큽니다".into()));
            continue;
        }
        // 로컬 헤더로 데이터 시작 위치 계산
        if lho + 30 > len {
            rep.failed.push((rel.clone(), "로컬 헤더 위치 오류".into()));
            continue;
        }
        let mut lh = [0u8; 30];
        if f.seek(SeekFrom::Start(lho)).is_err() || f.read_exact(&mut lh).is_err() {
            rep.failed.push((rel.clone(), "로컬 헤더를 읽지 못했습니다".into()));
            continue;
        }
        if read_u32(&lh, 0) != SIG_LOCAL {
            rep.failed.push((rel.clone(), "ZIP 형식이 아닙니다".into()));
            continue;
        }
        let lnlen = read_u16(&lh, 26) as u64;
        let lelen = read_u16(&lh, 28) as u64;
        let data_start = lho + 30 + lnlen + lelen;
        if data_start + csize > len {
            rep.failed.push((rel.clone(), "데이터가 잘렸습니다".into()));
            continue;
        }
        let mut comp = vec![0u8; csize as usize];
        if f.seek(SeekFrom::Start(data_start)).is_err() || f.read_exact(&mut comp).is_err() {
            rep.failed.push((rel.clone(), "압축 데이터를 읽지 못했습니다".into()));
            continue;
        }
        let data = match method {
            0 => comp,
            8 => match inflate::inflate(&comp, usize_ as usize + 16) {
                Ok(d) => d,
                Err(e) => {
                    rep.failed.push((rel.clone(), e));
                    continue;
                }
            },
            _ => {
                rep.failed.push((rel.clone(), format!("지원하지 않는 압축 방식({})", method)));
                continue;
            }
        };
        if data.len() as u64 != usize_ {
            rep.failed.push((rel.clone(), "크기가 맞지 않습니다".into()));
            continue;
        }
        if crc::crc32(&data) != crc_expect {
            rep.failed.push((rel.clone(), "CRC 검사 실패".into()));
            continue;
        }
        match fs::write(&dest, &data) {
            Ok(_) => {
                rep.items += 1;
                rep.bytes += data.len() as u64;
            }
            Err(e) => rep.failed.push((rel.clone(), format!("저장 실패: {}", e))),
        }
    }
    Ok(rep)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tmp(tag: &str) -> PathBuf {
        let mut p = std::env::temp_dir();
        p.push(format!(
            "mdir-zip-{}-{}-{}",
            tag,
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .map(|d| d.as_nanos())
                .unwrap_or(0)
        ));
        fs::create_dir_all(&p).unwrap();
        p
    }

    #[test]
    fn create_list_extract_korean() {
        let root = tmp("rt");
        let src = root.join("자료");
        fs::create_dir_all(src.join("하위")).unwrap();
        fs::write(src.join("보고서.txt"), "한글 내용입니다.\n".as_bytes()).unwrap();
        fs::write(src.join("하위/그림.bin"), vec![7u8; 5000]).unwrap();

        let zpath = root.join("묶음.zip");
        let rep = create(
            &[src.to_string_lossy().to_string()],
            &root.to_string_lossy(),
            &zpath.to_string_lossy(),
            540,
        )
        .unwrap();
        assert_eq!(rep.items, 2, "failed={:?}", rep.failed);
        assert!(zpath.exists());

        let items = list(&zpath.to_string_lossy()).unwrap();
        assert_eq!(items.len(), 4, "{:?}", items); // 폴더 2 + 파일 2

        let out = root.join("풀기");
        let r2 = extract(&zpath.to_string_lossy(), &out.to_string_lossy()).unwrap();
        assert_eq!(r2.items, 2, "failed={:?}", r2.failed);
        assert_eq!(
            fs::read(out.join("자료/보고서.txt")).unwrap(),
            "한글 내용입니다.\n".as_bytes()
        );
        assert_eq!(fs::read(out.join("자료/하위/그림.bin")).unwrap().len(), 5000);
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn rejects_zip_slip() {
        assert!(safe_rel("../etc/passwd").is_none());
        assert!(safe_rel("/abs/path").is_some());
        assert!(safe_rel("ok/file.txt").is_some());
    }

    #[test]
    fn dos_time_roundtrip() {
        let (t, d) = dos_datetime(1_800_000_000, 540);
        let back = dos_to_unix(d, t);
        // 2초 단위 반올림 오차만 허용
        assert!((back - (1_800_000_000 + 540 * 60)).abs() <= 2, "{} vs {}", back, 1_800_000_000);
    }
}
