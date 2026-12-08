package com.aurora.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.GuitarChordService
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.ui.theme.AuroraColors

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
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) Color(0x1FFFFFFF) else Color.Transparent)
            .border(
                1.dp,
                if (isCurrent) AuroraColors.Cyan.copy(alpha = 0.35f) else Color.Transparent,
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = track.upgradedArtworkUrl(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AuroraColors.Elevated),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) AuroraColors.Cyan else AuroraColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} • ${formatDuration(track.durationSeconds)}",
                color = AuroraColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Suka",
                tint = if (isLiked) AuroraColors.Rose else AuroraColors.TextMuted,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(onClick = onOpenPoster, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Image,
                contentDescription = "Poster",
                tint = AuroraColors.TextMuted,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onDownload,
            enabled = !isOffline && !isDownloading,
            modifier = Modifier.size(34.dp),
        ) {
            when {
                isDownloading -> CircularProgressIndicator(
                    color = AuroraColors.Cyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                isOffline -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Offline",
                    tint = AuroraColors.Mint,
                    modifier = Modifier.size(19.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Unduh",
                    tint = AuroraColors.TextMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
fun AuroraCollectionCard(
    item: MusicCollectionItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        AsyncImage(
            model = item.thumbnailURL,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AuroraColors.Elevated),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = AuroraColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subtitle,
            color = AuroraColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GuitarFretboardDiagram(chordSymbol: String, modifier: Modifier = Modifier) {
    val diagram = GuitarChordService.getChordDiagram(chordSymbol)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x12FFFFFF))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(16.dp))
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

            // Nut
            drawLine(
                color = Color.White,
                start = Offset(padX, padTop),
                end = Offset(padX + gridW, padTop),
                strokeWidth = 3.dp.toPx(),
            )
            // 5 frets
            for (f in 1..5) {
                val y = padTop + (f * gridH / 5f)
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(padX, y),
                    end = Offset(padX + gridW, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            // 6 strings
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
