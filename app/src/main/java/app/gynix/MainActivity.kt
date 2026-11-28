package app.gynix

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import app.gynix.ui.GynixTheme
import app.gynix.ui.LoginScreen
import app.gynix.ui.ChatScreen

class MainActivity : ComponentActivity() {
    private val vm: ChatViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GynixTheme { if (vm.loggedIn) ChatScreen(vm) else LoginScreen(vm) } }
    }
}
