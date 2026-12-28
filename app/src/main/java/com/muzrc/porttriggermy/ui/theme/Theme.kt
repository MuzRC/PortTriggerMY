package com.muzrc.porttriggermy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PortTriggerColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = BgDark,
    primaryContainer = AccentCyanContainer,
    onPrimaryContainer = AccentCyan,
    secondary = StatusSuccessAccent,
    onSecondary = BgDark,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    outline = BorderDark,
    error = StatusErrorAccent,
    onError = BgDark
)

@Composable
fun PortTriggerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PortTriggerColorScheme,
        typography = PortTriggerTypography,
        content = content
    )
}
