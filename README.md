# GynixA.I Android

Kiến trúc: **Kotlin + Jetpack Compose** (giao diện) → **JNI** → **Rust** (`core-rs`: kiểm tra đầu vào, ép HTTPS, không theo redirect) → backend PHP của bạn.
Đăng nhập bằng `api/user.php` (username + mật khẩu → `session_token`). Token lưu mã hóa bằng Android Keystore; **mật khẩu không được lưu**. `allowBackup=false`.
Đăng ký: tạm mở trang web `/register.php` (có Turnstile chống bot) trong trình duyệt.

## Đồng bộ với web
Lịch sử chat dùng chung với web qua `dongbo.php` có sẵn (bảng `app_sessions` + `app_chat_history`, cùng `session_token`): danh sách, mở lại, xóa, gắn sao. Không cần thêm file PHP cho phần này.

## Bước 1 — Máy chủ (bắt buộc)
App cần phần API phía website. Phần đó nằm trong file **Website.zip** (riêng): tải các file trong thư mục `api/` của nó lên máy chủ theo hướng dẫn `API_APP_ANDROID.md`. Zip Android này KHÔNG chứa code website.

## Bước 2 — Build APK
Đẩy dự án lên GitHub, tab Actions → "Build APK" → tải artifact. Hoặc chạy `./build-rust.sh` rồi mở bằng Android Studio.

## Kiểm thử đã chạy
- Rust: 17/17 test (đăng nhập, sai mật khẩu, token lạ, fallback `/api/`→`/API/`, phiên hết hạn, thiếu app.php, mất mạng, chặn HTTP/URL xấu, đồng bộ phiên qua dongbo.php).
- Đối chiếu SQL: mọi cột `app.php` dùng (`users`, `api_session_tokens`) đều có trong `yuqudbdb_gromapp.sql`.
- PHP: `php -l` sạch; chạy thử 8 tình huống với dữ liệu giả (token đúng/sai/hết hạn, tài khoản bị khóa, model trả phí, action lạ).
- Kotlin/Gradle **chưa biên dịch** trong môi trường này (không có Android SDK) — cần build 1 lần để xác nhận.
