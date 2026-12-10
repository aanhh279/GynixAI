import SwiftUI

/// Gom mọi ô nhập của form thành JSON (cắt khoảng trắng) để gửi đúng tên trường như form web.
private func formJson(_ f: [String: String]) -> JSON {
    var o: JSON = [:]
    for (k, v) in f { o[k] = v.trimmed }
    return o
}

private func bool1(_ d: JSON, _ k: String) -> Bool { Int(d.d(k)) == 1 }

struct FilterChips: View {
    @EnvironmentObject var vm: AppModel
    let items: [(String, String)]
    @Binding var selected: String
    var body: some View {
        let p = vm.pal
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(items, id: \.0) { it in
                    Button { selected = it.0 } label: {
                        Text(it.1).font(.footnote.weight(.semibold)).foregroundColor(selected == it.0 ? .white : p.tx2)
                            .padding(.horizontal, 12).padding(.vertical, 7)
                            .background(selected == it.0 ? p.acc : p.sf2).clipShape(Capsule())
                            .overlay(Capsule().stroke(selected == it.0 ? p.acc : p.br, lineWidth: 1))
                    }
                }
            }
        }
    }
}

/// Hàng có công tắc bật/tắt gọi thao tác admin.
private struct SwitchRow: View {
    @EnvironmentObject var vm: AppModel
    let on: Bool
    let action: (Bool) -> Void
    var body: some View {
        Toggle("", isOn: Binding(get: { on }, set: { action($0) })).labelsHidden().tint(vm.pal.acc)
    }
}

// MARK: Trang chủ quản trị
struct AdminHome: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        Page("Quản trị hệ thống") {
            Remote(call: { await vm.adminApi("dashboard") }) { d, _ in
                let st = d.o("stats") ?? [:]
                let cells: [(String, String)] = [
                    ("👥 Người dùng", st.num("users_total")), ("⭐ Gói Pro", st.num("users_pro")),
                    ("🆕 Mới 24 giờ", st.num("new_24h")), ("🟢 Hoạt động 24 giờ", st.num("active_24h")),
                    ("💬 Yêu cầu hôm nay", st.num("requests_today")), ("🪙 Coin hôm nay", st.num("coins_today")),
                    ("🧾 Đơn chờ duyệt", st.num("orders_pending")), ("🚫 Bị khóa", st.num("users_banned")),
                    ("💰 Doanh thu 30 ngày", st.num("revenue_30d") + "đ"), ("🗂 Phiên chat", st.num("chat_sessions"))
                ]
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                    ForEach(cells, id: \.0) { c in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(c.0).font(.caption).foregroundColor(p.tx3)
                            Text(c.1).font(.title3.bold()).foregroundColor(p.tx)
                        }
                        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
                        .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 14))
                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(p.br, lineWidth: 1))
                    }
                }
                if st["register_open"] != nil, !st.b("register_open") { GCard { Text("⚠️ Đăng ký trên app đang TẮT").foregroundColor(K.warn) } }
            }
            SectionTitle("QUẢN LÝ")
            Group {
                MenuRow(icon: "👥", title: "Người dùng", sub: "Tìm kiếm, khóa, nâng gói, xem hội thoại", route: .adminUsers)
                MenuRow(icon: "🧾", title: "Đơn thanh toán", sub: "Duyệt hoặc từ chối đơn", route: .adminOrders)
                MenuRow(icon: "🔔", title: "Thông báo", sub: "Gửi tới một người hoặc tất cả", route: .adminNotifs)
                MenuRow(icon: "🎟", title: "Key dùng thử Pro", route: .adminTrial)
                MenuRow(icon: "🪙", title: "Giá & Coin", sub: "Coin mỗi ngày, giá token, giới hạn", route: .adminCoin)
                MenuRow(icon: "📦", title: "Gói thanh toán", sub: "Tạo, sửa, xóa gói Pro / Team", route: .adminPlans)
                MenuRow(icon: "💳", title: "Cổng thanh toán", sub: "Ngân hàng, ví điện tử, crypto, link", route: .adminMethods)
                MenuRow(icon: "🧠", title: "AI chính", sub: "Model mặc định, key Gemini chính, gói Free / Pro", route: .adminAiMain)
                MenuRow(icon: "🤖", title: "Model AI", sub: "Bật tắt, giá riêng, nhóm, alias, đồng bộ", route: .adminModels)
                MenuRow(icon: "📦", title: "Phiên bản ứng dụng", sub: "Tải IPA/APK lên, ép người dùng cập nhật", route: .adminVersions)
                MenuRow(icon: "📝", title: "Prompt theo model", sub: "Prompt riêng cho từng model, thay sys.txt", route: .adminPrompts)
                MenuRow(icon: "🔐", title: "Key nhà cung cấp AI", route: .adminProvKeys)
                MenuRow(icon: "🔌", title: "API Developer", sub: "Cài đặt và key của người dùng", route: .adminDev)
                MenuRow(icon: "👥", title: "Team", sub: "Danh sách và giải tán team", route: .adminTeams)
                MenuRow(icon: "⚙️", title: "Cài đặt khác", route: .adminSettings)
                MenuRow(icon: "📜", title: "Nhật ký quản trị", route: .adminAudit)
            }
        }
    }
}

// MARK: Người dùng
struct AdminUsers: View {
    @EnvironmentObject var vm: AppModel
    @State private var q = ""
    @State private var filter = "all"
    @State private var users: [JSON] = []
    @State private var total = 0
    @State private var page = 1
    @State private var loading = false
    @State private var err: String?

    private func load(_ p: Int) async {
        loading = true
        let r = await vm.adminApi("users", ["q": q.trimmed, "filter": filter, "page": p, "per_page": 20])
        loading = false
        if r.b("ok") {
            let l = r.a("users")
            users = p == 1 ? l : users + l
            total = Int(r.d("total")); page = p; err = nil
        } else { let m = r.s("message"); err = m.isEmpty ? "Lỗi tải danh sách" : m }
    }

    var body: some View {
        let p = vm.pal
        Page("Người dùng") {
            TextField("Tìm theo tên hoặc email", text: $q)
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                .padding(.horizontal, 12).padding(.vertical, 10).background(p.sf2).foregroundColor(p.tx)
                .clipShape(RoundedRectangle(cornerRadius: 12)).overlay(RoundedRectangle(cornerRadius: 12).stroke(p.br, lineWidth: 1))
            FilterChips(items: [("all", "Tất cả"), ("pro", "Pro"), ("free", "Free"), ("banned", "Bị khóa"), ("admin", "Admin"), ("flagged", "Gắn cờ")], selected: $filter)
            if let e = err { Text(e).foregroundColor(K.danger) }
            ForEach(Array(users.enumerated()), id: \.offset) { _, u in
                NavigationLink(value: Route.adminUser(u.s("username"))) {
                    GCard {
                        HStack(spacing: 12) {
                            AvatarView(name: u.s("username"), size: 40)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(u.s("username")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(u.s("email")).font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            HStack(spacing: 4) {
                                if bool1(u, "is_admin") { Tag("ADMIN", K.danger) }
                                if bool1(u, "is_banned") { Tag("KHÓA", K.danger) }
                                if bool1(u, "flagged") { Tag("🚩", K.warn) }
                                Tag(bool1(u, "is_pro") ? "PRO" : "FREE", bool1(u, "is_pro") ? K.warn : .gray)
                            }
                        }
                    }
                }
            }
            if loading { ProgressView().frame(maxWidth: .infinity).padding(12) }
            if !loading && users.isEmpty && err == nil { Text("Không có người dùng phù hợp").foregroundColor(p.tx3) }
            if !users.isEmpty { Text("Hiển thị \(users.count) / \(total)").font(.caption).foregroundColor(p.tx3) }
            if !loading && users.count < total { GOutlined("Tải thêm") { Task { await load(page + 1) } } }
        }
        .task(id: q + "|" + filter) {
            if !users.isEmpty { try? await Task.sleep(nanoseconds: 300_000_000) } else { try? await Task.sleep(nanoseconds: 300_000_000) }
            if Task.isCancelled { return }
            await load(1)
        }
    }
}

struct AdminUserDetail: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    let name: String
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?

    var body: some View {
        let p = vm.pal
        Page(name) {
            Remote(key: name, call: { await vm.adminApi("user", ["target_user": name]) }) { d, reload in
                let u = d.o("user") ?? [:]
                let banned = bool1(u, "is_banned")
                GCard {
                    HStack(spacing: 14) {
                        AvatarView(name: name, size: 56)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(name).font(.title3.bold()).foregroundColor(p.tx)
                            Text(u.s("email")).font(.footnote).foregroundColor(p.tx3)
                            HStack(spacing: 6) {
                                Tag(bool1(u, "is_pro") ? "PRO" : "FREE", bool1(u, "is_pro") ? K.warn : .gray)
                                if bool1(u, "is_admin") { Tag("ADMIN", K.danger) }
                                if banned { Tag("BỊ KHÓA", K.danger) }
                                if bool1(u, "flagged") { Tag("🚩 Gắn cờ", K.warn) }
                            }
                        }
                    }
                }
                GCard {
                    KV("Hết hạn Pro", u.s("plan_expire_date").isEmpty ? "—" : u.s("plan_expire_date"))
                    KV("Coin đã dùng", u.num("coins_used"))
                    KV("Token đã dùng", "\(u.num("tokens_used")) / \(u.num("tokens_limit"))")
                    KV("Số dư ví", u.num("money") + "đ")
                    KV("Tổng đã nạp", u.num("total_paid") + "đ")
                    KV("Thiết bị đang đăng nhập", String(Int(d.d("devices"))))
                    KV("Đăng ký", u.s("created_at"))
                    KV("Đăng nhập gần nhất", u.s("last_login").isEmpty ? "—" : u.s("last_login"))
                    KV("Google / Discord", (bool1(u, "has_google") ? "✓" : "✗") + " / " + (bool1(u, "has_discord") ? "✓" : "✗"))
                    if banned { KV("Lý do khóa", u.s("ban_reason"), K.danger) }
                    if banned && !u.s("ban_expires_at").isEmpty { KV("Khóa đến", u.s("ban_expires_at"), K.danger) }
                    if !u.s("flag_note").isEmpty { KV("Ghi chú cờ", u.s("flag_note"), K.warn) }
                }
                SectionTitle("THAO TÁC")
                let actions: [(String, Bool, String)] = [
                    ("⭐ Nâng Pro", false, "upgrade"), ("⬇ Hạ về Free", false, "downgrade"),
                    banned ? ("✅ Mở khóa", false, "unban") : ("🚫 Khóa", true, "ban"),
                    ("♻ Reset token", false, "reset"), ("📱 Đăng xuất thiết bị", false, "revoke"),
                    ("💵 Cộng/trừ ví", false, "money"), ("🔔 Gửi thông báo", false, "notif"),
                    ("🚩 Gắn cờ", false, "flag"), ("👁 Xem hội thoại", false, "chat"), ("🗑 Xóa tài khoản", true, "delete")
                ]
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)], spacing: 8) {
                    ForEach(actions, id: \.2) { a in
                        GOutlined(a.0, danger: a.1) { act(a.2, u, reload) }
                    }
                }
                let orders = d.a("orders")
                if !orders.isEmpty {
                    SectionTitle("ĐƠN GẦN ĐÂY")
                    ForEach(Array(orders.enumerated()), id: \.offset) { _, o in GCard { KV(o.s("code"), o.num("amount") + "đ · " + o.s("status")) } }
                }
                let log = d.a("coin_log")
                if !log.isEmpty {
                    SectionTitle("DÙNG COIN GẦN ĐÂY")
                    GCard {
                        ForEach(Array(log.enumerated()), id: \.offset) { _, r in
                            let who: String = r.s("model_alias").isEmpty ? r.s("source") : r.s("model_alias")
                            let left: String = who + " · " + r.s("created_at")
                            let cost: String = "−" + String(format: "%.2f", r.d("coins"))
                            KV(left, cost)
                        }
                    }
                }
            }
        }
        .navigationDestination(isPresented: $pushChat) { AdminChatView(name: name).environmentObject(vm) }
        .formSheet($form).confirm($conf)
    }

    private func act(_ key: String, _ u: JSON, _ reload: @escaping Reload) {
        let target: JSON = ["target_user": name]
        func adm(_ action: String, _ params: JSON? = nil) { vm.adm(action, params ?? target) { _ in reload() } }
        switch key {
        case "unban": adm("unban_user")
        case "upgrade":
            form = FormSpec(title: "Nâng \(name) lên Pro", fields: [FF("days", "Số ngày", "30", .number)], ok: "Nâng cấp", run: { f in
                adm("upgrade_user", ["target_user": name, "days": Int(f["days"] ?? "") ?? 30])
            })
        case "ban":
            form = FormSpec(title: "Khóa \(name)", fields: [FF("reason", "Lý do", "Vi phạm điều khoản"), FF("hours", "Thời hạn (giờ, 0 = vĩnh viễn)", "0", .number)], ok: "Khóa", run: { f in
                let h = Int(f["hours"] ?? "") ?? 0
                adm("ban_user", ["target_user": name, "reason": f["reason"] ?? "", "duration_val": h, "duration_unit": h > 0 ? "hour" : "permanent"])
            })
        case "money":
            form = FormSpec(title: "Cộng/trừ số dư ví", fields: [FF("delta", "Số tiền (âm để trừ)", "", .number), FF("reason", "Lý do")], ok: "Áp dụng", run: { f in
                adm("bu_money", ["target_user": name, "delta": (f["delta"] ?? "").trimmed, "reason": f["reason"] ?? ""])
            })
        case "notif":
            form = FormSpec(title: "Gửi thông báo cho \(name)", fields: [FF("title", "Tiêu đề"), FF("body", "Nội dung", "", .multiline)], ok: "Gửi", run: { f in
                adm("send_notif", ["target": name, "title": f["title"] ?? "", "body": f["body"] ?? ""])
            })
        case "flag":
            form = FormSpec(title: "Gắn cờ theo dõi", fields: [FF("note", "Ghi chú (để trống = gỡ cờ)", u.s("flag_note"))], ok: "Lưu", run: { f in
                let note = (f["note"] ?? "").trimmed
                adm("bu_flag", ["target_user": name, "flag_on": note.isEmpty ? 0 : 1, "flag_note": note])
            })
        case "chat":
            form = FormSpec(title: "Xem hội thoại của \(name)", fields: [FF("reason", "Lý do (bắt buộc, ≥ 10 ký tự, được ghi nhật ký)", "", .multiline)], ok: "Xem", run: { f in
                vm.run({ await vm.adminApi("chat_view", ["target_user": name, "reason": (f["reason"] ?? "").trimmed, "n": 100]) }) { r in
                    vm.adminChatRows = r.a("messages")
                    pushChat = true
                }
            })
        case "downgrade":
            conf = ConfirmSpec(title: "Hạ \(name) về Free?", message: "Gói Pro sẽ bị gỡ ngay.", ok: "Hạ gói", danger: true, run: { adm("downgrade_user") })
        case "reset":
            conf = ConfirmSpec(title: "Reset token đã dùng?", message: "Đưa số token đã dùng của \(name) về 0.", ok: "Reset", run: { adm("reset_tokens") })
        case "revoke":
            conf = ConfirmSpec(title: "Đăng xuất \(name) khỏi mọi thiết bị?", message: "Mọi phiên đăng nhập của người này sẽ bị thu hồi.", ok: "Thu hồi", danger: true, run: { adm("revoke_sessions") })
        case "delete":
            conf = ConfirmSpec(title: "Xóa tài khoản \(name)?", message: "Hành động này không thể hoàn tác.", ok: "Xóa vĩnh viễn", danger: true, run: {
                vm.adm("delete_user", target) { _ in dismiss() }
            })
        default: break
        }
    }

    @State private var pushChat = false
}

struct AdminChatView: View {
    @EnvironmentObject var vm: AppModel
    let name: String
    var body: some View {
        let p = vm.pal
        Page("Hội thoại: \(name)") {
            GCard { Text("🔒 Lượt xem này đã được ghi vào nhật ký quản trị cùng lý do của bạn.").font(.footnote).foregroundColor(K.warn) }
            if vm.adminChatRows.isEmpty { Text("Người dùng này chưa có hội thoại nào được lưu.").foregroundColor(p.tx3) }
            ForEach(Array(vm.adminChatRows.enumerated()), id: \.offset) { _, m in
                GCard {
                    Text("\(m.s("model_alias")) · \(m.s("created_at")) · \(m.num("tokens_in"))→\(m.num("tokens_out")) token").font(.caption).foregroundColor(p.tx3)
                    Text("👤 " + m.s("prompt")).foregroundColor(p.tx).padding(.top, 6).textSelection(.enabled)
                    Text("🤖 " + m.s("reply")).foregroundColor(p.tx2).padding(.top, 6).textSelection(.enabled)
                }
            }
        }
    }
}

// MARK: Thông báo hệ thống
struct AdminNotifs: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Thông báo hệ thống") {
            Remote(call: { await vm.adminApi("notifications") }) { d, reload in
                GButton("＋  Gửi thông báo mới") {
                    form = FormSpec(title: "Gửi thông báo", fields: [FF("target", "Người nhận (tên đăng nhập hoặc __all__)", "__all__"), FF("title", "Tiêu đề"), FF("body", "Nội dung", "", .multiline)], ok: "Gửi", run: { f in
                        vm.adm("send_notif", ["target": (f["target"] ?? "").trimmed, "title": f["title"] ?? "", "body": f["body"] ?? ""]) { _ in reload() }
                    })
                }
                GOutlined("Xóa toàn bộ thông báo", danger: true) {
                    conf = ConfirmSpec(title: "Xóa toàn bộ thông báo?", message: "Thông báo của mọi người dùng sẽ bị xóa.", ok: "Xóa hết", danger: true, run: {
                        vm.adm("del_all_notif") { _ in reload() }
                    })
                }
                ForEach(Array(d.a("notifications").enumerated()), id: \.offset) { _, n in
                    GCard {
                        HStack(alignment: .top, spacing: 10) {
                            Text(n.s("icon").isEmpty ? "🔔" : n.s("icon")).font(.system(size: 20))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(n.s("title")).fontWeight(.semibold).foregroundColor(p.tx)
                                if !n.s("body").isEmpty { Text(n.s("body")).font(.footnote).foregroundColor(p.tx3) }
                                Text("→ \(n.s("username")) · \(n.s("created_at"))").font(.caption).foregroundColor(p.tx3).padding(.top, 4)
                            }
                            Spacer()
                            Button("✕") { vm.adm("del_notif", ["notif_id": Int(n.d("id"))]) { _ in reload() } }.foregroundColor(K.danger)
                        }
                        Button("Xóa cho tất cả người nhận (cùng nội dung)") {
                            vm.adm("ndel_group", ["g_title": n.s("title"), "g_body": n.s("body"), "g_icon": n.s("icon"), "g_time": String(n.s("created_at").prefix(16))]) { _ in reload() }
                        }.font(.caption).foregroundColor(K.danger)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }
}

// MARK: Key dùng thử Pro
struct AdminTrial: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var made: ShareItem?
    var body: some View {
        let p = vm.pal
        Page("Key dùng thử Pro") {
            Remote(call: { await vm.adminApi("trial_keys") }) { d, reload in
                GButton("＋  Tạo key mới") {
                    form = FormSpec(title: "Tạo key dùng thử", fields: [FF("qty", "Số lượng (1–50)", "1", .number), FF("days", "Số ngày Pro", "2", .number), FF("note", "Ghi chú")], ok: "Tạo", run: { f in
                        vm.adm("gen_trial_key", ["qty": Int(f["qty"] ?? "") ?? 1, "days": Int(f["days"] ?? "") ?? 2, "note": f["note"] ?? ""]) { r in
                            let keys = ((r["keys"] as? [Any]) ?? []).compactMap { $0 as? String }
                            if !keys.isEmpty { made = ShareItem(text: keys.joined(separator: "\n")) }
                            reload()
                        }
                    })
                }
                GOutlined("Xóa các key đã dùng") { vm.adm("del_used_trial_keys") { _ in reload() } }
                ForEach(Array(d.a("keys").enumerated()), id: \.offset) { _, k in
                    GCard {
                        Text(k.s("key_code")).font(.system(.footnote, design: .monospaced)).fontWeight(.semibold).foregroundColor(p.tx).textSelection(.enabled)
                        Text("\(Int(k.d("duration_days"))) ngày" + (k.s("note").isEmpty ? "" : " · " + k.s("note"))).font(.caption).foregroundColor(p.tx3)
                        if bool1(k, "is_used") { Text("Đã dùng bởi \(k.s("used_by")) lúc \(k.s("used_at"))").font(.caption).foregroundColor(K.good) }
                        HStack {
                            Button("Sao chép") { UIPasteboard.general.string = k.s("key_code"); vm.say("Đã sao chép") }.foregroundColor(p.acc)
                            Spacer()
                            Button("Xóa") { vm.adm("del_trial_key", ["id": Int(k.d("id"))]) { _ in reload() } }.foregroundColor(K.danger)
                        }.font(.footnote).padding(.top, 2)
                    }
                }
            }
        }
        .formSheet($form)
        .sheet(item: $made) { m in
            VStack(spacing: 14) {
                Text("Đã tạo key").font(.headline)
                ScrollView { Text(m.text).font(.system(.footnote, design: .monospaced)).textSelection(.enabled).frame(maxWidth: .infinity, alignment: .leading) }
                Button("Sao chép tất cả") { UIPasteboard.general.string = m.text; vm.say("Đã sao chép tất cả"); made = nil }.fontWeight(.semibold)
            }.padding(24).presentationDetents([.medium, .large])
        }
    }
}

// MARK: Key nhà cung cấp AI
struct AdminProvKeys: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Key nhà cung cấp AI") {
            Remote(call: { await vm.adminApi("provider_keys") }) { d, reload in
                GCard { Text("Key đầy đủ không bao giờ hiển thị trong app, chỉ thấy 4 ký tự cuối.").font(.footnote).foregroundColor(p.tx3) }
                GButton("＋  Thêm key") {
                    form = FormSpec(title: "Thêm key nhà cung cấp", fields: [FF("provider", "Nhà cung cấp (google = Gemini, openai, groq...)"), FF("key_label", "Nhãn"), FF("new_key", "API key", "", .secret)], ok: "Thêm", run: { f in
                        vm.adm("ai_add_key", formJson(f)) { _ in reload() }
                    })
                }
                ForEach(Array(d.a("keys").enumerated()), id: \.offset) { _, k in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(k.s("provider")) · \(k.s("label").isEmpty ? "không nhãn" : k.s("label"))").fontWeight(.semibold).foregroundColor(p.tx)
                                Text(k.s("key_hint")).font(.footnote).foregroundColor(p.acc)
                                Text("\(k.num("usage_count")) lượt · \(k.num("fail_count")) lỗi").font(.caption).foregroundColor(p.tx3)
                                if !k.s("last_error").isEmpty { Text(k.s("last_error")).font(.caption).foregroundColor(K.danger) }
                                if !k.s("cooldown_until").isEmpty { Text("Tạm nghỉ đến \(k.s("cooldown_until"))").font(.caption).foregroundColor(K.warn) }
                            }
                            Spacer()
                            SwitchRow(on: bool1(k, "is_active")) { _ in vm.adm("ai_toggle_key", ["id": Int(k.d("id"))]) { _ in reload() } }
                        }
                        Button("Xóa key") {
                            conf = ConfirmSpec(title: "Xóa key \(k.s("key_hint"))?", message: "Model dùng nhà cung cấp này có thể ngừng hoạt động nếu hết key.", ok: "Xóa", danger: true, run: {
                                vm.adm("ai_del_key", ["id": Int(k.d("id"))]) { _ in reload() }
                            })
                        }.font(.footnote).foregroundColor(K.danger)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }
}

// MARK: Đơn thanh toán
struct AdminOrders: View {
    @EnvironmentObject var vm: AppModel
    @State private var status = "pending"
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Đơn thanh toán") {
            FilterChips(items: [("pending", "Chờ duyệt"), ("paid", "Đã thanh toán"), ("rejected", "Từ chối"), ("expired", "Hết hạn"), ("cancelled", "Đã hủy"), ("", "Tất cả")], selected: $status)
            Remote(key: status, call: { await vm.adminApi("orders", ["status": status]) }) { d, reload in
                let rows = d.a("orders")
                if rows.isEmpty { Text("Không có đơn nào").foregroundColor(p.tx3) }
                ForEach(Array(rows.enumerated()), id: \.offset) { _, o in
                    let st = o.s("status")
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(o.s("code")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text("\(o.s("username")) · \(o.s("kind"))").font(.caption).foregroundColor(p.tx3)
                                Text(o.s("created_at")).font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                Text(o.num("amount") + "đ").fontWeight(.bold).foregroundColor(p.tx)
                                Tag(st, st == "paid" ? K.good : (st == "pending" ? K.warn : .gray))
                            }
                        }
                        if !o.s("user_note").isEmpty { Text("Ghi chú: \(o.s("user_note"))").font(.caption).foregroundColor(p.tx3) }
                        if st == "pending" {
                            HStack(spacing: 8) {
                                GOutlined("✓ Duyệt") {
                                    conf = ConfirmSpec(title: "Duyệt đơn \(o.s("code"))?", message: "Xác nhận đã nhận \(o.num("amount"))đ. Gói/ví của \(o.s("username")) sẽ được cập nhật.", ok: "Duyệt", run: {
                                        vm.adm("bo_approve", ["id": Int(o.d("id")), "paid_amount": Int64(o.d("amount"))]) { _ in reload() }
                                    })
                                }
                                GOutlined("✕ Từ chối", danger: true) {
                                    form = FormSpec(title: "Từ chối đơn \(o.s("code"))", fields: [FF("note", "Lý do")], ok: "Từ chối", run: { f in
                                        vm.adm("bo_reject", ["id": Int(o.d("id")), "note": f["note"] ?? ""]) { _ in reload() }
                                    })
                                }
                            }.padding(.top, 8)
                        }
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }
}

// MARK: Cài đặt khác (chỉ xem + công tắc đăng ký)
struct AdminSettings: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        Page("Cài đặt") {
            Remote(call: { await vm.adminApi("settings") }) { d, reload in
                let s = d.o("settings") ?? [:]
                GCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Cho phép đăng ký trên app").fontWeight(.semibold).foregroundColor(p.tx)
                            Text("Tắt khi bị tấn công tạo tài khoản hàng loạt").font(.caption).foregroundColor(p.tx3)
                        }
                        Spacer()
                        SwitchRow(on: s.s("app_register_open") != "0") { on in vm.adm("set_register_open", ["open": on ? 1 : 0]) { _ in reload() } }
                    }
                }
                SectionTitle("THÔNG SỐ HỆ THỐNG (chỉ xem — giá/coin chỉnh ở mục Giá & Coin)")
                GCard {
                    let keys = s.keys.filter { $0 != "app_register_open" }.sorted()
                    if keys.isEmpty { Text("Không có dữ liệu").foregroundColor(p.tx3) }
                    ForEach(keys, id: \.self) { KV($0, s.s($0)) }
                }
            }
        }
    }
}

// MARK: Nhật ký quản trị
struct AdminAudit: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        Page("Nhật ký quản trị") {
            Remote(call: { await vm.adminApi("audit") }) { d, _ in
                ForEach(Array(d.a("audit").enumerated()), id: \.offset) { _, a in
                    GCard {
                        HStack {
                            Text(a.s("action")).fontWeight(.semibold).foregroundColor(p.acc)
                            Spacer()
                            Text(a.s("created_at")).font(.system(size: 11)).foregroundColor(p.tx3)
                        }
                        Text(a.s("admin") + (a.s("target").isEmpty ? "" : " → " + a.s("target"))).font(.footnote).foregroundColor(p.tx)
                        if !a.s("detail").isEmpty { Text(a.s("detail")).font(.caption).foregroundColor(p.tx3) }
                    }
                }
            }
        }
    }
}

// MARK: AI chính
struct AdminAiMain: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    var body: some View {
        let p = vm.pal
        Page("AI chính") {
            Remote(call: { await vm.adminApi("ai_main") }) { d, reload in
                GCard {
                    Text("Model chính (mặc định cho mọi người dùng)").font(.caption).foregroundColor(p.tx3)
                    Text(d.s("main_model_name").isEmpty ? "Chưa đặt" : d.s("main_model_name")).font(.title3.bold()).foregroundColor(p.tx)
                    Text(d.s("main_model_id")).font(.caption).foregroundColor(p.tx3)
                    Text("Free chỉ dùng model gói FREE. Pro dùng model PRO trước; hết lượt thì tự chuyển sang model FREE dùng chung.").font(.caption).foregroundColor(p.tx3).padding(.top, 8)
                }
                GCard {
                    Text("Key Gemini chính").font(.caption).foregroundColor(p.tx3)
                    if let k = d.o("key") {
                        Text(k.s("key_hint")).fontWeight(.semibold).foregroundColor(p.acc)
                        Text("\(k.num("usage_count")) lượt · \(k.num("fail_count")) lỗi").font(.caption).foregroundColor(p.tx3)
                        if !k.s("last_error").isEmpty { Text(k.s("last_error")).font(.caption).foregroundColor(K.danger) }
                    } else { Text("Chưa có key chính").foregroundColor(K.warn) }
                    Text("Key được server mã hóa và không bao giờ gửi ngược về app. Lưu key mới sẽ được gọi thử Gemini trước.").font(.caption).foregroundColor(p.tx3).padding(.vertical, 6)
                    HStack(spacing: 10) {
                        GButton("Đổi key") {
                            form = FormSpec(title: "Đổi key Gemini chính", fields: [FF("api_key", "API key Gemini (AIzaSy… hoặc AQ.…)", "", .secret)], ok: "Kiểm tra & lưu", run: { f in
                                vm.adm("ai_main_set_key", ["api_key": (f["api_key"] ?? "").trimmed]) { _ in reload() }
                            })
                        }
                        GOutlined("Kiểm tra") { vm.adm("ai_main_test") }
                    }
                }
                SectionTitle("MODEL THEO GÓI")
                ForEach(Array(d.a("models").enumerated()), id: \.offset) { _, m in
                    let paid = m.s("tier") == "paid", active = m.b("active"), main = m.b("main")
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(m.s("name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(m.s("provider") + " · " + m.s("model_id")).font(.caption).foregroundColor(p.tx3)
                                HStack(spacing: 6) {
                                    if main { Tag("CHÍNH", p.acc) }
                                    Tag(paid ? "PRO" : "FREE", paid ? K.warn : K.good)
                                }.padding(.top, 4)
                            }
                            Spacer()
                            SwitchRow(on: active) { on in vm.adm("ai_main_active", ["alias": m.s("alias"), "active": on ? "1" : "0"]) { _ in reload() } }
                        }
                        HStack {
                            if active && !main { Button("Đặt làm chính") { vm.adm("ai_main_set_model", ["alias": m.s("alias")]) { _ in reload() } }.foregroundColor(p.acc) }
                            Spacer()
                            Button(paid ? "Chuyển sang FREE" : "Chuyển sang PRO") { vm.adm("ai_main_tier", ["alias": m.s("alias"), "tier": paid ? "free" : "paid"]) { _ in reload() } }.foregroundColor(p.acc)
                        }.font(.footnote).padding(.top, 4)
                    }
                }
                GOutlined("＋  Thêm Gemini 3.1 Flash Lite (FREE) + 3.5 Flash (PRO)") { vm.adm("ai_main_seed") { _ in reload() } }
                HStack(spacing: 10) {
                    GOutlined("＋  Model Google FREE") { addModel("free", reload) }
                    GOutlined("＋  Model Google PRO") { addModel("paid", reload) }
                }
            }
        }
        .formSheet($form)
    }

    private func addModel(_ tier: String, _ reload: @escaping Reload) {
        form = FormSpec(title: tier == "paid" ? "Thêm model Google (PRO)" : "Thêm model Google (FREE)", fields: [FF("model_id", "ID model (vd: gemini-4-hydrogen)"), FF("display_name", "Tên hiển thị (tuỳ chọn)")], ok: "Thêm", run: { f in
            vm.adm("ai_add_model", ["provider": "google", "model_id": (f["model_id"] ?? "").trimmed, "display_name": (f["display_name"] ?? "").trimmed, "tier": tier]) { _ in reload() }
        })
    }
}

// MARK: Giá & Coin
struct AdminCoin: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    var body: some View {
        let p = vm.pal
        Page("Giá & Coin") {
            Remote(call: { await vm.adminApi("settings") }) { d, reload in
                let s = d.o("settings") ?? [:]
                let v: (String, String) -> String = { k, def in s.s(k).isEmpty ? def : s.s(k) }
                GCard {
                    Text("Mức hiện tại").fontWeight(.semibold).foregroundColor(p.tx)
                    KV("Coin mỗi ngày — Free", v("coin_daily_free", "20"))
                    KV("Coin mỗi ngày — Pro", v("coin_daily_pro", "0") == "0" ? "Không giới hạn" : v("coin_daily_pro", "0"))
                    let inP: String = v("coin_in_price", "2.6"), inU: String = v("coin_in_unit", "100000")
                    let outP: String = v("coin_out_price", "4.75"), outU: String = v("coin_out_unit", "4000")
                    KV("Giá đầu vào", "\(inP) coin / \(inU) token")
                    KV("Giá đầu ra", "\(outP) coin / \(outU) token")
                    KV("Tối đa token vào / ra mỗi lượt", v("max_in_tokens", "100000") + " / " + v("max_out_tokens", "4000"))
                    KV("Lưu hội thoại chống lạm dụng", v("chat_log_days", "14") + " ngày (0 = tắt)")
                    KV("Đơn chờ thanh toán hết hạn sau", v("order_ttl_hours", "24") + " giờ")
                }
                GButton("✏️  Chỉnh sửa giá & coin") {
                    form = FormSpec(title: "Giá & Coin", fields: [
                        FF("coin_daily_free", "Coin mỗi ngày — Free", v("coin_daily_free", "20"), .decimal),
                        FF("coin_daily_pro", "Coin mỗi ngày — Pro (0 = không giới hạn)", v("coin_daily_pro", "0"), .decimal),
                        FF("coin_in_price", "Giá đầu vào (coin)", v("coin_in_price", "2.6"), .decimal),
                        FF("coin_in_unit", "… cho mỗi bao nhiêu token vào", v("coin_in_unit", "100000"), .number),
                        FF("coin_out_price", "Giá đầu ra (coin)", v("coin_out_price", "4.75"), .decimal),
                        FF("coin_out_unit", "… cho mỗi bao nhiêu token ra", v("coin_out_unit", "4000"), .number),
                        FF("max_in_tokens", "Tối đa token vào mỗi lượt", v("max_in_tokens", "100000"), .number),
                        FF("max_out_tokens", "Tối đa token ra mỗi lượt", v("max_out_tokens", "4000"), .number),
                        FF("chat_log_days", "Số ngày lưu hội thoại (0–365)", v("chat_log_days", "14"), .number),
                        FF("order_ttl_hours", "Đơn hết hạn sau (giờ)", v("order_ttl_hours", "24"), .number)
                    ], ok: "Lưu", run: { f in vm.adm("bc_save", formJson(f)) { _ in reload() } })
                }
                GCard { Text("Thay đổi áp dụng ngay cho mọi lượt chat và API tiếp theo. Giá riêng của từng model chỉnh trong mục Model AI.").font(.caption).foregroundColor(p.tx3) }
            }
        }
        .formSheet($form)
    }
}

// MARK: Gói thanh toán
struct AdminPlans: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Gói thanh toán") {
            Remote(call: { await vm.adminApi("plans") }) { d, reload in
                GButton("＋  Thêm gói") { edit(nil, reload) }
                let plans = d.a("plans")
                if plans.isEmpty { Text("Chưa có gói nào").foregroundColor(p.tx3) }
                ForEach(Array(plans.enumerated()), id: \.offset) { _, pl in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(pl.s("name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(planLine(pl)).font(.caption).foregroundColor(p.tx3)
                                Text(pl.num("price_vnd") + "đ").fontWeight(.bold).foregroundColor(p.acc)
                                if !pl.s("description").isEmpty { Text(pl.s("description")).font(.caption).foregroundColor(p.tx3) }
                            }
                            Spacer()
                            SwitchRow(on: bool1(pl, "is_active")) { on in save(pl, on, reload) }
                        }
                        HStack {
                            Button("Sửa") { edit(pl, reload) }.foregroundColor(p.acc)
                            Spacer()
                            Button("Xóa") {
                                conf = ConfirmSpec(title: "Xóa gói \(pl.s("name"))?", message: "Các đơn đã tạo từ gói này vẫn được giữ lại.", ok: "Xóa", danger: true, run: {
                                    vm.adm("bp_del", ["id": Int(pl.d("id"))]) { _ in reload() }
                                })
                            }.foregroundColor(K.danger)
                        }.font(.footnote).padding(.top, 2)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }

    private func planLine(_ pl: JSON) -> String {
        let kind: String = pl.s("kind") == "team" ? "Team" : "Pro"
        var line: String = pl.s("code") + " · " + kind + " · " + String(Int(pl.d("days"))) + " ngày"
        let slots = Int(pl.d("slots"))
        if slots > 0 { line += " · " + String(slots) + " slot" }
        return line
    }

    private func save(_ pl: JSON, _ active: Bool, _ reload: @escaping Reload) {
        vm.adm("bp_save", ["id": Int(pl.d("id")), "code": pl.s("code"), "name": pl.s("name"), "kind": pl.s("kind"), "days": Int(pl.d("days")),
                           "price_vnd": Int64(pl.d("price_vnd")), "slots": Int(pl.d("slots")), "description": pl.s("description"), "is_active": active ? 1 : 0]) { _ in reload() }
    }

    private func edit(_ pl: JSON?, _ reload: @escaping Reload) {
        let isNew = pl == nil
        let x = pl ?? [:]
        form = FormSpec(title: isNew ? "Thêm gói" : "Sửa gói", fields: [
            FF("code", "Mã gói (a-z, 0-9, _)", x.s("code")),
            FF("name", "Tên gói", x.s("name")),
            FF("kind", "Loại: pro hoặc team", x.s("kind").isEmpty ? "pro" : x.s("kind")),
            FF("days", "Số ngày", isNew ? "30" : String(Int(x.d("days"))), .number),
            FF("price_vnd", "Giá (VNĐ)", isNew ? "0" : String(Int64(x.d("price_vnd"))), .number),
            FF("slots", "Số slot (chỉ cho gói team)", String(Int(x.d("slots"))), .number),
            FF("description", "Mô tả ngắn", x.s("description"))
        ], ok: "Lưu", run: { f in
            var o = formJson(f)
            o["id"] = Int(x.d("id")); o["is_active"] = isNew ? 1 : Int(x.d("is_active"))
            vm.adm("bp_save", o) { _ in reload() }
        })
    }
}

// MARK: Cổng thanh toán
struct AdminMethods: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    @State private var pickKinds: JSON?
    @State private var pickReload: Reload?
    var body: some View {
        let p = vm.pal
        Page("Cổng thanh toán") {
            Remote(call: { await vm.adminApi("methods") }) { d, reload in
                let kinds = d.o("kinds") ?? [:]
                GCard { Text("Thông tin bí mật (token webhook…) không bao giờ hiển thị trong app. Khi sửa, để trống ô bí mật = giữ nguyên giá trị cũ.").font(.caption).foregroundColor(p.tx3) }
                GButton("＋  Thêm cổng thanh toán") { pickKinds = kinds; pickReload = reload }
                ForEach(Array(d.a("methods").enumerated()), id: \.offset) { _, m in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(m.s("name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(label(kinds, m.s("kind")) + " · mã " + m.s("code")).font(.caption).foregroundColor(p.tx3)
                                if !m.s("hint").isEmpty { Text(m.s("hint")).font(.caption).foregroundColor(p.tx3) }
                            }
                            Spacer()
                            SwitchRow(on: bool1(m, "is_active")) { _ in vm.adm("bm_toggle", ["id": Int(m.d("id"))]) { _ in reload() } }
                        }
                        HStack {
                            Button("Sửa") { edit(kinds, m.s("kind"), m, reload) }.foregroundColor(p.acc)
                            Spacer()
                            Button("Xóa") {
                                conf = ConfirmSpec(title: "Xóa cổng \(m.s("name"))?", message: "Khách sẽ không thanh toán qua cổng này được nữa.", ok: "Xóa", danger: true, run: {
                                    vm.adm("bm_del", ["id": Int(m.d("id"))]) { _ in reload() }
                                })
                            }.foregroundColor(K.danger)
                        }.font(.footnote).padding(.top, 2)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
        .confirmationDialog("Chọn loại cổng", isPresented: Binding(get: { pickKinds != nil }, set: { if !$0 { pickKinds = nil } }), titleVisibility: .visible) {
            if let k = pickKinds, let rl = pickReload {
                ForEach(k.keys.sorted(), id: \.self) { key in
                    Button(label(k, key)) { edit(k, key, nil, rl) }
                }
            }
            Button("Hủy", role: .cancel) {}
        }
    }

    private func label(_ kinds: JSON, _ k: String) -> String {
        let l = kinds.o(k)?.s("label") ?? ""
        return l.isEmpty ? k : l
    }

    private func edit(_ kinds: JSON, _ kind: String, _ m: JSON?, _ reload: @escaping Reload) {
        let defs = (kinds.o(kind)?["fields"] as? [Any])?.compactMap { $0 as? JSON } ?? []
        let cfg = m?.o("config") ?? [:]
        var fields: [FF] = [FF("name", "Tên hiển thị", m?.s("name") ?? "")]
        if m == nil { fields.append(FF("code", "Mã cổng (a-z, 0-9, _)")) }
        fields.append(FF("hint", "Hướng dẫn hiện cho khách khi thanh toán", m?.s("hint") ?? "", .multiline))
        let so = m?.s("sort_order") ?? ""
        fields.append(FF("sort_order", "Thứ tự hiển thị (nhỏ = lên trước)", so.isEmpty ? "100" : so, .number))
        for f in defs {
            let secret = f.b("secret")
            let lab = f.s("label") + ((secret && m != nil) ? " — để trống = giữ nguyên" : "")
            fields.append(FF("cfg_" + f.s("key"), lab, secret ? "" : cfg.s(f.s("key")), secret ? .secret : .text))
        }
        form = FormSpec(title: (m == nil ? "Thêm cổng · " : "Sửa cổng · ") + label(kinds, kind), fields: fields, ok: "Lưu", run: { f in
            var o = formJson(f)
            o["kind"] = kind; o["id"] = Int(m?.d("id") ?? 0); o["is_active"] = m == nil ? 1 : Int(m?.d("is_active") ?? 1)
            vm.adm("bm_save", o) { _ in reload() }
        })
    }
}

// MARK: Model AI (đầy đủ)
struct AdminModels: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Model AI") {
            Remote(call: { await vm.adminApi("models") }) { d, reload in
                GButton("＋  Thêm model") {
                    form = FormSpec(title: "Thêm model", fields: [FF("provider", "Nhà cung cấp (openai, gemini, groq…)"), FF("model_id", "ID model"), FF("display_name", "Tên hiển thị"), FF("tier", "Nhóm: free hoặc paid", "free"), FF("alias", "Alias (tùy chọn)")], ok: "Thêm", run: { f in
                        vm.adm("ai_add_model", formJson(f)) { _ in reload() }
                    })
                }
                GOutlined("🔄  Đồng bộ danh sách từ OpenRouter") {
                    form = FormSpec(title: "Đồng bộ từ OpenRouter", fields: [FF("sync_scope", "Phạm vi: free (chỉ model miễn phí) hoặc all", "free")], ok: "Đồng bộ", run: { f in
                        vm.adm("ai_sync_openrouter", formJson(f)) { _ in reload() }
                    })
                }
                ForEach(Array(d.a("models").enumerated()), id: \.offset) { _, m in
                    let paid = m.s("tier") == "paid"
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(m.s("display_name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(m.s("provider") + " · " + m.s("model_id")).font(.caption).foregroundColor(p.tx3)
                                HStack(spacing: 6) { Tag(m.s("alias")); Tag(paid ? "Trả phí" : "Miễn phí", paid ? K.warn : K.good) }.padding(.top, 4)
                                let pin = m.s("price_in"), pout = m.s("price_out")
                                Text(pin.isEmpty && pout.isEmpty ? "Giá: dùng giá chung" : "Giá riêng: vào \(pin) · ra \(pout) coin").font(.caption).foregroundColor(p.tx3).padding(.top, 4)
                            }
                            Spacer()
                            SwitchRow(on: bool1(m, "is_active")) { _ in vm.adm("ai_toggle_model", ["id": Int(m.d("id"))]) { _ in reload() } }
                        }
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 16) {
                                Button("Giá riêng") {
                                    form = FormSpec(title: "Giá riêng · \(m.s("display_name"))", fields: [FF("price_in", "Giá đầu vào (coin) — để trống = giá chung", m.s("price_in"), .decimal), FF("price_out", "Giá đầu ra (coin) — để trống = giá chung", m.s("price_out"), .decimal)], ok: "Lưu", run: { f in
                                        var o = formJson(f); o["id"] = Int(m.d("id"))
                                        vm.adm("bc_model_price", o) { _ in reload() }
                                    })
                                }
                                Button("Đổi nhóm") { vm.adm("ai_set_tier", ["id": Int(m.d("id"))]) { _ in reload() } }
                                Button("Đổi alias") {
                                    form = FormSpec(title: "Đổi alias", fields: [FF("alias", "Alias (a-z, 0-9, . _ -)", m.s("alias"))], ok: "Lưu", run: { f in
                                        var o = formJson(f); o["id"] = Int(m.d("id"))
                                        vm.adm("ai_set_alias", o) { _ in reload() }
                                    })
                                }
                                Button("Xóa") {
                                    conf = ConfirmSpec(title: "Xóa model \(m.s("display_name"))?", message: "Người dùng sẽ không chọn được model này nữa.", ok: "Xóa", danger: true, run: {
                                        vm.adm("ai_del_model", ["id": Int(m.d("id"))]) { _ in reload() }
                                    })
                                }.foregroundColor(K.danger)
                            }.font(.footnote).foregroundColor(p.acc)
                        }
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }
}

// MARK: API Developer
struct AdminDev: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("API Developer") {
            Remote(key: "s", call: { await vm.adminApi("settings") }) { d, reload in
                let s = d.o("settings") ?? [:]
                let v: (String, String) -> String = { k, def in s.s(k).isEmpty ? def : s.s(k) }
                let on = v("dev_api_enabled", "1") == "1"
                GCard {
                    Text("Cài đặt chung").fontWeight(.semibold).foregroundColor(p.tx)
                    KV("API cho người dùng", on ? "Đang bật" : "Đang tắt", on ? K.good : K.warn)
                    KV("Model trả phí cần Pro", v("paid_requires_pro", "1") == "1" ? "Có" : "Không")
                    KV("Giới hạn/phút — Free / Pro", v("rl_free", "10") + " / " + v("rl_pro", "60"))
                    KV("Giới hạn/ngày — Free / Pro", v("daily_free", "200") + " / " + v("daily_pro", "5000"))
                    KV("Số key tối đa mỗi người", v("max_keys_per_user", "5"))
                }
                GButton("✏️  Chỉnh cài đặt") {
                    form = FormSpec(title: "Cài đặt API Developer", fields: [
                        FF("dev_api_enabled", "Bật API (1 = bật, 0 = tắt)", v("dev_api_enabled", "1"), .number),
                        FF("paid_requires_pro", "Model trả phí cần Pro (1/0)", v("paid_requires_pro", "1"), .number),
                        FF("rl_free", "Giới hạn/phút — Free", v("rl_free", "10"), .number),
                        FF("rl_pro", "Giới hạn/phút — Pro", v("rl_pro", "60"), .number),
                        FF("daily_free", "Giới hạn/ngày — Free", v("daily_free", "200"), .number),
                        FF("daily_pro", "Giới hạn/ngày — Pro", v("daily_pro", "5000"), .number),
                        FF("max_keys_per_user", "Số key tối đa mỗi người", v("max_keys_per_user", "5"), .number)
                    ], ok: "Lưu", run: { f in vm.adm("dev_save_settings", formJson(f)) { _ in reload() } })
                }
            }
            SectionTitle("KEY CỦA NGƯỜI DÙNG")
            Remote(key: "k", call: { await vm.adminApi("dev_keys") }) { d, reload in
                let keys = d.a("keys")
                if keys.isEmpty { Text("Chưa có key nào").foregroundColor(p.tx3) }
                ForEach(Array(keys.enumerated()), id: \.offset) { _, k in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(k.s("username") + " · " + (k.s("name").isEmpty ? "key #\(Int(k.d("id")))" : k.s("name"))).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(k.s("key_prefix") + "…").font(.caption).foregroundColor(p.acc)
                                Text("\(Int(k.d("rate_limit")))/phút · \(Int(k.d("daily_limit")))/ngày · \(k.num("requests_total")) lượt · \(k.num("tokens_total")) token").font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            SwitchRow(on: bool1(k, "is_active")) { _ in vm.adm("dev_toggle_key", ["id": Int(k.d("id"))]) { _ in reload() } }
                        }
                        HStack {
                            Button("Giới hạn") {
                                form = FormSpec(title: "Giới hạn · \(k.s("username"))", fields: [FF("rate_limit", "Số lượt/phút (1–1000)", String(Int(k.d("rate_limit"))), .number), FF("daily_limit", "Số lượt/ngày (1–1.000.000)", String(Int(k.d("daily_limit"))), .number)], ok: "Lưu", run: { f in
                                    var o = formJson(f); o["id"] = Int(k.d("id"))
                                    vm.adm("dev_set_limits", o) { _ in reload() }
                                })
                            }.foregroundColor(p.acc)
                            Spacer()
                            Button("Xóa") {
                                conf = ConfirmSpec(title: "Xóa key của \(k.s("username"))?", message: "Ứng dụng đang dùng key này sẽ ngừng hoạt động.", ok: "Xóa", danger: true, run: {
                                    vm.adm("dev_del_key", ["id": Int(k.d("id"))]) { _ in reload() }
                                })
                            }.foregroundColor(K.danger)
                        }.font(.footnote).padding(.top, 2)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
    }
}

// MARK: Team (quản trị)
struct AdminTeams: View {
    @EnvironmentObject var vm: AppModel
    @State private var conf: ConfirmSpec?
    var body: some View {
        let p = vm.pal
        Page("Team") {
            Remote(call: { await vm.adminApi("teams") }) { d, reload in
                let teams = d.a("teams")
                if teams.isEmpty { GCard { Text("Chưa có team nào").foregroundColor(p.tx3) } }
                ForEach(Array(teams.enumerated()), id: \.offset) { _, t in
                    GCard {
                        Text(t.s("name").isEmpty ? "Team #\(Int(t.d("id")))" : t.s("name")).fontWeight(.semibold).foregroundColor(p.tx)
                        Text("Chủ: \(t.s("owner")) · \(Int(t.d("members")))/\(Int(t.d("slots"))) thành viên").font(.caption).foregroundColor(p.tx3)
                        Text("Hết hạn: \(t.s("expires_at").isEmpty ? "—" : t.s("expires_at"))").font(.caption).foregroundColor(p.tx3)
                        Button("Giải tán team") {
                            conf = ConfirmSpec(title: "Giải tán team \(t.s("name"))?", message: "Mọi thành viên sẽ bị gỡ quyền được cấp qua team.", ok: "Giải tán", danger: true, run: {
                                vm.adm("bt_disband", ["id": Int(t.d("id"))]) { _ in reload() }
                            })
                        }.font(.footnote).foregroundColor(K.danger).padding(.top, 4)
                    }
                }
            }
        }
        .confirm($conf)
    }
}

// MARK: Prompt riêng theo model
struct AdminPrompts: View {
    @EnvironmentObject var vm: AppModel
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    @State private var qInput = ""
    @State private var q = ""
    @State private var scope = "active"
    @State private var limit = 40
    var body: some View {
        let p = vm.pal
        Page("Prompt theo model") {
            GCard {
                Text("Model có prompt riêng thì CHỈ dùng prompt đó (thay sys.txt). Model chưa có thì dùng sys.txt như cũ. Lưu xong có hiệu lực ngay, cả web lẫn app.").font(.caption).foregroundColor(p.tx3)
                Text("Định dạng giống sys.txt: prompt gửi ===STREAM=== prompt streaming (không có dấu phân cách = dùng chung).").font(.caption).foregroundColor(p.tx3).padding(.top, 4)
            }
            TextField("Tìm model: tên, alias hoặc model_id", text: $qInput)
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                .padding(.horizontal, 12).padding(.vertical, 10).background(p.sf2).foregroundColor(p.tx)
                .clipShape(RoundedRectangle(cornerRadius: 12)).overlay(RoundedRectangle(cornerRadius: 12).stroke(p.br, lineWidth: 1))
            FilterChips(items: [("active", "Đang bật"), ("file", "Có prompt riêng"), ("all", "Tất cả")], selected: $scope)
            Remote(key: q + "|" + scope + "|" + String(limit), call: { await vm.adminApi("prompts", ["q": q, "scope": scope, "limit": limit]) }) { d, reload in
                if d["writable"] != nil, !d.b("writable") { GCard { Text("⚠️ Máy chủ chưa ghi được thư mục prompt/ — hãy chmod 755/775 cho thư mục này.").font(.footnote).foregroundColor(K.warn) } }
                let items = d.a("prompts")
                let total = Int(d.d("total"))
                Text("Hiện \(items.count) / \(total) model (tổng \(Int(d.d("models_total"))) model trong hệ thống)").font(.caption).foregroundColor(p.tx3)
                if items.isEmpty { GCard { Text("Không có model nào khớp bộ lọc.").font(.footnote).foregroundColor(p.tx3) } }
                ForEach(Array(items.enumerated()), id: \.offset) { _, m in
                    let file = m.s("file")
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(m.s("display_name")).fontWeight(.semibold).foregroundColor(p.tx)
                                Text(m.s("provider") + " · " + m.s("model_id")).font(.caption).foregroundColor(p.tx3)
                                HStack(spacing: 6) {
                                    if !file.isEmpty { Tag("prompt/\(file).txt · " + String(format: "%.1f", m.d("size") / 1024) + " KB", K.good) } else { Tag("dùng sys.txt") }
                                    if !bool1(m, "is_active") { Tag("đang tắt", K.warn) }
                                }.padding(.top, 4)
                            }
                            Spacer()
                            Button(file.isEmpty ? "Tạo" : "Sửa") { edit(m, reload) }.fontWeight(.semibold).foregroundColor(p.acc)
                        }
                        if !file.isEmpty {
                            Button("Xóa file (về sys.txt)") {
                                conf = ConfirmSpec(title: "Xóa prompt của \(m.s("display_name"))?", message: "File prompt/\(file).txt sẽ bị xóa, model này quay về dùng sys.txt.", ok: "Xóa", danger: true, run: {
                                    vm.adm("prompt_delete", ["file": file]) { _ in reload() }
                                })
                            }.font(.footnote).foregroundColor(K.danger).padding(.top, 4)
                        }
                    }
                }
                if items.count < total { GOutlined("Xem thêm (còn \(total - items.count))") { limit += 40 } }
            }
        }
        .formSheet($form).confirm($conf)
        .task(id: qInput) {
            try? await Task.sleep(nanoseconds: 400_000_000)
            if Task.isCancelled { return }
            if q != qInput.trimmed { q = qInput.trimmed; limit = 40 }
        }
    }

    private func edit(_ m: JSON, _ reload: @escaping Reload) {
        let name = m.s("file").isEmpty ? m.s("canonical") : m.s("file")
        Task {
            let r = await vm.adminApi("prompt_get", ["file": name])
            let text = r.b("ok") ? r.s("text") : ""
            form = FormSpec(title: "Prompt · \(m.s("display_name"))  (prompt/\(name).txt)", fields: [FF("text", "Nội dung prompt", text, .multiline)], ok: "Lưu", run: { f in
                vm.adm("prompt_save", ["file": name, "text": f["text"] ?? ""]) { _ in reload() }
            })
        }
    }
}
