import SwiftUI

struct RootView: View {
    @EnvironmentObject var vm: AppModel

    var body: some View {
        ZStack(alignment: .bottom) {
            if vm.loggedIn { MainView() } else { AuthView() }
            if let t = vm.toast {
                Text(t).font(.footnote).foregroundColor(.white).padding(.horizontal, 14).padding(.vertical, 8)
                    .background(Color.black.opacity(0.85)).clipShape(Capsule()).padding(.bottom, 80)
            }
        }
    }
}

enum SheetKind: String, Identifiable {
    case convs, profile, settings
    var id: String { rawValue }
}

struct MainView: View {
    @EnvironmentObject var vm: AppModel
    @State private var sheet: SheetKind?

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ChatView()
                .navigationTitle("GynixA.I")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarLeading) {
                        Button { sheet = .convs } label: { Image(systemName: "line.3.horizontal") }
                    }
                    ToolbarItemGroup(placement: .navigationBarTrailing) {
                        Button { vm.newChat() } label: { Image(systemName: "square.and.pencil") }
                        Menu {
                            Button("Hồ sơ") { sheet = .profile }
                            Button("Cài đặt") { sheet = .settings }
                            Button("Đăng xuất", role: .destructive) { vm.logout() }
                        } label: { Image(systemName: "person.circle") }
                    }
                }
        }
        .tint(p.acc)
        .sheet(item: $sheet) { k in
            Group {
                switch k {
                case .convs: ConvListView(close: { sheet = nil })
                case .profile: ProfileView()
                case .settings: SettingsView()
                }
            }
            .environmentObject(vm)
            .preferredColorScheme(p.dark ? .dark : .light)
        }
    }
}

struct ConvListView: View {
    @EnvironmentObject var vm: AppModel
    let close: () -> Void

    var body: some View {
        let p = vm.pal
        NavigationStack {
            List {
                Button { vm.newChat(); close() } label: { Label("Đoạn chat mới", systemImage: "plus") }
                    .listRowBackground(p.sf)
                ForEach(vm.convs) { c in
                    Button {
                        close()
                        Task { await vm.openConv(c.id) }
                    } label: {
                        HStack {
                            if c.starred { Image(systemName: "star.fill").foregroundColor(p.acc).font(.caption) }
                            VStack(alignment: .leading, spacing: 2) {
                                Text(c.title).foregroundColor(p.tx).lineLimit(1)
                                Text("\(c.count) tin nhắn").font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            if c.id == vm.currentId { Circle().fill(p.acc).frame(width: 8, height: 8) }
                        }
                    }
                    .listRowBackground(p.sf)
                    .swipeActions {
                        Button(role: .destructive) { vm.deleteConv(c) } label: { Label("Xóa", systemImage: "trash") }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(p.bg)
            .refreshable { await vm.loadConvs() }
            .navigationTitle("Đoạn chat")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Xong", action: close) } }
        }
    }
}

struct ProfileView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let p = vm.pal
        let i = vm.info
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    Text(String(vm.username.prefix(1)).uppercased()).font(.system(size: 36, weight: .bold)).foregroundColor(.white)
                        .frame(width: 84, height: 84).background(p.acc).clipShape(Circle())
                    Text(vm.username).font(.title2.bold()).foregroundColor(p.tx)
                    Text(vm.isPro ? "Gói Pro" : "Gói Miễn phí").font(.footnote.bold())
                        .padding(.horizontal, 12).padding(.vertical, 5).background(vm.isPro ? p.acc : p.sf3).foregroundColor(vm.isPro ? .white : p.tx2).clipShape(Capsule())
                    if let i = i, !i.s("email").isEmpty { Text(i.s("email")).font(.footnote).foregroundColor(p.tx3) }
                    if let i = i, vm.isPro, i["days_remaining"] != nil, !(i["days_remaining"] is NSNull) {
                        Text("Còn \(Int(i.d("days_remaining"))) ngày (đến \(i.s("plan_expire_date")))").font(.footnote).foregroundColor(p.tx3)
                    }
                    if let c = i?.o("coins") { coinsCard(c, p) }
                    Button("Làm mới") { Task { await vm.refreshMe() } }.foregroundColor(p.acc)
                    Button("Đăng xuất mọi thiết bị", role: .destructive) { dismiss(); vm.logout(all: true) }
                }.padding(16)
            }
            .background(p.bg)
            .navigationTitle("Hồ sơ").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Xong") { dismiss() } } }
        }
    }

    private func coinsCard(_ c: JSON, _ p: Pal) -> some View {
        let used = c.d("tokens_used"), limit = c.d("tokens_limit")
        return VStack(alignment: .leading, spacing: 8) {
            Text("🪙 Coin").font(.headline).foregroundColor(p.tx)
            if c.b("unlimited") {
                Text("Không giới hạn").foregroundColor(.green)
            } else {
                ProgressView(value: limit > 0 ? min(1, used / limit) : 0).tint(p.acc)
                Text(String(format: "Đã dùng %.1f / %.1f", used, limit)).font(.footnote).foregroundColor(p.tx2)
            }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
        .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(p.br, lineWidth: 1))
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
