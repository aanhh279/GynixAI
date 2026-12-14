package app.gynix.ui

import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.gynix.AppViewModel
import app.gynix.Attach
import app.gynix.Conv
import app.gynix.ImageUtil
import app.gynix.Msg
import app.gynix.SERVER
import app.gynix.jo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DOWNLOAD_URL = "https://gromapp.x10.mx/free/download"
private const val DISCORD_URL = "https://discord.gg/mM9Aj9FdNQ"
private const val LOGO_URL = "$SERVER/image/gromgpt.png"
private val IMG_EXT = setOf("png", "jpg", "jpeg", "gif", "webp")
private val TEXT_EXT = setOf("txt", "py", "js", "ts", "html", "css", "json", "php", "cpp", "c", "java", "go", "rs", "md")
private val FILE_ICON = mapOf(
    "js" to "📜", "ts" to "📜", "py" to "🐍", "php" to "🐘", "html" to "🌐", "css" to "🎨", "json" to "📋", "md" to "📝",
    "txt" to "📄", "cpp" to "⚙️", "c" to "⚙️", "java" to "☕", "go" to "🔵", "rs" to "🦀", "img" to "🖼️"
)
private val LOADING_TEXTS = listOf(
    "Đang kết nối với AI...", "Hãy đợi một chút...", "Đang xử lý yêu cầu...", "Đang tải phản hồi...", "AI đang suy nghĩ...", "Sắp có kết quả rồi..."
)

// ═════════════════════════════════════════ Màn hình chat ═════════════════════════════════════════
@Composable
fun ChatScreen(vm: AppViewModel) {
    var sbOpen by remember { mutableStateOf(false) }
    BackHandler(sbOpen) { sbOpen = false }
    val welcome = vm.messages.isEmpty() && !vm.sending && vm.editingIndex == null

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sbWidth = minOf(maxWidth * 0.84f, 330.dp)
        Column(Modifier.fillMaxSize().imePadding()) {
            ChatTopBar(vm, welcome) { sbOpen = true }
            if (welcome) WelcomeBody(vm) else ChatBody(vm)
        }
        AnimatedVisibility(sbOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color(0x8C000000)).clickableNoRipple { sbOpen = false })
        }
        AnimatedVisibility(
            sbOpen, modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally(tween(280)) { -it }, exit = slideOutHorizontally(tween(280)) { -it }
        ) { Sidebar(vm, sbWidth) { sbOpen = false } }
    }
}

// ───────────────────────────────────────── Thanh trên (#top) ─────────────────────────────────────────
@Composable
private fun ChatTopBar(vm: AppViewModel, welcome: Boolean, openSidebar: () -> Unit) {
    val title = if (welcome) "GynixA.I Enhanced" else vm.convs.firstOrNull { it.id == vm.currentId }?.title ?: "GynixA.I Enhanced"
    Column {
        Row(
            Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(TopBg, Panel))).statusBarsPadding().height(52.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(GI.Menu, openSidebar)
            Spacer(Modifier.width(8.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = (-.1).sp, modifier = Modifier.weight(1f))
            if (!vm.isPro) {
                Row(
                    Modifier.padding(end = 7.dp).height(36.dp).shadow(8.dp, RoundedCornerShape(14.dp), ambientColor = Accent, spotColor = Accent)
                        .clip(RoundedCornerShape(14.dp)).background(Grad).clickable { vm.go("upgrade") }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Ico(GI.Bolt, 12.dp, Color.White, 2.5f)
                    Spacer(Modifier.width(4.dp))
                    Text("Nâng cấp", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box {
                GlassIconButton(GI.Bell, { vm.go("notifs") })
                if (vm.unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp).size(8.dp).background(Danger, CircleShape).border(1.5.dp, TopBg, CircleShape))
            }
        }
        HorizontalDivider(color = Br)
    }
}

// ───────────────────────────────────────── Màn chào ─────────────────────────────────────────
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WelcomeBody(vm: AppViewModel) {
    val chips = listOf(
        "💻 Code" to "Viết cho tôi một hàm Python đọc file CSV và xử lý dữ liệu",
        "✍️ Viết lách" to "Viết một đoạn mở đầu hấp dẫn cho bài luận về AI",
        "📚 Học tập" to "Giải thích Machine Learning theo cách đơn giản nhất",
        "🌿 Cuộc sống" to "Gợi ý 5 thói quen buổi sáng giúp tăng năng suất",
        "💡 Ý tưởng" to "Brainstorm 10 ý tưởng kinh doanh nhỏ bắt đầu ngay"
    )
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Text(
                "Xin chào, ${vm.username}!", textAlign = TextAlign.Center, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.8).sp,
                style = TextStyle(brush = Brush.verticalGradient(listOf(if (ThemeState.pal.dark) Color.White else TextMain, if (ThemeState.pal.dark) Color(0xFFF3A9AE) else Accent)), fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.8).sp)
            )
            Text("Tôi có thể giúp gì cho bạn hôm nay?", color = Tx2, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp, bottom = 20.dp), textAlign = TextAlign.Center)
            FlowRow(
                Modifier.widthIn(max = 660.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                chips.forEach { (label, q) ->
                    Text(
                        label, color = Tx2, fontSize = 11.5.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(50)).clickable { vm.sendText(q) }.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        Composer(vm, welcome = true)
    }
}

// ───────────────────────────────────────── Khung hội thoại ─────────────────────────────────────────
@Composable
private fun ChatBody(vm: AppViewModel) {
    val list = rememberLazyListState()
    val count = vm.messages.size + if (vm.sending) 1 else 0
    val scope = rememberCoroutineScope()
    // Tự cuộn theo chữ đang viết, NHƯNG dừng ngay khi người dùng chạm kéo để xem phần trên (trước đây mỗi 30 ký tự lại bị giật về đầu tin đang viết);
    // kéo xuống tới cuối (hoặc bấm "↓ Xuống cuối", hoặc gửi tin mới) thì theo dõi lại.
    var follow by remember { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) follow = false else { delay(400); if (!list.canScrollForward) follow = true } }
    LaunchedEffect(list) { snapshotFlow { list.canScrollForward }.collect { if (!it) follow = true } }
    LaunchedEffect(vm.sending) { if (vm.sending) follow = true }
    LaunchedEffect(count) { if (count > 0 && vm.autoScroll && follow) list.animateScrollToItem(count - 1) }
    LaunchedEffect(vm.streamText.length / 30) { if (vm.autoScroll && follow && vm.sending && count > 0) list.scrollBy(1_000_000f) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 800.dp).fillMaxSize().padding(horizontal = 10.dp), state = list, contentPadding = PaddingValues(top = 10.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(vm.messages) { i, m ->
                    MessageRow(vm, i, m, isLast = i == vm.messages.lastIndex)
                }
                if (vm.sending) item { StreamingRow(vm) }
            }
            if (!follow && vm.sending) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp)).background(Panel)
                    .border(1.dp, Br, RoundedCornerShape(20.dp)).clickableNoRipple { follow = true; scope.launch { list.scrollBy(1_000_000f) } }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) { Text("↓ Xuống cuối", color = Tx2, fontSize = 12.5.sp) }
        }
        Composer(vm, welcome = false)
    }
}

@Composable
private fun PulseDot(size: Dp = 9.dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val s by t.animateFloat(.55f, 1f, infiniteRepeatable(tween(1150), RepeatMode.Reverse), label = "s")
    Box(Modifier.size(size).scale(s).alpha(.45f + .55f * s).background(Accent, CircleShape))
}

@Composable
private fun BotAvatar() {
    Box(
        Modifier.padding(top = 2.dp).size(26.dp).border(2.dp, Accent.copy(alpha = .35f), CircleShape).padding(2.dp).clip(CircleShape).background(BrandGrad),
        contentAlignment = Alignment.Center
    ) { Text("G", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun UserAvatar(vm: AppViewModel) {
    val bmp = rememberAvatarBitmap(vm.avatar)
    Box(
        Modifier.padding(top = 2.dp).size(26.dp).border(2.dp, Accent.copy(alpha = .35f), CircleShape).padding(2.dp).clip(CircleShape).background(Sf3),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(vm.username.take(1).uppercase().ifEmpty { "U" }, color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActBtn(icon: IcoDef, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Ico(icon, 15.dp, Muted) }
}

@Composable
private fun MessageRow(vm: AppViewModel, idx: Int, m: Msg, isLast: Boolean) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val isUser = m.role == "user"
    val time = if (vm.showTime && m.time > 0) SimpleDateFormat("HH:mm", Locale("vi", "VN")).format(Date(m.time)) else ""

    if (m.isError) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            BotAvatar(); Spacer(Modifier.width(9.dp))
            Column(
                Modifier.weight(1f, fill = false).background(Color(0x0FEF4444), RoundedCornerShape(10.dp)).border(1.dp, Color(0x33EF4444), RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text("⚠️", fontSize = 26.sp)
                Text("Có lỗi xảy ra", color = Danger, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                Text(m.text, color = Muted, fontSize = 12.5.sp, lineHeight = 20.sp)
                if (isLast && !vm.sending) Text(
                    "↻  Thử lại", color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).clickable { vm.retry() }.padding(vertical = 4.dp, horizontal = 2.dp)
                )
            }
        }
        return
    }

    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        if (!isUser) { BotAvatar(); Spacer(Modifier.width(9.dp)) }
        Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.then(if (isUser) Modifier.background(Brush.linearGradient(listOf(UserBg, Sf3)), shape).border(1.dp, Br2, shape) else Modifier.background(BotBg, shape).border(1.dp, Br, shape))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (isUser) {
                    if (m.text.isNotEmpty()) SelectionContainer { Text(m.text, fontSize = 14.sp, lineHeight = 24.sp, color = TextMain) }
                    if (m.images.isNotEmpty()) Row(Modifier.padding(top = if (m.text.isNotEmpty()) 6.dp else 0.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        m.images.forEach { ImageThumb(it, 120.dp, null) }
                    } else if (m.imageUrls.isNotEmpty()) {
                        // ảnh đã lưu trên máy chủ (mở lại app / đoạn chat cũ / gửi từ web)
                        var viewing by remember { mutableStateOf<String?>(null) }
                        Row(Modifier.padding(top = if (m.text.isNotEmpty()) 6.dp else 0.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            m.imageUrls.forEach { u -> ImageStore.resolve(u)?.let { real -> RemoteThumb(real, 120.dp) { viewing = real } } }
                        }
                        viewing?.let { ImageLightbox(it) { viewing = null } }
                    }
                    val chips = m.files.filter { it.second != "img" || (m.images.isEmpty() && m.imageUrls.isEmpty()) }
                    if (chips.isNotEmpty()) Column(Modifier.padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        chips.forEach { (name, ext) -> FileChip(name, ext, null) }
                    }
                } else if (m.genUrl != null) GenImageBlock(m.genUrl, m.genDesc, if (isLast && !vm.sending) ({ vm.regenerate(idx) }) else null)
                else RichText(m.text)
            }
            if (time.isNotEmpty()) Text(time, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp, top = 2.dp))
            Row(Modifier.padding(top = 2.dp)) {
                ActBtn(GI.Copy) { clip.setText(AnnotatedString(m.text)); vm.say("Đã sao chép") }
                if (isUser) ActBtn(GI.Edit) { vm.startEdit(idx) } else {
                    ActBtn(GI.Refresh) { vm.regenerate(idx) }
                    ActBtn(GI.Share) {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, if (m.genUrl != null) "${m.genDesc}\n${m.genUrl}" else m.text) }, "Chia sẻ câu trả lời"))
                    }
                }
            }
        }
        if (isUser) { Spacer(Modifier.width(9.dp)); UserAvatar(vm) }
    }
}

@Composable
private fun StreamingRow(vm: AppViewModel) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(vm.streamText.isEmpty()) { while (vm.streamText.isEmpty()) { delay(3000); tick++ } }
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        BotAvatar(); Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f, fill = false).background(BotBg, shape).border(1.dp, Br, shape).padding(horizontal = 12.dp, vertical = 9.dp)) {
            if (vm.streamText.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(vm.loaderLabel.ifEmpty { LOADING_TEXTS[tick % LOADING_TEXTS.size] }, color = Muted, fontSize = 12.5.sp, fontStyle = FontStyle.Italic)
                    Spacer(Modifier.width(8.dp)); PulseDot(8.dp)
                }
            } else {
                RichText(vm.streamText)
                Spacer(Modifier.height(4.dp)); PulseDot()
            }
        }
    }
}

@Composable
private fun ImageThumb(dataUri: String, size: Dp, onRemove: (() -> Unit)?) {
    val bmp = remember(dataUri) { ImageUtil.decode(dataUri) }
    Box(Modifier.size(size)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("🖼️", fontSize = 22.sp)
        }
        if (onRemove != null) Box(
            Modifier.align(Alignment.TopEnd).padding(3.dp).size(20.dp).clip(CircleShape).background(Color(0xCC000000)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) { Ico(GI.Close, 10.dp, Color.White, 2.5f) }
    }
}

@Composable
private fun FileChip(name: String, ext: String, onRemove: (() -> Unit)?) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(FILE_ICON[ext] ?: "📎", fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text(name, color = Tx2, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
        if (onRemove != null) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(18.dp).clip(CircleShape).background(PanelHi).border(1.dp, Br, CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) { Ico(GI.Close, 9.dp, Muted, 2.5f) }
        }
    }
}

// ───────────────────────────────────────── Ô nhập (composer-worm) ─────────────────────────────────────────
private fun hms(s: Long) = "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)

@Composable
private fun TokenWall(vm: AppViewModel) {
    var left by remember { mutableLongStateOf(vm.coinsResetLeft()) }
    var redeem by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    LaunchedEffect(Unit) { while (true) { left = vm.coinsResetLeft(); delay(1000) } }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(Color(0x12F59E0B), RoundedCornerShape(12.dp)).border(1.dp, Color(0x47F59E0B), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row {
            Text("🪙", fontSize = 18.sp); Spacer(Modifier.width(10.dp))
            Column {
                Text("Hết coin tesk!", color = Warn, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "Bạn đã dùng hết ${vm.coinsLimit} lượt chat miễn phí. Nâng cấp Pro hoặc nhập key thử nghiệm để tiếp tục." + if (left > 0) " Phục hồi sau ${hms(left)}." else "",
                    color = Muted, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("⚡ Nâng cấp Pro", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(Color(0xFFB3121F), Color(0xFFFF6B6B)))).clickable { vm.go("upgrade") }.padding(horizontal = 13.dp, vertical = 6.dp))
            Text("🔑 Nhập key", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x26B3121F)).border(1.dp, Color(0x66B3121F), RoundedCornerShape(8.dp)).clickable { redeem = true }.padding(horizontal = 13.dp, vertical = 6.dp))
            Text("Lấy key miễn phí", color = Tx2, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Sf3).border(1.dp, Br2, RoundedCornerShape(8.dp)).clickable { uri.openUri(SERVER) }.padding(horizontal = 11.dp, vertical = 5.dp))
        }
    }
    if (redeem) FormDialog("Nhập key Pro", listOf(Field("key", "GROMGPT-XXXXX-XXXXX-XXXXX-XXXXX")), "Kích hoạt", { redeem = false }) { f ->
        vm.run({ vm.api.user("redeem_key", jo("key" to f["key"].orEmpty().trim())) }) { vm.reloadMe() }
    }
}

@Composable
private fun Composer(vm: AppViewModel, welcome: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var focused by remember { mutableStateOf(false) }
    val locked = vm.depleted
    val hasContent = vm.draft.isNotBlank() || vm.attachments.isNotEmpty()
    val canSend = hasContent && !locked && vm.model.isNotEmpty()

    suspend fun addImage(uri: Uri, name: String) {
        val data = withContext(Dispatchers.IO) { ImageUtil.encode(ctx, uri) }
        if (data == null) vm.say("Không đọc được ảnh này") else vm.addAttachment(Attach(name, "img", "", data))
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    runCatching { ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null } }.getOrNull()
                } ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in TEXT_EXT) {
                    val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().take(400_000).toByteArray().toString(Charsets.UTF_8) } }.getOrNull() }
                    if (text == null) vm.say("Không đọc được tệp này") else vm.addAttachment(Attach(name, ext, text))
                } else if (ext in IMG_EXT) addImage(uri, name)
                else vm.say("Định dạng .$ext chưa được hỗ trợ")
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        uris.forEach { uri -> scope.launch { addImage(uri, "anh_${System.currentTimeMillis() % 100000}.jpg") } }
    }

    Column(Modifier.fillMaxWidth().background(Color.Transparent).padding(horizontal = 10.dp).padding(top = 8.dp, bottom = 8.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = if (welcome) 660.dp else 800.dp).fillMaxWidth()) {
            if (locked && !vm.isPro) TokenWall(vm)
            vm.editingIndex?.let {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).background(Accent.copy(alpha = .1f), RoundedCornerShape(8.dp)).border(1.dp, Accent.copy(alpha = .3f), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Ico(GI.Edit, 12.dp, Accent); Spacer(Modifier.width(5.dp))
                    Text("Đang chỉnh sửa tin nhắn", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("✕ Hủy", color = Muted, fontSize = 11.5.sp, modifier = Modifier.clip(RoundedCornerShape(5.dp)).clickable { vm.cancelEdit() }.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (vm.attachments.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.attachments.forEachIndexed { i, a ->
                    if (a.img != null) ImageThumb(a.img, 64.dp) { vm.removeAttachment(i) } else FileChip(a.name, a.ext, { vm.removeAttachment(i) })
                }
            }
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier.fillMaxWidth().alpha(if (locked) .38f else 1f).clip(shape).background(Panel)
                    .border(1.dp, if (focused) (if (ThemeState.pal.dark) Color(0x4DFFFFFF) else Br3) else ComposerBr, shape).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)
            ) {
                Box(Modifier.fillMaxWidth().heightIn(min = 26.dp)) {
                    if (vm.draft.isEmpty()) Text("Hỏi bất kỳ điều gì...", color = Muted, fontSize = 16.sp, lineHeight = 24.sp)
                    BasicTextField(
                        vm.draft, { if (!locked) vm.draft = it }, enabled = !locked, maxLines = 6,
                        textStyle = TextStyle(color = TextMain, fontSize = 16.sp, lineHeight = 24.sp), cursorBrush = SolidColor(Accent),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                    )
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!welcome) {
                            Pill(GI.Globe, "Web", on = vm.webSearch, dot = true) { vm.toggleWeb() }
                        }
                        Pill(GI.Image, "Ảnh", on = false) { if (!locked) imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        Pill(GI.Clip, "Đính kèm", on = false) { if (!locked) picker.launch(arrayOf("*/*")) }
                    }
                    Spacer(Modifier.width(8.dp))
                    val busy = vm.sending
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (busy) Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF3B82F6))) else if (canSend) Grad else Brush.linearGradient(listOf(Color(0xFF222225), Color(0xFF222225))))
                            .clickable(enabled = busy || canSend) { if (busy) vm.stop() else vm.send() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (busy) Ico(GI.Stop, 14.dp, Color.White)
                        else Ico(GI.Send, 18.dp, if (canSend) OnAccent else Color(0xFF6D6D73), 2.5f)
                    }
                }
            }
            if (!welcome) Text("GynixA.I có thể mắc lỗi. Kiểm tra thông tin quan trọng.", color = Muted, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

/** .itb / .wlc-attach của web: viên thuốc cao 36, viền mờ, bật thì đổi sang đỏ. */
@Composable
private fun Pill(icon: IcoDef, label: String, on: Boolean, dot: Boolean = false, onClick: () -> Unit) {
    val c = if (on) Accent else Tx2
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(if (on) Accent.copy(alpha = .12f) else Color.Transparent)
            .border(1.dp, if (on) Accent else PillBr, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot) { Box(Modifier.size(5.dp).background(if (on) Accent else Muted, CircleShape)); Spacer(Modifier.width(7.dp)) }
        Ico(icon, 15.dp, c); Spacer(Modifier.width(7.dp))
        Text(label, color = c, fontSize = 13.sp, maxLines = 1)
    }
}

// ═════════════════════════════════════════ Sidebar (mobile) ═════════════════════════════════════════
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Sidebar(vm: AppViewModel, width: Dp, close: () -> Unit) {
    val uri = LocalUriHandler.current
    var query by remember { mutableStateOf("") }
    var userMenu by remember { mutableStateOf(false) }
    var ctxConv by remember { mutableStateOf<Conv?>(null) }
    // Mở sidebar mà chưa có ảnh đại diện (đăng nhập lỗi mạng / đổi ảnh từ web) → tải lại
    LaunchedEffect(Unit) { vm.refreshAvatar() }
    var rename by remember { mutableStateOf<Conv?>(null) }
    var delete by remember { mutableStateOf<Conv?>(null) }
    var logoutAsk by remember { mutableStateOf(false) }
    BackHandler(userMenu) { userMenu = false }

    val shown = remember(vm.convs, query) { if (query.isBlank()) vm.convs else vm.convs.filter { it.title.contains(query, ignoreCase = true) } }
    // Nhóm giống web: ĐÃ GHIM / HÔM NAY / HÔM QUA / TRƯỚC ĐÓ (tính theo 24h trôi, như renderSidebar() của web)
    val rows = remember(shown) {
        val now = System.currentTimeMillis(); val d = 86_400_000L
        val rest = shown.filter { !it.starred }
        buildList<Any> {
            for ((label, list) in listOf(
                "ĐÃ GHIM" to shown.filter { it.starred },
                "HÔM NAY" to rest.filter { now - it.ts < d },
                "HÔM QUA" to rest.filter { now - it.ts in d until 2 * d },
                "TRƯỚC ĐÓ" to rest.filter { now - it.ts >= 2 * d }
            )) if (list.isNotEmpty()) { add(label); addAll(list) }
        }
    }

    Box(Modifier.width(width).fillMaxHeight().shadow(16.dp).background(Bg).drawBehind { drawRect(Br, Offset(size.width - 1f, 0f), Size(1f, size.height)) }) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RemoteLogo(LOGO_URL, 34.dp, onClick = { vm.newChat(); close() })
            }
            // "Đoạn chat mới" — pill --grad
            Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(42.dp).shadow(10.dp, RoundedCornerShape(50), ambientColor = Accent, spotColor = Accent).clip(RoundedCornerShape(50)).background(Grad).clickable { vm.newChat(); close() },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Ico(GI.Plus, 16.dp, OnAccent, 2.5f); Spacer(Modifier.width(8.dp))
                    Text("Đoạn chat mới", color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // Không gian Code AI tách biệt khỏi chat thông thường.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(13.dp)).background(PanelHi)
                    .border(1.dp, Br, RoundedCornerShape(13.dp))
                    .clickable { close(); vm.go("codeai") }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Ico(GI.Monitor, 17.dp, Accent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(app.gynix.R.string.code_ai), color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(app.gynix.R.string.code_sidebar_caption), color = Muted, fontSize = 10.sp)
                }
                Text("›", color = Accent, fontSize = 21.sp)
            }
            // tìm kiếm
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Ico(GI.Search, 13.dp, Muted); Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Tìm kiếm đoạn chat...", color = Muted, fontSize = 12.sp)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = TextMain, fontSize = 12.sp), cursorBrush = SolidColor(Accent), modifier = Modifier.fillMaxWidth())
                }
            }
            Text("LỊCH SỬ TRÒ CHUYỆN", color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.1.sp, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (shown.isEmpty()) {
                    if (vm.convsLoading) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(30.dp), color = Accent, trackColor = Br2, strokeWidth = 2.5.dp)
                        Text("Đang tải đoạn chat...", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
                        Text("Đồng bộ từ server", color = Muted.copy(alpha = .6f), fontSize = 10.5.sp)
                    } else Text(if (query.isBlank()) "Chưa có đoạn chat nào" else "Không tìm thấy", color = Muted, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                    items(rows, key = { (it as? Conv)?.id ?: "h:$it" }) { row ->
                        if (row is String) {
                            Text(row, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp, modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 4.dp))
                            return@items
                        }
                        val c = row as Conv
                        val active = c.id == vm.currentId
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.dp).clip(RoundedCornerShape(12.dp))
                                .then(if (active) Modifier.background(Accent.copy(alpha = .12f)).drawBehind { drawRect(Accent, Offset(0f, size.height * .14f), Size(3.dp.toPx(), size.height * .72f)) } else Modifier)
                                .combinedClickable(onClick = { vm.openConv(c.id); close() }, onLongClick = { ctxConv = c }).padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (c.starred) { Ico(GI.Pin, 13.dp, Warn); Spacer(Modifier.width(7.dp)) }
                            Text(c.title, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, color = if (active) Accent else TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                            Box(Modifier.size(36.dp).clip(CircleShape).clickable { ctxConv = c }, contentAlignment = Alignment.Center) { Ico(GI.Dots, 15.dp, Muted) }
                        }
                    }
                }
            }

            // ── chân: thẻ người dùng ──
            HorizontalDivider(color = Br)
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(18.dp))
                    .clickable { userMenu = !userMenu }.padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Avatar(vm.username, 36.dp, vm.avatar)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(vm.username, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 2.dp)) {
                        if (vm.isAdmin) RoleBadge("ADMIN", Color(0xFFFF6B35))
                        if (vm.isPro) RoleBadge("PRO", Vi)
                    }
                }
                Text("›", color = Muted, fontSize = 22.sp)
            }
        }

        // ── menu người dùng (#ud) ──
        if (userMenu) {
            Box(Modifier.fillMaxSize().clickableNoRipple { userMenu = false })
            val dark = ThemeState.pal.dark
            Column(
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 84.dp).fillMaxWidth()
                    .shadow(20.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(if (dark) Color(0xFF141416) else Panel)
                    .border(1.dp, if (dark) Color(0x1AFFFFFF) else Br2, RoundedCornerShape(16.dp)).padding(6.dp)
            ) {
                fun go(f: () -> Unit) { userMenu = false; close(); f() }
                MenuItem(GI.Gear, "Cài đặt") { go { vm.openSettings("chung") } }
                MenuItem(GI.User, "Cá nhân hóa") { go { vm.openSettings("canhan") } }
                if (!vm.isPro) MenuItem(GI.Star, "Nâng cấp Pro") { go { vm.go("upgrade") } }
                MenuItem(GI.Monitor, "Tải app Windows", tint = Color(0xFF5AA3E8)) { go { uri.openUri(DOWNLOAD_URL) } }
                MenuItem(GI.Chat, "Discord") { go { uri.openUri(DISCORD_URL) } }
                if (vm.isAdmin) MenuItem(GI.Shield, "Quản trị Admin", tint = Color(0xFFFF6B35)) { go { vm.go("admin") } }
                MenuItem(GI.Logout, "Đăng xuất", red = true) { userMenu = false; logoutAsk = true }
            }
        }
    }

    // ── menu ngữ cảnh đoạn chat (#ctx-menu) ──
    ctxConv?.let { c ->
        val ctx = LocalContext.current
        Dialog({ ctxConv = null }) {
            Column(Modifier.widthIn(min = 230.dp).clip(RoundedCornerShape(16.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(16.dp)).padding(4.dp)) {
                Text(c.title, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp))
                CtxItem("Đổi tên") { ctxConv = null; rename = c }
                CtxItem(if (c.starred) "Bỏ ghim đoạn chat" else "Ghim đoạn chat") { ctxConv = null; vm.toggleStar(c) }
                CtxItem("Xuất / Export") {
                    ctxConv = null
                    vm.exportConv(c) { text ->
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, c.title); putExtra(Intent.EXTRA_TEXT, text) }, "Xuất đoạn chat"))
                    }
                }
                HorizontalDivider(color = Br, modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp))
                CtxItem("Xóa", red = true) { ctxConv = null; delete = c }
            }
        }
    }
    rename?.let { c -> FormDialog("Đổi tên đoạn chat", listOf(Field("t", "Tên mới", c.title)), "Lưu", { rename = null }) { f -> vm.renameConv(c, f["t"].orEmpty()) } }
    delete?.let { c -> ConfirmDialog("Xóa cuộc trò chuyện?", c.title, "Xóa", danger = true, onDismiss = { delete = null }) { vm.deleteConv(c.id) } }
    if (logoutAsk) ConfirmDialog("Đăng xuất?", "Bạn có chắc muốn đăng xuất khỏi thiết bị này?", "Đăng xuất", danger = true, onDismiss = { logoutAsk = false }) { logoutAsk = false; close(); vm.logout() }
}

@Composable
private fun RoleBadge(text: String, c: Color) {
    Text(text, color = c, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .3.sp, modifier = Modifier.background(c.copy(alpha = .12f), RoundedCornerShape(8.dp)).border(1.dp, c.copy(alpha = .35f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
}

@Composable
private fun MenuItem(icon: IcoDef, label: String, tint: Color? = null, red: Boolean = false, onClick: () -> Unit) {
    val dark = ThemeState.pal.dark
    val c = if (red) Color(0xFFFF6B6B) else tint ?: Tx2
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
            .background(if (red) Color(0x14FF2D3D) else if (dark) Color(0xFF1B1B1E) else PanelHi)
            .border(1.dp, if (red) Color(0x4DFF2D3D) else if (dark) Color(0x12FFFFFF) else Br, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { Ico(icon, 16.dp, c); Spacer(Modifier.width(12.dp)); Text(label, color = c, fontSize = 14.sp) }
}

@Composable
private fun CtxItem(label: String, red: Boolean = false, onClick: () -> Unit) {
    Text(label, color = if (red) Danger else Tx2, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 10.dp))
}
