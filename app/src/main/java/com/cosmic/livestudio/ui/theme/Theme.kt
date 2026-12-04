package com.cosmic.livestudio.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.cosmic.livestudio.ui.theme.CosmicType.jetBrainsMono

// ------------------------------------------------------------
// Jetpack Compose Theme (Monochrome OLED Dark Mode)
// Mirrors desain.html visual tokens exactly.
// ------------------------------------------------------------
@Composable
fun CosmicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> dynamicDarkColorScheme()
        else -> dynamicLightColorScheme()
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(
            h1 = CosmicType.heading.copy(fontSize = 16.sp),
            body1 = CosmicType.body,
            labelLarge = CosmicType.label,
            labelMedium = CosmicType.monoLabel,
            labelSmall = CosmicType.status,
            titleLarge = CosmicType.heading,
            titleMedium = CosmicType.subtitle,
            displaySmall = CosmicType.monoCode,
        ),
        fontFamily = jetBrainsMono,
        content = content
    )
}

// Pure-black scaffold background helper
@Composable
fun CosmicBackground(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.background(CosmicColors.BgPureBlack),
        content = content
    )
}
