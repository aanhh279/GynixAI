import SwiftUI

enum K {
    static let warn = Color(hex: 0xF59E0B)
    static let good = Color(hex: 0x22C55E)
    static let danger = Color(hex: 0xEF4444)
}

/// Mọi màn con trong Hồ sơ / Quản trị.
enum Route: Hashable {
    case notifs, apikeys, upgrade, coinlog, team, security
    case admin, adminUsers, adminUser(String), adminChat(String), adminNotifs, adminTrial, adminAiMain, adminModels
    case adminVersions, adminPrompts, adminProvKeys, adminOrders, adminCoin, adminPlans, adminMethods, adminDev, adminTeams, adminSettings, adminAudit
}

struct GCard<Content: View>: View {
    @EnvironmentObject var vm: AppModel
    let content: Content
    init(@ViewBuilder _ content: () -> Content) { self.content = content() }
    var body: some View {
        let p = vm.pal
        VStack(alignment: .leading, spacing: 4) { content }
            .padding(14).frame(maxWidth: .infinity, alignment: .leading)
            .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(p.br, lineWidth: 1))
    }
}

struct Page<Content: View>: View {
    @EnvironmentObject var vm: AppModel
    let title: String
    let content: Content
    init(_ title: String, @ViewBuilder _ content: () -> Content) { self.title = title; self.content = content() }
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) { content }.padding(14)
        }
        .background(vm.pal.bg.ignoresSafeArea())
        .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
    }
}

struct SectionTitle: View {
    @EnvironmentObject var vm: AppModel
    let text: String
    init(_ t: String) { text = t }
    var body: some View { Text(text).font(.caption.bold()).foregroundColor(vm.pal.tx3).padding(.top, 8).padding(.horizontal, 4) }
}

struct KV: View {
    @EnvironmentObject var vm: AppModel
    let k: String
    let v: String
    var color: Color? = nil
    init(_ k: String, _ v: String, _ color: Color? = nil) { self.k = k; self.v = v; self.color = color }
    var body: some View {
        HStack(alignment: .top) {
            Text(k).font(.footnote).foregroundColor(vm.pal.tx3)
            Spacer(minLength: 12)
            Text(v).font(.footnote).foregroundColor(color ?? vm.pal.tx).multilineTextAlignment(.trailing)
        }.padding(.vertical, 2)
    }
}

struct Tag: View {
    let text: String
    var color: Color = .gray
    init(_ t: String, _ c: Color = .gray) { text = t; color = c }
    var body: some View {
        Text(text).font(.system(size: 10, weight: .bold)).foregroundColor(color)
            .padding(.horizontal, 7).padding(.vertical, 3).background(color.opacity(0.16)).clipShape(Capsule())
    }
}

struct GButton: View {
    @EnvironmentObject var vm: AppModel
    let title: String
    var enabled = true
    let action: () -> Void
    init(_ t: String, enabled: Bool = true, _ action: @escaping () -> Void) { title = t; self.enabled = enabled; self.action = action }
    var body: some View {
        Button(action: action) {
            Text(title).fontWeight(.semibold).foregroundColor(.white).frame(maxWidth: .infinity).frame(height: 44)
                .background(enabled ? vm.pal.acc : vm.pal.sf3).clipShape(RoundedRectangle(cornerRadius: 12))
        }.disabled(!enabled)
    }
}

struct GOutlined: View {
    @EnvironmentObject var vm: AppModel
    let title: String
    var danger = false
    let action: () -> Void
    init(_ t: String, danger: Bool = false, _ action: @escaping () -> Void) { title = t; self.danger = danger; self.action = action }
    var body: some View {
        Button(action: action) {
            Text(title).font(.subheadline.weight(.semibold)).foregroundColor(danger ? K.danger : vm.pal.tx)
                .multilineTextAlignment(.center).frame(maxWidth: .infinity).frame(minHeight: 42)
                .background(vm.pal.sf2).clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(danger ? K.danger.opacity(0.5) : vm.pal.br, lineWidth: 1))
        }
    }
}

struct MenuRow: View {
    @EnvironmentObject var vm: AppModel
    let icon: String
    let title: String
    var sub: String? = nil
    var badge: String? = nil
    var route: Route? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        if let r = route { NavigationLink(value: r) { row } } else { Button { action?() } label: { row } }
    }

    private var row: some View {
        let p = vm.pal
        return HStack(spacing: 12) {
            Text(icon).font(.system(size: 20))
            VStack(alignment: .leading, spacing: 2) {
                Text(title).foregroundColor(p.tx).font(.subheadline.weight(.medium))
                if let s = sub, !s.isEmpty { Text(s).font(.caption).foregroundColor(p.tx3).multilineTextAlignment(.leading) }
            }
            Spacer()
            if let b = badge { Tag(b, K.good) }
            Image(systemName: "chevron.right").font(.caption).foregroundColor(p.tx3)
        }
        .padding(13).frame(maxWidth: .infinity)
        .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(p.br, lineWidth: 1))
    }
}

struct AvatarView: View {
    @EnvironmentObject var vm: AppModel
    let name: String
    var size: CGFloat = 40
    var src: String? = nil
    var body: some View {
        Group {
            if let s = src, !s.isEmpty { PicView(src: s, size: size, round: true) }
            else {
                Text(String(name.prefix(1)).uppercased()).font(.system(size: size * 0.42, weight: .bold)).foregroundColor(.white)
                    .frame(width: size, height: size).background(vm.pal.acc).clipShape(Circle())
            }
        }
    }
}

// MARK: tải dữ liệu từ máy chủ (giống Remote() bên Android) — tải lại khi `key` đổi hoặc gọi reload

typealias Reload = () -> Void

/// Bộ nhớ đệm RAM cho các màn tải từ máy chủ (quản trị, thông báo...): quay lại màn cũ hiện NGAY dữ liệu đã có, cập nhật ngầm phía sau. Xóa khi đăng xuất.
final class RemoteCacheStore: @unchecked Sendable {
    private var d: [String: JSON] = [:]
    private let l = NSLock()
    func get(_ k: String) -> JSON? { l.lock(); defer { l.unlock() }; return d[k] }
    func set(_ k: String, _ v: JSON) { l.lock(); d[k] = v; l.unlock() }
    func clear() { l.lock(); d.removeAll(); l.unlock() }
}
let RemoteCache = RemoteCacheStore()

struct Remote<Content: View>: View {
    @EnvironmentObject var vm: AppModel
    let key: String
    /// Định danh vị trí gọi (file:dòng) → mỗi màn có ô nhớ đệm riêng mà không phải sửa nơi gọi.
    let cid: String
    let call: () async -> JSON
    let content: (JSON, @escaping Reload) -> Content
    @State private var data: JSON?
    @State private var err: String?
    @State private var tick = 0

    init(key: String = "", file: String = #fileID, line: Int = #line, call: @escaping () async -> JSON, @ViewBuilder content: @escaping (JSON, @escaping Reload) -> Content) {
        self.key = key; self.call = call; self.content = content
        self.cid = file + ":" + String(line)
        _data = State(initialValue: RemoteCache.get(file + ":" + String(line) + "|" + key))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let d = data { content(d, { tick += 1 }) }
            else if let e = err { GCard { Text(e).foregroundColor(K.danger) } }
            else { ProgressView().frame(maxWidth: .infinity).padding(24) }
        }
        .task(id: key + "#" + String(tick)) {
            let ck = cid + "|" + key
            if let c = RemoteCache.get(ck) { data = c }          // có dữ liệu cũ → hiện ngay, tải lại ngầm
            let r = await call()
            if r.b("ok") { data = r; err = nil; RemoteCache.set(ck, r) }
            else if data == nil { let m = r.s("message"); err = m.isEmpty ? "Không tải được dữ liệu" : m }
        }
    }
}

// MARK: form / xác nhận

enum FieldKind { case text, number, decimal, email, secret, multiline }

struct FF: Identifiable {
    let id: String
    let label: String
    var value: String = ""
    var kind: FieldKind = .text
    init(_ id: String, _ label: String, _ value: String = "", _ kind: FieldKind = .text) {
        self.id = id; self.label = label; self.value = value; self.kind = kind
    }
}

struct FormSpec: Identifiable {
    let id = UUID()
    let title: String
    let fields: [FF]
    let ok: String
    let run: ([String: String]) -> Void
    var note: String? = nil
}

struct FormSheet: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    let spec: FormSpec
    @State private var values: [String: String]

    init(spec: FormSpec) {
        self.spec = spec
        var v: [String: String] = [:]
        for f in spec.fields { v[f.id] = f.value }
        _values = State(initialValue: v)
    }

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    if let n = spec.note { Text(n).font(.footnote).foregroundColor(p.tx3) }
                    ForEach(spec.fields) { f in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(f.label).font(.caption).foregroundColor(p.tx3)
                            input(f)
                                .textInputAutocapitalization(.never).autocorrectionDisabled()
                                .padding(.horizontal, 12).padding(.vertical, 10)
                                .background(p.sf2).foregroundColor(p.tx)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(p.br, lineWidth: 1))
                        }
                    }
                }.padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle(spec.title).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) { Button("Hủy") { dismiss() } }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(spec.ok) { let v = values; dismiss(); spec.run(v) }.fontWeight(.semibold)
                }
            }
        }
        .tint(p.acc)
        .preferredColorScheme(p.dark ? .dark : .light)
        .presentationDetents([.medium, .large])
    }

    @ViewBuilder private func input(_ f: FF) -> some View {
        let b = Binding(get: { values[f.id] ?? "" }, set: { values[f.id] = $0 })
        switch f.kind {
        case .secret: SecureField(f.label, text: b)
        case .multiline: TextField(f.label, text: b, axis: .vertical).lineLimit(3...10)
        case .number: TextField(f.label, text: b).keyboardType(.numberPad)
        case .decimal: TextField(f.label, text: b).keyboardType(.decimalPad)
        case .email: TextField(f.label, text: b).keyboardType(.emailAddress)
        case .text: TextField(f.label, text: b)
        }
    }
}

struct ConfirmSpec: Identifiable {
    let id = UUID()
    let title: String
    let message: String
    let ok: String
    var danger = false
    let run: () -> Void
}

extension View {
    func formSheet(_ spec: Binding<FormSpec?>) -> some View {
        modifier(FormSheetMod(spec: spec))
    }
    func confirm(_ spec: Binding<ConfirmSpec?>) -> some View {
        alert(spec.wrappedValue?.title ?? "", isPresented: Binding(get: { spec.wrappedValue != nil }, set: { if !$0 { spec.wrappedValue = nil } }), presenting: spec.wrappedValue) { s in
            Button(s.ok, role: s.danger ? .destructive : nil) { s.run() }
            Button("Hủy", role: .cancel) {}
        } message: { s in
            Text(s.message)
        }
    }
}

struct FormSheetMod: ViewModifier {
    @EnvironmentObject var vm: AppModel
    @Binding var spec: FormSpec?
    func body(content: Content) -> some View {
        content.sheet(item: $spec) { s in FormSheet(spec: s).environmentObject(vm) }
    }
}
