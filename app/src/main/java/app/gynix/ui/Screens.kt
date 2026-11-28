package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import app.gynix.ChatViewModel
import app.gynix.Conv
import app.gynix.Msg
import app.gynix.SERVER

private val Bg = Color(0xFF0F1115); private val Panel = Color(0xFF1A1D24)
private val Accent = Color(0xFF6C8CFF); private val Danger = Color(0xFFFF6B6B)

@Composable
fun GynixTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel, onBackground = Color(0xFFE8EAF0), onSurface = Color(0xFFE8EAF0)),
    content = { Surface(color = Bg, modifier = Modifier.fillMaxSize(), content = content) }
)

@Composable
fun LoginScreen(vm: ChatViewModel) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("GynixA.I", style = MaterialTheme.typography.headlineLarge, color = Accent)
        Spacer(Modifier.height(4.dp))
        Text("Đăng nhập bằng tài khoản của bạn", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(user, { user = it }, label = { Text("Tên đăng nhập") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text("Mật khẩu") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        vm.error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(20.dp))
        Button({ vm.login(user, pass) }, enabled = !vm.busy && user.isNotBlank() && pass.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
            if (vm.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Đăng nhập")
        }
        TextButton({ uri.openUri("$SERVER/register.php") }, modifier = Modifier.fillMaxWidth()) { Text("Chưa có tài khoản? Đăng ký") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: ChatViewModel) {
    var input by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Conv?>(null) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    LaunchedEffect(vm.messages.size, vm.sending) {
        val n = vm.messages.size + if (vm.sending) 1 else 0
        if (n > 0) list.animateScrollToItem(n - 1)
    }
    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Xóa cuộc trò chuyện?") },
            text = { Text(c.title) },
            confirmButton = { TextButton({ vm.deleteConv(c.id); toDelete = null }) { Text("Xóa", color = Danger) } },
            dismissButton = { TextButton({ toDelete = null }) { Text("Hủy") } })
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Panel) {
                Text(vm.profile.ifEmpty { "Tài khoản" }, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                Button({ vm.newChat(); scope.launch { drawer.close() } }, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text("+ Cuộc trò chuyện mới") }
                Spacer(Modifier.height(8.dp))
                if (vm.convs.isEmpty()) Text("Chưa có cuộc trò chuyện nào", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f)) {
                    items(vm.convs, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ vm.openConv(c.id); scope.launch { drawer.close() } }, Modifier.weight(1f)) {
                                Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                                    color = if (c.id == vm.currentId) Accent else MaterialTheme.colorScheme.onSurface)
                            }
                            TextButton({ vm.toggleStar(c) }) { Text(if (c.starred) "★" else "☆") }
                            TextButton({ toDelete = c }) { Text("🗑") }
                        }
                    }
                }
                TextButton({ vm.logout() }, Modifier.padding(8.dp)) { Text("Đăng xuất", color = Danger) }
            }
        }
    ) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
                    navigationIcon = { TextButton({ scope.launch { drawer.open() } }) { Text("☰") } },
                    title = {
                        Box {
                            TextButton({ modelMenu = true }) { Text(vm.models.firstOrNull { it.id == vm.model }?.name ?: "Chọn model", maxLines = 1) }
                            DropdownMenu(modelMenu, { modelMenu = false }) {
                                vm.models.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(if (m.available) m.name else "${m.name} (cần Pro)") },
                                        enabled = m.available,
                                        onClick = { vm.selectModel(m.id); modelMenu = false })
                                }
                            }
                        }
                    },
                    actions = { TextButton({ vm.newChat() }) { Text("Mới") } })
            },
            bottomBar = {
                Column(Modifier.background(Bg).navigationBarsPadding().imePadding().padding(12.dp)) {
                    vm.error?.let { Text(it, color = Danger, modifier = Modifier.padding(bottom = 6.dp)) }
                    Row(verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(input, { input = it }, placeholder = { Text("Nhắn tin…") }, maxLines = 5,
                            shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Button({ vm.send(input); input = "" }, enabled = input.isNotBlank() && !vm.sending && vm.model.isNotEmpty(),
                            modifier = Modifier.height(56.dp)) { Text("Gửi") }
                    }
                }
            }
        ) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp), state = list,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(vm.messages) { i, m ->
                    Bubble(m, if (m.isError && i == vm.messages.lastIndex && !vm.sending) ({ vm.retry() }) else null)
                }
                if (vm.sending) item { Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp)); Text("Đang trả lời…", style = MaterialTheme.typography.bodySmall)
                } }
            }
        }
    }
}

@Composable
private fun Bubble(m: Msg, onRetry: (() -> Unit)?) {
    val mine = m.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            color = when { m.isError -> Danger.copy(alpha = .15f); mine -> Accent; else -> Panel },
            shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                SelectionContainer {
                    Text(m.text, color = if (mine) Color.White else if (m.isError) Danger else MaterialTheme.colorScheme.onSurface)
                }
                if (m.coins >= 0) Text("−${"%.2f".format(m.coins)} coin", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f), modifier = Modifier.padding(top = 4.dp))
                if (onRetry != null) TextButton(onRetry) { Text("Thử lại") }
            }
        }
    }
}
