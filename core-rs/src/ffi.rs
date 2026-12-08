//! Cầu nối C ABI cho iOS: cùng lõi Rust với Android, mỗi hàm trả chuỗi JSON do Rust cấp phát — gọi `gynix_free` để giải phóng.
use super::{ApiError, Client};
use serde_json::Value;
use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_int, c_void};
use std::panic::{catch_unwind, AssertUnwindSafe};

pub type DeltaCb = Option<extern "C" fn(*const c_char, *mut c_void)>;

fn cs(p: *const c_char) -> String {
    if p.is_null() { return String::new(); }
    unsafe { CStr::from_ptr(p) }.to_string_lossy().into_owned()
}

fn finish(r: std::thread::Result<Result<Value, ApiError>>) -> *mut c_char {
    let text = match r {
        Ok(Ok(v)) => v.to_string(),
        Ok(Err(e)) => e.to_json(),
        Err(_) => ApiError::new("internal", "Lỗi nội bộ", 0).to_json(),
    };
    CString::new(text.replace('\0', "")).map(|c| c.into_raw()).unwrap_or(std::ptr::null_mut())
}

fn run(f: impl FnOnce() -> Result<Value, ApiError>) -> *mut c_char { finish(catch_unwind(AssertUnwindSafe(f))) }

#[no_mangle]
pub extern "C" fn gynix_free(p: *mut c_char) {
    if !p.is_null() { unsafe { drop(CString::from_raw(p)) } }
}

#[no_mangle]
pub extern "C" fn gynix_login(base: *const c_char, user: *const c_char, pass: *const c_char) -> *mut c_char {
    let (b, u, p) = (cs(base), cs(user), cs(pass));
    run(|| Client::new(&b)?.login(&u, &p))
}

#[no_mangle]
pub extern "C" fn gynix_register(base: *const c_char, user: *const c_char, email: *const c_char, pass: *const c_char, confirm: *const c_char, agree: c_int) -> *mut c_char {
    let (b, u, e, p, c) = (cs(base), cs(user), cs(email), cs(pass), cs(confirm));
    run(|| Client::new(&b)?.register(&u, &e, &p, &c, agree != 0))
}

#[no_mangle]
pub extern "C" fn gynix_logout(base: *const c_char, user: *const c_char, token: *const c_char, all: c_int) -> *mut c_char {
    let (b, u, t) = (cs(base), cs(user), cs(token));
    run(|| Client::new(&b)?.logout(&u, &t, all != 0))
}

#[no_mangle]
pub extern "C" fn gynix_forgot(base: *const c_char, action: *const c_char, params: *const c_char) -> *mut c_char {
    let (b, a, p) = (cs(base), cs(action), cs(params));
    run(|| Client::new(&b)?.forgot(&a, &p))
}

#[no_mangle]
pub extern "C" fn gynix_user(base: *const c_char, user: *const c_char, token: *const c_char, action: *const c_char, params: *const c_char) -> *mut c_char {
    let (b, u, t, a, p) = (cs(base), cs(user), cs(token), cs(action), cs(params));
    run(|| Client::new(&b)?.user_call(&a, &u, &t, &p))
}

#[no_mangle]
pub extern "C" fn gynix_admin(base: *const c_char, user: *const c_char, token: *const c_char, action: *const c_char, params: *const c_char) -> *mut c_char {
    let (b, u, t, a, p) = (cs(base), cs(user), cs(token), cs(action), cs(params));
    run(|| Client::new(&b)?.admin_call(&a, &u, &t, &p))
}

/// Chat stream: gọi `cb(text, ctx)` cho từng đoạn chữ (từ chính luồng đang gọi hàm này); trả JSON kết quả cuối.
#[no_mangle]
pub extern "C" fn gynix_chat_stream(base: *const c_char, user: *const c_char, token: *const c_char, model: *const c_char, messages: *const c_char, cb: DeltaCb, ctx: *mut c_void) -> *mut c_char {
    let (b, u, t, m, ms) = (cs(base), cs(user), cs(token), cs(model), cs(messages));
    run(|| {
        Client::new(&b)?.chat_stream(&u, &t, &m, &ms, |d| {
            if let (Some(f), Ok(c)) = (cb, CString::new(d)) { f(c.as_ptr(), ctx); }
        })
    })
}

#[no_mangle]
pub extern "C" fn gynix_sessions(base: *const c_char, user: *const c_char, token: *const c_char) -> *mut c_char {
    let (b, u, t) = (cs(base), cs(user), cs(token));
    run(|| Client::new(&b)?.sessions(&u, &t))
}

#[no_mangle]
pub extern "C" fn gynix_session_data(base: *const c_char, user: *const c_char, token: *const c_char, id: *const c_char) -> *mut c_char {
    let (b, u, t, i) = (cs(base), cs(user), cs(token), cs(id));
    run(|| Client::new(&b)?.session_data(&u, &t, &i))
}

#[no_mangle]
pub extern "C" fn gynix_save_session(base: *const c_char, user: *const c_char, token: *const c_char, id: *const c_char, title: *const c_char, starred: c_int, history: *const c_char) -> *mut c_char {
    let (b, u, t, i, ti, h) = (cs(base), cs(user), cs(token), cs(id), cs(title), cs(history));
    run(|| Client::new(&b)?.save_session(&u, &t, &i, &ti, starred != 0, &h))
}

#[no_mangle]
pub extern "C" fn gynix_delete_session(base: *const c_char, user: *const c_char, token: *const c_char, id: *const c_char) -> *mut c_char {
    let (b, u, t, i) = (cs(base), cs(user), cs(token), cs(id));
    run(|| Client::new(&b)?.delete_session(&u, &t, &i))
}

#[cfg(test)]
mod ffi_tests {
    use super::*;

    fn take(p: *mut c_char) -> Value {
        assert!(!p.is_null());
        let s = unsafe { CStr::from_ptr(p) }.to_string_lossy().into_owned();
        gynix_free(p);
        serde_json::from_str(&s).unwrap()
    }

    #[test]
    fn http_bi_chan_qua_c_abi() {
        let (b, u, p) = (CString::new("http://example.com").unwrap(), CString::new("a").unwrap(), CString::new("b").unwrap());
        let v = take(gynix_login(b.as_ptr(), u.as_ptr(), p.as_ptr()));
        assert_eq!(v["ok"], false);
    }

    #[test]
    fn con_tro_null_khong_gay_panic() {
        let v = take(gynix_login(std::ptr::null(), std::ptr::null(), std::ptr::null()));
        assert_eq!(v["ok"], false);
    }
}
