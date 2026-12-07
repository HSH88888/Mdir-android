//! RFC 1951 DEFLATE 압축기 — 고정 허프만 부호 + LZ77(해시 사슬).
//!
//! `zip` crate 를 쓰지 않고 순수 Rust 로 ZIP 을 만들기 위한 압축기다.
//! 압축률은 zlib 기본값보다 조금 떨어지지만, 해제는 표준 도구 어디서나 된다.

const WINDOW: usize = 32768;
const MIN_MATCH: usize = 3;
const MAX_MATCH: usize = 258;
const HASH_BITS: u32 = 15;
const HASH_SIZE: usize = 1 << HASH_BITS;
const MAX_CHAIN: usize = 24;

const LEN_BASE: [u16; 29] = [
    3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131,
    163, 195, 227, 258,
];
const LEN_EXTRA: [u8; 29] = [
    0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
];
const DIST_BASE: [u16; 30] = [
    1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537,
    2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577,
];
const DIST_EXTRA: [u8; 30] = [0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13];

struct BitWriter {
    out: Vec<u8>,
    buf: u32,
    cnt: u32,
}

impl BitWriter {
    fn new() -> BitWriter {
        BitWriter {
            out: Vec::new(),
            buf: 0,
            cnt: 0,
        }
    }

    /// LSB 부터 채운다.
    fn write(&mut self, val: u32, n: u32) {
        if n == 0 {
            return;
        }
        let v = if n >= 32 { val } else { val & ((1u32 << n) - 1) };
        self.buf |= v << self.cnt;
        self.cnt += n;
        while self.cnt >= 8 {
            self.out.push((self.buf & 0xFF) as u8);
            self.buf >>= 8;
            self.cnt -= 8;
        }
    }

    /// 허프만 부호는 MSB 부터 나가므로 비트를 뒤집어 쓴다.
    fn write_code(&mut self, code: u16, len: u8) {
        let mut rev: u32 = 0;
        for i in 0..len {
            rev = (rev << 1) | (((code >> i) & 1) as u32);
        }
        self.write(rev, len as u32);
    }

    fn finish(mut self) -> Vec<u8> {
        if self.cnt > 0 {
            self.out.push((self.buf & 0xFF) as u8);
            self.buf = 0;
            self.cnt = 0;
        }
        self.out
    }
}

fn lit_code(sym: u16) -> (u16, u8) {
    if sym <= 143 {
        (0x30 + sym, 8)
    } else if sym <= 255 {
        (0x190 + (sym - 144), 9)
    } else if sym <= 279 {
        (sym - 256, 7)
    } else {
        (0xC0 + (sym - 280), 8)
    }
}

fn len_symbol(l: usize) -> (u16, u8, u16) {
    let mut i = 28;
    while i > 0 && (LEN_BASE[i] as usize) > l {
        i -= 1;
    }
    (
        257 + i as u16,
        LEN_EXTRA[i],
        (l - LEN_BASE[i] as usize) as u16,
    )
}

fn dist_symbol(d: usize) -> (u16, u8, u16) {
    let mut i = 29;
    while i > 0 && (DIST_BASE[i] as usize) > d {
        i -= 1;
    }
    (i as u16, DIST_EXTRA[i], (d - DIST_BASE[i] as usize) as u16)
}

fn hash3(d: &[u8], i: usize) -> usize {
    let a = d[i] as usize;
    let b = d[i + 1] as usize;
    let c = d[i + 2] as usize;
    ((a << 10) ^ (b << 5) ^ c) & (HASH_SIZE - 1)
}

/// 데이터를 DEFLATE 스트림(zlib/gzip 헤더 없음)으로 압축한다.
pub fn deflate(data: &[u8]) -> Vec<u8> {
    let mut w = BitWriter::new();
    w.write(1, 1); // BFINAL
    w.write(1, 2); // BTYPE = 01 (고정 허프만)

    let n = data.len();
    let mut head = vec![u32::MAX; HASH_SIZE];
    let mut prev = vec![u32::MAX; WINDOW];

    let insert = |head: &mut Vec<u32>, prev: &mut Vec<u32>, pos: usize| {
        if pos + MIN_MATCH <= n {
            let h = hash3(data, pos);
            prev[pos & (WINDOW - 1)] = head[h];
            head[h] = pos as u32;
        }
    };

    let mut pos = 0usize;
    while pos < n {
        let mut best_len = 0usize;
        let mut best_dist = 0usize;
        if pos + MIN_MATCH <= n {
            let h = hash3(data, pos);
            let mut cand = head[h];
            let limit = pos.saturating_sub(WINDOW - 1);
            let maxl = (n - pos).min(MAX_MATCH);
            let mut depth = 0;
            while cand != u32::MAX && depth < MAX_CHAIN {
                let c = cand as usize;
                if c < limit {
                    break;
                }
                let mut l = 0usize;
                while l < maxl && data[c + l] == data[pos + l] {
                    l += 1;
                }
                if l > best_len {
                    best_len = l;
                    best_dist = pos - c;
                    if l >= maxl {
                        break;
                    }
                }
                cand = prev[c & (WINDOW - 1)];
                depth += 1;
            }
        }

        if best_len >= MIN_MATCH {
            let (lsym, lextra, lval) = len_symbol(best_len);
            let (code, len) = lit_code(lsym);
            w.write_code(code, len);
            if lextra > 0 {
                w.write(lval as u32, lextra as u32);
            }
            let (dsym, dextra, dval) = dist_symbol(best_dist);
            w.write_code(dsym, 5);
            if dextra > 0 {
                w.write(dval as u32, dextra as u32);
            }
            for p in pos..pos + best_len {
                insert(&mut head, &mut prev, p);
            }
            pos += best_len;
        } else {
            let (code, len) = lit_code(data[pos] as u16);
            w.write_code(code, len);
            insert(&mut head, &mut prev, pos);
            pos += 1;
        }
    }

    let (code, len) = lit_code(256);
    w.write_code(code, len);
    w.finish()
}

#[cfg(test)]
mod tests {
    use super::super::inflate::inflate;
    use super::*;

    fn roundtrip(data: &[u8]) {
        let z = deflate(data);
        let back = inflate(&z, data.len() + 1024).expect("inflate 실패");
        assert_eq!(back, data, "len={}", data.len());
    }

    #[test]
    fn roundtrip_various() {
        roundtrip(b"");
        roundtrip(b"a");
        roundtrip(b"hello hello hello hello");
        roundtrip(&vec![b'x'; 100_000]);
        let text = "MDIR III 도스 파일 관리자 한글 테스트\n".repeat(400);
        roundtrip(text.as_bytes());
        let mut seed = 12345u32;
        let mut rand = Vec::new();
        for _ in 0..70000 {
            seed = seed.wrapping_mul(1103515245).wrapping_add(12345);
            rand.push((seed >> 16) as u8);
        }
        roundtrip(&rand);
    }

    #[test]
    fn compresses_repetitive_data() {
        let data = vec![b'A'; 50_000];
        let z = deflate(&data);
        assert!(z.len() < 1_000, "z={}", z.len());
    }
}
