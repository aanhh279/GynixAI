package app.gynix

import app.gynix.core.RustCore
import app.gynix.data.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

const val SERVER = "https://gromapp.x10.mx"
private val AUTH_FAIL = setOf("invalid_session", "account_banned", "account_disabled")

fun jo(vararg p: Pair<String, Any?>): JSONObject = JSONObject().also { o -> p.forEach { (k, v) -> o.put(k, v) } }
fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")
fun JSONObject.num(key: String): String { val v = optDouble(key, 0.0); return if (v % 1.0 == 0.0) "%,d".format(v.toLong()) else "%,.1f".format(v) }

/** Gọi máy chủ qua lõi Rust trên luồng IO. Phiên hết hạn / tài khoản bị khóa → tự đăng xuất (onAuthFail). */
class Api(private val store: SecureStore, private val onAuthFail: (String, String) -> Unit) {
    suspend fun raw(block: () -> String): JSONObject {
        val r = withContext(Dispatchers.IO) {
            runCatching { JSONObject(block()) }.getOrElse {
                JSONObject().put("ok", false).put("code", "internal").put("message", "Lỗi nội bộ, thử lại")
            }
        }
        if (!r.optBoolean("ok") && r.optString("code") in AUTH_FAIL) onAuthFail(r.optString("code"), r.optString("message", "Phiên đăng nhập đã kết thúc"))
        return r
    }
    /** Quên mật khẩu (chưa đăng nhập): forgot_check | forgot_resend | forgot_verify | forgot_reset — OTP gửi qua Gmail của tài khoản. */
    suspend fun forgot(action: String, params: JSONObject): JSONObject = raw { RustCore.forgot(SERVER, action, params.toString()) }
    suspend fun user(action: String, params: JSONObject = JSONObject()): JSONObject =
        raw { RustCore.user(SERVER, store.username, store.token, action, params.toString()) }
    /** Mọi tham số của thao tác admin nằm trong "params" (cùng tên trường như form web). */
    suspend fun admin(action: String, params: JSONObject = JSONObject()): JSONObject =
        raw { RustCore.admin(SERVER, store.username, store.token, action, JSONObject().put("params", params).toString()) }
}
