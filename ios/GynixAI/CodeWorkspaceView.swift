import SwiftUI

struct CodeWorkspaceView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var tab = "Tổng quan"
    @State private var task = ""

    private let tabs = ["Tổng quan", "Files", "Changes", "Terminal", "Tasks", "GitHub", "Plugins"]

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(tabs, id: \.self) { item in
                                Button { tab = item } label: {
                                    Text(item).font(.system(size: 12, weight: tab == item ? .bold : .medium))
                                        .foregroundColor(tab == item ? .white : p.tx2)
                                        .padding(.horizontal, 13).padding(.vertical, 9)
                                        .background(tab == item ? p.acc : p.sf2)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                    }

                    switch tab {
                    case "Tổng quan":
                        panel(p) {
                            Text("Chào mừng đến với Code AI").font(.system(size: 21, weight: .bold)).foregroundColor(p.tx)
                            Text("Mô tả công việc lập trình. Code AI sẽ phân tích repository, đề xuất thay đổi và kiểm thử sau khi GitHub được kết nối.")
                                .font(.system(size: 13)).foregroundColor(p.tx2)
                            TextField("Ví dụ: Phân tích dự án và tìm lỗi build…", text: $task, axis: .vertical)
                                .lineLimit(3...6).font(.system(size: 14)).padding(12)
                                .background(p.bg).clipShape(RoundedRectangle(cornerRadius: 12))
                            Text("Kết nối GitHub để bắt đầu giao việc").font(.system(size: 12, weight: .semibold)).foregroundColor(p.tx3)
                        }
                        status(p, "GitHub", "Chưa kết nối", "Cần đăng ký GitHub App và cấu hình backend token broker.")
                        status(p, "Workspace", "Chưa chọn dự án", "Repository được hiển thị sau khi người dùng cấp quyền.")
                    case "GitHub":
                        status(p, "Kết nối GitHub", "Chưa cấu hình", "Cần GitHub App, HTTPS callback và token broker phía máy chủ. Không nhập PAT hoặc mật khẩu GitHub vào ứng dụng.")
                        status(p, "Quyền tối thiểu", "Metadata · Contents · Actions", "Chỉ cấp quyền trên repository người dùng chọn. Quyền ghi và chạy workflow cần xác nhận.")
                    case "Plugins":
                        status(p, "Plugin Manager", "Chưa có kết nối", "Khu vực quản lý MCP server và plugin sẽ tách biệt khỏi chat thông thường.")
                    case "Files":
                        status(p, "Files", "Chưa có repository", "Cây thư mục sẽ hiển thị sau khi kết nối GitHub.")
                    case "Changes":
                        status(p, "Changes", "Chưa có thay đổi", "Diff của AI sẽ được trình bày để người dùng xem xét trước khi commit.")
                    case "Terminal":
                        status(p, "Build Terminal", "Chưa chạy", "GitHub Actions cung cấp log theo từng job; terminal tương tác cần Codespaces.")
                    default:
                        status(p, "Tasks", "Chưa có tác vụ", "Các tác vụ phân tích, sửa code, kiểm thử và build sẽ hiển thị tại đây.")
                    }
                }
                .padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle("Code AI")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Đóng") { dismiss() }.foregroundColor(p.acc)
                }
            }
        }
        .tint(p.acc)
    }

    private func panel<Content: View>(_ p: Palette, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 11, content: content)
            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 17))
            .overlay(RoundedRectangle(cornerRadius: 17).stroke(p.br, lineWidth: 1))
    }

    private func status(_ p: Palette, _ title: String, _ state: String, _ detail: String) -> some View {
        panel(p) {
            Text(title).font(.system(size: 15, weight: .bold)).foregroundColor(p.tx)
            Text(state).font(.system(size: 12, weight: .bold)).foregroundColor(p.acc)
            Text(detail).font(.system(size: 12)).foregroundColor(p.tx2)
        }
    }
}
