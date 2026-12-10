import SwiftUI
import UIKit
import PhotosUI
import UniformTypeIdentifiers

private let IMG_EXT: Set<String> = ["png", "jpg", "jpeg", "gif", "webp", "heic"]
private let TEXT_EXT: Set<String> = ["txt", "py", "js", "ts", "html", "css", "json", "php", "cpp", "c", "java", "go", "rs", "md"]

struct ChatView: View {
    @EnvironmentObject var vm: AppModel
    /// Tự cuộn theo chữ đang viết, NHƯNG dừng ngay khi người dùng chạm kéo để xem phần trên; kéo xuống cuối / bấm "↓ Xuống cuối" / gửi tin mới thì theo dõi lại.
    @State private var follow = true
    private let chips = ["Giải thích một khái niệm lập trình", "Viết giúp tôi một đoạn code Python", "Tóm tắt một chủ đề cho tôi"]

    var body: some View {
        let p = vm.pal
        VStack(spacing: 0) {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 12) {
                        if vm.messages.isEmpty && !vm.sending { welcome }
                        ForEach(Array(vm.messages.enumerated()), id: \.element.id) { idx, m in
                            Bubble(idx: idx, m: m, isLast: idx == vm.messages.count - 1)
                        }
                        if vm.sending {
                            Group {
                                if vm.streamText.isEmpty {
                                    HStack(spacing: 8) {
                                        ProgressView().tint(p.acc)
                                        if !vm.loaderLabel.isEmpty { Text(vm.loaderLabel).font(.footnote).italic().foregroundColor(p.tx3) }
                                    }
                                } else { MarkdownView(text: vm.streamText, pal: p) }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        Color.clear.frame(height: 1).id("bottom").onAppear { follow = true }
                    }.padding(12)
                }
                .simultaneousGesture(DragGesture(minimumDistance: 6).onChanged { _ in if vm.sending { follow = false } })
                .onChange(of: vm.streamText) { _ in if vm.autoScroll && follow { proxy.scrollTo("bottom") } }
                .onChange(of: vm.messages.count) { _ in if follow { proxy.scrollTo("bottom") } }
                .onChange(of: vm.sending) { s in follow = true; if s { proxy.scrollTo("bottom") } }
                .overlay(alignment: .bottom) {
                    if !follow && vm.sending {
                        Button { follow = true; proxy.scrollTo("bottom") } label: {
                            Text("↓ Xuống cuối").font(.footnote.weight(.semibold)).foregroundColor(p.tx2)
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(p.sf).clipShape(Capsule()).overlay(Capsule().stroke(p.br, lineWidth: 1))
                        }.padding(.bottom, 10)
                    }
                }
            }
            if vm.depleted { TokenWall() }
            InputBar()
        }
        .background(p.bg)
    }

    private var welcome: some View {
        let p = vm.pal
        return VStack(alignment: .leading, spacing: 10) {
            Text("Xin chào, \(vm.username)").font(.title2.bold()).foregroundColor(p.tx)
            Text("Bạn muốn hỏi gì hôm nay?").foregroundColor(p.tx2)
            ForEach(chips, id: \.self) { c in
                Button { vm.draft = c; vm.send() } label: {
                    Text(c).font(.subheadline).foregroundColor(p.tx2).padding(.horizontal, 14).padding(.vertical, 9)
                        .background(p.sf2).clipShape(Capsule()).overlay(Capsule().stroke(p.br, lineWidth: 1))
                }
            }
        }.padding(.top, 30)
    }
}

/// Hết coin: chặn gửi cho tới khi coin làm mới (đếm ngược) hoặc nâng cấp / nhập key.
struct TokenWall: View {
    @EnvironmentObject var vm: AppModel
    var body: some View {
        let p = vm.pal
        TimelineView(.periodic(from: Date(), by: 1)) { _ in
            let left = vm.coinsResetLeft()
            VStack(spacing: 6) {
                Text("🪙 Bạn đã dùng hết coin").fontWeight(.semibold).foregroundColor(p.tx)
                if left > 0 {
                    Text(String(format: "Coin làm mới sau %d giờ %02d phút %02d giây", left / 3600, (left % 3600) / 60, left % 60)).font(.footnote).foregroundColor(p.tx2)
                }
                HStack(spacing: 10) {
                    GButton("Nâng cấp Pro / nhập key") { vm.wantProfile = true }
                    GOutlined("Làm mới") { vm.reloadMe() }
                }
            }
            .padding(12).frame(maxWidth: .infinity)
            .background(p.sf).overlay(Rectangle().frame(height: 1).foregroundColor(p.br), alignment: .top)
        }
    }
}

struct Bubble: View {
    @EnvironmentObject var vm: AppModel
    let idx: Int
    let m: Msg
    let isLast: Bool
    @State private var zoom: ShareItem2?

    var body: some View {
        let p = vm.pal
        Group {
            if m.role == "user" { userBubble(p) }
            else if m.isError {
                HStack {
                    Text(m.text).font(.footnote).foregroundColor(.red)
                    Spacer()
                    Button("Thử lại") { vm.retry() }.font(.footnote.bold()).foregroundColor(p.acc)
                }
                .padding(10).background(Color.red.opacity(0.12)).clipShape(RoundedRectangle(cornerRadius: 12))
            } else { botBubble(p) }
        }
        .fullScreenCover(item: $zoom) { z in Lightbox(src: z.src) }
    }

    private func userBubble(_ p: Pal) -> some View {
        let pics = m.images.isEmpty ? m.imageUrls : m.images
        let chips = m.files.filter { $0.ext != "img" }
        return HStack {
            Spacer(minLength: 48)
            VStack(alignment: .trailing, spacing: 6) {
                if !pics.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) { ForEach(Array(pics.enumerated()), id: \.offset) { _, u in PicView(src: u, size: 110).onTapGesture { zoom = ShareItem2(src: u) } } }
                    }.frame(maxWidth: 260)
                }
                if !chips.isEmpty {
                    HStack(spacing: 6) {
                        ForEach(Array(chips.enumerated()), id: \.offset) { _, f in
                            Text("📎 " + f.name).font(.caption).foregroundColor(p.tx2).padding(.horizontal, 8).padding(.vertical, 4)
                                .background(p.sf3).clipShape(Capsule())
                        }
                    }
                }
                if !m.text.trimmed.isEmpty {
                    Text(m.text).foregroundColor(p.tx).padding(.horizontal, 14).padding(.vertical, 10)
                        .background(p.userBg).clipShape(RoundedRectangle(cornerRadius: 20)).textSelection(.enabled)
                }
                Button { vm.startEdit(idx) } label: { Image(systemName: "pencil").font(.caption) }.foregroundColor(p.tx3)
            }
        }
    }

    private func botBubble(_ p: Pal) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            if let g = m.genUrl {
                PicView(src: g, size: 280).onTapGesture { zoom = ShareItem2(src: g) }
                if !m.genDesc.isEmpty { Text(m.genDesc).font(.footnote).foregroundColor(p.tx3) }
            } else { MarkdownView(text: m.text, pal: p) }
            HStack(spacing: 16) {
                Button { UIPasteboard.general.string = m.genUrl == nil ? m.text : m.genDesc } label: { Image(systemName: "doc.on.doc") }
                if isLast && !vm.sending { Button { vm.regenerate(idx) } label: { Image(systemName: "arrow.clockwise") } }
                if m.coins > 0 { Text("🪙 \(String(format: "%.2f", m.coins))") }
            }.font(.caption).foregroundColor(p.tx3)
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct ShareItem2: Identifiable { let id = UUID(); let src: String }

struct InputBar: View {
    @EnvironmentObject var vm: AppModel
    @State private var photoItems: [PhotosPickerItem] = []
    @State private var showFiles = false

    var body: some View {
        let p = vm.pal
        VStack(spacing: 6) {
            if vm.editingIndex != nil {
                HStack {
                    Text("✏️ Đang chỉnh sửa tin nhắn — gửi lại để hỏi lại AI").font(.footnote).foregroundColor(p.tx2)
                    Spacer()
                    Button("Hủy") { vm.cancelEdit() }.font(.footnote.bold()).foregroundColor(p.acc)
                }.padding(.horizontal, 12)
            }
            if !vm.attachments.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(vm.attachments) { a in
                            ZStack(alignment: .topTrailing) {
                                if let img = a.img { PicView(src: img, size: 56) }
                                else {
                                    Text("📎 " + a.name).font(.caption).foregroundColor(p.tx2).padding(.horizontal, 10).frame(height: 56)
                                        .background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                Button { vm.removeAttachment(a.id) } label: {
                                    Image(systemName: "xmark.circle.fill").foregroundColor(.white).background(Circle().fill(Color.black.opacity(0.6)))
                                }.offset(x: 5, y: -5)
                            }
                        }
                    }.padding(.horizontal, 12).padding(.top, 4)
                }
            }
            HStack(alignment: .bottom, spacing: 6) {
                PhotosPicker(selection: $photoItems, maxSelectionCount: 4, matching: .images) { pill("photo", false) }
                Button { showFiles = true } label: { pill("paperclip", false) }
                Button { vm.toggleWeb() } label: { pill("globe", vm.webSearch) }
                TextField("Nhắn GynixA.I…", text: $vm.draft, axis: .vertical)
                    .lineLimit(1...6).foregroundColor(p.tx)
                    .padding(.horizontal, 14).padding(.vertical, 10)
                    .background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(p.br, lineWidth: 1))
                Button {
                    if vm.sending { vm.stop() } else { vm.send() }
                } label: {
                    Image(systemName: vm.sending ? "stop.fill" : "arrow.up")
                        .font(.system(size: 16, weight: .bold)).foregroundColor(.white)
                        .frame(width: 40, height: 40).background(p.acc).clipShape(Circle())
                }
                .disabled(!vm.sending && vm.draft.trimmed.isEmpty && vm.attachments.isEmpty)
            }
            .padding(.horizontal, 8)
        }
        .padding(.vertical, 8).background(p.bg)
        .onChange(of: photoItems) { items in
            guard !items.isEmpty else { return }
            Task {
                for it in items {
                    if let d = try? await it.loadTransferable(type: Data.self), let uri = ImageUtil.encode(d) {
                        vm.addAttachment(Attach(name: "ảnh.jpg", ext: "img", data: "", img: uri))
                    } else { vm.say("Không đọc được ảnh này") }
                }
                photoItems = []
            }
        }
        .fileImporter(isPresented: $showFiles, allowedContentTypes: [.item], allowsMultipleSelection: true) { res in
            guard case .success(let urls) = res else { return }
            for u in urls { loadFile(u) }
        }
    }

    private func pill(_ icon: String, _ on: Bool) -> some View {
        let p = vm.pal
        return Image(systemName: icon).font(.system(size: 15, weight: .semibold))
            .foregroundColor(on ? .white : p.tx2).frame(width: 36, height: 40)
            .background(on ? p.acc : Color.clear).clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func loadFile(_ url: URL) {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        let ext = url.pathExtension.lowercased()
        let name = url.lastPathComponent
        guard let data = try? Data(contentsOf: url) else { vm.say("Không đọc được tệp"); return }
        if TEXT_EXT.contains(ext) {
            let text = String(decoding: data.prefix(400_000), as: UTF8.self)
            vm.addAttachment(Attach(name: name, ext: ext, data: text, img: nil))
        } else if IMG_EXT.contains(ext) {
            if let uri = ImageUtil.encode(data) { vm.addAttachment(Attach(name: name, ext: "img", data: "", img: uri)) }
            else { vm.say("Không đọc được ảnh này") }
        } else { vm.say("Chưa hỗ trợ loại tệp .\(ext) — dùng ảnh hoặc tệp văn bản/code") }
    }
}
