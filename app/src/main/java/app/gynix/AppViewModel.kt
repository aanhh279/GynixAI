package app.gynix

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.gynix.core.RustCore
import app.gynix.core.StreamListener
import app.gynix.data.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

data class Msg(val role: String, val text: String, val isError: Boolean = false, val coins: Double = -1.0)
data class ModelItem(val id: String, val name: String, val available: Boolean)
data class Conv(val id: String, val title: String, val starred: Boolean, val count: Int)

/** Máy chủ lưu tiêu đề đã escape HTML (htmlspecialchars) → trả về chữ thường. */
private fun String.unesc() = replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)
    private val main = Handler(Looper.getMainLooper())
    val api = Api(store) { msg -> forceLogout(msg) }

    var loggedIn by mutableStateOf(store.token.isNotEmpty() && store.username.isNotEmpty()); private set
    var info by mutableStateOf(runCatching { JSONObject(store.profile) }.getOrNull()); private set
    var messages by mutableStateOf(if (loggedIn) loadLocal() else listOf<Msg>()); private set
    var models by mutableStateOf(listOf<ModelItem>()); private set
    var model by mutableStateOf(store.model); private set
    var convs by mutableStateOf(listOf<Conv>()); private set
    var currentId by mutableStateOf(if (loggedIn) store.currentId else ""); private set
    var sending by mutableStateOf(false); private set
    var streamText by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var toast by mutableStateOf<String?>(null); private set

    // ── điều hướng (ngăn xếp tuyến) ──
    val stack = mutableStateListOf("chat")
    val route: String get() = stack.last()
    fun go(r: String) { if (stack.last() != r) stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    // ── dữ liệu truyền giữa các màn admin ──
    var adminTarget by mutableStateOf(""); private set
    var adminChatRows by mutableStateOf(listOf<JSONObject>()); private set
    fun openAdminUser(name: String) { adminTarget = name; go("admin/user") }
    fun openAdminChat(name: String, rows: List<JSONObject>) { adminTarget = name; adminChatRows = rows; go("admin/chatview") }

    val username: String get() = store.username
    val isAdmin: Boolean get() = info?.optBoolean("is_admin") == true
    val isPro: Boolean get() = info?.optBoolean("is_pro") == true

    init { if (loggedIn) viewModelScope.launch { refreshMe(); refreshModels(); loadConvs() } }

    fun say(msg: String) { if (msg.isNotBlank()) toast = msg }
    fun clearToast() { toast = null }

    /** Gọi 1 thao tác, báo kết quả bằng toast, rồi chạy onOk khi thành công. */
    fun run(call: suspend () -> JSONObject, onOk: (JSONObject) -> Unit = {}) {
        viewModelScope.launch {
            val r = call()
            if (r.optBoolean("ok")) { say(r.optString("message")); onOk(r) } else say(r.optString("message", "Có lỗi xảy ra"))
        }
    }

    // ── lưu cục bộ (mã hóa) để mở lại app vẫn còn cuộc trò chuyện đang dở ──
    private fun saveLocal() {
        store.currentId = currentId
        store.history = JSONArray().also { a ->
            messages.takeLast(100).forEach { a.put(JSONObject().put("r", it.role).put("t", it.text).put("e", it.isError).put("c", it.coins)) }
        }.toString()
    }

    private fun loadLocal(): List<Msg> = runCatching {
        val a = JSONArray(store.history)
        (0 until a.length()).map { val o = a.getJSONObject(it); Msg(o.getString("r"), o.getString("t"), o.optBoolean("e"), o.optDouble("c", -1.0)) }
    }.getOrDefault(emptyList())

    // ── đăng nhập / đăng ký / đăng xuất ──
    fun login(user: String, pass: String) = auth(user) { RustCore.login(SERVER, user.trim(), pass) }
    fun register(user: String, email: String, pass: String, confirm: String, agree: Boolean) =
        auth(user) { RustCore.register(SERVER, user.trim(), email.trim(), pass, confirm, agree) }

    private fun auth(typed: String, block: () -> String) {
        if (busy) return
        viewModelScope.launch {
            busy = true; error = null
            val r = withContext(Dispatchers.IO) {
                runCatching { JSONObject(block()) }.getOrElse { JSONObject().put("ok", false).put("message", "Lỗi nội bộ, thử lại") }
            }
            if (r.optBoolean("ok")) {
                val u = r.optJSONObject("user")
                store.baseUrl = SERVER
                store.username = u?.optString("username").orEmpty().ifEmpty { typed.trim() }
                store.token = r.optString("token")
                messages = emptyList(); currentId = ""; convs = emptyList(); saveLocal()
                info = u; store.profile = u?.toString() ?: ""
                stack.clear(); stack.add("chat"); loggedIn = true
                refreshMe(); refreshModels(); loadConvs()
            } else error = r.optString("message", "Không thực hiện được, thử lại")
            busy = false
        }
    }

    private fun clearSession() {
        main.removeCallbacksAndMessages(null)
        store.clear(); loggedIn = false; messages = emptyList(); models = emptyList(); convs = emptyList()
        currentId = ""; info = null; model = ""; streamText = ""; sending = false
        stack.clear(); stack.add("chat")
    }

    private fun forceLogout(msg: String) { clearSession(); error = msg }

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
    fun reloadMe() { viewModelScope.launch { refreshMe() } }
    suspend fun refreshMe() {
        val r = api.user("me")
        if (r.optBoolean("ok")) { info = r.optJSONObject("user_info"); store.profile = info?.toString() ?: "" }
    }

    private suspend fun refreshModels() {
        val r = api.user("models")
        if (!r.optBoolean("ok")) { error = r.optString("message"); return }
        models = r.optJSONArray("data").objs().map {
            ModelItem(it.optString("id"), it.optString("name", it.optString("id")), it.optBoolean("available", true))
        }.filter { it.id.isNotEmpty() }
        if (models.none { it.id == model && it.available }) selectModel(models.firstOrNull { it.available }?.id ?: "")
    }

    fun selectModel(id: String) { model = id; store.model = id }
    fun dismissError() { error = null }

    // ── lịch sử chat đồng bộ với web (dongbo.php) ──
    private suspend fun loadConvs() {
        val r = api.raw { RustCore.sessions(SERVER, store.username, store.token) }
        if (!r.optBoolean("ok")) return
        convs = r.optJSONArray("sessions").objs().map {
            Conv(it.optString("id"), it.optString("title", "Đoạn chat").unesc(), it.optBoolean("starred"), it.optInt("message_count"))
        }.filter { it.id.isNotEmpty() }.sortedByDescending { it.starred }
    }

    fun newChat() { if (!sending) { messages = emptyList(); currentId = ""; error = null; saveLocal() } }

    fun openConv(id: String) {
        if (sending || id == currentId) return
        viewModelScope.launch {
            error = null
            val r = api.raw { RustCore.sessionData(SERVER, store.username, store.token, id) }
            if (!r.optBoolean("ok")) { say(r.optString("message")); return@launch }
            messages = r.optJSONArray("history").objs()
                .filter { it.optString("role") in listOf("user", "assistant") && it.optString("content").isNotBlank() }
                .map { Msg(it.optString("role"), it.optString("content"), false, it.optJSONObject("metadata")?.optDouble("coins", -1.0) ?: -1.0) }
            currentId = id; saveLocal()
        }
    }

    fun deleteConv(id: String) {
        viewModelScope.launch {
            val r = api.raw { RustCore.deleteSession(SERVER, store.username, store.token, id) }
            if (r.optBoolean("ok")) { convs = convs.filter { it.id != id }; if (id == currentId) newChat() } else say(r.optString("message"))
        }
    }

    fun toggleStar(c: Conv) {
        viewModelScope.launch {
            val hist = if (c.id == currentId) historyJson() else {
                val d = api.raw { RustCore.sessionData(SERVER, store.username, store.token, c.id) }
                if (!d.optBoolean("ok")) { say(d.optString("message")); return@launch }
                (d.optJSONArray("history") ?: JSONArray()).toString()
            }
            val r = api.raw { RustCore.saveSession(SERVER, store.username, store.token, c.id, c.title, !c.starred, hist) }
            if (r.optBoolean("ok")) convs = convs.map { if (it.id == c.id) it.copy(starred = !c.starred) else it }.sortedByDescending { it.starred }
            else say(r.optString("message"))
        }
    }

    private fun historyJson(): String = JSONArray().also { a ->
        val now = Instant.now().toString()
        messages.filter { !it.isError }.forEach {
            a.put(JSONObject().put("role", it.role).put("content", it.text).put("timestamp", now)
                .put("metadata", JSONObject().apply { if (it.coins >= 0) put("coins", it.coins) }))
        }
    }.toString()

    private fun newId(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + (1..4).map { ('a'..'z').random() }.joinToString("")

    private suspend fun pushCurrent() {
        if (messages.none { !it.isError }) return
        if (currentId.isEmpty()) { currentId = newId(); store.currentId = currentId }
        val id = currentId
        val existing = convs.firstOrNull { it.id == id }
        val title = existing?.title ?: (messages.firstOrNull { it.role == "user" }?.text ?: "Đoạn chat").replace(Regex("\\s+"), " ").take(50)
        val hist = historyJson()
        val r = api.raw { RustCore.saveSession(SERVER, store.username, store.token, id, title, existing?.starred == true, hist) }
        if (r.optBoolean("ok")) {
            val c = Conv(id, title, existing?.starred == true, messages.count { !it.isError })
            convs = (listOf(c) + convs.filter { it.id != id }).sortedByDescending { it.starred }
        }
        // lỗi mạng khi đồng bộ: bỏ qua, lần gửi sau sẽ đồng bộ lại toàn bộ
    }

    // ── gửi tin nhắn (stream: chữ hiện dần) ──
    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || sending || model.isEmpty()) return
        messages = messages + Msg("user", t); saveLocal()
        request()
    }

    fun retry() {
        if (sending || messages.lastOrNull()?.isError != true) return
        messages = messages.dropLast(1); request()
    }

    private fun request() {
        if (model.isEmpty() || messages.none { !it.isError && it.role == "user" }) return
        sending = true; error = null; streamText = ""
        val ctx = JSONArray().also { a ->
            messages.filter { !it.isError }.takeLast(30).forEach { a.put(JSONObject().put("role", it.role).put("content", it.text)) }
        }.toString()
        val m = model
        val sb = StringBuilder()
        val pending = AtomicBoolean(false)
        val listener = StreamListener { d ->
            synchronized(sb) { sb.append(d) }
            if (pending.compareAndSet(false, true)) main.postDelayed({
                pending.set(false)
                if (sending) streamText = synchronized(sb) { sb.toString() }
            }, 50)
        }
        viewModelScope.launch {
            val r = api.raw { RustCore.chatStream(SERVER, store.username, store.token, m, ctx, listener) }
            if (!loggedIn) return@launch
            main.removeCallbacksAndMessages(null)
            val partial = synchronized(sb) { sb.toString() }
            if (r.optBoolean("ok")) {
                messages = messages + Msg("assistant", r.optString("text"), false, r.optJSONObject("usage")?.optDouble("coins_charged", -1.0) ?: -1.0)
                streamText = ""; sending = false; saveLocal()
                pushCurrent(); saveLocal(); refreshMe()
            } else {
                if (partial.isNotBlank()) messages = messages + Msg("assistant", partial)
                messages = messages + Msg("assistant", r.optString("message", "Có lỗi xảy ra"), true)
                streamText = ""; sending = false; saveLocal()
            }
        }
    }
}
