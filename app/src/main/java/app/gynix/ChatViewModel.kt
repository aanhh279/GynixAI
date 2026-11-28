package app.gynix

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.gynix.core.RustCore
import app.gynix.data.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class Msg(val role: String, val text: String, val isError: Boolean = false, val coins: Double = -1.0)
data class ModelItem(val id: String, val name: String, val available: Boolean)
data class Conv(val id: String, val title: String, val starred: Boolean, val count: Int)

const val SERVER = "https://gromapp.x10.mx"

/** Máy chủ lưu tiêu đề đã escape HTML (htmlspecialchars) → trả về chữ thường. */
private fun String.unesc() = replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)

    var loggedIn by mutableStateOf(store.token.isNotEmpty() && store.username.isNotEmpty()); private set
    var messages by mutableStateOf(if (loggedIn) loadLocal() else listOf<Msg>()); private set
    var models by mutableStateOf(listOf<ModelItem>()); private set
    var model by mutableStateOf(store.model); private set
    var convs by mutableStateOf(listOf<Conv>()); private set
    var currentId by mutableStateOf(if (loggedIn) store.currentId else ""); private set
    var profile by mutableStateOf(if (loggedIn) store.profile else ""); private set
    var sending by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    init { if (loggedIn) viewModelScope.launch { refreshModels(); loadConvs() } }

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

    /** Gọi Rust trên luồng IO; không bao giờ ném lỗi ra UI. */
    private suspend fun rust(block: () -> String): JSONObject = withContext(Dispatchers.IO) {
        runCatching { JSONObject(block()) }.getOrElse {
            JSONObject().put("ok", false).put("code", "internal").put("message", "Lỗi nội bộ, thử lại")
        }
    }

    /** Phiên hết hạn/bị thu hồi → về màn đăng nhập; lỗi khác → hiện thông báo. */
    private fun handleFailure(r: JSONObject) {
        val msg = r.optString("message", "Có lỗi xảy ra")
        if (r.optString("code") == "invalid_session") { logout(); error = msg } else error = msg
    }

    private suspend fun refreshModels(): JSONObject {
        val r = rust { RustCore.models(SERVER, store.username, store.token) }
        if (r.optBoolean("ok")) {
            val arr = r.optJSONArray("models") ?: JSONArray()
            models = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
                ModelItem(it.optString("id"), it.optString("name", it.optString("id")), it.optBoolean("available", true))
            }.filter { it.id.isNotEmpty() }
            if (models.none { it.id == model && it.available }) selectModel(models.firstOrNull { it.available }?.id ?: "")
        } else handleFailure(r)
        return r
    }

    private suspend fun loadConvs() {
        val r = rust { RustCore.sessions(SERVER, store.username, store.token) }
        if (!r.optBoolean("ok")) { handleFailure(r); return }
        val arr = r.optJSONArray("sessions") ?: JSONArray()
        convs = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
            Conv(it.optString("id"), it.optString("title", "Đoạn chat").unesc(), it.optBoolean("starred"), it.optInt("message_count"))
        }.filter { it.id.isNotEmpty() }.sortedByDescending { it.starred }
    }

    private fun setProfile(u: JSONObject?) {
        val plan = if (u?.optBoolean("is_pro") == true) "Pro" else "Free"
        val days = if (u != null && !u.isNull("days_remaining")) u.optInt("days_remaining") else -1
        profile = store.username + " · " + plan + if (plan == "Pro" && days >= 0) " (còn $days ngày)" else ""
        store.profile = profile
    }

    fun login(user: String, pass: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true; error = null
            val r = rust { RustCore.login(SERVER, user.trim(), pass) }
            if (r.optBoolean("ok")) {
                store.baseUrl = SERVER; store.username = user.trim(); store.token = r.optString("token")
                messages = emptyList(); currentId = ""; convs = emptyList(); saveLocal()
                setProfile(r.optJSONObject("user")); loggedIn = true
                refreshModels(); loadConvs()
            } else error = r.optString("message", "Đăng nhập thất bại")
            busy = false
        }
    }

    fun selectModel(id: String) { model = id; store.model = id }
    fun dismissError() { error = null }

    fun newChat() { if (!sending) { messages = emptyList(); currentId = ""; error = null; saveLocal() } }

    fun openConv(id: String) {
        if (sending || id == currentId) return
        viewModelScope.launch {
            error = null
            val r = rust { RustCore.sessionData(SERVER, store.username, store.token, id) }
            if (!r.optBoolean("ok")) { handleFailure(r); return@launch }
            val a = r.optJSONArray("history") ?: JSONArray()
            messages = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                .filter { it.optString("role") in listOf("user", "assistant") && it.optString("content").isNotBlank() }
                .map { Msg(it.optString("role"), it.optString("content"), false, it.optJSONObject("metadata")?.optDouble("coins", -1.0) ?: -1.0) }
            currentId = id; saveLocal()
        }
    }

    fun deleteConv(id: String) {
        viewModelScope.launch {
            val r = rust { RustCore.deleteSession(SERVER, store.username, store.token, id) }
            if (r.optBoolean("ok")) { convs = convs.filter { it.id != id }; if (id == currentId) newChat() } else handleFailure(r)
        }
    }

    fun toggleStar(c: Conv) {
        viewModelScope.launch {
            val hist = if (c.id == currentId) historyJson() else {
                val d = rust { RustCore.sessionData(SERVER, store.username, store.token, c.id) }
                if (!d.optBoolean("ok")) { handleFailure(d); return@launch }
                (d.optJSONArray("history") ?: JSONArray()).toString()
            }
            val r = rust { RustCore.saveSession(SERVER, store.username, store.token, c.id, c.title, !c.starred, hist) }
            if (r.optBoolean("ok")) convs = convs.map { if (it.id == c.id) it.copy(starred = !c.starred) else it }.sortedByDescending { it.starred }
            else handleFailure(r)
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

    /** Đẩy cuộc trò chuyện hiện tại lên máy chủ (cùng bảng với web: app_sessions/app_chat_history). */
    private suspend fun pushCurrent() {
        if (messages.none { !it.isError }) return
        if (currentId.isEmpty()) { currentId = newId(); store.currentId = currentId }
        val id = currentId
        val existing = convs.firstOrNull { it.id == id }
        val title = existing?.title ?: (messages.firstOrNull { it.role == "user" }?.text ?: "Đoạn chat").replace(Regex("\\s+"), " ").take(50)
        val hist = historyJson()
        val r = rust { RustCore.saveSession(SERVER, store.username, store.token, id, title, existing?.starred == true, hist) }
        if (r.optBoolean("ok")) {
            val c = Conv(id, title, existing?.starred == true, messages.count { !it.isError })
            convs = (listOf(c) + convs.filter { it.id != id }).sortedByDescending { it.starred }
        } else if (r.optString("code") == "invalid_session") handleFailure(r)
        // lỗi mạng khi đồng bộ: bỏ qua, lần gửi sau sẽ đồng bộ lại toàn bộ
    }

    fun logout() {
        store.clear(); loggedIn = false; messages = emptyList(); models = emptyList(); convs = emptyList()
        currentId = ""; profile = ""; model = ""; error = null
    }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || sending || model.isEmpty()) return
        messages = messages + Msg("user", t); saveLocal()
        request()
    }

    /** Thử lại sau khi lỗi: bỏ tin lỗi cuối rồi gửi lại ngữ cảnh hiện có. */
    fun retry() {
        if (sending || messages.lastOrNull()?.isError != true) return
        messages = messages.dropLast(1); request()
    }

    private fun request() {
        if (model.isEmpty() || messages.none { !it.isError && it.role == "user" }) return
        sending = true; error = null
        val ctx = JSONArray().also { a ->
            messages.filter { !it.isError }.takeLast(30).forEach { a.put(JSONObject().put("role", it.role).put("content", it.text)) }
        }.toString()
        val m = model
        viewModelScope.launch {
            val r = rust { RustCore.chat(SERVER, store.username, store.token, m, ctx) }
            if (r.optBoolean("ok")) {
                messages = messages + Msg("assistant", r.optString("text"), false, r.optJSONObject("usage")?.optDouble("coins_charged", -1.0) ?: -1.0)
                saveLocal(); sending = false
                pushCurrent(); saveLocal()
            } else {
                messages = messages + Msg("assistant", r.optString("message", "Có lỗi xảy ra"), true)
                sending = false
                if (r.optString("code") == "invalid_session") handleFailure(r) else saveLocal()
            }
        }
    }
}
