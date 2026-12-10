package app.gynix

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.data.Prefs
import app.gynix.ui.AuthScreen
import app.gynix.ui.Br
import app.gynix.ui.GynixTheme
import app.gynix.ui.PanelHi
import app.gynix.ui.Router
import app.gynix.ui.UpdateLockScreen
import app.gynix.ui.TextMain
import app.gynix.ui.ThemeState
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeState.key = Prefs(this).theme   // áp giao diện đã chọn ngay từ khung hình đầu tiên
        setContent {
            val dark = ThemeState.pal.dark
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            GynixTheme { Root(vm) }
        }
    }

    override fun onStart() { super.onStart(); vm.appVisible = true }
    override fun onResume() { super.onResume(); vm.checkSession(); vm.checkUpdateNow(); vm.resumeUpdateIfNeeded() }
    /** Rời app (nút thoát / chuyển app) → lưu đoạn chat đang xem để mở lại đúng đoạn đó. */
    override fun onStop() { vm.appVisible = false; vm.persistNow(); super.onStop() }
}

@Composable
private fun Root(vm: AppViewModel) {
    BackHandler(vm.loggedIn && vm.stack.size > 1) { vm.back() }
    Box(Modifier.fillMaxSize()) {
        // có bản mới → KHÓA toàn bộ app bằng màn hình cập nhật (đăng nhập hay chưa đều bị khóa)
        val upd = vm.update
        if (upd != null) UpdateLockScreen(vm, upd) else if (vm.loggedIn) Router(vm) else AuthScreen(vm)
        vm.toast?.let { t ->
            LaunchedEffect(t) { delay(2600); vm.clearToast() }
            // .toast của web: nền sf2, viền br, bo 9, chữ 12.5
            Surface(
                color = PanelHi, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, Br), shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 96.dp)
            ) { Text(t, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), color = TextMain, fontSize = 12.5.sp) }
        }
    }
}
