package app.gynix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

/** Đọc ảnh từ Uri → thu nhỏ (cạnh dài ≤ 1280px), xoay đúng chiều EXIF, nền trắng cho PNG trong suốt, nén JPEG → data URI. */
object ImageUtil {
    private const val MAX_SIDE = 1280
    /** Giới hạn độ dài chuỗi base64 mỗi ảnh (khớp với lõi Rust: ≤ 1.000.000). */
    private const val MAX_B64 = 700_000

    fun encode(ctx: Context, uri: Uri): String? = try {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
            var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            if (bmp == null) null else {
                val orient = runCatching { cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }
                    .getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
                val m = Matrix()
                when (orient) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                }
                val scale = MAX_SIDE.toFloat() / max(bmp.width, bmp.height)
                if (scale < 1f) m.postScale(scale, scale)
                if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                // nền trắng (PNG/WEBP trong suốt không bị đen khi sang JPEG)
                val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
                var result: String? = null
                for (q in intArrayOf(82, 70, 58, 45, 35)) {
                    val bos = ByteArrayOutputStream()
                    flat.compress(Bitmap.CompressFormat.JPEG, q, bos)
                    val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                    if (b64.length <= MAX_B64) { result = "data:image/jpeg;base64,$b64"; break }
                }
                result
            }
        }
    } catch (_: Throwable) { null }

    /** data URI → Bitmap để hiện xem trước (null nếu hỏng). */
    fun decode(dataUri: String): Bitmap? = runCatching {
        val b = Base64.decode(dataUri.substringAfter("base64,"), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = 2 })
    }.getOrNull()
}
