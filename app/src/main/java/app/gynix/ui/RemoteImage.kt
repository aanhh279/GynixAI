package app.gynix.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.gynix.SERVER
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ảnh trên máy chủ (ảnh AI tạo ra, ảnh người dùng đã gửi, ảnh trong lịch sử web) → app.
 * Chỉ tải qua HTTPS và chỉ từ máy chủ GynixA.I / Pollinations (nội dung AI viết ra không thể bắt app tải link lạ).
 * Cache RAM theo dung lượng (24 MB) → cuộn lại / mở lại đoạn chat không tải lại.
 */
object ImageStore {
    private val cache = object : LruCache<String, ByteArray>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }
    private val serverHost: String = runCatching { URL(SERVER).host.lowercase() }.getOrDefault("")
    private const val MAX_BYTES = 12 * 1024 * 1024

    /** "/image/x.jpg" → https://máy-chủ/image/x.jpg; link https hợp lệ giữ nguyên; còn lại null (không tải). */
    fun resolve(u: String): String? {
        val s = u.trim()
        val abs = when {
            s.startsWith("/") && !s.startsWith("//") -> SERVER.trimEnd('/') + s
            s.startsWith("https://") -> s
            else -> return null
        }
        val host = runCatching { URL(abs).host.lowercase() }.getOrNull() ?: return null
        val ok = host == serverHost || host.endsWith(".$serverHost") || host == "image.pollinations.ai" || host == "gen.pollinations.ai"
        return if (ok) abs else null
    }

    suspend fun load(url: String): ByteArray? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 40_000; c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "GynixApp/1.0 (Android)")
                if (c.responseCode != 200 || c.contentLength > MAX_BYTES) null
                else {
                    val b = c.inputStream.use { it.readBytes() }
                    if (b.size < 100 || b.size > MAX_BYTES) null else b.also { cache.put(url, it) }
                }
            }.getOrNull()
        }
    }

    fun decode(b: ByteArray, maxSide: Int = 2048): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / s > maxSide) s *= 2
        BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()

    fun mime(b: ByteArray): String = when {
        b.size > 4 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
        b.size > 4 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() -> "image/webp"
        else -> "image/jpeg"
    }

    fun ext(mime: String) = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
}

private sealed interface ImgState {
    object Loading : ImgState
    object Fail : ImgState
    class Ok(val img: ImageBitmap) : ImgState
}

@Composable
private fun rememberRemoteBitmap(url: String, attempt: Int): ImgState =
    produceState<ImgState>(ImgState.Loading, url, attempt) {
        value = ImgState.Loading
        val b = ImageStore.load(url)
        val bmp = if (b != null) withContext(Dispatchers.Default) { ImageStore.decode(b, 1600) } else null
        value = if (bmp != null) ImgState.Ok(bmp.asImageBitmap()) else ImgState.Fail
    }.value

/** Ảnh rộng bằng khung chứa, cao tối đa 420dp; có vòng xoay khi tải và nút "Thử lại" khi lỗi. */
@Composable
fun RemoteImage(url: String, modifier: Modifier = Modifier) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    val st = rememberRemoteBitmap(url, attempt)
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        when (st) {
            is ImgState.Ok -> Image(st.img, null, Modifier.fillMaxWidth().heightIn(max = 420.dp), contentScale = ContentScale.Fit)
            ImgState.Loading -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent, trackColor = Br2, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            ImgState.Fail -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("⚠️ Ảnh đã hết hạn hoặc không tải được", color = Muted, fontSize = 12.sp)
                Text("↻  Thử lại", color = Accent, fontSize = 12.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable { attempt++ }.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

/** Ảnh vuông thu nhỏ (ảnh người dùng đã gửi, đọc lại từ máy chủ). */
@Composable
fun RemoteThumb(url: String, size: Dp, onClick: () -> Unit) {
    val st = rememberRemoteBitmap(url, 0)
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        when (st) {
            is ImgState.Ok -> Image(st.img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            ImgState.Loading -> CircularProgressIndicator(color = Accent, trackColor = Br2, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            ImgState.Fail -> Text("🖼️", fontSize = 22.sp)
        }
    }
}

/** Xem ảnh toàn màn hình + Tải về (chọn nơi lưu, không cần cấp quyền) + Mở bằng trình duyệt. */
@Composable
fun ImageLightbox(url: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var bytes by remember(url) { mutableStateOf<ByteArray?>(null) }
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        val b = ImageStore.load(url)
        if (b == null) { failed = true; return@LaunchedEffect }
        bytes = b
        bmp = withContext(Dispatchers.Default) { ImageStore.decode(b, 2600) }?.asImageBitmap()
        if (bmp == null) failed = true
    }
    val mime = bytes?.let { ImageStore.mime(it) } ?: "image/jpeg"
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val b = bytes
        if (uri != null && b != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(b) } }.isSuccess
            Toast.makeText(ctx, if (ok) "Đã lưu ảnh" else "Không lưu được ảnh", Toast.LENGTH_SHORT).show()
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xF2000000)).clickable(onClick = onDismiss)) {
            val b = bmp
            when {
                b != null -> Image(b, null, Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 72.dp), contentScale = ContentScale.Fit)
                failed -> Text("⚠️ Không tải được ảnh", color = Color.White, modifier = Modifier.align(Alignment.Center))
                else -> CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            }
            Row(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bytes != null) GlassIconButton(GI.Download, { saver.launch("gynix_${System.currentTimeMillis() % 1000000}.${ImageStore.ext(mime)}") }, tint = Color.White)
                GlassIconButton(GI.Globe, { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, tint = Color.White)
                GlassIconButton(GI.Close, onDismiss, tint = Color.White)
            }
        }
    }
}

@Composable
private fun ImgAction(icon: IcoDef, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(7.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(7.dp)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { Ico(icon, 12.dp, Tx2); Spacer(Modifier.width(5.dp)); Text(label, color = Tx2, fontSize = 11.5.sp) }
}

/** Khối ảnh AI tạo ra (giống buildImageBlock của web): chú thích 🎨 + ảnh + nút Tải về / Tạo lại. */
@Composable
fun GenImageBlock(url: String, desc: String, onRegen: (() -> Unit)?) {
    val real = remember(url) { ImageStore.resolve(url) }
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🎨 " + desc.take(80) + if (desc.length > 80) "..." else "", color = Tx2, fontSize = 13.sp)
        if (real == null) Text("⚠️ Ảnh không còn khả dụng", color = Muted, fontSize = 12.sp)
        else {
            RemoteImage(real, Modifier.fillMaxWidth().clickable { open = true })
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ImgAction(GI.Download, "Tải về") { open = true }
                if (onRegen != null) ImgAction(GI.Refresh, "Tạo lại", onRegen)
            }
        }
    }
    if (open && real != null) ImageLightbox(real) { open = false }
}

/** Ảnh nằm trong câu trả lời markdown: ![mô tả](đường-dẫn). Link ngoài máy chủ → chỉ hiện chữ, không tải. */
@Composable
fun MdImage(alt: String, url: String) {
    val real = remember(url) { ImageStore.resolve(url) }
    var open by remember { mutableStateOf(false) }
    if (real == null) { Text("🖼️ ${alt.ifBlank { "Ảnh" }}", color = Tx2, fontSize = 13.sp); return }
    RemoteImage(real, Modifier.fillMaxWidth().clickable { open = true })
    if (open) ImageLightbox(real) { open = false }
}
