package app.gynix

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf

import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.gynix.core.RustCore
import app.gynix.core.StreamListener
import app.gynix.data.Prefs
import app.gynix.data.SecureStore
import app.gynix.data.InstallResult
import app.gynix.data.UpdateInfo
import app.gynix.data.Updater
import app.gynix.data.WebSearch
import app.gynix.ui.ScreenCache
import app.gynix.ui.ThemeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/** Tệp văn bản đính kèm (giống web: .txt .py .js … đọc nội dung, tối đa 8000 ký tự được gửi). */
/** `img` != null → ảnh (data URI JPEG base64 đã nén); ext = "img". Ảnh chỉ giữ trong RAM, không lưu cục bộ. */
data class Attach(val name: String, val ext: String, val data: String, val img: String? = null)

data class Msg(
    val role: String, val text: String, val isError: Boolean = false, val coins: Double = -1.0,
    val files: List<Pair<String, String>> = emptyList(), val time: Long = 0L,
    /** Nội dung thực sự gửi cho AI (đã nối kết quả web + file). Chỉ giữ trong RAM để "Tạo lại". */
    val apiText: String? = null,
    /** Ảnh đính kèm (data URI). Chỉ trong RAM — mở lại app/đoạn chat chỉ còn chip tên ảnh. */
    val images: List<String> = emptyList(),
    /** Ảnh người dùng đã gửi, lưu trên máy chủ (đường dẫn /image/chat/...): mở lại app / đoạn chat / đổi máy vẫn thấy. */
    val imageUrls: List<String> = emptyList(),
    /** Ảnh AI tạo ra (URL trên máy chủ) + mô tả — cùng định dạng với web (metadata.isImage/imageUrl/imageDesc). */
    val genUrl: String? = null, val genDesc: String = ""
)
data class ModelItem(val id: String, val name: String, val available: Boolean, val isDefault: Boolean = false)
data class Conv(val id: String, val title: String, val starred: Boolean, val count: Int, val ts: Long = 0L)

/** Server trả ISO-8601 ("2026-11-28T10:00:00+07:00") hoặc "2026-11-28 10:00:00" → mili giây (0 nếu không đọc được). */
private fun parseTs(s: String): Long {
    if (s.isBlank()) return 0L
    runCatching { return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }
    runCatching { return java.time.LocalDateTime.parse(s.trim().replace(' ', 'T')).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
    return 0L
}

/** Máy chủ lưu tiêu đề đã escape HTML (htmlspecialchars) → trả về chữ thường. */
private fun String.unesc() = replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)
    val prefs = Prefs(app)
    private val main = Handler(Looper.getMainLooper())
    val api = Api(store) { code, msg -> forceLogout(code, msg) }

    var loggedIn by mutableStateOf(store.token.isNotEmpty() && store.username.isNotEmpty()); private set
    var info by mutableStateOf(runCatching { JSONObject(store.profile) }.getOrNull()); private set
    private var infoAt = System.currentTimeMillis()
    var messages by mutableStateOf(if (loggedIn) loadLocal() else listOf<Msg>()); private set
    var models by mutableStateOf(if (loggedIn) loadModelsCache() else listOf<ModelItem>()); private set
    var model by mutableStateOf(store.model); private set
    var convs by mutableStateOf(if (loggedIn) loadConvsCache() else listOf<Conv>()); private set
    var convsLoading by mutableStateOf(false); private set
    var currentId by mutableStateOf(if (loggedIn) store.currentId else ""); private set
    var sending by mutableStateOf(false); private set
    var streamText by mutableStateOf(""); private set
    var loaderLabel by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Lý do bị khóa (khác null = vừa bị đá ra vì tài khoản bị ban/vô hiệu hóa). */
    var banned by mutableStateOf<String?>(null); private set
    private var beat: Job? = null
    var toast by mutableStateOf<String?>(null); private set

    // ── ô nhập + đính kèm + chỉnh sửa ──
    var draft by mutableStateOf("")
    var attachments by mutableStateOf(listOf<Attach>()); private set
    var editingIndex by mutableStateOf<Int?>(null); private set
    private var editBackup: List<Msg>? = null
    var webSearch by mutableStateOf(prefs.webSearch); private set
    var autoWeb by mutableStateOf(prefs.autoWeb); private set

    // ── hồ sơ phụ ──
    var avatar by mutableStateOf<String?>(if (loggedIn) store.avatarCache.ifEmpty { null } else null); private set
    var unread by mutableIntStateOf(if (loggedIn) store.unreadCache else 0); private set

    // ── cài đặt cục bộ ──
    var autoScroll by mutableStateOf(prefs.autoScroll); private set
    var ctxCount by mutableStateOf(prefs.ctxCount); private set
    var showTime by mutableStateOf(prefs.showTime); private set
    var settingsTab by mutableStateOf("chung"); private set

    // ── Code AI / GitHub workspace ──
    var codeAiConfigured by mutableStateOf(false); private set
    var codeAiConnections by mutableStateOf(listOf<JSONObject>()); private set
    var codeAiRepositories by mutableStateOf(listOf<JSONObject>()); private set
    var codeAiTree by mutableStateOf(listOf<JSONObject>()); private set
    var codeAiRuns by mutableStateOf(listOf<JSONObject>()); private set
    var codeAiBusy by mutableStateOf(false); private set
    var codeAiMessage by mutableStateOf(""); private set
    val codeAiConnection: JSONObject? get() = codeAiConnections.firstOrNull()

    // ── điều hướng (ngăn xếp tuyến) ──
    val stack = mutableStateListOf("chat")
    val route: String get() = stack.last()
    fun go(r: String) { if (stack.last() != r) stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun openSettings(tab: String = "chung") { settingsTab = tab; go("settings") }

    // ── dữ liệu truyền giữa các màn admin ──
    var adminTarget by mutableStateOf(""); private set
    var adminChatRows by mutableStateOf(listOf<JSONObject>()); private set
    fun openAdminUser(name: String) { adminTarget = name; go("admin/user") }
    fun openAdminChat(name: String, rows: List<JSONObject>) { adminTarget = name; adminChatRows = rows; go("admin/chatview") }

    val username: String get() = store.username
    val isAdmin: Boolean get() = info?.optBoolean("is_admin") == true
    val isPro: Boolean get() = info?.optBoolean("is_pro") == true

    /** Hết coin (giống _twDepleted của web: Pro thì không chặn). */
    val depleted: Boolean
        get() {
            if (isPro) return false
            val c = info?.optJSONObject("coins") ?: return false
            if (c.optBoolean("unlimited")) return false
            val lim = c.optDouble("tokens_limit", 0.0)
            return lim > 0 && c.optDouble("tokens_used", 0.0) >= lim
        }
    val coinsLimit: Long get() = info?.optJSONObject("coins")?.optDouble("tokens_limit", 0.0)?.toLong() ?: 0L

    /** Giây còn lại đến lúc coin được làm mới (đã trừ thời gian trôi qua từ lần tải gần nhất). */
    fun coinsResetLeft(): Long {
        val c = info?.optJSONObject("coins") ?: return 0L
        if (c.isNull("coins_reset_in_sec")) return 0L
        return (c.optLong("coins_reset_in_sec") - (System.currentTimeMillis() - infoAt) / 1000).coerceAtLeast(0L)
    }

    init {
        ThemeState.key = prefs.theme
        if (loggedIn) {
            // đã có cache → UI hiện ngay; 4 lệnh đồng bộ chạy song song, ngầm, không chặn giao diện
            // có đoạn chat đang mở nhưng bản lưu cục bộ trống/hỏng → tải lại đúng đoạn đó từ máy chủ (không rơi về màn chào)
            if (messages.isEmpty() && currentId.isNotEmpty()) viewModelScope.launch { loadConv(currentId) }
            viewModelScope.launch { refreshMe() }
            viewModelScope.launch { refreshModels() }
            viewModelScope.launch { loadConvs() }
            viewModelScope.launch { refreshExtras() }
            startHeartbeat()
        }
    }

    /** Kiểm tra phiên mỗi 20 giây: tài khoản bị ban khi đang mở app sẽ bị đá ra ngay, không cần chờ thao tác tiếp theo. */
    private fun startHeartbeat() {
        beat?.cancel()
        beat = viewModelScope.launch { while (loggedIn) { delay(20_000); if (!loggedIn) break; refreshMe() } }
    }
    /** Gọi khi app quay lại màn hình (onResume). */
    fun checkSession() { if (loggedIn && System.currentTimeMillis() - infoAt > 15_000) viewModelScope.launch { refreshMe() } }
    fun dismissBan() { banned = null }

    fun say(msg: String) { if (msg.isNotBlank()) toast = msg }

    fun refreshCodeAiStatus() {
        if (!loggedIn || codeAiBusy) return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_status")
            if (r.optBoolean("ok")) {
                codeAiConfigured = r.optBoolean("configured")
                codeAiConnections = r.optJSONArray("connections").objs()
                codeAiMessage = ""
                if (codeAiConnection != null) refreshCodeAiRepositories()
            } else {
                codeAiMessage = r.optString("message", "Không tải được trạng thái GitHub.")
            }
            codeAiBusy = false
        }
    }

    fun connectCodeAiGitHub() {
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_install_start")
            codeAiBusy = false
            if (!r.optBoolean("ok")) {
                codeAiMessage = r.optString("message", "Không thể bắt đầu kết nối GitHub.")
                say(codeAiMessage)
                return@launch
            }
            val url = r.optString("install_url")
            if (!url.startsWith("https://github.com/apps/")) {
                codeAiMessage = "Máy chủ trả về địa chỉ GitHub không hợp lệ."
                say(codeAiMessage)
                return@launch
            }
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                getApplication<Application>().startActivity(intent)
            }.onFailure {
                codeAiMessage = "Không mở được trình duyệt để kết nối GitHub."
                say(codeAiMessage)
            }
        }
    }

    fun refreshCodeAiRepositories() {
        val conn = codeAiConnection ?: return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_repositories", jo("connection_id" to conn.optLong("id")))
            if (r.optBoolean("ok")) codeAiRepositories = r.optJSONArray("repositories").objs()
            else codeAiMessage = r.optString("message", "Không tải được repository.")
            codeAiBusy = false
        }
    }

    fun selectCodeAiRepository(fullName: String) {
        val conn = codeAiConnection ?: return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_select_repo", jo(
                "connection_id" to conn.optLong("id"),
                "repo_full_name" to fullName
            ))
            codeAiBusy = false
            if (r.optBoolean("ok")) {
                codeAiMessage = "Đã chọn repository " + fullName
                refreshCodeAiStatus()
            } else {
                codeAiMessage = r.optString("message", "Không chọn được repository.")
                say(codeAiMessage)
            }
        }
    }

    fun refreshCodeAiTree() {
        val conn = codeAiConnection ?: return
        if (conn.optString("selected_repo_full_name").isBlank()) return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_tree", jo("connection_id" to conn.optLong("id")))
            if (r.optBoolean("ok")) codeAiTree = r.optJSONArray("tree").objs()
            else codeAiMessage = r.optString("message", "Không tải được cây thư mục.")
            codeAiBusy = false
        }
    }

    fun refreshCodeAiRuns() {
        val conn = codeAiConnection ?: return
        if (conn.optString("selected_repo_full_name").isBlank()) return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_runs", jo("connection_id" to conn.optLong("id")))
            if (r.optBoolean("ok")) codeAiRuns = r.optJSONArray("runs").objs()
            else codeAiMessage = r.optString("message", "Không tải được lịch sử build.")
            codeAiBusy = false
        }
    }

    fun disconnectCodeAiGitHub() {
        val conn = codeAiConnection ?: return
        viewModelScope.launch {
            codeAiBusy = true
            val r = api.user("codeai_disconnect", jo("connection_id" to conn.optLong("id")))
            codeAiBusy = false
            if (r.optBoolean("ok")) {
                codeAiConnections = emptyList()
                codeAiRepositories = emptyList()
                codeAiTree = emptyList()
                codeAiMessage = r.optString("message", "Đã ngắt kết nối.")
            } else {
                codeAiMessage = r.optString("message", "Không ngắt kết nối được.")
                say(codeAiMessage)
            }
        }
    }
    fun clearToast() { toast = null }

    /** Gọi 1 thao tác, báo kết quả bằng toast, rồi chạy onOk khi thành công. */
    fun run(call: suspend () -> JSONObject, onOk: (JSONObject) -> Unit = {}) {
        viewModelScope.launch {
            val r = call()
            if (r.optBoolean("ok")) { say(r.optString("message")); onOk(r) } else say(r.optString("message", "Có lỗi xảy ra"))
        }
    }

    // ── cài đặt ──
    fun setTheme(k: String) { ThemeState.key = k; prefs.theme = k }
    @JvmName("jssetAutoScroll") fun setAutoScroll(v: Boolean) { autoScroll = v; prefs.autoScroll = v }
    fun setCtx(n: Int) { ctxCount = n; prefs.ctxCount = n }
    @JvmName("jssetShowTime") fun setShowTime(v: Boolean) { showTime = v; prefs.showTime = v }
    fun toggleAutoWeb() { autoWeb = !autoWeb; prefs.autoWeb = autoWeb; say(if (autoWeb) "AI tự quyết tìm web: bật" else "AI tự quyết tìm web: tắt") }
    fun toggleWeb() { webSearch = !webSearch; prefs.webSearch = webSearch; say(if (webSearch) "🌐 Web Search bật" else "Web Search tắt") }

    // ── lưu cục bộ (mã hóa) để mở lại app vẫn còn cuộc trò chuyện đang dở ──
    private fun saveLocal() {
        runCatching {
            store.currentId = currentId
            store.history = JSONArray().also { a ->
                messages.takeLast(100).forEach {
                    a.put(JSONObject().put("r", it.role).put("t", it.text).put("e", it.isError).put("c", if (it.coins.isNaN()) -1.0 else it.coins).put("ts", it.time)
                        .put("gu", it.genUrl ?: "").put("gd", it.genDesc)
                        .put("iu", JSONArray().also { ia -> it.imageUrls.forEach { u -> ia.put(u) } })
                        .put("f", JSONArray().also { fa -> it.files.forEach { f -> fa.put(JSONObject().put("n", f.first).put("x", f.second)) } }))
                }
            }.toString()
        }
    }

    /** Lưu ngay trạng thái đoạn chat hiện tại (gọi khi app rời màn hình) để mở lại đúng đoạn chat đang xem. */
    fun persistNow() { if (loggedIn) saveLocal() }

    // ───────────────────────── Cập nhật ứng dụng ─────────────────────────
    /** Có bản mới hơn → app bị KHÓA bằng màn hình cập nhật; sau [UPDATE_GRACE_MS] không bấm thì tự tải + mở trình cài đặt. */
    var update by mutableStateOf<UpdateInfo?>(null); private set
    var updateDeadline by mutableLongStateOf(0L); private set          // epoch ms: hết hạn → tự cập nhật
    var updateState by mutableStateOf("idle"); private set             // idle | downloading | ready | needperm | error
    var updateProgress by mutableFloatStateOf(0f); private set
    var updateMsg by mutableStateOf(""); private set
    private var updateAutoFor = 0L                                      // mã phiên bản đã tự kích hoạt (mỗi bản chỉ tự chạy 1 lần/phiên)
    @Volatile var appVisible = false

    private fun currentCode(): Long = runCatching {
        val a = getApplication<Application>()
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(a.packageManager.getPackageInfo(a.packageName, 0))
    }.getOrDefault(0L)

    init { viewModelScope.launch { while (true) { if (appVisible) checkUpdate(); delay(30_000) } } }

    /** Hỏi máy chủ có bản mới không (app/update.php). Lỗi mạng → giữ nguyên trạng thái hiện tại. */
    suspend fun checkUpdate() {
        val res = Updater.check(currentCode())
        if (res.isFailure) return                       // lỗi mạng → giữ nguyên trạng thái hiện tại (không tự mở khóa)
        val r = res.getOrNull()
        if (r == null) {                                // máy chủ nói không còn bản mới (admin xóa / chưa có) → mở khóa
            if (updateState != "downloading") { update = null; updateState = "idle" }
            return
        }
        if (update?.code != r.code) {
            val now = System.currentTimeMillis()
            if (prefs.updSeenCode != r.code) { prefs.updSeenCode = r.code; prefs.updSeenAt = now }
            updateDeadline = prefs.updSeenAt + UPDATE_GRACE_MS
            updateState = "idle"; updateProgress = 0f; updateMsg = ""
        }
        update = r
    }

    fun checkUpdateNow() { viewModelScope.launch { checkUpdate() } }

    /** Tải APK (hoặc mở link cửa hàng) rồi mở trình cài đặt. Gọi khi bấm "Cập nhật ngay" hoặc hết giờ đếm ngược. */
    fun startUpdate() {
        val info = update ?: return
        if (updateState == "downloading") return
        val app = getApplication<Application>()
        if (info.url.isEmpty()) {
            if (info.storeUrl.isNotEmpty()) runCatching { app.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(info.storeUrl)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        viewModelScope.launch {
            updateMsg = ""; updateState = "downloading"; updateProgress = 0f
            val f = Updater.download(app, info) { updateProgress = it }
            if (f == null) { updateState = "error"; updateMsg = "Tải bản cập nhật không thành công. Kiểm tra mạng rồi bấm thử lại."; return@launch }
            installDownloaded(f)
        }
    }

    private fun installDownloaded(f: java.io.File) {
        when (Updater.install(getApplication(), f)) {
            InstallResult.STARTED -> { updateState = "ready"; updateMsg = "Đã mở trình cài đặt — bấm \"Cài đặt\" để hoàn tất. Nếu bạn lỡ hủy, bấm nút bên dưới để mở lại." }
            InstallResult.NEED_PERMISSION -> { updateState = "needperm"; updateMsg = "Hãy bật \"Cho phép từ nguồn này\" cho GynixA.I rồi quay lại — app sẽ tự tiếp tục cài." }
            InstallResult.FAILED -> { updateState = "error"; updateMsg = "Không mở được trình cài đặt. Bấm thử lại." }
        }
    }

    /** Hết giờ đếm ngược: tự cập nhật (mỗi phiên bản chỉ tự kích hoạt 1 lần; sau đó người dùng bấm nút). */
    fun autoUpdateIfDue() {
        val u = update ?: return
        if (updateAutoFor == u.code || updateState != "idle") return
        if (System.currentTimeMillis() >= updateDeadline) { updateAutoFor = u.code; startUpdate() }
    }

    /** Người dùng vừa bật quyền cài ứng dụng ngoài kho rồi quay lại → tự tiếp tục. */
    fun resumeUpdateIfNeeded() {
        if (updateState == "needperm" && getApplication<Application>().packageManager.canRequestPackageInstalls()) startUpdate()
    }

    // ───────────────────────── Admin: tải phiên bản lên ─────────────────────────
    var uploading by mutableStateOf(false); private set
    var uploadProgress by mutableFloatStateOf(0f); private set
    var uploadStatus by mutableStateOf(""); private set

    /** Tải APK/IPA lên máy chủ theo từng mảnh 384 KB (API app giới hạn kích thước mỗi yêu cầu); mỗi mảnh thử lại tối đa 3 lần. */
    fun uploadVersion(uri: android.net.Uri, platform: String, versionName: String, versionCode: Int, notes: String, done: (Boolean, String) -> Unit) {
        if (uploading) return
        uploading = true; uploadProgress = 0f; uploadStatus = "Đang chuẩn bị…"
        viewModelScope.launch {
            val app = getApplication<Application>()
            fun fail(msg: String) { uploading = false; done(false, msg) }
            var fileName = "app.apk"; var size = -1L
            runCatching {
                app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (c.moveToFirst()) { if (ni >= 0) fileName = c.getString(ni) ?: fileName; if (si >= 0) size = c.getLong(si) }
                }
            }
            if (size <= 0) return@launch fail("Không đọc được kích thước tệp.")
            val chunk = 384 * 1024
            val chunks = ((size + chunk - 1) / chunk).toInt()
            val begin = api.admin("app_upload_begin", jo("platform" to platform, "file_name" to fileName, "size" to size, "chunks" to chunks))
            if (!begin.optBoolean("ok")) return@launch fail(begin.optString("message", "Không bắt đầu được phiên tải lên."))
            val id = begin.optString("id")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)!!.use { ins ->
                        val buf = ByteArray(chunk); var idx = 0
                        while (idx < chunks) {
                            var n = 0
                            while (n < chunk) { val r = ins.read(buf, n, chunk - n); if (r <= 0) break; n += r }
                            if (n <= 0) return@use false
                            val b64 = android.util.Base64.encodeToString(buf, 0, n, android.util.Base64.NO_WRAP)
                            var sent = false; var tries = 0
                            while (!sent && tries < 3) {
                                tries++
                                val r = api.admin("app_upload_chunk", jo("id" to id, "index" to idx, "data" to b64))
                                sent = r.optBoolean("ok")
                                if (!sent) { uploadStatus = "Mảnh ${idx + 1}/$chunks lỗi, thử lại ($tries/3)…"; kotlinx.coroutines.delay(1200L * tries) }
                            }
                            if (!sent) return@use false
                            idx++
                            uploadProgress = idx.toFloat() / chunks * 0.97f
                            uploadStatus = "Đã tải ${idx * chunk.toLong() / 1048576} MB / ${size / 1048576} MB"
                        }
                        true
                    }
                }.getOrDefault(false)
            }
            if (!ok) return@launch fail("Tải lên bị gián đoạn. Hãy thử lại.")
            uploadStatus = "Đang kiểm tra và lưu bản mới…"
            val fin = api.admin("app_upload_finish", jo("id" to id, "version_name" to versionName, "version_code" to versionCode, "notes" to notes))
            uploading = false; uploadProgress = 1f
            done(fin.optBoolean("ok"), fin.optString("message", if (fin.optBoolean("ok")) "Đã tải lên." else "Không lưu được bản mới."))
        }
    }

    private fun loadLocal(): List<Msg> = runCatching {
        val a = JSONArray(store.history)
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val fa = o.optJSONArray("f")
            val ia = o.optJSONArray("iu")
            Msg(o.getString("r"), o.getString("t"), o.optBoolean("e"), o.optDouble("c", -1.0),
                (0 until (fa?.length() ?: 0)).map { i -> fa!!.getJSONObject(i).let { f -> f.optString("n") to f.optString("x") } }, o.optLong("ts", 0L),
                imageUrls = (0 until (ia?.length() ?: 0)).map { i -> ia!!.optString(i) }.filter { it.isNotEmpty() },
                genUrl = o.optString("gu").ifEmpty { null }, genDesc = o.optString("gd"))
        }
    }.getOrDefault(emptyList())

    // ── đăng nhập / đăng ký / đăng xuất ──
    fun login(user: String, pass: String) = auth(user) { RustCore.login(SERVER, user.trim(), pass) }
    fun register(user: String, email: String, pass: String, confirm: String, agree: Boolean) =
        auth(user) { RustCore.register(SERVER, user.trim(), email.trim(), pass, confirm, agree) }

    private fun auth(typed: String, block: () -> String) {
        if (busy) return
        viewModelScope.launch {
            busy = true; error = null; banned = null
            val r = withContext(Dispatchers.IO) {
                runCatching { JSONObject(block()) }.getOrElse { JSONObject().put("ok", false).put("message", "Lỗi nội bộ, thử lại") }
            }
            if (r.optBoolean("ok")) {
                val u = r.optJSONObject("user")
                store.baseUrl = SERVER
                store.username = u?.optString("username").orEmpty().ifEmpty { typed.trim() }
                store.token = r.optString("token")
                messages = emptyList(); currentId = ""; convs = emptyList(); saveLocal()
                info = u; infoAt = System.currentTimeMillis(); store.profile = u?.toString() ?: ""
                stack.clear(); stack.add("chat"); loggedIn = true
                startHeartbeat(); refreshMe(); refreshModels(); loadConvs(); refreshExtras()
            } else error = r.optString("message", "Không thực hiện được, thử lại")
            busy = false
        }
    }

    private fun clearSession() {
        beat?.cancel(); beat = null
        reqId++
        main.removeCallbacksAndMessages(null)
        ScreenCache.clear()
        store.clear(); loggedIn = false; messages = emptyList(); models = emptyList(); convs = emptyList()
        currentId = ""; info = null; model = ""; streamText = ""; sending = false; draft = ""; attachments = emptyList()
        editingIndex = null; editBackup = null; avatar = null; unread = 0
        stack.clear(); stack.add("chat")
    }

    private fun forceLogout(code: String, msg: String) {
        val ban = code == "account_banned" || code == "account_disabled"
        clearSession()
        if (ban) { banned = msg; error = null } else error = msg
    }

    fun logout() {
        val (u, t) = store.username to store.token
        viewModelScope.launch(Dispatchers.IO) { runCatching { RustCore.logout(SERVER, u, t, false) } }
        clearSession(); error = null
    }

    fun logoutAll() {
        viewModelScope.launch {
            val r = api.raw { RustCore.logout(SERVER, store.username, store.token, true) }
            if (r.optBoolean("ok")) { clearSession(); error = null } else say(r.optString("message", "Không thực hiện được"))
        }
    }

    // ── hồ sơ / model ──
    fun reloadMe() { viewModelScope.launch { refreshMe(); refreshExtras() } }
    suspend fun refreshMe() {
        val r = api.user("me")
        if (r.optBoolean("ok")) { info = r.optJSONObject("user_info"); infoAt = System.currentTimeMillis(); store.profile = info?.toString() ?: "" }
    }

    /** Ảnh đại diện + số thông báo chưa đọc (chấm đỏ trên chuông). */
    suspend fun refreshExtras() {
        val a = api.user("me", JSONObject().put("avatar", true))
        if (a.optBoolean("ok")) { avatar = a.optString("avatar_url").ifEmpty { null }; saveAvatarCache() }
        val n = api.user("notifications")
        if (n.optBoolean("ok")) { unread = n.optInt("unread"); store.unreadCache = unread }
    }
    /** Tải lại ảnh đại diện (an toàn khi gọi nhiều lần: chỉ cập nhật nếu server trả khác). */
    suspend fun refreshAvatar() {
        if (!loggedIn) return
        val a = api.user("me", JSONObject().put("avatar", true))
        if (a.optBoolean("ok")) { val u = a.optString("avatar_url").ifEmpty { null }; if (u != avatar) { avatar = u; saveAvatarCache() } }
    }
    @JvmName("jssetAvatar") fun setAvatar(dataUri: String?) { avatar = dataUri; saveAvatarCache() }
    @JvmName("jssetUnread") fun setUnread(n: Int) { unread = n; store.unreadCache = n }

    private suspend fun refreshModels() {
        val r = api.user("models")
        if (!r.optBoolean("ok")) { if (models.isEmpty()) error = r.optString("message"); return }
        models = r.optJSONArray("data").objs().map {
            ModelItem(it.optString("id"), it.optString("name", it.optString("id")), it.optBoolean("available", true), it.optBoolean("default"))
        }.filter { it.id.isNotEmpty() }
        saveModelsCache()
        // chưa chọn / model đã lưu không còn dùng được → model chính do admin đặt trên server (rồi mới tới model đầu tiên dùng được)
        if (models.none { it.id == model && it.available }) selectModel((models.firstOrNull { it.isDefault && it.available } ?: models.firstOrNull { it.available })?.id ?: "")
    }

    fun selectModel(id: String) { model = id; store.model = id }
    fun dismissError() { error = null }

    // ── lịch sử chat đồng bộ với web (dongbo.php) ──
    fun reloadConvs() { viewModelScope.launch { loadConvs() } }
    private suspend fun loadConvs() {
        convsLoading = convs.isEmpty()   // đã có cache thì đồng bộ ngầm, không hiện vòng xoay
        val r = api.raw { RustCore.sessions(SERVER, store.username, store.token) }
        convsLoading = false
        if (!r.optBoolean("ok")) return
        convs = r.optJSONArray("sessions").objs().map {
            Conv(it.optString("id"), it.optString("title", "Đoạn chat").unesc(), it.optBoolean("starred"), it.optInt("message_count"), parseTs(it.optString("timestamp")))
        }.filter { it.id.isNotEmpty() }.sortedByDescending { it.starred }
        saveConvsCache()
    }

    private fun saveAvatarCache() { store.avatarCache = avatar?.takeIf { it.length < 400_000 } ?: "" }
    private fun loadModelsCache(): List<ModelItem> = runCatching {
        JSONArray(store.modelsCache).objs().map { ModelItem(it.optString("id"), it.optString("name"), it.optBoolean("a", true), it.optBoolean("d")) }.filter { it.id.isNotEmpty() }
    }.getOrDefault(emptyList())
    private fun saveModelsCache() {
        store.modelsCache = JSONArray().also { a -> models.forEach { a.put(jo("id" to it.id, "name" to it.name, "a" to it.available, "d" to it.isDefault)) } }.toString()
    }
    private fun loadConvsCache(): List<Conv> = runCatching {
        JSONArray(store.convsCache).objs().map { Conv(it.optString("id"), it.optString("title"), it.optBoolean("s"), it.optInt("n"), it.optLong("t")) }.filter { it.id.isNotEmpty() }
    }.getOrDefault(emptyList())
    private fun saveConvsCache() {
        store.convsCache = JSONArray().also { a -> convs.forEach { a.put(jo("id" to it.id, "title" to it.title, "s" to it.starred, "n" to it.count, "t" to it.ts)) } }.toString()
    }

    fun newChat() {
        if (sending) return
        messages = emptyList(); currentId = ""; error = null; draft = ""; attachments = emptyList()
        editingIndex = null; editBackup = null; saveLocal()
    }

    fun openConv(id: String) {
        if (sending || id == currentId) return
        viewModelScope.launch { loadConv(id) }
    }

    private suspend fun loadConv(id: String) {
        error = null; editingIndex = null; editBackup = null
        val r = api.raw { RustCore.sessionData(SERVER, store.username, store.token, id) }
        if (!r.optBoolean("ok")) { say(r.optString("message")); return }
        messages = r.optJSONArray("history").objs()
            .filter { it.optString("role") in listOf("user", "assistant") }
            .mapNotNull {
                val md = it.optJSONObject("metadata")
                val fa = md?.optJSONArray("files")
                val ua = md?.optJSONArray("imageUrls")
                val urls = (0 until (ua?.length() ?: 0)).map { i -> ua!!.optString(i) }.filter { u -> u.isNotEmpty() }
                val gen = if (md?.optBoolean("isImage") == true) md.optString("imageUrl").ifEmpty { null } else null
                val content = it.optString("content")
                if (content.isBlank() && urls.isEmpty() && gen == null) return@mapNotNull null
                Msg(it.optString("role"), content, false, md?.optDouble("coins", -1.0) ?: -1.0,
                    (0 until (fa?.length() ?: 0)).map { i -> fa!!.optJSONObject(i).let { f -> f.optString("name") to f.optString("ext") } },
                    runCatching { Instant.parse(it.optString("timestamp")).toEpochMilli() }.getOrDefault(0L),
                    imageUrls = urls, genUrl = gen,
                    genDesc = if (gen != null) (md?.optString("imageDesc").orEmpty().ifEmpty { content.removePrefix("🎨").trim() }) else "")
            }
        currentId = id; saveLocal()
    }

    fun deleteConv(id: String) {
        viewModelScope.launch {
            val r = api.raw { RustCore.deleteSession(SERVER, store.username, store.token, id) }
            if (r.optBoolean("ok")) { convs = convs.filter { it.id != id }; if (id == currentId) newChat() } else say(r.optString("message"))
        }
    }

    /** Cài đặt → Dữ liệu → "Xóa tất cả đoạn chat". */
    fun deleteAllConvs() {
        viewModelScope.launch {
            var fail = 0
            for (c in convs.toList()) {
                val r = api.raw { RustCore.deleteSession(SERVER, store.username, store.token, c.id) }
                if (!r.optBoolean("ok")) fail++
            }
            loadConvs(); newChat()
            say(if (fail == 0) "Đã xóa tất cả đoạn chat" else "Có $fail đoạn chat chưa xóa được")
        }
    }

    private suspend fun histFor(c: Conv): String? {
        if (c.id == currentId) return historyJson()
        val d = api.raw { RustCore.sessionData(SERVER, store.username, store.token, c.id) }
        if (!d.optBoolean("ok")) { say(d.optString("message")); return null }
        return (d.optJSONArray("history") ?: JSONArray()).toString()
    }

    private fun updateConv(c: Conv, title: String, starred: Boolean) {
        viewModelScope.launch {
            val hist = histFor(c) ?: return@launch
            val r = api.raw { RustCore.saveSession(SERVER, store.username, store.token, c.id, title, starred, hist) }
            if (r.optBoolean("ok")) convs = convs.map { if (it.id == c.id) it.copy(title = title, starred = starred) else it }.sortedByDescending { it.starred }
            else say(r.optString("message"))
        }
    }

    fun toggleStar(c: Conv) = updateConv(c, c.title, !c.starred)
    fun renameConv(c: Conv, title: String) { val t = title.trim().take(80); if (t.isNotEmpty()) updateConv(c, t, c.starred) }

    /** "Xuất / Export": dựng văn bản cuộc trò chuyện để chia sẻ. */
    fun exportConv(c: Conv, done: (String) -> Unit) {
        viewModelScope.launch {
            val d = api.raw { RustCore.sessionData(SERVER, store.username, store.token, c.id) }
            if (!d.optBoolean("ok")) { say(d.optString("message")); return@launch }
            val sb = StringBuilder("# ${c.title}\n\n")
            d.optJSONArray("history").objs().forEach {
                val who = if (it.optString("role") == "user") "Bạn" else "GynixA.I"
                if (it.optString("content").isNotBlank()) sb.append("**$who:**\n${it.optString("content")}\n\n")
            }
            done(sb.toString())
        }
    }

    private fun historyJson(): String = JSONArray().also { a ->
        val now = Instant.now()
        messages.filter { !it.isError }.forEach {
            val md = JSONObject().apply {
                if (it.coins >= 0) put("coins", it.coins)
                if (it.genUrl != null) { put("isImage", true); put("imageDesc", it.genDesc); put("imageUrl", it.genUrl) }
                if (it.imageUrls.isNotEmpty()) put("imageUrls", JSONArray().also { ia -> it.imageUrls.forEach { u -> ia.put(u) } })
                if (it.files.isNotEmpty()) put("files", JSONArray().also { fa -> it.files.forEach { f -> fa.put(JSONObject().put("name", f.first).put("ext", f.second)) } })
            }
            a.put(JSONObject().put("role", it.role).put("content", it.text)
                .put("timestamp", if (it.time > 0) Instant.ofEpochMilli(it.time).toString() else now.toString()).put("metadata", md))
        }
    }.toString()

    private fun newId(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + (1..4).map { ('a'..'z').random() }.joinToString("")

    private suspend fun pushCurrent() {
        if (messages.none { !it.isError }) return
        if (currentId.isEmpty()) { currentId = newId(); store.currentId = currentId }
        val id = currentId
        val existing = convs.firstOrNull { it.id == id }
        val title = existing?.title ?: (messages.firstOrNull { it.role == "user" }?.text?.ifBlank { null } ?: "Đoạn chat").replace(Regex("\\s+"), " ").take(50)
        val hist = historyJson()
        val r = api.raw { RustCore.saveSession(SERVER, store.username, store.token, id, title, existing?.starred == true, hist) }
        if (r.optBoolean("ok")) {
            val c = Conv(id, title, existing?.starred == true, messages.count { !it.isError }, System.currentTimeMillis())
            convs = (listOf(c) + convs.filter { it.id != id }).sortedByDescending { it.starred }
        }
        // lỗi mạng khi đồng bộ: bỏ qua, lần gửi sau sẽ đồng bộ lại toàn bộ
    }

    // ── đính kèm ──
    fun addAttachment(a: Attach) {
        if (a.img != null && attachments.count { it.img != null } >= 4) { say("Tối đa 4 ảnh mỗi tin nhắn"); return }
        if (attachments.size < 5) attachments = attachments + a else say("Tối đa 5 tệp đính kèm")
    }
    fun removeAttachment(i: Int) { attachments = attachments.filterIndexed { idx, _ -> idx != i } }

    // ── chỉnh sửa tin nhắn người dùng (giống web: xóa tin này + các tin sau, đưa nội dung lên ô nhập) ──
    fun startEdit(idx: Int) {
        if (sending) { say("Đang tạo phản hồi — hãy bấm Dừng trước khi chỉnh sửa"); return }
        val m = messages.getOrNull(idx) ?: return
        editBackup = messages; editingIndex = idx; messages = messages.take(idx); draft = m.text
    }
    fun cancelEdit() { editBackup?.let { messages = it }; editBackup = null; editingIndex = null; draft = "" }

    // ── gửi tin nhắn (stream: chữ hiện dần) ──
    private var reqId = 0
    private var pendingFiles: List<Attach> = emptyList()
    private val streamBuf = StringBuilder()

    fun send() {
        val t = draft.trim()
        val files = attachments
        if ((t.isEmpty() && files.isEmpty()) || sending || model.isEmpty()) return
        if (depleted) { say("Hết coin — nâng cấp Pro hoặc nhập key để tiếp tục"); return }
        draft = ""; attachments = emptyList(); editingIndex = null; editBackup = null
        pendingFiles = files.filter { it.img == null }
        val stamp = System.currentTimeMillis()
        val imgs = files.mapNotNull { it.img }
        messages = messages + Msg("user", t, files = files.map { it.name to it.ext }, time = stamp, images = imgs); saveLocal()
        if (imgs.isNotEmpty()) uploadUserImages(stamp, imgs)
        request()
    }

    /** Lưu ảnh vừa gửi lên máy chủ (nền): sau đó mở lại đoạn chat / đổi máy vẫn thấy ảnh, đồng bộ cả với web. */
    private fun uploadUserImages(stamp: Long, imgs: List<String>) {
        viewModelScope.launch {
            val urls = ArrayList<String>()
            for (d in imgs) {
                val r = api.user("chat_image_upload", jo("data" to d))
                val u = r.optJSONObject("image")?.optString("path").orEmpty()
                if (r.optBoolean("ok") && u.isNotEmpty()) urls += u else return@launch   // lỗi: bỏ qua, ảnh vẫn còn trong RAM
            }
            if (!loggedIn) return@launch
            if (messages.any { it.role == "user" && it.time == stamp }) {
                messages = messages.map { if (it.role == "user" && it.time == stamp) it.copy(imageUrls = urls) else it }
                saveLocal()
                if (!sending && currentId.isNotEmpty()) pushCurrent()
            }
        }
    }

    fun sendText(text: String) { draft = text; send() }

    fun retry() {
        if (sending || messages.lastOrNull()?.isError != true) return
        messages = messages.dropLast(1); request()
    }

    /** "Tạo lại" một câu trả lời: bỏ nó (và mọi tin sau) rồi hỏi lại từ tin người dùng liền trước. */
    fun regenerate(idx: Int) {
        if (sending) { say("Đang tạo phản hồi — hãy bấm Dừng trước"); return }
        val m = messages.getOrNull(idx)
        if (m?.role != "assistant") return
        val desc = m.genDesc
        messages = messages.take(idx); saveLocal()
        if (m.genUrl != null && desc.isNotBlank()) {          // "Tạo lại" ảnh AI: vẽ lại đúng mô tả cũ
            val myId = ++reqId
            sending = true; error = null; streamText = ""
            synchronized(streamBuf) { streamBuf.setLength(0) }
            viewModelScope.launch { runImageGen(myId, desc) }
        } else request()
    }

    /** Nút Dừng: ngừng hiển thị ngay, giữ phần chữ đã nhận (như web). */
    fun stop() {
        if (!sending) return
        reqId++
        main.removeCallbacksAndMessages(null)
        val partial = synchronized(streamBuf) { streamBuf.toString() }
        messages = messages + Msg("assistant", partial.ifBlank { "⏹ Đã dừng tạo phản hồi." }, time = System.currentTimeMillis())
        streamText = ""; sending = false; loaderLabel = ""; saveLocal()
        viewModelScope.launch { pushCurrent(); saveLocal() }
    }

    private val IMG_WORDS = Regex("ảnh|hình|tranh|vẽ|logo|poster|wallpaper|avatar|banner|icon|sticker|meme|picture|image|photo|draw|paint|illustration", RegexOption.IGNORE_CASE)

    /** Câu có vẻ xin tạo ảnh? (lọc nhanh trên máy; máy chủ mới quyết định cuối cùng) — tránh gọi thêm cho mọi tin nhắn. */
    private fun mightWantImage(t: String) = t.length in 3..1200 && !t.contains("```") && IMG_WORDS.containsMatchIn(t)

    /** Tạo ảnh AI trên máy chủ (tải từ Pollinations về server) rồi hiện ảnh từ server về app. */
    private suspend fun runImageGen(myId: Int, prompt: String) {
        loaderLabel = "🎨 Đang tạo ảnh: " + prompt.take(60) + if (prompt.length > 60) "..." else ""
        val r = api.user("image_generate", jo("prompt" to prompt))
        if (!loggedIn || myId != reqId) return
        loaderLabel = ""
        val im = r.optJSONObject("image")
        val url = im?.optString("url").orEmpty().ifEmpty { im?.optString("path").orEmpty() }
        if (r.optBoolean("ok") && url.isNotEmpty()) {
            val desc = im?.optString("prompt").orEmpty().ifBlank { prompt }
            messages = messages + Msg("assistant", "🎨 $desc", time = System.currentTimeMillis(), genUrl = url, genDesc = desc)
            streamText = ""; sending = false; saveLocal()
            pushCurrent(); saveLocal(); refreshMe()
        } else {
            messages = messages + Msg("assistant", r.optString("message", "Không tạo được ảnh, thử lại sau"), true)
            streamText = ""; sending = false; saveLocal()
        }
    }

    private fun request() {
        if (model.isEmpty() || messages.none { !it.isError && it.role == "user" }) return
        val myId = ++reqId
        sending = true; error = null; streamText = ""; loaderLabel = ""
        synchronized(streamBuf) { streamBuf.setLength(0) }
        val m = model
        val ctxN = ctxCount
        val pending = AtomicBoolean(false)
        val listener = StreamListener { d ->
            if (myId != reqId) return@StreamListener
            synchronized(streamBuf) { streamBuf.append(d) }
            if (pending.compareAndSet(false, true)) main.postDelayed({
                pending.set(false)
                if (sending && myId == reqId) streamText = synchronized(streamBuf) { streamBuf.toString() }
            }, 50)
        }
        viewModelScope.launch {
            val lastIdx = messages.indexOfLast { !it.isError && it.role == "user" }
            val last = messages[lastIdx]
            // 0) xin TẠO ẢNH ("vẽ con mèo", "tạo ảnh ...")? → máy chủ nhận diện, tạo ảnh rồi trả về (không gửi ảnh kèm theo thì mới xét)
            if (last.apiText == null && last.images.isEmpty() && last.files.isEmpty() && mightWantImage(last.text)) {
                loaderLabel = "Đang phân tích yêu cầu..."
                val d = api.user("img_decide", jo("msg" to last.text))
                if (!loggedIn || myId != reqId) return@launch
                loaderLabel = ""
                if (d.optBoolean("ok") && d.optBoolean("generate")) { runImageGen(myId, d.optString("prompt").ifBlank { last.text }); return@launch }
            }
            var apiText = last.apiText
            if (apiText == null) {
                // 1) tìm web (nút Web bật, hoặc câu hỏi có từ khóa thời sự — giống web)
                var t = last.text
                // nút Web bật = LUÔN tìm; còn lại AI tự quyết (máy chủ quyết định có cần tìm không) — không cần bấm nút
                val canSearch = last.images.isEmpty() && pendingFiles.isEmpty() && !WebSearch.obviouslyNo(last.text)
                if (canSearch && (webSearch || autoWeb)) {
                    loaderLabel = if (webSearch) "🌐 Đang tìm kiếm trên web..." else "🌐 Đang kiểm tra thông tin mới nhất..."
                    val ws = WebSearch.search(last.text, !webSearch) { api.user("web_search", jo("q" to last.text, "mode" to if (webSearch) "force" else "auto")) }
                    if (!loggedIn || myId != reqId) return@launch
                    if (ws.isNotEmpty()) t += "\n\n" + ws
                    else if (webSearch) say("Không tìm được kết quả trên web — AI trả lời bằng kiến thức sẵn có")
                    loaderLabel = ""
                }
                // 2) file văn bản đính kèm (tối đa 8000 ký tự/tệp, như web)
                if (pendingFiles.isNotEmpty()) {
                    t += "\n\n" + pendingFiles.joinToString("\n\n") { a ->
                        "[File đính kèm: ${a.name}]\n```${a.ext}\n${a.data.take(8000)}${if (a.data.length > 8000) "\n...(truncated)" else ""}\n```"
                    }
                    pendingFiles = emptyList()
                }
                apiText = t
                if (myId == reqId) messages = messages.mapIndexed { i, x -> if (i == lastIdx) x.copy(apiText = t) else x }
            }
            if (myId != reqId) return@launch
            val finalApi = apiText ?: last.text
            val lastRef = messages[lastIdx]
            // ảnh gửi cho AI: tối đa 4 ảnh mới nhất trong ngữ cảnh (khớp giới hạn lõi Rust) → hỏi tiếp về ảnh cũ vẫn được
            val window = messages.filter { !it.isError }.takeLast(ctxN)
            val allow = IntArray(window.size)
            var budget = 4
            for (i in window.indices.reversed()) { allow[i] = minOf(budget, window[i].images.size); budget -= allow[i] }
            val ctx = JSONArray().also { a ->
                window.forEachIndexed { i, it ->
                    val text = if (it === lastRef) finalApi else it.text
                    val content: Any = if (allow[i] == 0) text
                    else JSONArray().also { parts ->
                        parts.put(JSONObject().put("type", "text").put("text", text.ifBlank { "Hãy xem và mô tả ảnh đính kèm." }))
                        it.images.take(allow[i]).forEach { u -> parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", u))) }
                    }
                    a.put(JSONObject().put("role", it.role).put("content", content))
                }
            }.toString()
            var r = api.raw { RustCore.chatStream(SERVER, store.username, store.token, m, ctx, listener) }
            fun coinsOf(x: JSONObject): Double = x.optJSONObject("usage")?.optDouble("coins_charged", -1.0)?.takeIf { it >= 0 } ?: 0.0
            var coinsSum = coinsOf(r)
            // TỰ NỐI LẠI khi luồng bị ngắt giữa chừng (mất mạng / máy chủ cắt): gửi lại phần đã nhận + dấu "[[TIẾP TỤC]]", máy chủ cắt chỗ trùng,
            // chữ mới nối liền vào cùng tin nhắn — người dùng không phải gõ gì. Tối đa 3 lần.
            var resumes = 0
            while (loggedIn && myId == reqId && resumes < 3) {
                val part = synchronized(streamBuf) { streamBuf.toString() }
                val dropped = if (r.optBoolean("ok")) r.optBoolean("truncated") else r.optString("code") in listOf("network", "upstream_error")
                if (!dropped || part.isBlank()) break
                resumes++
                val keep = part.trimEnd()      // lõi Rust cắt khoảng trắng cuối khi gửi → giữ khớp để không nhân đôi thụt lề
                synchronized(streamBuf) { streamBuf.setLength(0); streamBuf.append(keep) }
                streamText = keep
                kotlinx.coroutines.delay(800L * resumes)
                if (!loggedIn || myId != reqId) return@launch
                val ctx2 = JSONArray(ctx).put(JSONObject().put("role", "assistant").put("content", keep))
                    .put(JSONObject().put("role", "user").put("content", CONT_MARK)).toString()
                r = api.raw { RustCore.chatStream(SERVER, store.username, store.token, m, ctx2, listener) }
                coinsSum += coinsOf(r)
            }
            if (!loggedIn || myId != reqId) return@launch
            main.removeCallbacksAndMessages(null)
            val partial = synchronized(streamBuf) { streamBuf.toString() }
            if (r.optBoolean("ok")) {
                val finalText = if (resumes > 0) partial else r.optString("text")
                messages = messages + Msg("assistant", finalText, false, if (coinsSum > 0) coinsSum else (r.optJSONObject("usage")?.optDouble("coins_charged", -1.0) ?: -1.0), time = System.currentTimeMillis())
                streamText = ""; sending = false; saveLocal()
                pushCurrent(); saveLocal(); refreshMe()
            } else {
                if (partial.isNotBlank()) messages = messages + Msg("assistant", partial, time = System.currentTimeMillis())
                messages = messages + Msg("assistant", r.optString("message", "Có lỗi xảy ra"), true)
                streamText = ""; sending = false; saveLocal()
                refreshMe()
            }
        }
    }
}

/** Phải trùng với GROM_CONT_MARK ở api/autocont.php. */
private const val CONT_MARK = "[[TIẾP TỤC]]"

/** Sau khi phát hiện bản mới, người dùng có ngần này thời gian trước khi app TỰ cập nhật (3 phút). */
const val UPDATE_GRACE_MS = 3 * 60 * 1000L
