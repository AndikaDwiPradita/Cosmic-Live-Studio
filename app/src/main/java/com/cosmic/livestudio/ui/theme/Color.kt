package com.cosmic.livestudio.ui.theme

import androidx.compose.ui.graphics.Color

// ------------------------------------------------------------
// Monochrome OLED Dark Mode Palette (desain.html parity)
// ------------------------------------------------------------
object CosmicColors {
    // Pure black viewport / app background
    val BgPureBlack = Color(0xFF000000)

    // Surface cards (Hotspot Card, Section A, Section B)
    val SurfaceCard = Color(0xFF0A0A0A)

    // Elevated surface (input field, segmented control, secondary button)
    val SurfaceElevated = Color(0xFF111111)

    // Subtle 1dp border
    val BorderSubtle = Color(0xFF1F1F1F)

    // Active / focus / featured card border (white 20%)
    val BorderAccent = Color(0x33FFFFFF)

    // Primary text
    val TextPrimary = Color(0xFFFFFFFF)

    // Secondary / description text
    val TextSecondary = Color(0xFF8E8E93)

    // Muted / placeholder / inactive text
    val TextMuted = Color(0xFF48484A)

    // Accent white button (text black)
    val AccentWhite = Color(0xFFFFFFFF)
    val AccentWhiteOnText = Color(0xFF000000)

    // Status dot colors
    val StatusDotDisconnected = Color(0xFF8E8E93) // zinc-500
    val StatusDotPaired = Color(0xFFFFFFFF)
    val StatusDotStreaming = Color(0xFF000000) on white

    // Hairline border rgba(255,255,255,0.14)
    val BorderHairline = Color(0x24FFFFFF)

    // Switch off background
    val SwitchOffBg = Color(0xFF121212)
    val SwitchOffBorder = Color(0x26FFFFFF)
    val SwitchOffKnob = Color(0xFFB0B0B0) // zinc-400
}

val Color.onWhite: Color
    get() = Color(0xFF000000)
