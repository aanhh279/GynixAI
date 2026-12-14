package app.gynix.ui

import androidx.compose.runtime.mutableLongStateOf

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gynix.AppViewModel
import app.gynix.R
import app.gynix.data.UpdateInfo
import kotlinx.coroutines.delay

/**
 * Màn hình KHÓA khi có phiên bản mới: không dùng được app cho tới khi cập nhật.
 * Đếm ngược 3 phút; hết giờ mà chưa bấm thì app TỰ tải bản mới và mở trình cài đặt (Android luôn cần người dùng bấm "Cài đặt" một lần).
 */
@Composable
fun UpdateLockScreen(vm: AppViewModel, info: UpdateInfo) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(info.code, vm.updateState) {
        while (true) {
            now = System.currentTimeMillis()
            vm.autoUpdateIfDue()
            delay(1000)
        }
    }
    val left = ((vm.updateDeadline - now) / 1000).coerceAtLeast(0)
    val busy = vm.updateState == "downloading"
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(painterResource(R.drawable.ic_logo), null, Modifier.size(84.dp))
            Text("Đã có phiên bản mới", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextMain, textAlign = TextAlign.Center)
            Text("GynixA.I ${info.name}", fontSize = 16.sp, color = Accent, fontWeight = FontWeight.SemiBold)
            Text("Để tiếp tục sử dụng, bạn cần cập nhật lên phiên bản mới nhất. Bản cũ không còn được hỗ trợ vì lý do bảo mật.", color = Tx2, fontSize = 13.5.sp, textAlign = TextAlign.Center)
            if (info.notes.isNotBlank()) GCard {
                Text("Có gì mới", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(info.notes, color = TextMain, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (info.size > 0) Text("Dung lượng: %.1f MB".format(info.size / 1048576.0), color = Muted, fontSize = 12.sp)
            when {
                busy -> {
                    LinearProgressIndicator(progress = { vm.updateProgress }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Br2)
                    Text("Đang tải… ${(vm.updateProgress * 100).toInt()}%", color = Tx2, fontSize = 13.sp)
                }
                vm.updateState == "idle" -> Text(
                    if (left > 0) "Tự động cập nhật sau %02d:%02d".format(left / 60, left % 60) else "Đang bắt đầu cập nhật…",
                    color = Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                )
            }
            if (vm.updateMsg.isNotBlank()) Text(vm.updateMsg, color = if (vm.updateState == "error") Danger else Tx2, fontSize = 13.sp, textAlign = TextAlign.Center)
            GButton(
                when (vm.updateState) { "ready" -> "Mở lại trình cài đặt"; "needperm" -> "Mở cài đặt quyền"; "error" -> "Thử lại"; else -> "Cập nhật ngay" },
                Modifier.fillMaxWidth(), enabled = !busy, loading = busy
            ) { vm.startUpdate() }
        }
    }
}
