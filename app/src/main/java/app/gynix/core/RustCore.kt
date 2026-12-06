package app.gynix.core

/** Nhận từng đoạn chữ khi AI đang trả lời (được Rust gọi từ luồng nền). */
fun interface StreamListener { fun onDelta(text: String) }

/** Cầu nối JNI tới lõi Rust (libgynix_core.so). Mọi hàm trả về chuỗi JSON: {"ok":true,...} hoặc {"ok":false,"code","message","status"}. */
object RustCore {
    init { System.loadLibrary("gynix_core") }
    @JvmStatic external fun login(base: String, user: String, pass: String): String
    @JvmStatic external fun register(base: String, user: String, email: String, pass: String, confirm: String, agree: Boolean): String
    @JvmStatic external fun logout(base: String, user: String, token: String, all: Boolean): String
    @JvmStatic external fun forgot(base: String, action: String, params: String): String
    @JvmStatic external fun user(base: String, user: String, token: String, action: String, params: String): String
    @JvmStatic external fun admin(base: String, user: String, token: String, action: String, params: String): String
    @JvmStatic external fun chatStream(base: String, user: String, token: String, model: String, messagesJson: String, listener: StreamListener): String
    @JvmStatic external fun sessions(base: String, user: String, token: String): String
    @JvmStatic external fun sessionData(base: String, user: String, token: String, id: String): String
    @JvmStatic external fun saveSession(base: String, user: String, token: String, id: String, title: String, starred: Boolean, historyJson: String): String
    @JvmStatic external fun deleteSession(base: String, user: String, token: String, id: String): String
}
