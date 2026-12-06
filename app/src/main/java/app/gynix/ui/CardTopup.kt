package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.jo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun vnd(n: Long) = "%,d".format(n) + "đ"

@Composable
private fun PickChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.clip(shape).background(if (selected) Accent else PanelHi).border(1.dp, if (selected) Accent else Br, shape).clickableNoRipple(onClick).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) androidx.compose.ui.graphics.Color.White else Tx2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

/**
 * Nạp thẻ cào ngay trong app (không mở link): chọn nhà mạng + mệnh giá, nhập seri + mã thẻ → máy chủ gửi cho cổng đổi thẻ,
 * app theo dõi kết quả (tra cứu 4 giây/lần, tối đa ~2,5 phút) rồi báo số tiền đã cộng vào ví.
 */
@Composable
fun CardTopupDialog(vm: AppViewModel, card: JSONObject, onClose: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val telcoObj = card.optJSONObject("telcos") ?: JSONObject()
    val telcos = telcoObj.keys().asSequence().map { it to telcoObj.optString(it) }.toList()
    val amounts = card.optJSONArray("amounts").let { a -> (0 until (a?.length() ?: 0)).map { a!!.optLong(it) } }
    val pct = card.optInt("credit_percent", 100)
    val wrongPct = card.optInt("wrong_percent", 50)

    var telco by remember { mutableStateOf("") }
    var amount by remember { mutableLongStateOf(0L) }
    var serial by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf("form") }          // form | sending | pending | done
    var success by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var credited by remember { mutableLongStateOf(0L) }
    var orderCode by remember { mutableStateOf("") }
    var finished by remember { mutableStateOf(false) }

    fun handle(c: JSONObject?) {
        if (c == null) return
        orderCode = c.optString("order_code").ifEmpty { orderCode }
        message = c.optString("message")
        credited = c.optLong("credited")
        val st = c.optString("state")
        success = st == "success"
        phase = if (st == "pending") "pending" else "done"
        if (phase == "done") { finished = true; scope.launch { vm.refreshMe() } }
    }

    LaunchedEffect(phase, orderCode) {
        if (phase != "pending" || orderCode.isEmpty()) return@LaunchedEffect
        repeat(40) {
            delay(4000)
            val r = vm.api.user("card_status", jo("order_code" to orderCode))
            if (r.optBoolean("ok")) {
                val c = r.optJSONObject("card")
                if (c != null && c.optString("state") != "pending") { handle(c); return@LaunchedEffect }
            }
        }
        message = "Thẻ vẫn đang được xử lý. Kết quả sẽ cập nhật ở mục Đơn hàng gần đây."
        phase = "done"; finished = true
    }

    fun submit() {
        when {
            telco.isEmpty() -> vm.say("Chọn nhà mạng")
            amount == 0L -> vm.say("Chọn mệnh giá")
            serial.trim().length < 6 -> vm.say("Nhập số seri")
            code.trim().length < 6 -> vm.say("Nhập mã thẻ")
            else -> {
                phase = "sending"
                scope.launch {
                    val r = vm.api.user("card_submit", jo("telco" to telco, "amount" to amount, "serial" to serial.trim(), "code" to code.trim()))
                    if (r.optBoolean("ok")) handle(r.optJSONObject("card"))
                    else { phase = "form"; vm.say(r.optString("message", "Không gửi được thẻ")) }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (phase != "sending") onClose(finished) },
        title = { Text("💳 Nạp thẻ cào") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (phase) {
                    "form" -> {
                        if (card.optString("hint").isNotEmpty()) Text(card.optString("hint"), color = Muted, fontSize = 12.5.sp)
                        FieldLabel("Nhà mạng")
                        telcos.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { (k, name) -> PickChip(name, telco == k, Modifier.weight(1f)) { telco = k } }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        FieldLabel("Mệnh giá thẻ")
                        amounts.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { a -> PickChip("%,d".format(a), amount == a, Modifier.weight(1f)) { amount = a } }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        GField("Số seri", serial, { serial = it.filter { c -> c.isLetterOrDigit() }.take(30) }, "Số seri in trên thẻ", keyboard = KeyboardType.Ascii)
                        GField("Mã thẻ", code, { code = it.filter { c -> c.isLetterOrDigit() }.take(30) }, "Mã sau khi cào lớp bạc", keyboard = KeyboardType.Ascii)
                        if (amount > 0) {
                            val recv = amount * pct / 100
                            Text(
                                if (pct < 100) "Bạn nhận khoảng ${vnd(recv)} (${pct}% mệnh giá) vào ví." else "Bạn nhận ${vnd(recv)} vào ví.",
                                color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text("⚠️ Chọn ĐÚNG mệnh giá. Chọn sai vẫn có thể bị tính nhưng chỉ nhận ${wrongPct}% giá trị. Không chia sẻ mã thẻ cho ai.", color = Warn, fontSize = 12.sp)
                    }
                    "sending", "pending" -> Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = Accent, trackColor = Br2)
                        Text(if (phase == "sending") "Đang gửi thẻ…" else "Thẻ đang được xử lý, vui lòng chờ (thường vài giây)…", color = Tx2, fontSize = 13.5.sp)
                        if (phase == "pending") Text("Bạn có thể đóng cửa sổ này, kết quả vẫn được cập nhật vào ví.", color = Muted, fontSize = 12.sp)
                    }
                    else -> Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (success) "✅" else "⚠️", fontSize = 36.sp)
                        Text(message.ifBlank { if (success) "Nạp thẻ thành công." else "Nạp thẻ không thành công." }, color = if (success) Good else Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        if (success && credited > 0) Text("Đã cộng ${vnd(credited)} vào ví.", color = Tx2, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            when (phase) {
                "form" -> TextButton({ submit() }) { Text("Gửi thẻ", color = Accent, fontWeight = FontWeight.Bold) }
                "done" -> TextButton({ onClose(true) }) { Text("Xong", color = Accent) }
                "pending" -> TextButton({ onClose(false) }) { Text("Đóng", color = Muted) }
                else -> {}
            }
        },
        dismissButton = { if (phase == "form") TextButton({ onClose(false) }) { Text("Hủy", color = Muted) } }
    )
}
