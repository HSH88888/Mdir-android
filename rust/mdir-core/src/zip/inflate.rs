//! RFC 1951 DEFLATE 해제기 (stored / 고정 허프만 / 동적 허프만 전부 지원).
//!
//! zlib 의 `puff.c` 방식(정규 허프만 부호 복호)을 Rust 로 옮겨 구현했다.

pub struct BitReader<'a> {
    d: &'a [u8],
    pos: usize,
    buf: u32,
    cnt: u32,
}

impl<'a> BitReader<'a> {
    pub fn new(d: &'a [u8]) -> BitReader<'a> {
        BitReader {
            d,
            pos: 0,
            buf: 0,
            cnt: 0,
        }
    }

    fn need(&mut self, n: u32) -> Result<(), String> {
        while self.cnt < n {
            if self.pos >= self.d.len() {
                return Err("압축 데이터가 중간에 끝났습니다".to_string());
            }
            self.buf |= (self.d[self.pos] as u32) << self.cnt;
            self.pos += 1;
            self.cnt += 8;
        }
        Ok(())
    }

    pub fn bits(&mut self, n: u32) -> Result<u32, String> {
        if n == 0 {
            return Ok(0);
        }
        self.need(n)?;
        let mask: u32 = if n >= 32 { 0xFFFF_FFFF } else { (1u32 << n) - 1 };
        let v = self.buf & mask;
        self.buf >>= n;
        self.cnt -= n;
        Ok(v)
    }

    /// 바이트 경계로 맞춘다 (stored 블록 앞).
    fn align_byte(&mut self) {
        let drop = self.cnt % 8;
        self.buf >>= drop;
        self.cnt -= drop;
    }

    /// 아직 안 쓴 바이트 위치(스트림 기준 절대 위치).
    fn byte_pos(&self) -> usize {
        self.pos - (self.cnt / 8) as usize
    }

    /// 지정한 바이트 위치부터 다시 읽는다(저장 블록 뒤).
    fn restart_at(&mut self, abs: usize) {
        self.pos = abs;
        self.buf = 0;
        self.cnt = 0;
    }
}

struct Huffman {
    counts: [u16; 16],
    symbols: Vec<u16>,
}

impl Huffman {
    fn new(lengths: &[u8]) -> Result<Huffman, String> {
        let mut counts = [0u16; 16];
        for &l in lengths {
            counts[l as usize] += 1;
        }
        if counts[0] as usize == lengths.len() {
            // 빈 부호표 (거리 부호가 쓰이지 않는 블록)
            return Ok(Huffman {
                counts,
                symbols: Vec::new(),
            });
        }
        // 과다/과소 부호 검사
        let mut left: i32 = 1;
        for len in 1..16 {
            left <<= 1;
            left -= counts[len] as i32;
            if left < 0 {
                return Err("허프만 부호표가 잘못되었습니다".to_string());
            }
        }

        let mut offs = [0usize; 16];
        for len in 1..15 {
            offs[len + 1] = offs[len] + counts[len] as usize;
        }
        let mut symbols = vec![0u16; lengths.len()];
        for (sym, &l) in lengths.iter().enumerate() {
            if l != 0 {
                symbols[offs[l as usize]] = sym as u16;
                offs[l as usize] += 1;
            }
        }
        Ok(Huffman { counts, symbols })
    }

    fn decode(&self, br: &mut BitReader<'_>) -> Result<u16, String> {
        let mut code: i32 = 0;
        let mut first: i32 = 0;
        let mut index: i32 = 0;
        for len in 1..16 {
            code |= br.bits(1)? as i32;
            let count = self.counts[len] as i32;
            if code - first < count {
                let i = index + (code - first);
                return match self.symbols.get(i as usize) {
                    Some(s) => Ok(*s),
                    None => Err("허프만 부호 위치가 범위를 벗어났습니다".to_string()),
                };
            }
            index += count;
            first = (first + count) << 1;
            code <<= 1;
        }
        Err("허프만 부호를 읽지 못했습니다".to_string())
    }
}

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
const DIST_EXTRA: [u8; 30] = [
    0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13,
    13,
];

fn fixed_tables() -> (Huffman, Huffman) {
    let mut lit = [0u8; 288];
    for (i, v) in lit.iter_mut().enumerate() {
        *v = if i < 144 {
            8
        } else if i < 256 {
            9
        } else if i < 280 {
            7
        } else {
            8
        };
    }
    let dist = [5u8; 30];
    (
        Huffman::new(&lit).expect("고정 리터럴 표"),
        Huffman::new(&dist).expect("고정 거리 표"),
    )
}

/// DEFLATE 스트림을 풀어 쓴다. `max_out` 을 넘으면 오류(압축 폭탄 방지).
pub fn inflate(data: &[u8], max_out: usize) -> Result<Vec<u8>, String> {
    let mut br = BitReader::new(data);
    let mut out: Vec<u8> = Vec::new();
    loop {
        let last = br.bits(1)? == 1;
        let btype = br.bits(2)?;
        match btype {
            0 => {
                br.align_byte();
                let p = br.byte_pos();
                if p + 4 > data.len() {
                    return Err("stored 블록 머리가 없습니다".to_string());
                }
                let len = u16::from_le_bytes([data[p], data[p + 1]]) as usize;
                let nlen = u16::from_le_bytes([data[p + 2], data[p + 3]]) as usize;
                if len != (!nlen & 0xFFFF) {
                    return Err("stored 블록 길이 검사 실패".to_string());
                }
                let start = p + 4;
                if start + len > data.len() {
                    return Err("stored 블록 데이터가 모자랍니다".to_string());
                }
                if out.len() + len > max_out {
                    return Err("풀린 크기가 허용치를 넘습니다".to_string());
                }
                out.extend_from_slice(&data[start..start + len]);
                // 비트 리더를 다음 바이트로 옮긴다.
                br.restart_at(start + len);
            }
            1 | 2 => {
                let (lit, dist);
                if btype == 1 {
                    let t = fixed_tables();
                    lit = t.0;
                    dist = t.1;
                } else {
                    let hlit = br.bits(5)? as usize + 257;
                    let hdist = br.bits(5)? as usize + 1;
                    let hclen = br.bits(4)? as usize + 4;
                    if hlit > 286 || hdist > 30 {
                        return Err("동적 허프만 머리가 잘못되었습니다".to_string());
                    }
                    const ORDER: [usize; 19] = [
                        16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15,
                    ];
                    let mut cl = [0u8; 19];
                    for i in 0..hclen {
                        cl[ORDER[i]] = br.bits(3)? as u8;
                    }
                    let clh = Huffman::new(&cl)?;
                    let mut lens = vec![0u8; hlit + hdist];
                    let mut i = 0usize;
                    while i < lens.len() {
                        let sym = clh.decode(&mut br)?;
                        match sym {
                            0..=15 => {
                                lens[i] = sym as u8;
                                i += 1;
                            }
                            16 => {
                                if i == 0 {
                                    return Err("반복 부호가 앞에 나왔습니다".to_string());
                                }
                                let prev = lens[i - 1];
                                let rep = 3 + br.bits(2)? as usize;
                                for _ in 0..rep {
                                    if i >= lens.len() {
                                        return Err("부호 길이 반복 초과".to_string());
                                    }
                                    lens[i] = prev;
                                    i += 1;
                                }
                            }
                            17 => {
                                let rep = 3 + br.bits(3)? as usize;
                                i += rep;
                                if i > lens.len() {
                                    return Err("부호 길이 반복 초과".to_string());
                                }
                            }
                            18 => {
                                let rep = 11 + br.bits(7)? as usize;
                                i += rep;
                                if i > lens.len() {
                                    return Err("부호 길이 반복 초과".to_string());
                                }
                            }
                            _ => return Err("부호 길이 부호가 잘못되었습니다".to_string()),
                        }
                    }
                    lit = Huffman::new(&lens[..hlit])?;
                    dist = Huffman::new(&lens[hlit..])?;
                }

                loop {
                    let sym = lit.decode(&mut br)?;
                    if sym < 256 {
                        if out.len() + 1 > max_out {
                            return Err("풀린 크기가 허용치를 넘습니다".to_string());
                        }
                        out.push(sym as u8);
                    } else if sym == 256 {
                        break;
                    } else {
                        let idx = sym as usize - 257;
                        if idx >= 29 {
                            return Err("길이 부호가 범위를 벗어났습니다".to_string());
                        }
                        let len = LEN_BASE[idx] as usize + br.bits(LEN_EXTRA[idx] as u32)? as usize;
                        let dsym = dist.decode(&mut br)? as usize;
                        if dsym >= 30 {
                            return Err("거리 부호가 범위를 벗어났습니다".to_string());
                        }
                        let d = DIST_BASE[dsym] as usize + br.bits(DIST_EXTRA[dsym] as u32)? as usize;
                        if d > out.len() {
                            return Err("거리 값이 출력보다 큽니다".to_string());
                        }
                        if out.len() + len > max_out {
                            return Err("풀린 크기가 허용치를 넘습니다".to_string());
                        }
                        let start = out.len() - d;
                        for k in 0..len {
                            let b = out[start + k];
                            out.push(b);
                        }
                    }
                }
            }
            _ => return Err("지원하지 않는 DEFLATE 블록 형식입니다".to_string()),
        }
        if last {
            break;
        }
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    /// zlib 1.3 -9 로 만든 실제 동적 허프만 스트림(68바이트)의 회귀 시험.
    /// (직접 만든 스트림만 시험하면 실제 도구가 쓰는 형식을 놓친다.)
    #[test]
    fn dynamic_huffman_from_zlib() {
        const RAW: [u8; 68] = [
            0x7b, 0xdd, 0xdf, 0xf2, 0xa6, 0x6b, 0x89, 0x82, 0xaf, 0x8b, 0x67, 0x90, 0x82, 0xa7,
            0xa7, 0xa7, 0x82, 0xd1, 0xdb, 0x9e, 0x15, 0xaf, 0x5b, 0x26, 0x28, 0xbc, 0xed, 0xe9,
            0x79, 0x33, 0x77, 0x8f, 0xc2, 0xab, 0x2d, 0x0d, 0xaf, 0x97, 0xad, 0x79, 0x33, 0x6f,
            0x82, 0xc2, 0xeb, 0x51, 0x85, 0xa3, 0x0a, 0x47, 0x15, 0x8e, 0x2a, 0x1c, 0x55, 0x38,
            0xaa, 0x70, 0x54, 0xe1, 0xa8, 0xc2, 0x51, 0x85, 0xb4, 0x56, 0x08, 0x00,
        ];
        let want = "도스 MDIR III 2패널 파일 관리자 ".repeat(60);
        let got = inflate(&RAW, want.len() + 16).expect("동적 허프만 풀기");
        assert_eq!(got, want.as_bytes());
    }

    /// 저장 블록 여러 개가 이어지는 스트림(위치 계산 회귀 시험).
    #[test]
    fn multiple_stored_blocks() {
        let mut v = vec![0x00, 0x03, 0x00, 0xFC, 0xFF];
        v.extend_from_slice(b"abc");
        v.extend_from_slice(&[0x01, 0x02, 0x00, 0xFD, 0xFF]);
        v.extend_from_slice(b"de");
        assert_eq!(inflate(&v, 100).unwrap(), b"abcde");
    }

    #[test]
    fn stored_block() {
        // BFINAL=1, BTYPE=00, LEN=5, NLEN=0xFFFA, "hello"
        let mut v = vec![0x01, 0x05, 0x00, 0xFA, 0xFF];
        v.extend_from_slice(b"hello");
        assert_eq!(inflate(&v, 100).unwrap(), b"hello");
    }
}
