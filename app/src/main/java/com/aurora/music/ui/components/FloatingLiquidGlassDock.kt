package com.aurora.music.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.LrcParser
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.auroraLiquidGlassEffect
import kotlin.math.roundToInt

enum class AuroraTab(val index: Int, val defaultLabel: String, val icon: ImageVector) {
    HOME(0, "Beranda", Icons.Rounded.Home),
    SEARCH(1, "Cari", Icons.Rounded.Search),
    LIBRARY(2, "Pustaka", Icons.Rounded.LibraryMusic),
    PROFILE(3, "Kamu", Icons.Rounded.Person),
}

@Composable
fun DynamicIslandLyricsPill(
    visible: Boolean,
    track: Track?,
    lyrics: TrackLyrics?,
    currentTimeSeconds: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || track == null) return
    val activeLine = remember(lyrics, currentTimeSeconds, track) {
        if (lyrics == null || lyrics.lines.isEmpty()) track.title
        else {
            val idx = if (lyrics.isSynced) LrcParser.findActiveIndex(lyrics.lines, currentTimeSeconds) else 0
            lyrics.lines.getOrNull(idx.coerceAtLeast(0))?.text ?: track.title
        }
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xD90A0C14))
            .border(1.dp, Color(0x30FFFFFF), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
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

@Composable
fun FloatingLiquidMiniPlayer(
    track: Track,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    progress: Float,
    config: LiquidGlassConfig,
    onOpenFullPlayer: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }
    val alpha = (config.tintOpacity / 100f).coerceIn(0.24f, 0.88f)
    val bgColor = if (config.overLight) Color(0xFFF2F5FF).copy(alpha = alpha)
    else Color(0xFF0E111B).copy(alpha = (alpha + 0.36f).coerceAtMost(0.92f))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .onSizeChanged {
                widthPx = it.width.toFloat()
                heightPx = it.height.toFloat()
            }
            .clip(RoundedCornerShape(24.dp))
            .auroraLiquidGlassEffect(config, widthPx, heightPx, widthPx / 2f, heightPx / 2f, 0f)
            .background(bgColor)
            .border(1.dp, Color(0x36FFFFFF), RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenFullPlayer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = track.upgradedArtworkUrl(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = if (config.overLight) Color(0xFF0B0D14) else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    color = if (config.overLight) Color(0xAA0B0D14) else AuroraColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleLike, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Sukai",
                    tint = if (isLiked) AuroraColors.RoseHeart else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = AuroraColors.ObsidianBg,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Putar atau Jeda",
                        tint = AuroraColors.ObsidianBg,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // Hairline progress indicator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color.White.copy(alpha = 0.1f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(AuroraColors.CyanAccent, AuroraColors.MintAccent),
                        ),
                    ),
            )
        }
    }
}

@Composable
fun FloatingLiquidGlassNavBar(
    selectedTab: AuroraTab,
    config: LiquidGlassConfig,
    onSelectTab: (AuroraTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = AuroraTab.entries
    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf((selectedTab.index + 0.5f) / tabs.size) }
    var touchX by remember { mutableFloatStateOf(0f) }
    var touchY by remember { mutableFloatStateOf(0f) }

    val targetFraction = if (isDragging) dragFraction else (selectedTab.index + 0.5f) / tabs.size
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = (0.95f - config.jelly * 0.45f).coerceIn(0.35f, 0.9f),
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "loupeFraction",
    )
    val lensVisible = isDragging || config.alwaysShowLens
    val loupeScale by animateFloatAsState(
        targetValue = if (lensVisible) config.loupePop else 0.94f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "loupePop",
    )

    val density = LocalDensity.current
    val tintAlpha = (config.tintOpacity / 100f).coerceIn(0.16f, 0.85f)
    val barBg = if (config.overLight) Color.White.copy(alpha = tintAlpha)
    else Color(0xFF0E121E).copy(alpha = (tintAlpha + 0.34f).coerceAtMost(0.92f))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(68.dp)
            .onSizeChanged {
                widthPx = it.width.toFloat()
                heightPx = it.height.toFloat()
                if (touchX == 0f) touchX = widthPx / 2f
                if (touchY == 0f) touchY = heightPx / 2f
            }
            .clip(CircleShape)
            .auroraLiquidGlassEffect(
                config = config,
                widthPx = widthPx,
                heightPx = heightPx,
                touchX = touchX,
                touchY = touchY,
                touchStrength = if (isDragging) 1f else 0f,
            )
            .background(barBg)
            .border(1.2.dp, Color(0x3DFFFFFF), CircleShape)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        touchX = offset.x
                        touchY = offset.y
                        if (widthPx > 0f) {
                            dragFraction = (offset.x / widthPx).coerceIn(0.12f, 0.88f)
                        }
                    },
                    onDragEnd = {
                        isDragging = false
                        val idx = (dragFraction * tabs.size).toInt().coerceIn(0, tabs.lastIndex)
                        onSelectTab(tabs[idx])
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        touchX = change.position.x
                        touchY = change.position.y
                        if (widthPx > 0f) {
                            dragFraction = (change.position.x / widthPx).coerceIn(0.12f, 0.88f)
                            val idx = (dragFraction * tabs.size).toInt().coerceIn(0, tabs.lastIndex)
                            if (tabs[idx] != selectedTab) onSelectTab(tabs[idx])
                        }
                    },
                )
            },
    ) {
        // Liquid Loupe optical glass pill sliding underneath icons
        if (widthPx > 0f) {
            val slotW = widthPx / tabs.size
            val pillW = (slotW * 0.90f)
            val offsetX = (animatedFraction * widthPx - pillW / 2f)
                .coerceIn(6f, (widthPx - pillW - 6f).coerceAtLeast(6f))
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), 0) }
                    .align(Alignment.CenterStart)
                    .width(with(density) { pillW.toDp() })
                    .height(54.dp)
                    .scale(loupeScale)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (lensVisible) 0.28f else 0.16f),
                                Color.White.copy(alpha = if (lensVisible) 0.12f else 0.08f),
                            ),
                        ),
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (lensVisible) 0.48f else 0.22f),
                        shape = CircleShape,
                    ),
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val label = config.labels.getOrNull(tab.index)?.ifBlank { tab.defaultLabel } ?: tab.defaultLabel
                val fg = if (config.overLight) {
                    if (isSelected) Color(0xFF0A0D16) else Color(0x990A0D16)
                } else {
                    if (isSelected) Color.White else Color(0x99FFFFFF)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = label,
                        tint = if (isSelected && !config.overLight) AuroraColors.CyanAccent else fg,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        color = fg,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
