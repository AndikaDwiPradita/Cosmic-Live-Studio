package com.cosmic.livestudio.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.fontResource
import androidx.compose.ui.unit.FontWeight as ComposeFontWeight

// ------------------------------------------------------------
// Typography (desain.html parity)
//   FontSans  : Inter / Space Grotesk  (headings, labels, guides)
//   FontMono  : JetBrains Mono (bundled TTF)  (IP, port, code, FPS, bitrate, logs)
// ------------------------------------------------------------
object CosmicType {
    const val FontSans = "Inter"
    const val FontMono = "JetBrains Mono"

    val jetBrainsMono: FontFamily = FontFamily(
        fontResource(id = R.font.jetbrains_mono)
    )

    // Headings / section titles
    val heading = TextStyle(
        fontFamily = FontFamily(FontSans),
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = CosmicColors.TextPrimary,
        letterSpacing = 0.2.sp
    )

    // Section subtitle / small caps
    val subtitle = TextStyle(
        fontFamily = FontFamily(FontSans),
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        color = CosmicColors.TextMuted,
        letterSpacing = 0.5.sp
    )

    // Body description
    val body = TextStyle(
        fontFamily = FontFamily(FontSans),
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        color = CosmicColors.TextPrimary
    )

    // Label / caption
    val label = TextStyle(
        fontFamily = FontFamily(FontSans),
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        color = CosmicColors.TextSecondary,
        letterSpacing = 0.25.sp
    )

    // Monospace data values (IP, port, code, FPS, bitrate)
    val mono = TextStyle(
        fontFamily = jetBrainsMono,
        fontWeight = ComposeFontWeight.Bold,
        fontSize = 14.sp,
        color = CosmicColors.TextPrimary
    )

    // Monospace small (labels)
    val monoLabel = TextStyle(
        fontFamily = jetBrainsMono,
        fontWeight = ComposeFontWeight.Normal,
        fontSize = 10.sp,
        color = CosmicColors.TextSecondary,
        letterSpacing = 0.25.sp
    )

    // Monospace code / telemetry
    val monoCode = TextStyle(
        fontFamily = jetBrainsMono,
        fontWeight = ComposeFontWeight.Medium,
        fontSize = 12.sp,
        color = CosmicColors.TextPrimary
    )

    // Button text (mono bold)
    val button = TextStyle(
        fontFamily = jetBrainsMono,
        fontWeight = ComposeFontWeight.Bold,
        fontSize = 11.5.sp,
        color = CosmicColors.AccentWhiteOnText,
        letterSpacing = 0.15.sp
    )

    // Status badge text
    val status = TextStyle(
        fontFamily = jetBrainsMono,
        fontWeight = ComposeFontWeight.Bold,
        fontSize = 9.5.sp,
        color = CosmicColors.TextSecondary,
        letterSpacing = 0.3.sp
    )
}
