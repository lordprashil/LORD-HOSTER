package com.lord.hoster.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** OBSIDIAN palette: deep black base, violet accents, translucent purple glass. */
object Obsidian {
    val Background = Color(0xFF050409)
    val Surface = Color(0xFF0D0A16)
    val Primary = Color(0xFFA855F7)
    val PrimaryLight = Color(0xFFC4A5FF)
    val Violet = Color(0xFF7C3AED)
    val TextPrimary = Color(0xFFF2EEFF)
    val TextMuted = Color(0xFF8E85A8)
    val Danger = Color(0xFFFF7A95)
    val Success = Color(0xFF9BE8C0)
    val Warning = Color(0xFFF5D06F)
}

private val ObsidianScheme = darkColorScheme(
    primary = Obsidian.Primary,
    onPrimary = Color.White,
    secondary = Obsidian.Violet,
    background = Obsidian.Background,
    onBackground = Obsidian.TextPrimary,
    surface = Obsidian.Surface,
    onSurface = Obsidian.TextPrimary,
    surfaceVariant = Color(0x14A855F7),
    onSurfaceVariant = Obsidian.TextMuted,
    error = Obsidian.Danger,
    onError = Color.Black,
)

@Composable
fun HosterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ObsidianScheme, content = content)
}
