import Foundation

/// Sau khi phát hiện bản mới, người dùng có ngần này giây trước khi app TỰ mở trang cập nhật (3 phút).
let UPDATE_GRACE: TimeInterval = 180

/// Bản cập nhật mới nhất do máy chủ báo (app/update.php?platform=ios).
struct UpdateInfo: Equatable {
    let id: Int
    let name: String
    let code: Int
    let notes: String
    let size: Int64
    /// Đường dẫn tải tệp IPA trên chính máy chủ (có thể rỗng).
    let url: String
    /// Link App Store / TestFlight / itms-services (có thể rỗng).
    let storeUrl: String
}

/// Cập nhật ứng dụng iOS: hỏi máy chủ phiên bản mới nhất CỦA iOS (IPA/link không bao giờ áp cho Android và ngược lại).
/// iOS không cho app tự cài bản mới → app mở link cập nhật (App Store / TestFlight / OTA) hoặc link tải IPA để cài bằng Sideloadly / AltStore / TrollStore.
enum Updater {
    /// Mã build đang chạy (CFBundleVersion = CURRENT_PROJECT_VERSION trong ios/project.yml).
    static var currentCode: Int {
        Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "") ?? 0
    }

    /// .success(nil) = không có bản mới · .failure = lỗi mạng (KHÔNG được coi là "hết bản mới").
    static func check() async -> Result<UpdateInfo?, Error> {
        guard let u = URL(string: "\(SERVER)/app/update.php?platform=ios&code=\(currentCode)") else { return .success(nil) }
        var req = URLRequest(url: u)
        req.timeoutInterval = 12
        req.cachePolicy = .reloadIgnoringLocalCacheData
        req.setValue("GynixApp/\(currentCode) (iOS)", forHTTPHeaderField: "User-Agent")
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard (resp as? HTTPURLResponse)?.statusCode == 200,
                  let j = try JSONSerialization.jsonObject(with: data) as? JSON else { throw URLError(.badServerResponse) }
            guard j.b("ok"), j.b("update"), let l = j.o("latest") else { return .success(nil) }
            // chỉ tin tệp tải từ chính máy chủ; link cửa hàng chỉ nhận https:// hoặc itms-services://
            let url = l.s("url").hasPrefix(SERVER + "/") ? l.s("url") : ""
            let storeRaw = l.s("store_url")
            let store = (storeRaw.hasPrefix("https://") || storeRaw.hasPrefix("itms-services://")) ? storeRaw : ""
            if url.isEmpty && store.isEmpty { return .success(nil) }
            return .success(UpdateInfo(id: Int(l.d("id")), name: l.s("version_name"), code: Int(l.d("version_code")), notes: l.s("notes"),
                                       size: Int64(l.d("size")), url: url, storeUrl: store))
        } catch {
            return .failure(error)
        }
    }
}
