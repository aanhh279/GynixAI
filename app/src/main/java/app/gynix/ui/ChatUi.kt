package app.gynix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.Conv
import app.gynix.Msg
import app.gynix.str
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(vm: AppViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<Conv?>(null) }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = { DrawerContent(vm, close = { scope.launch { drawer.close() } }, onDelete = { toDelete = it }) }
    ) { ChatBody(vm) { scope.launch { drawer.open() } } }
    toDelete?.let { c ->
        ConfirmDialog("Xóa cuộc trò chuyện?", c.title, "Xóa", danger = true, onDismiss = { toDelete = null }) { vm.deleteConv(c.id) }
    }
}

@Composable
private fun DrawerContent(vm: AppViewModel, close: () -> Unit, onDelete: (Conv) -> Unit) {
    ModalDrawerSheet(drawerContainerColor = Panel) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(vm.username, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(vm.username, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(if (vm.isPro) "PRO" else "FREE", if (vm.isPro) Warn else Muted)
                    if (vm.isAdmin) Tag("ADMIN", Danger)
                }
            }
        }
        GButton("＋  Cuộc trò chuyện mới", Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { vm.newChat(); close() }
        Spacer(Modifier.height(10.dp))
        SectionTitle("Gần đây")
        if (vm.convs.isEmpty()) Text("Chưa có cuộc trò chuyện nào", Modifier.padding(16.dp), color = Muted, fontSize = 13.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(vm.convs, key = { it.id }) { c ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ vm.openConv(c.id); close() }, Modifier.weight(1f)) {
                        Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                            color = if (c.id == vm.currentId) Accent else TextMain)
                    }
                    TextButton({ vm.toggleStar(c) }) { Text(if (c.starred) "★" else "☆", color = Warn) }
                    TextButton({ onDelete(c) }) { Text("✕", color = Muted) }
                }
            }
        }
        HorizontalDivider(color = PanelHi)
        DrawerItem("👤   Trang cá nhân") { vm.go("profile"); close() }
        if (vm.isAdmin) DrawerItem("🛠   Quản trị hệ thống") { vm.go("admin"); close() }
        DrawerItem("⎋   Đăng xuất", Danger) { vm.logout() }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DrawerItem(text: String, color: Color = TextMain, onClick: () -> Unit) {
    Text(text, color = color, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp))
}

@Composable
private fun ChatBody(vm: AppViewModel, openDrawer: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var modelMenu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val count = vm.messages.size + if (vm.sending) 1 else 0
    LaunchedEffect(count) { if (count > 0) list.animateScrollToItem(count - 1) }
    LaunchedEffect(vm.streamText.length / 30) { if (vm.sending && count > 0) list.scrollToItem(count - 1) }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        // ── thanh trên ──
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(openDrawer) { Text("☰", fontSize = 22.sp, color = TextMain) }
            Box {
                Surface(onClick = { modelMenu = true }, shape = RoundedCornerShape(20.dp), color = PanelHi) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✦ ", color = Accent)
                        Text(vm.models.firstOrNull { it.id == vm.model }?.name ?: "Chọn model", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                        Text(" ▾", color = Muted)
                    }
                }
                DropdownMenu(modelMenu, { modelMenu = false }) {
                    vm.models.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (m.available) m.name else "${m.name} (cần Pro)") },
                            enabled = m.available, onClick = { vm.selectModel(m.id); modelMenu = false })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            CoinChip(vm)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clickable { vm.go("profile") }) { Avatar(vm.username, 34.dp) }
            Spacer(Modifier.width(4.dp))
        }

        // ── nội dung ──
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.messages.isEmpty() && !vm.sending) EmptyState(vm)
            else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), state = list, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(vm.messages) { i, m ->
                    MessageItem(m, if (m.isError && i == vm.messages.lastIndex && !vm.sending) ({ vm.retry() }) else null)
                }
                if (vm.sending) item { StreamingItem(vm.streamText) }
            }
        }

        vm.error?.let { Text(it, color = Danger, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

        // ── ô nhập ──
        val canSend = input.isNotBlank() && !vm.sending && vm.model.isNotEmpty()
        Surface(color = PanelHi, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.Bottom) {
                TextField(
                    input, { input = it }, placeholder = { Text("Nhắn tin cho GynixA.I…", color = Muted) }, maxLines = 6, modifier = Modifier.weight(1f),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent
                    )
                )
                Box(
                    Modifier.padding(bottom = 8.dp).size(40.dp).clip(CircleShape)
                        .background(if (canSend) Grad else Brush.linearGradient(listOf(Panel, Panel)))
                        .clickable(enabled = canSend) { vm.send(input); input = "" },
                    contentAlignment = Alignment.Center
                ) { Text("➤", color = if (canSend) Color.White else Muted, fontSize = 17.sp) }
            }
        }
    }
}

@Composable
private fun CoinChip(vm: AppViewModel) {
    val c = vm.info?.optJSONObject("coins") ?: return
    val text = if (c.optBoolean("unlimited")) "🪙 ∞" else {
        val left = (c.optDouble("tokens_limit", 0.0) - c.optDouble("tokens_used", 0.0)).coerceAtLeast(0.0)
        "🪙 " + (if (left % 1.0 == 0.0) "%,d".format(left.toLong()) else "%,.1f".format(left))
    }
    Surface(onClick = { vm.go("profile") }, shape = RoundedCornerShape(20.dp), color = PanelHi) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 13.sp, color = Warn)
    }
}

@Composable
private fun EmptyState(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) { Text("✦", color = Color.White, fontSize = 30.sp) }
        Spacer(Modifier.height(16.dp))
        Text("Xin chào, ${vm.username}!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Hôm nay bạn muốn hỏi gì?", color = Muted, modifier = Modifier.padding(top = 4.dp, bottom = 20.dp))
        listOf("Giải thích lập trình Python cho người mới", "Viết email xin nghỉ phép lịch sự", "Gợi ý ý tưởng kinh doanh nhỏ", "Tóm tắt kiến thức về trí tuệ nhân tạo").forEach { s ->
            Surface(onClick = { vm.send(s) }, color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(s, Modifier.padding(14.dp), fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun AiBadge() {
    Box(Modifier.size(28.dp).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) { Text("✦", color = Color.White, fontSize = 14.sp) }
}

@Composable
private fun StreamingItem(text: String) {
    Row(Modifier.fillMaxWidth()) {
        AiBadge(); Spacer(Modifier.width(10.dp))
        if (text.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Đang suy nghĩ…", color = Muted, fontSize = 13.sp)
        } else RichText(text)
    }
}

@Composable
private fun MessageItem(m: Msg, onRetry: (() -> Unit)?) {
    val clip = LocalClipboardManager.current
    if (m.role == "user") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.widthIn(max = 300.dp).background(Grad, RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                SelectionContainer { Text(m.text, color = Color.White) }
            }
        }
    } else if (m.isError) {
        GCard { Text(m.text, color = Danger); if (onRetry != null) TextButton(onRetry) { Text("↻  Thử lại") } }
    } else {
        Row(Modifier.fillMaxWidth()) {
            AiBadge(); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                RichText(m.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ clip.setText(AnnotatedString(m.text)) }) { Text("Sao chép", fontSize = 12.sp, color = Muted) }
                    if (m.coins >= 0) Text("−${"%.2f".format(m.coins)} coin", color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

private val MD = Regex("\\*\\*(.+?)\\*\\*|`([^`\\n]+)`")
private val HEAD = Regex("^#{1,6}\\s+")
private val BULLET = Regex("^\\s*[-*]\\s+")

/** Markdown rút gọn: **đậm**, `mã`, tiêu đề #, gạch đầu dòng. */
private fun inlineMarkdown(src: String): AnnotatedString = buildAnnotatedString {
    src.lines().forEachIndexed { idx, raw ->
        if (idx > 0) append("\n")
        var line = raw
        var heading = false
        val h = HEAD.find(line)
        val b = BULLET.find(line)
        if (h != null) { line = line.substring(h.value.length); heading = true }
        else if (b != null) line = "• " + line.substring(b.value.length)
        val start = length
        var last = 0
        for (m in MD.findAll(line)) {
            append(line.substring(last, m.range.first))
            if (m.groups[1] != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            else withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33FFFFFF))) { append(m.groupValues[2]) }
            last = m.range.last + 1
        }
        append(line.substring(last))
        if (heading) addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp), start, length)
    }
}

@Composable
fun RichText(text: String, color: Color = TextMain) {
    val clip = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        text.split("```").forEachIndexed { i, part ->
            if (i % 2 == 1) {
                val hasLang = '\n' in part
                val lang = if (hasLang) part.substringBefore('\n').trim() else ""
                val code = (if (hasLang) part.substringAfter('\n') else part).trimEnd()
                Surface(color = Color(0xFF0E1117), shape = RoundedCornerShape(12.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(lang.ifEmpty { "code" }, color = Muted, fontSize = 12.sp)
                            TextButton({ clip.setText(AnnotatedString(code)) }) { Text("Sao chép", fontSize = 12.sp) }
                        }
                        Box(Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                            SelectionContainer { Text(code, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color(0xFFD6DEEB)) }
                        }
                    }
                }
            } else if (part.isNotBlank()) {
                SelectionContainer { Text(inlineMarkdown(part.trim('\n')), color = color, lineHeight = 22.sp) }
            }
        }
    }
}
