package app.gynix.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.*
import org.json.JSONObject

/** Gom mọi ô nhập của form thành JSON (cắt khoảng trắng) để gửi đúng tên trường như form web. */
private fun formJson(f: Map<String, String>): JSONObject = JSONObject().also { o -> f.forEach { (k, v) -> o.put(k, v.trim()) } }

// ───────────────────────── Giá & Coin ─────────────────────────
@Composable
fun AdminCoin(vm: AppViewModel) {
    var dlg by remember { mutableStateOf(false) }
    Page("Giá & Coin", vm::back) {
        Remote(id = "a:settings", call = { vm.api.admin("settings") }) { d, reload ->
            val s = d.optJSONObject("settings") ?: JSONObject()
            fun v(k: String, def: String): String = s.str(k).ifEmpty { def }
            GCard {
                Text("Mức hiện tại", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                KV("Coin mỗi ngày — Free", v("coin_daily_free", "20"))
                KV("Coin mỗi ngày — Pro", if (v("coin_daily_pro", "0") == "0") "Không giới hạn" else v("coin_daily_pro", "0"))
                KV("Giá đầu vào", v("coin_in_price", "2.6") + " coin / " + v("coin_in_unit", "100000") + " token")
                KV("Giá đầu ra", v("coin_out_price", "4.75") + " coin / " + v("coin_out_unit", "4000") + " token")
                KV("Tối đa token vào / ra mỗi lượt", v("max_in_tokens", "100000") + " / " + v("max_out_tokens", "4000"))
                KV("Lưu hội thoại chống lạm dụng", v("chat_log_days", "14") + " ngày (0 = tắt)")
                KV("Đơn chờ thanh toán hết hạn sau", v("order_ttl_hours", "24") + " giờ")
            }
            GButton("✏️  Chỉnh sửa giá & coin", Modifier.fillMaxWidth()) { dlg = true }
            GCard { Text("Thay đổi áp dụng ngay cho mọi lượt chat và API tiếp theo. Giá riêng của từng model chỉnh trong mục Model AI.", color = Muted, fontSize = 12.sp) }
            if (dlg) FormDialog(
                "Giá & Coin",
                listOf(
                    Field("coin_daily_free", "Coin mỗi ngày — Free", v("coin_daily_free", "20"), decimal = true),
                    Field("coin_daily_pro", "Coin mỗi ngày — Pro (0 = không giới hạn)", v("coin_daily_pro", "0"), decimal = true),
                    Field("coin_in_price", "Giá đầu vào (coin)", v("coin_in_price", "2.6"), decimal = true),
                    Field("coin_in_unit", "… cho mỗi bao nhiêu token vào", v("coin_in_unit", "100000"), number = true),
                    Field("coin_out_price", "Giá đầu ra (coin)", v("coin_out_price", "4.75"), decimal = true),
                    Field("coin_out_unit", "… cho mỗi bao nhiêu token ra", v("coin_out_unit", "4000"), number = true),
                    Field("max_in_tokens", "Tối đa token vào mỗi lượt", v("max_in_tokens", "100000"), number = true),
                    Field("max_out_tokens", "Tối đa token ra mỗi lượt", v("max_out_tokens", "4000"), number = true),
                    Field("chat_log_days", "Số ngày lưu hội thoại (0–365)", v("chat_log_days", "14"), number = true),
                    Field("order_ttl_hours", "Đơn hết hạn sau (giờ)", v("order_ttl_hours", "24"), number = true)
                ),
                "Lưu", { dlg = false }
            ) { f -> vm.run({ vm.api.admin("bc_save", formJson(f)) }) { reload() } }
        }
    }
}

// ───────────────────────── Gói thanh toán ─────────────────────────
@Composable
fun AdminPlans(vm: AppViewModel) {
    var edit by remember { mutableStateOf<JSONObject?>(null) }   // JSONObject() rỗng = tạo mới
    var del by remember { mutableStateOf<JSONObject?>(null) }
    Page("Gói thanh toán", vm::back) {
        Remote(id = "a:plans", call = { vm.api.admin("plans") }) { d, reload ->
            fun save(p: JSONObject, active: Boolean) = vm.run({
                vm.api.admin("bp_save", jo(
                    "id" to p.optInt("id"), "code" to p.str("code"), "name" to p.str("name"), "kind" to p.str("kind"),
                    "days" to p.optInt("days"), "price_vnd" to p.optLong("price_vnd"), "slots" to p.optInt("slots"),
                    "description" to p.str("description"), "is_active" to (if (active) 1 else 0)
                ))
            }) { reload() }
            GButton("＋  Thêm gói", Modifier.fillMaxWidth()) { edit = JSONObject() }
            val plans = d.optJSONArray("plans").objs()
            if (plans.isEmpty()) Text("Chưa có gói nào", color = Muted)
            plans.forEach { p ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.str("name"), fontWeight = FontWeight.SemiBold)
                            Text("${p.str("code")} · ${if (p.str("kind") == "team") "Team" else "Pro"} · ${p.optInt("days")} ngày" + (if (p.optInt("slots") > 0) " · ${p.optInt("slots")} slot" else ""), color = Muted, fontSize = 12.sp)
                            Text(p.num("price_vnd") + "đ", color = Accent, fontWeight = FontWeight.Bold)
                            if (p.str("description").isNotEmpty()) Text(p.str("description"), color = Muted, fontSize = 12.sp)
                        }
                        Switch(p.optInt("is_active") == 1, { on -> save(p, on) })
                    }
                    Row {
                        TextButton({ edit = p }) { Text("Sửa") }
                        TextButton({ del = p }) { Text("Xóa", color = Danger) }
                    }
                }
            }
            edit?.let { p ->
                val isNew = p.optInt("id") == 0
                FormDialog(
                    if (isNew) "Thêm gói" else "Sửa gói",
                    listOf(
                        Field("code", "Mã gói (a-z, 0-9, _)", p.str("code")),
                        Field("name", "Tên gói", p.str("name")),
                        Field("kind", "Loại: pro hoặc team", p.str("kind").ifEmpty { "pro" }),
                        Field("days", "Số ngày", if (isNew) "30" else p.optInt("days").toString(), number = true),
                        Field("price_vnd", "Giá (VNĐ)", if (isNew) "0" else p.optLong("price_vnd").toString(), number = true),
                        Field("slots", "Số slot (chỉ cho gói team)", p.optInt("slots").toString(), number = true),
                        Field("description", "Mô tả ngắn", p.str("description"))
                    ),
                    "Lưu", { edit = null }
                ) { f ->
                    val o = formJson(f)
                    o.put("id", p.optInt("id")); o.put("is_active", if (isNew) 1 else p.optInt("is_active"))
                    vm.run({ vm.api.admin("bp_save", o) }) { reload() }
                }
            }
            del?.let { p -> ConfirmDialog("Xóa gói ${p.str("name")}?", "Các đơn đã tạo từ gói này vẫn được giữ lại.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("bp_del", jo("id" to p.optInt("id"))) }) { reload() }
            } }
        }
    }
}

// ───────────────────────── Cổng thanh toán ─────────────────────────
@Composable
fun AdminMethods(vm: AppViewModel) {
    var pickKind by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<Pair<String, JSONObject?>?>(null) }   // (loại cổng, cổng đang sửa hoặc null = tạo mới)
    var del by remember { mutableStateOf<JSONObject?>(null) }
    Page("Cổng thanh toán", vm::back) {
        Remote(id = "a:methods", call = { vm.api.admin("methods") }) { d, reload ->
            val kinds = d.optJSONObject("kinds") ?: JSONObject()
            fun kindLabel(k: String): String = kinds.optJSONObject(k)?.str("label").orEmpty().ifEmpty { k }
            GCard { Text("Thông tin bí mật (token webhook…) không bao giờ hiển thị trong app. Khi sửa, để trống ô bí mật = giữ nguyên giá trị cũ.", color = Muted, fontSize = 12.sp) }
            GButton("＋  Thêm cổng thanh toán", Modifier.fillMaxWidth()) { pickKind = true }
            d.optJSONArray("methods").objs().forEach { m ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.str("name"), fontWeight = FontWeight.SemiBold)
                            Text(kindLabel(m.str("kind")) + " · mã " + m.str("code"), color = Muted, fontSize = 12.sp)
                            if (m.str("hint").isNotEmpty()) Text(m.str("hint"), color = Muted, fontSize = 12.sp)
                        }
                        Switch(m.optInt("is_active") == 1, { vm.run({ vm.api.admin("bm_toggle", jo("id" to m.optInt("id"))) }) { reload() } })
                    }
                    Row {
                        TextButton({ form = m.str("kind") to m }) { Text("Sửa") }
                        TextButton({ del = m }) { Text("Xóa", color = Danger) }
                    }
                }
            }
            if (pickKind) AlertDialog(
                onDismissRequest = { pickKind = false }, title = { Text("Chọn loại cổng") },
                text = { Column { kinds.keys().forEach { k -> TextButton({ pickKind = false; form = k to null }) { Text(kindLabel(k)) } } } },
                confirmButton = {}, dismissButton = { TextButton({ pickKind = false }) { Text("Hủy") } }
            )
            form?.let { (kind, m) ->
                val defs = kinds.optJSONObject(kind)?.optJSONArray("fields").objs()
                val cfg = m?.optJSONObject("config") ?: JSONObject()
                val fields = buildList {
                    add(Field("name", "Tên hiển thị", m?.str("name").orEmpty()))
                    if (m == null) add(Field("code", "Mã cổng (a-z, 0-9, _)"))
                    add(Field("hint", "Hướng dẫn hiện cho khách khi thanh toán", m?.str("hint").orEmpty(), multiline = true))
                    add(Field("sort_order", "Thứ tự hiển thị (nhỏ = lên trước)", m?.str("sort_order")?.ifEmpty { "100" } ?: "100", number = true))
                    defs.forEach { f ->
                        val secret = f.optBoolean("secret")
                        add(Field("cfg_" + f.str("key"), f.str("label") + (if (secret && m != null) " — để trống = giữ nguyên" else ""), if (secret) "" else cfg.str(f.str("key")), secret = secret))
                    }
                }
                FormDialog((if (m == null) "Thêm cổng · " else "Sửa cổng · ") + kindLabel(kind), fields, "Lưu", { form = null }) { f ->
                    val o = formJson(f)
                    o.put("kind", kind); o.put("id", m?.optInt("id") ?: 0); o.put("is_active", m?.optInt("is_active") ?: 1)
                    vm.run({ vm.api.admin("bm_save", o) }) { reload() }
                }
            }
            del?.let { m -> ConfirmDialog("Xóa cổng ${m.str("name")}?", "Khách sẽ không thanh toán qua cổng này được nữa.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("bm_del", jo("id" to m.optInt("id"))) }) { reload() }
            } }
        }
    }
}

// ───────────────────────── Model AI (đầy đủ) ─────────────────────────
@Composable
fun AdminModels(vm: AppViewModel) {
    var dlg by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<JSONObject?>(null) }
    Page("Model AI", vm::back) {
        Remote(id = "a:models", call = { vm.api.admin("models") }) { d, reload ->
            GButton("＋  Thêm model", Modifier.fillMaxWidth()) { target = null; dlg = "add" }
            GOutlined("🔄  Đồng bộ danh sách từ OpenRouter", Modifier.fillMaxWidth()) { dlg = "sync" }
            d.optJSONArray("models").objs().forEach { m ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.str("display_name"), fontWeight = FontWeight.SemiBold)
                            Text(m.str("provider") + " · " + m.str("model_id"), color = Muted, fontSize = 12.sp)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Tag(m.str("alias")); Tag(if (m.str("tier") == "paid") "Trả phí" else "Miễn phí", if (m.str("tier") == "paid") Warn else Good)
                            }
                            val pin = m.str("price_in"); val pout = m.str("price_out")
                            Text(if (pin.isEmpty() && pout.isEmpty()) "Giá: dùng giá chung" else "Giá riêng: vào $pin · ra $pout coin", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        Switch(m.optInt("is_active") == 1, { vm.run({ vm.api.admin("ai_toggle_model", jo("id" to m.optInt("id"))) }) { reload() } })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton({ target = m; dlg = "price" }) { Text("Giá riêng") }
                        TextButton({ vm.run({ vm.api.admin("ai_set_tier", jo("id" to m.optInt("id"))) }) { reload() } }) { Text("Đổi nhóm") }
                        TextButton({ target = m; dlg = "alias" }) { Text("Đổi alias") }
                        TextButton({ target = m; dlg = "del" }) { Text("Xóa", color = Danger) }
                    }
                }
            }
            val m = target
            when (dlg) {
                "add" -> FormDialog("Thêm model", listOf(Field("provider", "Nhà cung cấp (openai, gemini, groq…)"), Field("model_id", "ID model"), Field("display_name", "Tên hiển thị"), Field("tier", "Nhóm: free hoặc paid", "free"), Field("alias", "Alias (tùy chọn)")), "Thêm", { dlg = "" }) { f ->
                    vm.run({ vm.api.admin("ai_add_model", formJson(f)) }) { reload() }
                }
                "sync" -> FormDialog("Đồng bộ từ OpenRouter", listOf(Field("sync_scope", "Phạm vi: free (chỉ model miễn phí) hoặc all", "free")), "Đồng bộ", { dlg = "" }) { f ->
                    vm.run({ vm.api.admin("ai_sync_openrouter", formJson(f)) }) { reload() }
                }
                "price" -> if (m != null) FormDialog("Giá riêng · ${m.str("display_name")}", listOf(Field("price_in", "Giá đầu vào (coin) — để trống = giá chung", m.str("price_in"), decimal = true), Field("price_out", "Giá đầu ra (coin) — để trống = giá chung", m.str("price_out"), decimal = true)), "Lưu", { dlg = "" }) { f ->
                    vm.run({ vm.api.admin("bc_model_price", formJson(f).also { it.put("id", m.optInt("id")) }) }) { reload() }
                }
                "alias" -> if (m != null) FormDialog("Đổi alias", listOf(Field("alias", "Alias (a-z, 0-9, . _ -)", m.str("alias"))), "Lưu", { dlg = "" }) { f ->
                    vm.run({ vm.api.admin("ai_set_alias", formJson(f).also { it.put("id", m.optInt("id")) }) }) { reload() }
                }
                "del" -> if (m != null) ConfirmDialog("Xóa model ${m.str("display_name")}?", "Người dùng sẽ không chọn được model này nữa.", "Xóa", true, { dlg = "" }) {
                    vm.run({ vm.api.admin("ai_del_model", jo("id" to m.optInt("id"))) }) { reload() }
                }
            }
        }
    }
}

// ───────────────────────── API Developer ─────────────────────────
@Composable
fun AdminDev(vm: AppViewModel) {
    var dlg by remember { mutableStateOf(false) }
    var limits by remember { mutableStateOf<JSONObject?>(null) }
    var del by remember { mutableStateOf<JSONObject?>(null) }
    Page("API Developer", vm::back) {
        Remote(id = "a:settings", call = { vm.api.admin("settings") }) { d, reload ->
            val s = d.optJSONObject("settings") ?: JSONObject()
            fun v(k: String, def: String): String = s.str(k).ifEmpty { def }
            GCard {
                Text("Cài đặt chung", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                KV("API cho người dùng", if (v("dev_api_enabled", "1") == "1") "Đang bật" else "Đang tắt", if (v("dev_api_enabled", "1") == "1") Good else Warn)
                KV("Model trả phí cần Pro", if (v("paid_requires_pro", "1") == "1") "Có" else "Không")
                KV("Giới hạn/phút — Free / Pro", v("rl_free", "10") + " / " + v("rl_pro", "60"))
                KV("Giới hạn/ngày — Free / Pro", v("daily_free", "200") + " / " + v("daily_pro", "5000"))
                KV("Số key tối đa mỗi người", v("max_keys_per_user", "5"))
            }
            GButton("✏️  Chỉnh cài đặt", Modifier.fillMaxWidth()) { dlg = true }
            if (dlg) FormDialog(
                "Cài đặt API Developer",
                listOf(
                    Field("dev_api_enabled", "Bật API (1 = bật, 0 = tắt)", v("dev_api_enabled", "1"), number = true),
                    Field("paid_requires_pro", "Model trả phí cần Pro (1/0)", v("paid_requires_pro", "1"), number = true),
                    Field("rl_free", "Giới hạn/phút — Free", v("rl_free", "10"), number = true),
                    Field("rl_pro", "Giới hạn/phút — Pro", v("rl_pro", "60"), number = true),
                    Field("daily_free", "Giới hạn/ngày — Free", v("daily_free", "200"), number = true),
                    Field("daily_pro", "Giới hạn/ngày — Pro", v("daily_pro", "5000"), number = true),
                    Field("max_keys_per_user", "Số key tối đa mỗi người", v("max_keys_per_user", "5"), number = true)
                ),
                "Lưu", { dlg = false }
            ) { f -> vm.run({ vm.api.admin("dev_save_settings", formJson(f)) }) { reload() } }
        }
        SectionTitle("KEY CỦA NGƯỜI DÙNG")
        Remote(id = "a:dev_keys", call = { vm.api.admin("dev_keys") }) { d, reload ->
            val keys = d.optJSONArray("keys").objs()
            if (keys.isEmpty()) Text("Chưa có key nào", color = Muted)
            keys.forEach { k ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(k.str("username") + " · " + k.str("name").ifEmpty { "key #" + k.optInt("id") }, fontWeight = FontWeight.SemiBold)
                            Text(k.str("key_prefix") + "…", color = Accent, fontSize = 12.sp)
                            Text("${k.optInt("rate_limit")}/phút · ${k.optInt("daily_limit")}/ngày · ${k.num("requests_total")} lượt · ${k.num("tokens_total")} token", color = Muted, fontSize = 12.sp)
                        }
                        Switch(k.optInt("is_active") == 1, { vm.run({ vm.api.admin("dev_toggle_key", jo("id" to k.optInt("id"))) }) { reload() } })
                    }
                    Row {
                        TextButton({ limits = k }) { Text("Giới hạn") }
                        TextButton({ del = k }) { Text("Xóa", color = Danger) }
                    }
                }
            }
            limits?.let { k -> FormDialog("Giới hạn · ${k.str("username")}", listOf(Field("rate_limit", "Số lượt/phút (1–1000)", k.optInt("rate_limit").toString(), number = true), Field("daily_limit", "Số lượt/ngày (1–1.000.000)", k.optInt("daily_limit").toString(), number = true)), "Lưu", { limits = null }) { f ->
                vm.run({ vm.api.admin("dev_set_limits", formJson(f).also { it.put("id", k.optInt("id")) }) }) { reload() }
            } }
            del?.let { k -> ConfirmDialog("Xóa key của ${k.str("username")}?", "Ứng dụng đang dùng key này sẽ ngừng hoạt động.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("dev_del_key", jo("id" to k.optInt("id"))) }) { reload() }
            } }
        }
    }
}

// ───────────────────────── Team ─────────────────────────
@Composable
fun AdminTeams(vm: AppViewModel) {
    var del by remember { mutableStateOf<JSONObject?>(null) }
    Page("Team", vm::back) {
        Remote(id = "a:teams", call = { vm.api.admin("teams") }) { d, reload ->
            val teams = d.optJSONArray("teams").objs()
            if (teams.isEmpty()) GCard { Text("Chưa có team nào", color = Muted) }
            teams.forEach { t ->
                GCard {
                    Text(t.str("name").ifEmpty { "Team #" + t.optInt("id") }, fontWeight = FontWeight.SemiBold)
                    Text("Chủ: ${t.str("owner")} · ${t.optInt("members")}/${t.optInt("slots")} thành viên", color = Muted, fontSize = 12.sp)
                    Text("Hết hạn: ${t.str("expires_at").ifEmpty { "—" }}", color = Muted, fontSize = 12.sp)
                    TextButton({ del = t }) { Text("Giải tán team", color = Danger) }
                }
            }
            del?.let { t -> ConfirmDialog("Giải tán team ${t.str("name")}?", "Mọi thành viên sẽ bị gỡ quyền được cấp qua team.", "Giải tán", true, { del = null }) {
                vm.run({ vm.api.admin("bt_disband", jo("id" to t.optInt("id"))) }) { reload() }
            } }
        }
    }
}

// ───────────────────────── Prompt riêng theo model ─────────────────────────
/** Mỗi model có thể có prompt riêng (prompt/<tên>.txt trên máy chủ) thay cho sys.txt. Xem / sửa / xóa ngay trong app.
 *  Danh sách model có thể rất dài (đồng bộ OpenRouter ra hàng trăm) nên chỉ tải từng trang nhỏ, có ô tìm và bộ lọc. */
@Composable
fun AdminPrompts(vm: AppViewModel) {
    var edit by remember { mutableStateOf<JSONObject?>(null) }       // model đang sửa
    var loaded by remember { mutableStateOf<String?>(null) }         // nội dung file hiện tại (null = đang tải)
    var del by remember { mutableStateOf<JSONObject?>(null) }
    var qInput by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf("active") }               // active | file | all
    var limit by remember { mutableIntStateOf(40) }
    LaunchedEffect(qInput) { kotlinx.coroutines.delay(400); if (q != qInput.trim()) { q = qInput.trim(); limit = 40 } }
    Page("Prompt theo model", vm::back) {
        GCard {
            Text("Model có prompt riêng thì CHỈ dùng prompt đó (thay sys.txt). Model chưa có thì dùng sys.txt như cũ. Lưu xong có hiệu lực ngay, cả web lẫn app.", color = Muted, fontSize = 12.sp)
            Text("Định dạng giống sys.txt: prompt gửi ===STREAM=== prompt streaming (không có dấu phân cách = dùng chung).", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        GField("Tìm model", qInput, { qInput = it }, "Tên, alias hoặc model_id")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("active" to "Đang bật", "file" to "Có prompt riêng", "all" to "Tất cả").forEach { (k, label) ->
                TextButton({ scope = k; limit = 40 }) { Text(label, color = if (scope == k) Accent else Muted, fontWeight = if (scope == k) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp) }
            }
        }
        Remote(id = "a:prompts", key = "$q|$scope|$limit", call = { vm.api.admin("prompts", jo("q" to q, "scope" to scope, "limit" to limit)) }) { d, reload ->
            if (!d.optBoolean("writable", true)) GCard { Text("⚠️ Máy chủ chưa ghi được thư mục prompt/ — hãy chmod 755/775 cho thư mục này.", color = Warn, fontSize = 13.sp) }
            val items = d.optJSONArray("prompts").objs()
            val total = d.optInt("total")
            Text("Hiện ${items.size} / $total model (tổng ${d.optInt("models_total")} model trong hệ thống)", color = Muted, fontSize = 12.sp)
            if (items.isEmpty()) GCard { Text("Không có model nào khớp bộ lọc.", color = Muted, fontSize = 13.sp) }
            items.forEach { m ->
                val file = m.str("file")
                GCard(onClick = { edit = m; loaded = null }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.str("display_name"), fontWeight = FontWeight.SemiBold)
                            Text(m.str("provider") + " · " + m.str("model_id"), color = Muted, fontSize = 12.sp)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (file.isNotEmpty()) Tag("prompt/$file.txt · " + "%.1f".format(m.optInt("size") / 1024.0) + " KB", Good) else Tag("dùng sys.txt", Muted)
                                if (m.optInt("is_active") != 1) Tag("đang tắt", Warn)
                            }
                        }
                        Text(if (file.isNotEmpty()) "Sửa" else "Tạo", color = Accent, fontWeight = FontWeight.SemiBold)
                    }
                    if (file.isNotEmpty()) TextButton({ del = m }) { Text("Xóa file (về sys.txt)", color = Danger) }
                }
            }
            if (items.size < total) GOutlined("Xem thêm (còn ${total - items.size})", Modifier.fillMaxWidth()) { limit += 40 }
            val cur = edit
            if (cur != null) {
                val name = cur.str("file").ifEmpty { cur.str("canonical") }
                LaunchedEffect(cur) {
                    val r = vm.api.admin("prompt_get", jo("file" to name))
                    loaded = if (r.optBoolean("ok")) r.optString("text") else ""
                }
                val text = loaded
                if (text != null) FormDialog(
                    "Prompt · " + cur.str("display_name") + "  (prompt/$name.txt)",
                    listOf(Field("text", "Nội dung prompt", text, multiline = true)), "Lưu", { edit = null }
                ) { f ->
                    vm.run({ vm.api.admin("prompt_save", jo("file" to name, "text" to (f["text"] ?: ""))) }) { reload() }
                }
            }
            del?.let { m -> ConfirmDialog("Xóa prompt của ${m.str("display_name")}?", "File prompt/${m.str("file")}.txt sẽ bị xóa, model này quay về dùng sys.txt.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("prompt_delete", jo("file" to m.str("file"))) }) { reload() }
            } }
        }
    }
}
