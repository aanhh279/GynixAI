import SwiftUI

struct AuthView: View {
    @EnvironmentObject var vm: AppModel
    @State private var registering = false
    @State private var user = ""
    @State private var email = ""
    @State private var pass = ""
    @State private var confirm = ""
    @State private var agree = false
    @State private var showForgot = false

    var body: some View {
        let p = vm.pal
        ScrollView {
            VStack(spacing: 14) {
                Spacer().frame(height: 40)
                Text("GynixA.I").font(.system(size: 34, weight: .bold)).foregroundColor(p.acc)
                Text(registering ? "Tạo tài khoản" : "Đăng nhập").foregroundColor(p.tx2)
                field("Tên đăng nhập", $user, secure: false)
                if registering { field("Email", $email, secure: false, email: true) }
                field("Mật khẩu", $pass, secure: true)
                if registering {
                    field("Nhập lại mật khẩu", $confirm, secure: true)
                    Toggle("Tôi đồng ý với điều khoản sử dụng", isOn: $agree).tint(p.acc).foregroundColor(p.tx2).font(.footnote)
                }
                if let e = vm.error { Text(e).font(.footnote).foregroundColor(.red).multilineTextAlignment(.center) }
                Button {
                    if registering { vm.register(user, email, pass, confirm, agree) } else { vm.login(user, pass) }
                } label: {
                    Group {
                        if vm.busy { ProgressView().tint(.white) } else { Text(registering ? "Đăng ký" : "Đăng nhập").fontWeight(.semibold) }
                    }
                    .frame(maxWidth: .infinity).frame(height: 46).background(p.acc).foregroundColor(.white).clipShape(Capsule())
                }.disabled(vm.busy)
                if !registering {
                    Button("Quên mật khẩu?") { showForgot = true }.font(.footnote).foregroundColor(p.acc)
                }
                Button(registering ? "Đã có tài khoản? Đăng nhập" : "Chưa có tài khoản? Đăng ký") {
                    registering.toggle(); vm.error = nil
                }.font(.footnote).foregroundColor(p.tx2)
                Text("Phiên bản \(vm.version)").font(.caption).foregroundColor(p.tx3).padding(.top, 20)
            }.padding(.horizontal, 24)
        }
        .background(p.bg.ignoresSafeArea())
        .sheet(isPresented: $showForgot) { ForgotView(initial: user).environmentObject(vm) }
    }

    private func field(_ title: String, _ text: Binding<String>, secure: Bool, email: Bool = false) -> some View {
        let p = vm.pal
        return Group {
            if secure { SecureField(title, text: text) } else { TextField(title, text: text).keyboardType(email ? .emailAddress : .default) }
        }
        .textInputAutocapitalization(.never).autocorrectionDisabled()
        .padding(.horizontal, 14).frame(height: 46)
        .background(p.sf2).foregroundColor(p.tx)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(p.br, lineWidth: 1))
    }
}
