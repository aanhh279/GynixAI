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

const SESSION: &str = r#"{"success":true,"message":"ok","user_info":{"username":"an","is_pro":false},"session_token":"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"}"#;

#[test]
fn login_ok_uses_usernew() {
    let (url, h) = mock(vec![(200, SESSION)]);
    let v = Client::new(&url).unwrap().login(" an ", "mat khau").unwrap();
    assert_eq!((v["token"].as_str().unwrap(), v["user"]["username"].as_str().unwrap()), (TOK, "an"));
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/usernew.php") && req.contains(r#""action":"login""#) && req.contains(r#""username":"an""#));
}

#[test]
fn login_wrong_password_shows_server_message() {
    let (url, _h) = mock(vec![(401, r#"{"success":false,"error":{"code":"invalid_credentials","message":"Sai tên đăng nhập hoặc mật khẩu."}}"#)]);
    let e = Client::new(&url).unwrap().login("an", "x").unwrap_err();
    assert_eq!((e.code.as_str(), e.status, e.message.as_str()), ("invalid_credentials", 401, "Sai tên đăng nhập hoặc mật khẩu."));
}

#[test]
fn login_rejects_bad_token_from_server() {
    let (url, _h) = mock(vec![(200, r#"{"success":true,"session_token":"abc"}"#)]);
    assert_eq!(Client::new(&url).unwrap().login("an", "x").unwrap_err().code, "no_session");
}

#[test]
fn falls_back_to_uppercase_path() {
    let (url, h) = mock(vec![(404, "{}"), (200, SESSION)]);
    Client::new(&url).unwrap().login("an", "x").unwrap();
    assert!(h.join().unwrap()[1].starts_with("POST /API/usernew.php"));
}

#[test]
fn register_sends_all_fields() {
    let (url, h) = mock(vec![(200, SESSION)]);
    let v = Client::new(&url).unwrap().register("an", "an@t.vn", "matkhau1", "matkhau1", true).unwrap();
    assert_eq!(v["token"], TOK);
    let req = &h.join().unwrap()[0];
    assert!(req.contains(r#""action":"register""#) && req.contains(r#""email":"an@t.vn""#) && req.contains(r#""agree_terms":true"#));
}

#[test]
fn register_validates_locally() {
    let c = Client::new("https://gromapp.x10.mx").unwrap();
    assert_eq!(c.register("an", "a@t.vn", "abcdef", "khac", true).unwrap_err().code, "password_mismatch");
    assert_eq!(c.register("an", "a@t.vn", "abcdef", "abcdef", false).unwrap_err().code, "terms_required");
    assert_eq!(c.register("", "a@t.vn", "abcdef", "abcdef", true).unwrap_err().code, "missing_fields");
}

#[test]
fn user_call_merges_params_but_cannot_override_credentials() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"data":[{"id":"m1"}]}"#)]);
    let v = Client::new(&url).unwrap().user_call("models", "an", TOK, r#"{"x":1,"token":"evil","username":"hacker","action":"drop"}"#).unwrap();
    assert_eq!(v["ok"], true);
    assert!(v.get("success").is_none());
    assert_eq!(v["data"][0]["id"], "m1");
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/userapi.php"));
    assert!(req.contains(r#""action":"models""#) && req.contains(r#""username":"an""#) && req.contains(r#""x":1"#));
    assert!(!req.contains("evil") && !req.contains("hacker") && !req.contains("drop"));
}

#[test]
fn admin_call_uses_adminapi() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"message":"Đã khóa"}"#)]);
    let v = Client::new(&url).unwrap().admin_call("ban_user", "adm", TOK, r#"{"params":{"target_user":"bob"}}"#).unwrap();
    assert_eq!(v["message"], "Đã khóa");
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/adminapi.php") && req.contains(r#""target_user":"bob""#));
}

#[test]
fn bad_params_and_credentials_rejected() {
    let c = Client::new("https://gromapp.x10.mx").unwrap();
    assert_eq!(c.user_call("me", "an", "token-sai", "{}").unwrap_err().code, "invalid_session");
    assert_eq!(c.user_call("me", "an", TOK, "[1,2]").unwrap_err().code, "invalid_params");
    assert_eq!(c.user_call("me", "an", TOK, "không json").unwrap_err().code, "invalid_params");
}

#[test]
fn expired_session_and_ban_are_reported() {
    let (url, _h) = mock(vec![(401, "{}")]);
    assert_eq!(Client::new(&url).unwrap().user_call("me", "an", TOK, "{}").unwrap_err().code, "invalid_session");
    let (url, _h) = mock(vec![(403, r#"{"success":false,"error":{"code":"account_banned","message":"Tài khoản đang bị khóa. Lý do: spam"}}"#)]);
    let e = Client::new(&url).unwrap().user_call("me", "an", TOK, "{}").unwrap_err();
    assert_eq!((e.code.as_str(), e.status), ("account_banned", 403));
}

#[test]
fn missing_php_gives_clear_404() {
    let (url, _h) = mock(vec![(404, "{}"), (404, "{}")]);
    let e = Client::new(&url).unwrap().user_call("me", "an", TOK, "{}").unwrap_err();
    assert_eq!(e.status, 404);
    assert!(e.message.contains("PHP"));
}

#[test]
fn stream_delivers_deltas_then_done() {
    let body = "data: {\"delta\":\"Xin \"}\n\ndata: {\"delta\":\"chào\"}\n\ndata: {\"done\":true,\"usage\":{\"total_tokens\":9,\"coins_charged\":0.25}}\n\n";
    let (url, h) = mock(vec![(200, Box::leak(body.to_string().into_boxed_str()))]);
    let mut got = vec![];
    let v = Client::new(&url).unwrap().chat_stream("an", TOK, "m1", r#"[{"role":"user","content":"hi"}]"#, |d| got.push(d.to_string())).unwrap();
    assert_eq!(got, vec!["Xin ", "chào"]);
    assert_eq!((v["text"].as_str().unwrap(), v["usage"]["coins_charged"].as_f64().unwrap()), ("Xin chào", 0.25));
    assert!(h.join().unwrap()[0].contains(r#""action":"chat_stream""#));
}

#[test]
fn stream_error_event_and_truncation() {
    let body = "data: {\"error\":{\"code\":\"upstream_error\",\"message\":\"AI bận\"}}\n\n";
    let (url, _h) = mock(vec![(200, Box::leak(body.to_string().into_boxed_str()))]);
    let e = Client::new(&url).unwrap().chat_stream("an", TOK, "m1", r#"[{"role":"user","content":"hi"}]"#, |_| {}).unwrap_err();
    assert_eq!((e.code.as_str(), e.message.as_str()), ("upstream_error", "AI bận"));
    let body = "data: {\"delta\":\"dở \"}\n\n";
    let (url, _h) = mock(vec![(200, Box::leak(body.to_string().into_boxed_str()))]);
    let v = Client::new(&url).unwrap().chat_stream("an", TOK, "m1", r#"[{"role":"user","content":"hi"}]"#, |_| {}).unwrap();
    assert_eq!((v["text"].as_str().unwrap(), v["truncated"].as_bool().unwrap()), ("dở ", true));
    let (url, _h) = mock(vec![(200, "")]);
    assert_eq!(Client::new(&url).unwrap().chat_stream("an", TOK, "m1", r#"[{"role":"user","content":"hi"}]"#, |_| {}).unwrap_err().code, "network");
}

#[test]
fn stream_pre_errors_use_http_status() {
    let (url, _h) = mock(vec![(429, r#"{"success":false,"error":{"code":"coins_exhausted","message":"Hết coin"}}"#)]);
    let e = Client::new(&url).unwrap().chat_stream("an", TOK, "m1", r#"[{"role":"user","content":"hi"}]"#, |_| {}).unwrap_err();
    assert_eq!((e.code.as_str(), e.status, e.message.as_str()), ("coins_exhausted", 429, "Hết coin"));
}

#[test]
fn network_failure_is_not_a_panic() {
    assert_eq!(Client::new("http://127.0.0.1:1").unwrap().user_call("me", "an", TOK, "{}").unwrap_err().code, "network");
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
    assert_eq!(Client::new(&url).unwrap().session_data("an", TOK, "abc1").unwrap()["history"][0]["content"], "hi");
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
fn url_and_message_validation() {
    assert!(Client::new("http://example.com").is_err(), "HTTP ra Internet phải bị chặn");
    assert!(Client::new("https://user@evil.com").is_err());
    assert!(normalize_base("http://10.0.2.2:8080/").is_ok());
    assert!(clean_messages("[]").is_err());
    assert!(clean_messages(r#"[{"role":"system","content":"x"}]"#).is_err());
    assert_eq!(clean_messages(r#"[{"role":"tool","content":"x"},{"role":"user","content":" a "}]"#).unwrap().len(), 1);
    assert!(clean_messages("không phải json").is_err());
}

#[test]
fn image_messages_validation() {
    let img = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQ==";
    let mk = |role: &str, url: &str| format!(r#"[{{"role":"{role}","content":[{{"type":"text","text":" xem "}},{{"type":"image_url","image_url":{{"url":"{url}"}}}}]}}]"#);
    // hợp lệ: user + ảnh nhúng → giữ dạng mảng, chữ được trim
    let ok = clean_messages(&mk("user", img)).unwrap();
    assert_eq!(ok[0]["content"][0]["text"], "xem");
    assert_eq!(ok[0]["content"][1]["image_url"]["url"], img);
    // ảnh không kèm chữ → có chữ mặc định
    let only = r#"[{"role":"user","content":[{"type":"image_url","image_url":{"url":"data:image/png;base64,AAAA"}}]}]"#;
    assert_eq!(clean_messages(only).unwrap()[0]["content"][0]["type"], "text");
    // URL từ xa / scheme lạ / base64 bẩn đều bị chặn
    for bad in ["https://evil.com/a.jpg", "http://10.0.0.1/x.png", "file:///etc/passwd", "data:text/html;base64,AAAA", "data:image/jpeg;base64,AA<script>", "data:image/jpeg;base64,"] {
        assert_eq!(clean_messages(&mk("user", bad)).unwrap_err().code, "invalid_image", "{bad}");
    }
    // assistant/system không được mang ảnh (bị bỏ) → không còn tin nào hợp lệ
    assert!(clean_messages(&mk("assistant", img)).is_err());
    // quá 4 ảnh
    let five = format!(r#"[{{"role":"user","content":[{}]}}]"#, vec![format!(r#"{{"type":"image_url","image_url":{{"url":"{img}"}}}}"#); 5].join(","));
    assert_eq!(clean_messages(&five).unwrap_err().code, "too_many_images");
    // ảnh quá lớn
    let big = format!("data:image/jpeg;base64,{}", "A".repeat(1_000_001));
    assert_eq!(clean_messages(&mk("user", &big)).unwrap_err().code, "invalid_image");
    // chuỗi thường vẫn hoạt động như cũ
    assert_eq!(clean_messages(r#"[{"role":"user","content":" a "}]"#).unwrap()[0]["content"], "a");
}

#[test]
fn iso_timestamp_shape() {
    let t = super::hist_timestamp();
    assert_eq!(t.len(), 20);
    assert!(t.starts_with("20") && t.ends_with('Z') && &t[10..11] == "T", "{t}");
}

#[test]
fn success_false_with_http_200_is_an_error() {
    let (url, _h) = mock(vec![(200, r#"{"success":false,"message":"Không lưu được"}"#)]);
    let e = Client::new(&url).unwrap().save_session("an", TOK, "ab1", "t", false, r#"[{"role":"user","content":"a"}]"#).unwrap_err();
    assert_eq!((e.code.as_str(), e.message.as_str()), ("request_failed", "Không lưu được"));
}

#[test]
fn forgot_only_allows_otp_actions() {
    let c = Client::new("https://gromapp.x10.mx").unwrap();
    for a in ["login", "register", "logout_all", "change_password", ""] {
        assert_eq!(c.forgot(a, "{}").unwrap_err().code, "invalid_action");
    }
}

#[test]
fn forgot_sends_params_but_cannot_override_action() {
    let (url, h) = mock(vec![(200, r#"{"success":true,"masked":"an1***@gmail.com","expires_in":300}"#)]);
    let v = Client::new(&url).unwrap().forgot("forgot_check", r#"{"username":"an","action":"login"}"#).unwrap();
    assert_eq!((v["ok"].as_bool(), v["masked"].as_str()), (Some(true), Some("an1***@gmail.com")));
    let req = &h.join().unwrap()[0];
    assert!(req.starts_with("POST /api/usernew.php") && req.contains(r#""action":"forgot_check""#) && !req.contains(r#""action":"login""#));
}

#[test]
fn forgot_shows_server_message() {
    let (url, _h) = mock(vec![(400, r#"{"success":false,"error":{"code":"invalid_code","message":"Mã không đúng, vui lòng kiểm tra lại."}}"#)]);
    let e = Client::new(&url).unwrap().forgot("forgot_verify", r#"{"username":"an","code":"123456"}"#).unwrap_err();
    assert_eq!((e.code.as_str(), e.message.as_str()), ("invalid_code", "Mã không đúng, vui lòng kiểm tra lại."));
}
