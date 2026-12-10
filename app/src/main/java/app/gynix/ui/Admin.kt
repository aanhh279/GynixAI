package app.gynix.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun AdminHome(vm: AppViewModel) {
    Page("Quản trị hệ thống", vm::back) {
        Remote(id = "a:dashboard", call = { vm.api.admin("dashboard") }) { d, _ ->
            val st = d.optJSONObject("stats") ?: JSONObject()
            listOf(
                "👥 Người dùng" to st.num("users_total"), "⭐ Gói Pro" to st.num("users_pro"),
                "🆕 Mới 24 giờ" to st.num("new_24h"), "🟢 Hoạt động 24 giờ" to st.num("active_24h"),
                "💬 Yêu cầu hôm nay" to st.num("requests_today"), "🪙 Coin hôm nay" to st.num("coins_today"),
                "🧾 Đơn chờ duyệt" to st.num("orders_pending"), "🚫 Bị khóa" to st.num("users_banned"),
                "💰 Doanh thu 30 ngày" to (st.num("revenue_30d") + "đ"), "🗂 Phiên chat" to st.num("chat_sessions")
            ).chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (k, v) ->
                        Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(k, color = Muted, fontSize = 12.sp)
                                Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            if (!st.optBoolean("register_open", true)) GCard { Text("⚠️ Đăng ký trên app đang TẮT", color = Warn) }
        }
        SectionTitle("QUẢN LÝ")
        MenuRow("👥", "Người dùng", "Tìm kiếm, khóa, nâng gói, xem hội thoại") { vm.go("admin/users") }
        MenuRow("🧾", "Đơn thanh toán", "Duyệt hoặc từ chối đơn") { vm.go("admin/orders") }
        MenuRow("🔔", "Thông báo", "Gửi tới một người hoặc tất cả") { vm.go("admin/notifs") }
        MenuRow("🎟", "Key dùng thử Pro") { vm.go("admin/trial") }
        MenuRow("🪙", "Giá & Coin", "Coin mỗi ngày, giá token, giới hạn") { vm.go("admin/coin") }
        MenuRow("📦", "Gói thanh toán", "Tạo, sửa, xóa gói Pro / Team") { vm.go("admin/plans") }
        MenuRow("💳", "Cổng thanh toán", "Ngân hàng, ví điện tử, crypto, link") { vm.go("admin/methods") }
        MenuRow("🧠", "AI chính", "Model mặc định, key Gemini chính, gói Free / Pro") { vm.go("admin/aimain") }
        MenuRow("🤖", "Model AI", "Bật tắt, giá riêng, nhóm, alias, đồng bộ") { vm.go("admin/models") }
        MenuRow("📦", "Phiên bản ứng dụng", "Tải APK/IPA lên, ép người dùng cập nhật") { vm.go("admin/versions") }
        MenuRow("📝", "Prompt theo model", "Prompt riêng cho từng model, thay sys.txt") { vm.go("admin/prompts") }
        MenuRow("🔐", "Key nhà cung cấp AI") { vm.go("admin/provkeys") }
        MenuRow("🔌", "API Developer", "Cài đặt và key của người dùng") { vm.go("admin/dev") }
        MenuRow("👥", "Team", "Danh sách và giải tán team") { vm.go("admin/teams") }
        MenuRow("⚙️", "Cài đặt khác") { vm.go("admin/settings") }
        MenuRow("📜", "Nhật ký quản trị") { vm.go("admin/audit") }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun AdminUsers(vm: AppViewModel) {
    val st = ScreenCache.adminUsers
    var q by st::q
    var filter by st::filter
    var users by st::users
    var total by st::total
    var page by st::page
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load(p: Int) {
        loading = true
        val r = vm.api.admin("users", jo("q" to q.trim(), "filter" to filter, "page" to p, "per_page" to 20))
        loading = false
        if (r.optBoolean("ok")) {
            val l = r.optJSONArray("users").objs()
            users = if (p == 1) l else users + l
            total = r.optInt("total"); page = p; err = null
        } else err = r.optString("message", "Lỗi tải danh sách")
    }
    LaunchedEffect(q, filter) {
        val k = "$q|$filter"
        if (users.isNotEmpty() && st.loadedKey == k) {
            // quay lại từ trang chi tiết: giữ nguyên danh sách + vị trí, chỉ làm mới ngầm trang đầu (không vòng xoay)
            val r = vm.api.admin("users", jo("q" to q.trim(), "filter" to filter, "page" to 1, "per_page" to 20))
            if (r.optBoolean("ok")) { val l = r.optJSONArray("users").objs(); users = l + users.drop(l.size); total = r.optInt("total") }
            return@LaunchedEffect
        }
        delay(300); load(1); st.loadedKey = k
    }

    Page("Người dùng", vm::back) {
        OutlinedTextField(q, { q = it }, label = { Text("Tìm theo tên hoặc email") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "Tất cả", "pro" to "Pro", "free" to "Free", "banned" to "Bị khóa", "admin" to "Admin", "flagged" to "Gắn cờ").forEach { (k, label) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
            }
        }
        err?.let { Text(it, color = Danger) }
        users.forEach { u ->
            GCard(onClick = { vm.openAdminUser(u.str("username")) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(u.str("username"), 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.str("username"), fontWeight = FontWeight.SemiBold)
                        Text(u.str("email"), color = Muted, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (u.optInt("is_admin") == 1) Tag("ADMIN", Danger)
                        if (u.optInt("is_banned") == 1) Tag("KHÓA", Danger)
                        if (u.optInt("flagged") == 1) Tag("🚩", Warn)
                        Tag(if (u.optInt("is_pro") == 1) "PRO" else "FREE", if (u.optInt("is_pro") == 1) Warn else Muted)
                    }
                }
            }
        }
        if (loading) Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        if (!loading && users.isEmpty() && err == null) Text("Không có người dùng phù hợp", color = Muted)
        if (users.isNotEmpty()) Text("Hiển thị ${users.size} / $total", color = Muted, fontSize = 12.sp)
        if (!loading && users.size < total) GOutlined("Tải thêm", Modifier.fillMaxWidth()) { scope.launch { load(page + 1) } }
    }
}

@Composable
fun AdminUserDetail(vm: AppViewModel) {
    val name = vm.adminTarget
    var dlg by remember { mutableStateOf("") }
    Page(name, vm::back) {
        Remote(id = "a:user", key = name, call = { vm.api.admin("user", jo("target_user" to name)) }) { d, reload ->
            val u = d.optJSONObject("user") ?: JSONObject()
            fun adm(action: String, params: JSONObject = jo("target_user" to name)) = vm.run({ vm.api.admin(action, params) }) { reload() }
            val banned = u.optInt("is_banned") == 1

            GCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(u.str("email"), color = Muted, fontSize = 13.sp)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Tag(if (u.optInt("is_pro") == 1) "PRO" else "FREE", if (u.optInt("is_pro") == 1) Warn else Muted)
                            if (u.optInt("is_admin") == 1) Tag("ADMIN", Danger)
                            if (banned) Tag("BỊ KHÓA", Danger)
                            if (u.optInt("flagged") == 1) Tag("🚩 Gắn cờ", Warn)
                        }
                    }
                }
            }
            GCard {
                KV("Hết hạn Pro", u.str("plan_expire_date").ifEmpty { "—" })
                KV("Coin đã dùng", u.num("coins_used"))
                KV("Token đã dùng", "${u.num("tokens_used")} / ${u.num("tokens_limit")}")
                KV("Số dư ví", u.num("money") + "đ")
                KV("Tổng đã nạp", u.num("total_paid") + "đ")
                KV("Thiết bị đang đăng nhập", d.optInt("devices").toString())
                KV("Đăng ký", u.str("created_at"))
                KV("Đăng nhập gần nhất", u.str("last_login").ifEmpty { "—" })
                KV("Google / Discord", (if (u.optInt("has_google") == 1) "✓" else "✗") + " / " + (if (u.optInt("has_discord") == 1) "✓" else "✗"))
                if (banned) KV("Lý do khóa", u.str("ban_reason"), Danger)
                if (banned && u.str("ban_expires_at").isNotEmpty()) KV("Khóa đến", u.str("ban_expires_at"), Danger)
                if (u.str("flag_note").isNotEmpty()) KV("Ghi chú cờ", u.str("flag_note"), Warn)
            }

            SectionTitle("THAO TÁC")
            val actions = listOf(
                Triple("⭐ Nâng Pro", false, "upgrade"), Triple("⬇ Hạ về Free", false, "downgrade"),
                if (banned) Triple("✅ Mở khóa", false, "unban") else Triple("🚫 Khóa", true, "ban"),
                Triple("♻ Reset token", false, "reset"), Triple("📱 Đăng xuất thiết bị", false, "revoke"),
                Triple("💵 Cộng/trừ ví", false, "money"), Triple("🔔 Gửi thông báo", false, "notif"),
                Triple("🚩 Gắn cờ", false, "flag"), Triple("👁 Xem hội thoại", false, "chat"), Triple("🗑 Xóa tài khoản", true, "delete")
            )
            actions.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, danger, key) -> GOutlined(label, Modifier.weight(1f), danger) { if (key == "unban") adm("unban_user") else dlg = key } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            val orders = d.optJSONArray("orders").objs()
            if (orders.isNotEmpty()) {
                SectionTitle("ĐƠN GẦN ĐÂY")
                orders.forEach { o -> GCard { KV(o.str("code"), o.num("amount") + "đ · " + o.str("status")) } }
            }
            val log = d.optJSONArray("coin_log").objs()
            if (log.isNotEmpty()) {
                SectionTitle("DÙNG COIN GẦN ĐÂY")
                GCard { log.forEach { r -> KV(r.str("model_alias").ifEmpty { r.str("source") } + " · " + r.str("created_at"), "−" + "%.2f".format(r.optDouble("coins", 0.0))) } }
            }

            when (dlg) {
                "upgrade" -> FormDialog("Nâng $name lên Pro", listOf(Field("days", "Số ngày", "30", number = true)), "Nâng cấp", { dlg = "" }) { f ->
                    adm("upgrade_user", jo("target_user" to name, "days" to (f["days"]?.toIntOrNull() ?: 30)))
                }
                "ban" -> FormDialog("Khóa $name", listOf(Field("reason", "Lý do", "Vi phạm điều khoản"), Field("hours", "Thời hạn (giờ, 0 = vĩnh viễn)", "0", number = true)), "Khóa", { dlg = "" }) { f ->
                    val h = f["hours"]?.toIntOrNull() ?: 0
                    adm("ban_user", jo("target_user" to name, "reason" to f["reason"].orEmpty(), "duration_val" to h, "duration_unit" to if (h > 0) "hour" else "permanent"))
                }
                "money" -> FormDialog("Cộng/trừ số dư ví", listOf(Field("delta", "Số tiền (âm để trừ)", number = true), Field("reason", "Lý do")), "Áp dụng", { dlg = "" }) { f ->
                    adm("bu_money", jo("target_user" to name, "delta" to f["delta"].orEmpty().trim(), "reason" to f["reason"].orEmpty()))
                }
                "notif" -> FormDialog("Gửi thông báo cho $name", listOf(Field("title", "Tiêu đề"), Field("body", "Nội dung", multiline = true)), "Gửi", { dlg = "" }) { f ->
                    adm("send_notif", jo("target" to name, "title" to f["title"].orEmpty(), "body" to f["body"].orEmpty()))
                }
                "flag" -> FormDialog("Gắn cờ theo dõi", listOf(Field("note", "Ghi chú (để trống = gỡ cờ)", u.str("flag_note"))), "Lưu", { dlg = "" }) { f ->
                    val note = f["note"].orEmpty().trim()
                    adm("bu_flag", jo("target_user" to name, "flag_on" to (if (note.isEmpty()) 0 else 1), "flag_note" to note))
                }
                "chat" -> FormDialog("Xem hội thoại của $name", listOf(Field("reason", "Lý do (bắt buộc, ≥ 10 ký tự, được ghi nhật ký)", multiline = true)), "Xem", { dlg = "" }) { f ->
                    vm.run({ vm.api.admin("chat_view", jo("target_user" to name, "reason" to f["reason"].orEmpty().trim(), "n" to 100)) }) { r ->
                        vm.openAdminChat(name, r.optJSONArray("messages").objs())
                    }
                }
                "downgrade" -> ConfirmDialog("Hạ $name về Free?", "Gói Pro sẽ bị gỡ ngay.", "Hạ gói", true, { dlg = "" }) { adm("downgrade_user") }
                "reset" -> ConfirmDialog("Reset token đã dùng?", "Đưa số token đã dùng của $name về 0.", "Reset", false, { dlg = "" }) { adm("reset_tokens") }
                "revoke" -> ConfirmDialog("Đăng xuất $name khỏi mọi thiết bị?", "Mọi phiên đăng nhập của người này sẽ bị thu hồi.", "Thu hồi", true, { dlg = "" }) { adm("revoke_sessions") }
                "delete" -> ConfirmDialog("Xóa tài khoản $name?", "Hành động này không thể hoàn tác.", "Xóa vĩnh viễn", true, { dlg = "" }) {
                    vm.run({ vm.api.admin("delete_user", jo("target_user" to name)) }) { vm.back() }
                }
            }
        }
    }
}

@Composable
fun AdminChatView(vm: AppViewModel) {
    Page("Hội thoại: ${vm.adminTarget}", vm::back) {
        GCard { Text("🔒 Lượt xem này đã được ghi vào nhật ký quản trị cùng lý do của bạn.", color = Warn, fontSize = 13.sp) }
        if (vm.adminChatRows.isEmpty()) Text("Người dùng này chưa có hội thoại nào được lưu.", color = Muted)
        vm.adminChatRows.forEach { m ->
            GCard {
                Text("${m.str("model_alias")} · ${m.str("created_at")} · ${m.num("tokens_in")}→${m.num("tokens_out")} token", color = Muted, fontSize = 12.sp)
                Text("👤 " + m.str("prompt"), modifier = Modifier.padding(top = 6.dp))
                Text("🤖 " + m.str("reply"), color = TextMain.copy(alpha = .85f), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
fun AdminNotifs(vm: AppViewModel) {
    var dlg by remember { mutableStateOf("") }
    Page("Thông báo hệ thống", vm::back) {
        Remote(id = "a:notifications", call = { vm.api.admin("notifications") }) { d, reload ->
            GButton("＋  Gửi thông báo mới", Modifier.fillMaxWidth()) { dlg = "send" }
            GOutlined("Xóa toàn bộ thông báo", Modifier.fillMaxWidth(), danger = true) { dlg = "clear" }
            d.optJSONArray("notifications").objs().forEach { n ->
                GCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(n.str("icon").ifEmpty { "🔔" }, fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(n.str("title"), fontWeight = FontWeight.SemiBold)
                            if (n.str("body").isNotEmpty()) Text(n.str("body"), color = Muted, fontSize = 13.sp)
                            Text("→ ${n.str("username")} · ${n.str("created_at")}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        TextButton({ vm.run({ vm.api.admin("del_notif", jo("notif_id" to n.optInt("id"))) }) { reload() } }) { Text("✕", color = Danger) }
                    }
                    TextButton({
                        vm.run({ vm.api.admin("ndel_group", jo("g_title" to n.str("title"), "g_body" to n.str("body"), "g_icon" to n.str("icon"), "g_time" to n.str("created_at").take(16))) }) { reload() }
                    }) { Text("Xóa cho tất cả người nhận (cùng nội dung)", color = Danger, fontSize = 12.sp) }
                }
            }
            if (dlg == "send") FormDialog("Gửi thông báo", listOf(Field("target", "Người nhận (tên đăng nhập hoặc __all__)", "__all__"), Field("title", "Tiêu đề"), Field("body", "Nội dung", multiline = true)), "Gửi", { dlg = "" }) { f ->
                vm.run({ vm.api.admin("send_notif", jo("target" to f["target"].orEmpty().trim(), "title" to f["title"].orEmpty(), "body" to f["body"].orEmpty())) }) { reload() }
            }
            if (dlg == "clear") ConfirmDialog("Xóa toàn bộ thông báo?", "Thông báo của mọi người dùng sẽ bị xóa.", "Xóa hết", true, { dlg = "" }) {
                vm.run({ vm.api.admin("del_all_notif") }) { reload() }
            }
        }
    }
}

@Composable
fun AdminTrial(vm: AppViewModel) {
    var dlg by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf(listOf<String>()) }
    val clip = LocalClipboardManager.current
    Page("Key dùng thử Pro", vm::back) {
        Remote(id = "a:trial_keys", call = { vm.api.admin("trial_keys") }) { d, reload ->
            GButton("＋  Tạo key mới", Modifier.fillMaxWidth()) { dlg = true }
            GOutlined("Xóa các key đã dùng", Modifier.fillMaxWidth()) { vm.run({ vm.api.admin("del_used_trial_keys") }) { reload() } }
            d.optJSONArray("keys").objs().forEach { k ->
                val used = k.optInt("is_used") == 1
                GCard {
                    Text(k.str("key_code"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("${k.optInt("duration_days")} ngày" + (if (k.str("note").isNotEmpty()) " · ${k.str("note")}" else ""), color = Muted, fontSize = 12.sp)
                    if (used) Text("Đã dùng bởi ${k.str("used_by")} lúc ${k.str("used_at")}", color = Good, fontSize = 12.sp)
                    Row {
                        TextButton({ clip.setText(AnnotatedString(k.str("key_code"))); vm.say("Đã sao chép") }) { Text("Sao chép") }
                        TextButton({ vm.run({ vm.api.admin("del_trial_key", jo("id" to k.optInt("id"))) }) { reload() } }) { Text("Xóa", color = Danger) }
                    }
                }
            }
            if (dlg) FormDialog("Tạo key dùng thử", listOf(Field("qty", "Số lượng (1–50)", "1", number = true), Field("days", "Số ngày Pro", "2", number = true), Field("note", "Ghi chú")), "Tạo", { dlg = false }) { f ->
                vm.run({ vm.api.admin("gen_trial_key", jo("qty" to (f["qty"]?.toIntOrNull() ?: 1), "days" to (f["days"]?.toIntOrNull() ?: 2), "note" to f["note"].orEmpty())) }) { r ->
                    made = (0 until (r.optJSONArray("keys")?.length() ?: 0)).map { r.optJSONArray("keys")!!.optString(it) }; reload()
                }
            }
        }
    }
    if (made.isNotEmpty()) AlertDialog(
        onDismissRequest = { made = emptyList() }, title = { Text("Đã tạo ${made.size} key") },
        text = { Column(Modifier.horizontalScroll(rememberScrollState())) { made.forEach { Text(it, fontSize = 13.sp) } } },
        confirmButton = { TextButton({ clip.setText(AnnotatedString(made.joinToString("\n"))); vm.say("Đã sao chép tất cả"); made = emptyList() }) { Text("Sao chép tất cả") } }
    )
}

@Composable
fun AdminProvKeys(vm: AppViewModel) {
    var dlg by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<JSONObject?>(null) }
    Page("Key nhà cung cấp AI", vm::back) {
        Remote(id = "a:provider_keys", call = { vm.api.admin("provider_keys") }) { d, reload ->
            GCard { Text("Key đầy đủ không bao giờ hiển thị trong app, chỉ thấy 4 ký tự cuối.", color = Muted, fontSize = 13.sp) }
            GButton("＋  Thêm key", Modifier.fillMaxWidth()) { dlg = true }
            d.optJSONArray("keys").objs().forEach { k ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${k.str("provider")} · ${k.str("label").ifEmpty { "không nhãn" }}", fontWeight = FontWeight.SemiBold)
                            Text(k.str("key_hint"), color = Accent, fontSize = 13.sp)
                            Text("${k.num("usage_count")} lượt · ${k.num("fail_count")} lỗi", color = Muted, fontSize = 12.sp)
                            if (k.str("last_error").isNotEmpty()) Text(k.str("last_error"), color = Danger, fontSize = 12.sp)
                            if (k.str("cooldown_until").isNotEmpty()) Text("Tạm nghỉ đến ${k.str("cooldown_until")}", color = Warn, fontSize = 12.sp)
                        }
                        Switch(k.optInt("is_active") == 1, { vm.run({ vm.api.admin("ai_toggle_key", jo("id" to k.optInt("id"))) }) { reload() } })
                    }
                    TextButton({ del = k }) { Text("Xóa key", color = Danger) }
                }
            }
            if (dlg) FormDialog("Thêm key nhà cung cấp", listOf(Field("provider", "Nhà cung cấp (google = Gemini, openai, groq...)"), Field("key_label", "Nhãn"), Field("new_key", "API key", secret = true)), "Thêm", { dlg = false }) { f ->
                vm.run({ vm.api.admin("ai_add_key", JSONObject().also { o -> f.forEach { (k, v) -> o.put(k, v.trim()) } }) }) { reload() }
            }
            del?.let { k -> ConfirmDialog("Xóa key ${k.str("key_hint")}?", "Model dùng nhà cung cấp này có thể ngừng hoạt động nếu hết key.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("ai_del_key", jo("id" to k.optInt("id"))) }) { reload() }
            } }
        }
    }
}

@Composable
fun AdminOrders(vm: AppViewModel) {
    var status by remember { mutableStateOf("pending") }
    var approve by remember { mutableStateOf<JSONObject?>(null) }
    var reject by remember { mutableStateOf<JSONObject?>(null) }
    Page("Đơn thanh toán", vm::back) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("pending" to "Chờ duyệt", "paid" to "Đã thanh toán", "rejected" to "Từ chối", "expired" to "Hết hạn", "cancelled" to "Đã hủy", "" to "Tất cả").forEach { (k, label) ->
                FilterChip(selected = status == k, onClick = { status = k }, label = { Text(label) })
            }
        }
        Remote(id = "a:orders", key = status, call = { vm.api.admin("orders", jo("status" to status)) }) { d, reload ->
            val rows = d.optJSONArray("orders").objs()
            if (rows.isEmpty()) Text("Không có đơn nào", color = Muted)
            rows.forEach { o ->
                GCard {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(o.str("code"), fontWeight = FontWeight.SemiBold)
                            Text("${o.str("username")} · ${o.str("kind")}", color = Muted, fontSize = 12.sp)
                            Text(o.str("created_at"), color = Muted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(o.num("amount") + "đ", fontWeight = FontWeight.Bold)
                            Tag(o.str("status"), when (o.str("status")) { "paid" -> Good; "pending" -> Warn; else -> Muted })
                        }
                    }
                    if (o.str("user_note").isNotEmpty()) Text("Ghi chú: ${o.str("user_note")}", color = Muted, fontSize = 12.sp)
                    if (o.str("status") == "pending") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        GOutlined("✓ Duyệt", Modifier.weight(1f)) { approve = o }
                        GOutlined("✕ Từ chối", Modifier.weight(1f), danger = true) { reject = o }
                    }
                }
            }
            approve?.let { o -> ConfirmDialog("Duyệt đơn ${o.str("code")}?", "Xác nhận đã nhận ${o.num("amount")}đ. Gói/ví của ${o.str("username")} sẽ được cập nhật.", "Duyệt", false, { approve = null }) {
                vm.run({ vm.api.admin("bo_approve", jo("id" to o.optInt("id"), "paid_amount" to o.optLong("amount"))) }) { reload() }
            } }
            reject?.let { o -> FormDialog("Từ chối đơn ${o.str("code")}", listOf(Field("note", "Lý do")), "Từ chối", { reject = null }) { f ->
                vm.run({ vm.api.admin("bo_reject", jo("id" to o.optInt("id"), "note" to f["note"].orEmpty())) }) { reload() }
            } }
        }
    }
}

@Composable
fun AdminSettings(vm: AppViewModel) {
    Page("Cài đặt", vm::back) {
        Remote(id = "a:settings", call = { vm.api.admin("settings") }) { d, reload ->
            val s = d.optJSONObject("settings") ?: JSONObject()
            GCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cho phép đăng ký trên app", fontWeight = FontWeight.SemiBold)
                        Text("Tắt khi bị tấn công tạo tài khoản hàng loạt", color = Muted, fontSize = 12.sp)
                    }
                    Switch(s.str("app_register_open") != "0", { on -> vm.run({ vm.api.admin("set_register_open", jo("open" to (if (on) 1 else 0))) }) { reload() } })
                }
            }
            SectionTitle("THÔNG SỐ HỆ THỐNG (chỉ xem — giá/coin chỉnh ở mục Giá & Coin)")
            GCard {
                val keys = s.keys().asSequence().filter { it != "app_register_open" }.sorted().toList()
                if (keys.isEmpty()) Text("Không có dữ liệu", color = Muted)
                keys.forEach { KV(it, s.str(it)) }
            }
        }
    }
}

@Composable
fun AdminAudit(vm: AppViewModel) {
    Page("Nhật ký quản trị", vm::back) {
        Remote(id = "a:audit", call = { vm.api.admin("audit") }) { d, _ ->
            d.optJSONArray("audit").objs().forEach { a ->
                GCard {
                    Row {
                        Text(a.str("action"), fontWeight = FontWeight.SemiBold, color = Accent, modifier = Modifier.weight(1f))
                        Text(a.str("created_at"), color = Muted, fontSize = 11.sp)
                    }
                    Text("${a.str("admin")}" + (if (a.str("target").isNotEmpty()) " → ${a.str("target")}" else ""), fontSize = 13.sp)
                    if (a.str("detail").isNotEmpty()) Text(a.str("detail"), color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

/** AI chính: model mặc định cho mọi người dùng, key Gemini chính (chỉ đi vào, server mã hóa), model nào thuộc gói Free / Pro. */
@Composable
fun AdminAiMain(vm: AppViewModel) {
    var keyDlg by remember { mutableStateOf(false) }
    var addTier by remember { mutableStateOf("") }   // "" = đóng; "free" / "paid" = đang thêm model Google
    Page("AI chính", vm::back) {
        Remote(id = "a:ai_main", call = { vm.api.admin("ai_main") }) { d, reload ->
            GCard {
                Text("Model chính (mặc định cho mọi người dùng)", color = Muted, fontSize = 12.sp)
                Text(d.str("main_model_name").ifEmpty { "Chưa đặt" }, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Text(d.str("main_model_id"), color = Muted, fontSize = 12.sp)
                Text("Free chỉ dùng model gói FREE. Pro dùng model PRO trước; hết lượt thì tự chuyển sang model FREE dùng chung.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
            GCard {
                Text("Key Gemini chính", color = Muted, fontSize = 12.sp)
                val k = d.optJSONObject("key")
                if (k != null) {
                    Text(k.str("key_hint"), color = Accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    Text("${k.num("usage_count")} lượt · ${k.num("fail_count")} lỗi", color = Muted, fontSize = 12.sp)
                    if (k.str("last_error").isNotEmpty()) Text(k.str("last_error"), color = Danger, fontSize = 12.sp)
                } else Text("Chưa có key chính", color = Warn, modifier = Modifier.padding(top = 4.dp))
                Text("Key được server mã hóa và không bao giờ gửi ngược về app. Lưu key mới sẽ được gọi thử Gemini trước.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GButton("Đổi key", Modifier.weight(1f)) { keyDlg = true }
                    GOutlined("Kiểm tra", Modifier.weight(1f)) { vm.run({ vm.api.admin("ai_main_test") }) { } }
                }
            }
            SectionTitle("MODEL THEO GÓI")
            d.optJSONArray("models").objs().forEach { m ->
                val paid = m.str("tier") == "paid"; val active = m.optBoolean("active"); val main = m.optBoolean("main")
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.str("name"), fontWeight = FontWeight.SemiBold)
                            Text(m.str("provider") + " · " + m.str("model_id"), color = Muted, fontSize = 12.sp)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (main) Tag("CHÍNH", Accent)
                                Tag(if (paid) "PRO" else "FREE", if (paid) Warn else Good)
                            }
                        }
                        Switch(active, { on -> vm.run({ vm.api.admin("ai_main_active", jo("alias" to m.str("alias"), "active" to (if (on) "1" else "0"))) }) { reload() } })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        if (active && !main) TextButton({ vm.run({ vm.api.admin("ai_main_set_model", jo("alias" to m.str("alias"))) }) { reload() } }) { Text("Đặt làm chính") }
                        TextButton({ vm.run({ vm.api.admin("ai_main_tier", jo("alias" to m.str("alias"), "tier" to (if (paid) "free" else "paid"))) }) { reload() } }) { Text(if (paid) "Chuyển sang FREE" else "Chuyển sang PRO") }
                    }
                }
            }
            GOutlined("＋  Thêm Gemini 3.1 Flash Lite (FREE) + 3.5 Flash (PRO)", Modifier.fillMaxWidth()) { vm.run({ vm.api.admin("ai_main_seed") }) { reload() } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GOutlined("＋  Model Google FREE", Modifier.weight(1f)) { addTier = "free" }
                GOutlined("＋  Model Google PRO", Modifier.weight(1f)) { addTier = "paid" }
            }
            if (addTier.isNotEmpty()) FormDialog(
                if (addTier == "paid") "Thêm model Google (PRO)" else "Thêm model Google (FREE)",
                listOf(Field("model_id", "ID model (vd: gemini-4-hydrogen)"), Field("display_name", "Tên hiển thị (tuỳ chọn)")),
                "Thêm", { addTier = "" }
            ) { f ->
                val tier = addTier
                vm.run({ vm.api.admin("ai_add_model", jo("provider" to "google", "model_id" to (f["model_id"] ?: "").trim(), "display_name" to (f["display_name"] ?: "").trim(), "tier" to tier)) }) { reload() }
            }
            if (keyDlg) FormDialog("Đổi key Gemini chính", listOf(Field("api_key", "API key Gemini (AIzaSy… hoặc AQ.…)", secret = true)), "Kiểm tra & lưu", { keyDlg = false }) { f ->
                keyDlg = false
                vm.run({ vm.api.admin("ai_main_set_key", jo("api_key" to (f["api_key"] ?: "").trim())) }) { reload() }
            }
        }
    }
}
