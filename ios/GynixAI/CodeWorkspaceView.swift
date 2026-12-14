import SwiftUI

struct CodeWorkspaceView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var selected = "code_tab_overview"
    @State private var task = ""

    private let tabs = [
        "code_tab_overview", "code_tab_files", "code_tab_changes",
        "code_tab_terminal", "code_tab_tasks", "code_tab_github", "code_tab_plugins"
    ]

    var body: some View {
        let p = vm.pal
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(tabs, id: \.self) { key in
                                Button { selected = key } label: {
                                    Text(LocalizedStringKey(key))
                                        .font(.system(size: 12, weight: selected == key ? .bold : .medium))
                                        .foregroundColor(selected == key ? .white : p.tx2)
                                        .padding(.horizontal, 13).padding(.vertical, 9)
                                        .background(selected == key ? p.acc : p.sf2)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                    }

                    switch selected {
                    case "code_tab_overview":
                        panel(p) {
                            Text("code_welcome").font(.system(size: 21, weight: .bold)).foregroundColor(p.tx)
                            Text("code_intro").font(.system(size: 13)).foregroundColor(p.tx2)
                            TextField("code_task_hint", text: $task, axis: .vertical)
                                .lineLimit(3...6).font(.system(size: 14)).padding(12)
                                .background(p.bg).clipShape(RoundedRectangle(cornerRadius: 12))
                            Text("code_connect_prompt").font(.system(size: 12, weight: .semibold)).foregroundColor(p.tx3)
                        }
                        if let conn = vm.codeAiConnection {
                            status(p, "code_github_connect_title", "@" + conn.s("account_login"), "Đã liên kết tài khoản GitHub với GynixAI.")
                            status(p, "code_workspace_title", conn.s("selected_repo_full_name").isEmpty ? "Chưa chọn repository" : conn.s("selected_repo_full_name"), "Nhánh: " + conn.s("default_branch"))
                        } else {
                            status(p, "code_github_connect_title", "code_github_status", "code_github_detail")
                            status(p, "code_workspace_title", "code_workspace_status", "code_workspace_detail")
                        }
                    case "code_tab_github":
                        githubPanel(p)
                    case "code_tab_files":
                        filesPanel(p)
                    case "code_tab_terminal":
                        runsPanel(p, title: "code_tab_terminal")
                    case "code_tab_tasks":
                        runsPanel(p, title: "code_tab_tasks")
                    case "code_tab_plugins":
                        status(p, "code_plugin_title", "code_plugin_empty_state", "code_plugin_empty")
                    case "code_tab_changes":
                        status(p, "code_tab_changes", "code_empty_state", "code_changes_empty")
                    default:
                        status(p, "code_tab_tasks", "code_tasks_status", "code_tasks_detail")
                    }
                    if !vm.codeAiMessage.isEmpty {
                        Text(vm.codeAiMessage).font(.system(size: 12)).foregroundColor(p.tx2)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(11).background(p.sf2).clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
                .padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationTitle("Code AI")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Close") { dismiss() }.foregroundColor(p.acc)
                }
            }
        }
        .tint(p.acc)
        .task { await vm.refreshCodeAiStatus() }
        .onChange(of: selected) { key in
            if key == "code_tab_files" { Task { await vm.refreshCodeAiTree() } }
            if key == "code_tab_terminal" || key == "code_tab_tasks" { Task { await vm.refreshCodeAiRuns() } }
        }
    }

    @ViewBuilder private func githubPanel(_ p: Pal) -> some View {
        if let conn = vm.codeAiConnection {
            status(p, "code_github_connect_title", "@" + conn.s("account_login"), "GitHub " + conn.s("account_type"))
            status(p, "code_workspace_title", conn.s("selected_repo_full_name").isEmpty ? "Chưa chọn repository" : conn.s("selected_repo_full_name"), "Nhánh: " + conn.s("default_branch"))
            HStack(spacing: 8) {
                Button("Tải repositories") { Task { await vm.refreshCodeAiRepositories() } }
                    .buttonStyle(.borderedProminent).disabled(vm.codeAiBusy)
                Button("Ngắt kết nối") { vm.disconnectCodeAiGitHub() }
                    .buttonStyle(.bordered).disabled(vm.codeAiBusy)
            }
            if vm.codeAiRepositories.isEmpty {
                status(p, "Repositories", "Chưa tải danh sách", "Nhấn Tải repositories để xem những dự án đã cấp quyền.")
            }
            ForEach(Array(vm.codeAiRepositories.enumerated()), id: \.offset) { entry in
                let repo = entry.element
                panel(p) {
                    Text(repo.s("full_name")).font(.system(size: 14, weight: .semibold)).foregroundColor(p.tx)
                    Text(repo.b("private") ? "Private repository" : "Public repository")
                        .font(.system(size: 11)).foregroundColor(p.tx3)
                    Button("Chọn dự án") { vm.selectCodeAiRepository(repo.s("full_name")) }
                        .buttonStyle(.borderedProminent).disabled(vm.codeAiBusy)
                }
            }
        } else {
            status(p, "code_github_connect_title",
                   vm.codeAiConfigured ? "Chưa kết nối" : "Chưa cấu hình",
                   vm.codeAiConfigured
                    ? "Kết nối tài khoản GitHub của bạn và chỉ cấp quyền cho repository cần dùng."
                    : "GitHub App chưa được cấu hình trên máy chủ GynixAI.")
            Button {
                Task {
                    if let url = await vm.startCodeAiGitHubInstall() {
                        openURL(url)
                    }
                }
            } label: {
                HStack {
                    Image(systemName: "chevron.left.forwardslash.chevron.right")
                    Text(vm.codeAiBusy ? "Đang xử lý…" : "Kết nối GitHub")
                }
                .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .disabled(!vm.codeAiConfigured || vm.codeAiBusy)
            status(p, "code_permissions_title", "Metadata · Contents · Actions", "Quyền đọc/ghi và chạy workflow chỉ áp dụng trên repository mà người dùng cấp quyền.")
        }
    }

    @ViewBuilder private func filesPanel(_ p: Pal) -> some View {
        if let conn = vm.codeAiConnection {
            let repoName = conn.s("selected_repo_full_name")
            if repoName.isEmpty {
                status(p, "code_tab_files", "Chưa chọn repository", "Mở tab GitHub để chọn dự án.")
            } else {
                status(p, "code_tab_files", repoName, "Nhánh: " + conn.s("default_branch"))
                Button("Làm mới cây thư mục") { Task { await vm.refreshCodeAiTree() } }
                    .buttonStyle(.bordered).disabled(vm.codeAiBusy)
                ForEach(Array(vm.codeAiTree.enumerated()), id: \.offset) { entry in
                    let item = entry.element
                    HStack(spacing: 8) {
                        Image(systemName: item.s("type") == "tree" ? "folder" : "doc.text")
                            .foregroundColor(p.acc)
                        Text(item.s("path")).font(.system(size: 12)).foregroundColor(p.tx2)
                        Spacer()
                    }
                    .padding(9).background(p.sf).clipShape(RoundedRectangle(cornerRadius: 9))
                }
            }
        } else {
            status(p, "code_tab_files", "Chưa kết nối GitHub", "Kết nối GitHub và chọn repository để xem cây thư mục.")
        }
    }

    @ViewBuilder private func runsPanel(_ p: Pal, title: String) -> some View {
        status(p, title, "GitHub Actions", "Lịch sử workflow gần đây của repository đã chọn.")
        Button("Làm mới lịch sử") { Task { await vm.refreshCodeAiRuns() } }
            .buttonStyle(.bordered).disabled(vm.codeAiBusy)
        ForEach(Array(vm.codeAiRuns.enumerated()), id: \.offset) { entry in
            let run = entry.element
            status(p, run.s("name"), run.s("status") + " / " + run.s("conclusion"), run.s("branch") + " · " + run.s("created_at"))
        }
    }

    private func panel<Content: View>(_ p: Pal, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 11, content: content)
            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
            .background(p.sf).clipShape(RoundedRectangle(cornerRadius: 17))
            .overlay(RoundedRectangle(cornerRadius: 17).stroke(p.br, lineWidth: 1))
    }

    private func status(_ p: Pal, _ title: String, _ state: String, _ detail: String) -> some View {
        panel(p) {
            Text(LocalizedStringKey(title)).font(.system(size: 15, weight: .bold)).foregroundColor(p.tx)
            Text(LocalizedStringKey(state)).font(.system(size: 12, weight: .bold)).foregroundColor(p.acc)
            Text(LocalizedStringKey(detail)).font(.system(size: 12)).foregroundColor(p.tx2)
        }
    }
}
