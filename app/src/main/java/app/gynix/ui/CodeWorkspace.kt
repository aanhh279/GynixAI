package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel

private val CodeTabs = listOf("Tổng quan", "Files", "Changes", "Terminal", "Tasks", "GitHub", "Cài đặt")

/**
 * Code AI workspace shell.
 *
 * GitHub authentication and remote execution are intentionally not simulated here.
 * They require a server-side GitHub App installation and OAuth/token broker.
 */
@Composable
fun CodeWorkspaceScreen(vm: AppViewModel) {
    var selected by remember { mutableStateOf("Tổng quan") }
    var task by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Accent, fontSize = 26.sp, modifier = Modifier.clickable { vm.back() }.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text("Code AI", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Coding Agent · GynixAI", color = Muted, fontSize = 11.sp)
            }
            Text("GitHub: chưa kết nối", color = Muted, fontSize = 10.sp)
        }
        HorizontalDivider(color = Br)
        Row(
            Modifier.fillMaxWidth().horizontalScrollCompat(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            CodeTabs.forEach { tab ->
                val active = selected == tab
                Text(
                    tab,
                    color = if (active) Color.White else Tx2,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(start = 5.dp, top = 9.dp, bottom = 9.dp)
                        .background(if (active) Accent else PanelHi, RoundedCornerShape(20.dp))
                        .clickable { selected = tab }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        HorizontalDivider(color = Br)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selected) {
                "Tổng quan" -> {
                    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("Chào mừng đến với Code AI", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Mô tả công việc lập trình. AI sẽ phân tích repository, đề xuất thay đổi và kiểm thử khi GitHub được kết nối.", color = Tx2, fontSize = 13.sp, lineHeight = 19.sp)
                            BasicTextField(
                                value = task,
                                onValueChange = { task = it },
                                modifier = Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(12.dp)).border(1.dp, Br, RoundedCornerShape(12.dp)).padding(13.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp),
                                decorationBox = { inner ->
                                    Box {
                                        if (task.isEmpty()) Text("Ví dụ: Phân tích dự án và tìm lỗi build…", color = Muted, fontSize = 13.sp)
                                        inner()
                                    }
                                }
                            )
                            Text(
                                "Kết nối GitHub để bắt đầu giao việc",
                                color = Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().background(PanelHi, RoundedCornerShape(10.dp)).padding(12.dp)
                            )
                        }
                    }
                    StatusCard("GitHub", "Chưa kết nối", "Cần cấu hình GitHub App ở backend GynixAI.")
                    StatusCard("Workspace", "Chưa chọn dự án", "Repository sẽ xuất hiện sau khi người dùng cấp quyền.")
                    StatusCard("Tác vụ", "Chưa có tác vụ", "Build và terminal từ xa chưa được bật.")
                }
                "Files" -> EmptyWorkspacePanel("Files", "Chưa có repository được kết nối. Sau khi cấp quyền GitHub, cây thư mục sẽ hiển thị tại đây.")
                "Changes" -> EmptyWorkspacePanel("Changes", "Các thay đổi của AI sẽ được hiển thị dưới dạng diff để người dùng xem xét trước khi commit.")
                "Terminal" -> EmptyWorkspacePanel("Terminal", "Terminal hiện chưa chạy. GitHub Actions sẽ cung cấp log build; terminal tương tác cần môi trường Codespaces riêng.")
                "Tasks" -> EmptyWorkspacePanel("Tasks", "Danh sách tác vụ AI, kiểm thử và build sẽ hiển thị tại đây.")
                "GitHub" -> {
                    StatusCard("Kết nối GitHub", "Chưa cấu hình", "Cần đăng ký GitHub App, callback HTTPS và token broker phía máy chủ. Không nhập PAT hoặc mật khẩu GitHub vào ứng dụng.")
                    StatusCard("Quyền tối thiểu dự kiến", "Metadata · Contents · Actions", "Chỉ cấp quyền trên repository người dùng chọn. Quyền ghi và chạy workflow phải được xác nhận riêng.")
                }
                else -> EmptyWorkspacePanel("Cài đặt Code AI", "Quản lý model, quyền thao tác, môi trường build và kết nối Plugin sẽ được bổ sung sau.")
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

private fun Modifier.horizontalScrollCompat(): Modifier =
    this.then(Modifier.fillMaxWidth().padding(horizontal = 8.dp))
