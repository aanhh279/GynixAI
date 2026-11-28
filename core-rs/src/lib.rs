//! Lõi Rust của app: kiểm tra đầu vào, ép HTTPS, gọi API GynixA.I, không bao giờ panic qua JNI.
use serde_json::{json, Value};
use std::time::Duration;

const MAX_MESSAGES: usize = 100;
const MAX_BODY: usize = 1_048_576;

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

/// Làm sạch messages: chỉ system/user/assistant có nội dung chữ; tối đa 100 tin.
pub fn clean_messages(raw: &str) -> Result<Vec<Value>, ApiError> {
    let v: Value = serde_json::from_str(raw).map_err(|_| ApiError::new("invalid_messages", "Danh sách tin nhắn không hợp lệ", 0))?;
    let arr = v.as_array().ok_or_else(|| ApiError::new("invalid_messages", "Danh sách tin nhắn không hợp lệ", 0))?;
    let mut out = Vec::new();
    for m in arr {
        let role = m.get("role").and_then(Value::as_str).unwrap_or("");
        let content = m.get("content").and_then(Value::as_str).unwrap_or("").trim();
        if matches!(role, "system" | "user" | "assistant") && !content.is_empty() {
            out.push(json!({"role": role, "content": content}));
        }
    }
    if out.len() > MAX_MESSAGES { return Err(ApiError::new("too_many_messages", "Tối đa 100 tin nhắn mỗi yêu cầu", 0)); }
    if !out.iter().any(|m| m["role"] != "system") { return Err(ApiError::new("invalid_messages", "Cần ít nhất 1 tin nhắn của người dùng", 0)); }
    Ok(out)
}


/// ID phiên: chữ/số/-/_ (khớp ID web, ví dụ "mouakzdl095zz").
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

/// Session token do api/user.php cấp: 64 ký tự hex.
pub fn valid_token(t: &str) -> bool { t.len() == 64 && t.chars().all(|c| c.is_ascii_hexdigit()) }

fn bad_session() -> ApiError { ApiError::new("invalid_session", "Phiên đăng nhập không hợp lệ, hãy đăng nhập lại", 401) }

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

    fn send(&self, path: &str, body: &str) -> Result<Value, ApiError> {
        let res = self.agent.post(&format!("{}{}", self.base, path))
            .set("Accept", "application/json").set("Content-Type", "application/json").send_string(body);
        match res {
            Ok(r) => r.into_string().ok().and_then(|s| serde_json::from_str::<Value>(&s).ok())
                .ok_or(ApiError::new("bad_response", "Máy chủ trả dữ liệu không hợp lệ", 502)),
            Err(ureq::Error::Status(code, r)) => {
                let v: Value = r.into_string().ok().and_then(|s| serde_json::from_str(&s).ok()).unwrap_or(Value::Null);
                let e = &v["error"];
                let default_code = if code == 401 { "invalid_session" } else { "http_error" };
                let default_msg = match code {
                    401 => "Phiên đăng nhập đã hết hạn, hãy đăng nhập lại",
                    404 => "Không tìm thấy API trên máy chủ (đã tải file PHP lên đúng thư mục chưa?)",
                    _ => "Lỗi máy chủ",
                };
                Err(ApiError::new(
                    e["code"].as_str().unwrap_or(default_code),
                    e["message"].as_str().or(v["message"].as_str()).unwrap_or(default_msg),
                    code,
                ))
            }
            Err(_) => Err(ApiError::new("network", "Không kết nối được máy chủ. Kiểm tra mạng rồi thử lại", 0)),
        }
    }

    /// Thử lần lượt các đường dẫn (host phân biệt hoa/thường: /api/ và /API/); chỉ chuyển tiếp khi gặp 404.
    fn call(&self, paths: &[&str], body: &Value) -> Result<Value, ApiError> {
        let body = body.to_string();
        if body.len() > MAX_BODY { return Err(ApiError::new("payload_too_large", "Yêu cầu quá lớn (tối đa 1 MB)", 0)); }
        let mut last = None;
        for p in paths {
            match self.send(p, &body) {
                Err(e) if e.status == 404 && e.code == "http_error" => last = Some(e),
                r => return r,
            }
        }
        Err(last.unwrap_or_else(|| ApiError::new("http_error", "Không tìm thấy API trên máy chủ", 404)))
    }

    /// Đăng nhập qua api/user.php → session_token + thông tin tài khoản.
    pub fn login(&self, user: &str, pass: &str) -> Result<Value, ApiError> {
        let user = user.trim();
        if user.is_empty() || pass.trim().is_empty() { return Err(ApiError::new("missing_credentials", "Nhập tên đăng nhập và mật khẩu", 0)); }
        if user.len() > 100 || pass.len() > 200 { return Err(ApiError::new("invalid_credentials", "Tên đăng nhập hoặc mật khẩu quá dài", 0)); }
        let v = self.call(&["/api/user.php", "/API/user.php"], &json!({"action": "login", "username": user, "password": pass}))?;
        if v["success"] != true {
            return Err(ApiError::new("login_failed", v["message"].as_str().unwrap_or("Đăng nhập thất bại"), 401));
        }
        let tok = v["session_token"].as_str().filter(|t| valid_token(t))
            .ok_or_else(|| ApiError::new("no_session", "Máy chủ không cấp phiên đăng nhập", 502))?;
        Ok(json!({"ok": true, "token": tok, "user": v["user_info"].clone()}))
    }

    fn auth(&self, action: &str, user: &str, token: &str) -> Result<serde_json::Map<String, Value>, ApiError> {
        let (user, token) = (user.trim(), token.trim());
        if user.is_empty() || !valid_token(token) { return Err(bad_session()); }
        let mut m = serde_json::Map::new();
        m.insert("action".into(), action.into());
        m.insert("username".into(), user.into());
        m.insert("token".into(), token.into());
        Ok(m)
    }

    /// Gọi dongbo.php (đồng bộ lịch sử chat, xác thực bằng username + session_token).
    fn sync(&self, action: &str, user: &str, token: &str, extra: Value) -> Result<Value, ApiError> {
        let mut m = self.auth(action, user, token)?;
        if let Value::Object(x) = extra { for (k, v) in x { m.insert(k, v); } }
        let v = self.call(&["/dongbo.php"], &Value::Object(m))?;
        if v["success"] != true {
            return Err(ApiError::new("sync_failed", v["message"].as_str().unwrap_or("Đồng bộ thất bại"), 0));
        }
        Ok(v)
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
        let ts = hist_timestamp();
        let session = json!({"id": id, "title": if title.is_empty() { "Đoạn chat mới" } else { &title },
            "timestamp": ts, "message_count": arr.len(), "type": "general", "starred": starred, "tags": []});
        self.sync("save_session", user, token, json!({"session": session, "data": {"history": arr}}))?;
        Ok(json!({"ok": true}))
    }

    pub fn delete_session(&self, user: &str, token: &str, id: &str) -> Result<Value, ApiError> {
        check_session_id(id)?;
        self.sync("delete_session", user, token, json!({"session_id": id}))?;
        Ok(json!({"ok": true}))
    }

    pub fn models(&self, user: &str, token: &str) -> Result<Value, ApiError> {
        let m = self.auth("models", user, token)?;
        let v = self.call(&["/api/v1/app.php", "/API/v1/app.php"], &Value::Object(m))?;
        Ok(json!({"ok": true, "models": v["data"].clone()}))
    }

    pub fn chat(&self, user: &str, token: &str, model: &str, messages_json: &str) -> Result<Value, ApiError> {
        let mut m = self.auth("chat", user, token)?;
        if model.trim().is_empty() { return Err(ApiError::new("missing_model", "Chưa chọn model", 0)); }
        m.insert("model".into(), model.trim().into());
        m.insert("messages".into(), Value::Array(clean_messages(messages_json)?));
        let v = self.call(&["/api/v1/app.php", "/API/v1/app.php"], &Value::Object(m))?;
        let text = v["choices"][0]["message"]["content"].as_str()
            .ok_or_else(|| ApiError::new("bad_response", "Máy chủ không trả nội dung", 502))?;
        Ok(json!({"ok": true, "text": text, "usage": v["usage"].clone()}))
    }
}

// ───────────────────────── JNI ─────────────────────────
use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn s(env: &mut JNIEnv, j: &JString) -> String { env.get_string(j).map(|x| x.into()).unwrap_or_default() }

fn reply(env: &mut JNIEnv, f: impl FnOnce() -> Result<Value, ApiError>) -> jstring {
    let out = match catch_unwind(AssertUnwindSafe(f)) {
        Ok(Ok(v)) => v.to_string(),
        Ok(Err(e)) => e.to_json(),
        Err(_) => ApiError::new("internal", "Lỗi nội bộ", 0).to_json(),
    };
    env.new_string(out).map(|j| j.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_login(mut env: JNIEnv, _c: JClass, base: JString, user: JString, pass: JString) -> jstring {
    let (b, u, p) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &pass));
    reply(&mut env, || Client::new(&b)?.login(&u, &p))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_chat(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, model: JString, msgs: JString) -> jstring {
    let (b, u, t, m, ms) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &model), s(&mut env, &msgs));
    reply(&mut env, || Client::new(&b)?.chat(&u, &t, &m, &ms))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_models(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString) -> jstring {
    let (b, u, t) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token));
    reply(&mut env, || Client::new(&b)?.models(&u, &t))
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
pub extern "system" fn Java_app_gynix_core_RustCore_saveSession(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, id: JString, title: JString, starred: jni::sys::jboolean, history: JString) -> jstring {
    let (b, u, t, i, ti, h) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &id), s(&mut env, &title), s(&mut env, &history));
    reply(&mut env, || Client::new(&b)?.save_session(&u, &t, &i, &ti, starred != 0, &h))
}

#[no_mangle]
pub extern "system" fn Java_app_gynix_core_RustCore_deleteSession(mut env: JNIEnv, _c: JClass, base: JString, user: JString, token: JString, id: JString) -> jstring {
    let (b, u, t, i) = (s(&mut env, &base), s(&mut env, &user), s(&mut env, &token), s(&mut env, &id));
    reply(&mut env, || Client::new(&b)?.delete_session(&u, &t, &i))
}

#[cfg(test)]
mod tests;
