import SwiftUI

/// Nạp thẻ cào ngay trong app: chọn nhà mạng + mệnh giá, nhập seri + mã thẻ → theo dõi kết quả (4 giây/lần, tối đa ~2,5 phút).
struct CardTopupView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    let card: JSON
    let onClose: (Bool) -> Void

    @State private var telco = ""
    @State private var amount: Int64 = 0
    @State private var serial = ""
    @State private var code = ""
    @State private var phase = "form"          // form | sending | pending | done
    @State private var success = false
    @State private var message = ""
    @State private var credited: Int64 = 0
    @State private var orderCode = ""
    @State private var finished = false

    private var telcos: [(String, String)] {
        let o = card.o("telcos") ?? [:]
        return o.keys.sorted().map { ($0, o.s($0)) }
    }
    private var amounts: [Int64] {
        ((card["amounts"] as? [Any]) ?? []).compactMap { ($0 as? NSNumber)?.int64Value }
    }
    private var pct: Int64 { let v = Int64(card.d("credit_percent")); return v == 0 ? 100 : v }
    private var wrongPct: Int64 { let v = Int64(card.d("wrong_percent")); return v == 0 ? 50 : v }

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    switch phase {
                    case "form": form
                    case "sending", "pending":
                        VStack(spacing: 12) {
                            ProgressView().tint(p.acc)
                            Text(phase == "sending" ? "Đang gửi thẻ…" : "Thẻ đang được xử lý, vui lòng chờ (thường vài giây)…").font(.footnote).foregroundColor(p.tx2)
                            if phase == "pending" { Text("Bạn có thể đóng cửa sổ này, kết quả vẫn được cập nhật vào ví.").font(.caption).foregroundColor(p.tx3) }
                        }.frame(maxWidth: .infinity).padding(.vertical, 20)
                    default:
                        VStack(spacing: 8) {
                            Text(success ? "✅" : "⚠️").font(.system(size: 40))
                            Text(message.isEmpty ? (success ? "Nạp thẻ thành công." : "Nạp thẻ không thành công.") : message)
                                .fontWeight(.semibold).foregroundColor(success ? K.good : K.danger).multilineTextAlignment(.center)
                            if success && credited > 0 { Text("Đã cộng \(vnd(Double(credited))) vào ví.").font(.footnote).foregroundColor(p.tx2) }
                            GButton("Xong") { onClose(true); dismiss() }.padding(.top, 8)
                        }.frame(maxWidth: .infinity).padding(.vertical, 10)
                    }
                }.padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle("💳 Nạp thẻ cào").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    if phase != "sending" && phase != "done" { Button(phase == "pending" ? "Đóng" : "Hủy") { onClose(false); dismiss() } }
                }
            }
            .task(id: phase + orderCode) {
                guard phase == "pending", !orderCode.isEmpty else { return }
                for _ in 0..<40 {
                    try? await Task.sleep(nanoseconds: 4_000_000_000)
                    if Task.isCancelled { return }
                    let r = await vm.api("card_status", ["order_code": orderCode])
                    if r.b("ok"), let c = r.o("card"), c.s("state") != "pending" { handle(c); return }
                }
                message = "Thẻ vẫn đang được xử lý. Kết quả sẽ cập nhật ở mục Đơn hàng gần đây."
                phase = "done"; finished = true
            }
        }
        .tint(p.acc)
        .preferredColorScheme(p.dark ? .dark : .light)
        .interactiveDismissDisabled(phase == "sending")
    }

    private var form: some View {
        let p = vm.pal
        return VStack(alignment: .leading, spacing: 10) {
            if !card.s("hint").isEmpty { Text(card.s("hint")).font(.caption).foregroundColor(p.tx3) }
            Text("Nhà mạng").font(.caption).foregroundColor(p.tx3)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 3), spacing: 6) {
                ForEach(telcos, id: \.0) { t in chip(t.1, telco == t.0) { telco = t.0 } }
            }
            Text("Mệnh giá thẻ").font(.caption).foregroundColor(p.tx3)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 3), spacing: 6) {
                ForEach(amounts, id: \.self) { a in chip(fmtInt(a), amount == a) { amount = a } }
            }
            input("Số seri in trên thẻ", $serial)
            input("Mã sau khi cào lớp bạc", $code)
            if amount > 0 {
                let recv = amount * pct / 100
                Text(pct < 100 ? "Bạn nhận khoảng \(vnd(Double(recv))) (\(pct)% mệnh giá) vào ví." : "Bạn nhận \(vnd(Double(recv))) vào ví.")
                    .font(.footnote.weight(.semibold)).foregroundColor(p.acc)
            }
            Text("⚠️ Chọn ĐÚNG mệnh giá. Chọn sai vẫn có thể bị tính nhưng chỉ nhận \(wrongPct)% giá trị. Không chia sẻ mã thẻ cho ai.")
                .font(.caption).foregroundColor(K.warn)
            GButton("Gửi thẻ") { submit() }
        }
    }

    private func chip(_ t: String, _ on: Bool, _ action: @escaping () -> Void) -> some View {
        let p = vm.pal
        return Button(action: action) {
            Text(t).font(.footnote.weight(.semibold)).foregroundColor(on ? .white : p.tx2)
                .frame(maxWidth: .infinity).padding(.vertical, 9)
                .background(on ? p.acc : p.sf2).clipShape(RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(on ? p.acc : p.br, lineWidth: 1))
        }
    }

    private func input(_ title: String, _ text: Binding<String>) -> some View {
        let p = vm.pal
        return TextField(title, text: text)
            .textInputAutocapitalization(.never).autocorrectionDisabled()
            .onChange(of: text.wrappedValue) { v in
                let f = String(v.filter { $0.isLetter || $0.isNumber }.prefix(30))
                if f != v { text.wrappedValue = f }
            }
            .padding(.horizontal, 12).padding(.vertical, 11)
            .background(p.sf2).foregroundColor(p.tx)
            .clipShape(RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(p.br, lineWidth: 1))
    }

    private func handle(_ c: JSON) {
        let oc = c.s("order_code")
        if !oc.isEmpty { orderCode = oc }
        message = c.s("message")
        credited = Int64(c.d("credited"))
        let st = c.s("state")
        success = st == "success"
        phase = st == "pending" ? "pending" : "done"
        if phase == "done" { finished = true; Task { await vm.refreshMe() } }
    }

    private func submit() {
        if telco.isEmpty { vm.say("Chọn nhà mạng") }
        else if amount == 0 { vm.say("Chọn mệnh giá") }
        else if serial.trimmed.count < 6 { vm.say("Nhập số seri") }
        else if code.trimmed.count < 6 { vm.say("Nhập mã thẻ") }
        else {
            phase = "sending"
            let params: JSON = ["telco": telco, "amount": amount, "serial": serial.trimmed, "code": code.trimmed]
            Task {
                let r = await vm.api("card_submit", params)
                if r.b("ok"), let c = r.o("card") { handle(c) }
                else { phase = "form"; let m = r.s("message"); vm.say(m.isEmpty ? "Không gửi được thẻ" : m) }
            }
        }
    }
}
