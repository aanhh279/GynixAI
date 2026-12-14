import SwiftUI

struct CodeWorkspaceView: View {
    @EnvironmentObject var vm: AppModel
    @Environment(\.dismiss) private var dismiss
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
                        status(p, "code_github_connect_title", "code_github_status", "code_github_detail")
                        status(p, "code_workspace_title", "code_workspace_status", "code_workspace_detail")
                    case "code_tab_github":
                        status(p, "code_github_connect_title", "code_github_unconfigured", "code_github_security")
                        status(p, "code_permissions_title", "code_permissions_value", "code_permissions_detail")
                    case "code_tab_plugins":
                        status(p, "code_plugin_title", "code_plugin_empty_state", "code_plugin_empty")
                    case "code_tab_files":
                        status(p, "code_tab_files", "code_empty_state", "code_files_empty")
                    case "code_tab_changes":
                        status(p, "code_tab_changes", "code_empty_state", "code_changes_empty")
                    case "code_tab_terminal":
                        status(p, "code_tab_terminal", "code_empty_state", "code_terminal_empty")
                    default:
                        status(p, "code_tab_tasks", "code_tasks_status", "code_tasks_detail")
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
