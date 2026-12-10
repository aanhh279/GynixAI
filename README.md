# GynixA.I Android + iOS

**Kotlin + Jetpack Compose** (giao diện) → **JNI** → **Rust** (`core-rs`: kiểm tra đầu vào, ép HTTPS, không theo redirect, chat stream) → API PHP trong `Website.zip`.

## Tính năng
- Đăng nhập / **đăng ký** (có điều khoản), phiên 30 ngày, nhiều thiết bị.
- **Chat chạy từng chữ (stream)**, markdown rút gọn, khối code có nút sao chép, thử lại khi lỗi.
- Lịch sử chat **đồng bộ với web** (mở lại, xóa, gắn sao).
- **Trang cá nhân**: ảnh đại diện, coin, thông báo, nhập key Pro, nâng cấp & nạp tiền (tạo đơn, hủy), API key cá nhân, đổi mật khẩu/email, đăng xuất mọi thiết bị, lịch sử coin.
- **Quản trị (admin)**: thống kê, người dùng (tìm, lọc, nâng/hạ gói, khóa/mở khóa, cộng/trừ ví, gắn cờ, gửi thông báo, xem hội thoại có lý do + nhật ký, xóa), duyệt đơn thanh toán, thông báo hệ thống (xóa theo nhóm), key dùng thử, **giá & coin**, **gói thanh toán (tạo/sửa/xóa)**, **cổng thanh toán (ngân hàng, ví, crypto, link; bí mật luôn được che)**, model AI (giá riêng, đổi nhóm, alias, đồng bộ OpenRouter), key nhà cung cấp, **API Developer** (cài đặt + key người dùng), **Team**, bật/tắt đăng ký, nhật ký quản trị.

## Giao diện giống website (bản v2)
- Bảng màu **đen + đỏ** lấy nguyên từ CSS web (`--bg #050304`, `--acc #ff2d3d`…), có đủ 3 giao diện **Tối / Sáng / Hacker** (Cài đặt → Chung).
- Màn đăng nhập, sidebar (rộng 84%, nút "Đoạn chat mới" dạng viên thuốc, thẻ người dùng + menu), thanh trên (Nâng cấp, chuông), màn chào (lời chào + chip gợi ý + ô nhập ghim đáy), ô nhập một khung bo tròn với nút **Web** / **Đính kèm** / gửi tròn ↔ dừng, bong bóng tin nhắn bo 20, nút Sao chép / Chỉnh sửa / Tạo lại, khối code, bảng markdown, khung "Hết coin".
- Chức năng thêm cho khớp web: tìm web (DuckDuckGo, tự bật theo từ khóa), đính kèm tệp văn bản/code, Dừng, Chỉnh sửa, Tạo lại, Đổi tên / Ghim / Xuất / Xóa đoạn chat, tìm đoạn chat, Cài đặt 7 tab, chấm đỏ thông báo, avatar.
- Chưa có (cần API phía server): đăng nhập Discord, quên mật khẩu OTP trong app, công thức LaTeX.

## Bắt buộc trước khi dùng
Tải các file trong `Website.zip` → `api/` lên máy chủ (`appboot.php`, `stream_lib.php`, `usernew.php`, `userapi.php`, `adminapi.php`). Chi tiết: `API_APP_ANDROID.md` trong Website.zip. Zip Android này không chứa code website.

## Build APK
Đẩy nội dung thư mục này lên GitHub → tab Actions → "Build APK" → tải artifact `GynixA.I-apk`. Hoặc `./build-rust.sh` rồi mở bằng Android Studio.

## Kiểm thử đã chạy
- Rust: 23 test (đăng nhập/đăng ký, gọi user/admin, chống ghi đè thông tin xác thực, stream SSE, phiên hết hạn/bị khóa, đồng bộ lịch sử, chặn HTTP/URL xấu).
- API PHP (trong Website.zip): 101 test chạy trên MariaDB với đúng cấu trúc bảng thật.
- Kotlin: kiểm tra cú pháp bằng kotlinc; **chưa biên dịch đầy đủ** (không có Android SDK ở môi trường dựng) — lần build đầu trên GitHub có thể báo lỗi nhỏ.

## Bản v3 (Gemini 4 Hydrogen)
- Quản trị → **AI chính**: thêm nút **＋ Model Google FREE / PRO** (nhập ID model như `gemini-4-hydrogen`), key chính nhận cả `AIzaSy…` lẫn `AQ.…`.
- Server (Website v72): Pro dùng model PRO trước, hết lượt thì **tự rơi xuống model FREE dùng chung**; phản hồi/`done` có thêm trường `model` (alias model thực sự đã trả lời).
- Server bổ sung lệnh admin `teams` (màn Team trước đây gọi nhưng server chưa có).

## Bản v3.1
- Hiển thị số phiên bản trong app (Cài đặt → Ứng dụng và màn đăng nhập). Mỗi lần nâng cấp: tăng `versionName`/`versionCode` trong `app/build.gradle.kts`.
- Thông báo hiển thị Markdown (tiêu đề đậm, gạch đầu dòng, xuống dòng).
- Sửa lỗi biên dịch trùng chữ ký `setAvatar/setUnread/setAutoScroll/setShowTime`.

## Bản v3.2
- Mở lại app không còn phải chờ đồng bộ (cache-sync): danh sách đoạn chat, model, ảnh đại diện, số thông báo được lưu đệm (mã hóa) và hiện ngay; đồng bộ chạy nền, song song, không gọi trùng khi vừa mở app.

## Bản v3.3
- Ẩn nút chọn model trên thanh trên của màn chat (app dùng model chính do admin đặt trên server).

## Bản v3.4
- Quên mật khẩu ngay trong app (OTP 6 số gửi qua Gmail), không còn mở website. Server: `api/usernew.php` + `api/app_forgot.php`; Rust: `RustCore.forgot` (chỉ 4 action OTP).

## Bản v3.5 — Gửi ảnh
- Nút **Ảnh** (cạnh Web / Đính kèm) mở bộ chọn ảnh hệ thống (không cần cấp quyền), chọn tối đa 4 ảnh; ảnh cũng được nhận qua nút Đính kèm.
- Ảnh được thu nhỏ (cạnh dài ≤ 1280px), xoay đúng chiều, nén JPEG rồi hiện ảnh xem trước trong ô nhập (có nút ✕ để bỏ) và trong bong bóng chat.
- Gửi dạng `content` = mảng `[{type:"text"},{type:"image_url", image_url:{url:"data:image/jpeg;base64,…"}}]` (chuẩn OpenAI/Gemini-compat) — chỉ **data URI**, không nhận link ảnh từ xa. Lõi Rust kiểm tra: ≤ 4 ảnh, ≤ 1.000.000 ký tự base64/ảnh, body ≤ 4 MB, chỉ role user mang ảnh (thêm test `image_messages_validation`).
- Ảnh chỉ giữ trong RAM: mở lại app/đoạn chat cũ chỉ còn chip "🖼️ tên ảnh".
- **Cần server hỗ trợ**: `stream_lib.php` phải nhận `messages[].content` dạng mảng và chuyển tiếp cho model có vision; nếu server chỉ nhận chuỗi thì ảnh sẽ bị bỏ qua hoặc báo lỗi.

## Bản v3.6 — Team One Bro
- Trang cá nhân: thẻ **Team One Bro** (chủ team thấy thanh % slot đã dùng + số thành viên/slot, thành viên thấy hạn team) và mục menu **Team One Bro**.
- Màn **Team**: chủ team xem slot còn trống, hạn team, danh sách thành viên, thêm/xóa thành viên; thành viên có nút Rời team; người chưa có team thấy nút Mua gói Team.
- **Cần cập nhật server**: ghi đè `api/userapi.php` (thêm action `team`, `team_add`, `team_remove`, `team_leave`).

## Bản v3.7 — Link mời Team One Bro
- Chủ team không nhập username nữa: bấm **Tạo link mời** → sao chép / chia sẻ link. Ai mở link (đã đăng nhập) và bấm **Tham gia** sẽ được cấp Pro đến hết hạn team. Link dùng được 7 ngày, tối đa bằng số slot; **Tạo link mới** làm link cũ hết hiệu lực, **Thu hồi** để tắt link.
- Tham gia bằng POST + CSRF (không phải GET) nên bot xem trước link của Telegram/Zalo không chiếm slot.
- **Cần cập nhật server**: thêm `join.php` (thư mục gốc, cạnh `profile.php`) và ghi đè `profile.php`, `api/billing.php`, `api/userapi.php`. Bảng `team_invites` tự tạo.

## Bản v3.8 — AI đọc ảnh, tạo ảnh, hiện ảnh từ máy chủ
- **AI đọc được ảnh**: trước đây server làm sạch `messages` chỉ giữ chữ nên ảnh bị bỏ (AI trả lời như không thấy gì). Nay server giữ ảnh data-URI (tối đa 4) và chuyển cho Gemini (`inline_data`) / OpenAI-compatible (`image_url`); model chữ thuần (DeepSeek, Groq) thì AI được báo là không đọc được ảnh. Hỏi tiếp về ảnh trước đó vẫn được (gửi lại tối đa 4 ảnh mới nhất trong ngữ cảnh). Giới hạn body server nâng 2 MB → 6 MB (4 ảnh ~2,8 MB từng bị chặn).
- **Tạo ảnh AI**: viết "vẽ con mèo", "tạo ảnh ..." → server nhận diện (luật như web + AI chính viết prompt tiếng Anh), **tải ảnh từ Pollinations về server** (`image/animation/`) rồi app hiện ảnh từ server; có nút **Tải về** (xem toàn màn hình, lưu về máy) và **Tạo lại**. Lưu vào lịch sử cùng định dạng web (`isImage/imageUrl/imageDesc`) nên web và app thấy cùng ảnh.
- **Hiện ảnh từ server**: ảnh AI tạo, ảnh người dùng đã gửi (lưu ở `image/chat/`, `metadata.imageUrls` như web), ảnh trong lịch sử gửi từ web, và `![mô tả](đường-dẫn)` trong câu trả lời. Chỉ tải qua HTTPS từ máy chủ GynixA.I / Pollinations; có cache RAM 24 MB.
- **Mở lại app vào đúng đoạn chat đang xem** (lưu khi rời app; nếu bản lưu cục bộ mất thì tự tải lại đoạn đó từ server).
- **Màn quản trị/hồ sơ không tải lại từ đầu**: quay lại màn cũ hiện ngay dữ liệu đã có (làm mới ngầm), giữ vị trí cuộn; danh sách người dùng giữ nguyên ô tìm, bộ lọc, trang đã tải khi mở chi tiết rồi quay lại.
- **Cần cập nhật server**: thêm `api/app_image.php`; ghi đè `api/provider_db.php`, `api/stream_lib.php`, `api/userapi.php`, `api/appboot.php`. Thư mục `image/animation/` và `image/chat/` phải ghi được (chmod 755/775).

## Bản v3.9 — Nạp thẻ cào ngay trong app
- Màn **Nâng cấp & thanh toán** có nút **💳 Nạp bằng thẻ cào** (hiện khi admin đã bật cổng thẻ cào): chọn nhà mạng + mệnh giá, nhập seri + mã thẻ → app gửi lên server, server gửi cho cổng đổi thẻ, app tự theo dõi kết quả (4 giây/lần) và báo số tiền đã cộng vào ví. Không mở link.
- Server dùng API đổi thẻ chuẩn "chargingws/v2" (thesieure.com, doithe1s, gachthe1s, cardvip... cùng kiểu). Cấu hình ở Admin → Thanh toán → cổng loại **Thẻ cào**: địa chỉ API, Partner ID, Partner Key, % giá trị thẻ cộng vào ví (mặc định 80), % còn lại khi thẻ sai mệnh giá (mặc định 50). Callback khai báo ở nhà cung cấp: `https://<domain>/pay/card.php`.
- An toàn: mã thẻ lưu mã hóa và xóa ngay khi có kết quả; tiền chỉ cộng đúng 1 lần (dù callback và app tra cứu cùng lúc); 8 lần gửi thẻ/giờ/người; chặn gửi trùng seri; đơn thẻ đang chờ không hủy được.
- Sửa luôn: hộp thông tin thanh toán chuyển khoản trước đây KHÔNG hiện số tài khoản/nội dung (bỏ qua mảng `lines`) — nay hiện đủ, chạm để sao chép và hiện mã QR. Admin app thêm/sửa cổng thanh toán được (server trả `kinds`).
- **Cập nhật server**: thêm `api/card.php`, `pay/card.php`; ghi đè `api/billing.php`, `api/userapi.php`, `api/adminapi.php`, `admin_billing_tabs.php`. Lần đầu có người mở màn thanh toán, server tự tạo bảng `pay_cards`, nâng cột `pay_methods.kind` và tạo sẵn cổng "Nạp thẻ cào" (đang tắt).

## Bản v3.9.1 — đổi liên kết
- Link Discord: https://discord.gg/mM9Aj9FdNQ (app + web: chat.php, index.php, profile.php, terms.php, me/help.php).
- Tải ứng dụng Windows: https://gromapp.x10.mx/free/download (thay https://gitoder.x10.mx) — ở app (menu + Cài đặt) và web (DOWNLOAD_URL trong chat.php, index.php).

## Bản v3.10 — Prompt riêng theo model
- Mỗi model có thể có prompt riêng ở `prompt/<tên>.txt` (Gemini 4 Hydrogen → `prompt/hydrogen.txt`); có file thì model CHỈ dùng file đó thay `sys.txt`, không có thì dùng `sys.txt`. App Android dùng đúng model người dùng chọn; web dùng đúng model đang trả lời, kể cả khi rơi xuống model dự phòng.
- Admin app → **Prompt theo model**: xem danh sách model (có file riêng hay dùng sys.txt), tạo / sửa / xóa prompt ngay trên điện thoại, có hiệu lực ngay. Server chỉ cho ghi file có tên thuộc một model thật, tối đa 100.000 ký tự, ghi nhật ký quản trị (chỉ tên file + kích thước, không ghi nội dung).
- **Cập nhật server**: ghi đè `api/sysprompt.php`, `api/userapi.php`, `api/adminapi.php`, `api/modell/modellgg.php`, `chat.php`; thư mục `prompt/` phải ghi được (chmod 755/775).

## Bản v3.11 — Tự viết tiếp, không còn "đột tử" khi viết code; cuộn tự do khi đang viết
- **Tự viết tiếp**: khi câu trả lời dừng giữa chừng (hết token đầu ra — Gemini tính cả token "suy nghĩ" — hoặc luồng bị cắt do timeout / mất mạng), **máy chủ tự gọi lại** để model viết tiếp đúng chỗ dừng (tối đa 5 lần), người dùng không phải gõ gì. Chỗ ghép được làm sạch: bỏ phần model lặp lại, bỏ dòng mở lại khối code (```), không nhân đôi thụt lề — code liền mạch, không vỡ định dạng.
- **App tự nối lại khi mất mạng**: nếu luồng đứt, app gửi lại phần đã nhận kèm dấu `[[TIẾP TỤC]]` (tối đa 3 lần), chữ mới nối vào cùng tin nhắn. Coin tính cộng dồn các lần gọi.
- **Sửa lỗi cuộn**: trước đây cứ mỗi ~30 ký tự mới app lại ép cuộn về đầu tin nhắn đang viết nên không kéo lên/xuống xem code được. Nay chỉ tự theo dõi khi bạn đang ở cuối; chạm kéo là dừng theo dõi, kéo xuống cuối (hoặc bấm **↓ Xuống cuối**, hoặc gửi tin mới) thì theo dõi lại.
- Web (chat.php) cũng tự viết tiếp khi Gemini dừng vì hết token.
- **Cập nhật server**: thêm `api/autocont.php`; ghi đè `api/stream_lib.php`, `api/userapi.php`, `api/modell/modellgg.php`.

## Bản v3.11.1 — Sửa lỗi văng app khi mở Admin → Prompt theo model
- Nguyên nhân: màn này liệt kê MỌI model trong hệ thống (đồng bộ OpenRouter có thể ra hàng trăm) trong một danh sách không phân trang → tải lâu và app bị đóng ngay khi vẽ xong.
- Nay: máy chủ chỉ trả từng trang 40 model, có ô **Tìm model**, bộ lọc **Đang bật / Có prompt riêng / Tất cả** và nút **Xem thêm**.
- **Cập nhật server**: ghi đè `api/adminapi.php`.

## Bản v3.12 — Tìm kiếm web hoạt động thật (web + app)
- Nguyên nhân cũ: cả web và app tự "cào" `html.duckduckgo.com`; DuckDuckGo hay chặn IP máy chủ/điện thoại và trả trang kiểm tra bot (không có kết quả) nên nút Web bật lên mà chẳng tìm được gì, cũng không báo lỗi.
- Nay tìm ở **máy chủ** (`api/websearch.php`): ① Google Search qua Gemini (dùng chính key Google đã có, trả bản tóm tắt + nguồn) → ② DuckDuckGo (html rồi lite, nhận diện trang chặn bot) → ③ Wikipedia. Cache 10 phút; web 15 lần/phút, app 15 lần/phút/người.
- AI được yêu cầu liệt kê **nguồn** cuối câu trả lời (link bấm được). Khi không tìm được gì, app/web báo rõ "Không tìm được kết quả trên web" thay vì im lặng.
- **Cập nhật server**: thêm `api/websearch.php`; ghi đè `api/userapi.php`, `chat.php`.

## Bản v3.13 — AI tự quyết tìm web (không cần bấm nút)
- Mọi câu hỏi đều được kiểm tra: **luật nhanh ở máy chủ** (`grom_ws_stage`) → *chắc chắn cần* (tin tức, giá vàng/xăng/ngoại tệ, thời tiết, kết quả trận đấu, "hôm nay / mới nhất / 2026"...) thì tìm luôn; *chắc chắn không cần* (chào hỏi, viết/sửa code, dịch, toán, câu quá ngắn, dán code) thì bỏ qua; *chưa rõ* thì **Gemini tự quyết** ngay trong lần gọi Google Search (trả NO_SEARCH hoặc không dùng công cụ tìm = không cần). Chỉ câu "chưa rõ" mới tốn thêm một lượt gọi.
- Nút **Web** nay nghĩa là *luôn tìm* (bỏ qua bước quyết định). Cài đặt → Cá nhân hóa có công tắc **AI tự tìm web** (mặc định bật) và **Luôn tìm web**.
- Web (chat.php) làm y hệt; câu AI quyết định không cần tìm thì không hiện báo lỗi.
- **Cập nhật server**: ghi đè `api/websearch.php`, `api/userapi.php`, `chat.php`.

## Bản v3.17 — Chỉ còn 1 nút Đăng xuất (có hỏi xác nhận)
- Android + iOS: bỏ nút Đăng xuất ở Trang cá nhân (và dòng "Đăng xuất khỏi thiết bị này" trong Cài đặt → Bảo mật); chỉ còn nút ở menu thẻ người dùng của sidebar, bấm sẽ hỏi "Bạn có chắc muốn đăng xuất?" một lần rồi mới đăng xuất. "Đăng xuất mọi thiết bị" vẫn ở Bảo mật (đã có hỏi xác nhận).
- iOS: chuông thông báo / nút Nâng cấp / Quản trị mở thẳng đúng màn thay vì đi qua Trang cá nhân.

## Bản v3.16 — iOS: thêm icon ứng dụng
- Icon iOS (`ios/GynixAI/Assets.xcassets/AppIcon.appiconset`, 1024×1024) lấy từ logo Android, khai báo bằng `ASSETCATALOG_COMPILER_APPICON_NAME` trong `ios/project.yml`.

## Bản v3.15 — iOS: sidebar trượt như Android
- Sidebar bên trái: bấm ☰ hoặc vuốt từ mép trái để mở; chạm nền tối hoặc vuốt trái để đóng. Có Đoạn chat mới, tìm kiếm, lịch sử nhóm ĐÃ GHIM / HÔM NAY / HÔM QUA / TRƯỚC ĐÓ, nút ⋯ (đổi tên, ghim, xuất, xóa) và thẻ người dùng (Hồ sơ, Cài đặt, Nâng cấp Pro, Tải app Windows, Discord, Quản trị Admin, Đăng xuất).
- Thanh trên: ☰ · tên đoạn chat · nút Nâng cấp (chưa Pro) · chuông thông báo.

## Bản v3.14 — iOS đầy đủ tính năng (IPA)
- Thư mục `ios/`: app **SwiftUI** (iOS 16+) dùng **chung lõi Rust** `core-rs` qua cầu nối C (`core-rs/src/ffi.rs`, `ios/GynixAI/gynix_core.h`). Android không đổi code (chỉ tăng số phiên bản cho khớp).
- **Chat**: stream + tự nối lại khi đứt mạng, markdown + khối code, gửi ảnh (tối đa 4) và tệp văn bản/code, AI tự nhận diện yêu cầu tạo ảnh, tìm web (nút 🌐 + AI tự quyết), sửa tin nhắn, tạo lại câu trả lời, nút Dừng, chặn khi hết coin kèm đếm ngược.
- **Đoạn chat**: đồng bộ với web, ghim / đổi tên / xuất & chia sẻ / xóa (giữ lâu hoặc vuốt).
- **Tài khoản**: đăng nhập / đăng ký (Keychain), quên mật khẩu bằng mã Gmail, ảnh đại diện, thông báo, nhập key Pro, nâng cấp Pro & nạp ví (đơn hàng, QR, link), nạp thẻ cào, Team One Bro (mời / xóa / rời), lịch sử coin, API key cá nhân, đổi mật khẩu / email, đăng xuất mọi thiết bị.
- **Quản trị** (tài khoản admin): bảng điều khiển, người dùng (khóa, nâng gói, ví, cờ, xem hội thoại…), đơn thanh toán, thông báo, key dùng thử, giá & coin, gói, cổng thanh toán, AI chính, model AI, prompt theo model, key nhà cung cấp, API developer, team, cài đặt, nhật ký.
- Khác Android: tìm web chỉ qua máy chủ (không có DuckDuckGo dự phòng từ điện thoại); chưa có hiển thị giờ từng tin nhắn.
- Build: Actions → **Build IPA** (macOS runner, Xcode, XcodeGen) → artifact `GynixA.I-ipa` (`GynixAI-unsigned.ipa`, **chưa ký**; ký khi cài bằng Sideloadly / AltStore / TrollStore). Mỗi lần nâng cấp: tăng `MARKETING_VERSION` + `CURRENT_PROJECT_VERSION` trong `ios/project.yml` cùng với `versionName`/`versionCode` Android.
- Swift vẫn được biên dịch hoàn toàn trên GitHub (môi trường dựng không có Xcode): nếu build báo lỗi, gửi log lại để sửa.

## Bản v3.18 — Android + iOS: quản lý phiên bản, khóa màn hình cập nhật
- **Admin → Quản trị → 📦 Phiên bản ứng dụng** (cả Android lẫn iOS): chọn tab **iOS** hoặc **Android**, tải lên **IPA / APK** (chọn tệp trong máy) hoặc thêm **link App Store / TestFlight / itms-services** cho iOS. Tải lên theo từng mảnh 384 KB. Máy chủ tự đọc mã/tên/gói từ APK; bản có **mã phiên bản cao nhất** của từng nền tảng tự thành MỚI NHẤT. Bảng SQL `app_version_upload`, điểm kiểm tra chung `https://gromapp.x10.mx/app/update.php`.
- **Người dùng**: có bản mới → app bị **khóa bằng màn hình cập nhật** (kiểm tra mỗi 30 giây khi đang mở + mỗi lần mở lại); **3 phút** sau không bấm thì app **tự cập nhật** (đếm ngược không reset khi tắt/mở lại).
  - Android: tự tải APK (kiểm tra SHA-256) và mở trình cài đặt hệ thống (người dùng bấm "Cài đặt" một lần).
  - iOS: tự mở link cập nhật (App Store / TestFlight / OTA) hoặc link tải IPA — iOS không cho app tự cài bản mới.
  - **Tách nền tảng**: Android chỉ hỏi `platform=android` nên chỉ nhận APK; iOS chỉ hỏi `platform=ios` nên chỉ nhận bản iOS, và ngược lại.
- iOS mới (đã có ở Android): **mở lại app vào đúng đoạn chat đang xem**; **cuộn tự do khi AI đang viết** (chạm kéo là dừng tự cuộn, có nút ↓ Xuống cuối); **màn quản trị hiện ngay dữ liệu cũ khi quay lại, cập nhật ngầm** (bộ nhớ đệm RAM, xóa khi đăng xuất).
- Android: khóa ký cố định qua GitHub Secrets (xem `gynix_signing.zip` / `HUONG_DAN_KHOA_KY.txt`) — bắt buộc để cập nhật đè được; lần đầu đổi khóa phải gỡ app cũ.
- Phiên bản: Android `3.18` (code 21) · iOS `3.18` (build 21). Mỗi lần phát hành nhớ tăng cả `app/build.gradle.kts` lẫn `ios/project.yml`; mã phải LỚN HƠN bản đang là mới nhất trên máy chủ.
- **Server**: dùng gói `Website.zip` bản có `app/update.php`, `api/appver.php`, `api/adminapi.php` (không đổi so với lần trước).
- Swift vẫn được biên dịch hoàn toàn trên GitHub (môi trường dựng không có Xcode): nếu **Build IPA** báo lỗi, gửi log lại để sửa.

