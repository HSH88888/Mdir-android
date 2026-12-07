//! 시험용: `cargo run --example inflateit -- <raw deflate 파일> <원본 파일>`
fn main() {
    let a: Vec<String> = std::env::args().skip(1).collect();
    if a.len() < 2 { eprintln!("사용법: inflateit <raw> <원본>"); std::process::exit(2); }
    let raw = std::fs::read(&a[0]).expect("raw 읽기");
    let orig = std::fs::read(&a[1]).expect("원본 읽기");
    match mdir_core::zip::inflate::inflate(&raw, orig.len() + 16) {
        Ok(d) => {
            let same = d == orig;
            println!("{} len={} 같음={}", a[0], d.len(), same);
            if !same { std::process::exit(1); }
        }
        Err(e) => { eprintln!("{} 실패: {}", a[0], e); std::process::exit(1); }
    }
}
