package com.aurora.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AuroraColors {
    val ObsidianBg = Color(0xFF06070B)
    val Surface = Color(0xFF0E1018)
    val Elevated = Color(0xFF151824)
    val SurfaceElevated = Elevated
    val GlassBorder = Color(0x26FFFFFF)
    val Cyan = Color(0xFF5CE1E6)
    val CyanAccent = Cyan
    val Mint = Color(0xFF6EF3C5)
    val MintAccent = Mint
    val Iris = Color(0xFF8C7BFF)
    val IrisAccent = Iris
    val Rose = Color(0xFFFB7185)
    val RoseHeart = Rose
    val Amber = Color(0xFFFBBF24)
    val AmberStreak = Amber
    val TextPrimary = Color(0xFFF5F7FC)
    val TextSecondary = Color(0x99F5F7FC)
    val TextMuted = Color(0x66F5F7FC)
}

private val AuroraDarkColors = darkColorScheme(
    primary = AuroraColors.Cyan,
    secondary = AuroraColors.Mint,
    tertiary = AuroraColors.Iris,
    background = AuroraColors.ObsidianBg,
    surface = AuroraColors.Surface,
    onPrimary = Color(0xFF060910),
    onSecondary = Color(0xFF060910),
    onBackground = AuroraColors.TextPrimary,
    onSurface = AuroraColors.TextPrimary,
)

@Composable
fun AuroraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuroraDarkColors,
        content = content,
    )
}
