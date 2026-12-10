package app.gynix.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import app.gynix.SERVER
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Bản cập nhật mới nhất do máy chủ báo (app/update.php?platform=android). */
data class UpdateInfo(
    val id: Int, val name: String, val code: Long, val notes: String, val size: Long,
    val sha256: String, val url: String, val storeUrl: String
)

enum class InstallResult { STARTED, NEED_PERMISSION, FAILED }

/**
 * Cập nhật ứng dụng: hỏi máy chủ phiên bản mới nhất CỦA ANDROID (APK không bao giờ áp cho iOS và ngược lại),
 * tải APK (kiểm tra SHA-256) rồi mở trình cài đặt của hệ thống. Android không cho app tự cài âm thầm → người dùng bấm "Cài đặt" một lần.
 * Chỉ tin địa chỉ tải thuộc chính máy chủ GynixA.I (HTTPS).
 */
object Updater {
    private const val CHECK = "$SERVER/app/update.php"

    /** Trả về bản mới hơn bản đang cài, hoặc null (không có / lỗi mạng — lỗi mạng KHÔNG được coi là "hết bản mới"). */
    suspend fun check(currentCode: Long): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("$CHECK?platform=android&code=$currentCode").openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 12000; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "GynixApp/$currentCode (Android)")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val j = JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            val l = j.optJSONObject("latest")
            if (!j.optBoolean("ok") || !j.optBoolean("update") || l == null) null
            else {
                val url = l.optString("url")
                if (url.isNotEmpty() && !url.startsWith("$SERVER/")) null   // chỉ tải từ chính máy chủ của app
                else UpdateInfo(l.optInt("id"), l.optString("version_name"), l.optLong("version_code"), l.optString("notes"),
                    l.optLong("size"), l.optString("sha256"), url, l.optString("store_url"))
            }
        }
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates").also { it.mkdirs() }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins -> val buf = ByteArray(64 * 1024); while (true) { val n = ins.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Tải APK (có tải tiếp nếu đã tải dở), kiểm tra SHA-256. Trả về tệp hoặc null nếu lỗi. [onProgress] 0..1 */
    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val d = dir(ctx)
            d.listFiles()?.forEach { if (!it.name.endsWith("-${info.code}.apk") && !it.name.endsWith("-${info.code}.part")) it.delete() }   // dọn bản cũ
            val done = File(d, "gynix-${info.code}.apk")
            if (done.exists() && info.sha256.isNotEmpty() && sha256(done) == info.sha256) { onProgress(1f); return@runCatching done }
            done.delete()
            val part = File(d, "gynix-${info.code}.part")
            var have = if (part.exists()) part.length() else 0L
            if (info.size > 0 && have > info.size) { part.delete(); have = 0 }
            val c = URL(info.url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 30000; c.instanceFollowRedirects = false
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            val code = c.responseCode
            if (code != 200 && code != 206) error("HTTP $code")
            val append = code == 206
            if (!append) have = 0
            val total = if (info.size > 0) info.size else have + c.contentLengthLong
            java.io.FileOutputStream(part, append).use { out ->
                c.inputStream.use { ins ->
                    val buf = ByteArray(64 * 1024); var got = have
                    while (true) { val n = ins.read(buf); if (n <= 0) break; out.write(buf, 0, n); got += n; if (total > 0) onProgress((got.toFloat() / total).coerceIn(0f, 1f)) }
                }
            }
            if (info.sha256.isNotEmpty() && sha256(part) != info.sha256) { part.delete(); error("sha256 không khớp") }
            if (!part.renameTo(done)) error("không lưu được tệp")
            onProgress(1f)
            done
        }.getOrNull()
    }

    /** Mở trình cài đặt hệ thống cho APK. Thiếu quyền "cài ứng dụng không rõ nguồn gốc" → mở cài đặt để người dùng bật. */
    fun install(ctx: Context, apk: File): InstallResult = runCatching {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return@runCatching InstallResult.NEED_PERMISSION
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        InstallResult.STARTED
    }.getOrDefault(InstallResult.FAILED)
}
