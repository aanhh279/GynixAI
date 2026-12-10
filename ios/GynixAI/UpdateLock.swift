import SwiftUI

/// Màn hình KHÓA khi có phiên bản mới: không dùng được app cho tới khi cập nhật.
/// Đếm ngược 3 phút; hết giờ mà chưa bấm thì app TỰ mở trang cập nhật (iOS không cho cài âm thầm).
struct UpdateLockView: View {
    @EnvironmentObject var vm: AppModel
    let info: UpdateInfo

    var body: some View {
        let p = vm.pal
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let left = max(0, Int(vm.updateDeadline.timeIntervalSince(ctx.date)))
            ZStack {
                p.bg.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 14) {
                        Image(systemName: "arrow.down.circle.fill").font(.system(size: 72)).foregroundColor(p.acc).padding(.top, 56)
                        Text("Đã có phiên bản mới").font(.title2.bold()).foregroundColor(p.tx)
                        Text("GynixA.I \(info.name)").font(.headline).foregroundColor(p.acc)
                        Text("Để tiếp tục sử dụng, bạn cần cập nhật lên phiên bản mới nhất. Bản cũ không còn được hỗ trợ vì lý do bảo mật.")
                            .font(.footnote).foregroundColor(p.tx2).multilineTextAlignment(.center)
                        if !info.notes.trimmed.isEmpty {
                            GCard {
                                Text("Có gì mới").font(.caption.bold()).foregroundColor(p.tx3)
                                Text(info.notes).font(.footnote).foregroundColor(p.tx)
                            }
                        }
                        if info.size > 0 {
                            Text(String(format: "Dung lượng: %.1f MB", Double(info.size) / 1_048_576)).font(.caption).foregroundColor(p.tx3)
                        }
                        if !vm.updateOpened {
                            Text(left > 0 ? String(format: "Tự động mở trang cập nhật sau %02d:%02d", left / 60, left % 60) : "Đang mở trang cập nhật…")
                                .font(.subheadline.weight(.semibold)).foregroundColor(K.warn)
                        }
                        if !vm.updateMsg.isEmpty {
                            Text(vm.updateMsg).font(.footnote).foregroundColor(p.tx2).multilineTextAlignment(.center)
                        }
                        GButton(vm.updateOpened ? "Mở lại trang cập nhật" : "Cập nhật ngay") { vm.openUpdate() }
                    }.padding(24)
                }
            }
            .onChange(of: left) { _ in vm.autoUpdateIfDue() }
            .onAppear { vm.autoUpdateIfDue() }
        }
    }
}
