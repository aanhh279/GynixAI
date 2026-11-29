package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.SERVER

@Composable
fun AuthScreen(vm: AppViewModel) {
    var register by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val canSubmit = user.isNotBlank() && pass.isNotBlank() && (!register || (email.isNotBlank() && confirm.isNotBlank() && agree))

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) {
            Text("✦", color = Color.White, fontSize = 34.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text("GynixA.I", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Trợ lý AI thông minh của bạn", color = Muted)
        Spacer(Modifier.height(24.dp))

        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(4.dp)) {
            listOf(false to "Đăng nhập", true to "Đăng ký").forEach { (isReg, label) ->
                val sel = register == isReg
                Surface(
                    onClick = { register = isReg; vm.dismissError() }, shape = RoundedCornerShape(11.dp),
                    color = if (sel) Accent else Color.Transparent, modifier = Modifier.weight(1f)
                ) {
                    Text(label, Modifier.padding(vertical = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = if (sel) Color.White else Muted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(user, { user = it }, label = { Text("Tên đăng nhập") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        if (register) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text("Mật khẩu") }, singleLine = true, shape = RoundedCornerShape(14.dp),
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        if (register) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(confirm, { confirm = it }, label = { Text("Nhập lại mật khẩu") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(agree, { agree = it })
                Text("Tôi đồng ý ", fontSize = 14.sp)
                Text("Điều khoản sử dụng", color = Accent, fontSize = 14.sp, modifier = Modifier.clickableNoRipple { uri.openUri("$SERVER/terms.php") })
            }
        }
        vm.error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(18.dp))
        GButton(if (register) "Tạo tài khoản" else "Đăng nhập", Modifier.fillMaxWidth(), enabled = canSubmit, loading = vm.busy) {
            if (register) vm.register(user, email, pass, confirm, agree) else vm.login(user, pass)
        }
    }
}
