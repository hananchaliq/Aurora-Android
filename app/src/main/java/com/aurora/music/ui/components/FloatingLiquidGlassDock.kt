package com.aurora.music.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.Track
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.auroraLiquidLoupeEffect
import com.aurora.music.ui.theme.auroraTactileClickable
import com.aurora.music.ui.theme.rememberDockPillRenderEffect
import com.aurora.music.ui.theme.rememberDockPillShader
import com.aurora.music.ui.theme.rememberLiquidLoupeShader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class AuroraTab(val index: Int, val defaultLabel: String) {
    HOME(0, "Beranda"),
    SEARCH(1, "Cari"),
    LIBRARY(2, "Pustaka"),
    PROFILE(3, "Kamu"),
}

private val miniAmbientPalette = listOf(
    Color(0xFF3E9AB8), // Soft Aurora Cyan
    Color(0xFF6B62C8), // Soft Iris
    Color(0xFF3BA88A), // Soft Mint
    Color(0xFFC25270), // Warm Rose
    Color(0xFFC68448), // Warm Amber
    Color(0xFF5676BA), // Deep Cobalt
)

private fun resolveTrackAmbientTint(track: Track): Color {
    val key = "${track.id}_${track.artist}"
    val idx = (key.hashCode() and Int.MAX_VALUE) % miniAmbientPalette.size
    return miniAmbientPalette[idx]
}

/**
 * Exterior-only subtle capsule elevation halo drawn strictly OUTSIDE the glass pill bounds
 * using `ClipOp.Difference` so ZERO dark pixels ever bleed into translucent glass interiors on API 26–32!
 */
private fun Modifier.exteriorGlassHalo(overLight: Boolean): Modifier = this.drawBehind {
    val r = size.height * 0.5f
    val baseAlpha = if (overLight) 0.08f else 0.24f
    val strokeW = 3.5.dp.toPx()
    val halfStroke = strokeW * 0.5f
    val interiorClip = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
    }
    clipPath(interiorClip, clipOp = ClipOp.Difference) {
        drawRoundRect(
            color = Color.Black.copy(alpha = baseAlpha),
            topLeft = Offset(-halfStroke, 3.dp.toPx() - halfStroke),
            size = Size(size.width + strokeW, size.height + strokeW),
            cornerRadius = CornerRadius(r + halfStroke, r + halfStroke),
            style = Stroke(width = strokeW),
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = baseAlpha * 0.45f),
            topLeft = Offset(-strokeW, 5.dp.toPx() - strokeW),
            size = Size(size.width + strokeW * 2f, size.height + strokeW * 2f),
            cornerRadius = CornerRadius(r + strokeW, r + strokeW),
            style = Stroke(width = strokeW),
        )
    }
}

/**
 * Unified Floating Liquid Glass Dock Host (Aurora v1.6.0 — 1:1 iOS Parity, Zero Water Ripple):
 * - Layer 1 (Mini-Player & Nav Bar glass): live GPU-blurred refracted backdrop on API 31+ with
 *   memoized RenderEffect (0 per-frame allocations during scroll) and clean frosted fallback on API 26–30.
 * - Layer 3 (Adaptive 114x80dp Liquid Loupe): 0% GPU/CPU at rest and during scroll; engages only on tab
 *   touch/drag or when `alwaysShowLens` is enabled, with Snell's Law bezel refraction and velocity jelly stretch.
 */
@Composable
fun FloatingLiquidGlassDockHost(
    backdropLayer: GraphicsLayer,
    selectedTab: AuroraTab,
    config: LiquidGlassConfig,
    currentTrack: Track?,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    progress: Float,
    showMiniPlayer: Boolean = true,
    physics: LiquidLoupePhysics = remember { LiquidLoupePhysics(initialTabIndex = selectedTab.index) },
    audioEnergy: Float = 0f,
    onSelectTab: (AuroraTab) -> Unit,
    onOpenFullPlayer: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val navBarInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val bottomMarginDp = LiquidLoupePhysics.bottomMarginDp(navBarInsetDp)
    val stripHeightDp = LiquidLoupePhysics.stripHeightDp(navBarInsetDp)

    val latestConfig by rememberUpdatedState(config)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestOnOpenFullPlayer by rememberUpdatedState(onOpenFullPlayer)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    // 1:1 immediate finger tracking during horizontal swipe; smooth spring rebound only on release!
    var isMiniSwiping by remember { mutableStateOf(false) }
    var miniSwipeOffsetX by remember { mutableFloatStateOf(0f) }
    val reboundMiniSwipeX by animateFloatAsState(
        targetValue = miniSwipeOffsetX,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow),
        label = "miniSwipeRebound",
    )
    val effectiveMiniSwipeX = if (isMiniSwiping) miniSwipeOffsetX else reboundMiniSwipeX

    LaunchedEffect(selectedTab.index) {
        physics.syncExternalTabSelection(selectedTab.index)
    }
    LaunchedEffect(config.alwaysShowLens) {
        physics.onConfigChanged(config.alwaysShowLens)
    }

    // 120Hz spring loop — automatically suspends at 0% CPU when settled!
    LaunchedEffect(physics.isAnimating) {
        if (!physics.isAnimating) return@LaunchedEffect
        var lastNanos = 0L
        while (physics.isAnimating) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 1f / 120f else (frameNanos - lastNanos) / 1_000_000_000f
                lastNanos = frameNanos
                physics.step(dt, latestConfig)
            }
        }
    }

    val dockOverlayLayer = rememberGraphicsLayer()
    val miniPillShader = rememberDockPillShader()
    val navPillShader = rememberDockPillShader()
    val loupeShader = rememberLiquidLoupeShader()

    var stripTopInRootPx by remember { mutableFloatStateOf(0f) }
    var stripLeftInRootPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(stripHeightDp.dp)
            .graphicsLayer { clip = false }
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                stripLeftInRootPx = pos.x
                stripTopInRootPx = pos.y
            },
    ) {
        val containerW = maxWidth.value
        val dockWDp = LiquidLoupePhysics.dockWidthDp(containerW)
        val trackWDp = max(40f, dockWDp - LiquidLoupePhysics.BAR_HORIZONTAL_INSET_DP * 2f)

        LaunchedEffect(trackWDp, config.alwaysShowLens) {
            physics.updateTrackWidthDp(trackWDp, config.alwaysShowLens)
        }

        val hasMini = showMiniPlayer && currentTrack != null
        val isLoupeVisible = physics.clampedMorph > 0.002f
        val morph = physics.clampedMorph
        val loupeScaleX = physics.loupeScaleX(config.loupePop)
        val loupeScaleY = physics.loupeScaleY(config.loupePop)
        val loupeBaseWDp = physics.loupeBaseWidthDp
        val loupeHalfWDp = physics.loupeHalfWidthDp
        val loupeCenterXDp = physics.loupeCenterXDp(containerW)
        val loupeCenterYDp = stripHeightDp - bottomMarginDp - LiquidLoupePhysics.BAR_HEIGHT_DP * 0.5f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
                .drawWithContent {
                    val activeMorph = physics.clampedMorph
                    if (activeMorph > 0.002f) {
                        val _pos = physics.posDp
                        val _sq = physics.squash
                        val _ov = physics.barOverscrollXDp
                        if (_pos.isFinite() && _sq.isFinite() && _ov.isFinite() && config.refraction.isFinite()) {
                            dockOverlayLayer.record {
                                this@drawWithContent.drawContent()
                            }
                        }
                        drawLayer(dockOverlayLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomMarginDp.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LiquidLoupePhysics.DOCK_GAP_DP.dp),
            ) {
                if (hasMini && currentTrack != null) {
                    FloatingLiquidMiniPlayer(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        isLoading = isLoading,
                        isLiked = isLiked,
                        progress = progress,
                        config = config,
                        backdropLayer = backdropLayer,
                        pillShader = miniPillShader,
                        dockWidth = dockWDp.dp,
                        pressScale = physics.miniPressScale,
                        swipeOffsetX = effectiveMiniSwipeX * 0.45f,
                        onBodyPressStart = {
                            isMiniSwiping = false
                            physics.updateMiniPlayerPressed(true)
                        },
                        onBodyDrag = { dxPx ->
                            isMiniSwiping = abs(dxPx) > 1f
                            miniSwipeOffsetX = dxPx
                        },
                        onBodyRelease = { totalDxPx, totalDyPx ->
                            isMiniSwiping = false
                            physics.updateMiniPlayerPressed(false)
                            val dxDp = with(density) { totalDxPx.toDp().value }
                            val dyDp = with(density) { totalDyPx.toDp().value }
                            when {
                                abs(dxDp) < 12f && abs(dyDp) < 12f -> {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    latestOnOpenFullPlayer()
                                }
                                dyDp < -28f -> {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    latestOnOpenFullPlayer()
                                }
                                dxDp < -52f -> {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnNext()
                                }
                                dxDp > 52f -> {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnPrevious()
                                }
                            }
                            miniSwipeOffsetX = 0f
                        },
                        onBodyCancel = {
                            isMiniSwiping = false
                            physics.updateMiniPlayerPressed(false)
                            miniSwipeOffsetX = 0f
                        },
                        onToggleLike = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            onToggleLike()
                        },
                        onTogglePlay = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            onTogglePlay()
                        },
                        onNext = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onNext()
                        },
                    )
                }

                FloatingLiquidGlassNavBar(
                    config = config,
                    physics = physics,
                    backdropLayer = backdropLayer,
                    pillShader = navPillShader,
                    dockWidth = dockWDp.dp,
                    trackWidth = trackWDp.dp,
                    onTabHovered = { idx ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        physics.triggerTabPop(idx)
                        val tab = AuroraTab.entries.getOrNull(idx)
                        if (tab != null && tab != selectedTab) {
                            latestOnSelectTab(tab)
                        }
                    },
                    onTabCommitted = { idx ->
                        physics.triggerTabPop(idx)
                        val tab = AuroraTab.entries.getOrNull(idx)
                        if (tab != null) {
                            if (tab != selectedTab) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                latestOnSelectTab(tab)
                            } else {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            }
                        }
                    },
                )
            }
        }

        // Layer 3: Overflowing Adaptive Crystal-Clear Snell's Law Liquid Loupe (0% GPU when resting!)
        if (isLoupeVisible) {
            val padMarginDp = 26f
            val boxWDp = loupeBaseWDp * loupeScaleX + padMarginDp * 2f
            val boxHDp = LiquidLoupePhysics.LOUPE_BASE_HEIGHT_DP * loupeScaleY + padMarginDp * 2f
            val boxLeftDp = loupeCenterXDp - boxWDp * 0.5f
            val boxTopDp = loupeCenterYDp - boxHDp * 0.5f

            val boxLeftPx = with(density) { boxLeftDp.dp.toPx() }
            val boxTopPx = with(density) { boxTopDp.dp.toPx() }
            val boxWPx = with(density) { boxWDp.dp.toPx() }
            val boxHPx = with(density) { boxHDp.dp.toPx() }

            val rootLeftPx = stripLeftInRootPx + boxLeftPx
            val rootTopPx = stripTopInRootPx + boxTopPx
            val backdropW = backdropLayer.size.width.toFloat().coerceAtLeast(boxWPx)
            val backdropH = backdropLayer.size.height.toFloat().coerceAtLeast(boxHPx)
            val upperMaxX = (boxWPx - 0.5f).coerceAtLeast(1.5f)
            val upperMaxY = (boxHPx - 0.5f).coerceAtLeast(1.5f)
            val validMinXPx = max(0.5f, -rootLeftPx + 0.5f).coerceAtMost(upperMaxX - 1f)
            val validMinYPx = max(0.5f, -rootTopPx + 0.5f).coerceAtMost(upperMaxY - 1f)
            val validMaxXPx = (backdropW - rootLeftPx - 0.5f).coerceIn(validMinXPx + 1f, upperMaxX)
            val validMaxYPx = (backdropH - rootTopPx - 0.5f).coerceIn(validMinYPx + 1f, upperMaxY)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && loupeShader != null) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(boxLeftPx.roundToInt(), boxTopPx.roundToInt()) }
                        .size(boxWDp.dp, boxHDp.dp)
                        .auroraLiquidLoupeEffect(
                            shader = loupeShader,
                            config = config,
                            widthPx = boxWPx,
                            heightPx = boxHPx,
                            validMinXPx = validMinXPx,
                            validMinYPx = validMinYPx,
                            validMaxXPx = validMaxXPx,
                            validMaxYPx = validMaxYPx,
                            density = density.density,
                            scaleX = loupeScaleX,
                            scaleY = loupeScaleY,
                            loupeHalfWDp = loupeHalfWDp,
                            morph = morph,
                        )
                        .drawBehind {
                            drawRect(if (config.overLight) Color(0xFFF2F5FC) else AuroraColors.ObsidianBg)
                            if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                                translate(left = -rootLeftPx, top = -rootTopPx) {
                                    drawLayer(backdropLayer)
                                }
                            }
                            if (dockOverlayLayer.size.width > 0 && dockOverlayLayer.size.height > 0) {
                                translate(left = -boxLeftPx, top = -boxTopPx) {
                                    drawLayer(dockOverlayLayer)
                                }
                            }
                        },
                )
            } else {
                // API 26–32 Crystal-Clear Optical Magnifying Loupe Fallback
                val capWDp = loupeBaseWDp * loupeScaleX
                val capHDp = LiquidLoupePhysics.LOUPE_BASE_HEIGHT_DP * loupeScaleY
                val capLeftPx = with(density) { (loupeCenterXDp - capWDp * 0.5f).dp.toPx() }
                val capTopPx = with(density) { (loupeCenterYDp - capHDp * 0.5f).dp.toPx() }
                val capRootLeftPx = stripLeftInRootPx + capLeftPx
                val capRootTopPx = stripTopInRootPx + capTopPx
                Box(
                    modifier = Modifier
                        .offset { IntOffset(capLeftPx.roundToInt(), capTopPx.roundToInt()) }
                        .size(capWDp.dp, capHDp.dp)
                        .graphicsLayer { alpha = morph }
                        .exteriorGlassHalo(config.overLight)
                        .clip(CircleShape)
                        .drawBehind {
                            drawRect(if (config.overLight) Color(0xFFF2F5FC) else AuroraColors.ObsidianBg)
                            scale(scaleX = 1.05f, scaleY = 1.05f, pivot = center) {
                                if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                                    translate(left = -capRootLeftPx, top = -capRootTopPx) {
                                        drawLayer(backdropLayer)
                                    }
                                }
                                if (dockOverlayLayer.size.width > 0 && dockOverlayLayer.size.height > 0) {
                                    translate(left = -capLeftPx, top = -capTopPx) {
                                        drawLayer(dockOverlayLayer)
                                    }
                                }
                            }
                        }
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (config.overLight) 0.24f else 0.16f),
                                    Color.Transparent,
                                    Color(0x22C8EBFF),
                                ),
                            ),
                        )
                        .border(
                            width = 2.0.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0x404CC9F0),
                                    Color(0x36FA2D55),
                                    Color(0x364BE3AC),
                                    Color(0x407B6EF6),
                                    Color(0x404CC9F0),
                                ),
                            ),
                            shape = CircleShape,
                        )
                        .border(
                            width = 1.15.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.80f),
                                    Color.White.copy(alpha = 0.28f),
                                    Color.White.copy(alpha = 0.74f),
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingLiquidMiniPlayer(
    track: Track,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    progress: Float,
    config: LiquidGlassConfig,
    backdropLayer: GraphicsLayer,
    pillShader: android.graphics.RuntimeShader?,
    dockWidth: Dp,
    pressScale: Float,
    swipeOffsetX: Float,
    onBodyPressStart: () -> Unit,
    onBodyDrag: (Float) -> Unit,
    onBodyRelease: (Float, Float) -> Unit,
    onBodyCancel: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val density = LocalDensity.current
    var pillLeftInRoot by remember { mutableFloatStateOf(0f) }
    var pillTopInRoot by remember { mutableFloatStateOf(0f) }
    var pillWidthPx by remember { mutableFloatStateOf(0f) }
    var pillHeightPx by remember { mutableFloatStateOf(0f) }

    val primaryFG = if (config.overLight) Color(0xFF0B0D14) else Color.White
    val secondaryFG = if (config.overLight) Color(0xAD0F172A) else Color.White.copy(alpha = 0.72f)
    val clampedProgress = progress.coerceIn(0f, 1f)
    val ambientTint = remember(track.id, track.artist) { resolveTrackAmbientTint(track) }

    Box(
        modifier = Modifier
            .width(dockWidth)
            .height(LiquidLoupePhysics.MINI_HEIGHT_DP.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                translationX = swipeOffsetX
            }
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                pillLeftInRoot = p.x
                pillTopInRoot = p.y
                pillWidthPx = coords.size.width.toFloat()
                pillHeightPx = coords.size.height.toFloat()
            }
            .exteriorGlassHalo(config.overLight)
            .clip(CircleShape),
    ) {
        // LAYER 1: Live GPU blurred + curved-edge refracted glass backdrop with subtle music-player ambient tint
        LiquidGlassPillBackdrop(
            backdropLayer = backdropLayer,
            pillShader = pillShader,
            config = config,
            pillLeftProvider = { pillLeftInRoot },
            pillTopProvider = { pillTopInRoot },
            pillWidthPx = pillWidthPx,
            pillHeightPx = pillHeightPx,
            density = density.density,
            ambientTint = ambientTint,
            ambientStrength = if (config.overLight) 0.06f else 0.11f,
        )

        // LAYER 2: Crisp Music-Player Foreground (clean 42dp artwork + marquee + spring controls + bottom hairline progress)
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Interactive left+center area (tap to open, 1:1 horizontal swipe to skip, swipe up to expand)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(track.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startX = down.position.x
                                val startY = down.position.y
                                onBodyPressStart()
                                var lastX = startX
                                var lastY = startY
                                var cancelled = false
                                var lockedHorizontal = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        lastX = change.position.x
                                        lastY = change.position.y
                                        if (lockedHorizontal) change.consume()
                                        break
                                    }
                                    lastX = change.position.x
                                    lastY = change.position.y
                                    val dx = lastX - startX
                                    val dy = lastY - startY
                                    if (!lockedHorizontal && abs(dx) > 10f && abs(dx) > abs(dy)) {
                                        lockedHorizontal = true
                                    }
                                    if (lockedHorizontal) {
                                        change.consume()
                                        onBodyDrag(dx)
                                    } else {
                                        onBodyDrag(0f)
                                        if (change.isConsumed) {
                                            cancelled = true
                                            break
                                        }
                                    }
                                }
                                if (cancelled) {
                                    onBodyCancel()
                                } else {
                                    onBodyRelease(lastX - startX, lastY - startY)
                                }
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Clean unobstructed 42dp cover art with subtle 1px neutral glass rim
                    AsyncImage(
                        model = track.upgradedArtworkUrl(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuroraColors.Elevated)
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Text(
                            text = track.title,
                            color = primaryFG,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val fadeW = 14.dp.toPx().coerceAtMost(size.width * 0.16f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startX = size.width - fadeW,
                                            endX = size.width,
                                        ),
                                        topLeft = Offset(size.width - fadeW, 0f),
                                        size = Size(fadeW, size.height),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    repeatDelayMillis = 2200,
                                    initialDelayMillis = 1200,
                                    spacing = MarqueeSpacing(32.dp),
                                    velocity = 32.dp,
                                ),
                        )
                        Text(
                            text = track.artist,
                            color = secondaryFG,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Trailing Tactile Spring Controls (Heart, Solid Play/Pause Circle, Next)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 40.dp)
                            .auroraTactileClickable(pressedScale = 0.84f, onClick = onToggleLike),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Sukai",
                            tint = if (isLiked) AuroraColors.Rose else primaryFG.copy(alpha = 0.92f),
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(37.dp)
                            .auroraTactileClickable(pressedScale = 0.86f, onClick = onTogglePlay)
                            .clip(CircleShape)
                            .background(if (config.overLight) Color.Black else Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = if (config.overLight) Color.White else Color.Black,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(17.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Jeda" else "Putar",
                                tint = if (config.overLight) Color.White else Color.Black,
                                modifier = Modifier
                                    .size(20.dp)
                                    .offset(x = if (isPlaying) 0.dp else 1.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 40.dp)
                            .auroraTactileClickable(pressedScale = 0.84f, onClick = onNext),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "Berikutnya",
                            tint = primaryFG,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }

            // Clean bottom hairline progress bar hugging the pill curve
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 2.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(primaryFG.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedProgress.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(primaryFG.copy(alpha = 0.90f)),
                )
            }
        }
    }
}

@Composable
private fun FloatingLiquidGlassNavBar(
    config: LiquidGlassConfig,
    physics: LiquidLoupePhysics,
    backdropLayer: GraphicsLayer,
    pillShader: android.graphics.RuntimeShader?,
    dockWidth: Dp,
    trackWidth: Dp,
    onTabHovered: (Int) -> Unit,
    onTabCommitted: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val tabs = AuroraTab.entries
    val tabWidthDp = max(1f, trackWidth.value / tabs.size.toFloat())
    val latestOnHovered by rememberUpdatedState(onTabHovered)
    val latestOnCommitted by rememberUpdatedState(onTabCommitted)

    var barLeftInRoot by remember { mutableFloatStateOf(0f) }
    var barTopInRoot by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }

    val inactiveColor = if (config.overLight) Color(0x8F0F172A) else Color.White.copy(alpha = 0.64f)
    val activeColor = if (config.overLight) Color(0xFF0B0D14) else Color.White
    val restPillColor = if (config.overLight) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.16f)

    Box(
        modifier = Modifier
            .width(dockWidth)
            .height(LiquidLoupePhysics.BAR_HEIGHT_DP.dp)
            .graphicsLayer {
                translationX = physics.barOverscrollXDp.dp.toPx()
                scaleX = physics.barElasticScaleX * physics.barTapScale
                scaleY = physics.barElasticScaleY * physics.barTapScale
            }
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                barLeftInRoot = p.x
                barTopInRoot = p.y
                barWidthPx = coords.size.width.toFloat()
                barHeightPx = coords.size.height.toFloat()
            }
            .exteriorGlassHalo(config.overLight)
            .clip(CircleShape),
    ) {
        // LAYER 1: Live GPU Blurred + Curved-Edge Refracted Glass Backdrop ONLY (zero distortion on icons!)
        LiquidGlassPillBackdrop(
            backdropLayer = backdropLayer,
            pillShader = pillShader,
            config = config,
            pillLeftProvider = { barLeftInRoot },
            pillTopProvider = { barTopInRoot },
            pillWidthPx = barWidthPx,
            pillHeightPx = barHeightPx,
            density = density.density,
        )

        // LAYER 2: Borderless Resting Pill + 4 Exact Custom Vector Tabs + Continuous 120Hz Gesture Track
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LiquidLoupePhysics.BAR_HORIZONTAL_INSET_DP.dp)
                .pointerInput(trackWidth) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downLocalXDp = with(density) { down.position.x.toDp().value }
                        physics.handleDragChanged(downLocalXDp) { idx -> latestOnHovered(idx) }

                        var lastLocalXDp = downLocalXDp
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastLocalXDp = with(density) { change.position.x.toDp().value }
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            change.consume()
                            physics.handleDragChanged(lastLocalXDp) { idx -> latestOnHovered(idx) }
                        }
                        if (cancelled) {
                            physics.cancelActiveTouch()
                        } else {
                            physics.handleDragEnded(lastLocalXDp) { targetIdx -> latestOnCommitted(targetIdx) }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Borderless resting translucent active pill (melts smoothly into the overflowing Liquid Loupe!)
            Box(
                modifier = Modifier
                    .offset { IntOffset(physics.posDp.dp.toPx().roundToInt(), 0) }
                    .width(tabWidthDp.dp)
                    .height(LiquidLoupePhysics.TRACK_HEIGHT_DP.dp)
                    .graphicsLayer {
                        scaleX = physics.restPillScaleX
                        scaleY = physics.restPillScaleY
                        alpha = physics.restPillOpacity
                    }
                    .clip(CircleShape)
                    .background(restPillColor),
            )

            // 4 Crisp Navigation Items (Pure White Active — Exact iOS `AuroraTabIcon` + 11.5sp Labels)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LiquidLoupePhysics.TRACK_HEIGHT_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isHighlighted = (physics.hoveredIndex ?: physics.activeIndex) == idx
                    val isLensHover = physics.hoveredIndex == idx
                    val isPopping = physics.tabTapBounceIndex == idx
                    val fgColor = if (isHighlighted) activeColor else inactiveColor
                    val label = config.labels.getOrNull(idx)?.ifBlank { tab.defaultLabel } ?: tab.defaultLabel

                    val iconPopScale by animateFloatAsState(
                        targetValue = if (isPopping) 1.16f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
                        label = "tabPop_$idx",
                    )
                    val hoverScale by animateFloatAsState(
                        targetValue = if (isLensHover) 1.08f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
                        label = "tabHover_$idx",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = hoverScale
                                scaleY = hoverScale
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        AuroraTabIcon(
                            tab = tab,
                            isActive = isHighlighted,
                            tint = fgColor,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconPopScale
                                scaleY = iconPopScale
                            },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = fgColor,
                            fontSize = 11.sp,
                            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                            letterSpacing = (-0.1).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Draws the live scrolling `backdropLayer` aligned to the pill's screen coordinates and applies:
 * - API 33+: Memoized GPU Gaussian Blur + AGSL `DOCK_PILL_GLASS_AGSL`
 * - API 31–32: Memoized Native GPU Blur + Compose Canvas glass tint & 152deg specular rim
 * - API 26–30: Refined frosted obsidian glass surface + 152deg specular rim
 */
@Composable
private fun LiquidGlassPillBackdrop(
    backdropLayer: GraphicsLayer,
    pillShader: android.graphics.RuntimeShader?,
    config: LiquidGlassConfig,
    pillLeftProvider: () -> Float,
    pillTopProvider: () -> Float,
    pillWidthPx: Float,
    pillHeightPx: Float,
    density: Float,
    ambientTint: Color = Color.Transparent,
    ambientStrength: Float = 0f,
) {
    val hasAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pillShader != null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val cachedRenderEffect = rememberDockPillRenderEffect(
            shader = pillShader,
            config = config,
            widthPx = pillWidthPx,
            heightPx = pillHeightPx,
            density = density,
            ambientTint = ambientTint,
            ambientStrength = ambientStrength,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    renderEffect = cachedRenderEffect
                }
                .drawBehind {
                    drawRect(if (config.overLight) Color(0xFFF2F5FC) else AuroraColors.ObsidianBg)
                    if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                        translate(left = -pillLeftProvider(), top = -pillTopProvider()) {
                            drawLayer(backdropLayer)
                        }
                    }
                },
        )
    }

    if (!hasAgsl) {
        val tintAlpha = (config.tintOpacity / 100f).coerceIn(0.18f, 0.85f)
        val fallbackFill = if (config.overLight) {
            Color(0xFFF6F8FC).copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) tintAlpha else (tintAlpha + 0.42f).coerceAtMost(0.92f))
        } else {
            Color(0xFF16161C).copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (tintAlpha + 0.14f).coerceAtMost(0.76f) else (tintAlpha + 0.46f).coerceAtMost(0.90f))
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fallbackFill)
                .then(
                    if (ambientStrength > 0.001f) {
                        Modifier.background(ambientTint.copy(alpha = ambientStrength.coerceIn(0f, 0.16f)))
                    } else {
                        Modifier
                    },
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (config.overLight) 0.22f else 0.09f),
                            Color.Transparent,
                            Color.White.copy(alpha = if (config.overLight) 0.10f else 0.04f),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (config.overLight) 0.90f else 0.54f),
                            Color.White.copy(alpha = if (config.overLight) 0.25f else 0.20f),
                            Color.White.copy(alpha = if (config.overLight) 0.85f else 0.48f),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(pillWidthPx.coerceAtLeast(1f) * 0.47f, pillHeightPx.coerceAtLeast(1f) * 0.88f),
                    ),
                    shape = CircleShape,
                ),
        )
    }
}
