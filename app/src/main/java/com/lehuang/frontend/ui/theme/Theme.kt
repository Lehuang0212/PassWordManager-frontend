package com.lehuang.frontend.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = TrustGreenDark,
    onPrimary = ColorTokens.DarkOnPrimary,
    primaryContainer = ColorTokens.DarkPrimaryContainer,
    onPrimaryContainer = ColorTokens.DarkOnPrimaryContainer,
    secondary = UtilityBlueDark,
    tertiary = WarmAccentDark,
    background = DarkCanvas,
    surface = DarkSurface,
    surfaceVariant = ColorTokens.DarkSurfaceVariant,
    outlineVariant = ColorTokens.DarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = TrustGreen,
    onPrimary = ColorTokens.LightOnPrimary,
    primaryContainer = ColorTokens.LightPrimaryContainer,
    onPrimaryContainer = ColorTokens.LightOnPrimaryContainer,
    secondary = UtilityBlue,
    tertiary = WarmAccent,
    background = Paper,
    surface = ColorTokens.LightSurface,
    surfaceVariant = ColorTokens.LightSurfaceVariant,
    outlineVariant = ColorTokens.LightOutlineVariant,
    onBackground = Ink,
    onSurface = Ink,
)

@Composable
fun FrontendTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
