import SwiftUI
import UniformTypeIdentifiers

/// Admin → Phiên bản ứng dụng: tải IPA (iOS) / APK (Android) lên hoặc thêm link cửa hàng. Bản có mã phiên bản CAO NHẤT tự thành "mới nhất":
/// người dùng nền tảng đó bị khóa màn hình, 3 phút sau không cập nhật thì app tự mở trang cập nhật. iOS và Android tách riêng.
struct AdminVersions: View {
    @EnvironmentObject var vm: AppModel
    @State private var tab = "ios"
    @State private var picking = false
    @State private var form: FormSpec?
    @State private var conf: ConfirmSpec?
    @State private var tick = 0

    private func isLatest(_ v: JSON) -> Bool { Int(v.d("is_latest")) == 1 }

    var body: some View {
        let p = vm.pal
        Page("Phiên bản ứng dụng") {
            FilterChips(items: [("ios", "🍎 iOS"), ("android", "🤖 Android (APK)")], selected: $tab)
            Remote(key: tab + "#" + String(tick), call: { await vm.adminApi("app_versions", ["platform": tab]) }) { d, reload in
                GCard {
                    Text("Tải lên bản mới → bản có mã phiên bản cao nhất tự thành MỚI NHẤT. Người dùng \(tab == "ios" ? "iOS" : "Android") sẽ bị khóa màn hình ngay, sau 3 phút không cập nhật thì app tự mở trang cập nhật. Bản \(tab == "ios" ? "iOS không áp cho Android" : "Android (APK) không áp cho iOS").")
                        .font(.caption).foregroundColor(p.tx3)
                    if tab == "ios" {
                        Text("iOS không cho cài tự động: dùng link App Store / TestFlight / itms-services (khuyên dùng), hoặc tải IPA lên để người dùng cài bằng Sideloadly / AltStore / TrollStore.")
                            .font(.caption).foregroundColor(p.tx3).padding(.top, 4)
                    } else {
                        Text("Máy chủ tự đọc mã / tên / gói từ APK, chỉ nhận gói \(d.s("package")), mã phải LỚN HƠN bản đang là mới nhất.")
                            .font(.caption).foregroundColor(p.tx3).padding(.top, 4)
                    }
                }
                if d["writable"] != nil, !d.b("writable") {
                    GCard { Text("⚠️ Máy chủ chưa ghi được thư mục app/releases — hãy chmod 755/775 cho thư mục này.").font(.footnote).foregroundColor(K.warn) }
                }
                if vm.uploading {
                    GCard {
                        ProgressView(value: vm.uploadProgress).tint(p.acc)
                        Text(vm.uploadStatus).font(.caption).foregroundColor(p.tx2).padding(.top, 4)
                    }
                }
                GButton(tab == "ios" ? "⬆ Tải lên IPA mới" : "⬆ Tải lên APK mới", enabled: !vm.uploading) { picking = true }
                if tab == "ios" { GOutlined("＋ Thêm link App Store / TestFlight") { addUrl() } }

                SectionTitle("CÁC PHIÊN BẢN ĐÃ TẢI LÊN")
                let list = d.a("versions")
                if list.isEmpty { GCard { Text("Chưa có bản nào cho \(tab == "ios" ? "iOS" : "Android").").font(.footnote).foregroundColor(p.tx3) } }
                ForEach(Array(list.enumerated()), id: \.offset) { _, v in
                    GCard {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(v.s("version_name"))  (mã \(Int(v.d("version_code"))))").fontWeight(.semibold).foregroundColor(p.tx)
                                Text(meta(v)).font(.caption).foregroundColor(p.tx3)
                            }
                            Spacer()
                            if isLatest(v) { Tag("MỚI NHẤT", K.good) }
                        }
                        if !v.s("notes").trimmed.isEmpty { Text(v.s("notes")).font(.footnote).foregroundColor(p.tx2).padding(.top, 4) }
                        if !v.s("store_url").isEmpty { Text(v.s("store_url")).font(.caption).foregroundColor(p.acc).padding(.top, 2) }
                        if Int(v.d("has_file")) == 0 && v.s("store_url").isEmpty {
                            Text("(tệp đã được dọn để tiết kiệm dung lượng)").font(.caption2).foregroundColor(p.tx3)
                        }
                        Button("Xóa") {
                            conf = ConfirmSpec(title: "Xóa phiên bản \(v.s("version_name"))?",
                                               message: "Tệp tải về của bản này sẽ bị xóa. Nếu đây là bản mới nhất, bản cao nhất còn lại sẽ thành mới nhất.",
                                               ok: "Xóa", danger: true, run: {
                                vm.adm("app_version_delete", ["id": Int(v.d("id"))]) { _ in reload() }
                            })
                        }.font(.footnote).foregroundColor(K.danger).padding(.top, 4)
                    }
                }
            }
        }
        .formSheet($form).confirm($conf)
        .fileImporter(isPresented: $picking, allowedContentTypes: [.data], allowsMultipleSelection: false) { res in
            guard case .success(let urls) = res, let url = urls.first else { return }
            let want = tab == "ios" ? "ipa" : "apk"
            if url.pathExtension.lowercased() != want { vm.say("Tệp phải có đuôi .\(want)"); return }
            let platform = tab
            var fields: [FF] = []
            if platform == "ios" {
                fields.append(FF("version_name", "Tên phiên bản (vd 3.18)"))
                fields.append(FF("version_code", "Mã phiên bản (số nguyên, lớn hơn bản hiện tại)", "", .number))
            }
            fields.append(FF("notes", "Ghi chú cập nhật (người dùng sẽ thấy)", "", .multiline))
            form = FormSpec(title: "Tải lên " + url.lastPathComponent, fields: fields, ok: "Tải lên", run: { f in
                vm.uploadVersion(url, platform: platform, name: (f["version_name"] ?? "").trimmed,
                                 code: Int((f["version_code"] ?? "").trimmed) ?? 0, notes: (f["notes"] ?? "").trimmed) { ok, msg in
                    vm.say(msg)
                    if ok { tick += 1 }
                }
            })
        }
    }

    private func meta(_ v: JSON) -> String {
        var parts: [String] = []
        let size = v.d("file_size")
        if size > 0 { parts.append(String(format: "%.1f MB", size / 1_048_576)) }
        parts.append("\(Int(v.d("downloads"))) lượt tải")
        parts.append(v.s("uploaded_by"))
        parts.append(v.s("created_at"))
        return parts.filter { !$0.isEmpty }.joined(separator: " · ")
    }

    private func addUrl() {
        form = FormSpec(title: "Thêm bản iOS (link cửa hàng)", fields: [
            FF("version_name", "Tên phiên bản"),
            FF("version_code", "Mã phiên bản (số nguyên)", "", .number),
            FF("url", "Link App Store / TestFlight / itms-services"),
            FF("notes", "Ghi chú cập nhật", "", .multiline)
        ], ok: "Thêm", run: { f in
            vm.adm("app_version_add_url", [
                "platform": "ios", "version_name": (f["version_name"] ?? "").trimmed,
                "version_code": Int((f["version_code"] ?? "").trimmed) ?? 0,
                "url": (f["url"] ?? "").trimmed, "notes": (f["notes"] ?? "").trimmed
            ]) { _ in tick += 1 }
        })
    }
}
