//! Lõi Rust của app: kiểm tra đầu vào, ép HTTPS, gọi API GynixA.I, không bao giờ panic qua JNI.
use serde_json::{json, Value};
use std::time::Duration;

const MAX_MESSAGES: usize = 100;
const MAX_BODY: usize = 1_048_576;
/// Ảnh đính kèm: tối đa 4 ảnh/yêu cầu, mỗi ảnh ≤ 1.000.000 ký tự base64, tổng body ≤ 4 MB khi có ảnh.
const MAX_IMAGES: usize = 4;
const MAX_IMAGE_B64: usize = 1_000_000;
const MAX_BODY_IMG: usize = 4 * 1_048_576;

#[derive(Debug, Clone, PartialEq)]
pub struct ApiError { pub code: String, pub message: String, pub status: u16 }
impl ApiError {
    fn new(code: &str, message: impl Into<String>, status: u16) -> Self {
        Self { code: code.into(), message: message.into(), status }
    }
    pub fn to_json(&self) -> String {
        json!({"ok": false, "code": self.code, "message": self.message, "status": self.status}).to_string()
    }
}

/// Chỉ cho HTTPS; HTTP chỉ khi là máy cục bộ/emulator (127.0.0.1, localhost, 10.0.2.2).
pub fn normalize_base(base: &str) -> Result<String, ApiError> {
    let b = base.trim().trim_end_matches('/');
    let (https, rest) = if let Some(r) = b.strip_prefix("https://") { (true, r) }
        else if let Some(r) = b.strip_prefix("http://") { (false, r) }
        else { return Err(ApiError::new("bad_url", "Địa chỉ máy chủ phải bắt đầu bằng https://", 0)) };
    let host = rest.split(['/', ':']).next().unwrap_or("");
    if host.is_empty() || rest.contains('@') || rest.contains(char::is_whitespace) {
        return Err(ApiError::new("bad_url", "Địa chỉ máy chủ không hợp lệ", 0));
    }
    if !https && !matches!(host, "127.0.0.1" | "localhost" | "10.0.2.2") {
        return Err(ApiError::new("insecure_url", "Chỉ cho phép HTTPS (HTTP chỉ dùng khi thử trên máy cục bộ)", 0));
    }
    Ok(b.to_string())
}

/// Chỉ nhận ảnh nhúng dạng data URI (jpeg/png/webp) với base64 hợp lệ — KHÔNG nhận URL từ xa (tránh server bị ép tải link tùy ý).
fn valid_image_url(u: &str) -> bool {
    let Some(b64) = ["data:image/jpeg;base64,", "data:image/png;base64,", "data:image/webp;base64,"].iter().find_map(|p| u.strip_prefix(p)) else { return false };
    !b64.is_empty() && b64.len() <= MAX_IMAGE_B64 && b64.bytes().all(|c| c.is_ascii_alphanumeric() || matches!(c, b'+' | b'/' | b'='))
}

/// Nội dung tin nhắn: chuỗi, hoặc (chỉ role user) mảng phần {text | image_url}. Trả về (nội dung đã làm sạch, số ảnh).
fn clean_content(role: &str, c: &Value) -> Result<Option<(Value, usize)>, ApiError> {
    if let Some(t) = c.as_str() {
        let t = t.trim();
        return Ok(if t.is_empty() { None } else { Some((json!(t), 0)) });
    }
    let (Some(parts), "user") = (c.as_array(), role) else { return Ok(None) };
    let (mut texts, mut imgs) = (Vec::<String>::new(), Vec::<Value>::new());
    for p in parts {
        match p.get("type").and_then(Value::as_str) {
            Some("text") => { let t = p.get("text").and_then(Value::as_str).unwrap_or("").trim(); if !t.is_empty() { texts.push(t.to_string()); } }
            Some("image_url") => {
                let u = p.get("image_url").and_then(|x| x.get("url")).and_then(Value::as_str).unwrap_or("");
                if !valid_image_url(u) { return Err(ApiError::new("invalid_image", "Ảnh không hợp lệ hoặc quá lớn", 0)); }
                imgs.push(json!({"type": "image_url", "image_url": {"url": u}}));
            }
            _ => {}
        }
    }
    if imgs.len() > MAX_IMAGES { return Err(ApiError::new("too_many_images", "Tối đa 4 ảnh mỗi tin nhắn", 0)); }
    let text = texts.join("\n");
    if imgs.is_empty() { return Ok(if text.is_empty() { None } else { Some((json!(text), 0)) }); }
    let n = imgs.len();
    let mut out = vec![json!({"type": "text", "text": if text.is_empty() { "Hãy xem và mô tả ảnh đính kèm.".to_string() } else { text }})];
    out.extend(imgs);
    Ok(Some((Value::Array(out), n)))
}

/// Làm sạch messages: chỉ system/user/assistant có nội dung (chữ, hoặc chữ + ảnh nhúng cho user); tối đa 100 tin, 4 ảnh.
pub fn clean_messages(raw: &str) -> Result<Vec<Value>, ApiError> {
    let v: Value = serde_json::from_str(raw).map_err(|_| ApiError::new("invalid_messages", "Danh sách tin nhắn không hợp lệ", 0))?;
    let arr = v.as_array().ok_or_else(|| ApiError::new("invalid_messages", "Danh sách tin nhắn không hợp lệ", 0))?;
    let mut out = Vec::new();
    let mut total_imgs = 0usize;
    for m in arr {
        let role = m.get("role").and_then(Value::as_str).unwrap_or("");
        if !matches!(role, "system" | "user" | "assistant") { continue; }
        if let Some((content, n)) = clean_content(role, m.get("content").unwrap_or(&Value::Null))? {
            total_imgs += n;
            out.push(json!({"role": role, "content": content}));
        }
    }
    if total_imgs > MAX_IMAGES { return Err(ApiError::new("too_many_images", "Tối đa 4 ảnh mỗi yêu cầu", 0)); }
    if out.len() > MAX_MESSAGES { return Err(ApiError::new("too_many_messages", "Tối đa 100 tin nhắn mỗi yêu cầu", 0)); }
    if !out.iter().any(|m| m["role"] != "system") { return Err(ApiError::new("invalid_messages", "Cần ít nhất 1 tin nhắn của người dùng", 0)); }
    Ok(out)
}

pub fn check_session_id(id: &str) -> Result<(), ApiError> {
    if (1..=100).contains(&id.len()) && id.chars().all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_') { Ok(()) }
    else { Err(ApiError::new("invalid_session_id", "ID cuộc trò chuyện không hợp lệ", 0)) }
}

/// Thời điểm hiện tại dạng ISO-8601 UTC (không cần thư viện ngoài).
fn hist_timestamp() -> String {
    let secs = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0) as i64;
    let (days, rem) = (secs.div_euclid(86400), secs.rem_euclid(86400));
    let z = days + 719468; let era = z.div_euclid(146097); let doe = z.rem_euclid(146097);
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let y = yoe + era * 400 + if m <= 2 { 1 } else { 0 };
    format!("{y:04}-{m:02}-{d:02}T{:02}:{:02}:{:02}Z", rem / 3600, rem % 3600 / 60, rem % 60)
}

pub struct Client { base: String, agent: ureq::Agent }

/// Session token do usernew.php/user.php cấp: 64 ký tự hex.
pub fn valid_token(t: &str) -> bool { t.len() == 64 && t.chars().all(|c| c.is_ascii_hexdigit()) }

fn bad_session() -> ApiError { ApiError::new("invalid_session", "Phiên đăng nhập không hợp lệ, hãy đăng nhập lại", 401) }

/// Hiểu cả {"error":{code,message}} (API mới) lẫn {"success":false,"message"} (dongbo.php); 401 → invalid_session.
fn map_status(code: u16, r: ureq::Response) -> ApiError {
    let v: Value = r.into_string().ok().and_then(|s| serde_json::from_str(&s).ok()).unwrap_or(Value::Null);
    let e = &v["error"];
    let default_code = if code == 401 { "invalid_session" } else { "http_error" };
    let default_msg = match code {
        401 => "Phiên đăng nhập đã hết hạn, hãy đăng nhập lại",
        404 => "Không tìm thấy API trên máy chủ (đã tải file PHP lên đúng thư mục chưa?)",
        _ => "Lỗi máy chủ",
    };
    ApiError::new(
        e["code"].as_str().unwrap_or(default_code),
        e["message"].as_str().or(v["message"].as_str()).unwrap_or(default_msg),
        code,
    )
}

const USERNEW: [&str; 2] = ["/api/usernew.php", "/API/usernew.php"];
const USERAPI: [&str; 2] = ["/api/userapi.php", "/API/userapi.php"];
const ADMINAPI: [&str; 2] = ["/api/adminapi.php", "/API/adminapi.php"];
/// Các action của usernew.php được gọi KHÔNG cần đăng nhập (quên mật khẩu bằng OTP qua email).
const FORGOT_ACTIONS: [&str; 4] = ["forgot_check", "forgot_resend", "forgot_verify", "forgot_reset"];

impl Client {
    pub fn new(base: &str) -> Result<Self, ApiError> {
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(10))
            .timeout_read(Duration::from_secs(120))
            .timeout_write(Duration::from_secs(20))
            .user_agent("GynixApp/1.0 (Android)")
            .redirects(0) // không theo chuyển hướng: tránh lộ token/mật khẩu sang máy khác
            .build();
        Ok(Self { base: normalize_base(base)?, agent })
    }

    fn post(&self, path: &str, body: &str) -> Result<ureq::Response, ApiError> {
        self.agent.post(&format!("{}{}", self.base, path))
            .set("Accept", "application/json").set("Content-Type", "application/json").send_string(body)
            .map_err(|e| match e {
                ureq::Error::Status(code, r) => map_status(code, r),
                _ => ApiError::new("network", "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại", 0),
            })
    }

    fn send(&self, path: &str, body: &str) -> Result<Value, ApiError> {
        self.post(path, body)?.into_string().ok().and_then(|s| serde_json::from_str::<Value>(&s).ok())
            .ok_or(ApiError::new("bad_response", "Máy chủ trả dữ liệu không hợp lệ", 502))
    }

    /// Thử lần lượt các đường dẫn (host phân biệt hoa/thường: /api/ và /API/); chỉ chuyển tiếp khi gặp 404.
    fn try_paths<T>(&self, paths: &[&str], mut f: impl FnMut(&str) -> Result<T, ApiError>) -> Result<T, ApiError> {
        let mut last = None;
        for p in paths {
            match f(p) {
                Err(e) if e.status == 404 && e.code == "http_error" => last = Some(e),
                r => return r,
            }
        }
        Err(last.unwrap_or_else(|| ApiError::new("http_error", "Không tìm thấy API trên máy chủ", 404)))
    }

    fn call(&self, paths: &[&str], body: &Value) -> Result<Value, ApiError> {
        let body = body.to_string();
        if body.len() > 2 * MAX_BODY { return Err(ApiError::new("payload_too_large", "Yêu cầu quá lớn", 0)); }
        self.try_paths(paths, |p| self.send(p, &body))
    }

    fn session_reply(v: Value) -> Result<Value, ApiError> {
        if v["success"] != true {
            return Err(ApiError::new("login_failed", v["message"].as_str().unwrap_or("Đăng nhập thất bại"), 401));
        }
        let tok = v["session_token"].as_str().filter(|t| valid_token(t))
            .ok_or_else(|| ApiError::new("no_session", "Máy chủ không cấp phiên đăng nhập", 502))?;
        Ok(json!({"ok": true, "token": tok, "user": v["user_info"].clone()}))
    }

    /// Đăng nhập qua api/usernew.php → session_token + thông tin tài khoản.
    pub fn login(&self, user: &str, pass: &str) -> Result<Value, ApiError> {
        let user = user.trim();
        if user.is_empty() || pass.trim().is_empty() { return Err(ApiError::new("missing_credentials", "Nhập tên đăng nhập và mật khẩu", 0)); }
        if user.len() > 100 || pass.len() > 200 { return Err(ApiError::new("invalid_credentials", "Tên đăng nhập hoặc mật khẩu quá dài", 0)); }
        Self::session_reply(self.call(&USERNEW, &json!({"action": "login", "username": user, "password": pass}))?)
    }

    pub fn register(&self, user: &str, email: &str, pass: &str, confirm: &str, agree: bool) -> Result<Value, ApiError> {
        let (user, email) = (user.trim(), email.trim());
        if user.is_empty() || email.is_empty() || pass.is_empty() { return Err(ApiError::new("missing_fields", "Vui lòng điền đầy đủ thông tin", 0)); }
        if pass != confirm { return Err(ApiError::new("password_mismatch", "Mật khẩu nhập lại không khớp", 0)); }
        if !agree { return Err(ApiError::new("terms_required", "Bạn cần đồng ý Điều khoản sử dụng", 0)); }
        if user.len() > 100 || email.len() > 200 || pass.len() > 200 { return Err(ApiError::new("invalid_credentials", "Thông tin quá dài", 0)); }
        Self::session_reply(self.call(&USERNEW, &json!({"action": "register", "username": user, "email": email, "password": pass, "confirm": confirm, "agree_terms": true}))?)
    }

    fn creds(user: &str, token: &str) -> Result<(String, String), ApiError> {
        let (user, token) = (user.trim(), token.trim());
        if user.is_empty() || !valid_token(token) { return Err(bad_session()); }
        Ok((user.to_string(), token.to_string()))
    }

    /// Gọi 1 action có xác thực. Tham số thêm (JSON object) không thể ghi đè action/username/token.
    fn authed(&self, paths: &[&str], action: &str, user: &str, token: &str, params_json: &str) -> Result<Value, ApiError> {
        let (user, token) = Self::creds(user, token)?;
        let extra: Value = if params_json.trim().is_empty() { json!({}) } else {
            serde_json::from_str(params_json).map_err(|_| ApiError::new("invalid_params", "Tham số không hợp lệ", 0))?
        };
        let mut m = match extra { Value::Object(m) => m, _ => return Err(ApiError::new("invalid_params", "Tham số không hợp lệ", 0)) };
        m.insert("action".into(), action.into());
        m.insert("username".into(), user.into());
        m.insert("token".into(), token.into());
        let mut v = self.call(paths, &Value::Object(m))?;
        if v["success"] == false {
            return Err(ApiError::new(v["error"]["code"].as_str().unwrap_or("request_failed"), v["error"]["message"].as_str().or(v["message"].as_str()).unwrap_or("Thao tác thất bại"), 0));
        }
        if let Value::Object(o) = &mut v { o.remove("success"); o.insert("ok".into(), Value::Bool(true)); }
        Ok(v)
    }

    pub fn logout(&self, user: &str, token: &str, all: bool) -> Result<Value, ApiError> {
        self.authed(&USERNEW, if all { "logout_all" } else { "logout" }, user, token, "{}")
    }
    /// Quên mật khẩu (chưa đăng nhập): chỉ 4 action OTP của usernew.php; tham số thêm không thể ghi đè action.
    pub fn forgot(&self, action: &str, params_json: &str) -> Result<Value, ApiError> {
        if !FORGOT_ACTIONS.contains(&action) { return Err(ApiError::new("invalid_action", "Thao tác không hợp lệ", 0)); }
        let extra: Value = if params_json.trim().is_empty() { json!({}) } else {
            serde_json::from_str(params_json).map_err(|_| ApiError::new("invalid_params", "Tham số không hợp lệ", 0))?
        };
        let mut m = match extra { Value::Object(m) => m, _ => return Err(ApiError::new("invalid_params", "Tham số không hợp lệ", 0)) };
        m.insert("action".into(), action.into());
        let mut v = self.call(&USERNEW, &Value::Object(m))?;
        if v["success"] == false {
            return Err(ApiError::new(v["error"]["code"].as_str().unwrap_or("request_failed"), v["error"]["message"].as_str().or(v["message"].as_str()).unwrap_or("Thao tác thất bại"), 0));
        }
        if let Value::Object(o) = &mut v { o.remove("success"); o.insert("ok".into(), Value::Bool(true)); }
        Ok(v)
    }
    pub fn user_call(&self, action: &str, user: &str, token: &str, params_json: &str) -> Result<Value, ApiError> {
        self.authed(&USERAPI, action, user, token, params_json)
    }
    pub fn admin_call(&self, action: &str, user: &str, token: &str, params_json: &str) -> Result<Value, ApiError> {
        self.authed(&ADMINAPI, action, user, token, params_json)
    }

    /// Chat dạng stream (SSE): gọi `on_delta` mỗi khi có chữ mới. Trả về {"ok":true,"text","usage","truncated"}.
    pub fn chat_stream(&self, user: &str, token: &str, model: &str, messages_json: &str, mut on_delta: impl FnMut(&str)) -> Result<Value, ApiError> {
        let (user, token) = Self::creds(user, token)?;
        if model.trim().is_empty() { return Err(ApiError::new("missing_model", "Chưa chọn model", 0)); }
        let msgs = clean_messages(messages_json)?;
        let has_img = msgs.iter().any(|m| m["content"].is_array());
        let body = json!({"action": "chat_stream", "username": user, "token": token, "model": model.trim(), "messages": msgs}).to_string();
        let limit = if has_img { MAX_BODY_IMG } else { MAX_BODY };
        if body.len() > limit { return Err(ApiError::new("payload_too_large", if has_img { "Yêu cầu quá lớn (tối đa 4 MB, hãy bớt ảnh)" } else { "Yêu cầu quá lớn (tối đa 1 MB)" }, 0)); }
        let resp = self.try_paths(&USERAPI, |p| self.post(p, &body))?;
        let mut rd = std::io::BufReader::new(resp.into_reader());
        let (mut line, mut text, mut done) = (String::new(), String::new(), None::<Value>);
        loop {
            line.clear();
            match rd.read_line(&mut line) { Ok(0) | Err(_) => break, Ok(_) => {} }
            let Some(d) = line.trim_end().strip_prefix("data:") else { continue };
            let Ok(j) = serde_json::from_str::<Value>(d.trim()) else { continue };
            if let Some(t) = j["delta"].as_str() {
                if text.len() + t.len() <= 4 * MAX_BODY { text.push_str(t); on_delta(t); }
            } else if j["error"].is_object() {
                return Err(ApiError::new(j["error"]["code"].as_str().unwrap_or("upstream_error"), j["error"]["message"].as_str().unwrap_or("Lỗi máy chủ AI"), 0));
            } else if j["done"] == true { done = Some(j); break; }
        }
        match done {
            Some(d) => Ok(json!({"ok": true, "text": text, "usage": d["usage"].clone(), "truncated": d["truncated"].clone()})),
            None if !text.is_empty() => Ok(json!({"ok": true, "text": text, "truncated": true})),
            None => Err(ApiError::new("network", "Mất kết nối khi đang trả lời", 0)),
        }
    }

    /// Gọi dongbo.php (đồng bộ lịch sử chat, xác thực bằng username + session_token).
    fn sync(&self, action: &str, user: &str, token: &str, extra: Value) -> Result<Value, ApiError> {
        self.authed(&["/dongbo.php"], action, user, token, &extra.to_string())
    }

    pub fn sessions(&self, user: &str, token: &str) -> Result<Value, ApiError> {
        let v = self.sync("get_all_sessions", user, token, json!({}))?;
        Ok(json!({"ok": true, "sessions": v["sessions"].clone()}))
    }

    pub fn session_data(&self, user: &str, token: &str, id: &str) -> Result<Value, ApiError> {
        check_session_id(id)?;
        let v = self.sync("get_session_data", user, token, json!({"session_id": id}))?;
        Ok(json!({"ok": true, "history": v["data"]["history"].clone()}))
    }

    pub fn save_session(&self, user: &str, token: &str, id: &str, title: &str, starred: bool, history_json: &str) -> Result<Value, ApiError> {
        check_session_id(id)?;
        let hist: Value = serde_json::from_str(history_json).map_err(|_| ApiError::new("invalid_history", "Lịch sử chat không hợp lệ", 0))?;
        let arr = hist.as_array().ok_or_else(|| ApiError::new("invalid_history", "Lịch sử chat không hợp lệ", 0))?;
        if arr.is_empty() || arr.len() > 500 { return Err(ApiError::new("invalid_history", "Lịch sử chat trống hoặc quá dài (tối đa 500 tin)", 0)); }
        let title: String = title.trim().chars().take(100).collect();
        let session = json!({"id": id, "title": if title.is_empty() { "Đoạn chat mới" } else { &title },
            "timestamp": hist_timestamp(), "message_count": arr.len(), "type": "general", "starred": starred, "tags": []});
        self.sync("save_session", user, token, json!({"session": session, "data": {"history": arr}}))?;
        Ok(json!({"ok": true}))
    }

    pub fn delete_session(&self, user: &str, token: &str, id: &str) -> Result<Value, ApiError> {
        check_session_id(id)?;
        self.sync("delete_session", user, token, json!({"session_id": id}))?;
        Ok(json!({"ok": true}))
    }
}

// ───────────────────────── JNI ─────────────────────────
use jni::objects::{JClass, JObject, JString, JValue};
use jni::sys::{jboolean, jstring};
use jni::JNIEnv;
use std::io::BufRead;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn s(env: &mut JNIEnv, j: &JString) -> String { env.get_string(j).map(|x| x.into()).unwrap_or_default() }

fn out(env: &mut JNIEnv, r: std::thread::Result<Result<Value, ApiError>>) -> jstring {
    let text = match r {
        Ok(Ok(v)) => v.to_string(),
        Ok(Err(e)) => e.to_json(),
        Err(_) => ApiError::new("internal", "Lỗi nội bộ", 0).to_json(),
    };
    env.new_string(text).map(|j| j.into_raw()).unwrap_or(std::ptr::null_mut())
}

fn reply(env: &mut JNIEnv, f: impl FnOnce() -> Result<Value, ApiError>) -> jstring { out(env, catch_unwind(AssertUnwindSafe(f))) }

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_login(mut env: JNIEnv, _c: JClass, base: JString, user: JString, pass: JString) -> jstring {
    let (b, u, p) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &pass));
    reply(&mut env, || Client::new(&b)?.login(&u, &p))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_register(mut env: JNIEnv, _c: JClass, base: JString, user: JString, email: JString, pass: JString, confirm: JString, agree: jboolean) -> jstring {
    let (b, u, e, p, c) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &email), s(&mut env, &pass), s(&mut env, &confirm));
    reply(&mut env, || Client::new(&b)?.register(&u, &e, &p, &c, agree != 0))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_logout(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, all: jboolean) -> jstring {
    let (b, u, t) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token));
    reply(&mut env, || Client::new(&b)?.logout(&u, &t, all != 0))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_user(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, action: JString, params: JString) -> jstring {
    let (b, u, t, a, p) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &action), s(&mut env, &params));
    reply(&mut env, || Client::new(&b)?.user_call(&a, &u, &t, &p))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_forgot(mut env: JNIEnv, _c: JClass, base: JString, action: JString, params: JString) -> jstring {
    let (b, a, p) = (s(&mut env, &base), s(&mut env, &action), s(&mut env, &params));
    reply(&mut env, || Client::new(&b)?.forgot(&a, &p))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_admin(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, action: JString, params: JString) -> jstring {
    let (b, u, t, a, p) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &action), s(&mut env, &params));
    reply(&mut env, || Client::new(&b)?.admin_call(&a, &u, &t, &p))
}

/// Stream chat: gọi listener.onDelta(String) cho từng đoạn chữ; trả JSON kết quả cuối.
#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_chatStream(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, model: JString, msgs: JString, listener: JObject) -> jstring {
    let (b, u, t, m, ms) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &model), s(&mut env, &msgs));
    let r = catch_unwind(AssertUnwindSafe(|| {
        Client::new(&b)?.chat_stream(&u, &t, &m, &ms, |d| {
            if let Ok(js) = env.new_string(d) {
                let arg: &JObject = &js;
                let _ = env.call_method(&listener, "onDelta", "(Ljava/lang/String;)V", &[JValue::Object(arg)]);
                if env.exception_check().unwrap_or(false) { let _ = env.exception_clear(); }
                let _ = env.delete_local_ref(js); // tránh tràn bảng local reference (giới hạn 512 trên Android)
            }
        })
    }));
    out(&mut env, r)
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_sessions(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString) -> jstring {
    let (b, u, t) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token));
    reply(&mut env, || Client::new(&b)?.sessions(&u, &t))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_sessionData(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, id: JString) -> jstring {
    let (b, u, t, i) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &id));
    reply(&mut env, || Client::new(&b)?.session_data(&u, &t, &i))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_saveSession(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, id: JString, title: JString, starred: jboolean, history: JString) -> jstring {
    let (b, u, t, i, ti, h) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &id), s(&mut env, &title), s(&mut env, &history));
    reply(&mut env, || Client::new(&b)?.save_session(&u, &t, &i, &ti, starred != 0, &h))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_deleteSession(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, id: JString) -> jstring {
    let (b, u, t, i) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &id));
    reply(&mut env, || Client::new(&b)?.delete_session(&u, &t, &i))
}

pub mod ffi; // cầu nối C ABI cho iOS

#[cfg(test)]
mod tests;
