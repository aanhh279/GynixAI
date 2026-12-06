package app.gynix.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Đọc ảnh, cắt vuông, thu về 256px, nén JPEG → data URI (server cho phép tối đa ~300KB). */
private fun avatarDataUri(ctx: Context, uri: Uri): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: error("decode")
    val side = minOf(bmp.width, bmp.height)
    val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    val out = ByteArrayOutputStream()
    Bitmap.createScaledBitmap(sq, 256, 256, true).compress(Bitmap.CompressFormat.JPEG, 85, out)
    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var avatar by remember { mutableStateOf<String?>(null) }
    var dlg by remember { mutableStateOf("") }
    var unread by remember { mutableIntStateOf(0) }
    var team by remember { mutableStateOf<org.json.JSONObject?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshMe()
        val t = vm.api.user("team")
        if (t.optBoolean("ok")) team = t.optJSONObject("team")
        val r = vm.api.user("me", jo("avatar" to true))
        if (r.optBoolean("ok")) avatar = r.str("avatar_url").ifEmpty { null }
        val n = vm.api.user("notifications")
        if (n.optBoolean("ok")) unread = n.optInt("unread")
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val data = withContext(Dispatchers.IO) { avatarDataUri(ctx, uri) }
            if (data == null) vm.say("Không đọc được ảnh này") else {
                val r = vm.api.user("save_avatar", jo("avatar_url" to data))
                vm.say(r.optString("message", "Không lưu được ảnh"))
                if (r.optBoolean("ok")) { avatar = data; vm.setAvatar(data) }
            }
        }
    }

    val i = vm.info
    Page("Trang cá nhân", vm::back) {
        GCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(onClick = { pick.launch("image/*") }, shape = androidx.compose.foundation.shape.CircleShape, color = Bg) { Avatar(vm.username, 92.dp, avatar) }
                TextButton({ pick.launch("image/*") }) { Text("Đổi ảnh đại diện", fontSize = 13.sp) }
                Text(vm.username, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(i?.str("email").orEmpty(), color = Muted)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(if (vm.isPro) "PRO" else "FREE", if (vm.isPro) Warn else Muted)
                    if (vm.isAdmin) Tag("ADMIN", Danger)
                }
                if (vm.isPro && i != null && !i.isNull("days_remaining")) Text("Còn ${i.optInt("days_remaining")} ngày (đến ${i.str("plan_expire_date")})", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }

        val c = i?.optJSONObject("coins")
        if (c != null) GCard {
            Text("🪙 Coin", fontWeight = FontWeight.SemiBold)
            if (c.optBoolean("unlimited")) Text("Không giới hạn", color = Good, modifier = Modifier.padding(top = 6.dp))
            else {
                val used = c.optDouble("tokens_used", 0.0); val limit = c.optDouble("tokens_limit", 0.0)
                LinearProgressIndicator(progress = { if (limit > 0) (used / limit).toFloat().coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), color = Accent, trackColor = PanelHi)
                KV("Đã dùng", "%,.1f / %,.1f".format(used, limit))
                if (!c.isNull("coins_reset_in_sec")) KV("Làm mới sau", fmtSec(c.optLong("coins_reset_in_sec")))
            }
        }

        team?.let { t -> if (t.str("role") != "none") TeamSummaryCard(t) { vm.go("team") } }

        SectionTitle("TÀI KHOẢN")
        MenuRow("🔔", "Thông báo", badge = if (unread > 0) "$unread mới" else null) { vm.go("notifs") }
        if (vm.isPro) MenuRow("⭐", "Gói Pro & đơn hàng", "Gia hạn, nạp tiền, lịch sử đơn") { vm.go("upgrade") }
        else {
            MenuRow("⭐", "Nâng cấp Pro & thanh toán", "Gói, nạp tiền, đơn hàng") { vm.go("upgrade") }
            MenuRow("🎟", "Nhập key Pro") { dlg = "redeem" }   // tài khoản Pro không cần nhập key nữa
        }
        MenuRow("🤝", "Team One Bro", "Thành viên, slot, hạn team") { vm.go("team") }
        MenuRow("🧾", "Lịch sử sử dụng coin") { vm.go("coinlog") }
        SectionTitle("NÂNG CAO")
        MenuRow("🔑", "API key của tôi", "Dùng GynixA.I trong ứng dụng của bạn") { vm.go("apikeys") }
        MenuRow("🔒", "Bảo mật", "Mật khẩu, email, thiết bị đăng nhập") { vm.go("security") }
        if (vm.isAdmin) MenuRow("🛠", "Quản trị hệ thống", "Người dùng, thanh toán, model, nhật ký") { vm.go("admin") }
        GOutlined("Đăng xuất", Modifier.fillMaxWidth(), danger = true) { vm.logout() }
        Spacer(Modifier.height(16.dp))
    }

    if (dlg == "redeem") FormDialog("Nhập key Pro", listOf(Field("key", "GROMGPT-XXXXX-XXXXX-XXXXX-XXXXX")), "Kích hoạt", { dlg = "" }) { f ->
        vm.run({ vm.api.user("redeem_key", jo("key" to f["key"].orEmpty().trim())) }) { vm.reloadMe() }
    }
}

@Composable
fun NotificationsScreen(vm: AppViewModel) {
    Page("Thông báo", vm::back) {
        Remote(id = "u:notifications", call = { vm.api.user("notifications") }) { d, reload ->
            val rows = d.optJSONArray("notifications").objs()
            if (rows.isEmpty()) GCard { Text("Chưa có thông báo nào", color = Muted) }
            else {
                if (d.optInt("unread") > 0) GOutlined("Đánh dấu đã đọc tất cả", Modifier.fillMaxWidth()) { vm.run({ vm.api.user("mark_read") }) { vm.setUnread(0); reload() } }
                rows.forEach { n ->
                    GCard {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(n.str("icon").ifEmpty { "🔔" }, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(n.str("title"), fontWeight = FontWeight.SemiBold)
                                if (n.str("body").isNotEmpty()) Box(Modifier.padding(top = 4.dp)) { RichText(tidyBody(n.str("body")), TextMain.copy(alpha = .85f)) }
                                Text(n.str("created_at"), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                            if (n.optInt("is_read") == 0) Tag("Mới", Good)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ApiKeysScreen(vm: AppViewModel) {
    var dlg by remember { mutableStateOf("") }
    var newKey by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<org.json.JSONObject?>(null) }
    val clip = LocalClipboardManager.current
    Page("API key của tôi", vm::back) {
        Remote(id = "u:api_keys", call = { vm.api.user("api_keys") }) { d, reload ->
            GCard {
                Text("Gọi GynixA.I từ code của bạn (chuẩn OpenAI):", color = Muted, fontSize = 13.sp)
                Text("$SERVER/api/v1/chat/completions", fontSize = 13.sp, color = Accent, modifier = Modifier.padding(top = 4.dp))
                Text("Header: Authorization: Bearer <key>", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (!d.optBoolean("enabled", true)) GCard { Text("API đang được quản trị viên tạm tắt.", color = Warn) }
            GButton("＋  Tạo API key mới", Modifier.fillMaxWidth(), enabled = d.optBoolean("enabled", true)) { dlg = "create" }
            d.optJSONArray("keys").objs().forEach { k ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(k.str("name").ifEmpty { "Key #${k.optInt("id")}" }, fontWeight = FontWeight.SemiBold)
                            Text(k.str("key_hint"), color = Accent, fontSize = 13.sp)
                        }
                        Switch(k.optInt("is_active") == 1, { vm.run({ vm.api.user("api_key_toggle", jo("id" to k.optInt("id"))) }) { reload() } })
                    }
                    Text("${k.num("requests_total")} lượt · ${k.num("tokens_total")} token", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    if (k.str("last_used").isNotEmpty()) Text("Dùng gần nhất: ${k.str("last_used")}", color = Muted, fontSize = 12.sp)
                    TextButton({ del = k }) { Text("Xóa key", color = Danger) }
                }
            }
            if (dlg == "create") FormDialog("Tên key", listOf(Field("name", "Ví dụ: Ứng dụng của tôi")), "Tạo", { dlg = "" }) { f ->
                vm.run({ vm.api.user("api_key_create", jo("name" to f["name"].orEmpty())) }) { r -> newKey = r.str("api_key"); reload() }
            }
            del?.let { k ->
                ConfirmDialog("Xóa API key?", "Ứng dụng đang dùng key này sẽ ngừng hoạt động.", "Xóa", true, { del = null }) {
                    vm.run({ vm.api.user("api_key_delete", jo("id" to k.optInt("id"))) }) { reload() }
                }
            }
        }
    }
    if (newKey.isNotEmpty()) AlertDialog(
        onDismissRequest = { newKey = "" }, title = { Text("Đã tạo API key") },
        text = { Column { Text("Hãy lưu lại ngay, key đầy đủ chỉ hiện một lần:", color = Muted); Text(newKey, color = Accent, modifier = Modifier.padding(top = 8.dp)) } },
        confirmButton = { TextButton({ clip.setText(AnnotatedString(newKey)); vm.say("Đã sao chép"); newKey = "" }) { Text("Sao chép & đóng") } }
    )
}

private fun money(v: Any?): String = "%,d".format((v as? Number)?.toLong() ?: v.toString().toLongOrNull() ?: 0L) + "đ"

@Composable
fun UpgradeScreen(vm: AppViewModel) {
    var data by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf<org.json.JSONObject?>(null) }   // yêu cầu đang chờ chọn cổng thanh toán
    var askAmount by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    var order by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var ordersTick by remember { mutableIntStateOf(0) }
    val uri = LocalUriHandler.current

    LaunchedEffect(Unit) {
        val r = vm.api.user("plans")
        if (r.optBoolean("ok")) data = r else err = r.optString("message", "Không tải được danh sách gói")
    }
    val methods = data?.optJSONArray("methods").objs()
    val plans = data?.optJSONArray("plans").objs()
    val card = data?.optJSONObject("card")

    fun place(req: org.json.JSONObject, m: org.json.JSONObject) {
        req.put("method_id", m.optInt("id"))
        choosing = null
        vm.run({ vm.api.user("order_create", req) }) { r -> order = r; ordersTick++ }
    }
    fun start(req: org.json.JSONObject) { if (methods.size == 1) place(req, methods[0]) else choosing = req }

    Page("Nâng cấp & thanh toán", vm::back) {
        err?.let { GCard { Text(it, color = Danger) } }
        if (data == null && err == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        if (data != null && methods.isEmpty()) GCard { Text("Hiện chưa có cổng thanh toán nào đang mở.", color = Warn) }
        plans.forEach { p ->
            GCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.str("name"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        if (p.optInt("days") > 0) Text("${p.optInt("days")} ngày", color = Muted, fontSize = 13.sp)
                    }
                    Text(money(p.opt("price_vnd")), color = Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                if (p.str("description").isNotEmpty()) Text(p.str("description"), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                GButton("Mua gói này", Modifier.fillMaxWidth().padding(top = 10.dp), enabled = methods.isNotEmpty()) {
                    start(jo("kind" to "plan", "plan_id" to p.optInt("id")))
                }
            }
        }
        if (data != null && methods.isNotEmpty()) GOutlined("＋ Nạp tiền vào ví", Modifier.fillMaxWidth()) { askAmount = true }
        if (card != null) GOutlined("💳 Nạp bằng thẻ cào", Modifier.fillMaxWidth()) { showCard = true }
        SectionTitle("ĐƠN HÀNG GẦN ĐÂY")
        Remote(id = "u:orders", key = ordersTick, call = { vm.api.user("orders") }) { d, reload ->
            val rows = d.optJSONArray("orders").objs()
            if (rows.isEmpty()) Text("Chưa có đơn nào", color = Muted, modifier = Modifier.padding(4.dp))
            rows.forEach { o ->
                val st = o.str("status")
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(o.str("code"), fontWeight = FontWeight.SemiBold); Text(o.str("created_at"), color = Muted, fontSize = 12.sp) }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(o.opt("amount")), fontWeight = FontWeight.SemiBold)
                            Tag(when (st) { "paid" -> "Đã thanh toán"; "pending" -> "Chờ thanh toán"; "rejected" -> "Bị từ chối"; "expired" -> "Hết hạn"; else -> "Đã hủy" },
                                when (st) { "paid" -> Good; "pending" -> Warn; else -> Muted })
                        }
                    }
                    if (st == "pending") TextButton({ vm.run({ vm.api.user("order_cancel", jo("code" to o.str("code"))) }) { reload() } }) { Text("Hủy đơn", color = Danger) }
                }
            }
        }
    }

    if (askAmount) FormDialog("Nạp tiền vào ví", listOf(Field("amount", "Số tiền (VNĐ)", number = true)), "Tiếp tục", { askAmount = false }) { f ->
        val amt = f["amount"].orEmpty().filter { it.isDigit() }
        if (amt.isEmpty()) vm.say("Nhập số tiền") else start(jo("kind" to "topup", "amount" to amt))
    }
    if (showCard && card != null) CardTopupDialog(vm, card) { done -> showCard = false; if (done) ordersTick++ }
    choosing?.let { req ->
        if (methods.size > 1) AlertDialog(
            onDismissRequest = { choosing = null }, title = { Text("Chọn cách thanh toán") },
            text = { Column { methods.forEach { m -> TextButton({ place(req, m) }) { Text(m.str("name")) } } } },
            confirmButton = {}, dismissButton = { TextButton({ choosing = null }) { Text("Hủy") } }
        )
    }
    order?.let { r ->
        val o = r.optJSONObject("order"); val info = r.optJSONObject("pay_info")
        AlertDialog(
            onDismissRequest = { order = null }, title = { Text("Đơn ${o?.str("code").orEmpty()} · ${money(o?.opt("amount"))}") },
            text = {
                Column {
                    Text("Hoàn tất thanh toán theo thông tin sau. Chạm vào một dòng để sao chép.", color = Muted, fontSize = 13.sp)
                    val lines = info?.optJSONArray("lines")
                    for (i in 0 until (lines?.length() ?: 0)) {
                        val ln = lines?.optJSONArray(i) ?: continue
                        val v = ln.optString(1)
                        if (v.isNotBlank()) Box(Modifier.clickableNoRipple { clip.setText(androidx.compose.ui.text.AnnotatedString(v)); vm.say("Đã sao chép") }) { KV(ln.optString(0), v) }
                    }
                    info?.optString("qr").orEmpty().takeIf { it.startsWith("https://") }?.let { RemoteImage(it, Modifier.fillMaxWidth().padding(top = 8.dp)) }
                    info?.optString("link").orEmpty().takeIf { it.startsWith("http") }?.let { l -> TextButton({ uri.openUri(l) }) { Text("Mở trang thanh toán") } }
                }
            },
            confirmButton = { TextButton({ order = null }) { Text("Đã hiểu") } }
        )
    }
}

@Composable
fun CoinLogScreen(vm: AppViewModel) {
    Page("Lịch sử coin", vm::back) {
        Remote(id = "u:coins_log", call = { vm.api.user("coins_log", jo("limit" to 60)) }) { d, _ ->
            val rows = d.optJSONArray("log").objs()
            if (rows.isEmpty()) GCard { Text("Chưa có lượt sử dụng nào", color = Muted) }
            rows.forEach { r ->
                GCard {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(r.str("model_alias").ifEmpty { r.str("source") }, fontWeight = FontWeight.Medium)
                            Text("${r.num("tokens_in")} vào · ${r.num("tokens_out")} ra", color = Muted, fontSize = 12.sp)
                            Text(r.str("created_at"), color = Muted, fontSize = 12.sp)
                        }
                        Text("−${"%.2f".format(r.optDouble("coins", 0.0))}", color = Warn, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun SecurityScreen(vm: AppViewModel) {
    var dlg by remember { mutableStateOf("") }
    Page("Bảo mật", vm::back) {
        MenuRow("🔑", "Đổi mật khẩu") { dlg = "pw" }
        MenuRow("✉️", "Đổi email", vm.info?.str("email")) { dlg = "email" }
        MenuRow("📱", "Đăng xuất khỏi mọi thiết bị", "Thu hồi mọi phiên đăng nhập") { dlg = "all" }
    }
    when (dlg) {
        "pw" -> FormDialog("Đổi mật khẩu", listOf(Field("old", "Mật khẩu hiện tại", secret = true), Field("n1", "Mật khẩu mới (6–72 ký tự)", secret = true), Field("n2", "Nhập lại mật khẩu mới", secret = true)), "Đổi", { dlg = "" }) { f ->
            if (f["n1"] != f["n2"]) vm.say("Mật khẩu nhập lại không khớp")
            else vm.run({ vm.api.user("change_password", jo("old_password" to f["old"].orEmpty(), "new_password" to f["n1"].orEmpty())) })
        }
        "email" -> FormDialog("Đổi email", listOf(Field("email", "Email mới", vm.info?.str("email").orEmpty()), Field("pw", "Mật khẩu để xác nhận", secret = true)), "Đổi", { dlg = "" }) { f ->
            vm.run({ vm.api.user("change_email", jo("email" to f["email"].orEmpty().trim(), "password" to f["pw"].orEmpty())) }) { vm.reloadMe() }
        }
        "all" -> ConfirmDialog("Đăng xuất mọi thiết bị?", "Bạn sẽ phải đăng nhập lại trên tất cả thiết bị, kể cả thiết bị này.", "Đăng xuất", true, { dlg = "" }) { vm.logoutAll() }
    }
}

/** Thông báo cũ có thể bị mất xuống dòng: tự tách tiêu đề (**1. ...**) và gạch đầu dòng (- ...) để Markdown hiển thị đúng. */
private fun tidyBody(s: String): String {
    val t = s.replace("\r", "")
    if (t.contains('\n')) return t
    return t.replace(Regex("(?<![\\p{So}\\p{Sk}\\uFE0F])\\s+(?=(?:[\\p{So}\\p{Sk}\\uFE0F]+\\s*)?\\*\\*(?:[IVX]+|\\d+)[.)]\\s)"), "\n\n")
        .replace(Regex("\\s+-\\s+(?=\\S)"), "\n- ")
}


/** Thẻ tóm tắt Team One Bro ở Trang cá nhân: chủ team thấy % slot đã dùng, thành viên thấy hạn team. */
@Composable
fun TeamSummaryCard(t: org.json.JSONObject, onClick: () -> Unit) {
    GCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🤝 Team One Bro", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Tag(if (t.str("role") == "owner") "CHỦ TEAM" else "THÀNH VIÊN", Warn)
        }
        if (t.str("role") == "owner") {
            val pct = t.optInt("percent")
            LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), color = Warn, trackColor = PanelHi)
            KV("Thành viên", "${t.optInt("used")}/${t.optInt("slots")} ($pct%)")
        }
        KV("Còn lại", if (t.optBoolean("alive")) "${t.optInt("days_left")} ngày (đến ${t.str("expires_at")})" else "Đã hết hạn", if (t.optBoolean("alive")) TextMain else Danger)
    }
}

@Composable
fun TeamScreen(vm: AppViewModel) {
    var del by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var leave by remember { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    Page("Team One Bro", vm::back) {
        Remote(id = "u:team", call = { vm.api.user("team") }) { d, reload ->
            val t = d.optJSONObject("team") ?: org.json.JSONObject().put("role", "none")
            when (t.str("role")) {
                "owner" -> {
                    val alive = t.optBoolean("alive")
                    val pct = t.optInt("percent")
                    GCard {
                        Text(t.str("name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), color = Warn, trackColor = PanelHi)
                        KV("Slot đã dùng", "${t.optInt("used")}/${t.optInt("slots")} ($pct%)")
                        KV("Slot còn trống", (t.optInt("slots") - t.optInt("used")).coerceAtLeast(0).toString())
                        KV("Hết hạn", t.str("expires_at") + if (alive) "  ·  còn ${t.optInt("days_left")} ngày" else "  ·  đã hết hạn", if (alive) TextMain else Danger)
                    }
                    val inv = t.optJSONObject("invite")
                    SectionTitle("LINK MỜI")
                    GCard {
                        if (inv != null) {
                            Text(inv.str("url"), color = Accent, fontSize = 13.sp)
                            Text("Hết hạn ${inv.str("expires_at")} · ai mở link và bấm \"Tham gia\" sẽ vào team", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GButton("Sao chép", Modifier.weight(1f)) { clip.setText(AnnotatedString(inv.str("url"))); vm.say("Đã sao chép link mời") }
                                GOutlined("Chia sẻ", Modifier.weight(1f)) {
                                    val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, "Vào Team One Bro của mình để dùng Pro: " + inv.str("url"))
                                    }
                                    ctx.startActivity(android.content.Intent.createChooser(i, "Chia sẻ link mời").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                TextButton({ vm.run({ vm.api.user("team_invite") }) { reload() } }) { Text("Tạo link mới") }
                                TextButton({ vm.run({ vm.api.user("team_invite_revoke") }) { reload() } }) { Text("Thu hồi", color = Danger) }
                            }
                        } else {
                            Text("Tạo link rồi gửi cho bạn bè — ai mở link và bấm \"Tham gia\" sẽ được cấp Pro đến hết hạn team (link dùng được 7 ngày, tối đa ${t.optInt("slots")} thành viên).", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
                            GButton("＋  Tạo link mời", Modifier.fillMaxWidth(), enabled = alive) { vm.run({ vm.api.user("team_invite") }) { reload() } }
                        }
                    }
                    SectionTitle("THÀNH VIÊN")
                    val mem = t.optJSONArray("members").objs()
                    if (mem.isEmpty()) GCard { Text("Chưa có thành viên nào", color = Muted) }
                    mem.forEach { m ->
                        GCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.str("username"), fontWeight = FontWeight.SemiBold)
                                    if (m.str("plan_expire_date").isNotEmpty()) Text("Pro đến ${m.str("plan_expire_date")}", color = Muted, fontSize = 12.sp)
                                }
                                TextButton({ del = m }) { Text("Xóa", color = Danger) }
                            }
                        }
                    }
                    Text("Gia hạn team bằng cách mua lại gói Team ở mục Nâng cấp Pro & thanh toán — hạn mới áp dụng cho mọi thành viên.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(4.dp))
                    del?.let { m ->
                        ConfirmDialog("Xóa ${m.str("username")} khỏi team?", "Quyền Pro do team cấp cho người này sẽ bị thu hồi.", "Xóa", true, { del = null }) {
                            vm.run({ vm.api.user("team_remove", jo("member_id" to m.optInt("user_id"))) }) { reload() }
                        }
                    }
                }
                "member" -> {
                    GCard {
                        Text(t.str("name"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        KV("Chủ team", t.str("owner"))
                        KV("Pro đến", t.str("expires_at") + if (t.optBoolean("alive")) "  ·  còn ${t.optInt("days_left")} ngày" else "")
                    }
                    GOutlined("Rời team", Modifier.fillMaxWidth(), danger = true) { leave = true }
                    if (leave) ConfirmDialog("Rời team?", "Quyền Pro do team cấp sẽ bị thu hồi.", "Rời team", true, { leave = false }) {
                        vm.run({ vm.api.user("team_leave") }) { vm.reloadMe(); vm.back() }
                    }
                }
                else -> {
                    GCard {
                        Text("Team One Bro", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Chia sẻ Pro có thời hạn cho bạn bè: bạn là chủ team, gửi link mời và tất cả cùng dùng Pro đến hết hạn của team.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    GButton("Mua gói Team", Modifier.fillMaxWidth()) { vm.go("upgrade") }
                }
            }
        }
    }
}
