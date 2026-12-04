package com.cosmic.livestudio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.cosmic.livestudio.ui.theme.CosmicColors
import com.cosmic.livestudio.ui.theme.CosmicType

// ------------------------------------------------------------
// Bottom Sheet Modal: "Setup HP 1 (Tanpa Aplikasi)"
// Mirrors desain.html help-modal-backdrop
// ------------------------------------------------------------
@Composable
fun SetupGuideSheet(
    visible: Boolean,
    onClose: () -> Unit,
    onUnderstood: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    // Backdrop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000).copy(alpha = 0.80f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .width(1.dp)
                .background(Color.Transparent)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CosmicColors.SurfaceCard)
                .border(
                    top = 1.dp,
                    color = Color(0xFF000000).copy(alpha = 0.25f),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                )
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(bottom = 32.dp)
                .padding(horizontal = 20.dp, top = 20.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
        ) {
            // Drag handle
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(40.dp, 4.dp)
                        .background(Color(0xFF000000).copy(alpha = 0.25f))
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ANDROID 11+ WIRELESS ADB",
                        style = CosmicType.subtitle,
                        fontFamily = CosmicType.jetBrainsMono
                    )
                    Text(
                        text = "Setup HP 1 (Tanpa Aplikasi)",
                        style = CosmicType.heading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                        fontFamily = CosmicType.jetBrainsMono,
                        color = CosmicColors.TextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp, 32.dp)
                        .background(CosmicColors.BgPureBlack)
                        .border(1.dp, CosmicColors.BorderSubtle, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        style = CosmicType.button.copy(color = CosmicColors.TextMuted),
                        fontFamily = CosmicType.jetBrainsMono
                    )
                }
            }

            // Description
            Text(
                text = "HP 1 tidak perlu menginstal aplikasi apa pun. Cukup ikuti 3 langkah berikut di HP 1 sebelum menghubungkan dari HP 2:",
                style = CosmicType.label.copy(color = CosmicColors.TextSecondary),
                fontFamily = CosmicType.jetBrainsMono,
                lineHeight = 20.sp
            )

            // 3 numbered steps
            val steps = listOf(
                Pair("1", "Aktifkan Hotspot HP 1 atau sambungkan kedua HP ke jaringan Wi-Fi yang sama."),
                Pair("2", "Buka Opsi Pengembang &gt; aktifkan Proses Debug Nirkabel (Wireless Debugging)."),
                Pair("3", "Ketuk \"Pasangkan perangkat dengan kode\" di HP 1, lalu masukkan IP, Port, dan Kode Pairing di HP 2.")
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
            ) {
                steps.forEachIndexed { index, (num, text) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp, 24.dp)
                                .background(CosmicColors.AccentWhite)
                                .clip(RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = num,
                                style = CosmicType.button.copy(color = CosmicColors.AccentWhiteOnText),
                                fontFamily = CosmicType.jetBrainsMono
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = text,
                            style = CosmicType.mono.copy(color = CosmicColors.TextSecondary),
                            fontFamily = CosmicType.jetBrainsMono
                        )
                    }
                }
            }

            // MENGERTI button
            PrimaryCtaButton(
                text = "MENGERTI",
                onClick = onUnderstood,
                modifier = Modifier.fillMaxWidth().height(44.dp)
            )
        }
    }
}

// Reuse primary button for sheet
@Composable
fun SheetPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(CosmicColors.AccentWhite)
            .clip(RoundedCornerShape(12.dp)),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = CosmicColors.AccentWhite,
            contentColor = CosmicColors.AccentWhiteOnText
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = text,
            style = CosmicType.button.copy(color = CosmicColors.AccentWhiteOnText),
            fontFamily = CosmicType.jetBrainsMono
        )
    }
}
