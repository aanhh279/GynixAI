import SwiftUI
import PhotosUI

private func fmtSec(_ s: Int) -> String {
    let h = s / 3600, m = (s % 3600) / 60, sec = s % 60
    return h > 0 ? String(format: "%d giờ %02d phút", h, m) : String(format: "%d phút %02d giây", m, sec)
}

/// Hồ sơ + mọi màn con (điều hướng bằng NavigationStack bên trong cửa sổ Hồ sơ).
struct ProfileView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var dlg: FormSpec?
    @State private var avatarItem: PhotosPickerItem?
    @State private var path: NavigationPath

    /// `start`: mở thẳng một màn con (vd: Thông báo, Nâng cấp, Quản trị).
    init(start: Route? = nil) {
        var np = NavigationPath()
        if let r = start { np.append(r) }
        _path = State(initialValue: np)
    }

    var body: some View {
        let p = vm.pal
        let i = vm.info
        NavigationStack(path: $path) {
            Page("Trang cá nhân") {
                GCard {
                    VStack(spacing: 6) {
                        AvatarView(name: vm.username, size: 92, src: vm.avatar)
                        PhotosPicker(selection: $avatarItem, matching: .images) { Text("Đổi ảnh đại diện").font(.footnote).foregroundColor(p.acc) }
                        Text(vm.username).font(.title2.bold()).foregroundColor(p.tx)
                        if let e = i?.s("email"), !e.isEmpty { Text(e).font(.footnote).foregroundColor(p.tx3) }
                        HStack(spacing: 6) {
                            Tag(vm.isPro ? "PRO" : "FREE", vm.isPro ? K.warn : .gray)
                            if vm.isAdmin { Tag("ADMIN", K.danger) }
                        }
                        if vm.isPro, let i = i, i["days_remaining"] != nil, !(i["days_remaining"] is NSNull) {
                            Text("Còn \(Int(i.d("days_remaining"))) ngày (đến \(i.s("plan_expire_date")))").font(.footnote).foregroundColor(p.tx3)
                        }
                    }.frame(maxWidth: .infinity)
                }
                if let c = i?.o("coins") { coinsCard(c) }
                if let t = vm.team, t.s("role") != "none", !t.s("role").isEmpty { TeamSummaryCard(t: t) }

                SectionTitle("TÀI KHOẢN")
                Group {
                    MenuRow(icon: "🔔", title: "Thông báo", badge: vm.unread > 0 ? "\(vm.unread) mới" : nil, route: .notifs)
                    if vm.isPro {
                        MenuRow(icon: "⭐", title: "Gói Pro & đơn hàng", sub: "Gia hạn, nạp tiền, lịch sử đơn", route: .upgrade)
                    } else {
                        MenuRow(icon: "⭐", title: "Nâng cấp Pro & thanh toán", sub: "Gói, nạp tiền, đơn hàng", route: .upgrade)
                        MenuRow(icon: "🎟", title: "Nhập key Pro", action: { redeem() })
                    }
                    MenuRow(icon: "🤝", title: "Team One Bro", sub: "Thành viên, slot, hạn team", route: .team)
                    MenuRow(icon: "🧾", title: "Lịch sử sử dụng coin", route: .coinlog)
                }
                SectionTitle("NÂNG CAO")
                Group {
                    MenuRow(icon: "🔑", title: "API key của tôi", sub: "Dùng GynixA.I trong ứng dụng của bạn", route: .apikeys)
                    MenuRow(icon: "🔒", title: "Bảo mật", sub: "Mật khẩu, email, thiết bị đăng nhập", route: .security)
                    if vm.isAdmin { MenuRow(icon: "🛠", title: "Quản trị hệ thống", sub: "Người dùng, thanh toán, model, nhật ký", route: .admin) }
                }
                GOutlined("Đăng xuất", danger: true) { dismiss(); vm.logout() }.padding(.top, 6)
            }
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Xong") { dismiss() } } }
            .navigationDestination(for: Route.self) { RouteView(route: $0) }
            .task { await vm.refreshMe(); await vm.refreshExtras() }
            .formSheet($dlg)
            .onChange(of: avatarItem) { item in
                guard let item = item else { return }
                Task {
                    if let d = try? await item.loadTransferable(type: Data.self), let uri = ImageUtil.avatar(d) {
                        vm.act("save_avatar", ["avatar_url": uri]) { _ in vm.avatar = uri }
                    } else { vm.say("Không đọc được ảnh này") }
                    avatarItem = nil
                }
            }
        }
        .tint(p.acc)
    }

    private func redeem() {
        dlg = FormSpec(title: "Nhập key Pro", fields: [FF("key", "GROMGPT-XXXXX-XXXXX-XXXXX-XXXXX")], ok: "Kích hoạt", run: { f in
            vm.act("redeem_key", ["key": (f["key"] ?? "").trimmed]) { _ in vm.reloadMe() }
        })
    }

    private func coinsCard(_ c: JSON) -> some View {
        let p = vm.pal
        let used = c.d("tokens_used"), limit = c.d("tokens_limit")
        return GCard {
            Text("🪙 Coin").font(.headline).foregroundColor(p.tx)
            if c.b("unlimited") {
                Text("Không giới hạn").foregroundColor(K.good).padding(.top, 4)
            } else {
                ProgressView(value: limit > 0 ? min(1, used / limit) : 0).tint(p.acc).padding(.vertical, 6)
                KV("Đã dùng", String(format: "%.1f / %.1f", used, limit))
                if c["coins_reset_in_sec"] != nil, !(c["coins_reset_in_sec"] is NSNull) { KV("Làm mới sau", fmtSec(vm.coinsResetLeft())) }
            }
        }
    }
}

struct TeamSummaryCard: View {
    @EnvironmentObject var vm: AppModel
    let t: JSON
    var body: some View {
        let p = vm.pal
        let owner = t.s("role") == "owner"
        let pct = Int(t.d("percent"))
        let alive = t.b("alive")
        NavigationLink(value: Route.team) {
            GCard {
                HStack {
                    Text("🤝 Team One Bro").fontWeight(.semibold).foregroundColor(p.tx)
                    Spacer()
                    Tag(owner ? "CHỦ TEAM" : "THÀNH VIÊN", K.warn)
                }
                if owner {
                    ProgressView(value: min(1, max(0, Double(pct) / 100))).tint(K.warn).padding(.vertical, 6)
                    KV("Thành viên", "\(Int(t.d("used")))/\(Int(t.d("slots"))) (\(pct)%)")
                }
                KV("Còn lại", alive ? "\(Int(t.d("days_left"))) ngày (đến \(t.s("expires_at")))" : "Đã hết hạn", alive ? p.tx : K.danger)
            }
        }
    }
}

struct RouteView: View {
    let route: Route
    var body: some View {
        switch route {
        case .notifs: NotificationsScreen()
        case .apikeys: ApiKeysScreen()
        case .upgrade: UpgradeScreen()
        case .coinlog: CoinLogScreen()
        case .team: TeamScreen()
        case .security: SecurityScreen()
        case .admin: AdminHome()
        case .adminUsers: AdminUsers()
        case .adminUser(let n): AdminUserDetail(name: n)
        case .adminChat(let n): AdminChatView(name: n)
        case .adminNotifs: AdminNotifs()
        case .adminTrial: AdminTrial()
        case .adminAiMain: AdminAiMain()
        case .adminModels: AdminModels()
        case .adminPrompts: AdminPrompts()
        case .adminProvKeys: AdminProvKeys()
        case .adminOrders: AdminOrders()
        case .adminCoin: AdminCoin()
        case .adminPlans: AdminPlans()
        case .adminMethods: AdminMethods()
        case .adminDev: AdminDev()
        case .adminTeams: AdminTeams()
        case .adminSettings: AdminSettings()
        case .adminAudit: AdminAudit()
        }
    }
}

struct NotificationsScreen: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        Page("Thông báo") {
            Remote(call: { await vm.api("notifications") }) { d, reload in
                let rows = d.a("notifications")
                if rows.isEmpty { GCard { Text("Chưa có thông báo nào").foregroundColor(p.tx3) } }
                else {
                    if Int(d.d("unread")) > 0 {
                        GOutlined("Đánh dấu đã đọc tất cả") { vm.act("mark_read") { _ in vm.unread = 0; reload() } }
                    }
                    ForEach(Array(rows.enumerated()), id: \.offset) { _, n in
                        GCard {
                            HStack(alignment: .top, spacing: 10) {
                                Text(n.s("icon").isEmpty ? "🔔" : n.s("icon")).font(.system(size: 22))
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(n.s("title")).fontWeight(.semibold).foregroundColor(p.tx)
                                    if !n.s("body").isEmpty { MarkdownView(text: tidyBody(n.s("body")), pal: p) }
                                    Text(n.s("created_at")).font(.caption).foregroundColor(p.tx3)
                                }
                                Spacer(minLength: 0)
                                if Int(n.d("is_read")) == 0 { Tag("Mới", K.good) }
                            }
                        }
                    }
                }
            }
        }
    }

    /// Thông báo cũ có thể bị mất xuống dòng: tách gạch đầu dòng (- ...) để Markdown hiển thị đúng.
    private func tidyBody(_ s: String) -> String {
        let t = s.replacingOccurrences(of: "\r", with: "")
        if t.contains("\n") { return t }
        return t.replacingOccurrences(of: " - ", with: "\n- ")
    }
}

struct ApiKeysScreen: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    @State private var newKey: ShareItem?

    var body: some View {
        let p = vm.pal
        Page("API key của tôi") {
            Remote(call: { await vm.api("api_keys") }) { d, reload in
                let enabled = d["enabled"] == nil ? true : d.b("enabled")
                GCard {
                    Text("Gọi GynixA.I từ code của bạn (chuẩn OpenAI):").font(.footnote).foregroundColor(p.tx3)
                    Text("\(SERVER)/api/v1/chat/completions").font(.footnote).foregroundColor(p.acc).textSelection(.enabled)
                    Text("Header: Authorization: Bearer <key>").font(.caption).foregroundColor(p.tx3)
                }
                if !enabled { GCard { Text("API đang được quản trị viên tạm tắt.").foregroundColor(K.warn) } }
                GButton("＋  Tạo API key mới", enabled: enabled) {
                    form = FormSpec(title: "Tên key", fields: [FF("name", "Ví dụ: Ứng dụng của tôi")], ok: "Tạo", run: { f in
                        vm.act("api_key_create", ["name": f["name"] ?? ""]) { r in newKey = ShareItem(text: r.s("api_key")); reload() }
                    })
                }
                ForEach(Array(d.a("keys").enumerated()), id: \.offset) { _, k in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(k.s("name").isEmpty ? "Key #\(Int(k.d("id")))" : k.s("name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(k.s("key_hint")).font(.footnote).foregroundColor(p.acc)
                            }
                            Spacer()
                            Toggle("", isOn: Binding(get: { Int(k.d("is_active")) == 1 }, set: { _ in
                                vm.act("api_key_toggle", ["id": Int(k.d("id"))]) { _ in reload() }
                            })).labelsHidden().tint(p.acc)
                        }
                        Text("\(k.num("requests_total")) lượt · \(k.num("tokens_total")) token").font(.caption).foregroundColor(p.tx3)
                        if !k.s("last_used").isEmpty { Text("Dùng gần nhất: \(k.s("last_used"))").font(.caption).foregroundColor(p.tx3) }
                        Button("Xóa key") {
                            conf = ConfirmSpec(title: "Xóa API key?", message: "Ứng dụng đang dùng key này sẽ ngừng hoạt động.", ok: "Xóa", danger: true, run: {
                                vm.act("api_key_delete", ["id": Int(k.d("id"))]) { _ in reload() }
                            })
                        }.font(.footnote).foregroundColor(K.danger).padding(.top, 4)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
        .sheet(item: $newKey) { k in
            VStack(spacing: 14) {
                Text("Đã tạo API key").font(.headline)
                Text("Hãy lưu lại ngay, key đầy đủ chỉ hiện một lần:").font(.footnote).foregroundColor(.secondary)
                Text(k.text).font(.system(.footnote, design: .monospaced)).textSelection(.enabled).padding(10)
                    .background(Color.gray.opacity(0.15)).clipShape(RoundedRectangle(cornerRadius: 8))
                Button("Sao chép & đóng") { UIPasteboard.general.string = k.text; vm.say("Đã sao chép"); newKey = nil }.fontWeight(.semibold)
            }.padding(24).presentationDetents([.medium])
        }
    }
}

struct OrderInfo: Identifiable { let id = UUID(); let r: JSON }

struct UpgradeScreen: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.openURL) private var openURL
    @State private var data: JSON?
    @State private var err: String?
    @State private var pendingReq: JSON?          // yêu cầu đang chờ chọn cổng thanh toán
    @State private var form: FormSpec?
    @State private var showCard = false
    @State private var order: OrderInfo?
    @State private var ordersTick = 0
    @State private var choosing = false

    private var methods: [JSON] { data?.a("methods") ?? [] }

    var body: some View {
        let p = vm.pal
        Page("Nâng cấp & thanh toán") {
            if let e = err { GCard { Text(e).foregroundColor(K.danger) } }
            if data == nil && err == nil { ProgressView().frame(maxWidth: .infinity).padding(24) }
            if data != nil && methods.isEmpty { GCard { Text("Hiện chưa có cổng thanh toán nào đang mở.").foregroundColor(K.warn) } }
            ForEach(Array((data?.a("plans") ?? []).enumerated()), id: \.offset) { _, pl in
                GCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(pl.s("name")).font(.headline).foregroundColor(p.tx)
                            if Int(pl.d("days")) > 0 { Text("\(Int(pl.d("days"))) ngày").font(.footnote).foregroundColor(p.tx3) }
                        }
                        Spacer()
                        Text(vnd(pl.d("price_vnd"))).font(.headline).foregroundColor(p.acc)
                    }
                    if !pl.s("description").isEmpty { Text(pl.s("description")).font(.footnote).foregroundColor(p.tx3).padding(.top, 4) }
                    GButton("Mua gói này", enabled: !methods.isEmpty) { start(["kind": "plan", "plan_id": Int(pl.d("id"))]) }.padding(.top, 8)
                }
            }
            if data != nil && !methods.isEmpty { GOutlined("＋ Nạp tiền vào ví") { askAmount() } }
            if data?.o("card") != nil { GOutlined("💳 Nạp bằng thẻ cào") { showCard = true } }
            SectionTitle("ĐƠN HÀNG GẦN ĐÂY")
            Remote(key: String(ordersTick), call: { await vm.api("orders") }) { d, reload in
                let rows = d.a("orders")
                if rows.isEmpty { Text("Chưa có đơn nào").font(.footnote).foregroundColor(p.tx3).padding(4) }
                ForEach(Array(rows.enumerated()), id: \.offset) { _, o in
                    let st = o.s("status")
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(o.s("code")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(o.s("created_at")).font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                Text(vnd(o.d("amount"))).fontWeight(.semibold).foregroundColor(p.tx)
                                Tag(statusLabel(st), st == "paid" ? K.good : (st == "pending" ? K.warn : .gray))
                            }
                        }
                        if st == "pending" {
                            Button("Hủy đơn") { vm.act("order_cancel", ["code": o.s("code")]) { _ in reload() } }
                                .font(.footnote).foregroundColor(K.danger).padding(.top, 4)
                        }
                    }
                }
            }
        }
        .task {
            let r = await vm.api("plans")
            if r.b("ok") { data = r } else { let m = r.s("message"); err = m.isEmpty ? "Không tải được danh sách gói" : m }
        }
        .formSheet($form)
        .confirmationDialog("Chọn cách thanh toán", isPresented: $choosing, titleVisibility: .visible) {
            ForEach(Array(methods.enumerated()), id: \.offset) { _, m in
                Button(m.s("name")) { if let r = pendingReq { place(r, m) } }
            }
            Button("Hủy", role: .cancel) { pendingReq = nil }
        }
        .sheet(isPresented: $showCard) {
            if let c = data?.o("card") {
                CardTopupView(card: c) { done in if done { ordersTick += 1 } }.environmentObject(vm)
            }
        }
        .sheet(item: $order) { o in orderSheet(o.r) }
    }

    private func statusLabel(_ s: String) -> String {
        switch s { case "paid": return "Đã thanh toán"; case "pending": return "Chờ thanh toán"; case "rejected": return "Bị từ chối"; case "expired": return "Hết hạn"; default: return "Đã hủy" }
    }

    private func askAmount() {
        form = FormSpec(title: "Nạp tiền vào ví", fields: [FF("amount", "Số tiền (VNĐ)", "", .number)], ok: "Tiếp tục", run: { f in
            let amt = (f["amount"] ?? "").filter { $0.isNumber }
            if amt.isEmpty { vm.say("Nhập số tiền") } else { start(["kind": "topup", "amount": amt]) }
        })
    }

    private func start(_ req: JSON) {
        if methods.count == 1 { place(req, methods[0]) } else { pendingReq = req; choosing = true }
    }

    private func place(_ req: JSON, _ m: JSON) {
        var r = req
        r["method_id"] = Int(m.d("id"))
        pendingReq = nil
        vm.act("order_create", r) { res in order = OrderInfo(r: res); ordersTick += 1 }
    }

    private func orderSheet(_ r: JSON) -> some View {
        let p = vm.pal
        let o = r.o("order"), info = r.o("pay_info")
        let lines = (info?["lines"] as? [Any]) ?? []
        return NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Hoàn tất thanh toán theo thông tin sau. Chạm vào một dòng để sao chép.").font(.footnote).foregroundColor(p.tx3)
                    ForEach(Array(lines.enumerated()), id: \.offset) { _, any in
                        if let ln = any as? [Any], ln.count >= 2, let k = ln[0] as? String, let v = ln[1] as? String, !v.trimmed.isEmpty {
                            Button { UIPasteboard.general.string = v; vm.say("Đã sao chép") } label: { KV(k, v) }
                        }
                    }
                    if let q = info?.s("qr"), q.hasPrefix("https://"), let url = URL(string: q) {
                        AsyncImage(url: url) { ph in if let im = ph.image { im.resizable().scaledToFit() } else { ProgressView() } }
                            .frame(maxWidth: .infinity)
                    }
                    if let l = info?.s("link"), l.hasPrefix("http"), let url = URL(string: l) {
                        GOutlined("Mở trang thanh toán") { openURL(url) }
                    }
                }.padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle("Đơn \(o?.s("code") ?? "") · \(vnd(o?.d("amount") ?? 0))").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Đã hiểu") { order = nil } } }
        }
        .tint(p.acc).preferredColorScheme(p.dark ? .dark : .light)
    }
}

struct CoinLogScreen: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        Page("Lịch sử coin") {
            Remote(call: { await vm.api("coins_log", ["limit": 60]) }) { d, _ in
                let rows = d.a("log")
                if rows.isEmpty { GCard { Text("Chưa có lượt sử dụng nào").foregroundColor(p.tx3) } }
                ForEach(Array(rows.enumerated()), id: \.offset) { _, r in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(r.s("model_alias").isEmpty ? r.s("source") : r.s("model_alias")).fontWeight(.medium).foregroundColor(p.tx)
                                Text("\(r.num("tokens_in")) vào · \(r.num("tokens_out")) ra").font(.caption).foregroundColor(p.tx3)
                                Text(r.s("created_at")).font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            Text("−" + String(format: "%.2f", r.d("coins"))).fontWeight(.semibold).foregroundColor(K.warn)
                        }
                    }
                }
            }
        }
    }
}

struct SecurityScreen: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        Page("Bảo mật") {
            MenuRow(icon: "🔑", title: "Đổi mật khẩu", action: { changePw() })
            MenuRow(icon: "✉️", title: "Đổi email", sub: vm.info?.s("email"), action: { changeEmail() })
            MenuRow(icon: "📱", title: "Đăng xuất khỏi mọi thiết bị", sub: "Thu hồi mọi phiên đăng nhập", action: {
                conf = ConfirmSpec(title: "Đăng xuất mọi thiết bị?", message: "Bạn sẽ phải đăng nhập lại trên tất cả thiết bị, kể cả thiết bị này.", ok: "Đăng xuất", danger: true, run: { vm.logout(all: true) })
            })
        }
        .formSheet($form).confirm($conf)
    }

    private func changePw() {
        form = FormSpec(title: "Đổi mật khẩu", fields: [FF("old", "Mật khẩu hiện tại", "", .secret), FF("n1", "Mật khẩu mới (6–72 ký tự)", "", .secret), FF("n2", "Nhập lại mật khẩu mới", "", .secret)], ok: "Đổi", run: { f in
            if f["n1"] != f["n2"] { vm.say("Mật khẩu nhập lại không khớp"); return }
            vm.act("change_password", ["old_password": f["old"] ?? "", "new_password": f["n1"] ?? ""])
        })
    }

    private func changeEmail() {
        form = FormSpec(title: "Đổi email", fields: [FF("email", "Email mới", vm.info?.s("email") ?? "", .email), FF("pw", "Mật khẩu để xác nhận", "", .secret)], ok: "Đổi", run: { f in
            vm.act("change_email", ["email": (f["email"] ?? "").trimmed, "password": f["pw"] ?? ""]) { _ in vm.reloadMe() }
        })
    }
}

struct TeamScreen: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var conf: ConfirmSpec?
    @State private var share: ShareItem?

    var body: some View {
        let p = vm.pal
        Page("Team One Bro") {
            Remote(call: { await vm.api("team") }) { d, reload in
                let t = d.o("team") ?? ["role": "none"]
                switch t.s("role") {
                case "owner": owner(t, reload)
                case "member":
                    GCard {
                        Text(t.s("name")).font(.title3.bold()).foregroundColor(p.tx)
                        KV("Chủ team", t.s("owner"))
                        KV("Pro đến", t.s("expires_at") + (t.b("alive") ? "  ·  còn \(Int(t.d("days_left"))) ngày" : ""))
                    }
                    GOutlined("Rời team", danger: true) {
                        conf = ConfirmSpec(title: "Rời team?", message: "Quyền Pro do team cấp sẽ bị thu hồi.", ok: "Rời team", danger: true, run: {
                            vm.act("team_leave") { _ in vm.reloadMe(); dismiss() }
                        })
                    }
                default:
                    GCard {
                        Text("Team One Bro").font(.title3.bold()).foregroundColor(p.tx)
                        Text("Chia sẻ Pro có thời hạn cho bạn bè: bạn là chủ team, gửi link mời và tất cả cùng dùng Pro đến hết hạn của team.").font(.footnote).foregroundColor(p.tx3).padding(.top, 4)
                    }
                    NavigationLink(value: Route.upgrade) {
                        Text("Mua gói Team").fontWeight(.semibold).foregroundColor(.white).frame(maxWidth: .infinity).frame(height: 44)
                            .background(p.acc).clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
            }
        }
        .confirm($conf)
        .sheet(item: $share) { s in ShareSheet(items: [s.text]) }
    }

    @ViewBuilder private func owner(_ t: JSON, _ reload: @escaping Reload) -> some View {
        let p = vm.pal
        let alive = t.b("alive")
        let pct = Int(t.d("percent"))
        let slots = Int(t.d("slots")), used = Int(t.d("used"))
        GCard {
            Text(t.s("name")).font(.title3.bold()).foregroundColor(p.tx)
            ProgressView(value: min(1, max(0, Double(pct) / 100))).tint(K.warn).padding(.vertical, 8)
            KV("Slot đã dùng", "\(used)/\(slots) (\(pct)%)")
            KV("Slot còn trống", String(max(0, slots - used)))
            let leftTxt: String = alive ? "  ·  còn " + String(Int(t.d("days_left"))) + " ngày" : "  ·  đã hết hạn"
            KV("Hết hạn", t.s("expires_at") + leftTxt, alive ? p.tx : K.danger)
        }
        SectionTitle("LINK MỜI")
        GCard {
            if let inv = t.o("invite") {
                Text(inv.s("url")).font(.footnote).foregroundColor(p.acc).textSelection(.enabled)
                Text("Hết hạn \(inv.s("expires_at")) · ai mở link và bấm \"Tham gia\" sẽ vào team").font(.caption).foregroundColor(p.tx3).padding(.vertical, 6)
                HStack(spacing: 8) {
                    GButton("Sao chép") { UIPasteboard.general.string = inv.s("url"); vm.say("Đã sao chép link mời") }
                    GOutlined("Chia sẻ") { share = ShareItem(text: "Vào Team One Bro của mình để dùng Pro: " + inv.s("url")) }
                }
                HStack {
                    Button("Tạo link mới") { vm.act("team_invite") { _ in reload() } }.foregroundColor(p.acc)
                    Spacer()
                    Button("Thu hồi") { vm.act("team_invite_revoke") { _ in reload() } }.foregroundColor(K.danger)
                }.font(.footnote).padding(.top, 4)
            } else {
                Text("Tạo link rồi gửi cho bạn bè — ai mở link và bấm \"Tham gia\" sẽ được cấp Pro đến hết hạn team (link dùng được 7 ngày, tối đa \(slots) thành viên).").font(.footnote).foregroundColor(p.tx3).padding(.bottom, 8)
                GButton("＋  Tạo link mời", enabled: alive) { vm.act("team_invite") { _ in reload() } }
            }
        }
        SectionTitle("THÀNH VIÊN")
        let mem = t.a("members")
        if mem.isEmpty { GCard { Text("Chưa có thành viên nào").foregroundColor(p.tx3) } }
        ForEach(Array(mem.enumerated()), id: \.offset) { _, m in
            GCard {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(m.s("username")).fontWeight(.semibold).foregroundColor(p.tx)
                        if !m.s("plan_expire_date").isEmpty { Text("Pro đến \(m.s("plan_expire_date"))").font(.caption).foregroundColor(p.tx3) }
                    }
                    Spacer()
                    Button("Xóa") {
                        conf = ConfirmSpec(title: "Xóa \(m.s("username")) khỏi team?", message: "Quyền Pro do team cấp cho người này sẽ bị thu hồi.", ok: "Xóa", danger: true, run: {
                            vm.act("team_remove", ["member_id": Int(m.d("user_id"))]) { _ in reload() }
                        })
                    }.foregroundColor(K.danger)
                }
            }
        }
        Text("Gia hạn team bằng cách mua lại gói Team ở mục Nâng cấp Pro & thanh toán — hạn mới áp dụng cho mọi thành viên.").font(.caption).foregroundColor(p.tx3).padding(4)
    }
}
