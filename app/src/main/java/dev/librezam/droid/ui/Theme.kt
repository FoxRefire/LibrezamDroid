package dev.librezam.droid.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object LibrezamColors {
    val Brand = Color(0xFF1A70D8)
    val BrandLight = Color(0xFF4F95EC)
    val Bg = Color(0xFF0E1014)
    val Surface = Color(0xFF171A21)
    val Surface2 = Color(0xFF1F232C)
    val Text = Color(0xFFF1F3F7)
    val Muted = Color(0xFF98A1B0)
    val Faint = Color(0xFF6B7383)
    val Error = Color(0xFFFFB15C)
    val Danger = Color(0xFFFF7A7A)
    val BrandSoft = Color(0x294F95EC)
    val Scrim = Color(0xDB0E1014)
}

private val scheme = darkColorScheme(
    primary = LibrezamColors.BrandLight,
    onPrimary = Color.White,
    background = LibrezamColors.Bg,
    onBackground = LibrezamColors.Text,
    surface = LibrezamColors.Surface,
    onSurface = LibrezamColors.Text,
    surfaceVariant = LibrezamColors.Surface2,
    onSurfaceVariant = LibrezamColors.Muted,
    error = LibrezamColors.Danger,
    outline = Color(0x22FFFFFF),
)

@Composable
fun LibrezamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
