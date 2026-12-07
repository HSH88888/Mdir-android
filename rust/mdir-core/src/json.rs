//! 아주 작은 JSON 출력 도우미. (파싱은 하지 않는다 — JNI 는 문자열만 주고받는다)

pub fn esc(s: &str) -> String {
    let mut o = String::with_capacity(s.len() + 8);
    for ch in s.chars() {
        match ch {
            '"' => o.push_str("\\\""),
            '\\' => o.push_str("\\\\"),
            '\n' => o.push_str("\\n"),
            '\r' => o.push_str("\\r"),
            '\t' => o.push_str("\\t"),
            c if (c as u32) < 0x20 => o.push_str(&format!("\\u{:04x}", c as u32)),
            c => o.push(c),
        }
    }
    o
}

pub fn q(s: &str) -> String {
    let mut o = String::with_capacity(s.len() + 2);
    o.push('"');
    o.push_str(&esc(s));
    o.push('"');
    o
}

pub fn opt_q(s: Option<&str>) -> String {
    match s {
        Some(v) => q(v),
        None => "null".to_string(),
    }
}

pub fn arr(items: &[String]) -> String {
    let mut o = String::from("[");
    for (i, it) in items.iter().enumerate() {
        if i > 0 {
            o.push(',');
        }
        o.push_str(it);
    }
    o.push(']');
    o
}

/// 성공 응답의 기본형: {"ok":true, ...필드}
pub fn ok_object(fields: &[(&str, String)]) -> String {
    object(true, None, fields)
}

/// 실패 응답: {"ok":false,"err":"..."}
pub fn err_object(msg: &str) -> String {
    object(false, Some(msg), &[])
}

fn object(ok: bool, err: Option<&str>, fields: &[(&str, String)]) -> String {
    let mut o = String::from("{");
    o.push_str("\"ok\":");
    o.push_str(if ok { "true" } else { "false" });
    for (k, v) in fields {
        o.push(',');
        o.push_str(&q(k));
        o.push(':');
        o.push_str(v);
    }
    if let Some(e) = err {
        o.push_str(",\"err\":");
        o.push_str(&q(e));
    }
    o.push('}');
    o
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn escapes() {
        assert_eq!(q("a\"b\\c"), "\"a\\\"b\\\\c\"");
        assert_eq!(q("줄\n바꿈"), "\"줄\\n바꿈\"");
        assert_eq!(q("한글.txt"), "\"한글.txt\"");
        assert_eq!(opt_q(None), "null");
        assert_eq!(arr(&[q("a"), q("b")]), "[\"a\",\"b\"]");
    }
}
