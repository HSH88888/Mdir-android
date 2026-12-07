//! 시험용: `cargo run --example unzipit -- <zip> <풀폴더>`

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    if args.len() < 2 {
        eprintln!("사용법: unzipit <zip> <풀폴더>");
        std::process::exit(2);
    }
    match mdir_core::zip::extract(&args[0], &args[1]) {
        Ok(rep) => println!("{}", rep.to_json("압축 풀기")),
        Err(e) => {
            eprintln!("실패: {}", e.message());
            std::process::exit(1);
        }
    }
}
