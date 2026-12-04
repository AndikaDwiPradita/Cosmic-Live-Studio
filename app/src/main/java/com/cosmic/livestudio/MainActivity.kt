package com.cosmic.livestudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.cosmic.livestudio.ui.MirrorViewModel
import com.cosmic.livestudio.ui.rememberMirrorViewModel
import com.cosmic.livestudio.ui.screens.ConnectScreen
import com.cosmic.livestudio.ui.screens.MirrorScreen
import com.cosmic.livestudio.ui.theme.CosmicBackground
import com.cosmic.livestudio.ui.theme.CosmicColors
import com.cosmic.livestudio.ui.theme.CosmicTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// ------------------------------------------------------------
// MainActivity: single-activity Compose app
// Routes between ConnectScreen (setup) and MirrorScreen (live)
// ------------------------------------------------------------
class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MirrorViewModel
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = rememberMirrorViewModel()
        setContent {
            CosmicTheme {
                CosmicBackground {
                    AppRouter(viewModel = viewModel, scope = scope)
                }
            }
        }
    }
}

// ------------------------------------------------------------
// AppRouter: navigation between setup & live mirror
// ------------------------------------------------------------
@Composable
fun AppRouter(viewModel: MirrorViewModel, scope: CoroutineScope) {
    var isStreaming by remember { mutableStateOf(false) }

    if (isStreaming) {
        MirrorScreen(
            viewModel = viewModel,
            scope = scope,
            onDisconnect = {
                viewModel.stopMirror()
                isStreaming = false
            },
            onToggleTouch = { viewModel.toggleRemoteTouch(!viewModel.remoteTouch) },
            onToggleHostScreen = { viewModel.toggleHostScreenOff(!viewModel.turnOffHostScreen) },
            onToggleFitFill = {},
            onSendBack = { viewModel.keyEventBack() },
            onSendHome = { viewModel.keyEventHome() },
            onSendRecents = { viewModel.keyEventRecents() },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        ConnectScreen(
            viewModel = viewModel,
            scope = scope,
            onStartMirror = {
                viewModel.startMirror(scope)
                isStreaming = true
            },
            onOpenHelp = { /* help sheet handled by caller state */ },
            onUseGatewayIp = { viewModel.syncIp(it) },
            onSelectSavedHost = { viewModel.syncIp(it) },
            modifier = Modifier.fillMaxSize()
        )
    }
}
