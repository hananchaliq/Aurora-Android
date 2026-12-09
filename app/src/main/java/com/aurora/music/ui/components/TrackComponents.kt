package com.aurora.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.GuitarChordService
import com.aurora.music.model.CollectionKind
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.auroraTactileClickable
import kotlin.math.max

@Composable
fun AuroraPlayingBars(
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier,
    barHeightDp: Float = 15f,
    barWidthDp: Float = 2.8f,
    tint: Color = AuroraColors.Cyan,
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
        listOf(b1, b2, b3)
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
 * Exact 1:1 port of iOS `StreakBannerCard` (MusicRowComponents.swift).
 */
@Composable
fun StreakBannerCard(
    streakDays: Int,
    listenedToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = listenedToday && streakDays > 0
    val displayDays = max(streakDays, 1)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .auroraTactileClickable(pressedScale = 0.97f, onClick = onClick)
            .clip(RoundedCornerShape(18.dp))
            .background(AuroraColors.Surface)
            .border(
                width = 0.8.dp,
                color = if (active) AuroraColors.StreakFlame.copy(alpha = 0.22f) else AuroraColors.HairlineBorder,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (active) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    AuroraColors.StreakFlame.copy(alpha = 0.42f),
                                    AuroraColors.StreakFlame.copy(alpha = 0f),
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
            }
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (active) AuroraColors.StreakFlame else Color.White.copy(alpha = 0.32f),
                modifier = Modifier.size(34.dp),
            )
        }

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
                text = if (active) {
                    "Berkobar"
                } else {
                    "Apimu sedang istirahat. Putar satu lagu hari ini agar menyala lagi"
                },
                color = AuroraColors.TextTertiary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Exact 1:1 port of iOS `TrackRowView` (MusicRowComponents.swift):
 * - Optional tabular index number (1, 2, 3...)
 * - 50×50dp artwork with active playing bars overlay
 * - Title (cyan when current) + optional Explicit badge
 * - Subtitle: optional emerald download badge + Artist + "• mm:ss"
 * - Single clean `•••` menu button (replaces 3 cluttered inline Android icon buttons!)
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
    onRemoveOffline: (() -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .auroraTactileClickable(pressedScale = 0.975f, onClick = onPlay)
            .clip(RoundedCornerShape(12.dp))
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
                DropdownMenuItem(
                    text = { Text("Buat Poster 3D AI", color = Color.White, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = AuroraColors.Cyan, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onOpenPoster()
                    },
                )
                if (onAddToPlaylist != null && localPlaylists.isNotEmpty()) {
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
