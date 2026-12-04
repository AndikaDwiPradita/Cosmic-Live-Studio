package com.cosmic.livestudio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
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
    val view = LocalContext.current
    SideEffect {
        // Force pure-black OLED background regardless of dynamic scheme
        val window = view.window
        if (window != null) {
            window.decorView.background = androidx.compose.ui.platform.toAndroidColor(CosmicColors.BgPureBlack)
        }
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
    androidx.compose.foundation.Background(
        color = CosmicColors.BgPureBlack,
        content = content
    )
}
