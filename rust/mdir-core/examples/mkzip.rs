//! 시험용: `cargo run --example mkzip -- <기준폴더> <만들zip> <대상...>`
//! 실제 `unzip`/Python zipfile 과 호환되는지 확인할 때 쓴다.

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    if args.len() < 3 {
        eprintln!("사용법: mkzip <기준폴더> <만들zip> <대상...>");
        std::process::exit(2);
    }
    let base = &args[0];
    let out = &args[1];
    let srcs: Vec<String> = args[2..].to_vec();
    match mdir_core::zip::create(&srcs, base, out, 540) {
        Ok(rep) => {
            println!("{}", rep.to_json("압축"));
        }
        Err(e) => {
            eprintln!("실패: {}", e.message());
            std::process::exit(1);
        }
    }
}
