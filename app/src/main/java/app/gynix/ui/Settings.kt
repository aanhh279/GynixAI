package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.jo
import app.gynix.str

private val TABS = listOf(
    Triple("chung", "Chung", GI.Gear), Triple("thongbao", "Thông báo", GI.Bell), Triple("canhan", "Cá nhân", GI.User),
    Triple("ungdung", "Ứng dụng", GI.Monitor), Triple("data", "Dữ liệu", GI.Folder), Triple("baomat", "Bảo mật", GI.Shield), Triple("taikhoan", "Tài khoản", GI.User)
)

/** Cài đặt — cùng 7 tab với modal Cài đặt của web (Chung · Thông báo · Cá nhân · Ứng dụng · Dữ liệu · Bảo mật · Tài khoản). */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    var tab by remember { mutableStateOf(vm.settingsTab) }
    var dlg by remember { mutableStateOf("") }
    val uri = LocalUriHandler.current

    Column(Modifier.fillMaxSize()) {
        TopBar("Cài đặt", vm::back)
        // thanh tab (smodal-sb bản mobile: icon trên, chữ dưới)
        Row(Modifier.fillMaxWidth().background(Color(0x40000000)).horizontalScroll(rememberScrollState()).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TABS.forEach { (k, label, icon) ->
                val on = tab == k
                Column(
                    Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Accent.copy(alpha = .14f) else Color.Transparent).clickable { tab = k }.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Ico(icon, 14.dp, if (on) TextMain else Muted)
                    Text(label, fontSize = 10.5.sp, color = if (on) TextMain else Muted, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                "chung" -> {
                    PageTitle("Chung")
                    SRow("Giao diện") {
                        Segmented(listOf("dark" to "Tối", "light" to "Sáng", "hacker" to "Hacker"), ThemeState.key) { vm.setTheme(it) }
                    }
                    SRow("Tự động cuộn xuống", "Cuộn xuống khi có tin nhắn mới.") { Tog(vm.autoScroll) { vm.setAutoScroll(it) } }
                    if (vm.models.size > 1) {
                        SectionTitle("MODEL AI")
                        vm.models.forEach { m ->
                            val on = m.id == vm.model
                            SRow(m.name, if (!m.available) "Cần Pro" else null, onClick = if (m.available) ({ vm.selectModel(m.id) }) else null) {
                                if (on) Ico(GI.Check, 16.dp, Accent, 2.5f)
                            }
                        }
                    }
                }
                "thongbao" -> {
                    PageTitle("Thông báo")
                    SRow("Xem thông báo", if (vm.unread > 0) "${vm.unread} thông báo chưa đọc" else "Không có thông báo mới", onClick = { vm.go("notifs") }) { Ico(GI.ChevRight, 16.dp, Muted) }
                }
                "canhan" -> {
                    PageTitle("Cá nhân hóa")
                    SRow("Gmail liên kết", vm.info?.str("email").orEmpty().ifEmpty { "Chưa có email" }, onClick = { dlg = "email" }) { Text("Đổi Gmail ›", color = Accent, fontSize = 12.sp) }
                    SRow("AI tự tìm web", "AI tự quyết khi nào cần tra cứu internet (tin tức, giá cả, thời tiết, sự kiện mới...) — không cần bấm nút.") { Tog(vm.autoWeb) { vm.toggleAutoWeb() } }
                    SRow("Luôn tìm web", "Bật nút Web trong ô nhập: mọi câu hỏi đều tra cứu internet trước khi trả lời.") { Tog(vm.webSearch) { vm.toggleWeb() } }
                }
                "ungdung" -> {
                    PageTitle("Ứng dụng")
                    SRow("Phiên bản", "GynixA.I Android") { Text("v${appVersion()}", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    SRow("Hiển thị thời gian tin nhắn") { Tog(vm.showTime) { vm.setShowTime(it) } }
                    SRow("Số tin nhắn context", "Số tin nhắn truyền vào mỗi lần gọi AI.") {
                        Segmented(listOf("20" to "20", "30" to "30", "50" to "50"), vm.ctxCount.toString()) { vm.setCtx(it.toInt()) }
                    }
                    SRow("Ứng dụng Windows", "Tải GynixA.I cho Windows để có trải nghiệm tốt hơn.", onClick = { uri.openUri("https://gromapp.x10.mx/free/download") }) { Ico(GI.Download, 16.dp, Color(0xFF5AA3E8)) }
                }
                "data" -> {
                    PageTitle("Kiểm soát dữ liệu")
                    SRow("Đoạn chat đã lưu trữ", "Tải lại danh sách từ server.", onClick = { vm.reloadConvs(); vm.say("Đang đồng bộ đoạn chat...") }) { Text("Đồng bộ", color = Accent, fontSize = 12.sp) }
                    SRow("Xóa tất cả đoạn chat", "Xóa vĩnh viễn toàn bộ lịch sử trò chuyện.", onClick = { dlg = "delall" }) { Text("Xóa tất cả", color = Danger, fontSize = 12.sp) }
                }
                "baomat" -> {
                    PageTitle("Bảo mật")
                    SRow("Mật khẩu", "Thay đổi mật khẩu đăng nhập.", onClick = { dlg = "pw" }) { Text("Đổi mật khẩu ›", color = Accent, fontSize = 12.sp) }
                    SRow("Đăng xuất khỏi thiết bị này", onClick = { vm.logout() }) { Text("Đăng xuất", color = Danger, fontSize = 12.sp) }
                    SRow("Đăng xuất khỏi tất cả thiết bị", "Kết thúc mọi phiên đăng nhập trên tất cả thiết bị.", onClick = { dlg = "all" }) { Text("Đăng xuất tất cả", color = Danger, fontSize = 12.sp) }
                }
                "taikhoan" -> {
                    PageTitle("Tài khoản")
                    MenuRow("👤", "Trang cá nhân", "Ảnh đại diện, coin, gói của bạn") { vm.go("profile") }
                    MenuRow("⭐", if (vm.isPro) "Gói Pro & đơn hàng" else "Nâng cấp Pro & thanh toán", if (vm.isPro) "Gia hạn, nạp tiền, lịch sử đơn" else "Gói, nạp tiền, đơn hàng") { vm.go("upgrade") }
                    MenuRow("🧾", "Lịch sử sử dụng coin") { vm.go("coinlog") }
                    MenuRow("🔑", "API key của tôi", "Dùng GynixA.I trong ứng dụng của bạn") { vm.go("apikeys") }
                    if (!vm.isPro) MenuRow("🎟", "Nhập key Pro") { dlg = "redeem" }
                }
            }
        }
    }

    when (dlg) {
        "delall" -> ConfirmDialog("Xóa tất cả đoạn chat?", "Toàn bộ lịch sử trò chuyện sẽ bị xóa vĩnh viễn trên server.", "Xóa tất cả", true, { dlg = "" }) { vm.deleteAllConvs() }
        "all" -> ConfirmDialog("Đăng xuất mọi thiết bị?", "Bạn sẽ phải đăng nhập lại trên tất cả thiết bị, kể cả thiết bị này.", "Đăng xuất", true, { dlg = "" }) { vm.logoutAll() }
        "pw" -> FormDialog("Đổi mật khẩu", listOf(Field("old", "Mật khẩu hiện tại", secret = true), Field("n1", "Mật khẩu mới (6–72 ký tự)", secret = true), Field("n2", "Nhập lại mật khẩu mới", secret = true)), "Đổi", { dlg = "" }) { f ->
            if (f["n1"] != f["n2"]) vm.say("Mật khẩu nhập lại không khớp")
            else vm.run({ vm.api.user("change_password", jo("old_password" to f["old"].orEmpty(), "new_password" to f["n1"].orEmpty())) })
        }
        "email" -> FormDialog("Đổi Gmail", listOf(Field("email", "Gmail mới", vm.info?.str("email").orEmpty()), Field("pw", "Mật khẩu để xác nhận", secret = true)), "Lưu Gmail mới", { dlg = "" }) { f ->
            vm.run({ vm.api.user("change_email", jo("email" to f["email"].orEmpty().trim(), "password" to f["pw"].orEmpty())) }) { vm.reloadMe() }
        }
        "redeem" -> FormDialog("Nhập key Pro", listOf(Field("key", "GROMGPT-XXXXX-XXXXX-XXXXX-XXXXX")), "Kích hoạt", { dlg = "" }) { f ->
            vm.run({ vm.api.user("redeem_key", jo("key" to f["key"].orEmpty().trim())) }) { vm.reloadMe() }
        }
    }
}

@Composable
private fun PageTitle(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))

/** .srow của web: ô kính mờ bo 16, nhãn + mô tả bên trái, điều khiển bên phải. */
@Composable
private fun SRow(label: String, desc: String? = null, onClick: (() -> Unit)? = null, control: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Glass).border(1.dp, GlassBr, shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (desc != null) Text(desc, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 1.dp))
        }
        Spacer(Modifier.width(10.dp))
        control()
    }
}

@Composable
private fun Tog(on: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        on, onChange,
        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Accent, uncheckedThumbColor = Muted, uncheckedTrackColor = Sf3, uncheckedBorderColor = Br2)
    )
}

@Composable
private fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Sf3).border(1.dp, Br, RoundedCornerShape(10.dp)).padding(2.dp)) {
        options.forEach { (k, label) ->
            val on = k == selected
            Text(
                label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (on) OnAccent else Tx2,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Accent else Color.Transparent).clickable { onSelect(k) }.padding(horizontal = 11.dp, vertical = 6.dp)
            )
        }
    }
}

/** Phiên bản app hiện tại (lấy từ versionName trong app/build.gradle.kts — chỉ cần tăng ở đó mỗi lần nâng cấp). */
@Composable
fun appVersion(): String {
    val c = androidx.compose.ui.platform.LocalContext.current
    return remember { try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" } catch (e: Exception) { "" } }
}
