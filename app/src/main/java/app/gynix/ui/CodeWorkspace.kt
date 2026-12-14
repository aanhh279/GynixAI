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
            Text("GitHub: " + stringResource(R.string.code_github_status), color = Muted, fontSize = 10.sp)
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
                    StatusCard(stringResource(R.string.code_github_connect_title), stringResource(R.string.code_github_status), stringResource(R.string.code_github_detail))
                    StatusCard("Workspace", stringResource(R.string.code_workspace_status), stringResource(R.string.code_workspace_detail))
                    StatusCard("Tasks", stringResource(R.string.code_tasks_status), stringResource(R.string.code_tasks_detail))
                }
                1 -> EmptyWorkspacePanel(stringResource(R.string.code_tab_files), stringResource(R.string.code_files_empty))
                2 -> EmptyWorkspacePanel(stringResource(R.string.code_tab_changes), stringResource(R.string.code_changes_empty))
                3 -> EmptyWorkspacePanel(stringResource(R.string.code_tab_terminal), stringResource(R.string.code_terminal_empty))
                4 -> EmptyWorkspacePanel(stringResource(R.string.code_tab_tasks), stringResource(R.string.code_tasks_detail))
                5 -> {
                    StatusCard(stringResource(R.string.code_github_connect_title), stringResource(R.string.code_github_unconfigured), stringResource(R.string.code_github_security))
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

