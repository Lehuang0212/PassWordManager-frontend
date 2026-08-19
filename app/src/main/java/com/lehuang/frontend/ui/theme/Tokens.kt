package com.lehuang.frontend.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

internal object ColorTokens {
    val LightOnPrimary = Color.White
    val LightPrimaryContainer = Color(0xFFC2EBDD)
    val LightOnPrimaryContainer = Color(0xFF002019)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE7EBE8)
    val LightOutlineVariant = Color(0xFFC5CAC7)
    val DarkOnPrimary = Color(0xFF00382F)
    val DarkPrimaryContainer = Color(0xFF005144)
    val DarkOnPrimaryContainer = Color(0xFFA6F2DD)
    val DarkSurfaceVariant = Color(0xFF303633)
    val DarkOutlineVariant = Color(0xFF404844)
}
