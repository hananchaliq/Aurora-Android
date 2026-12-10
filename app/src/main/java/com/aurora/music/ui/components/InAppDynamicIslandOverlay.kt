package com.aurora.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraDynamicIslandBridge
import kotlin.math.sin

/**
 * Automatic in-app iPhone 15 Pro Dynamic Island fallback when Android system overlay permission
 * (`SYSTEM_ALERT_WINDOW`) is not granted yet. Mirrors [com.aurora.music.player.AuroraDynamicIslandService] 1:1.
 */
@Composable
fun InAppDynamicIslandOverlay(
    visible: Boolean,
    track: Track?,
    isPlaying: Boolean,
    currentTimeSeconds: Double,
    durationSeconds: Double,
    audioEnergy: Float,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || track == null) return

    var isExpanded by remember { mutableStateOf(false) }
    var accentColor by remember(track.id) { mutableStateOf(Color(0xFF4CC9F0)) }

    // Extract vibrant dominant album color for the beat-reactive waveform via timed OkHttp + inSampleSize
    LaunchedEffect(track.id) {
        val bmp = AuroraDynamicIslandBridge.fetchCompactArtwork(track.upgradedArtworkUrl(), targetSizePx = 96)
        if (bmp != null) {
            val extracted = AuroraDynamicIslandBridge.extractVibrantAccentArgb(bmp)
            accentColor = Color(extracted)
            AuroraDynamicIslandBridge.updateAccentColor(extracted)
        }
    }

    // Smooth spring dimensions between compact iPhone 15 Pro pill and expanded Now Playing card
    val islandWidth by animateDpAsState(
        targetValue = if (isExpanded) 338.dp else 168.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "diWidth",
    )
    val islandHeight by animateDpAsState(
        targetValue = if (isExpanded) 164.dp else 34.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "diHeight",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded) 34.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
        label = "diRadius",
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Transparent scrim to collapse when tapping outside the expanded island
        if (isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { isExpanded = false },
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 4.dp)
                .width(islandWidth)
                .height(islandHeight)
                .shadow(18.dp, RoundedCornerShape(cornerRadius), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color.Black)
                .border(0.8.dp, Color.White.copy(alpha = if (isExpanded) 0.18f else 0.14f), RoundedCornerShape(cornerRadius))
                .pointerInput(isExpanded) {
                    if (isExpanded) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -18f) {
                                isExpanded = false
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (!isExpanded) {
                        isExpanded = true
                    }
                },
        ) {
            if (!isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AsyncImage(
                        model = track.upgradedArtworkUrl(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1A1C24)),
                    )
                    DynamicIslandWaveform(
                        isPlaying = isPlaying,
                        audioEnergy = audioEnergy,
                        accentColor = accentColor,
                        modifier = Modifier.size(width = 28.dp, height = 16.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val safeDur = durationSeconds.coerceAtLeast(1.0)
                val safeCur = currentTimeSeconds.coerceIn(0.0, safeDur)
                val progress = (safeCur / safeDur).toFloat().coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Header row: Artwork + Title/Artist + Beat-Reactive Waveform
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isExpanded = false
                                onOpenFullPlayer()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = track.upgradedArtworkUrl(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(Color(0xFF1A1C24)),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DynamicIslandWaveform(
                            isPlaying = isPlaying,
                            audioEnergy = audioEnergy,
                            accentColor = accentColor,
                            modifier = Modifier.size(width = 30.dp, height = 18.dp),
                        )
                    }

                    // Progress bar + timestamps
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(formatDuration(safeCur), color = Color.White.copy(alpha = 0.62f), fontSize = 10.5.sp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress.coerceAtLeast(0.02f))
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                        Text("-${formatDuration((safeDur - safeCur).coerceAtLeast(0.0))}", color = Color.White.copy(alpha = 0.62f), fontSize = 10.5.sp)
                    }

                    // Transport Controls + Open Aurora
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Spacer(Modifier.width(42.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastRewind,
                                contentDescription = "Sebelumnya",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clickable(onClick = onPrevious),
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable(onClick = onTogglePlay),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = "Berikutnya",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clickable(onClick = onNext),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    isExpanded = false
                                    onOpenFullPlayer()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text("Aurora", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicIslandWaveform(
    isPlaying: Boolean,
    audioEnergy: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val smoothedEnergy by animateFloatAsState(
        targetValue = if (isPlaying) audioEnergy.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "diWaveEnergy",
    )
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = 0L
        while (isPlaying) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                last = now
                phase += dt * (7.5f + smoothedEnergy * 6.0f)
                if (phase > 628f) phase -= 628f
            }
        }
    }

    Canvas(modifier = modifier) {
        val barCount = 5
        val gap = size.width * 0.09f
        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val profile = floatArrayOf(0.42f, 0.78f, 1.0f, 0.72f, 0.48f)
        val offsets = floatArrayOf(0f, 1.15f, 2.3f, 3.45f, 4.6f)
        val cy = size.height * 0.5f

        for (i in 0 until barCount) {
            val frac = if (isPlaying) {
                val wave = 0.5f + 0.5f * sin((phase + offsets[i]).toDouble()).toFloat()
                val lift = 0.24f + smoothedEnergy * 0.76f
                (0.22f + profile[i] * lift * (0.45f + 0.55f * wave)).coerceIn(0.20f, 1.0f)
            } else {
                0.22f
            }
            val bh = size.height * frac
            val x = i * (barW + gap)
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(x, cy - bh * 0.5f),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
            )
        }
    }
}
