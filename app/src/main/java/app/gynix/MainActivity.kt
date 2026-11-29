package app.gynix

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.gynix.ui.AuthScreen
import app.gynix.ui.GynixTheme
import app.gynix.ui.PanelHi
import app.gynix.ui.Router
import app.gynix.ui.TextMain
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT)
        )
        setContent { GynixTheme { Root(vm) } }
    }
}

@Composable
private fun Root(vm: AppViewModel) {
    BackHandler(vm.loggedIn && vm.stack.size > 1) { vm.back() }
    Box(Modifier.fillMaxSize()) {
        if (vm.loggedIn) Router(vm) else AuthScreen(vm)
        vm.toast?.let { t ->
            LaunchedEffect(t) { delay(2600); vm.clearToast() }
            Surface(
                color = PanelHi, shape = RoundedCornerShape(14.dp), shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 96.dp)
            ) { Text(t, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = TextMain) }
        }
    }
}
