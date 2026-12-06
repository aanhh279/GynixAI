package app.gynix.ui

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import app.gynix.SERVER
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun GynixTheme(content: @Composable () -> Unit) {
    val p = ThemeState.pal
    val onAcc = OnAccent
    val scheme = if (p.dark) darkColorScheme(
        primary = p.acc, onPrimary = onAcc, secondary = p.acc2, tertiary = p.vi,
        background = p.bg, onBackground = p.tx, surface = p.sf, onSurface = p.tx,
        surfaceVariant = p.sf2, onSurfaceVariant = p.tx2, outline = p.br2, outlineVariant = p.br, error = Danger,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.sf, surfaceContainer = p.sf,
        surfaceContainerHigh = p.sf2, surfaceContainerHighest = p.sf3
    ) else lightColorScheme(
        primary = p.acc, onPrimary = onAcc, secondary = p.acc2, tertiary = p.vi,
        background = p.bg, onBackground = p.tx, surface = p.sf, onSurface = p.tx,
        surfaceVariant = p.sf2, onSurfaceVariant = p.tx2, outline = p.br2, outlineVariant = p.br, error = Danger,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.sf, surfaceContainer = p.sf,
        surfaceContainerHigh = p.sf2, surfaceContainerHighest = p.sf3
    )
    // web: font-size 14px, line-height 1.6
    val type = Typography(bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.sp))
    val glow = ThemeState.key != "hacker"
    MaterialTheme(colorScheme = scheme, typography = type) {
        Surface(
            color = p.bg,
            modifier = Modifier.fillMaxSize().drawBehind {
                // body{background: radial-gradient(18% 0%, rgba(255,45,61,.08)), radial-gradient(85% 100%, rgba(179,18,31,.07))}
                if (glow) {
                    drawRect(Brush.radialGradient(listOf(Color(0x14FF2D3D), Color.Transparent), center = Offset(size.width * .18f, 0f), radius = size.width * .75f))
                    drawRect(Brush.radialGradient(listOf(Color(0x12B3121F), Color.Transparent), center = Offset(size.width * .85f, size.height), radius = size.width * .7f))
                }
            },
            content = content
        )
    }
}

/** Thanh trên của web (#top): nền chuyển sắc top → sf, viền dưới br. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Column {
        Row(
            Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(TopBg, Panel))).statusBarsPadding().height(52.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                GlassIconButton(GI.ChevLeft, onBack)
                Spacer(Modifier.width(8.dp))
            }
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            actions()
        }
        HorizontalDivider(color = Br)
    }
}

/** Khung trang con: thanh tiêu đề + nút quay lại + nội dung cuộn dọc. */
@Composable
fun Page(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    // nhớ vị trí cuộn theo tiêu đề trang: quay lại từ trang con thì đứng đúng chỗ cũ
    val scroll = rememberScrollState(ScreenCache.scroll[title] ?: 0)
    DisposableEffect(title) { onDispose { ScreenCache.scroll[title] = scroll.value } }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack, actions)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content
        )
    }
}

/** .top-btn của web (bản "UI upgrade"): ô kính mờ bo 14, cao 38. */
@Composable
fun GlassIconButton(icon: IcoDef, onClick: () -> Unit, size: Dp = 38.dp, tint: Color = Tx2, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(14.dp)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Ico(icon, 17.dp, tint)
    }
}

@Composable
fun GCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    val shape = RoundedCornerShape(16.dp)
    if (onClick != null) Surface(onClick = onClick, color = Glass, shape = shape, border = BorderStroke(1.dp, GlassBr), modifier = m) { Column(Modifier.padding(14.dp), content = content) }
    else Surface(color = Glass, shape = shape, border = BorderStroke(1.dp, GlassBr), modifier = m) { Column(Modifier.padding(14.dp), content = content) }
}

/** Nút chính của web (.lbtn): nền --grad, bo 14, cao 48, bóng đỏ. */
@Composable
fun GButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    val on = enabled && !loading
    Box(
        modifier.heightIn(min = 48.dp).alpha(if (enabled) 1f else .5f).clip(RoundedCornerShape(14.dp)).background(Grad)
            .clickable(enabled = on, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = OnAccent)
        else Text(text, color = OnAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun GOutlined(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier = modifier, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (danger) Danger.copy(alpha = .35f) else GlassBr),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (danger) Danger.copy(alpha = .08f) else Glass, contentColor = if (danger) Danger else Tx2)
    ) { Text(text, fontSize = 13.sp, maxLines = 1) }
}

@Composable
fun Tag(text: String, color: Color = Accent) {
    Box(Modifier.background(color.copy(alpha = .14f), RoundedCornerShape(50)).border(1.dp, color.copy(alpha = .35f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp)) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .3.sp)
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, color = Muted, fontSize = 10.5.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 4.dp))

@Composable
fun KV(k: String, v: String, vColor: Color = TextMain) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = Muted, fontSize = 14.sp)
        Spacer(Modifier.width(12.dp))
        Text(v, color = vColor, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
fun MenuRow(icon: String, title: String, subtitle: String? = null, badge: String? = null, onClick: () -> Unit) {
    GCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 20.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.5.sp)
            }
            if (badge != null) Tag(badge)
            Spacer(Modifier.width(6.dp))
            Ico(GI.ChevRight, 16.dp, Muted)
        }
    }
}

fun decodeDataUri(s: String): ImageBitmap? = runCatching {
    val b = Base64.decode(s.substringAfter("base64,"), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
}.getOrNull()

// ── Ảnh đại diện: hỗ trợ data:image/...;base64 (ảnh tải lên) và URL https:// (server cho phép cả hai) ──
private val avatarCache = LruCache<String, ImageBitmap>(16)

/** Giải mã có thu nhỏ (cạnh dài tối đa ~384px) để ảnh 300KB không chiếm RAM vô ích. */
private fun decodeScaled(bytes: ByteArray, maxSide: Int = 384): ImageBitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

private fun loadAvatarBitmap(src: String): ImageBitmap? = runCatching {
    val s = src.trim()
    when {
        s.startsWith("data:", ignoreCase = true) -> decodeScaled(Base64.decode(s.substringAfter("base64,"), Base64.DEFAULT))
        else -> {
            val url = if (s.startsWith("/")) SERVER.trimEnd('/') + s else s
            if (!url.startsWith("https://")) return@runCatching null
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            if (c.responseCode !in 200..299) return@runCatching null
            val bytes = c.inputStream.use { it.readBytes() }
            if (bytes.size > 3_000_000) null else decodeScaled(bytes)
        }
    }
}.getOrNull()

/** Trả về bitmap ảnh đại diện (null = chưa tải xong / không có → hiện chữ cái đầu). Có cache LRU, tải ở luồng IO. */
@Composable
fun rememberAvatarBitmap(src: String?): ImageBitmap? {
    val bmp by produceState<ImageBitmap?>(src?.let { avatarCache.get(it) }, src) {
        if (src.isNullOrBlank()) { value = null; return@produceState }
        val hit = avatarCache.get(src)
        if (hit != null) { value = hit; return@produceState }
        value = withContext(Dispatchers.IO) { loadAvatarBitmap(src) }?.also { avatarCache.put(src, it) }
    }
    return bmp
}

/** Avatar tròn: chữ cái đầu trên nền --acc → --vi, viền đỏ mờ (.av / .sb-av của web). */
@Composable
fun Avatar(name: String, size: Dp = 40.dp, dataUri: String? = null) {
    val bmp = rememberAvatarBitmap(dataUri)
    Box(
        Modifier.size(size).border(2.dp, Accent.copy(alpha = .35f), CircleShape).padding(2.dp).clip(CircleShape).background(BrandGrad),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.take(1).uppercase().ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.4f).sp)
    }
}

/** Ô nhập kiểu .li của web: nhãn VIẾT HOA nhỏ + ô kính mờ bo 14, viền đỏ khi focus. */
@Composable
fun FieldLabel(text: String) = Text(text.uppercase(), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .7.sp)

@Composable
fun GField(
    label: String, value: String, onChange: (String) -> Unit, placeholder: String = "", secret: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(shape).background(Glass)
                .border(if (focused) 1.5.dp else 1.dp, if (focused) Accent else GlassBr, shape).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) Text(placeholder, color = Muted, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = true, textStyle = TextStyle(color = TextMain, fontSize = 15.sp), cursorBrush = SolidColor(Accent),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            )
        }
    }
}

/** Bộ nhớ đệm RAM cho các màn tải từ máy chủ (quản trị, thông báo...): quay lại màn cũ hiện NGAY dữ liệu đã có, cập nhật ngầm phía sau. Xóa khi đăng xuất. */
object ScreenCache {
    val data = HashMap<String, JSONObject>()
    val scroll = HashMap<String, Int>()
    /** Danh sách người dùng (admin): giữ ô tìm, bộ lọc, danh sách và trang đã tải khi mở chi tiết rồi quay lại. */
    class UsersState {
        var q by mutableStateOf("")
        var filter by mutableStateOf("all")
        var users by mutableStateOf(listOf<JSONObject>())
        var total by mutableIntStateOf(0)
        var page by mutableIntStateOf(0)
        var loadedKey = ""
    }
    var adminUsers = UsersState(); private set
    fun clear() { data.clear(); scroll.clear(); adminUsers = UsersState() }
}

/** Tải dữ liệu từ máy chủ; content nhận (dữ liệu, hàm tải lại). Có dữ liệu cũ (cache) → hiện luôn, không vòng xoay; id = tên thao tác để phân biệt màn. */
@Composable
fun Remote(id: String = "", key: Any? = Unit, call: suspend () -> JSONObject, content: @Composable (JSONObject, () -> Unit) -> Unit) {
    val cid = if (id.isEmpty()) "" else "$id|$key"
    var tick by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<JSONObject?>(if (cid.isEmpty()) null else ScreenCache.data[cid]) }
    var err by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key, tick) {
        val r = call()
        if (r.optBoolean("ok")) { data = r; err = null; if (cid.isNotEmpty()) ScreenCache.data[cid] = r }
        else if (data == null) err = r.optString("message", "Lỗi tải dữ liệu")   // đã có dữ liệu cũ thì giữ nguyên, không báo lỗi
    }
    val d = data
    val e = err
    when {
        d != null -> content(d) { tick++ }
        e != null -> GCard { Text(e, color = Danger); TextButton({ err = null; tick++ }) { Text("Thử lại", color = Accent) } }
        else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent, trackColor = Br2) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "Đồng ý", danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Panel, shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) }, text = { Text(text, color = Tx2) },
        confirmButton = { TextButton({ onConfirm(); onDismiss() }) { Text(confirm, color = if (danger) Danger else Accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onDismiss) { Text("Hủy", color = Muted) } }
    )
}

data class Field(
    val key: String, val label: String, val initial: String = "", val secret: Boolean = false,
    val multiline: Boolean = false, val number: Boolean = false, val decimal: Boolean = false
)

@Composable
fun FormDialog(title: String, fields: List<Field>, submit: String = "Lưu", onDismiss: () -> Unit, onSubmit: (Map<String, String>) -> Unit) {
    val values: SnapshotStateMap<String, String> = remember { mutableStateMapOf<String, String>().also { m -> fields.forEach { m[it.key] = it.initial } } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Panel, shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { f ->
                    OutlinedTextField(
                        values[f.key] ?: "", { values[f.key] = it }, label = { Text(f.label) }, singleLine = !f.multiline,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent, unfocusedBorderColor = GlassBr, focusedContainerColor = Glass, unfocusedContainerColor = Glass,
                            cursorColor = Accent, focusedLabelColor = Accent, unfocusedLabelColor = Muted
                        ),
                        visualTransformation = if (f.secret) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = if (f.decimal) KeyboardType.Decimal else if (f.number) KeyboardType.Number else KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = { TextButton({ onSubmit(values.toMap()); onDismiss() }) { Text(submit, color = Accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onDismiss) { Text("Hủy", color = Muted) } }
    )
}

fun fmtSec(s: Long): String = when {
    s <= 0 -> "sắp tới"
    s >= 3600 -> "${s / 3600} giờ ${(s % 3600) / 60} phút"
    else -> "${maxOf(1, s / 60)} phút"
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)
)

// ── Logo của web (https://…/image/gromgpt.png) — tải 1 lần, vẽ với mix-blend-mode: screen ──
private val logoCache = HashMap<String, ImageBitmap>()

@Composable
fun RemoteLogo(url: String, height: Dp, fallback: String = "GynixA.I", onClick: (() -> Unit)? = null) {
    val bmp by produceState<ImageBitmap?>(logoCache[url], url) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.inputStream.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
        }?.also { logoCache[url] = it }
    }
    val mod = if (onClick != null) Modifier.clickableNoRipple(onClick) else Modifier
    val b = bmp
    if (b != null && ThemeState.pal.dark) {
        val ratio = b.width.toFloat() / b.height.toFloat()
        Canvas(mod.height(height).width(height * ratio)) {
            drawImage(b, dstSize = IntSize(size.width.toInt(), size.height.toInt()), blendMode = BlendMode.Screen)
        }
    } else {
        Text(fallback, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = TextMain, modifier = mod)
    }
}
