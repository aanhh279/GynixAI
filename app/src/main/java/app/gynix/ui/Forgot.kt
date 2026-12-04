package app.gynix.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.jo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Quên mật khẩu ngay trong app (không mở website): nhập tài khoản/Gmail → nhập mã 6 số gửi qua Gmail → đặt mật khẩu mới. */
@Composable
fun ForgotDialog(vm: AppViewModel, initial: String = "", onDismiss: () -> Unit) {
    var step by remember { mutableIntStateOf(1) }          // 1 tài khoản · 2 mã OTP · 3 mật khẩu mới · 4 xong
    var ident by remember { mutableStateOf(initial) }
    var code by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var masked by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(0) }          // đếm ngược trước khi được gửi lại mã
    val scope = rememberCoroutineScope()

    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait -= 1 } }

    fun call(action: String, params: JSONObject, onOk: (JSONObject) -> Unit) {
        if (busy) return
        busy = true; err = null
        scope.launch {
            val r = vm.api.forgot(action, params)
            busy = false
            if (r.optBoolean("ok")) onOk(r)
            else {
                err = r.optString("message").ifEmpty { "Có lỗi, hãy thử lại" }
                if (r.optString("code") == "code_expired" || r.optString("code") == "too_many_tries") { step = 1; code = "" }
            }
        }
    }
    fun sendCode(action: String) = call(action, jo("username" to ident.trim())) { r ->
        masked = r.optString("masked"); code = ""; wait = r.optInt("resend_after", 60); step = 2
    }
    fun next() {
        when (step) {
            1 -> if (ident.isBlank()) err = "Nhập tên đăng nhập hoặc Gmail" else sendCode("forgot_check")
            2 -> if (code.length != 6) err = "Nhập đủ mã 6 số" else call("forgot_verify", jo("username" to ident.trim(), "code" to code)) { step = 3 }
            3 -> when {
                p1.length < 6 -> err = "Mật khẩu mới tối thiểu 6 ký tự"
                p1.length > 72 -> err = "Mật khẩu mới tối đa 72 ký tự"
                p1 != p2 -> err = "Mật khẩu nhập lại không khớp"
                else -> call("forgot_reset", jo("username" to ident.trim(), "code" to code, "new_pass" to p1, "new_pass2" to p2)) { step = 4 }
            }
            else -> onDismiss()
        }
    }

    @Composable
    fun input(value: String, label: String, secret: Boolean = false, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
        OutlinedTextField(
            value, onChange, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent, unfocusedBorderColor = GlassBr, focusedContainerColor = Glass, unfocusedContainerColor = Glass,
                cursorColor = Accent, focusedLabelColor = Accent, unfocusedLabelColor = Muted
            ),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type),
            enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() }, containerColor = Panel, shape = RoundedCornerShape(20.dp),
        title = { Text("Quên mật khẩu", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    1 -> {
                        Text("Nhập tên đăng nhập hoặc Gmail liên kết. Mã xác nhận 6 số sẽ được gửi về Gmail của tài khoản.", color = Tx2, fontSize = 13.sp)
                        input(ident, "Tên đăng nhập hoặc Gmail", type = KeyboardType.Email) { ident = it }
                    }
                    2 -> {
                        Text("Mã xác nhận đã gửi tới $masked (hiệu lực 5 phút). Kiểm tra cả mục Spam nếu chưa thấy.", color = Tx2, fontSize = 13.sp)
                        input(code, "Mã 6 số", type = KeyboardType.NumberPassword) { code = it.filter { c -> c.isDigit() }.take(6) }
                    }
                    3 -> {
                        Text("Đặt mật khẩu mới cho tài khoản (6–72 ký tự). Các thiết bị đang đăng nhập sẽ bị đăng xuất.", color = Tx2, fontSize = 13.sp)
                        input(p1, "Mật khẩu mới", secret = true) { p1 = it }
                        input(p2, "Nhập lại mật khẩu mới", secret = true) { p2 = it }
                    }
                    else -> Text("✅ Đổi mật khẩu thành công! Hãy đăng nhập bằng mật khẩu mới.", color = Tx2, fontSize = 14.sp)
                }
                err?.let { Text(it, color = Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton({ next() }, enabled = !busy) {
                Text(
                    if (busy) "Đang xử lý…" else when (step) { 1 -> "Gửi mã"; 2 -> "Xác nhận"; 3 -> "Đặt lại mật khẩu"; else -> "Đóng" },
                    color = Accent, fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            if (step < 4) Row {
                if (step == 2) TextButton({ sendCode("forgot_resend") }, enabled = !busy && wait == 0) {
                    Text(if (wait > 0) "Gửi lại (${wait}s)" else "Gửi lại mã", color = if (wait > 0) Muted else Accent)
                }
                TextButton({ if (!busy) onDismiss() }) { Text("Hủy", color = Muted) }
            }
        }
    )
}
