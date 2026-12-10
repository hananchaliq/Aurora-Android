package com.aurora.music.ui.components

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.AuroraAvailableUpdate
import com.aurora.music.data.AuroraUpdateChecker
import com.aurora.music.data.GuitarChordService
import com.aurora.music.model.CollectionKind
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.auroraTactileClickable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AuroraPlayingBars(
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier,
    barHeightDp: Float = 15f,
    barWidthDp: Float = 2.8f,
    tint: Color = AuroraColors.Cyan,
    audioEnergy: Float = 0f,
) {
    val heights = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "eqBars")
        val b1 by infinite.animateFloat(
            initialValue = 0.28f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "b1",
        )
        val b2 by infinite.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "b2",
        )
        val b3 by infinite.animateFloat(
            initialValue = 0.40f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "b3",
        )
        val energy = audioEnergy.coerceIn(0f, 1f)
        if (energy > 0.02f) {
            val scale = 0.45f + energy * 0.65f
            listOf(
                (b1 * scale).coerceIn(0.22f, 1f),
                ((0.35f + b2 * 0.65f) * scale).coerceIn(0.26f, 1f),
                (b3 * scale).coerceIn(0.22f, 1f),
            )
        } else {
            listOf(b1, b2, b3)
        }
    } else {
        listOf(0.32f, 0.50f, 0.32f)
    }
    Row(
        modifier = modifier.height(barHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(barWidthDp.dp)
                    .height((barHeightDp * frac).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tint),
            )
        }
    }
}

/**
 * Animated TikTok-Style Fire Streak Banner Card:
 * - Multi-layer Canvas flame (outer red-orange tongue + mid amber tongue + yellow-white core + rising micro-sparks)
 * - Accurate streak display: NEVER fakes `1` when `streakDays == 0`!
 */
@Composable
fun StreakBannerCard(
    streakDays: Int,
    listenedToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayDays = streakDays.coerceAtLeast(0)
    val active = listenedToday && displayDays > 0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .auroraTactileClickable(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(18.dp))
            .background(AuroraColors.Surface)
            .border(
                width = 0.8.dp,
                color = if (active) AuroraColors.StreakFlame.copy(alpha = 0.28f) else AuroraColors.HairlineBorder,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AnimatedTikTokStreakFlame(
            active = active,
            modifier = Modifier.size(48.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "$displayDays",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "hari berturut-turut",
                    color = AuroraColors.TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
            Text(
                text = when {
                    active -> "Berkobar! Jaga terus nyala streak musikmu"
                    displayDays == 0 -> "Belum ada streak. Putar satu lagu hari ini untuk menyalakan api!"
                    else -> "Apimu sedang istirahat. Putar satu lagu hari ini agar menyala lagi"
                },
                color = AuroraColors.TextTertiary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AnimatedTikTokStreakFlame(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val phase = if (active) {
        val infinite = rememberInfiniteTransition(label = "tiktokFlame")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flamePhase",
        )
        p
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val baseY = h * 0.88f

        if (!active) {
            // Dormant calm ember silhouette (0% animation cost when streak == 0 or resting)
            val dormant = Path().apply {
                moveTo(cx, baseY)
                cubicTo(cx - w * 0.34f, baseY, cx - w * 0.34f, h * 0.48f, cx - w * 0.08f, h * 0.34f)
                cubicTo(cx - w * 0.03f, h * 0.22f, cx + w * 0.04f, h * 0.16f, cx + w * 0.06f, h * 0.20f)
                cubicTo(cx + w * 0.24f, h * 0.36f, cx + w * 0.36f, h * 0.54f, cx + w * 0.32f, baseY - h * 0.06f)
                cubicTo(cx + w * 0.26f, baseY, cx + w * 0.12f, baseY, cx, baseY)
                close()
            }
            drawPath(
                path = dormant,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x55FFFFFF), Color(0x30FFFFFF)),
                    startY = h * 0.18f,
                    endY = baseY,
                ),
            )
            return@Canvas
        }

        val sway1 = sin(phase.toDouble()).toFloat()
        val sway2 = cos((phase * 1.5f).toDouble()).toFloat()
        val breath = 0.5f + 0.5f * sin((phase * 2.0f).toDouble()).toFloat()

        // Warm ambient radial flame halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x66FF6A1A),
                    Color(0x28FF3B1F),
                    Color.Transparent,
                ),
                center = Offset(cx, h * 0.56f),
                radius = w * (0.50f + 0.06f * breath),
            ),
            radius = w * (0.50f + 0.06f * breath),
            center = Offset(cx, h * 0.56f),
        )

        // Layer 1: Outer Red-Orange Flickering Tongue
        val outerTipX = cx + sway1 * w * 0.075f
        val outerTipY = h * (0.12f - 0.045f * breath)
        val outerPath = Path().apply {
            moveTo(cx, baseY)
            cubicTo(
                cx - w * 0.38f, baseY,
                cx - w * 0.40f, h * 0.50f,
                cx - w * 0.14f + sway2 * w * 0.03f, h * 0.33f,
            )
            cubicTo(
                cx - w * 0.10f, h * 0.24f,
                outerTipX - w * 0.05f, outerTipY + h * 0.08f,
                outerTipX, outerTipY,
            )
            cubicTo(
                outerTipX + w * 0.14f, h * 0.24f,
                cx + w * 0.40f, h * 0.46f,
                cx + w * 0.34f, baseY - h * 0.05f,
            )
            cubicTo(cx + w * 0.28f, baseY, cx + w * 0.12f, baseY, cx, baseY)
            close()
        }
        drawPath(
            path = outerPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFF7A1A), Color(0xFFFF4518), Color(0xFFD91E18)),
                startY = outerTipY,
                endY = baseY,
            ),
        )

        // Layer 2: Mid Amber Tongue (out-of-phase organic sway)
        val midTipX = cx - sway2 * w * 0.06f
        val midTipY = h * (0.28f - 0.035f * (1f - breath))
        val midPath = Path().apply {
            moveTo(cx, baseY - h * 0.03f)
            cubicTo(
                cx - w * 0.26f, baseY - h * 0.03f,
                cx - w * 0.26f, h * 0.55f,
                midTipX, midTipY,
            )
            cubicTo(
                cx + w * 0.25f, h * 0.54f,
                cx + w * 0.26f, baseY - h * 0.03f,
                cx, baseY - h * 0.03f,
            )
            close()
        }
        drawPath(
            path = midPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFD54A), Color(0xFFFF981A), Color(0xFFFF5E1A)),
                startY = midTipY,
                endY = baseY,
            ),
        )

        // Layer 3: Bright Yellow-White Hot Core
        val coreTipX = cx + sway1 * w * 0.035f
        val coreTipY = h * (0.48f - 0.03f * breath)
        val corePath = Path().apply {
            moveTo(cx, baseY - h * 0.06f)
            cubicTo(
                cx - w * 0.15f, baseY - h * 0.06f,
                cx - w * 0.14f, h * 0.64f,
                coreTipX, coreTipY,
            )
            cubicTo(
                cx + w * 0.14f, h * 0.64f,
                cx + w * 0.15f, baseY - h * 0.06f,
                cx, baseY - h * 0.06f,
            )
            close()
        }
        drawPath(
            path = corePath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFFFF099), Color(0xFFFFC83B)),
                startY = coreTipY,
                endY = baseY - h * 0.06f,
            ),
        )

        // Layer 4: 3 Rising Flickering Micro-Sparks
        val sparkBase = (phase / (2.0 * PI).toFloat())
        for (i in 0 until 3) {
            val t = (sparkBase + i * 0.333f) % 1.0f
            val alpha = sin(t * PI).toFloat().coerceIn(0f, 1f)
            val sx = cx + ((i - 1) * w * 0.17f) + sin((t * 6.0 + i * 1.9)).toFloat() * w * 0.07f
            val sy = h * (0.38f - t * 0.32f)
            val r = w * (0.042f * (1f - t * 0.45f))
            drawCircle(
                color = if (i == 1) Color(0xFFFFE57F).copy(alpha = alpha * 0.95f) else Color(0xFFFF8A33).copy(alpha = alpha * 0.88f),
                radius = r,
                center = Offset(sx, sy),
            )
        }
    }
}

/**
 * Track row with smooth snap-back horizontal swipe gestures (never deletes the row!):
 * - Swipe right -> "Putar Berikutnya" (+ haptic)
 * - Swipe left -> "Suka" (or deep swipe left -> "Tambah ke Playlist") (+ haptic)
 * - Optional reorder mode (Move Up / Move Down / Remove) for custom playlists
 * - Subtle Spotify catalog source badge for dual-source search results
 */
@Composable
fun AuroraTrackRow(
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onOpenPoster: () -> Unit,
    isPlaying: Boolean = true,
    indexNumber: Int? = null,
    localPlaylists: List<LocalPlaylist> = emptyList(),
    onEnqueueNext: (() -> Unit)? = null,
    onAppendToQueue: (() -> Unit)? = null,
    onAddToPlaylist: ((String) -> Unit)? = null,
    onOpenAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onRemoveOffline: (() -> Unit)? = null,
    isReorderMode: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var menuExpanded by remember { mutableStateOf(false) }

    val triggerPx = with(density) { 68.dp.toPx() }
    val deepLeftTriggerPx = with(density) { 126.dp.toPx() }
    val maxDragPx = with(density) { 154.dp.toPx() }

    var rawDragOffset by remember(track.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(track.id) { mutableStateOf(false) }
    var lastHapticStage by remember(track.id) { mutableIntStateOf(0) }

    val latestEnqueueNext by rememberUpdatedState(onEnqueueNext)
    val latestToggleLike by rememberUpdatedState(onToggleLike)
    val latestOpenPlaylist by rememberUpdatedState(onOpenAddToPlaylist)

    val animatedOffsetX by animateFloatAsState(
        targetValue = rawDragOffset,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "trackSwipeOffset",
    )

    val swipeEnabled = !isReorderMode
    LaunchedEffect(swipeEnabled) {
        if (!swipeEnabled) {
            isDragging = false
            rawDragOffset = 0f
            lastHapticStage = 0
        }
    }
    val swipeModifier = if (swipeEnabled) {
        Modifier.pointerInput(track.id) {
            detectHorizontalDragGestures(
                onDragStart = {
                    isDragging = true
                    lastHapticStage = 0
                },
                onHorizontalDrag = { change, dragAmount ->
                    val next = (rawDragOffset + dragAmount * 0.85f).coerceIn(-maxDragPx, maxDragPx)
                    if (abs(next) > 6f) {
                        change.consume()
                    }
                    rawDragOffset = next
                    val stage = when {
                        next >= triggerPx && latestEnqueueNext != null -> 1
                        next <= -deepLeftTriggerPx && latestOpenPlaylist != null -> -2
                        next <= -triggerPx -> -1
                        else -> 0
                    }
                    if (stage != lastHapticStage && stage != 0) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    lastHapticStage = stage
                },
                onDragEnd = {
                    val finalOffset = rawDragOffset
                    isDragging = false
                    rawDragOffset = 0f
                    lastHapticStage = 0
                    when {
                        finalOffset >= triggerPx && latestEnqueueNext != null -> {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            latestEnqueueNext?.invoke()
                        }
                        finalOffset <= -deepLeftTriggerPx && latestOpenPlaylist != null -> {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            latestOpenPlaylist?.invoke()
                        }
                        finalOffset <= -triggerPx -> {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            latestToggleLike()
                        }
                    }
                },
                onDragCancel = {
                    isDragging = false
                    rawDragOffset = 0f
                    lastHapticStage = 0
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(swipeModifier),
    ) {
        // Swipe Reveal Backdrop (only rendered while dragging or snapping back -> 0% cost at rest!)
        if (abs(animatedOffsetX) > 2f) {
            val isRight = animatedOffsetX > 0f
            val isDeepLeft = animatedOffsetX <= -deepLeftTriggerPx && onOpenAddToPlaylist != null
            val revealColor = when {
                isRight -> AuroraColors.Cyan.copy(alpha = 0.22f)
                isDeepLeft -> AuroraColors.Iris.copy(alpha = 0.26f)
                else -> AuroraColors.Rose.copy(alpha = 0.24f)
            }
            val accentColor = when {
                isRight -> AuroraColors.Cyan
                isDeepLeft -> AuroraColors.Iris
                else -> AuroraColors.Rose
            }
            val revealLabel = when {
                isRight -> "Putar Berikutnya"
                isDeepLeft -> "Tambah Playlist"
                isLiked -> "Batal Suka"
                else -> "Sukai"
            }
            val revealIcon = when {
                isRight -> Icons.Rounded.PlayArrow
                isDeepLeft -> Icons.Rounded.PlaylistAdd
                isLiked -> Icons.Rounded.FavoriteBorder
                else -> Icons.Rounded.Favorite
            }
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(revealColor)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isRight) Arrangement.Start else Arrangement.End,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(revealIcon, null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Text(
                        text = revealLabel,
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                .auroraTactileClickable(pressedScale = 0.975f, enabled = !isReorderMode, onClick = onPlay)
                .clip(RoundedCornerShape(12.dp))
                .background(if (abs(animatedOffsetX) > 2f) AuroraColors.ObsidianBg else Color.Transparent)
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (indexNumber != null) {
                Text(
                    text = "$indexNumber",
                    color = if (isCurrent) AuroraColors.Cyan else AuroraColors.TextTertiary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(24.dp),
                )
            }

            Box(modifier = Modifier.size(50.dp)) {
                AsyncImage(
                    model = track.upgradedArtworkUrl(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AuroraColors.Elevated),
                )
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x85000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isPlaying) {
                            AuroraPlayingBars(isPlaying = true, barHeightDp = 16f, barWidthDp = 3f)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = AuroraColors.Cyan,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = track.title,
                        color = if (isCurrent) AuroraColors.Cyan else AuroraColors.TextPrimary,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.isExplicit) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.20f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text("E", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (track.isSpotifyCatalog) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(AuroraColors.SpotifyGreen.copy(alpha = 0.18f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "Spotify",
                                color = AuroraColors.SpotifyGreen,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (isOffline) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = AuroraColors.Mint,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = track.artist,
                        color = AuroraColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.durationSeconds > 1.0) {
                        Text(
                            text = "• ${formatDuration(track.durationSeconds)}",
                            color = AuroraColors.TextTertiary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isReorderMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (canMoveUp) AuroraColors.Elevated else Color.Transparent)
                            .clickable(enabled = canMoveUp) { onMoveUp?.invoke() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Pindah ke atas",
                            tint = if (canMoveUp) Color.White else AuroraColors.TextTertiary.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (canMoveDown) AuroraColors.Elevated else Color.Transparent)
                            .clickable(enabled = canMoveDown) { onMoveDown?.invoke() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Pindah ke bawah",
                            tint = if (canMoveDown) Color.White else AuroraColors.TextTertiary.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    onRemoveFromPlaylist?.let { removeFn ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.Rose.copy(alpha = 0.16f))
                                .clickable { removeFn() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = "Hapus dari playlist",
                                tint = AuroraColors.Rose,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            } else {
                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                color = AuroraColors.Cyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "Opsi untuk ${track.title}",
                                tint = AuroraColors.TextSecondary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier
                            .background(AuroraColors.Elevated)
                            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp)),
                    ) {
                        onEnqueueNext?.let { fn ->
                            DropdownMenuItem(
                                text = { Text("Putar Berikutnya", color = Color.White, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    fn()
                                },
                            )
                        }
                        onAppendToQueue?.let { fn ->
                            DropdownMenuItem(
                                text = { Text("Tambahkan ke Antrean", color = Color.White, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.QueueMusic, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    fn()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isLiked) "Hapus dari Disukai" else "Sukai di YT Music",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    null,
                                    tint = if (isLiked) AuroraColors.Rose else Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleLike()
                            },
                        )
                        if (onOpenAddToPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text("Tambah ke Playlist...", color = Color.White, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = AuroraColors.Iris, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenAddToPlaylist()
                                },
                            )
                        } else if (onAddToPlaylist != null && localPlaylists.isNotEmpty()) {
                            localPlaylists.take(4).forEach { pl ->
                                DropdownMenuItem(
                                    text = { Text("+ ${pl.title}", color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = AuroraColors.TextSecondary, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onAddToPlaylist(pl.id)
                                    },
                                )
                            }
                        }
                        onRemoveFromPlaylist?.let { removeFn ->
                            DropdownMenuItem(
                                text = { Text("Hapus dari Playlist", color = AuroraColors.Rose, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null, tint = AuroraColors.Rose, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    removeFn()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Buat Poster 3D AI", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = AuroraColors.Cyan, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onOpenPoster()
                            },
                        )
                        if (isOffline && onRemoveOffline != null) {
                            DropdownMenuItem(
                                text = { Text("Hapus Unduhan Offline", color = AuroraColors.Rose, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = AuroraColors.Rose, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onRemoveOffline()
                                },
                            )
                        } else if (!isOffline) {
                            DropdownMenuItem(
                                text = { Text("Unduh Offline", color = Color.White, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Download, null, tint = AuroraColors.Mint, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onDownload()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Automatic 4-album artwork collage thumbnail for custom playlists:
 * - 4+ tracks (with >=2 unique covers) -> crisp 2×2 artwork mosaic
 * - 1..3 tracks -> full-bleed single cover
 * - Empty -> sleek matte obsidian music placeholder
 */
@Composable
fun PlaylistCollageArtwork(
    tracks: List<Track>,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 36.dp,
) {
    val coverUrls = remember(tracks) {
        val raw = tracks.map { it.upgradedArtworkUrl() }.filter { it.isNotBlank() }
        val distinct = raw.distinct()
        when {
            distinct.size >= 4 -> distinct.take(4)
            raw.size >= 4 && distinct.size >= 2 -> raw.take(4)
            distinct.isNotEmpty() -> listOf(distinct.first())
            else -> emptyList()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(AuroraColors.Surface),
        contentAlignment = Alignment.Center,
    ) {
        when {
            coverUrls.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = coverUrls[0],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        AsyncImage(
                            model = coverUrls[1],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = coverUrls[2],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        AsyncImage(
                            model = coverUrls[3],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
            coverUrls.isNotEmpty() -> {
                AsyncImage(
                    model = coverUrls.first(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/**
 * Quick "Tambah ke Playlist" modal bottom sheet accessible from any track row and Full Player.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistBottomSheet(
    track: Track,
    playlists: List<LocalPlaylist>,
    onSelectPlaylist: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var creatingNew by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AuroraColors.Surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = track.upgradedArtworkUrl(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AuroraColors.Elevated),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Tambah ke Playlist", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${track.title} • ${track.artist}",
                        color = AuroraColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (creatingNew) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AuroraColors.Elevated)
                            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                    ) {
                        if (newTitle.isEmpty()) {
                            Text("Nama playlist baru...", color = AuroraColors.TextTertiary, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it.take(64) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(AuroraColors.Cyan),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (newTitle.isNotBlank()) Color.White else AuroraColors.Elevated)
                            .clickable(enabled = newTitle.isNotBlank()) {
                                onCreateAndAdd(newTitle)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                    ) {
                        Text(
                            "Simpan",
                            color = if (newTitle.isNotBlank()) Color.Black else AuroraColors.TextTertiary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraTactileClickable(pressedScale = 0.97f) { creatingNew = true }
                        .clip(RoundedCornerShape(14.dp))
                        .background(AuroraColors.Elevated)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    }
                    Text("Buat Playlist Baru", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = "Belum ada playlist kustom. Ketuk \"Buat Playlist Baru\" di atas untuk mulai.",
                    color = AuroraColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(playlists, key = { "pick_${it.id}" }) { pl ->
                        val alreadyIn = pl.tracks.any { it.id == track.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .auroraTactileClickable(pressedScale = 0.975f) {
                                    onSelectPlaylist(pl.id)
                                    onDismiss()
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .background(AuroraColors.DeepSurface)
                                .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PlaylistCollageArtwork(
                                tracks = pl.tracks,
                                modifier = Modifier.size(46.dp),
                                cornerRadius = 10.dp,
                                iconSize = 20.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(pl.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                            }
                            if (alreadyIn) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Sudah ditambahkan", tint = AuroraColors.Mint, modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambahkan", tint = AuroraColors.Cyan, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dismissible In-App Update Banner shown in HomeScreen & SettingsScreen when a newer Aurora Android version is live.
 */
@Composable
fun AuroraUpdateBanner(
    update: AuroraAvailableUpdate,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AuroraColors.Surface)
            .border(0.85.dp, AuroraColors.Cyan.copy(alpha = 0.34f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(AuroraColors.Cyan.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = AuroraColors.Cyan, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Aurora v${update.version} Tersedia",
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = update.changelogSummary,
                    color = AuroraColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup banner update", tint = AuroraColors.TextTertiary, modifier = Modifier.size(16.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Box(
                modifier = Modifier
                    .auroraTactileClickable(pressedScale = 0.95f) {
                        val safeUrl = if (AuroraUpdateChecker.isTrustedDownloadUrl(update.downloadUrl)) {
                            update.downloadUrl
                        } else {
                            AuroraUpdateChecker.DEFAULT_DOWNLOAD_PAGE
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                        }
                    }
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text("Unduh Pembaruan", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Exact 1:1 port of iOS `CachedArtworkView(showPlayBadge: true)` for "Lanjutkan" and horizontal track shelves.
 */
@Composable
fun AuroraSquareTrackCard(
    track: Track,
    size: Dp,
    showPlayBadge: Boolean,
    showDuration: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(size)
            .auroraTactileClickable(pressedScale = 0.955f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp))
                .background(AuroraColors.Elevated),
        ) {
            AsyncImage(
                model = track.upgradedArtworkUrl(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (showPlayBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(32.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = if (showDuration && track.durationSeconds > 1.0) {
                "${track.artist} • ${formatDuration(track.durationSeconds)}"
            } else {
                track.artist
            }
            Text(
                text = sub,
                color = AuroraColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Exact 1:1 port of iOS `CollectionCardView` — borderless square (or circle for artists) + clean caption.
 */
@Composable
fun AuroraCollectionCard(
    item: MusicCollectionItem,
    onClick: () -> Unit,
    width: Dp? = 150.dp,
    modifier: Modifier = Modifier,
) {
    val shape = if (item.kind == CollectionKind.ARTIST) CircleShape else RoundedCornerShape(14.dp)
    val baseModifier = if (width != null) modifier.width(width) else modifier.fillMaxWidth()

    Column(
        modifier = baseModifier.auroraTactileClickable(pressedScale = 0.955f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val imgModifier = if (width != null) {
            Modifier.size(width)
        } else {
            Modifier.fillMaxWidth().aspectRatio(1f)
        }
        Box(
            modifier = imgModifier
                .clip(shape)
                .background(AuroraColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            if (!item.thumbnailURL.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailURL,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (item.kind == CollectionKind.LIKED_SONGS) Icons.Rounded.Favorite else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.title,
                color = AuroraColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    color = AuroraColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun GuitarFretboardDiagram(chordSymbol: String, modifier: Modifier = Modifier) {
    val diagram = GuitarChordService.getChordDiagram(chordSymbol)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AuroraColors.Surface)
            .border(0.75.dp, AuroraColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = diagram.symbol,
            color = AuroraColors.Cyan,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(6.dp))
        Canvas(modifier = Modifier.size(width = 136.dp, height = 104.dp)) {
            val padX = 16.dp.toPx()
            val padTop = 18.dp.toPx()
            val gridW = size.width - padX * 2
            val gridH = size.height - padTop - 8.dp.toPx()

            drawLine(
                color = Color.White,
                start = Offset(padX, padTop),
                end = Offset(padX + gridW, padTop),
                strokeWidth = 3.dp.toPx(),
            )
            for (f in 1..5) {
                val y = padTop + (f * gridH / 5f)
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(padX, y),
                    end = Offset(padX + gridW, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            for (s in 0 until 6) {
                val x = padX + (s * gridW / 5f)
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(x, padTop),
                    end = Offset(x, padTop + gridH),
                    strokeWidth = 1.dp.toPx(),
                )
                val fret = diagram.frets.getOrElse(s) { -1 }
                when {
                    fret == 0 -> drawCircle(
                        color = AuroraColors.Mint,
                        radius = 4.dp.toPx(),
                        center = Offset(x, padTop - 9.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    fret > 0 -> {
                        val rel = (fret - diagram.baseFret + 1).coerceIn(1, 5)
                        val cy = padTop + ((rel - 0.5f) * gridH / 5f)
                        drawCircle(
                            color = AuroraColors.Cyan,
                            radius = 5.5.dp.toPx(),
                            center = Offset(x, cy),
                        )
                    }
                }
            }
        }
    }
}
