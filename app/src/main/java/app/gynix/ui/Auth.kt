package app.gynix.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.R
import app.gynix.SERVER

/** Màn đăng nhập / đăng ký — nền đen + quầng đỏ, logo phát sáng, tab chuyển chế độ, ô nhập có icon, nút gradient. */
@Composable
fun AuthScreen(vm: AppViewModel) {
    var register by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    var forgot by remember { mutableStateOf(false) }
    val canSubmit = user.isNotBlank() && pass.isNotBlank() && (!register || (email.isNotBlank() && confirm.isNotBlank() && agree))
    val cardShape = RoundedCornerShape(26.dp)
    fun submit() { if (canSubmit && !vm.busy) { if (register) vm.register(user, email, pass, confirm, agree) else vm.login(user, pass) } }

    Box(
        Modifier.fillMaxSize().background(Bg).drawBehind {
            // quầng đỏ phía trên + quầng mờ phía dưới giống nền của website
            drawRect(Brush.radialGradient(listOf(Accent.copy(alpha = .22f), Color.Transparent), Offset(size.width / 2, 0f), size.width * 1.1f))
            drawRect(Brush.radialGradient(listOf(Accent3.copy(alpha = .18f), Color.Transparent), Offset(size.width, size.height), size.width))
        }
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            // ── logo ──
            Image(
                painterResource(R.drawable.ic_logo), contentDescription = "GynixA.I",
                modifier = Modifier.size(72.dp).shadow(28.dp, RoundedCornerShape(22.dp), ambientColor = Accent, spotColor = Accent).clip(RoundedCornerShape(22.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                buildAnnotatedString {
                    append("Grom"); withStyle(SpanStyle(color = Accent)) { append("GPT") }; append(" Enhanced")
                }, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.5).sp, color = TextMain
            )
            Text("Trợ lý AI không giới hạn, sẵn sàng 24/7", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 22.dp), textAlign = TextAlign.Center)

            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth()
                    .shadow(30.dp, cardShape, ambientColor = Accent.copy(alpha = .35f), spotColor = Accent.copy(alpha = .35f))
                    .clip(cardShape).background(if (ThemeState.pal.dark) Brush.verticalGradient(listOf(Color(0xF2160A0B), Color(0xF50A0304))) else Brush.verticalGradient(listOf(Panel, Panel)))
                    .border(1.dp, Brush.verticalGradient(listOf(Accent.copy(alpha = .55f), Br2)), cardShape)
                    .padding(20.dp)
            ) {
                // ── tab Đăng nhập | Đăng ký ──
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass).border(1.dp, GlassBr, RoundedCornerShape(16.dp)).padding(4.dp)) {
                    AuthTab("Đăng nhập", !register, Modifier.weight(1f)) { if (register) { register = false; vm.dismissError() } }
                    AuthTab("Đăng ký", register, Modifier.weight(1f)) { if (!register) { register = true; vm.dismissError() } }
                }
                Spacer(Modifier.height(18.dp))
                Text(if (register) "Tạo tài khoản mới 🚀" else "Chào mừng trở lại 👋", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextMain)
                Text(if (register) "Miễn phí, chỉ mất vài giây." else "Đăng nhập để tiếp tục cuộc trò chuyện.", color = Tx2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 3.dp, bottom = 16.dp))

                // ── tài khoản bị khóa (đá ra khi đang dùng app) ──
                vm.banned?.let { why ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(Danger.copy(alpha = .10f))
                            .border(1.dp, Danger.copy(alpha = .45f), RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Ico(GI.Shield, 20.dp, Danger)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Tài khoản đã bị khóa", color = Danger, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(why.ifBlank { "Liên hệ quản trị viên để được hỗ trợ." }, color = Tx2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        Ico(GI.Close, 16.dp, Muted, modifier = Modifier.clickableNoRipple { vm.dismissBan() })
                    }
                }
                vm.error?.let {
                    Text(
                        it, color = Danger, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).background(Danger.copy(alpha = .08f), RoundedCornerShape(12.dp))
                            .border(1.dp, Danger.copy(alpha = .28f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }

                AuthField("Tên đăng nhập", user, { user = it }, "Nhập tên đăng nhập", GI.User, imeAction = ImeAction.Next)
                if (register) {
                    Spacer(Modifier.height(12.dp))
                    AuthField("Email", email, { email = it }, "example@gmail.com", GI.Mail, keyboard = KeyboardType.Email, imeAction = ImeAction.Next)
                }
                Spacer(Modifier.height(12.dp))
                AuthField("Mật khẩu", pass, { pass = it }, "Nhập mật khẩu", GI.Lock, secret = true, imeAction = if (register) ImeAction.Next else ImeAction.Done, onDone = ::submit)
                if (register) {
                    Spacer(Modifier.height(12.dp))
                    AuthField("Nhập lại mật khẩu", confirm, { confirm = it }, "Nhập lại mật khẩu", GI.Lock, secret = true, imeAction = ImeAction.Done, onDone = ::submit)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(agree, { agree = it }, colors = CheckboxDefaults.colors(checkedColor = Accent, uncheckedColor = Br3, checkmarkColor = OnAccent))
                        Text("Tôi đồng ý ", fontSize = 13.sp, color = Tx2)
                        Text("Điều khoản sử dụng", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickableNoRipple { uri.openUri("$SERVER/terms.php") })
                    }
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().shadow(if (canSubmit) 18.dp else 0.dp, RoundedCornerShape(14.dp), ambientColor = Accent, spotColor = Accent)) {
                    GButton(if (register) "Tạo tài khoản" else "Đăng nhập", Modifier.fillMaxWidth(), enabled = canSubmit, loading = vm.busy) { submit() }
                }
                if (!register) Text(
                    "Quên mật khẩu?", color = Muted, fontSize = 12.5.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).clickableNoRipple { forgot = true }
                )
            }

            if (forgot) ForgotDialog(vm, initial = if (user.contains("@") || user.matches(Regex("[A-Za-z0-9_]{3,30}"))) user else "") { forgot = false }
            Text("GynixA.I Android v${appVersion()} · by Gitoder", color = Muted.copy(alpha = .7f), fontSize = 11.sp, modifier = Modifier.padding(top = 18.dp))
        }
    }
}

@Composable
private fun AuthTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.heightIn(min = 40.dp).clip(shape)
            .then(if (selected) Modifier.background(Grad, shape) else Modifier)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (selected) OnAccent else Tx2, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

/** Ô nhập có icon bên trái, nút hiện/ẩn mật khẩu bên phải, viền sáng đỏ khi đang focus. */
@Composable
private fun AuthField(
    label: String, value: String, onChange: (String) -> Unit, placeholder: String, icon: IcoDef,
    secret: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, imeAction: ImeAction = ImeAction.Next, onDone: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth()) {
        FieldLabel(label)
        Spacer(Modifier.height(5.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(shape).background(if (focused) Accent.copy(alpha = .06f) else Glass)
                .border(if (focused) 1.5.dp else 1.dp, if (focused) Accent else GlassBr, shape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Ico(icon, 18.dp, if (focused) Accent else Muted)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = Muted, fontSize = 15.sp)
                BasicTextField(
                    value, onChange, singleLine = true, textStyle = TextStyle(color = TextMain, fontSize = 15.sp), cursorBrush = SolidColor(Accent),
                    visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard, imeAction = imeAction),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                )
            }
            if (secret) {
                Spacer(Modifier.width(8.dp))
                Ico(if (show) GI.EyeOff else GI.Eye, 18.dp, Muted, modifier = Modifier.clip(CircleShape).clickableNoRipple { show = !show })
            }
        }
    }
}
