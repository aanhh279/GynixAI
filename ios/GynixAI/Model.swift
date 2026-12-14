import SwiftUI
import UIKit

let SERVER = "https://gromapp.x10.mx"
/// Phải trùng với GROM_CONT_MARK ở api/autocont.php (cùng giá trị bản Android).
let CONT_MARK = "[[TIẾP TỤC]]"
private let AUTH_FAIL: Set<String> = ["invalid_session", "account_banned", "account_disabled"]

struct FileRef: Equatable {
    let name: String
    let ext: String
}

/// Tệp đính kèm trong ô nhập: ảnh (ext = "img", img = data URI) hoặc tệp văn bản (data = nội dung).
struct Attach: Identifiable, Equatable {
    let id = UUID()
    let name: String
    let ext: String
    let data: String
    let img: String?
}

struct Msg: Identifiable, Equatable {
    var id = UUID()
    var role: String
    var text: String
    var isError = false
    var coins: Double = -1
    var time = Date()
    /// Nội dung gửi cho AI (kèm kết quả tìm web + file) — chỉ giữ trong RAM để "Thử lại" / "Tạo lại" không tìm web lần nữa.
    var apiText: String? = nil
    var files: [FileRef] = []
    /// Ảnh người dùng vừa gửi (data URI, còn trong RAM).
    var images: [String] = []
    /// Ảnh người dùng đã gửi, lưu trên máy chủ (/image/chat/...).
    var imageUrls: [String] = []
    /// Ảnh AI tạo ra.
    var genUrl: String? = nil
    var genDesc = ""
}

struct Conv: Identifiable, Equatable {
    let id: String
    var title: String
    var starred: Bool
    var count: Int
    /// Thời điểm cập nhật (ms từ epoch) — để nhóm HÔM NAY / HÔM QUA / TRƯỚC ĐÓ như web.
    var ts: Double = 0
}

struct ModelItem: Identifiable, Equatable {
    let id: String
    let name: String
    let available: Bool
    let isDefault: Bool
}

final class StreamBuffer {
    private var s = ""
    private var pending = false
    private let l = NSLock()
    var value: String { l.lock(); defer { l.unlock() }; return s }
    func set(_ v: String) { l.lock(); s = v; l.unlock() }
    /// true = người gọi cần lên lịch cập nhật UI
    func append(_ d: String) -> Bool {
        l.lock(); defer { l.unlock() }
        s += d
        if pending { return false }
        pending = true
        return true
    }
    func flushed() { l.lock(); pending = false; l.unlock() }
}

enum WebSearch {
    /// Câu quá ngắn / dán code → chắc chắn không cần tìm web, khỏi gọi máy chủ.
    static func obviouslyNo(_ text: String) -> Bool {
        text.trimmed.count < 8 || text.contains("```")
    }
}

private func unesc(_ s: String) -> String {
    s.replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&gt;", with: ">")
        .replacingOccurrences(of: "&quot;", with: "\"").replacingOccurrences(of: "&#039;", with: "'")
        .replacingOccurrences(of: "&amp;", with: "&")
}

private func parseIso(_ s: String) -> Date {
    let f = ISO8601DateFormatter()
    f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
    if let d = f.date(from: s) { return d }
    f.formatOptions = [.withInternetDateTime]
    return f.date(from: s) ?? Date()
}

/// "2026-12-09T10:00:00+07:00" hoặc "2026-12-09 10:00:00" (giờ máy) → ms từ epoch; lỗi → 0.
private func parseTs(_ s: String) -> Double {
    let t = s.trimmed
    if t.isEmpty { return 0 }
    let f = ISO8601DateFormatter()
    f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
    if let d = f.date(from: t) { return d.timeIntervalSince1970 * 1000 }
    f.formatOptions = [.withInternetDateTime]
    if let d = f.date(from: t) { return d.timeIntervalSince1970 * 1000 }
    let df = DateFormatter()
    df.locale = Locale(identifier: "en_US_POSIX")
    df.dateFormat = "yyyy-MM-dd HH:mm:ss"
    if let d = df.date(from: t.replacingOccurrences(of: "T", with: " ")) { return d.timeIntervalSince1970 * 1000 }
    return 0
}

private let imageWords = try? NSRegularExpression(pattern: "ảnh|hình|tranh|vẽ|logo|poster|wallpaper|avatar|banner|icon|sticker|meme|picture|image|photo|draw|paint|illustration", options: .caseInsensitive)

/// Câu có vẻ xin tạo ảnh? (lọc nhanh trên máy; máy chủ mới quyết định cuối cùng)
private func mightWantImage(_ t: String) -> Bool {
    let n = t.count
    guard n >= 3, n <= 1200, !t.contains("```") else { return false }
    return imageWords?.firstMatch(in: t, options: [], range: NSRange(t.startIndex..., in: t)) != nil
}

@MainActor
final class AppModel: ObservableObject {
    @Published var loggedIn = false
    @Published var username = ""
    @Published var info: JSON?
    @Published var busy = false
    @Published var error: String?
    @Published var toast: String?
    @Published var models: [ModelItem] = []
    @Published var model = ""
    @Published var convs: [Conv] = []
    @Published var messages: [Msg] = []
    /// Đoạn chat đang mở — lưu lại để mở app lần sau vào đúng đoạn đó (không rơi về màn chào).
    @Published var currentId = "" { didSet { UserDefaults.standard.set(currentId, forKey: "curconv") } }
    @Published var sending = false
    @Published var streamText = ""
    @Published var draft = ""
    @Published var loaderLabel = ""
    @Published var attachments: [Attach] = []
    @Published var editingIndex: Int?
    @Published var unread = 0
    @Published var convsLoading = false
    @Published var avatar: String?
    @Published var team: JSON?

    // MARK: Code AI / GitHub workspace
    @Published var codeAiConfigured = false
    @Published var codeAiConnections: [JSON] = []
    @Published var codeAiRepositories: [JSON] = []
    @Published var codeAiTree: [JSON] = []
    @Published var codeAiRuns: [JSON] = []
    @Published var codeAiBusy = false
    @Published var codeAiMessage = ""
    var codeAiConnection: JSON? { codeAiConnections.first }
    @Published var adminTarget = ""
    /// Các màn khác (vd: hết coin) yêu cầu mở cửa sổ Hồ sơ.
    @Published var wantProfile = false
    @Published var adminChatRows: [JSON] = []
    /// Nút Web = LUÔN tìm web (mode "force").
    @Published var webSearch: Bool { didSet { UserDefaults.standard.set(webSearch, forKey: "web") } }
    /// AI tự quyết có cần tìm web không (mặc định bật; máy chủ trả skipped=true khi không cần).
    @Published var autoWeb: Bool { didSet { UserDefaults.standard.set(autoWeb, forKey: "autoweb") } }
    @Published var themeKey: String { didSet { UserDefaults.standard.set(themeKey, forKey: "theme") } }
    @Published var ctxCount: Int { didSet { UserDefaults.standard.set(ctxCount, forKey: "ctx") } }
    @Published var autoScroll: Bool { didSet { UserDefaults.standard.set(autoScroll, forKey: "autoscroll") } }

    // MARK: cập nhật ứng dụng / tải phiên bản lên
    /// Có bản mới hơn → app bị KHÓA bằng màn hình cập nhật.
    @Published var update: UpdateInfo?
    @Published var updateDeadline = Date.distantFuture
    @Published var updateOpened = false
    @Published var updateMsg = ""
    @Published var uploading = false
    @Published var uploadProgress = 0.0
    @Published var uploadStatus = ""
    var appActive = false
    private var updateAutoFor = 0

    private var token = ""
    private var reqId = 0
    var infoAt = Date.distantPast
    private var editBackup: [Msg]?
    private var pendingFiles: [Attach] = []

    var pal: Pal { Pal.of(themeKey) }
    var version: String { Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "" }
    var isPro: Bool { info?.b("is_pro") ?? false }
    var isAdmin: Bool { info?.b("is_admin") ?? false }

    /// Hết coin (giống Android: Pro thì không chặn).
    var depleted: Bool {
        if isPro { return false }
        guard let c = info?.o("coins") else { return false }
        if c.b("unlimited") { return false }
        let lim = c.d("tokens_limit")
        return lim > 0 && c.d("tokens_used") >= lim
    }
    var coinsLimit: Int { Int(info?.o("coins")?.d("tokens_limit") ?? 0) }

    func coinsResetLeft() -> Int {
        guard let c = info?.o("coins"), c["coins_reset_in_sec"] != nil, !(c["coins_reset_in_sec"] is NSNull) else { return 0 }
        return max(0, Int(c.d("coins_reset_in_sec") - Date().timeIntervalSince(infoAt)))
    }

    init() {
        let d = UserDefaults.standard
        themeKey = d.string(forKey: "theme") ?? "dark"
        let c = d.integer(forKey: "ctx")
        ctxCount = c == 0 ? 30 : min(50, max(5, c))
        autoScroll = d.object(forKey: "autoscroll") as? Bool ?? true
        webSearch = d.object(forKey: "web") as? Bool ?? false
        autoWeb = d.object(forKey: "autoweb") as? Bool ?? true
        model = d.string(forKey: "model") ?? ""
        username = Keychain.get("user")
        token = Keychain.get("token")
        if !username.isEmpty && !token.isEmpty {
            loggedIn = true
            Task { await bootstrap() }
        }
        // kiểm tra phiên bản mới mỗi 30 giây khi app đang mở (và mỗi lần mở lại — xem GynixApp)
        Task { [weak self] in
            while !Task.isCancelled {
                if let s = self, s.appActive { await s.checkUpdate() }
                try? await Task.sleep(nanoseconds: 30_000_000_000)
                if self == nil { return }
            }
        }
    }

    // MARK: gọi lõi Rust (luồng nền) — phiên hết hạn / bị khóa → tự đăng xuất
    private func call(_ f: @escaping () -> JSON) async -> JSON {
        let r = await Task.detached(priority: .userInitiated) { f() }.value
        if !r.b("ok"), AUTH_FAIL.contains(r.s("code")) {
            let m = r.s("message")
            clearSession()
            error = m.isEmpty ? "Phiên đăng nhập đã kết thúc" : m
        }
        return r
    }

    func api(_ action: String, _ params: JSON = [:]) async -> JSON {
        let (u, t, p) = (username, token, jsonString(params))
        return await call { Core.user(SERVER, u, t, action, p) }
    }

    /// Mọi tham số của thao tác admin nằm trong "params" (cùng tên trường như form web).
    func adminApi(_ action: String, _ params: JSON = [:]) async -> JSON {
        let (u, t, p) = (username, token, jsonString(["params": params]))
        return await call { Core.admin(SERVER, u, t, action, p) }
    }

    /// Quên mật khẩu (chưa đăng nhập).
    func forgot(_ action: String, _ params: JSON) async -> JSON {
        let p = jsonString(params)
        return await Task.detached { Core.forgot(SERVER, action, p) }.value
    }

    func say(_ m: String) {
        guard !m.isEmpty else { return }
        toast = m
        Task { try? await Task.sleep(nanoseconds: 2_500_000_000); if toast == m { toast = nil } }
    }

    /// Gọi 1 thao tác, báo kết quả bằng toast, rồi chạy onOk khi thành công.
    func run(_ f: @escaping () async -> JSON, onOk: @escaping (JSON) -> Void = { _ in }) {
        Task {
            let r = await f()
            if r.b("ok") { say(r.s("message")); onOk(r) }
            else { let m = r.s("message"); say(m.isEmpty ? "Có lỗi xảy ra" : m) }
        }
    }
    func act(_ action: String, _ params: JSON = [:], ok: @escaping (JSON) -> Void = { _ in }) {
        run({ await self.api(action, params) }, onOk: ok)
    }
    func adm(_ action: String, _ params: JSON = [:], ok: @escaping (JSON) -> Void = { _ in }) {
        run({ await self.adminApi(action, params) }, onOk: ok)
    }

    // MARK: Code AI / GitHub
    func refreshCodeAiStatus() async {
        let r = await api("codeai_status")
        if r.b("ok") {
            codeAiConfigured = r.b("configured")
            codeAiConnections = r.a("connections")
            codeAiMessage = ""
            if codeAiConnection != nil { await refreshCodeAiRepositories() }
        } else {
            codeAiMessage = r.s("message").isEmpty ? "Không tải được trạng thái GitHub." : r.s("message")
        }
    }

    func startCodeAiGitHubInstall() async -> URL? {
        codeAiBusy = true
        let r = await api("codeai_install_start")
        codeAiBusy = false
        guard r.b("ok"), let url = URL(string: r.s("install_url")),
              url.scheme == "https", url.host == "github.com", url.path.hasPrefix("/apps/") else {
            codeAiMessage = r.s("message").isEmpty ? "GitHub App chưa được cấu hình trên máy chủ." : r.s("message")
            return nil
        }
        return url
    }

    func refreshCodeAiRepositories() async {
        guard let conn = codeAiConnection else { return }
        codeAiBusy = true
        let r = await api("codeai_repositories", ["connection_id": conn["id"] ?? 0])
        codeAiBusy = false
        if r.b("ok") { codeAiRepositories = r.a("repositories") }
        else { codeAiMessage = r.s("message").isEmpty ? "Không tải được repository." : r.s("message") }
    }

    func selectCodeAiRepository(_ fullName: String) {
        guard let conn = codeAiConnection else { return }
        Task {
            codeAiBusy = true
            let r = await api("codeai_select_repo", [
                "connection_id": conn["id"] ?? 0,
                "repo_full_name": fullName
            ])
            codeAiBusy = false
            if r.b("ok") {
                codeAiMessage = "Đã chọn repository " + fullName
                await refreshCodeAiStatus()
            } else {
                codeAiMessage = r.s("message").isEmpty ? "Không chọn được repository." : r.s("message")
            }
        }
    }

    func disconnectCodeAiGitHub() {
        guard let conn = codeAiConnection else { return }
        Task {
            codeAiBusy = true
            let r = await api("codeai_disconnect", ["connection_id": conn["id"] ?? 0])
            codeAiBusy = false
            if r.b("ok") {
                codeAiConnections = []
                codeAiRepositories = []
                codeAiTree = []
                codeAiMessage = r.s("message")
            } else {
                codeAiMessage = r.s("message").isEmpty ? "Không ngắt kết nối được." : r.s("message")
            }
        }
    }

    func refreshCodeAiTree() async {
        guard let conn = codeAiConnection, !(conn.s("selected_repo_full_name").isEmpty) else { return }
        codeAiBusy = true
        let r = await api("codeai_tree", ["connection_id": conn["id"] ?? 0])
        codeAiBusy = false
        if r.b("ok") { codeAiTree = r.a("tree") }
        else { codeAiMessage = r.s("message").isEmpty ? "Không tải được cây thư mục." : r.s("message") }
    }

    func refreshCodeAiRuns() async {
        guard let conn = codeAiConnection, !(conn.s("selected_repo_full_name").isEmpty) else { return }
        codeAiBusy = true
        let r = await api("codeai_runs", ["connection_id": conn["id"] ?? 0])
        codeAiBusy = false
        if r.b("ok") { codeAiRuns = r.a("runs") }
        else { codeAiMessage = r.s("message").isEmpty ? "Không tải được lịch sử Actions." : r.s("message") }
    }

    // MARK: cập nhật ứng dụng
    /// App vừa mở / vào foreground: bật vòng kiểm tra phiên bản và kiểm tra ngay.
    func activate() async {
        appActive = true
        await checkUpdate()
    }

    /// Hỏi máy chủ có bản iOS mới không (app/update.php). Lỗi mạng → giữ nguyên trạng thái hiện tại.
    func checkUpdate() async {
        guard case .success(let info) = await Updater.check() else { return }
        guard let r = info else { update = nil; updateOpened = false; return }      // không còn bản mới → mở khóa
        if update?.code != r.code {
            let d = UserDefaults.standard
            if d.integer(forKey: "upd_seen_code") != r.code {
                d.set(r.code, forKey: "upd_seen_code"); d.set(Date().timeIntervalSince1970, forKey: "upd_seen_at")
            }
            updateDeadline = Date(timeIntervalSince1970: d.double(forKey: "upd_seen_at") + UPDATE_GRACE)   // không reset khi tắt/mở lại app
            updateOpened = false; updateMsg = ""
        }
        update = r
    }

    /// Mở link cập nhật: link cửa hàng nếu có, không thì link tải IPA.
    func openUpdate() {
        guard let u = update else { return }
        let target = u.storeUrl.isEmpty ? u.url : u.storeUrl
        guard let url = URL(string: target) else { return }
        UIApplication.shared.open(url)
        updateOpened = true
        updateMsg = u.storeUrl.isEmpty
            ? "Đã mở link tải. Tải tệp IPA về rồi cài bằng Sideloadly / AltStore / TrollStore, sau đó mở lại app."
            : "Đã mở trang cập nhật. Cài xong bản mới hãy mở lại app."
    }

    /// Hết giờ đếm ngược: tự mở trang cập nhật (mỗi phiên bản chỉ tự kích hoạt 1 lần; sau đó người dùng bấm nút).
    func autoUpdateIfDue() {
        guard let u = update, updateAutoFor != u.code, Date() >= updateDeadline else { return }
        updateAutoFor = u.code
        openUpdate()
    }

    /// Admin: tải IPA/APK lên theo từng mảnh 384 KB (API app giới hạn kích thước mỗi yêu cầu); mỗi mảnh thử lại tối đa 3 lần.
    func uploadVersion(_ fileURL: URL, platform: String, name: String, code: Int, notes: String, done: @escaping (Bool, String) -> Void) {
        guard !uploading else { return }
        uploading = true; uploadProgress = 0; uploadStatus = "Đang chuẩn bị…"
        Task {
            let scoped = fileURL.startAccessingSecurityScopedResource()
            defer { if scoped { fileURL.stopAccessingSecurityScopedResource() } }
            @MainActor func fail(_ m: String) { uploading = false; done(false, m) }
            let size = (try? fileURL.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
            guard size > 0, let fh = try? FileHandle(forReadingFrom: fileURL) else { return fail("Không đọc được tệp.") }
            defer { try? fh.close() }
            let chunk = 384 * 1024
            let chunks = (size + chunk - 1) / chunk
            let b = await adminApi("app_upload_begin", ["platform": platform, "file_name": fileURL.lastPathComponent, "size": size, "chunks": chunks])
            guard b.b("ok") else { return fail(b.s("message").isEmpty ? "Không bắt đầu được phiên tải lên." : b.s("message")) }
            let id = b.s("id")
            var idx = 0
            while idx < chunks {
                guard let data = try? fh.read(upToCount: chunk), !data.isEmpty else { return fail("Đọc tệp bị gián đoạn.") }
                let b64 = data.base64EncodedString()
                var sent = false
                var tries = 0
                while !sent && tries < 3 {
                    tries += 1
                    let r = await adminApi("app_upload_chunk", ["id": id, "index": idx, "data": b64])
                    sent = r.b("ok")
                    if !sent {
                        uploadStatus = "Mảnh \(idx + 1)/\(chunks) lỗi, thử lại (\(tries)/3)…"
                        try? await Task.sleep(nanoseconds: UInt64(1_200_000_000 * tries))
                    }
                }
                if !sent { return fail("Tải lên bị gián đoạn. Hãy thử lại.") }
                idx += 1
                uploadProgress = Double(idx) / Double(chunks) * 0.97
                uploadStatus = "Đã tải \(min(size, idx * chunk) / 1_048_576) MB / \(size / 1_048_576) MB"
            }
            uploadStatus = "Đang kiểm tra và lưu bản mới…"
            let f = await adminApi("app_upload_finish", ["id": id, "version_name": name, "version_code": code, "notes": notes])
            uploading = false; uploadProgress = 1
            let msg = f.s("message")
            done(f.b("ok"), msg.isEmpty ? (f.b("ok") ? "Đã tải lên." : "Không lưu được bản mới.") : msg)
        }
    }

    // MARK: đăng nhập
    func login(_ user: String, _ pass: String) {
        auth(user) { Core.login(SERVER, user.trimmed, pass) }
    }

    func register(_ user: String, _ email: String, _ pass: String, _ confirm: String, _ agree: Bool) {
        auth(user) { Core.register(SERVER, user.trimmed, email.trimmed, pass, confirm, agree) }
    }

    private func auth(_ typed: String, _ f: @escaping () -> JSON) {
        guard !busy else { return }
        busy = true; error = nil
        Task {
            let r = await call(f)
            if r.b("ok") {
                let u = r.o("user")
                let name = u?.s("username") ?? ""
                username = name.isEmpty ? typed.trimmed : name
                token = r.s("token")
                Keychain.set("user", username); Keychain.set("token", token)
                messages = []; currentId = ""; convs = []
                info = u; infoAt = Date()
                loggedIn = true
                await bootstrap()
            } else {
                let m = r.s("message")
                error = m.isEmpty ? "Không thực hiện được, thử lại" : m
            }
            busy = false
        }
    }

    func logout(all: Bool = false) {
        let (u, t) = (username, token)
        Task.detached { _ = Core.logout(SERVER, u, t, all) }
        clearSession()
    }

    private func clearSession() {
        reqId += 1
        Keychain.set("user", ""); Keychain.set("token", "")
        username = ""; token = ""; info = nil; team = nil; avatar = nil; unread = 0
        messages = []; convs = []; currentId = ""; streamText = ""; sending = false
        attachments = []; editingIndex = nil; editBackup = nil
        RemoteCache.clear()
        loggedIn = false
    }

    func checkSession() {
        if loggedIn, Date().timeIntervalSince(infoAt) > 15 { Task { await refreshMe() } }
    }

    // MARK: dữ liệu
    func bootstrap() async {
        await refreshMe()
        await refreshModels()
        await loadConvs()
        await restoreLastConv()
        await refreshExtras()
    }

    /// Mở lại app → vào đúng đoạn chat đang xem lần trước (nếu còn trên máy chủ).
    private func restoreLastConv() async {
        let saved = UserDefaults.standard.string(forKey: "curconv") ?? ""
        guard messages.isEmpty, currentId.isEmpty, !saved.isEmpty, convs.contains(where: { $0.id == saved }) else { return }
        await openConv(saved)
    }

    func refreshMe() async {
        let r = await api("me")
        if r.b("ok") { info = r.o("user_info"); infoAt = Date() }
    }

    func reloadMe() { Task { await refreshMe(); await refreshExtras() } }

    /// Team, ảnh đại diện, số thông báo chưa đọc.
    func refreshExtras() async {
        let t = await api("team")
        if t.b("ok") { team = t.o("team") }
        let a = await api("me", ["avatar": true])
        if a.b("ok") { let u = a.s("avatar_url"); avatar = u.isEmpty ? nil : u }
        let n = await api("notifications")
        if n.b("ok") { unread = Int(n.d("unread")) }
    }

    func refreshModels() async {
        let r = await api("models")
        guard r.b("ok") else { return }
        models = r.a("data").map {
            ModelItem(id: $0.s("id"), name: $0.s("name").isEmpty ? $0.s("id") : $0.s("name"),
                      available: $0["available"] == nil ? true : $0.b("available"), isDefault: $0.b("default"))
        }.filter { !$0.id.isEmpty }
        if !models.contains(where: { $0.id == model && $0.available }) {
            let pick = models.first(where: { $0.isDefault && $0.available }) ?? models.first(where: { $0.available })
            model = pick?.id ?? ""
            UserDefaults.standard.set(model, forKey: "model")
        }
    }

    func loadConvs() async {
        let (u, t) = (username, token)
        convsLoading = convs.isEmpty
        let r = await call { Core.sessions(SERVER, u, t) }
        convsLoading = false
        guard r.b("ok") else { return }
        let list = r.a("sessions").map {
            Conv(id: $0.s("id"), title: unesc($0.s("title").isEmpty ? "Đoạn chat" : $0.s("title")), starred: $0.b("starred"), count: Int($0.d("message_count")), ts: parseTs($0.s("timestamp")))
        }.filter { !$0.id.isEmpty }
        convs = list.filter { $0.starred } + list.filter { !$0.starred }
    }

    func newChat() {
        reqId += 1
        messages = []; currentId = ""; streamText = ""; sending = false; error = nil; draft = ""
        attachments = []; editingIndex = nil; editBackup = nil; loaderLabel = ""
    }

    func openConv(_ id: String) async {
        reqId += 1; sending = false; streamText = ""; loaderLabel = ""
        editingIndex = nil; editBackup = nil
        let (u, t) = (username, token)
        let r = await call { Core.sessionData(SERVER, u, t, id) }
        guard r.b("ok") else { say(r.s("message")); return }
        messages = r.a("history").compactMap { h -> Msg? in
            let role = h.s("role"), text = h.s("content")
            guard role == "user" || role == "assistant" else { return nil }
            let md = h.o("metadata")
            let urls = (md?["imageUrls"] as? [Any])?.compactMap { $0 as? String }.filter { !$0.isEmpty } ?? []
            var gen: String? = nil
            if md?.b("isImage") == true { let u = md?.s("imageUrl") ?? ""; if !u.isEmpty { gen = u } }
            if text.trimmed.isEmpty && urls.isEmpty && gen == nil { return nil }
            let files = (md?["files"] as? [Any])?.compactMap { $0 as? JSON }.map { FileRef(name: $0.s("name"), ext: $0.s("ext")) } ?? []
            var desc = ""
            if gen != nil {
                desc = md?.s("imageDesc") ?? ""
                if desc.isEmpty { desc = text.replacingOccurrences(of: "🎨", with: "").trimmed }
            }
            let coins: Double = (md?["coins"] != nil) ? (md?.d("coins") ?? -1) : -1
            return Msg(role: role, text: text, coins: coins, time: parseIso(h.s("timestamp")), files: files, imageUrls: urls, genUrl: gen, genDesc: desc)
        }
        currentId = id
    }

    func deleteConv(_ c: Conv) {
        let (u, t) = (username, token)
        Task {
            let r = await call { Core.deleteSession(SERVER, u, t, c.id) }
            if r.b("ok") {
                convs.removeAll { $0.id == c.id }
                if currentId == c.id { newChat() }
            } else { say(r.s("message")) }
        }
    }

    // MARK: ghim / đổi tên / xuất đoạn chat
    private func historyFor(_ c: Conv) async -> String? {
        if c.id == currentId, !messages.isEmpty { return historyJson() }
        let (u, t) = (username, token)
        let r = await call { Core.sessionData(SERVER, u, t, c.id) }
        guard r.b("ok") else { say(r.s("message")); return nil }
        return jsonString(r["history"] ?? [Any]())
    }

    private func updateConv(_ c: Conv, title: String, starred: Bool) {
        Task {
            guard let hist = await historyFor(c) else { return }
            let (u, t) = (username, token)
            let r = await call { Core.saveSession(SERVER, u, t, c.id, title, starred, hist) }
            if r.b("ok") {
                if let i = convs.firstIndex(where: { $0.id == c.id }) { convs[i].title = title; convs[i].starred = starred }
                convs = convs.filter { $0.starred } + convs.filter { !$0.starred }
            } else { say(r.s("message")) }
        }
    }

    func toggleStar(_ c: Conv) { updateConv(c, title: c.title, starred: !c.starred) }
    func renameConv(_ c: Conv, _ title: String) {
        let t = String(title.trimmed.prefix(80))
        if !t.isEmpty { updateConv(c, title: t, starred: c.starred) }
    }

    func exportText(_ c: Conv) async -> String? {
        let (u, t) = (username, token)
        let r = await call { Core.sessionData(SERVER, u, t, c.id) }
        guard r.b("ok") else { say(r.s("message")); return nil }
        var s = "# \(c.title)\n\n"
        for h in r.a("history") {
            let who = h.s("role") == "user" ? "Bạn" : "GynixA.I"
            if !h.s("content").trimmed.isEmpty { s += "**\(who):**\n\(h.s("content"))\n\n" }
        }
        return s
    }

    // MARK: đính kèm
    func addAttachment(_ a: Attach) {
        if a.img != nil, attachments.filter({ $0.img != nil }).count >= 4 { say("Tối đa 4 ảnh mỗi tin nhắn"); return }
        if attachments.count < 5 { attachments.append(a) } else { say("Tối đa 5 tệp đính kèm") }
    }
    func removeAttachment(_ id: UUID) { attachments.removeAll { $0.id == id } }

    // MARK: chỉnh sửa tin nhắn người dùng (giống web: xóa tin này + các tin sau, đưa nội dung lên ô nhập)
    func startEdit(_ idx: Int) {
        if sending { say("Đang tạo phản hồi — hãy bấm Dừng trước khi chỉnh sửa"); return }
        guard messages.indices.contains(idx) else { return }
        let m = messages[idx]
        editBackup = messages; editingIndex = idx
        messages = Array(messages.prefix(idx)); draft = m.text
    }
    func cancelEdit() {
        if let b = editBackup { messages = b }
        editBackup = nil; editingIndex = nil; draft = ""
    }

    // MARK: chat
    func send() {
        let t = draft.trimmed
        let files = attachments
        guard !t.isEmpty || !files.isEmpty, !sending, !model.isEmpty else { return }
        if depleted { say("Hết coin — nâng cấp Pro hoặc nhập key để tiếp tục"); return }
        draft = ""; attachments = []; editingIndex = nil; editBackup = nil
        pendingFiles = files.filter { $0.img == nil }
        let imgs = files.compactMap { $0.img }
        let m = Msg(role: "user", text: t, files: files.map { FileRef(name: $0.name, ext: $0.ext) }, images: imgs)
        messages.append(m)
        if !imgs.isEmpty { uploadUserImages(m.id, imgs) }
        request()
    }

    /// Lưu ảnh vừa gửi lên máy chủ (nền): sau đó mở lại đoạn chat / đổi máy vẫn thấy ảnh, đồng bộ cả với web.
    private func uploadUserImages(_ id: UUID, _ imgs: [String]) {
        Task {
            var urls: [String] = []
            for d in imgs {
                let r = await api("chat_image_upload", ["data": d])
                let u = r.o("image")?.s("path") ?? ""
                if r.b("ok"), !u.isEmpty { urls.append(u) } else { return }
            }
            guard loggedIn, let i = messages.firstIndex(where: { $0.id == id }) else { return }
            messages[i].imageUrls = urls
            if !sending, !currentId.isEmpty { await pushCurrent() }
        }
    }

    func retry() {
        guard !sending, messages.last?.isError == true else { return }
        messages.removeLast()
        request()
    }

    /// "Tạo lại" một câu trả lời: bỏ nó (và mọi tin sau) rồi hỏi lại từ tin người dùng liền trước.
    func regenerate(_ idx: Int) {
        if sending { say("Đang tạo phản hồi — hãy bấm Dừng trước"); return }
        guard messages.indices.contains(idx), messages[idx].role == "assistant" else { return }
        let m = messages[idx]
        messages = Array(messages.prefix(idx))
        if m.genUrl != nil, !m.genDesc.trimmed.isEmpty {
            reqId += 1
            let myId = reqId
            sending = true; error = nil; streamText = ""
            let d = m.genDesc
            Task { await runImageGen(myId, d) }
        } else { request() }
    }

    /// Nút Dừng: ngừng hiển thị ngay, giữ phần chữ đã nhận (như web).
    func stop() {
        guard sending else { return }
        reqId += 1
        let part = streamText
        messages.append(Msg(role: "assistant", text: part.trimmed.isEmpty ? "⏹ Đã dừng tạo phản hồi." : part))
        streamText = ""; sending = false; loaderLabel = ""
        Task { await pushCurrent() }
    }

    private func coinsOf(_ r: JSON) -> Double {
        if let u = r.o("usage"), u["coins_charged"] != nil { return max(0, u.d("coins_charged")) }
        return 0
    }

    /// Tạo ảnh AI trên máy chủ rồi hiện ảnh từ máy chủ về app.
    private func runImageGen(_ myId: Int, _ prompt: String) async {
        loaderLabel = "🎨 Đang tạo ảnh: " + String(prompt.prefix(60)) + (prompt.count > 60 ? "..." : "")
        let r = await api("image_generate", ["prompt": prompt])
        guard loggedIn, myId == reqId else { return }
        loaderLabel = ""
        let im = r.o("image")
        var url = im?.s("url") ?? ""
        if url.isEmpty { url = im?.s("path") ?? "" }
        if r.b("ok"), !url.isEmpty {
            var desc = (im?.s("prompt") ?? "").trimmed
            if desc.isEmpty { desc = prompt }
            messages.append(Msg(role: "assistant", text: "🎨 " + desc, genUrl: url, genDesc: desc))
            streamText = ""; sending = false
            await pushCurrent(); await refreshMe()
        } else {
            let em = r.s("message")
            messages.append(Msg(role: "assistant", text: em.isEmpty ? "Không tạo được ảnh, thử lại sau" : em, isError: true))
            streamText = ""; sending = false
        }
    }

    private func runStream(_ m: String, _ ctx: String, _ buf: StreamBuffer, _ myId: Int) async -> JSON {
        let (u, t) = (username, token)
        return await call {
            Core.chatStream(SERVER, u, t, m, ctx) { d in
                if buf.append(d) {
                    Task { @MainActor [weak self] in
                        try? await Task.sleep(nanoseconds: 50_000_000)
                        buf.flushed()
                        guard let self = self, self.sending, self.reqId == myId else { return }
                        self.streamText = buf.value
                    }
                }
            }
        }
    }

    private func webContext(_ q: String, force: Bool) async -> String {
        let r = await api("web_search", ["q": q, "mode": force ? "force" : "auto"])
        if r.b("ok"), r.b("ok_search") { return r.s("context") }
        return ""
    }

    func toggleWeb() {
        webSearch.toggle()
        say(webSearch ? "🌐 Web Search bật" : "Web Search tắt")
    }

    private func request() {
        guard !model.isEmpty, messages.contains(where: { !$0.isError && $0.role == "user" }) else { return }
        reqId += 1
        let myId = reqId
        sending = true; error = nil; streamText = ""; loaderLabel = ""
        let m = model
        let ctxN = ctxCount
        let buf = StreamBuffer()
        Task {
            guard let lastIdx = messages.lastIndex(where: { !$0.isError && $0.role == "user" }) else { sending = false; return }
            let last = messages[lastIdx]
            let lastId = last.id
            // 0) xin TẠO ẢNH ("vẽ con mèo", "tạo ảnh ...")? → máy chủ nhận diện, tạo ảnh rồi trả về
            if last.apiText == nil, last.images.isEmpty, last.files.isEmpty, mightWantImage(last.text) {
                loaderLabel = "Đang phân tích yêu cầu..."
                let d = await api("img_decide", ["msg": last.text])
                guard loggedIn, myId == reqId else { return }
                loaderLabel = ""
                if d.b("ok"), d.b("generate") {
                    let p = d.s("prompt").trimmed
                    await runImageGen(myId, p.isEmpty ? last.text : p)
                    return
                }
            }
            var apiText = last.apiText
            if apiText == nil {
                var t = last.text
                // 1) tìm web: nút Web bật = luôn tìm; còn lại AI tự quyết (máy chủ quyết định)
                let canSearch = last.images.isEmpty && pendingFiles.isEmpty && !WebSearch.obviouslyNo(last.text)
                if canSearch && (webSearch || autoWeb) {
                    let force = webSearch
                    loaderLabel = force ? "🌐 Đang tìm kiếm trên web..." : "🌐 Đang kiểm tra thông tin mới nhất..."
                    let ws = await webContext(last.text, force: force)
                    guard loggedIn, myId == reqId else { return }
                    if !ws.isEmpty { t += "\n\n" + ws }
                    else if force { say("Không tìm được kết quả trên web — AI trả lời bằng kiến thức sẵn có") }
                    loaderLabel = ""
                }
                // 2) file văn bản đính kèm (tối đa 8000 ký tự/tệp, như web)
                if !pendingFiles.isEmpty {
                    let blocks = pendingFiles.map { a -> String in
                        let body = String(a.data.prefix(8000))
                        let tail = a.data.count > 8000 ? "\n...(truncated)" : ""
                        return "[File đính kèm: \(a.name)]\n```\(a.ext)\n\(body)\(tail)\n```"
                    }
                    t += "\n\n" + blocks.joined(separator: "\n\n")
                    pendingFiles = []
                }
                apiText = t
                if myId == reqId, let i = messages.firstIndex(where: { $0.id == lastId }) { messages[i].apiText = t }
            }
            guard loggedIn, myId == reqId else { return }
            let finalApi = apiText ?? last.text
            // ảnh gửi cho AI: tối đa 4 ảnh mới nhất trong ngữ cảnh (khớp giới hạn lõi Rust)
            let window = Array(messages.filter { !$0.isError }.suffix(ctxN))
            var allow = [Int](repeating: 0, count: window.count)
            var budget = 4
            for i in window.indices.reversed() { allow[i] = min(budget, window[i].images.count); budget -= allow[i] }
            var arr: [JSON] = []
            for (i, w) in window.enumerated() {
                let text = w.id == lastId ? finalApi : w.text
                if allow[i] == 0 {
                    arr.append(["role": w.role, "content": text])
                } else {
                    var parts: [JSON] = [["type": "text", "text": text.trimmed.isEmpty ? "Hãy xem và mô tả ảnh đính kèm." : text]]
                    for u in w.images.prefix(allow[i]) { parts.append(["type": "image_url", "image_url": ["url": u]]) }
                    arr.append(["role": w.role, "content": parts])
                }
            }
            let ctx = jsonString(arr)
            var r = await runStream(m, ctx, buf, myId)
            var coinsSum = coinsOf(r)
            var resumes = 0
            // Tự nối lại khi luồng bị ngắt giữa chừng (giống Android): tối đa 3 lần.
            while loggedIn, myId == reqId, resumes < 3 {
                let part = buf.value
                let dropped = r.b("ok") ? r.b("truncated") : ["network", "upstream_error"].contains(r.s("code"))
                if !dropped || part.trimmed.isEmpty { break }
                resumes += 1
                var keep = part
                while let l = keep.last, l.isWhitespace { keep.removeLast() }
                buf.set(keep); streamText = keep
                try? await Task.sleep(nanoseconds: UInt64(800_000_000 * resumes))
                guard loggedIn, myId == reqId else { return }
                var arr2 = arr
                arr2.append(["role": "assistant", "content": keep])
                arr2.append(["role": "user", "content": CONT_MARK])
                r = await runStream(m, jsonString(arr2), buf, myId)
                coinsSum += coinsOf(r)
            }
            guard loggedIn, myId == reqId else { return }
            let partial = buf.value
            if r.b("ok") {
                let text = resumes > 0 ? partial : r.s("text")
                messages.append(Msg(role: "assistant", text: text, coins: coinsSum > 0 ? coinsSum : coinsOf(r)))
                streamText = ""; sending = false
                await pushCurrent()
                await refreshMe()
            } else {
                if !partial.trimmed.isEmpty { messages.append(Msg(role: "assistant", text: partial)) }
                let em = r.s("message")
                messages.append(Msg(role: "assistant", text: em.isEmpty ? "Có lỗi xảy ra" : em, isError: true))
                streamText = ""; sending = false
                await refreshMe()
            }
        }
    }

    // MARK: đồng bộ lịch sử với web
    private func historyJson() -> String {
        let iso = ISO8601DateFormatter()
        iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let arr: [JSON] = messages.filter { !$0.isError }.map { m in
            var md: JSON = [:]
            if m.coins >= 0 { md["coins"] = m.coins }
            if let g = m.genUrl { md["isImage"] = true; md["imageDesc"] = m.genDesc; md["imageUrl"] = g }
            if !m.imageUrls.isEmpty { md["imageUrls"] = m.imageUrls }
            if !m.files.isEmpty { md["files"] = m.files.map { ["name": $0.name, "ext": $0.ext] } }
            return ["role": m.role, "content": m.text, "timestamp": iso.string(from: m.time), "metadata": md]
        }
        return jsonString(arr)
    }

    private func newId() -> String {
        let letters = Array("abcdefghijklmnopqrstuvwxyz")
        let suffix = (0..<4).map { _ in String(letters.randomElement() ?? "a") }.joined()
        return String(Int(Date().timeIntervalSince1970 * 1000), radix: 36) + suffix
    }

    private func pushCurrent() async {
        guard messages.contains(where: { !$0.isError }) else { return }
        if currentId.isEmpty { currentId = newId() }
        let id = currentId
        let existing = convs.first { $0.id == id }
        let first = messages.first { $0.role == "user" }?.text ?? ""
        let flat = first.split(whereSeparator: { $0.isWhitespace }).joined(separator: " ")
        let title = existing?.title ?? String((flat.isEmpty ? "Đoạn chat" : flat).prefix(50))
        let hist = historyJson()
        let (u, t, star) = (username, token, existing?.starred == true)
        let r = await call { Core.saveSession(SERVER, u, t, id, title, star, hist) }
        if r.b("ok") {
            let c = Conv(id: id, title: title, starred: star, count: messages.filter { !$0.isError }.count, ts: Date().timeIntervalSince1970 * 1000)
            let rest = convs.filter { $0.id != id }
            convs = [c] + rest
            convs = convs.filter { $0.starred } + convs.filter { !$0.starred }
        }
    }
}
