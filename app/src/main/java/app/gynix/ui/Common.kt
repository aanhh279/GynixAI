package app.gynix.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

val Bg = Color(0xFF0B0D12)
val Panel = Color(0xFF151822)
val PanelHi = Color(0xFF1D212D)
val Accent = Color(0xFF7C8CFF)
val Accent2 = Color(0xFFB06CFF)
val Muted = Color(0xFF8A91A5)
val Danger = Color(0xFFFF6B6B)
val Good = Color(0xFF4ADE80)
val Warn = Color(0xFFFBBF24)
val TextMain = Color(0xFFE9ECF4)
val Grad = Brush.linearGradient(listOf(Accent, Accent2))

@Composable
fun GynixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Color.White, secondary = Accent2, background = Bg, surface = Panel,
            onBackground = TextMain, onSurface = TextMain, surfaceVariant = PanelHi, error = Danger
        )
    ) { Surface(color = Bg, modifier = Modifier.fillMaxSize(), content = content) }
}

/** Khung trang con: thanh tiêu đề + nút quay lại + nội dung cuộn dọc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = { TextButton(onBack) { Text("←", fontSize = 22.sp, color = TextMain) } },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, titleContentColor = TextMain)
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content
        )
    }
}

@Composable
fun GCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    if (onClick != null) Surface(onClick = onClick, color = Panel, shape = RoundedCornerShape(16.dp), modifier = m) { Column(Modifier.padding(14.dp), content = content) }
    else Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = m) { Column(Modifier.padding(14.dp), content = content) }
}

@Composable
fun GButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick, enabled = enabled && !loading, modifier = modifier.height(50.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
        else Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun GOutlined(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier = modifier, shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) Danger else Accent)
    ) { Text(text, fontSize = 13.sp, maxLines = 1) }
}

@Composable
fun Tag(text: String, color: Color = Accent) {
    Box(Modifier.background(color.copy(alpha = .16f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 4.dp))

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
            Text(icon, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                if (subtitle != null) Text(subtitle, color = Muted, fontSize = 13.sp)
            }
            if (badge != null) Tag(badge)
            Text("›", color = Muted, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

fun decodeDataUri(s: String): ImageBitmap? = runCatching {
    val b = Base64.decode(s.substringAfter("base64,"), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
}.getOrNull()

@Composable
fun Avatar(name: String, size: Dp = 40.dp, dataUri: String? = null) {
    val bmp = remember(dataUri) { dataUri?.let { decodeDataUri(it) } }
    Box(Modifier.size(size).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.take(1).uppercase().ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
    }
}

/** Tải dữ liệu từ máy chủ, hiện vòng xoay / lỗi + nút thử lại; content nhận (dữ liệu, hàm tải lại). */
@Composable
fun Remote(key: Any? = Unit, call: suspend () -> JSONObject, content: @Composable (JSONObject, () -> Unit) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<JSONObject?>(null) }
    var err by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key, tick) {
        val r = call()
        if (r.optBoolean("ok")) { data = r; err = null } else err = r.optString("message", "Lỗi tải dữ liệu")
    }
    val d = data
    val e = err
    when {
        d != null -> content(d) { tick++ }
        e != null -> GCard { Text(e, color = Danger); TextButton({ err = null; tick++ }) { Text("Thử lại") } }
        else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "Đồng ý", danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton({ onConfirm(); onDismiss() }) { Text(confirm, color = if (danger) Danger else Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Hủy") } }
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
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { f ->
                    OutlinedTextField(
                        values[f.key] ?: "", { values[f.key] = it }, label = { Text(f.label) }, singleLine = !f.multiline,
                        visualTransformation = if (f.secret) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = if (f.decimal) KeyboardType.Decimal else if (f.number) KeyboardType.Number else KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = { TextButton({ onSubmit(values.toMap()); onDismiss() }) { Text(submit) } },
        dismissButton = { TextButton(onDismiss) { Text("Hủy") } }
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
