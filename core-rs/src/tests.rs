use super::*;
use std::io::{Read, Write};
use std::net::TcpListener;
use std::thread;

const TOK: &str = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

/// Máy chủ giả: trả lần lượt các (status, body); trả về các request đã nhận.
fn mock(replies: Vec<(u16, &'static str)>) -> (String, thread::JoinHandle<Vec<String>>) {
    let l = TcpListener::bind("127.0.0.1:0").unwrap();
    let url = format!("http://127.0.0.1:{}", l.local_addr().unwrap().port());
    let h = thread::spawn(move || {
        let mut seen = vec![];
        for (st, body) in replies {
            let (mut c, _) = l.accept().unwrap();
            let mut buf = Vec::new();
            let mut chunk = [0u8; 4096];
            loop {
                let n = c.read(&mut chunk).unwrap();
                buf.extend_from_slice(&chunk[..n]);
                let t = String::from_utf8_lossy(&buf).to_string();
                if let Some(i) = t.find("\r\n\r\n") {
                    let cl = t[..i].to_lowercase().split("content-length:").nth(1)
                        .and_then(|x| x.split("\r\n").next()).and_then(|x| x.trim().parse::<usize>().ok()).unwrap_or(0);
                    if buf.len() >= i + 4 + cl { break; }
                }
                if n == 0 { break; }
            }
            seen.push(String::from_utf8_lossy(&buf).to_string());
            let r = format!("HTTP/1.1 {st} X\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}", body.len());
            c.write_all(r.as_bytes()).unwrap();
        }
        seen
    });
    (url, h)
}

#[test]
fn login_ok_returns_token_and_user() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"message":"ok","user_info":{"username":"an","plan":"free"},"session_token":"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"}"#)]);
    let v = Client::new(&url).unwrap().login(" an ", "mat khau").unwrap();
    assert_eq!(v["token"], TOK);
    assert_eq!(v["user"]["username"], "an");
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/user.php"));
    assert!(req.contains(r#""action":"login""#) && req.contains(r#""username":"an""#));
}

#[test]
fn login_wrong_password_shows_server_message() {
    let (url, _h) = mock(vec![(200, r#"{"success":false,"message":"Sai mật khẩu"}"#)]);
    let e = Client::new(&url).unwrap().login("an", "x").unwrap_err();
    assert_eq!((e.code.as_str(), e.message.as_str()), ("login_failed", "Sai mật khẩu"));
}

#[test]
fn login_rejects_bad_token_from_server() {
    let (url, _h) = mock(vec![(200, r#"{"success":true,"session_token":"abc"}"#)]);
    assert_eq!(Client::new(&url).unwrap().login("an", "x").unwrap_err().code, "no_session");
}

#[test]
fn falls_back_to_uppercase_path() {
    let (url, h) = mock(vec![(404, "{}"), (200, r#"{"success":true,"session_token":"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"}"#)]);
    Client::new(&url).unwrap().login("an", "x").unwrap();
    assert!(h.join().unwrap()[1].starts_with("POST /API/user.php"));
}

#[test]
fn chat_ok_sends_token_in_body() {
    let (url, h) = mock(vec![(200, r#"{"choices":[{"message":{"content":"Xin chào"}}],"usage":{"total_tokens":7,"coins_charged":0.5}}"#)]);
    let v = Client::new(&url).unwrap().chat("an", TOK, "Gynix-free", r#"[{"role":"user","content":"hi"}]"#).unwrap();
    assert_eq!(v["text"], "Xin chào");
    assert_eq!(v["usage"]["coins_charged"], 0.5);
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/v1/app.php"));
    assert!(req.contains(r#""action":"chat""#) && req.contains(TOK) && req.contains(r#""username":"an""#));
}

#[test]
fn expired_session_is_reported() {
    let (url, _h) = mock(vec![(401, r#"{"error":{"code":"invalid_session","message":"Hết phiên"}}"#)]);
    let e = Client::new(&url).unwrap().models("an", TOK).unwrap_err();
    assert_eq!((e.code.as_str(), e.status), ("invalid_session", 401));
}

#[test]
fn missing_app_php_gives_clear_404() {
    let (url, _h) = mock(vec![(404, "{}"), (404, "{}")]);
    assert_eq!(Client::new(&url).unwrap().models("an", TOK).unwrap_err().status, 404);
}

#[test]
fn models_listed() {
    let (url, _h) = mock(vec![(200, r#"{"data":[{"id":"Gynix-free","tier":"free","available":true}]}"#)]);
    assert_eq!(Client::new(&url).unwrap().models("an", TOK).unwrap()["models"][0]["id"], "Gynix-free");
}

#[test]
fn network_failure_is_not_a_panic() {
    assert_eq!(Client::new("http://127.0.0.1:1").unwrap().models("an", TOK).unwrap_err().code, "network");
}

#[test]
fn validation() {
    assert!(Client::new("http://example.com").is_err(), "HTTP ra Internet phải bị chặn");
    assert!(Client::new("https://user@evil.com").is_err());
    assert!(normalize_base("http://10.0.2.2:8080/").is_ok());
    let c = Client::new("https://gromapp.x10.mx").unwrap();
    assert_eq!(c.models("an", "token-sai").unwrap_err().code, "invalid_session");
    assert_eq!(c.login("", "x").unwrap_err().code, "missing_credentials");
    assert!(clean_messages("[]").is_err());
    assert!(clean_messages(r#"[{"role":"system","content":"x"}]"#).is_err());
    assert!(clean_messages(r#"[{"role":"tool","content":"x"},{"role":"user","content":" a "}]"#).unwrap().len() == 1);
    assert!(clean_messages("không phải json").is_err());
}

#[test]
fn sessions_listed_via_dongbo() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"sessions":[{"id":"abc1","title":"Chào","message_count":2,"starred":false}]}"#)]);
    let v = Client::new(&url).unwrap().sessions("an", TOK).unwrap();
    assert_eq!(v["sessions"][0]["id"], "abc1");
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /dongbo.php") && req.contains(r#""action":"get_all_sessions""#));
}

#[test]
fn session_data_returns_history() {
    let (url, _h) = mock(vec![(200, r#"{"success":true,"data":{"history":[{"role":"user","content":"hi"}]}}"#)]);
    let v = Client::new(&url).unwrap().session_data("an", TOK, "abc1").unwrap();
    assert_eq!(v["history"][0]["content"], "hi");
}

#[test]
fn save_session_sends_web_compatible_payload() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"message":"Đã lưu session"}"#)]);
    Client::new(&url).unwrap().save_session("an", TOK, "abc1", "Tiêu đề", true, r#"[{"role":"user","content":"hi","timestamp":"t","metadata":{}}]"#).unwrap();
    let req = &h.join().unwrap()[0];
    assert!(req.contains(r#""action":"save_session""#) && req.contains(r#""id":"abc1""#));
    assert!(req.contains(r#""starred":true"#) && req.contains(r#""message_count":1"#) && req.contains(r#""history":["#));
}

#[test]
fn dongbo_401_means_session_expired() {
    let (url, _h) = mock(vec![(401, r#"{"success":false,"message":"Xác thực thất bại"}"#)]);
    let e = Client::new(&url).unwrap().sessions("an", TOK).unwrap_err();
    assert_eq!((e.code.as_str(), e.status, e.message.as_str()), ("invalid_session", 401, "Xác thực thất bại"));
}

#[test]
fn deleted_session_conflict_is_reported() {
    let (url, _h) = mock(vec![(409, r#"{"success":false,"message":"Session đã bị xóa, không thể ghi đè"}"#)]);
    let e = Client::new(&url).unwrap().save_session("an", TOK, "abc1", "t", false, r#"[{"role":"user","content":"a"}]"#).unwrap_err();
    assert_eq!(e.status, 409);
}

#[test]
fn session_input_validation() {
    let c = Client::new("https://gromapp.x10.mx").unwrap();
    assert_eq!(c.session_data("an", TOK, "../x").unwrap_err().code, "invalid_session_id");
    assert_eq!(c.delete_session("an", TOK, "").unwrap_err().code, "invalid_session_id");
    assert_eq!(c.save_session("an", TOK, "ok1", "t", false, "[]").unwrap_err().code, "invalid_history");
    assert_eq!(c.save_session("an", TOK, "ok1", "t", false, "không json").unwrap_err().code, "invalid_history");
}

#[test]
fn iso_timestamp_shape() {
    let t = super::hist_timestamp();
    assert_eq!(t.len(), 20);
    assert!(t.starts_with("20") && t.ends_with('Z') && &t[10..11] == "T", "{t}");
}
