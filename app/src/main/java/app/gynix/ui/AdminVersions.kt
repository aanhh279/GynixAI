package app.gynix.ui

import app.gynix.objs
import app.gynix.str

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.jo
import org.json.JSONObject

/**
 * Admin → Phiên bản ứng dụng: tải APK (Android) / IPA hoặc link cửa hàng (iOS) lên. Bản có mã phiên bản CAO NHẤT tự thành "mới nhất":
 * người dùng nền tảng đó bị khóa màn hình và tự cập nhật sau 3 phút. APK chỉ áp cho Android, iOS tách riêng.
 */
@Composable
fun AdminVersions(vm: AppViewModel) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf("android") }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var showUrl by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<JSONObject?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) picked = u }

    Page("Phiên bản ứng dụng", vm::back) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("android" to "🤖 Android (APK)", "ios" to "🍎 iOS").forEach { (k, label) ->
                TextButton({ tab = k }) { Text(label, color = if (tab == k) Accent else Muted, fontWeight = if (tab == k) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        Remote(id = "a:app_versions", key = tab, call = { vm.api.admin("app_versions", jo("platform" to tab)) }) { d, reload ->
            GCard {
                Text(
                    "Tải lên bản mới → bản có mã phiên bản cao nhất tự thành MỚI NHẤT. Người dùng " + (if (tab == "android") "Android" else "iOS") +
                        " sẽ bị khóa màn hình ngay, sau 3 phút không cập nhật thì app tự cập nhật. " + (if (tab == "android") "APK không áp cho iOS." else "Bản iOS không áp cho Android."),
                    color = Muted, fontSize = 12.sp
                )
                if (tab == "android") Text("Mã phiên bản (versionCode) của APK phải LỚN HƠN bản đang là mới nhất. Máy chủ tự đọc mã/tên/gói từ APK và chỉ nhận gói ${d.optString("package")}.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (!d.optBoolean("writable", true)) GCard { Text("⚠️ Máy chủ chưa ghi được thư mục app/releases — hãy chmod 755/775 cho thư mục này.", color = Warn, fontSize = 13.sp) }
            if (tab == "android" && !d.optBoolean("can_read_apk", true)) GCard { Text("ℹ️ Máy chủ thiếu ZipArchive nên không tự đọc được phiên bản trong APK — bạn sẽ phải nhập tên và mã phiên bản khi tải lên.", color = Warn, fontSize = 12.5.sp) }
            GButton(if (tab == "android") "⬆ Tải lên APK mới" else "⬆ Tải lên IPA mới", Modifier.fillMaxWidth()) { picker.launch(arrayOf("*/*")) }
            if (tab == "ios") GOutlined("＋ Thêm link App Store / TestFlight", Modifier.fillMaxWidth()) { showUrl = true }

            val list = d.optJSONArray("versions").objs()
            SectionTitle("CÁC PHIÊN BẢN ĐÃ TẢI LÊN")
            if (list.isEmpty()) GCard { Text("Chưa có bản nào cho " + (if (tab == "android") "Android" else "iOS") + ".", color = Muted, fontSize = 13.sp) }
            list.forEach { v ->
                GCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(v.str("version_name") + "  (mã " + v.optInt("version_code") + ")", fontWeight = FontWeight.SemiBold)
                            Text(
                                (if (v.optLong("file_size") > 0) "%.1f MB".format(v.optLong("file_size") / 1048576.0) + " · " else "") +
                                    v.optInt("downloads") + " lượt tải · " + v.str("uploaded_by") + " · " + v.str("created_at"),
                                color = Muted, fontSize = 12.sp
                            )
                        }
                        if (v.optInt("is_latest") == 1) Tag("MỚI NHẤT", Good)
                    }
                    if (v.str("notes").isNotBlank()) Text(v.str("notes"), color = Tx2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp))
                    if (v.str("store_url").isNotBlank()) Text(v.str("store_url"), color = Accent, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    if (v.optInt("has_file") == 0 && v.str("store_url").isBlank()) Text("(tệp đã được dọn để tiết kiệm dung lượng)", color = Muted, fontSize = 11.5.sp)
                    TextButton({ del = v }) { Text("Xóa", color = Danger) }
                }
            }

            // ── hộp thoại tải lên ──
            val uri = picked
            if (uri != null) {
                val info = remember(uri) {
                    var n = "tệp"; var sz = 0L
                    runCatching { ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (c.moveToFirst()) { if (ni >= 0) n = c.getString(ni) ?: n; if (si >= 0) sz = c.getLong(si) }
                    } }
                    n to sz
                }
                var vName by remember(uri) { mutableStateOf("") }
                var vCode by remember(uri) { mutableStateOf("") }
                var notes by remember(uri) { mutableStateOf("") }
                val needManual = tab == "ios" || !d.optBoolean("can_read_apk", true)
                val extOk = info.first.lowercase().endsWith(if (tab == "android") ".apk" else ".ipa")
                AlertDialog(
                    onDismissRequest = { if (!vm.uploading) picked = null },
                    title = { Text("Tải lên bản mới") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(info.first + "  ·  %.1f MB".format(info.second / 1048576.0), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (!extOk) Text("⚠️ Tệp phải có đuôi " + (if (tab == "android") ".apk" else ".ipa"), color = Danger, fontSize = 12.sp)
                            if (needManual) {
                                GField("Tên phiên bản", vName, { vName = it }, "vd 3.14")
                                GField("Mã phiên bản (số nguyên, lớn hơn bản hiện tại)", vCode, { vCode = it.filter { c -> c.isDigit() }.take(9) }, "vd 18", keyboard = KeyboardType.Number)
                            }
                            GField("Ghi chú cập nhật (người dùng sẽ thấy)", notes, { notes = it.take(2000) }, "Có gì mới ở bản này…")
                            if (vm.uploading) {
                                LinearProgressIndicator(progress = { vm.uploadProgress }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Br2)
                                Text(vm.uploadStatus, color = Tx2, fontSize = 12.sp)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !vm.uploading && extOk && (!needManual || (vName.isNotBlank() && vCode.isNotBlank())), onClick = {
                            vm.uploadVersion(uri, tab, vName.trim(), vCode.toIntOrNull() ?: 0, notes.trim()) { ok, msg ->
                                vm.say(msg)
                                if (ok) { picked = null; reload() }
                            }
                        }) { Text(if (vm.uploading) "Đang tải lên…" else "Tải lên", color = Accent, fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = { if (!vm.uploading) TextButton({ picked = null }) { Text("Hủy", color = Muted) } }
                )
            }
            if (showUrl) FormDialog(
                "Thêm bản iOS (link cửa hàng)",
                listOf(Field("version_name", "Tên phiên bản"), Field("version_code", "Mã phiên bản (số nguyên)"), Field("url", "Link App Store / TestFlight / itms-services"), Field("notes", "Ghi chú cập nhật", multiline = true)),
                "Thêm", { showUrl = false }
            ) { f ->
                vm.run({ vm.api.admin("app_version_add_url", jo("platform" to "ios", "version_name" to (f["version_name"] ?: ""), "version_code" to ((f["version_code"] ?: "").toIntOrNull() ?: 0), "url" to (f["url"] ?: ""), "notes" to (f["notes"] ?: ""))) }) { reload() }
            }
            del?.let { v -> ConfirmDialog("Xóa phiên bản ${v.str("version_name")}?", "Tệp tải về của bản này sẽ bị xóa. Nếu đây là bản mới nhất, bản cao nhất còn lại sẽ thành mới nhất.", "Xóa", true, { del = null }) {
                vm.run({ vm.api.admin("app_version_delete", jo("id" to v.optInt("id"))) }) { reload() }
            } }
        }
    }
}
