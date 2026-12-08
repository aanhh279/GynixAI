package app.gynix.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Tìm kiếm web. Chạy ở MÁY CHỦ (action `web_search`: Google qua Gemini → DuckDuckGo → Wikipedia, có nguồn) —
 * trước đây điện thoại tự cào DuckDuckGo, thường bị chặn nên nút Web bật mà không tìm được gì.
 * Chỉ khi máy chủ không trả được kết quả mới thử DuckDuckGo trực tiếp từ điện thoại.
 */
object WebSearch {
    /** Từ khóa tự bật tìm web (WS_KW của web). */
    private val KEYWORDS = listOf(
        "hiện tại", "mới nhất", "hôm nay", "năm nay", "gần đây", "vừa ra mắt", "latest", "current", "today", "recently",
        "2024", "2025", "2026", "tin tức", "news", "update", "cập nhật", "giá", "price", "thời tiết", "weather",
        "kết quả", "who is", "ai là", "tìm kiếm", "search"
    )

    fun looksTimeSensitive(text: String): Boolean {
        val l = text.lowercase()
        return KEYWORDS.any { l.contains(it) }
    }

    private val TITLE = Regex("""<a[^>]+class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SNIP = Regex("""<a[^>]+class="result__snippet"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAGS = Regex("<[^>]*>")

    private fun clean(s: String): String = TAGS.replace(s, "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\\s+"), " ").trim()

    /** Câu quá ngắn / dán code → chắc chắn không cần tìm web, khỏi gọi máy chủ. */
    fun obviouslyNo(text: String) = text.trim().length < 8 || text.contains("```")

    /**
     * Trả về khối ngữ cảnh, hoặc "" nếu không tìm / không cần (không bao giờ ném lỗi).
     * [auto]=true: AI tự quyết (máy chủ trả skipped=true khi thấy không cần). [auto]=false: người dùng bật nút Web → luôn tìm,
     * máy chủ lỗi thì mới thử DuckDuckGo trực tiếp từ điện thoại. [remote] gọi action web_search của máy chủ.
     */
    suspend fun search(q: String, auto: Boolean, remote: suspend () -> JSONObject): String {
        val r = runCatching { remote() }.getOrNull()
        if (r != null && r.optBoolean("ok")) {
            if (r.optBoolean("ok_search")) return r.optString("context")
            if (r.optBoolean("skipped") || auto) return ""
        }
        return if (auto) "" else searchLocal(q)
    }

    private suspend fun searchLocal(q: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://html.duckduckgo.com/html/").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.doOutput = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36")
            c.setRequestProperty("Accept-Language", "vi-VN,vi;q=0.9")
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write("q=${URLEncoder.encode(q, "UTF-8")}&b=&kl=vn-vi".toByteArray()) }
            val html = c.inputStream.bufferedReader().use { it.readText() }
            val titles = TITLE.findAll(html).toList()
            val snips = SNIP.findAll(html).toList()
            val parts = ArrayList<String>()
            for (i in 0 until minOf(4, titles.size)) {
                val title = clean(titles[i].groupValues[2])
                val snip = snips.getOrNull(i)?.let { clean(it.groupValues[1]) }.orEmpty()
                var url = titles[i].groupValues[1]
                if ("uddg=" in url) {
                    val enc = url.substringAfter("uddg=").substringBefore("&")
                    url = runCatching { URLDecoder.decode(enc, "UTF-8") }.getOrDefault(url)
                }
                if (title.isNotEmpty() || snip.isNotEmpty()) parts += "[Nguồn ${i + 1}] $title\nURL: $url\nTóm tắt: $snip"
            }
            if (parts.isEmpty()) "" else "=== KẾT QUẢ TÌM KIẾM ===\n" + parts.joinToString("\n\n") + "\n=== HẾT ===\nDùng thông tin trên để trả lời."
        }.getOrDefault("")
    }
}
