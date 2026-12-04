package com.cosmic.livestudio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.alpha
import androidx.compose.ui.input.pointer.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosmic.livestudio.ui.MirrorViewModel
import com.cosmic.livestudio.ui.components.*
import com.cosmic.livestudio.ui.theme.*
import com.cosmic.livestudio.media.H264DecoderSurface
import kotlinx.coroutines.CoroutineScope

// ------------------------------------------------------------
// Screen 2: Active Mirror Viewport (MirrorView)
// Full-screen SurfaceView stream + floating HUD + bottom dock
// ------------------------------------------------------------
@Composable
fun MirrorScreen(
    viewModel: MirrorViewModel,
    scope: CoroutineScope,
    onDisconnect: () -> Unit,
    onToggleTouch: () -> Unit,
    onToggleHostScreen: () -> Unit,
    onToggleFitFill: () -> Unit,
    onSendBack: () -> Unit,
    onSendHome: () -> Unit,
    onSendRecents: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var fitFill by remember { mutableStateOf("FIT") }
    var hudVisible by remember { mutableStateOf(true) }
    val density = context.resources.displayMetrics.density

    Box(
        modifier = modifier.fillMaxSize().background(CosmicColors.BgPureBlack),
        contentAlignment = Alignment.Center
    ) {
        // ---- Outer canvas backdrop (tap outside device toggles HUD) ----
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = { hudVisible = !hudVisible }),
            contentAlignment = Alignment.Center
        ) {
            // Simulated mirrored device frame (fixed size; FILL expands to screen)
            val deviceWidth = if (fitFill == "FILL") (context.resources.displayMetrics.widthPixels / density) else 274f
            val deviceHeight = if (fitFill == "FILL") (context.resources.displayMetrics.heightPixels / density) else 565f
            val radius = if (fitFill == "FILL") 20f else 28f

            Box(
                modifier = Modifier
                    .size(deviceWidth.dp, deviceHeight.dp)
                    .background(Color(0xFF080808))
                    .border(1.dp, Color(0xFF000000).copy(alpha = 0.3f), RoundedCornerShape(radius.dp))
                    .clip(RoundedCornerShape(radius.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = { pos ->
                                if (viewModel.remoteTouch) {
                                    val normX = (pos.x / deviceWidth * 1080).coerceIn(0f, 1080f)
                                    val normY = (pos.y / deviceHeight * 2400).coerceIn(0f, 2400f)
                                    viewModel.injectTouch(0, normX, normY)
                                } else {
                                    hudVisible = !hudVisible
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // H.264 decoder surface fills the device frame
                H264DecoderSurface(
                    modifier = Modifier.fillMaxSize(),
                    onSurfaceReady = { },
                    onFrameDecoded = {}
                )
                // Device status bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, horizontal = 12.dp, bottom = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(6.dp, 6.dp).background(Color.White).clip(RoundedCornerShape(3.dp)))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "HP 1 • ANDROID 14",
                                style = CosmicType.mono.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                                fontFamily = CosmicType.jetBrainsMono,
                                color = CosmicColors.TextPrimary
                            )
                        }
                        Text(
                            text = if (viewModel.turnOffHostScreen) "OLED: OFF (SAVING)" else "OLED: ON",
                            style = CosmicType.mono.copy(fontSize = 8.sp),
                            fontFamily = CosmicType.jetBrainsMono,
                            color = if (viewModel.turnOffHostScreen) Color.White else CosmicColors.TextSecondary,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .background(if (viewModel.turnOffHostScreen) Color.White else Color(0xFF000000).copy(alpha = 0.1f))
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            // ---- Floating Top Telemetry HUD ----
            if (hudVisible) {
                TopHud(
                    onToggleHud = { hudVisible = false },
                    onDisconnect = onDisconnect,
                    telemetry = "${viewModel.resolution} • ${viewModel.fps} FPS • ${viewModel.bitrate.toInt()} Mbps • 12ms"
                )
            }

            // ---- Floating Bottom Dock ----
            if (hudVisible) {
                BottomDock(
                    touchEnabled = viewModel.remoteTouch,
                    hostScreenOff = viewModel.turnOffHostScreen,
                    fitMode = fitFill,
                    onToggleTouch = onToggleTouch,
                    onToggleHostScreen = onToggleHostScreen,
                    onToggleFitFill = {
                        fitFill = if (fitFill == "FIT") "FILL" else "FIT"
                        onToggleFitFill()
                    },
                    onBack = onSendBack,
                    onHome = onSendHome,
                    onRecents = onSendRecents
                )
            }

            // ---- Bootstrap terminal overlay (shown during startup) ----
            if (viewModel.bootstrapStep > 0 && viewModel.bootstrapStep < 4) {
                BootstrapOverlay(
                    step = viewModel.bootstrapStep,
                    message = viewModel.bootstrapMessage
                )
            }
        }
    }
}

// ---- Floating Top Telemetry HUD ----
@Composable
private fun TopHud(
    onToggleHud: () -> Unit,
    onDisconnect: () -> Unit,
    telemetry: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, horizontal = 12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .background(Color(0xFF000000).copy(alpha = 0.8f))
                .border(1.dp, Color(0xFF000000).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp)),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp, 8.dp).background(Color.White).clip(RoundedCornerShape(4.dp)))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = telemetry,
                    style = CosmicType.status.copy(color = CosmicColors.TextSecondary),
                    fontFamily = CosmicType.jetBrainsMono
                )
            }
            Row(
                modifier = Modifier.padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(28.dp).clickable(onClick = onToggleHud),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "\uD83D\uDC41", style = TextStyle(fontSize = 16.sp), color = CosmicColors.TextSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                PrimaryCtaButton(
                    text = "DISCONNECT",
                    onClick = onDisconnect,
                    modifier = Modifier.width(110.dp).height(30.dp)
                )
            }
        }
    }
}

// ---- Floating Bottom Dock ----
@Composable
private fun BottomDock(
    touchEnabled: Boolean,
    hostScreenOff: Boolean,
    fitMode: String,
    onToggleTouch: () -> Unit,
    onToggleHostScreen: () -> Unit,
    onToggleFitFill: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onRecents: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp, horizontal = 12.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        // Row 1: Android system nav keys
        Row(
            modifier = Modifier.padding(bottom = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            DockPill(label = "\u25C1 BACK", onClick = onBack)
            DockPill(label = "\u25CB HOME", onClick = onHome)
            DockPill(label = "\u25A1 RECENTS", onClick = onRecents)
        }

        // Row 2: quick toggle pills
        Row(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            TogglePill(
                label = if (touchEnabled) "TOUCH: ON" else "TOUCH: OFF",
                active = touchEnabled,
                onClick = onToggleTouch
            )
            TogglePill(
                label = if (hostScreenOff) "HOST SCREEN: OFF" else "HOST SCREEN: ON",
                active = hostScreenOff,
                onClick = onToggleHostScreen
            )
            TogglePill(
                label = "FIT / FILL: $fitMode",
                active = true,
                onClick = onToggleFitFill
            )
        }
    }
}

@Composable
private fun DockPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(80.dp)
            .height(34.dp)
            .background(CosmicColors.SurfaceElevated)
            .border(1.dp, CosmicColors.BorderHairline, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = CosmicType.mono.copy(fontSize = 9.5.sp), fontFamily = CosmicType.jetBrainsMono, color = CosmicColors.TextPrimary)
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(100.dp)
            .height(26.dp)
            .background(if (active) Color.White else CosmicColors.SurfaceElevated)
            .border(if (active) 0.dp else 1.dp, CosmicColors.BorderHairline, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = CosmicType.mono.copy(fontSize = 8.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
            fontFamily = CosmicType.jetBrainsMono,
            color = if (active) Color.Black else CosmicColors.TextSecondary
        )
    }
}

// ---- Bootstrap terminal overlay (3-step) ----
@Composable
private fun BootstrapOverlay(step: Int, message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(300.dp)
                .background(CosmicColors.SurfaceCard)
                .border(1.dp, Color(0xFF000000).copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp, 8.dp).background(Color.White).clip(RoundedCornerShape(4.dp)))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "ADB SCRCPY BOOTSTRAP", style = CosmicType.heading.copy(fontWeight = FontWeight.Bold), fontFamily = CosmicType.jetBrainsMono, color = CosmicColors.TextPrimary)
                }
                Text(text = "LOCAL BINARY", style = CosmicType.mono.copy(fontSize = 9.sp), fontFamily = CosmicType.jetBrainsMono, color = CosmicColors.TextMuted)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TerminalLine(index = 1, active = step >= 1, text = "[1/3] Connecting ADB TCP...")
                TerminalLine(index = 2, active = step >= 2, text = "[2/3] Pushing scrcpy-server.jar to /data/local/tmp...")
                TerminalLine(index = 3, active = step >= 3, text = "[3/3] Starting H.264 hardware decoder...")
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f).height(2.dp).background(Color(0xFF000000).copy(alpha = 0.2f)).clip(RoundedCornerShape(1.dp)))
                Box(
                    modifier = Modifier
                        .width(((step * 100 / 3).coerceAtMost(100).toFloat() / 100f) * 246.dp)
                        .height(2.dp)
                        .background(Color.White)
                        .clip(RoundedCornerShape(1.dp))
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "${(step * 33).coerceAtMost(100)}%", style = CosmicType.mono.copy(fontSize = 9.sp), fontFamily = CosmicType.jetBrainsMono, color = CosmicColors.TextSecondary)
            }
            Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.CenterStart) {
                Text(text = message, style = CosmicType.monoCode.copy(fontSize = 10.sp), fontFamily = CosmicType.jetBrainsMono, color = CosmicColors.TextPrimary)
            }
        }
    }
}

@Composable
private fun TerminalLine(index: Int, active: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(4.dp, 4.dp).background(if (active) Color.White else CosmicColors.TextMuted).clip(RoundedCornerShape(2.dp)))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = CosmicType.mono.copy(fontSize = 10.5.sp), fontFamily = CosmicType.jetBrainsMono, color = if (active) CosmicColors.TextPrimary else CosmicColors.TextMuted)
    }
}
