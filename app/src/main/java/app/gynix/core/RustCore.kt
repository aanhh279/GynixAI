package app.gynix.core

/** Cầu nối JNI tới lõi Rust (libgynix_core.so). Mọi hàm trả về chuỗi JSON: {"ok":true,...} hoặc {"ok":false,"code","message","status"}. */
object RustCore {
    init { System.loadLibrary("gynix_core") }
    @JvmStatic external fun login(base: String, user: String, pass: String): String
    @JvmStatic external fun models(base: String, user: String, token: String): String
    @JvmStatic external fun chat(base: String, user: String, token: String, model: String, messagesJson: String): String
    @JvmStatic external fun sessions(base: String, user: String, token: String): String
    @JvmStatic external fun sessionData(base: String, user: String, token: String, id: String): String
    @JvmStatic external fun saveSession(base: String, user: String, token: String, id: String, title: String, starred: Boolean, historyJson: String): String
    @JvmStatic external fun deleteSession(base: String, user: String, token: String, id: String): String
}
