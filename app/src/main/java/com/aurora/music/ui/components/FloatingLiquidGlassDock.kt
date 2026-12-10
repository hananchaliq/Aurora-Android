package com.aurora.music.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.aurora.music.data.LrcParser
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.auroraDockPillBackdropEffect
import com.aurora.music.ui.theme.auroraLiquidLoupeEffect
import com.aurora.music.ui.theme.rememberDockPillShader
import com.aurora.music.ui.theme.rememberLiquidLoupeShader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class AuroraTab(val index: Int, val defaultLabel: String, val icon: ImageVector) {
    HOME(0, "Beranda", Icons.Rounded.Home),
    SEARCH(1, "Cari", Icons.Rounded.Search),
    LIBRARY(2, "Pustaka", Icons.Rounded.LibraryMusic),
    PROFILE(3, "Kamu", Icons.Rounded.Person),
}

internal fun resolveDynamicIslandLyricLine(
    track: Track,
    lyrics: TrackLyrics?,
    currentTimeSeconds: Double,
    lyricsTimingOffsetSeconds: Float = 0f,
): String {
    if (lyrics == null || lyrics.lines.isEmpty()) return track.title
    val adjustedTime = (currentTimeSeconds + lyricsTimingOffsetSeconds).coerceAtLeast(0.0)
    val idx = if (lyrics.isSynced) LrcParser.findActiveIndex(lyrics.lines, adjustedTime) else 0
    return lyrics.lines.getOrNull(idx.coerceAtLeast(0))?.text ?: track.title
}

@Composable
fun DynamicIslandLyricsPill(
    visible: Boolean,
    track: Track?,
    lyrics: TrackLyrics?,
    currentTimeSeconds: Double,
    lyricsTimingOffsetSeconds: Float = 0f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || track == null) return
    val activeLine = remember(lyrics, currentTimeSeconds, lyricsTimingOffsetSeconds, track) {
        resolveDynamicIslandLyricLine(
            track = track,
            lyrics = lyrics,
            currentTimeSeconds = currentTimeSeconds,
            lyricsTimingOffsetSeconds = lyricsTimingOffsetSeconds,
        )
    }

    Row(
        modifier = modifier
            .padding(top = 6.dp, start = 16.dp, end = 16.dp)
            .shadow(14.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(Color(0xE00A0C12))
            .border(0.75.dp, Color(0x28FFFFFF), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AsyncImage(
            model = track.upgradedArtworkUrl(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape),
        )
        Text(
            text = activeLine,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Unified 1:1 iOS 26 Floating Liquid Glass Dock Host:
 * - Layer 1: Live blurred & curved-edge refracted scrolling `backdropLayer` inside the 60dp Capsule Mini-Player
 *            and 62dp Capsule Bottom Navbar (separated by exact 10dp gap — NEVER distorts foreground icons/text!)
 * - Layer 2: Crisp foreground controls (top hairline progress bar, artwork + live bars, marquee title, white play circle,
 *            borderless resting translucent pill, and 4 custom vector `AuroraTabIcon` items with pure white active color)
 * - Layer 3: Overflowing 114x80dp Crystal-Clear Snell's Law Liquid Loupe floating ABOVE the 62dp bar with 120Hz spring
 *            physics, velocity jelly squash & stretch, rubber-band overscroll, RGB chromatic bezel dispersion, and haptics!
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

    val physics = remember { LiquidLoupePhysics(initialTabIndex = selectedTab.index) }
    val latestConfig by rememberUpdatedState(config)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestOnOpenFullPlayer by rememberUpdatedState(onOpenFullPlayer)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    var miniSwipeOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedMiniSwipeX by animateFloatAsState(
        targetValue = miniSwipeOffsetX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "miniSwipeX",
    )

    // Sync external tab changes & config toggles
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
    // Independent RuntimeShader instances per glass pill prevent any per-frame uniform race!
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
        val morph = physics.clampedMorph
        val loupeScaleX = physics.loupeScaleX(config.loupePop)
        val loupeScaleY = physics.loupeScaleY(config.loupePop)
        val loupeCenterXDp = physics.loupeCenterXDp(containerW)
        val loupeCenterYDp = stripHeightDp - bottomMarginDp - LiquidLoupePhysics.BAR_HEIGHT_DP * 0.5f

        // Layers 1 + 2: Glass Pill Backdrops + Razor-Sharp Foreground Controls.
        // At rest (morph == 0): zero offscreen copy! While Loupe is active: re-records cleanly at 120Hz!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
                .drawWithContent {
                    val activeMorph = physics.clampedMorph
                    if (activeMorph > 0.002f) {
                        // Read live spring & config values so every 120Hz glide or settings tweak invalidates dockOverlayLayer cleanly
                        val _pos = physics.posDp
                        val _sq = physics.squash
                        val _rip = physics.touchRippleProgress
                        if (_pos.isFinite() && _sq.isFinite() && _rip.isFinite() && config.refraction.isFinite()) {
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
                        swipeOffsetX = animatedMiniSwipeX * 0.3f,
                        rippleProgress = physics.touchRippleProgress,
                        rippleEnergy = physics.touchRippleEnergy,
                        rippleRootX = stripLeftInRootPx + with(density) { physics.touchRippleX.dp.toPx() },
                        rippleRootY = stripTopInRootPx + with(density) { physics.touchRippleY.dp.toPx() },
                        onBodyPressStart = { xInRoot, yInRoot ->
                            val rx = with(density) { (xInRoot - stripLeftInRootPx).toDp().value }
                            val ry = with(density) { (yInRoot - stripTopInRootPx).toDp().value }
                            physics.setMiniPlayerPressed(true, rx, ry)
                        },
                        onBodyDrag = { xInRoot, yInRoot, dxPx ->
                            val rx = with(density) { (xInRoot - stripLeftInRootPx).toDp().value }
                            val ry = with(density) { (yInRoot - stripTopInRootPx).toDp().value }
                            physics.updateTouchRipplePosition(rx, ry)
                            miniSwipeOffsetX = dxPx
                        },
                        onBodyRelease = { totalDxPx, totalDyPx ->
                            physics.setMiniPlayerPressed(false)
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
                            physics.setMiniPlayerPressed(false)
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
                    selectedTab = selectedTab,
                    config = config,
                    physics = physics,
                    backdropLayer = backdropLayer,
                    pillShader = navPillShader,
                    dockWidth = dockWDp.dp,
                    trackWidth = trackWDp.dp,
                    stripLeftInRootPx = stripLeftInRootPx,
                    stripTopInRootPx = stripTopInRootPx,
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

        // Layer 3: Overflowing 114×80dp Crystal-Clear Snell's Law Liquid Loupe (renders ABOVE the 62dp bar!)
        // Draws live full-screen `backdropLayer` + `dockOverlayLayer` directly so the overflowing bezel NEVER
        // clips at strip bounds and NEVER stalls on a stale composite snapshot while scrolling or gliding!
        if (morph > 0.002f) {
            val padMarginDp = 26f
            val boxWDp = LiquidLoupePhysics.LOUPE_BASE_WIDTH_DP * loupeScaleX + padMarginDp * 2f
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
            val validMinXPx = max(0.5f, -rootLeftPx + 0.5f)
            val validMinYPx = max(0.5f, -rootTopPx + 0.5f)
            val validMaxXPx = (backdropW - rootLeftPx - 0.5f).coerceIn(validMinXPx + 1f, boxWPx - 0.5f)
            val validMaxYPx = (backdropH - rootTopPx - 0.5f).coerceIn(validMinYPx + 1f, boxHPx - 0.5f)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && loupeShader != null) {
                // Full AGSL Hardware Snell's Law Liquid Loupe (1:1 Metal LiquidGlassCompositor Pass 3)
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
                // API 26–32 Crystal-Clear Optical Magnifying Loupe Fallback (1.05x magnification + RGB prism rim)
                val capWDp = LiquidLoupePhysics.LOUPE_BASE_WIDTH_DP * loupeScaleX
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
                        .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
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
    rippleProgress: Float,
    rippleEnergy: Float,
    rippleRootX: Float,
    rippleRootY: Float,
    onBodyPressStart: (Float, Float) -> Unit,
    onBodyDrag: (Float, Float, Float) -> Unit,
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
            .shadow(
                elevation = if (config.overLight) 10.dp else 20.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = Color.Black.copy(alpha = 0.75f),
            )
            .clip(CircleShape),
    ) {
        // LAYER 1: Live Blurred + Curved-Edge Refracted Glass Backdrop ONLY (never distorts controls!)
        LiquidGlassPillBackdrop(
            backdropLayer = backdropLayer,
            pillShader = pillShader,
            config = config,
            pillLeftInRoot = pillLeftInRoot,
            pillTopInRoot = pillTopInRoot,
            pillWidthPx = pillWidthPx,
            pillHeightPx = pillHeightPx,
            density = density.density,
            touchPtXPx = rippleRootX - pillLeftInRoot,
            touchPtYPx = rippleRootY - pillTopInRoot,
            rippleProgress = rippleProgress,
            rippleEnergy = rippleEnergy,
        )

        // LAYER 2: Crisp Foreground Controls (Exact iOS Mini-Player: top hairline progress + artwork + controls)
        Box(modifier = Modifier.fillMaxSize()) {
            // Top crisp white hairline progress bar (inset 26dp horizontally, 2.5dp from top — exact iOS!)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp)
                    .padding(top = 2.5.dp)
                    .height(2.2.dp)
                    .clip(CircleShape)
                    .background(primaryFG.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedProgress.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(primaryFG.copy(alpha = 0.92f)),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Interactive left+center area (tap to open, swipe horizontally to skip, swipe up to expand)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(track.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startX = down.position.x
                                val startY = down.position.y
                                onBodyPressStart(pillLeftInRoot + startX, pillTopInRoot + startY)
                                var lastX = startX
                                var lastY = startY
                                var cancelled = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (!change.pressed) {
                                        lastX = change.position.x
                                        lastY = change.position.y
                                        break
                                    }
                                    lastX = change.position.x
                                    lastY = change.position.y
                                    val dx = lastX - startX
                                    val dy = lastY - startY
                                    val dragDx = if (abs(dx) > 12f && abs(dx) > abs(dy)) dx else 0f
                                    onBodyDrag(pillLeftInRoot + lastX, pillTopInRoot + lastY, dragDx)
                                    if (change.isConsumed) {
                                        cancelled = true
                                        break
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
                    Box(modifier = Modifier.size(42.dp)) {
                        AsyncImage(
                            model = track.upgradedArtworkUrl(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AuroraColors.Elevated),
                        )
                        if (isPlaying) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x9E000000))
                                    .padding(horizontal = 4.dp, vertical = 2.5.dp),
                            ) {
                                AuroraPlayingBars(isPlaying = true, barHeightDp = 9f, barWidthDp = 2f)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        Text(
                            text = track.title,
                            color = primaryFG,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                        )
                        Text(
                            text = track.artist,
                            color = secondaryFG,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Trailing Controls (Heart, Solid White Play/Pause Circle, Next — exact iOS spacing!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleLike),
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
                            .clip(CircleShape)
                            .background(if (config.overLight) Color.Black else Color.White)
                            .clickable(onClick = onTogglePlay),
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
                            .clip(CircleShape)
                            .clickable(onClick = onNext),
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
        }
    }
}

@Composable
private fun FloatingLiquidGlassNavBar(
    selectedTab: AuroraTab,
    config: LiquidGlassConfig,
    physics: LiquidLoupePhysics,
    backdropLayer: GraphicsLayer,
    pillShader: android.graphics.RuntimeShader?,
    dockWidth: Dp,
    trackWidth: Dp,
    stripLeftInRootPx: Float,
    stripTopInRootPx: Float,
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
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                barLeftInRoot = p.x
                barTopInRoot = p.y
                barWidthPx = coords.size.width.toFloat()
                barHeightPx = coords.size.height.toFloat()
            }
            .shadow(
                elevation = if (config.overLight) 10.dp else 22.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.68f),
                spotColor = Color.Black.copy(alpha = 0.78f),
            )
            .clip(CircleShape),
    ) {
        // LAYER 1: Live Blurred + Curved-Edge Refracted Glass Backdrop ONLY (zero distortion on icons!)
        val rippleRootX = stripLeftInRootPx + with(density) { physics.touchRippleX.dp.toPx() }
        val rippleRootY = stripTopInRootPx + with(density) { physics.touchRippleY.dp.toPx() }
        LiquidGlassPillBackdrop(
            backdropLayer = backdropLayer,
            pillShader = pillShader,
            config = config,
            pillLeftInRoot = barLeftInRoot,
            pillTopInRoot = barTopInRoot,
            pillWidthPx = barWidthPx,
            pillHeightPx = barHeightPx,
            density = density.density,
            touchPtXPx = rippleRootX - barLeftInRoot,
            touchPtYPx = rippleRootY - barTopInRoot,
            rippleProgress = physics.touchRippleProgress,
            rippleEnergy = physics.touchRippleEnergy,
        )

        // LAYER 2: Borderless Resting Pill + 4 Exact Custom Vector Tabs + Continuous 120Hz Gesture Track
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LiquidLoupePhysics.BAR_HORIZONTAL_INSET_DP.dp)
                .pointerInput(trackWidth) {
                    val insetPx = with(density) { LiquidLoupePhysics.BAR_HORIZONTAL_INSET_DP.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downLocalXDp = with(density) { down.position.x.toDp().value }
                        val downStripXDp = with(density) { (barLeftInRoot + insetPx + down.position.x - stripLeftInRootPx).toDp().value }
                        val downStripYDp = with(density) { (barTopInRoot + down.position.y - stripTopInRootPx).toDp().value }

                        if (physics.touchRippleEnergy < 0.05f) {
                            physics.triggerTouchRipple(downStripXDp, downStripYDp, 1.0f)
                        } else {
                            physics.updateTouchRipplePosition(downStripXDp, downStripYDp)
                        }
                        physics.handleDragChanged(downLocalXDp) { idx -> latestOnHovered(idx) }

                        var lastLocalXDp = downLocalXDp
                        var lastStripXDp = downStripXDp
                        var lastStripYDp = downStripYDp
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            lastLocalXDp = with(density) { change.position.x.toDp().value }
                            lastStripXDp = with(density) { (barLeftInRoot + insetPx + change.position.x - stripLeftInRootPx).toDp().value }
                            lastStripYDp = with(density) { (barTopInRoot + change.position.y - stripTopInRootPx).toDp().value }
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (change.isConsumed) {
                                cancelled = true
                                break
                            }
                            change.consume()
                            physics.updateTouchRipplePosition(lastStripXDp, lastStripYDp)
                            physics.handleDragChanged(lastLocalXDp) { idx -> latestOnHovered(idx) }
                        }
                        if (cancelled) {
                            physics.cancelActiveTouch()
                        } else {
                            physics.triggerTouchRipple(lastStripXDp, lastStripYDp, 0.85f)
                            physics.handleDragEnded(lastLocalXDp) { targetIdx -> latestOnCommitted(targetIdx) }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Borderless resting translucent active pill (melts smoothly into the overflowing Liquid Loupe!)
            val pillOffsetXPx = with(density) { physics.posDp.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffsetXPx.roundToInt(), 0) }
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

            // 4 Crisp Navigation Items (Pure White Active — Exact iOS `AuroraTabIcon` + 10.75sp Labels)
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
                        Spacer(Modifier.height(2.5.dp))
                        Text(
                            text = label,
                            color = fgColor,
                            fontSize = 10.75.sp,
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
 * - API 33+: Chained GPU Gaussian Blur + AGSL `DOCK_PILL_GLASS_AGSL` (220% sat, 10dp curved bezel refraction,
 *            38% tint, 152deg 1px specular rim, interactive touch caustic ripple!)
 * - API 31–32: Native GPU Blur + Compose Canvas glass tint & 152deg Apple specular rim
 * - API 26–30: Refined frosted obsidian glass surface + 152deg Apple specular rim
 */
@Composable
private fun LiquidGlassPillBackdrop(
    backdropLayer: GraphicsLayer,
    pillShader: android.graphics.RuntimeShader?,
    config: LiquidGlassConfig,
    pillLeftInRoot: Float,
    pillTopInRoot: Float,
    pillWidthPx: Float,
    pillHeightPx: Float,
    density: Float,
    touchPtXPx: Float,
    touchPtYPx: Float,
    rippleProgress: Float,
    rippleEnergy: Float,
) {
    val hasAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pillShader != null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .auroraDockPillBackdropEffect(
                    shader = pillShader,
                    config = config,
                    widthPx = pillWidthPx,
                    heightPx = pillHeightPx,
                    density = density,
                    touchPtXPx = touchPtXPx,
                    touchPtYPx = touchPtYPx,
                    rippleProgress = rippleProgress,
                    rippleEnergy = rippleEnergy,
                )
                .drawBehind {
                    drawRect(if (config.overLight) Color(0xFFF2F5FC) else AuroraColors.ObsidianBg)
                    if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                        translate(left = -pillLeftInRoot, top = -pillTopInRoot) {
                            drawLayer(backdropLayer)
                        }
                    }
                },
        )
    }

    // For API < 33 (Android 8–12), paint the exact iOS tint, top glass highlight, and 152deg specular rim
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
