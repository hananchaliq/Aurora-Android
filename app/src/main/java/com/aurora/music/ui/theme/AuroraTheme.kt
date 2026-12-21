package com.aurora.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Exact 1:1 port of Aurora iOS `AuralysTheme` (DesignTokens.swift).
 * Matte deep obsidian canvas + official icon-derived accents — zero generic Material 3 slop, zero alay neon glow.
 */
object AuroraColors {
    val ObsidianBg = Color(0xFF08090C)        // 0.031, 0.035, 0.047
    val Surface = Color(0xFF15161C)           // 0.082, 0.086, 0.110
    val Elevated = Color(0xFF1E2028)          // 0.118, 0.125, 0.157
    val SurfaceElevated = Elevated
    val DeepSurface = Color(0xFF0E0F14)       // 0.055, 0.060, 0.078
    val HairlineBorder = Color(0x14FFFFFF)    // white @ 8%
    val GlassBorder = Color(0x1FFFFFFF)       // white @ 12%

    // Strictly derived from Aurora icon.png (#4CC9F0, #4BE3AC, #7B6EF6, #FA2D55)
    val Cyan = Color(0xFF4CC9F0)
    val CyanAccent = Cyan
    val Mint = Color(0xFF4BE3AC)
    val MintAccent = Mint
    val Iris = Color(0xFF7B6EF6)
    val IrisAccent = Iris
    val Rose = Color(0xFFFA2D55)
    val RoseHeart = Rose
    val StreakFlame = Color(0xFFFF7038)
    val StreakFlameTop = Color(0xFFFFB840)
    val Amber = StreakFlame
    val AmberStreak = StreakFlame
    val SpotifyGreen = Color(0xFF1ED760)
    val SwitchGreen = Color(0xFF33D673)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xADFFFFFF)     // white @ 68%
    val TextTertiary = Color(0x73FFFFFF)      // white @ 45%
    val TextMuted = TextTertiary

    // Bottom clearance matching iOS `AuralysTheme`
    val BottomInsetWithMiniPlayer = 172.dp
    val BottomInsetTabOnly = 102.dp
}

/**
 * Tabular numeral TextStyle (`tnum`) preventing jitter on player clocks, durations, counts, and track indices.
 */
val TabularTextStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * Instagram/Threads-grade typography scale aligned 1:1 with Aurora iOS v1.6.0 (ZERO sub-11sp text!).
 */
object AuroraType {
    val screenTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.55).sp,
    )
    val sectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.35).sp,
    )
    val cardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
    )
    val body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.08).sp,
    )
    val subhead = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.05).sp,
    )
    val caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    )
    val micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.05.sp,
    )
}

private val AuroraTypography = Typography(
    displaySmall = AuroraType.screenTitle,
    headlineLarge = AuroraType.screenTitle,
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.45).sp,
    ),
    titleLarge = AuroraType.sectionTitle,
    titleMedium = AuroraType.cardTitle,
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = AuroraType.body,
    bodyMedium = AuroraType.subhead,
    bodySmall = AuroraType.caption,
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.04.sp,
    ),
    labelSmall = AuroraType.micro,
)

private val AuroraDarkColors = darkColorScheme(
    primary = AuroraColors.Cyan,
    secondary = AuroraColors.Mint,
    tertiary = AuroraColors.Iris,
    background = AuroraColors.ObsidianBg,
    surface = AuroraColors.Surface,
    surfaceVariant = AuroraColors.Elevated,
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

/**
 * Tactile iOS spring press modifier (1:1 `TactileGlassPressStyle` / `TactileBounceButtonStyle`).
 */
fun Modifier.auroraTactileClickable(
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "tactileScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/**
 * Exact iOS-style sleek pill toggle switch (replaces chunky Material 3 Switch).
 */
@Composable
fun AuroraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = AuroraColors.Cyan,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else Color(0xFF2D303B),
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "switchThumb",
    )
    Box(
        modifier = modifier
            .width(46.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * Exact 1:1 iOS 26 Capsule Slider (4.5dp rounded track + crisp 30×18dp white pill thumb,
 * zero Material 3 chunky track gap or stop-indicator dots).
 */
@Composable
fun AuroraSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    activeTrackColor: Color = Color.White,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(valueRange)
    val latestSteps by rememberUpdatedState(steps)
    val density = LocalDensity.current
    val halfThumbPx = with(density) { 15.dp.toPx() }
    var widthPx by remember { mutableIntStateOf(1) }

    fun mapXToValue(x: Float): Float {
        val usable = (widthPx - halfThumbPx * 2f).coerceAtLeast(1f)
        val rawFrac = ((x - halfThumbPx) / usable).coerceIn(0f, 1f)
        val snappedFrac = if (latestSteps > 0) {
            val intervals = latestSteps + 1
            (rawFrac * intervals).roundToInt().toFloat() / intervals.toFloat()
        } else {
            rawFrac
        }
        return latestRange.start + snappedFrac * (latestRange.endInclusive - latestRange.start)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    latestOnChange(mapXToValue(offset.x))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> latestOnChange(mapXToValue(offset.x)) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestOnChange(mapXToValue(change.position.x))
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            val trackH = 4.6.dp.toPx()
            val thumbW = 30.dp.toPx()
            val thumbH = 18.dp.toPx()
            val halfThumbW = thumbW * 0.5f
            val cy = size.height * 0.5f
            val usableW = (size.width - thumbW).coerceAtLeast(1f)
            val thumbCenterX = halfThumbW + usableW * fraction

            // Inactive track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.18f),
                topLeft = Offset(0f, cy - trackH * 0.5f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
            )
            // Active track
            drawRoundRect(
                color = activeTrackColor,
                topLeft = Offset(0f, cy - trackH * 0.5f),
                size = Size(thumbCenterX.coerceAtLeast(trackH), trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
            )
            // Subtle shadow under iOS pill thumb
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.36f),
                topLeft = Offset(thumbCenterX - halfThumbW, cy - thumbH * 0.5f + 2.dp.toPx()),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
            )
            // Crisp pure white iOS 26 capsule thumb
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(thumbCenterX - halfThumbW, cy - thumbH * 0.5f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
            )
        }
    }
}

@Composable
fun AuroraHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.65.dp)
            .background(AuroraColors.HairlineBorder),
    )
}
