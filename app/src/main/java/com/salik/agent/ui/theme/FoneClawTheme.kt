package com.salik.agent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object FcColors {
    val Bg = Color(0xFF0E1116)
    val BgAlt = Color(0xFF12141A)
    val Surface = Color(0xFF1A1D24)
    val SurfaceVariant = Color(0xFF232730)
    val Accent = Color(0xFF8C9EFF)
    val OnAccent = Color(0xFF10131A)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFFA8B0BD)
    val Green = Color(0xFF4CD964)
    val Red = Color(0xFFFF5E57)
    val Amber = Color(0xFFFFC857)
    val Cyan = Color(0xFF5CE1E6)
    val Border = Color(0xFF2A2F3A)
    val WeekendTint = Color(0xFFFF6B6B)
}

private val FcDarkColors = darkColorScheme(
    primary = FcColors.Accent,
    onPrimary = FcColors.OnAccent,
    background = FcColors.Bg,
    surface = FcColors.Surface,
    surfaceVariant = FcColors.SurfaceVariant,
    onBackground = FcColors.TextPrimary,
    onSurface = FcColors.TextPrimary,
    onSurfaceVariant = FcColors.TextSecondary,
    error = FcColors.Red,
    outlineVariant = FcColors.Border
)

@Composable
fun FoneClawTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FcDarkColors,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}
