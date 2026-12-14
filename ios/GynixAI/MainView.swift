import SwiftUI
import UIKit

struct RootView: View {
    @EnvironmentObject var vm: AppModel

    var body: some View {
        ZStack(alignment: .bottom) {
            // có bản mới → KHÓA toàn bộ app bằng màn hình cập nhật (đăng nhập hay chưa đều bị khóa)
            if let u = vm.update { UpdateLockView(info: u) } else if vm.loggedIn { MainView() } else { AuthView() }
            if let t = vm.toast {
                Text(t).font(.footnote).foregroundColor(.white).padding(.horizontal, 14).padding(.vertical, 8)
                    .background(Color.black.opacity(0.85)).clipShape(Capsule()).padding(.bottom, 80)
            }
        }
    }
}

enum SheetKind: String, Identifiable {
    case profile, settings, notifs, upgrade, admin, codeai
    var id: String { rawValue }
}

private let DOWNLOAD_URL = "https://gromapp.x10.mx/free/download"
private let DISCORD_URL = "https://discord.gg/mM9Aj9FdNQ"

/// Màn chat có sidebar trượt từ trái: bấm nút ☰ hoặc vuốt từ mép trái để mở, chạm nền tối / vuốt trái để đóng.
struct MainView: View {
    @EnvironmentObject var vm: AppModel
    @State private var sheet: SheetKind?
    @State private var sbOpen = false
    @State private var drag: CGFloat = 0

    private func setOpen(_ o: Bool) {
        if o { UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil) }
        withAnimation(.easeOut(duration: 0.28)) { sbOpen = o; drag = 0 }
    }

    var body: some View {
        let p = vm.pal
        GeometryReader { geo in
            let w = min(geo.size.width * 0.84, 330)
            let offset: CGFloat = sbOpen ? min(0, drag) : (-w + max(0, drag))
            let progress: Double = max(0, min(1, Double((w + offset) / w)))
            ZStack(alignment: .leading) {
                VStack(spacing: 0) {
                    TopBar(openSidebar: { setOpen(true) }, openSheet: { sheet = $0 })
                    ChatView()
                }
                .background(p.bg.ignoresSafeArea())
                Color.black.opacity(0.55 * progress).ignoresSafeArea()
                    .allowsHitTesting(progress > 0.01)
                    .onTapGesture { setOpen(false) }
                SidebarView(close: { setOpen(false) }, openSheet: { sheet = $0 })
                    .frame(width: w)
                    .offset(x: offset)
            }
            .simultaneousGesture(
                DragGesture(minimumDistance: 10)
                    .onChanged { v in
                        let dx = v.translation.width
                        guard abs(dx) > abs(v.translation.height) else { return }
                        if sbOpen { drag = min(0, dx) }
                        else if v.startLocation.x < 30 { drag = max(0, dx) }
                    }
                    .onEnded { v in
                        let dx = v.translation.width
                        if sbOpen { setOpen(dx < -w * 0.25 ? false : true) }
                        else if v.startLocation.x < 30 { setOpen(dx > w * 0.25) }
                        else { drag = 0 }
                    }
            )
        }
        .tint(p.acc)
        .onChange(of: vm.wantProfile) { w in if w { sheet = .profile; vm.wantProfile = false } }
        .sheet(item: $sheet) { k in
            Group {
                switch k {
                case .profile: ProfileView()
                case .notifs: RouteSheet(route: .notifs)
                case .upgrade: RouteSheet(route: .upgrade)
                case .admin: RouteSheet(route: .admin)
                case .codeai: CodeWorkspaceView()
                case .settings: SettingsView()
                }
            }
            .environmentObject(vm)
            .preferredColorScheme(p.dark ? .dark : .light)
        }
    }
}

/// Cửa sổ mở thẳng một màn (Thông báo / Nâng cấp / Quản trị) — không đi qua Hồ sơ.
struct RouteSheet: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    let route: Route
    var body: some View {
        NavigationStack {
            RouteView(route: route)
                .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Xong") { dismiss() } } }
                .navigationDestination(for: Route.self) { RouteView(route: $0) }
        }
        .tint(vm.pal.acc)
    }
}

/// Thanh trên: ☰ · tên đoạn chat · Nâng cấp (nếu chưa Pro) · 🔔
struct TopBar: View {
    @EnvironmentObject var vm: AppModel
    let openSidebar: () -> Void
    let openSheet: (SheetKind) -> Void

    private var title: String {
        if vm.messages.isEmpty && !vm.sending { return "GynixA.I Enhanced" }
        return vm.convs.first(where: { $0.id == vm.currentId })?.title ?? "GynixA.I Enhanced"
    }

    var body: some View {
        let p = vm.pal
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Button(action: openSidebar) { glass("line.3.horizontal") }
                Text(title).font(.system(size: 14, weight: .semibold)).foregroundColor(p.tx).lineLimit(1)
                Spacer(minLength: 4)
                if !vm.isPro {
                    Button { openSheet(.upgrade) } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "bolt.fill").font(.system(size: 11, weight: .bold))
                            Text("Nâng cấp").font(.system(size: 12, weight: .bold))
                        }
                        .foregroundColor(.white).padding(.horizontal, 12).frame(height: 34)
                        .background(LinearGradient(colors: [p.acc, p.acc.opacity(0.7)], startPoint: .leading, endPoint: .trailing))
                        .clipShape(Capsule())
                    }
                }
                Button { openSheet(.notifs) } label: {
                    ZStack(alignment: .topTrailing) {
                        glass("bell")
                        if vm.unread > 0 { Circle().fill(K.danger).frame(width: 9, height: 9).overlay(Circle().stroke(p.sf, lineWidth: 1.5)).offset(x: -6, y: 6) }
                    }
                }
            }
            .padding(.horizontal, 10).frame(height: 52)
            Rectangle().fill(p.br).frame(height: 1)
        }
        .background(p.sf.ignoresSafeArea(edges: .top))
    }

    private func glass(_ icon: String) -> some View {
        let p = vm.pal
        return Image(systemName: icon).font(.system(size: 16, weight: .semibold)).foregroundColor(p.tx2)
            .frame(width: 38, height: 38).background(p.sf2).clipShape(Circle())
            .overlay(Circle().stroke(p.br, lineWidth: 1))
    }
}

private enum SbRow: Identifiable {
    case head(String)
    case conv(Conv)
    var id: String {
        switch self {
        case .head(let h): return "h:" + h
        case .conv(let c): return c.id
        }
    }
}

/// Sidebar: Đoạn chat mới · tìm kiếm · lịch sử nhóm theo ngày · thẻ người dùng (menu Hồ sơ / Cài đặt / Admin / Đăng xuất).
struct SidebarView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.openURL) private var openURL
    let close: () -> Void
    let openSheet: (SheetKind) -> Void
    @State private var query = ""
    @State private var userMenu = false
    @State private var ctx: Conv?
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    @State private var shareItem: ShareItem?

    private var rows: [SbRow] {
        let q = query.trimmed
        let shown = q.isEmpty ? vm.convs : vm.convs.filter { $0.title.localizedCaseInsensitiveContains(q) }
        let now = Date().timeIntervalSince1970 * 1000
        let d = 86_400_000.0
        let rest = shown.filter { !$0.starred }
        let groups: [(String, [Conv])] = [
            ("ĐÃ GHIM", shown.filter { $0.starred }),
            ("HÔM NAY", rest.filter { now - $0.ts < d }),
            ("HÔM QUA", rest.filter { now - $0.ts >= d && now - $0.ts < 2 * d }),
            ("TRƯỚC ĐÓ", rest.filter { now - $0.ts >= 2 * d })
        ]
        var out: [SbRow] = []
        for g in groups where !g.1.isEmpty {
            out.append(.head(g.0))
            for c in g.1 { out.append(.conv(c)) }
        }
        return out
    }

    var body: some View {
        let p = vm.pal
        ZStack(alignment: .bottom) {
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    PicView(src: SERVER + "/image/gromgpt.png", size: 34)
                    Text("GynixA.I").font(.system(size: 17, weight: .bold)).foregroundColor(p.tx)
                    Spacer()
                }
                .padding(.horizontal, 16).padding(.top, 14).padding(.bottom, 6)
                .onTapGesture { vm.newChat(); close() }

                Button { vm.newChat(); close() } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "plus").font(.system(size: 14, weight: .bold))
                        Text("Đoạn chat mới").font(.system(size: 14, weight: .semibold))
                    }
                    .foregroundColor(.white).frame(maxWidth: .infinity).frame(height: 42)
                    .background(LinearGradient(colors: [p.acc, p.acc.opacity(0.7)], startPoint: .leading, endPoint: .trailing))
                    .clipShape(Capsule())
                }
                .padding(.horizontal, 12).padding(.top, 8).padding(.bottom, 4)

                Button { close(); openSheet(.codeai) } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "chevron.left.forwardslash.chevron.right")
                            .font(.system(size: 15, weight: .semibold)).foregroundColor(p.acc)
                            .frame(width: 24)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Code AI").font(.system(size: 13, weight: .semibold)).foregroundColor(p.tx)
                            Text("Workspace · Files · Build · GitHub").font(.system(size: 10)).foregroundColor(p.tx3)
                        }
                        Spacer()
                        Image(systemName: "arrow.up.right").font(.system(size: 11, weight: .semibold)).foregroundColor(p.acc)
                    }
                    .padding(.horizontal, 12).padding(.vertical, 10)
                    .background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 13))
                    .overlay(RoundedRectangle(cornerRadius: 13).stroke(p.br, lineWidth: 1))
                }
                .padding(.horizontal, 12).padding(.top, 6).padding(.bottom, 4)

                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").font(.system(size: 12)).foregroundColor(p.tx3)
                    TextField("Tìm kiếm đoạn chat...", text: $query).font(.system(size: 13)).foregroundColor(p.tx)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                    if !query.isEmpty { Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundColor(p.tx3) } }
                }
                .padding(.horizontal, 11).padding(.vertical, 9)
                .background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 14))
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(p.br, lineWidth: 1))
                .padding(.horizontal, 12).padding(.vertical, 6)

                Text("LỊCH SỬ TRÒ CHUYỆN").font(.system(size: 10.5, weight: .semibold)).tracking(1.8).foregroundColor(p.tx3)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 18).padding(.top, 12).padding(.bottom, 4)

                list
                    .refreshable { await vm.loadConvs() }

                Rectangle().fill(p.br).frame(height: 1)
                Button { withAnimation(.easeOut(duration: 0.15)) { userMenu.toggle() } } label: {
                    HStack(spacing: 8) {
                        AvatarView(name: vm.username, size: 36, src: vm.avatar)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(vm.username).font(.system(size: 13, weight: .semibold)).foregroundColor(p.tx).lineLimit(1)
                            HStack(spacing: 4) {
                                if vm.isAdmin { Tag("ADMIN", Color(hex: 0xFF6B35)) }
                                if vm.isPro { Tag("PRO", K.warn) }
                            }
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundColor(p.tx3)
                    }
                    .padding(.horizontal, 9).padding(.vertical, 8)
                    .background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 18))
                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(p.br, lineWidth: 1))
                }
                .padding(.horizontal, 12).padding(.vertical, 8)
            }

            if userMenu {
                Color.clear.contentShape(Rectangle()).onTapGesture { userMenu = false }
                VStack(spacing: 6) {
                    menuItem("person.crop.circle", "Hồ sơ") { openSheet(.profile) }
                    menuItem("gearshape", "Cài đặt") { openSheet(.settings) }
                    if !vm.isPro { menuItem("star", "Nâng cấp Pro") { openSheet(.upgrade) } }
                    menuItem("desktopcomputer", "Tải app Windows", tint: Color(hex: 0x5AA3E8)) { if let u = URL(string: DOWNLOAD_URL) { openURL(u) } }
                    menuItem("bubble.left.and.bubble.right", "Discord") { if let u = URL(string: DISCORD_URL) { openURL(u) } }
                    if vm.isAdmin { menuItem("shield", "Quản trị Admin", tint: Color(hex: 0xFF6B35)) { openSheet(.admin) } }
                    menuItem("rectangle.portrait.and.arrow.right", "Đăng xuất", red: true, closes: false) {
                        conf = ConfirmSpec(title: "Đăng xuất?", message: "Bạn có chắc muốn đăng xuất khỏi thiết bị này?", ok: "Đăng xuất", danger: true, run: { close(); vm.logout() })
                    }
                }
                .padding(6).background(p.sf).clipShape(RoundedRectangle(cornerRadius: 16))
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.br, lineWidth: 1))
                .shadow(color: Color.black.opacity(0.35), radius: 16)
                .padding(.horizontal, 12).padding(.bottom, 74)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .frame(maxHeight: .infinity)
        .background(p.bg.ignoresSafeArea())
        .overlay(Rectangle().fill(p.br).frame(width: 1).ignoresSafeArea(), alignment: .trailing)
        .shadow(color: Color.black.opacity(0.3), radius: 14)
        .formSheet($form).confirm($conf)
        .sheet(item: $shareItem) { s in ShareSheet(items: [s.text]) }
        .confirmationDialog(ctx?.title ?? "", isPresented: Binding(get: { ctx != nil }, set: { if !$0 { ctx = nil } }), titleVisibility: .visible, presenting: ctx) { c in
            Button("Đổi tên") {
                form = FormSpec(title: "Đổi tên đoạn chat", fields: [FF("t", "Tên mới", c.title)], ok: "Lưu", run: { f in vm.renameConv(c, f["t"] ?? "") })
            }
            Button(c.starred ? "Bỏ ghim đoạn chat" : "Ghim đoạn chat") { vm.toggleStar(c) }
            Button("Xuất / Export") { Task { if let t = await vm.exportText(c) { shareItem = ShareItem(text: t) } } }
            Button("Xóa", role: .destructive) {
                conf = ConfirmSpec(title: "Xóa cuộc trò chuyện?", message: c.title, ok: "Xóa", danger: true, run: { vm.deleteConv(c) })
            }
            Button("Hủy", role: .cancel) {}
        }
    }

    @ViewBuilder private var list: some View {
        let p = vm.pal
        let rs = rows
        if rs.isEmpty {
            VStack(spacing: 8) {
                Spacer()
                if vm.convsLoading {
                    ProgressView().tint(p.acc)
                    Text("Đang tải đoạn chat...").font(.footnote).foregroundColor(p.tx3)
                    Text("Đồng bộ từ server").font(.caption).foregroundColor(p.tx3.opacity(0.6))
                } else {
                    Text(query.trimmed.isEmpty ? "Chưa có đoạn chat nào" : "Không tìm thấy").font(.footnote).foregroundColor(p.tx3)
                }
                Spacer()
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            ScrollView {
                LazyVStack(spacing: 1) {
                    ForEach(rs) { r in
                        switch r {
                        case .head(let h):
                            Text(h).font(.system(size: 11, weight: .semibold)).tracking(1.4).foregroundColor(p.tx3)
                                .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 18).padding(.top, 14).padding(.bottom, 4)
                        case .conv(let c):
                            convRow(c)
                        }
                    }
                }.padding(.bottom, 8)
            }
        }
    }

    private func convRow(_ c: Conv) -> some View {
        let p = vm.pal
        let active = c.id == vm.currentId
        return HStack(spacing: 7) {
            if c.starred { Image(systemName: "pin.fill").font(.system(size: 11)).foregroundColor(K.warn) }
            Text(c.title).font(.system(size: 15, weight: active ? .bold : .regular)).foregroundColor(active ? p.acc : p.tx).lineLimit(1)
            Spacer(minLength: 0)
            Button { ctx = c } label: {
                Image(systemName: "ellipsis").font(.system(size: 14)).foregroundColor(p.tx3).frame(width: 36, height: 36)
            }
        }
        .padding(.leading, 14).padding(.trailing, 4)
        .background(active ? p.acc.opacity(0.12) : Color.clear)
        .overlay(Rectangle().fill(active ? p.acc : Color.clear).frame(width: 3).padding(.vertical, 6), alignment: .leading)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal, 6)
        .contentShape(Rectangle())
        .onTapGesture { close(); Task { await vm.openConv(c.id) } }
        .onLongPressGesture { ctx = c }
    }

    private func menuItem(_ icon: String, _ label: String, tint: Color? = nil, red: Bool = false, closes: Bool = true, _ action: @escaping () -> Void) -> some View {
        let p = vm.pal
        let c: Color = red ? Color(hex: 0xFF6B6B) : (tint ?? p.tx2)
        return Button {
            userMenu = false
            if closes { close() }
            action()
        } label: {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.system(size: 15)).foregroundColor(c).frame(width: 22)
                Text(label).font(.system(size: 14)).foregroundColor(c)
                Spacer()
            }
            .padding(.horizontal, 14).padding(.vertical, 11)
            .background(red ? Color(hex: 0xFF2D3D).opacity(0.08) : p.sf2)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(red ? Color(hex: 0xFF2D3D).opacity(0.3) : p.br, lineWidth: 1))
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let p = vm.pal
        NavigationStack {
            Form {
                Section("Giao diện") {
                    Picker("Chủ đề", selection: $vm.themeKey) {
                        Text("Tối").tag("dark"); Text("Sáng").tag("light"); Text("Hacker").tag("hacker")
                    }.pickerStyle(.segmented)
                    Toggle("Tự cuộn khi AI đang viết", isOn: $vm.autoScroll).tint(p.acc)
                }
                Section("Tìm kiếm web") {
                    Toggle("AI tự tìm web", isOn: $vm.autoWeb).tint(p.acc)
                    Text("AI tự quyết khi nào cần tra cứu internet (tin tức, giá cả, thời tiết, sự kiện mới...) — không cần bấm nút.").font(.caption).foregroundColor(p.tx3)
                    Toggle("Luôn tìm web", isOn: $vm.webSearch).tint(p.acc)
                    Text("Bật nút 🌐 trong ô nhập: mọi câu hỏi đều tra cứu internet trước khi trả lời.").font(.caption).foregroundColor(p.tx3)
                }
                Section("Chat") {
                    Stepper("Ngữ cảnh gửi kèm: \(vm.ctxCount) tin", value: $vm.ctxCount, in: 5...50, step: 5)
                }
                Section("Ứng dụng") {
                    HStack { Text("Phiên bản"); Spacer(); Text(vm.version).foregroundColor(p.tx3) }
                    HStack { Text("Máy chủ"); Spacer(); Text("gromapp.x10.mx").foregroundColor(p.tx3) }
                }
            }
            .scrollContentBackground(.hidden)
            .background(p.bg)
            .navigationTitle("Cài đặt").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Xong") { dismiss() } } }
        }
    }
}
