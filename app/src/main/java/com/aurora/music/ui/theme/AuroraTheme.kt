package com.aurora.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Matte Aurora v1.2.0 brand palette derived strictly from the Aurora app icon
 * (Ice-Cyan, Peak Mint, Ribbon Indigo, Crimson Heart) on deep obsidian surfaces — zero neon glow.
 */
object AuroraColors {
    val ObsidianBg = Color(0xFF08090C)
    val Surface = Color(0xFF15161C)
    val Elevated = Color(0xFF1E2028)
    val SurfaceElevated = Elevated
    val GlassBorder = Color(0x1FFFFFFF)
    val Cyan = Color(0xFF4CC9F0)
    val CyanAccent = Cyan
    val Mint = Color(0xFF4BE3AC)
    val MintAccent = Mint
    val Iris = Color(0xFF7B6EF6)
    val IrisAccent = Iris
    val Rose = Color(0xFFFA2D55)
    val RoseHeart = Rose
    val Amber = Color(0xFFF59E0B)
    val AmberStreak = Amber
    val TextPrimary = Color(0xFFF5F6FA)
    val TextSecondary = Color(0x9EF5F6FA)
    val TextMuted = Color(0x66F5F6FA)
}

private val AuroraTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.75).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.18).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.08).sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.sp,
    ),
)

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
        typography = AuroraTypography,
        content = content,
    )
}
