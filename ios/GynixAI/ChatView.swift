import SwiftUI
import UIKit

struct ChatView: View {
    @EnvironmentObject var vm: AppModel
    private let chips = ["Giải thích một khái niệm lập trình", "Viết giúp tôi một đoạn code Python", "Tóm tắt một chủ đề cho tôi"]

    var body: some View {
        let p = vm.pal
        VStack(spacing: 0) {
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 12) {
                        if vm.messages.isEmpty && !vm.sending { welcome }
                        ForEach(vm.messages) { m in Bubble(m: m) }
                        if vm.sending {
                            Group {
                                if vm.streamText.isEmpty {
                                    HStack(spacing: 8) {
                                        ProgressView().tint(p.acc)
                                        if !vm.loaderLabel.isEmpty { Text(vm.loaderLabel).font(.footnote).italic().foregroundColor(p.tx3) }
                                    }
                                }
                                else { MarkdownView(text: vm.streamText, pal: p) }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        Color.clear.frame(height: 1).id("bottom")
                    }.padding(12)
                }
                .onChange(of: vm.streamText) { _ in if vm.autoScroll { proxy.scrollTo("bottom") } }
                .onChange(of: vm.messages.count) { _ in proxy.scrollTo("bottom") }
            }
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

struct Bubble: View {
    @EnvironmentObject var vm: AppModel
    let m: Msg

    var body: some View {
        let p = vm.pal
        if m.role == "user" {
            HStack {
                Spacer(minLength: 48)
                Text(m.text).foregroundColor(p.tx).padding(.horizontal, 14).padding(.vertical, 10)
                    .background(p.userBg).clipShape(RoundedRectangle(cornerRadius: 20)).textSelection(.enabled)
            }
        } else if m.isError {
            HStack {
                Text(m.text).font(.footnote).foregroundColor(.red)
                Spacer()
                Button("Thử lại") { vm.retry() }.font(.footnote.bold()).foregroundColor(p.acc)
            }
            .padding(10).background(Color.red.opacity(0.12)).clipShape(RoundedRectangle(cornerRadius: 12))
        } else {
            VStack(alignment: .leading, spacing: 4) {
                MarkdownView(text: m.text, pal: p)
                HStack(spacing: 14) {
                    Button { UIPasteboard.general.string = m.text } label: { Image(systemName: "doc.on.doc") }
                    if m.coins > 0 { Text("🪙 \(String(format: "%.2f", m.coins))") }
                }.font(.caption).foregroundColor(p.tx3)
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

struct InputBar: View {
    @EnvironmentObject var vm: AppModel

    var body: some View {
        let p = vm.pal
        HStack(alignment: .bottom, spacing: 8) {
            Button { vm.toggleWeb() } label: {
                Image(systemName: "globe").font(.system(size: 16, weight: .semibold))
                    .foregroundColor(vm.webSearch ? .white : p.tx2)
                    .frame(width: 40, height: 40)
                    .background(vm.webSearch ? p.acc : p.sf2).clipShape(Circle())
                    .overlay(Circle().stroke(p.br, lineWidth: vm.webSearch ? 0 : 1))
            }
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
            .disabled(!vm.sending && vm.draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        }
        .padding(.horizontal, 10).padding(.vertical, 8).background(p.bg)
    }
}
