import SwiftUI

/// Quên mật khẩu ngay trong app: nhập tài khoản/Gmail → mã 6 số gửi qua Gmail → đặt mật khẩu mới.
struct ForgotView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var step = 1            // 1 tài khoản · 2 mã OTP · 3 mật khẩu mới · 4 xong
    @State private var ident: String
    @State private var code = ""
    @State private var p1 = ""
    @State private var p2 = ""
    @State private var masked = ""
    @State private var busy = false
    @State private var err: String?
    @State private var wait = 0

    init(initial: String = "") { _ident = State(initialValue: initial) }

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    switch step {
                    case 1:
                        note("Nhập tên đăng nhập hoặc Gmail liên kết. Mã xác nhận 6 số sẽ được gửi về Gmail của tài khoản.")
                        field("Tên đăng nhập hoặc Gmail", $ident, keyboard: .emailAddress)
                    case 2:
                        note("Mã xác nhận đã gửi tới \(masked) (hiệu lực 5 phút). Kiểm tra cả mục Spam nếu chưa thấy.")
                        field("Mã 6 số", $code, keyboard: .numberPad)
                    case 3:
                        note("Đặt mật khẩu mới cho tài khoản (6–72 ký tự). Các thiết bị đang đăng nhập sẽ bị đăng xuất.")
                        field("Mật khẩu mới", $p1, secure: true)
                        field("Nhập lại mật khẩu mới", $p2, secure: true)
                    default:
                        Text("✅ Đổi mật khẩu thành công! Hãy đăng nhập bằng mật khẩu mới.").foregroundColor(p.tx)
                    }
                    if let e = err { Text(e).font(.footnote).foregroundColor(K.danger) }
                    GButton(busy ? "Đang xử lý…" : label, enabled: !busy) { next() }
                    if step == 2 {
                        Button(wait > 0 ? "Gửi lại (\(wait)s)" : "Gửi lại mã") { sendCode("forgot_resend") }
                            .disabled(busy || wait > 0).foregroundColor(wait > 0 ? p.tx3 : p.acc).font(.footnote)
                    }
                }.padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle("Quên mật khẩu").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarLeading) { if step < 4 { Button("Hủy") { dismiss() } } } }
            .task(id: wait) { if wait > 0 { try? await Task.sleep(nanoseconds: 1_000_000_000); wait -= 1 } }
        }
        .tint(p.acc)
        .preferredColorScheme(p.dark ? .dark : .light)
    }

    private var label: String {
        switch step { case 1: return "Gửi mã"; case 2: return "Xác nhận"; case 3: return "Đặt lại mật khẩu"; default: return "Đóng" }
    }

    private func note(_ s: String) -> some View { Text(s).font(.footnote).foregroundColor(vm.pal.tx2) }

    private func field(_ title: String, _ text: Binding<String>, secure: Bool = false, keyboard: UIKeyboardType = .default) -> some View {
        let p = vm.pal
        return Group {
            if secure { SecureField(title, text: text) } else { TextField(title, text: text).keyboardType(keyboard) }
        }
        .textInputAutocapitalization(.never).autocorrectionDisabled()
        .padding(.horizontal, 14).frame(height: 46)
        .background(p.sf2).foregroundColor(p.tx)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(p.br, lineWidth: 1))
        .disabled(busy)
    }

    private func call(_ action: String, _ params: JSON, onOk: @escaping (JSON) -> Void) {
        if busy { return }
        busy = true; err = nil
        Task {
            let r = await vm.forgot(action, params)
            busy = false
            if r.b("ok") { onOk(r) }
            else {
                let m = r.s("message")
                err = m.isEmpty ? "Có lỗi, hãy thử lại" : m
                let c = r.s("code")
                if c == "code_expired" || c == "too_many_tries" { step = 1; code = "" }
            }
        }
    }

    private func sendCode(_ action: String) {
        call(action, ["username": ident.trimmed]) { r in
            masked = r.s("masked"); code = ""
            let w = Int(r.d("resend_after")); wait = w > 0 ? w : 60
            step = 2
        }
    }

    private func next() {
        switch step {
        case 1:
            if ident.trimmed.isEmpty { err = "Nhập tên đăng nhập hoặc Gmail" } else { sendCode("forgot_check") }
        case 2:
            let c = code.filter { $0.isNumber }
            if c.count != 6 { err = "Nhập đủ mã 6 số" }
            else { call("forgot_verify", ["username": ident.trimmed, "code": c]) { _ in step = 3 } }
        case 3:
            if p1.count < 6 { err = "Mật khẩu mới tối thiểu 6 ký tự" }
            else if p1.count > 72 { err = "Mật khẩu mới tối đa 72 ký tự" }
            else if p1 != p2 { err = "Mật khẩu nhập lại không khớp" }
            else { call("forgot_reset", ["username": ident.trimmed, "code": code.filter { $0.isNumber }, "new_pass": p1, "new_pass2": p2]) { _ in step = 4 } }
        default:
            dismiss()
        }
    }
}
