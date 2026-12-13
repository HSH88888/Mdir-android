//! Java(`com.hsh.mdir.MdirCore`) ↔ Rust(`mdir-core`) 다리.
//!
//! 모든 함수는 JSON 문자열 하나를 돌려준다:
//!   성공 {"ok":true, ...}
//!   실패 {"ok":false,"err":"사람이 읽을 수 있는 한국어 메시지"}
//!
//! panic=abort 로 빌드하므로 여기서는 절대 panic 이 나면 안 된다.
//! 모든 실패는 Result 로 받아 문자열로 바꾼다.

use jni::objects::{JBooleanArray, JClass, JObjectArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring};
use jni::JNIEnv;

use std::sync::atomic::{AtomicU64, Ordering};

use mdir_core::brain;
use mdir_core::dirstats;
use mdir_core::gallery;
use mdir_core::json;
use mdir_core::list::{list_dir, ListOptions};
use mdir_core::media::{media_files, media_folders, MediaKind};
use mdir_core::ops;
use mdir_core::photo;
use mdir_core::recent;
use mdir_core::search;
use mdir_core::text;
use mdir_core::zip;
use mdir_core::{normalize_path, SortKey};

fn jstr(env: &mut JNIEnv, s: &JString) -> String {
    match env.get_string(s) {
        Ok(v) => v.to_string_lossy().into_owned(),
        Err(_) => String::new(),
    }
}

fn jstrs(env: &mut JNIEnv, a: &JObjectArray) -> Vec<String> {
    let n = env.get_array_length(a).unwrap_or(0);
    let mut out = Vec::with_capacity(n.max(0) as usize);
    for i in 0..n {
        if let Ok(o) = env.get_object_array_element(a, i) {
            let js = JString::from(o);
            out.push(jstr(env, &js));
        }
    }
    out
}

fn jbools(env: &mut JNIEnv, a: &JBooleanArray) -> Vec<bool> {
    let n = env.get_array_length(a).unwrap_or(0).max(0) as usize;
    let mut buf = vec![0u8; n];
    if n > 0 {
        let _ = env.get_boolean_array_region(a, 0, &mut buf);
    }
    buf.into_iter().map(|v| v != 0).collect()
}

/// 지금 돌고 있는 폴더 개수·용량 계산의 세대 번호 (v1.0.25).
///
/// Java 는 계산을 시작할 때마다 새 번호를 매겨 넘기고(`dirStats(path, gen)`), 커서가 다른
/// 항목으로 넘어가면 `dirStatsCancel(gen)` 으로 멈춘다. 걷는 쪽은 항목마다 이 값이
/// 자기 gen 과 같은지만 보고, 달라졌으면 다음 항목에서 끝낸다. 0 은 "재는 중 없음".
static ACTIVE_GEN: AtomicU64 = AtomicU64::new(0);

fn reply(env: &mut JNIEnv, body: String) -> jstring {
    match env.new_string(body) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn fail(env: &mut JNIEnv, msg: &str) -> jstring {
    reply(env, json::err_object(msg))
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_version(
    mut env: JNIEnv,
    _c: JClass,
) -> jstring {
    reply(&mut env, mdir_core::VERSION.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_list(
    mut env: JNIEnv,
    _c: JClass,
    path: JString,
    sort: jint,
    desc: jboolean,
    hidden: jboolean,
) -> jstring {
    let p = jstr(&mut env, &path);
    let opt = ListOptions {
        sort: SortKey::from_i32(sort),
        desc: desc != 0,
        show_hidden: hidden != 0,
    };
    match list_dir(&p, &opt) {
        Ok(l) => reply(&mut env, l.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_gallery(
    mut env: JNIEnv,
    _c: JClass,
    paths: JObjectArray,
    is_dir: JBooleanArray,
    current: JString,
) -> jstring {
    let list = jstrs(&mut env, &paths);
    let dirs = jbools(&mut env, &is_dir);
    let cur = jstr(&mut env, &current);
    let imgs = gallery::images(&list, &dirs);
    let idx = gallery::index_of(&imgs, &cur);
    reply(&mut env, gallery::to_json(&imgs, idx, &cur))
}

/// 사진 [자동맞춤] (v1.0.10) — 사진 (pw,ph) 를 뷰어 영역 (vw,vh) 에 여백 없이 가장 크게
/// 채우는 회전 각도(0 또는 90)를 고른다. 크기가 0 이면 `{"ok":false,...}`.
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_photoRotation(
    mut env: JNIEnv,
    _c: JClass,
    pw: jint,
    ph: jint,
    vw: jint,
    vh: jint,
) -> jstring {
    let body = photo::rotation_json(
        pw.max(0) as u32,
        ph.max(0) as u32,
        vw.max(0) as u32,
        vh.max(0) as u32,
    );
    reply(&mut env, body)
}

/// [파일 정보] 사진 맞춤 (v1.0.24) — 사진 (pw,ph) 를 창 (vw,vh) 에 **자르지 않고**
/// 가장 넓게 보이는 각도(0 또는 90)와 그때의 화면 크기(dw,dh)를 고른다.
/// `{"ok":true,"deg":90,"dw":225,"dh":400,"k":…,"k0":…,"k90":…,"area0":…,"area90":…}`
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_photoInfoFit(
    mut env: JNIEnv,
    _c: JClass,
    pw: jint,
    ph: jint,
    vw: jint,
    vh: jint,
) -> jstring {
    let body = photo::contain_json(
        pw.max(0) as u32,
        ph.max(0) as u32,
        vw.max(0) as u32,
        vh.max(0) as u32,
    );
    reply(&mut env, body)
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_copy(
    mut env: JNIEnv,
    _c: JClass,
    srcs: JObjectArray,
    dst: JString,
    overwrite: jboolean,
) -> jstring {
    let list = jstrs(&mut env, &srcs);
    let d = jstr(&mut env, &dst);
    if list.is_empty() {
        return fail(&mut env, "복사할 항목이 없습니다");
    }
    let rep = ops::copy_many(&list, &d, overwrite != 0);
    reply(&mut env, rep.to_json("복사"))
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_moveItems(
    mut env: JNIEnv,
    _c: JClass,
    srcs: JObjectArray,
    dst: JString,
    overwrite: jboolean,
) -> jstring {
    let list = jstrs(&mut env, &srcs);
    let d = jstr(&mut env, &dst);
    if list.is_empty() {
        return fail(&mut env, "이동할 항목이 없습니다");
    }
    let rep = ops::move_many(&list, &d, overwrite != 0);
    reply(&mut env, rep.to_json("이동"))
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_deleteItems(
    mut env: JNIEnv,
    _c: JClass,
    paths: JObjectArray,
) -> jstring {
    let list = jstrs(&mut env, &paths);
    if list.is_empty() {
        return fail(&mut env, "삭제할 항목이 없습니다");
    }
    let rep = ops::delete_many(&list);
    reply(&mut env, rep.to_json("삭제"))
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_renameItem(
    mut env: JNIEnv,
    _c: JClass,
    path: JString,
    new_name: JString,
) -> jstring {
    let p = jstr(&mut env, &path);
    let n = jstr(&mut env, &new_name);
    match ops::rename_entry(&p, &n) {
        Ok(np) => reply(
            &mut env,
            json::ok_object(&[("path", json::q(&np)), ("msg", json::q("이름을 바꿨습니다"))]),
        ),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_makeDir(
    mut env: JNIEnv,
    _c: JClass,
    parent: JString,
    name: JString,
) -> jstring {
    let p = jstr(&mut env, &parent);
    let n = jstr(&mut env, &name);
    match ops::make_dir(&p, &n) {
        Ok(np) => reply(
            &mut env,
            json::ok_object(&[("path", json::q(&np)), ("msg", json::q("새 폴더를 만들었습니다"))]),
        ),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_readText(
    mut env: JNIEnv,
    _c: JClass,
    path: JString,
    max_bytes: jint,
) -> jstring {
    let p = jstr(&mut env, &path);
    let cap = if max_bytes <= 0 { 262_144 } else { max_bytes as usize };
    let pathbuf = std::path::PathBuf::from(normalize_path(&p));
    match text::read_text(&pathbuf, cap) {
        Ok(t) => reply(&mut env, t.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_searchFiles(
    mut env: JNIEnv,
    _c: JClass,
    root: JString,
    pattern: JString,
    max: jint,
    hidden: jboolean,
) -> jstring {
    let r = jstr(&mut env, &root);
    let pat = jstr(&mut env, &pattern);
    let limit = if max <= 0 { 2000 } else { max as usize };
    match search::search(&r, &pat, limit, hidden != 0) {
        Ok(s) => reply(&mut env, s.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_recentFiles(
    mut env: JNIEnv,
    _c: JClass,
    root: JString,
    max: jint,
) -> jstring {
    let r = jstr(&mut env, &root);
    let cap = if max <= 0 { 60 } else { max as usize };
    match recent::recent_files(&r, cap, false) {
        Ok(rep) => reply(&mut env, rep.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

/// `[사진파일]`·`[음악파일]`·`[영상파일]` (v1.0.12) — 고른 종류 파일만 최신순.
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_mediaFiles(
    mut env: JNIEnv,
    _c: JClass,
    root: JString,
    kind: jint,
    max: jint,
    hidden: jboolean,
) -> jstring {
    let r = jstr(&mut env, &root);
    let k = match MediaKind::from_i32(kind) {
        Some(v) => v,
        None => return fail(&mut env, "알 수 없는 미디어 종류입니다"),
    };
    let cap = if max <= 0 { 500 } else { max as usize };
    match media_files(&r, k, cap, hidden != 0) {
        Ok(rep) => reply(&mut env, rep.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

/// `[사진폴더]`·`[음악폴더]`·`[영상폴더]` (v1.0.12) — 그 종류 파일이 든 폴더만, 최신 파일 순.
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_mediaFolders(
    mut env: JNIEnv,
    _c: JClass,
    root: JString,
    kind: jint,
    max: jint,
    hidden: jboolean,
) -> jstring {
    let r = jstr(&mut env, &root);
    let k = match MediaKind::from_i32(kind) {
        Some(v) => v,
        None => return fail(&mut env, "알 수 없는 미디어 종류입니다"),
    };
    let cap = if max <= 0 { 300 } else { max as usize };
    match media_folders(&r, k, cap, hidden != 0) {
        Ok(rep) => reply(&mut env, rep.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_zipCreate(
    mut env: JNIEnv,
    _c: JClass,
    srcs: JObjectArray,
    base: JString,
    out: JString,
    tz_min: jint,
) -> jstring {
    let list = jstrs(&mut env, &srcs);
    let b = jstr(&mut env, &base);
    let o = jstr(&mut env, &out);
    if list.is_empty() {
        return fail(&mut env, "압축할 항목이 없습니다");
    }
    match zip::create(&list, &b, &o, tz_min) {
        Ok(rep) => reply(&mut env, rep.to_json("압축")),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_zipExtract(
    mut env: JNIEnv,
    _c: JClass,
    zip_path: JString,
    dst: JString,
) -> jstring {
    let z = jstr(&mut env, &zip_path);
    let d = jstr(&mut env, &dst);
    match zip::extract(&z, &d) {
        Ok(rep) => reply(&mut env, rep.to_json("압축 풀기")),
        Err(e) => fail(&mut env, &e.message()),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_zipList(
    mut env: JNIEnv,
    _c: JClass,
    zip_path: JString,
) -> jstring {
    let z = jstr(&mut env, &zip_path);
    match zip::list(&z) {
        Ok(items) => {
            let arr: Vec<String> = items
                .iter()
                .map(|i| {
                    format!(
                        "{{\"n\":{},\"s\":{},\"c\":{},\"d\":{},\"t\":{}}}",
                        json::q(&i.name),
                        i.size,
                        i.compressed,
                        if i.is_dir { "true" } else { "false" },
                        i.mtime
                    )
                })
                .collect();
            reply(&mut env, json::ok_object(&[("items", json::arr(&arr))]))
        }
        Err(e) => fail(&mut env, &e.message()),
    }
}

/// v1.0.15 — 말 한 마디를 두뇌(`brain.rs`)가 읽어 무엇을 할지 JSON 으로 돌려준다.
/// `{"ok":true,"action":"smart_search","kind":"video","from":..,"to":..,"keyword":..,"label":..}`
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_interpretBrain(
    mut env: JNIEnv,
    _c: JClass,
    query: JString,
    now_secs: jlong,
) -> jstring {
    let q = jstr(&mut env, &query);
    let now = if now_secs <= 0 { 0 } else { now_secs as u64 };
    if now == 0 {
        return fail(&mut env, "시각을 읽지 못했습니다");
    }
    reply(&mut env, brain::interpret_json(&q, now))
}

/// v1.0.15 — `interpretBrain` 이 고른 조건으로 저장소를 직접 훑는다 (MediaStore 에 없는 파일).
/// 기간은 초 단위(`from` 포함·`to` 미포함), `sizeMin`·`sizeMax` 는 바이트(0 이면 제한 없음).
/// 폴더 개수·용량 (v1.0.25) — `path` 폴더 아래를 재귀적으로 훑어
/// `{"ok":true,"files":12,"dirs":3,"bytes":1234,"errors":0,"cancelled":false,"limited":false,"ms":35}`.
///
/// `gen` 은 부르는 쪽이 매기는 번호다. 이 번호가 `ACTIVE_GEN` 에 들어가고, 걷는 도중
/// Java 가 `dirStatsCancel(gen)` 을 부르면(또는 새 gen 으로 다시 부르면) 다음 항목에서 멈춰
/// `cancelled: true` 로 돌아온다.
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_dirStats(
    mut env: JNIEnv,
    _c: JClass,
    path: JString,
    gen: jlong,
) -> jstring {
    let p = jstr(&mut env, &path);
    if gen <= 0 {
        return fail(&mut env, "계산 번호가 잘못되었습니다");
    }
    let my_gen = gen as u64;
    ACTIVE_GEN.store(my_gen, Ordering::SeqCst);
    let stop = || ACTIVE_GEN.load(Ordering::Relaxed) != my_gen;
    match dirstats::stats(&p, &stop) {
        Ok(rep) => reply(&mut env, rep.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}

/// 돌고 있는 폴더 개수·용량 계산을 멈춘다 (v1.0.25) — 그 `gen` 이 아직 재는 중일 때만.
/// 이미 끝났거나 다른 번호가 돌고 있으면 아무것도 하지 않는다(다음 계산을 죽이지 않게).
#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_dirStatsCancel(
    _env: JNIEnv,
    _c: JClass,
    gen: jlong,
) {
    if gen <= 0 {
        return;
    }
    let _ = ACTIVE_GEN.compare_exchange(gen as u64, 0, Ordering::SeqCst, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mdir_MdirCore_brainSearch(
    mut env: JNIEnv,
    _c: JClass,
    root: JString,
    kind: jint,
    mtime_from: jlong,
    mtime_to: jlong,
    size_min: jlong,
    size_max: jlong,
    keyword: JString,
    max: jint,
    hidden: jboolean,
) -> jstring {
    let r = jstr(&mut env, &root);
    let kw = jstr(&mut env, &keyword);
    let cap = if max <= 0 { 500 } else { max as usize };
    let plan = brain::search_plan(kind, mtime_from, mtime_to, size_min, size_max, &kw);
    match brain::search(&r, &plan, cap, hidden != 0) {
        Ok(rep) => reply(&mut env, rep.to_json()),
        Err(e) => fail(&mut env, &e.message()),
    }
}
