package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.R

/**
 * Code AI workspace shell.
 *
 * GitHub authentication and remote execution are intentionally not simulated here.
 * They require a server-side GitHub App installation and OAuth/token broker.
 */
@Composable
fun CodeWorkspaceScreen(vm: AppViewModel) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    var task by remember { mutableStateOf("") }
    val tabs = listOf(R.string.code_tab_overview, R.string.code_tab_files, R.string.code_tab_changes, R.string.code_tab_terminal, R.string.code_tab_tasks, R.string.code_tab_github, R.string.code_tab_plugins, R.string.code_tab_settings).map { stringResource(it) }
    LaunchedEffect(Unit) { vm.refreshCodeAiStatus() }
    LaunchedEffect(selectedIndex, vm.codeAiConnection?.optLong("id")) {
        if (selectedIndex == 1) vm.refreshCodeAiTree()
        if (selectedIndex == 3 || selectedIndex == 4) vm.refreshCodeAiRuns()
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Accent, fontSize = 26.sp, modifier = Modifier.clickable { vm.back() }.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.code_ai), color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.code_ai_subtitle), color = Muted, fontSize = 11.sp)
            }
            Text(if (vm.codeAiConnection != null) "GitHub: @" + vm.codeAiConnection!!.optString("account_login") else "GitHub: " + stringResource(R.string.code_github_status), color = Muted, fontSize = 10.sp)
        }
        HorizontalDivider(color = Br)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = selectedIndex == index
                Text(
                    tab,
                    color = if (active) Color.White else Tx2,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(start = 5.dp, top = 9.dp, bottom = 9.dp)
                        .background(if (active) Accent else PanelHi, RoundedCornerShape(20.dp))
                        .clickable { selectedIndex = index }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        HorizontalDivider(color = Br)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedIndex) {
                0 -> {
                    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(stringResource(R.string.code_welcome), color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.code_intro), color = Tx2, fontSize = 13.sp, lineHeight = 19.sp)
                            BasicTextField(
                                value = task,
                                onValueChange = { task = it },
                                modifier = Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).border(1.dp, Br, RoundedCornerShape(12.dp)).padding(13.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp),
                                decorationBox = { inner ->
                                    Box {
                                        if (task.isEmpty()) Text(stringResource(R.string.code_task_hint), color = Muted, fontSize = 13.sp)
                                        inner()
                                    }
                                }
                            )
                            Text(
                                stringResource(R.string.code_connect_prompt),
                                color = Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().background(PanelHi, RoundedCornerShape(10.dp)).padding(12.dp)
                            )
                        }
                    }
                    StatusCard(stringResource(R.string.code_github_connect_title), if (vm.codeAiConnection != null) "@" + vm.codeAiConnection!!.optString("account_login") else stringResource(R.string.code_github_status), if (vm.codeAiConnection != null) "GitHub đã được liên kết với tài khoản GynixAI." else stringResource(R.string.code_github_detail))
                    StatusCard("Workspace", stringResource(R.string.code_workspace_status), stringResource(R.string.code_workspace_detail))
                    StatusCard("Tasks", stringResource(R.string.code_tasks_status), stringResource(R.string.code_tasks_detail))
                }
                1 -> {
                    val conn = vm.codeAiConnection
                    val repo = conn?.optString("selected_repo_full_name").orEmpty()
                    if (conn == null) {
                        EmptyWorkspacePanel(stringResource(R.string.code_tab_files), stringResource(R.string.code_files_empty))
                    } else if (repo.isBlank()) {
                        EmptyWorkspacePanel(stringResource(R.string.code_tab_files), "Hãy chọn repository trong tab GitHub trước.")
                    } else {
                        StatusCard("Repository", repo, "Nhánh mặc định: " + conn.optString("default_branch"))
                        Button(onClick = { vm.refreshCodeAiTree() }, enabled = !vm.codeAiBusy) { Text("Làm mới cây thư mục") }
                        if (vm.codeAiTree.isEmpty()) Text("Chưa có dữ liệu tệp hoặc repository đang trống.", color = Muted, fontSize = 12.sp)
                        vm.codeAiTree.forEach { item ->
                            Text(
                                (if (item.optString("type") == "tree") "📁 " else "📄 ") + item.optString("path"),
                                color = Tx2, fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(9.dp)
                            )
                        }
                    }
                }
                2 -> EmptyWorkspacePanel(stringResource(R.string.code_tab_changes), stringResource(R.string.code_changes_empty))
                3 -> {
                    EmptyWorkspacePanel(stringResource(R.string.code_tab_terminal), stringResource(R.string.code_terminal_empty))
                    Button(onClick = { vm.refreshCodeAiRuns() }, enabled = !vm.codeAiBusy) { Text("Làm mới log Actions") }
                    vm.codeAiRuns.forEach { run ->
                        StatusCard(run.optString("name", "GitHub Actions"), run.optString("status") + " / " + run.optString("conclusion"), run.optString("branch") + " · " + run.optString("created_at"))
                    }
                }
                4 -> {
                    StatusCard(stringResource(R.string.code_tab_tasks), stringResource(R.string.code_tasks_status), "Tác vụ build được lấy từ GitHub Actions.")
                    Button(onClick = { vm.refreshCodeAiRuns() }, enabled = !vm.codeAiBusy) { Text("Tải tác vụ gần đây") }
                    vm.codeAiRuns.forEach { run ->
                        StatusCard(run.optString("name", "Workflow"), run.optString("status") + " / " + run.optString("conclusion"), run.optString("branch") + " · " + run.optString("created_at"))
                    }
                }
                5 -> {
                    val conn = vm.codeAiConnection
                    if (conn == null) {
                        StatusCard(stringResource(R.string.code_github_connect_title), if (vm.codeAiConfigured) stringResource(R.string.code_github_status) else stringResource(R.string.code_github_unconfigured), if (vm.codeAiConfigured) "Mỗi người dùng kết nối tài khoản GitHub riêng và chọn repository cần cấp quyền." else stringResource(R.string.code_github_security))
                        Button(onClick = { vm.connectCodeAiGitHub() }, enabled = vm.codeAiConfigured && !vm.codeAiBusy) {
                            Text(if (vm.codeAiBusy) "Đang xử lý…" else "Kết nối GitHub")
                        }
                    } else {
                        StatusCard("GitHub đã kết nối", "@" + conn.optString("account_login"), "Installation: " + conn.optString("account_type"))
                        StatusCard("Repository đang chọn", conn.optString("selected_repo_full_name").ifBlank { "Chưa chọn repository" }, "Nhánh: " + conn.optString("default_branch"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.refreshCodeAiRepositories() }, enabled = !vm.codeAiBusy) { Text("Tải repositories") }
                            Button(onClick = { vm.disconnectCodeAiGitHub() }, enabled = !vm.codeAiBusy) { Text("Ngắt kết nối") }
                        }
                        if (vm.codeAiRepositories.isEmpty()) Text("Chưa tải danh sách repository.", color = Muted, fontSize = 12.sp)
                        vm.codeAiRepositories.forEach { repository ->
                            Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(repository.optString("full_name"), color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(if (repository.optBoolean("private")) "Private repository" else "Public repository", color = Muted, fontSize = 11.sp)
                                    Button(onClick = { vm.selectCodeAiRepository(repository.optString("full_name")) }, enabled = !vm.codeAiBusy) { Text("Chọn dự án") }
                                }
                            }
                        }
                    }
                    if (vm.codeAiMessage.isNotBlank()) Text(vm.codeAiMessage, color = Muted, fontSize = 12.sp)
                    StatusCard(stringResource(R.string.code_permissions_title), "Metadata · Contents · Actions", stringResource(R.string.code_permissions_detail))
                }
                6 -> EmptyWorkspacePanel(stringResource(R.string.code_plugin_title), stringResource(R.string.code_plugin_empty))
                else -> EmptyWorkspacePanel(stringResource(R.string.code_tab_settings), stringResource(R.string.code_settings_empty))
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, status: String, detail: String) {
    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = TextMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(status, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Tx2, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun EmptyWorkspacePanel(title: String, detail: String) {
    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Tx2, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

