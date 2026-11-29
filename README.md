# GynixA.I Android

**Kotlin + Jetpack Compose** (giao diện) → **JNI** → **Rust** (`core-rs`: kiểm tra đầu vào, ép HTTPS, không theo redirect, chat stream) → API PHP trong `Website.zip`.

## Tính năng
- Đăng nhập / **đăng ký** (có điều khoản), phiên 30 ngày, nhiều thiết bị.
- **Chat chạy từng chữ (stream)**, markdown rút gọn, khối code có nút sao chép, thử lại khi lỗi.
- Lịch sử chat **đồng bộ với web** (mở lại, xóa, gắn sao).
- **Trang cá nhân**: ảnh đại diện, coin, thông báo, nhập key Pro, nâng cấp & nạp tiền (tạo đơn, hủy), API key cá nhân, đổi mật khẩu/email, đăng xuất mọi thiết bị, lịch sử coin.
- **Quản trị (admin)**: thống kê, người dùng (tìm, lọc, nâng/hạ gói, khóa/mở khóa, cộng/trừ ví, gắn cờ, gửi thông báo, xem hội thoại có lý do + nhật ký, xóa), duyệt đơn thanh toán, thông báo hệ thống (xóa theo nhóm), key dùng thử, **giá & coin**, **gói thanh toán (tạo/sửa/xóa)**, **cổng thanh toán (ngân hàng, ví, crypto, link; bí mật luôn được che)**, model AI (giá riêng, đổi nhóm, alias, đồng bộ OpenRouter), key nhà cung cấp, **API Developer** (cài đặt + key người dùng), **Team**, bật/tắt đăng ký, nhật ký quản trị.

## Bắt buộc trước khi dùng
Tải các file trong `Website.zip` → `api/` lên máy chủ (`appboot.php`, `stream_lib.php`, `usernew.php`, `userapi.php`, `adminapi.php`). Chi tiết: `API_APP_ANDROID.md` trong Website.zip. Zip Android này không chứa code website.

## Build APK
Đẩy nội dung thư mục này lên GitHub → tab Actions → "Build APK" → tải artifact `GynixA.I-apk`. Hoặc `./build-rust.sh` rồi mở bằng Android Studio.

## Kiểm thử đã chạy
- Rust: 23 test (đăng nhập/đăng ký, gọi user/admin, chống ghi đè thông tin xác thực, stream SSE, phiên hết hạn/bị khóa, đồng bộ lịch sử, chặn HTTP/URL xấu).
- API PHP (trong Website.zip): 101 test chạy trên MariaDB với đúng cấu trúc bảng thật.
- Kotlin: kiểm tra cú pháp bằng kotlinc; **chưa biên dịch đầy đủ** (không có Android SDK ở môi trường dựng) — lần build đầu trên GitHub có thể báo lỗi nhỏ.
