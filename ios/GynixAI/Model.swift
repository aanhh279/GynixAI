import SwiftUI

let SERVER = "https://gromapp.x10.mx"
/// Phải trùng với GROM_CONT_MARK ở api/autocont.php (cùng giá trị bản Android).
let CONT_MARK = "[[TIẾP TỤC]]"
private let AUTH_FAIL: Set<String> = ["invalid_session", "account_banned", "account_disabled"]

struct Msg: Identifiable, Equatable {
    let id = UUID()
    var role: String
    var text: String
    var isError = false
    var coins: Double = -1
    var time = Date()
    /// Nội dung gửi cho AI (kèm kết quả tìm web) — chỉ dùng cho tin user cuối; giữ lại để "Thử lại" không tìm web lần nữa.
    var apiText: String? = nil
}

struct Conv: Identifiable, Equatable {
    let id: String
    var title: String
    var starred: Bool
    var count: Int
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
        text.trimmingCharacters(in: .whitespacesAndNewlines).count < 8 || text.contains("```")
    }
}

private func unesc(_ s: String) -> String {
    s.replacingOccurrences(of: "&lt;", with: "<").replacingOccurrences(of: "&gt;", with: ">")
        .replacingOccurrences(of: "&quot;", with: "\"").replacingOccurrences(of: "&#039;", with: "'")
        .replacingOccurrences(of: "&amp;", with: "&")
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
    @Published var currentId = ""
    @Published var sending = false
    @Published var streamText = ""
    @Published var draft = ""
    @Published var loaderLabel = ""
    /// Nút Web = LUÔN tìm web (mode "force").
    @Published var webSearch: Bool { didSet { UserDefaults.standard.set(webSearch, forKey: "web") } }
    /// AI tự quyết có cần tìm web không (mặc định bật; máy chủ trả skipped=true khi không cần).
    @Published var autoWeb: Bool { didSet { UserDefaults.standard.set(autoWeb, forKey: "autoweb") } }
    @Published var themeKey: String { didSet { UserDefaults.standard.set(themeKey, forKey: "theme") } }
    @Published var ctxCount: Int { didSet { UserDefaults.standard.set(ctxCount, forKey: "ctx") } }
    @Published var autoScroll: Bool { didSet { UserDefaults.standard.set(autoScroll, forKey: "autoscroll") } }

    private var token = ""
    private var reqId = 0
    private var infoAt = Date.distantPast

    var pal: Pal { Pal.of(themeKey) }
    var version: String { Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "" }
    var isPro: Bool { info?.b("is_pro") ?? false }

    init() {
        let d = UserDefaults.standard
        themeKey = d.string(forKey: "theme") ?? "dark"
        let c = d.integer(forKey: "ctx")
        ctxCount = c == 0 ? 30 : min(50, max(5, c))
        autoScroll = d.object(forKey: "autoscroll") as? Bool ?? true
        model = d.string(forKey: "model") ?? ""
        webSearch = d.object(forKey: "web") as? Bool ?? false
        autoWeb = d.object(forKey: "autoweb") as? Bool ?? true
        username = Keychain.get("user")
        token = Keychain.get("token")
        if !username.isEmpty && !token.isEmpty {
            loggedIn = true
            Task { await bootstrap() }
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

    private func api(_ action: String, _ params: JSON = [:]) async -> JSON {
        let (u, t, p) = (username, token, jsonString(params))
        return await call { Core.user(SERVER, u, t, action, p) }
    }

    func say(_ m: String) {
        guard !m.isEmpty else { return }
        toast = m
        Task { try? await Task.sleep(nanoseconds: 2_500_000_000); if toast == m { toast = nil } }
    }

    // MARK: đăng nhập
    func login(_ user: String, _ pass: String) {
        auth(user) { Core.login(SERVER, user.trimmingCharacters(in: .whitespaces), pass) }
    }

    func register(_ user: String, _ email: String, _ pass: String, _ confirm: String, _ agree: Bool) {
        auth(user) { Core.register(SERVER, user.trimmingCharacters(in: .whitespaces), email.trimmingCharacters(in: .whitespaces), pass, confirm, agree) }
    }

    private func auth(_ typed: String, _ f: @escaping () -> JSON) {
        guard !busy else { return }
        busy = true; error = nil
        Task {
            let r = await call(f)
            if r.b("ok") {
                let u = r.o("user")
                let name = u?.s("username") ?? ""
                username = name.isEmpty ? typed.trimmingCharacters(in: .whitespaces) : name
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
        username = ""; token = ""; info = nil
        messages = []; convs = []; currentId = ""; streamText = ""; sending = false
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
    }

    func refreshMe() async {
        let r = await api("me")
        if r.b("ok") { info = r.o("user_info"); infoAt = Date() }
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
        let r = await call { Core.sessions(SERVER, u, t) }
        guard r.b("ok") else { return }
        let list = r.a("sessions").map {
            Conv(id: $0.s("id"), title: unesc($0.s("title").isEmpty ? "Đoạn chat" : $0.s("title")), starred: $0.b("starred"), count: Int($0.d("message_count")))
        }.filter { !$0.id.isEmpty }
        convs = list.filter { $0.starred } + list.filter { !$0.starred }
    }

    func newChat() {
        reqId += 1
        messages = []; currentId = ""; streamText = ""; sending = false; error = nil; draft = ""
    }

    func openConv(_ id: String) async {
        reqId += 1; sending = false; streamText = ""
        let (u, t) = (username, token)
        let r = await call { Core.sessionData(SERVER, u, t, id) }
        guard r.b("ok") else { say(r.s("message")); return }
        messages = r.a("history").compactMap { h in
            let role = h.s("role"), text = h.s("content")
            guard role == "user" || role == "assistant", !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
            let md = h.o("metadata")
            return Msg(role: role, text: text, coins: md?["coins"] != nil ? (md?.d("coins") ?? -1) : -1)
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

    func toggleWeb() {
        webSearch.toggle()
        say(webSearch ? "🌐 Web Search bật" : "Web Search tắt")
    }

    /// Hỏi máy chủ (action web_search): trả khối ngữ cảnh, hoặc "" nếu không tìm / không cần / lỗi.
    private func webContext(_ q: String, force: Bool) async -> String {
        let r = await api("web_search", ["q": q, "mode": force ? "force" : "auto"])
        if r.b("ok"), r.b("ok_search") { return r.s("context") }
        return ""
    }

    // MARK: chat
    func send() {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !sending, !model.isEmpty else { return }
        draft = ""
        messages.removeAll { $0.isError }
        messages.append(Msg(role: "user", text: text))
        request()
    }

    func retry() {
        guard !sending else { return }
        messages.removeAll { $0.isError }
        request()
    }

    func stop() {
        reqId += 1
        guard sending else { return }
        let part = streamText
        if !part.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { messages.append(Msg(role: "assistant", text: part)) }
        streamText = ""; sending = false
        Task { await pushCurrent() }
    }

    private func coinsOf(_ r: JSON) -> Double {
        if let u = r.o("usage"), u["coins_charged"] != nil { return max(0, u.d("coins_charged")) }
        return 0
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

    private func request() {
        guard !model.isEmpty, messages.contains(where: { $0.role == "user" }) else { return }
        reqId += 1
        let myId = reqId
        sending = true; error = nil; streamText = ""; loaderLabel = ""
        let m = model
        let buf = StreamBuffer()
        Task {
            // 1) tìm web: nút Web bật = luôn tìm; còn lại AI tự quyết (máy chủ quyết định)
            guard let idx = messages.lastIndex(where: { !$0.isError && $0.role == "user" }) else { sending = false; return }
            let lastId = messages[idx].id
            if messages[idx].apiText == nil {
                var t = messages[idx].text
                let force = webSearch
                if (force || autoWeb) && !WebSearch.obviouslyNo(t) {
                    loaderLabel = force ? "🌐 Đang tìm kiếm trên web..." : "🌐 Đang kiểm tra thông tin mới nhất..."
                    let ws = await webContext(t, force: force)
                    guard loggedIn, myId == reqId else { return }
                    if !ws.isEmpty { t += "\n\n" + ws }
                    else if force { say("Không tìm được kết quả trên web — AI trả lời bằng kiến thức sẵn có") }
                    loaderLabel = ""
                }
                guard let i2 = messages.firstIndex(where: { $0.id == lastId }) else { return }
                messages[i2].apiText = t
            }
            guard loggedIn, myId == reqId else { return }
            let window = messages.filter { !$0.isError }.suffix(ctxCount)
            let ctx = jsonString(window.map { ["role": $0.role, "content": $0.id == lastId ? ($0.apiText ?? $0.text) : $0.text] })
            var r = await runStream(m, ctx, buf, myId)
            var coinsSum = coinsOf(r)
            var resumes = 0
            // Tự nối lại khi luồng bị ngắt giữa chừng (giống Android): tối đa 3 lần.
            while loggedIn, myId == reqId, resumes < 3 {
                let part = buf.value
                let dropped = r.b("ok") ? r.b("truncated") : ["network", "upstream_error"].contains(r.s("code"))
                if !dropped || part.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { break }
                resumes += 1
                var keep = part
                while let l = keep.last, l.isWhitespace { keep.removeLast() }
                buf.set(keep); streamText = keep
                try? await Task.sleep(nanoseconds: UInt64(800_000_000 * resumes))
                guard loggedIn, myId == reqId else { return }
                var arr = jsonArray(ctx)
                arr.append(["role": "assistant", "content": keep])
                arr.append(["role": "user", "content": CONT_MARK])
                r = await runStream(m, jsonString(arr), buf, myId)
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
                if !partial.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { messages.append(Msg(role: "assistant", text: partial)) }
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
        let arr: [JSON] = messages.filter { !$0.isError }.map {
            let md: JSON = $0.coins >= 0 ? ["coins": $0.coins] : [:]
            return ["role": $0.role, "content": $0.text, "timestamp": iso.string(from: $0.time), "metadata": md]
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
            let c = Conv(id: id, title: title, starred: star, count: messages.filter { !$0.isError }.count)
            let rest = convs.filter { $0.id != id }
            convs = [c] + rest
            convs = convs.filter { $0.starred } + convs.filter { !$0.starred }
        }
    }
}
