package app.gynix.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Lưu địa chỉ máy chủ + session token đã mã hóa bằng Android Keystore (AES-256-GCM). */
class SecureStore(ctx: Context) {
    private val p = EncryptedSharedPreferences.create(
        ctx, "gynix_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    var baseUrl: String
        get() = p.getString("base", "") ?: ""
        set(v) { p.edit().putString("base", v).apply() }
    var username: String
        get() = p.getString("user", "") ?: ""
        set(v) { p.edit().putString("user", v).apply() }
    var token: String
        get() = p.getString("token", "") ?: ""
        set(v) { p.edit().putString("token", v).apply() }
    var model: String
        get() = p.getString("model", "") ?: ""
        set(v) { p.edit().putString("model", v).apply() }
    var history: String
        get() = p.getString("history", "") ?: ""
        set(v) { p.edit().putString("history", v).apply() }
    var currentId: String
        get() = p.getString("cur", "") ?: ""
        set(v) { p.edit().putString("cur", v).apply() }
    var profile: String
        get() = p.getString("profile", "") ?: ""
        set(v) { p.edit().putString("profile", v).apply() }
    /** Bộ nhớ đệm danh sách chat + model: mở lại app hiện ngay, đồng bộ ngầm phía sau. */
    var convsCache: String
        get() = p.getString("convs", "") ?: ""
        set(v) { p.edit().putString("convs", v).apply() }
    var modelsCache: String
        get() = p.getString("models", "") ?: ""
        set(v) { p.edit().putString("models", v).apply() }
    var avatarCache: String
        get() = p.getString("avatar", "") ?: ""
        set(v) { p.edit().putString("avatar", v).apply() }
    var unreadCache: Int
        get() = p.getInt("unread", 0)
        set(v) { p.edit().putInt("unread", v).apply() }
    fun clear() = p.edit().clear().apply()
}
