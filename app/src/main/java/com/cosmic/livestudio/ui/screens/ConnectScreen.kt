package com.cosmic.livestudio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosmic.livestudio.ui.MirrorViewModel
import com.cosmic.livestudio.ui.components.*
import com.cosmic.livestudio.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// ------------------------------------------------------------
// Screen 1: Setup & Connection (ConnectView)
// Mirrors desain.html Section A & B, hotspot gateway card, CTA
// ------------------------------------------------------------
@Composable
fun ConnectScreen(
    viewModel: MirrorViewModel,
    scope: CoroutineScope,
    onStartMirror: () -> Unit,
    onOpenHelp: () -> Unit,
    onUseGatewayIp: (String) -> Unit,
    onSelectSavedHost: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {

        // ---- Top App Bar ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp)
                .border(bottom = 1.dp, color = CosmicColors.BorderHairline, shape = RoundedCornerShape(0.dp)),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(CosmicColors.SurfaceElevated)
                        .border(1.dp, CosmicColors.BorderHairline, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "\uD83D\uDCF1",
                        style = TextStyle(fontSize = 20.sp),
                        color = CosmicColors.TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "MIRROR // ADB",
                        style = CosmicType.heading.copy(fontWeight = FontWeight.Bold),
                        fontFamily = CosmicType.jetBrainsMono,
                        color = CosmicColors.TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "CLIENT-ONLY • NO APP ON HOST",
                        style = CosmicType.subtitle,
                        fontFamily = CosmicType.jetBrainsMono,
                        color = CosmicColors.TextMuted,
                        maxLines = 1
                    )
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    status = viewModel.status,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(CosmicColors.SurfaceElevated)
                        .border(1.dp, CosmicColors.BorderHairline, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenHelp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "\u003F",
                        style = CosmicType.button.copy(color = CosmicColors.TextPrimary),
                        fontFamily = CosmicType.jetBrainsMono
                    )
                }
            }
        }

        // ---- Scrollable setup body ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, top = 12.dp)
                .verticalScroll(rememberScrollState()),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
        ) {

            // ---- Hotspot Gateway Auto-Detect Card ----
            SectionCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(6.dp, 6.dp).background(Color.White).clip(RoundedCornerShape(3.dp))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "HOTSPOT GATEWAY DETECTED",
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                        }
                        Text(
                            text = "HOTSPOT GATEWAY: ${viewModel.gatewayIp.ifEmpty { "192.168.43.1" }}",
                            style = CosmicType.mono.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                            fontFamily = CosmicType.jetBrainsMono,
                            color = CosmicColors.TextPrimary,
                            maxLines = 1
                        )
                    }
                    PrimaryCtaButton(
                        text = "USE IP",
                        onClick = { onUseGatewayIp(viewModel.gatewayIp.ifEmpty { "192.168.43.1" }) },
                        modifier = Modifier.width(110.dp).height(34.dp)
                    )
                }
            }

            // ---- Trusted / Saved Hosts Strip ----
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TRUSTED / SAVED HOSTS",
                        style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                        fontFamily = CosmicType.jetBrainsMono
                    )
                    Text(
                        text = "TAP TO FILL",
                        style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                        fontFamily = CosmicType.jetBrainsMono
                    )
                }
                val savedHosts = listOf("192.168.43.1", "192.168.1.14")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    savedHosts.forEach { hostIp ->
                        val selected = viewModel.ip == hostIp
                        SavedHostChip(
                            label = "HP 1 (Hotspot) • $hostIp",
                            selected = selected,
                            onClick = { onSelectSavedHost(hostIp) },
                            modifier = Modifier
                        )
                    }
                }
            }

            // ---- Section A: Wireless Debugging Pairing ----
            SectionCard(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    SectionHeader(
                        title = "Wireless Debugging Pairing",
                        subtitle = "First-time auth",
                        rightContent = {
                            StatusPill(
                                status = if (viewModel.isPaired) "PAIRED" else "UNPAIRED",
                                modifier = Modifier
                            )
                        },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    )

                    MonoLabel("HOST IP ADDRESS")
                    MonoInput(
                        value = viewModel.ip,
                        onValueChange = { viewModel.syncIp(it) },
                        placeholder = "192.168.43.1",
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            MonoLabel("PAIRING PORT (5-DIGIT)")
                            MonoInput(
                                value = viewModel.pairingPort,
                                onValueChange = { viewModel.pairingPort = it },
                                placeholder = "37842",
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            MonoLabel("PAIRING CODE (6-DIGIT)")
                            MonoInput(
                                value = viewModel.pairingCode,
                                onValueChange = { viewModel.pairingCode = it },
                                placeholder = "482915",
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            )
                        }
                    }

                    PrimaryCtaButton(
                        text = if (viewModel.isPaired) "RE-PAIR WITH HP 1" else "PAIR WITH HP 1",
                        onClick = { viewModel.onPairClick(scope) },
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    )
                }
            }

            // ---- Section B: ADB Stream Session ----
            SectionCard(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    SectionHeader(
                        title = "ADB Stream Session",
                        subtitle = "scrcpy engine",
                        rightContent = {
                            Text(
                                text = "H.264 / AVC",
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                                fontFamily = CosmicType.jetBrainsMono,
                                modifier = Modifier
                                    .background(CosmicColors.BgPureBlack)
                                    .border(1.dp, CosmicColors.BorderHairline, RoundedCornerShape(6.dp))
                                    .clip(RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )

                    // Target endpoint (read-only IP) + connect port
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(0.58f)) {
                            MonoLabel("TARGET ADB ENDPOINT")
                            MonoReadOnly(
                                text = viewModel.ip,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(0.42f)) {
                            MonoLabel("CONNECT PORT")
                            MonoInput(
                                value = viewModel.connectPort,
                                onValueChange = { viewModel.connectPort = it },
                                placeholder = "41295",
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            )
                        }
                    }

                    // Resolution pills
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Max Resolution",
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                            Text(
                                text = when (viewModel.resolution) {
                                    "720P" -> "1280 × 720"
                                    "NATIVE" -> "2400 × 1080"
                                    else -> "1920 × 1080"
                                },
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted, fontSize = 10.sp),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                        }
                        SegmentedPills(
                            items = listOf("720P", "1080P", "NATIVE"),
                            selected = viewModel.resolution,
                            onSelect = { viewModel.setResolution(it) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                    }

                    // Frame rate pills
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Frame Rate",
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                            Text(
                                text = "SCRCPY --MAX-FPS",
                                style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted, fontSize = 10.sp),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                        }
                        SegmentedPills(
                            items = listOf("30 FPS", "60 FPS"),
                            selected = "${viewModel.fps} FPS",
                            onSelect = { viewModel.setFps(it.replace(" FPS", "").toIntOrNull() ?: 60) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                    }

                    // Bitrate slider
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Video Bitrate",
                                style = CosmicType.label.copy(color = CosmicColors.TextSecondary),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                            BitrateReadout(value = viewModel.bitrate, modifier = Modifier)
                        }
                        Slider(
                            value = viewModel.bitrate,
                            onValueChange = { viewModel.setBitrate(it) },
                            valueRange = 2f..16f,
                            steps = 28,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(0.dp)
                        ) {
                            Text(text = "2 Mbps", style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted, fontSize = 9.sp), fontFamily = CosmicType.jetBrainsMono)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(text = "8 Mbps (DEFAULT)", style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted, fontSize = 9.sp), fontFamily = CosmicType.jetBrainsMono)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(text = "16 Mbps", style = CosmicType.monoLabel.copy(color = CosmicColors.TextMuted, fontSize = 9.sp), fontFamily = CosmicType.jetBrainsMono)
                        }
                    }

                    // Feature switches
                    Column(modifier = Modifier.fillMaxWidth()) {
                        FeatureToggleRow(
                            title = "Remote Touch Control",
                            description = "Kendalikan layar HP 1 langsung dari HP 2",
                            checked = viewModel.remoteTouch,
                            onCheckedChange = { viewModel.toggleRemoteTouch(it) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        )
                        FeatureToggleRow(
                            title = "Turn Off HP 1 Screen",
                            description = "Hemat baterai HP 1 (layar fisik mati saat mirror)",
                            checked = viewModel.turnOffHostScreen,
                            onCheckedChange = { viewModel.toggleHostScreenOff(it) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        )
                        FeatureToggleRow(
                            title = "Forward Internal Audio",
                            description = "Teruskan audio internal Android 11+ ke HP 2",
                            checked = viewModel.forwardAudio,
                            onCheckedChange = { viewModel.toggleForwardAudio(it) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // ---- Sticky Bottom CTA Bar ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, top = 6.dp, bottom = 24.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
        ) {
            PrimaryCtaButton(
                text = "PUSH SERVER & START MIRROR",
                onClick = onStartMirror,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            )
        }
    }
}
