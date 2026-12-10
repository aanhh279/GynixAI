package app.gynix.data

import android.content.Context

/** Cài đặt giao diện / chat lưu cục bộ (không nhạy cảm, khác SecureStore). */
class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("gynix_prefs", Context.MODE_PRIVATE)

    /** "dark" (đen + đỏ, mặc định như web) | "light" | "hacker" */
    var theme: String
        get() = p.getString("theme", "dark") ?: "dark"
        set(v) { p.edit().putString("theme", v).apply() }

    /** Tự động cuộn xuống khi có tin nhắn mới (giống web: tog-scroll). */
    var autoScroll: Boolean
        get() = p.getBoolean("auto_scroll", true)
        set(v) { p.edit().putBoolean("auto_scroll", v).apply() }

    /** Số tin nhắn gửi kèm làm ngữ cảnh mỗi lần gọi AI (web: 20 / 30 / 50). */
    var ctxCount: Int
        get() = p.getInt("ctx_count", 30).coerceIn(5, 50)
        set(v) { p.edit().putInt("ctx_count", v.coerceIn(5, 50)).apply() }

    /** Nút Web (tìm kiếm web) trong ô nhập. */
    var webSearch: Boolean
        get() = p.getBoolean("web_search", false)
        set(v) { p.edit().putBoolean("web_search", v).apply() }

    /** Phiên bản mới nhất mà màn hình khóa cập nhật đã thấy + thời điểm thấy lần đầu (đếm ngược 3 phút không bị reset khi mở lại app). */
    var updSeenCode: Long
        get() = p.getLong("upd_seen_code", 0L)
        set(v) { p.edit().putLong("upd_seen_code", v).apply() }
    var updSeenAt: Long
        get() = p.getLong("upd_seen_at", 0L)
        set(v) { p.edit().putLong("upd_seen_at", v).apply() }

    /** AI tự quyết có cần tìm web hay không (mặc định BẬT) — không cần bấm nút Web. */
    var autoWeb: Boolean
        get() = p.getBoolean("auto_web", true)
        set(v) { p.edit().putBoolean("auto_web", v).apply() }

    /** Hiển thị giờ dưới tin nhắn (web: tog-ts). */
    var showTime: Boolean
        get() = p.getBoolean("show_time", false)
        set(v) { p.edit().putBoolean("show_time", v).apply() }
}
