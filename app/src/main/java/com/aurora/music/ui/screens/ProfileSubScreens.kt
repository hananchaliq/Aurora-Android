package com.aurora.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.CollectionDetail
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.QueueSource
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraTrackRow
import com.aurora.music.ui.components.StreakBannerCard
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraHairlineDivider
import com.aurora.music.ui.theme.AuroraSwitch
import com.aurora.music.ui.theme.auroraTactileClickable
import java.util.Locale

@Composable
private fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .auroraTactileClickable(pressedScale = 0.90f, onClick = onBack)
                .clip(CircleShape)
                .background(AuroraColors.Surface)
                .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Kembali", tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailingAction?.invoke()
    }
}

// ============================================================================
// 1. COLLECTION & LOCAL PLAYLIST DETAIL (1:1 Port of iOS `PlaylistDetailView` & `LocalPlaylistDetailView`)
// ============================================================================

@Composable
fun CollectionDetailScreen(
    detail: CollectionDetail,
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = if (state.currentTrack != null) AuroraColors.BottomInsetWithMiniPlayer else AuroraColors.BottomInsetTabOnly

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(title = detail.item.title, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AsyncImage(
                        model = detail.item.thumbnailURL,
                        contentDescription = detail.item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AuroraColors.Surface),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(detail.item.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(
                            text = "${detail.item.subtitle} • ${detail.tracks.size} lagu",
                            color = AuroraColors.TextSecondary,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (detail.tracks.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable { vm.playTrack(detail.tracks.first(), detail.tracks, QueueSource.PLAYLIST) }
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Putar", color = Color.Black, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable { vm.playShuffled(detail.tracks, QueueSource.PLAYLIST) }
                                    .clip(CircleShape)
                                    .background(AuroraColors.Surface)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Acak", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            itemsIndexed(detail.tracks, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                AuroraTrackRow(
                    track = track,
                    indexNumber = idx + 1,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                    isLiked = likedIds.contains(track.id),
                    isOffline = offlineIds.contains(track.id),
                    isDownloading = state.downloadingIds.contains(track.id),
                    localPlaylists = state.localPlaylists,
                    onPlay = { vm.playTrack(track, detail.tracks, QueueSource.PLAYLIST) },
                    onToggleLike = { vm.toggleLike(track) },
                    onDownload = { vm.downloadOffline(track) },
                    onOpenPoster = { onOpenPoster(track) },
                    onEnqueueNext = { vm.enqueueNext(track) },
                    onAppendToQueue = { vm.appendToQueue(track) },
                    onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(track, plId) },
                    onRemoveOffline = { vm.removeOffline(track.id) },
                )
            }
        }
    }
}

@Composable
fun LocalPlaylistDetailScreen(
    playlist: LocalPlaylist,
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = if (state.currentTrack != null) AuroraColors.BottomInsetWithMiniPlayer else AuroraColors.BottomInsetTabOnly
    val isUserPlaylist = state.localPlaylists.any { it.id == playlist.id }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(
            title = playlist.title,
            onBack = onBack,
            trailingAction = if (isUserPlaylist) {
                {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AuroraColors.Surface)
                            .clickable {
                                vm.deleteLocalPlaylist(playlist.id)
                                onBack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus playlist", tint = AuroraColors.Rose, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                null
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AuroraColors.Surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        val thumb = playlist.tracks.firstOrNull()?.upgradedArtworkUrl()
                        if (thumb != null) {
                            AsyncImage(model = thumb, contentDescription = playlist.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.50f), modifier = Modifier.size(48.dp))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(playlist.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("${playlist.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.5.sp)
                    }
                    if (playlist.tracks.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable { vm.playTrack(playlist.tracks.first(), playlist.tracks, QueueSource.PLAYLIST) }
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Putar", color = Color.Black, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable { vm.playShuffled(playlist.tracks, QueueSource.PLAYLIST) }
                                    .clip(CircleShape)
                                    .background(AuroraColors.Surface)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Acak", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Text(
                            text = "Playlist ini masih kosong. Tambahkan lagu dari menu titik tiga pada lagu mana saja.",
                            color = AuroraColors.TextSecondary,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            itemsIndexed(playlist.tracks, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                AuroraTrackRow(
                    track = track,
                    indexNumber = idx + 1,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                    isLiked = likedIds.contains(track.id),
                    isOffline = offlineIds.contains(track.id),
                    isDownloading = state.downloadingIds.contains(track.id),
                    localPlaylists = state.localPlaylists,
                    onPlay = { vm.playTrack(track, playlist.tracks, QueueSource.PLAYLIST) },
                    onToggleLike = { vm.toggleLike(track) },
                    onDownload = { vm.downloadOffline(track) },
                    onOpenPoster = { onOpenPoster(track) },
                    onEnqueueNext = { vm.enqueueNext(track) },
                    onAppendToQueue = { vm.appendToQueue(track) },
                    onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(track, plId) },
                    onRemoveOffline = { vm.removeOffline(track.id) },
                )
            }
        }
    }
}

// ============================================================================
// 2. RIWAYAT PEMUTARAN (1:1 Port of iOS `ListeningHistoryView`)
// ============================================================================

@Composable
fun ListeningHistoryScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(
            title = "Riwayat",
            onBack = onBack,
            trailingAction = if (state.history.isNotEmpty()) {
                {
                    Text(
                        text = "Hapus",
                        color = AuroraColors.Rose,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { vm.clearHistory() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                null
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.ytHistory.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Riwayat & Favorit YouTube Music", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("${state.ytHistory.size} lagu tersinkron • Prioritas #1 Smart Shuffle", color = AuroraColors.Cyan, fontSize = 12.sp)
                        }
                        Row(
                            modifier = Modifier
                                .auroraTactileClickable { vm.playShuffled(state.ytHistory, QueueSource.HOME) }
                                .clip(CircleShape)
                                .background(Color.White)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                            Text("Acak", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                items(state.ytHistory.take(35), key = { "yth_${it.id}" }) { track ->
                    AuroraTrackRow(
                        track = track,
                        isCurrent = state.currentTrack?.id == track.id,
                        isPlaying = state.isPlaying,
                        isLiked = likedIds.contains(track.id),
                        isOffline = offlineIds.contains(track.id),
                        isDownloading = state.downloadingIds.contains(track.id),
                        localPlaylists = state.localPlaylists,
                        onPlay = { vm.playTrack(track, state.ytHistory, QueueSource.HOME) },
                        onToggleLike = { vm.toggleLike(track) },
                        onDownload = { vm.downloadOffline(track) },
                        onOpenPoster = { onOpenPoster(track) },
                        onEnqueueNext = { vm.enqueueNext(track) },
                        onAppendToQueue = { vm.appendToQueue(track) },
                        onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(track, plId) },
                        onRemoveOffline = { vm.removeOffline(track.id) },
                    )
                }
            }

            if (state.history.isEmpty() && state.ytHistory.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.History, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(40.dp))
                        Text("Belum ada riwayat pemutaran", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Masuk akun YouTube Music atau putar lagu di Aurora agar riwayat otomatis tersinkron di sini.", color = AuroraColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
            } else if (state.history.isNotEmpty()) {
                item {
                    Text("Baru Diputar di Perangkat", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
                val histTracks = state.history.map { it.track }
                items(state.history, key = { it.id }) { entry ->
                    AuroraTrackRow(
                        track = entry.track,
                        isCurrent = state.currentTrack?.id == entry.track.id,
                        isPlaying = state.isPlaying,
                        isLiked = likedIds.contains(entry.track.id),
                        isOffline = offlineIds.contains(entry.track.id),
                        isDownloading = state.downloadingIds.contains(entry.track.id),
                        localPlaylists = state.localPlaylists,
                        onPlay = { vm.playTrack(entry.track, histTracks, QueueSource.HOME) },
                        onToggleLike = { vm.toggleLike(entry.track) },
                        onDownload = { vm.downloadOffline(entry.track) },
                        onOpenPoster = { onOpenPoster(entry.track) },
                        onEnqueueNext = { vm.enqueueNext(entry.track) },
                        onAppendToQueue = { vm.appendToQueue(entry.track) },
                        onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(entry.track, plId) },
                        onRemoveOffline = { vm.removeOffline(entry.track.id) },
                    )
                }
            }
        }
    }
}

// ============================================================================
// 3. STATISTIK & RECAP (1:1 Port of iOS `StatsRecapView`)
// ============================================================================

@Composable
fun StatsRecapScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val topStats = remember(state.statsById) { state.statsById.values.sortedByDescending { it.playCount }.take(15) }
    val topArtists = remember(state.statsById) {
        state.statsById.values
            .groupBy { it.track.artist }
            .map { (artist, list) ->
                Triple(artist, list.sumOf { it.playCount }, list.firstOrNull()?.track?.upgradedArtworkUrl())
            }
            .sortedByDescending { it.second }
            .take(8)
    }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(title = "Statistik & Recap", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                StreakBannerCard(
                    streakDays = state.streakDays,
                    listenedToday = state.listenedToday,
                    onClick = {},
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatMetricCard(
                        value = "${state.totalMinutesListened}",
                        label = "Menit didengar",
                        icon = Icons.Rounded.Headphones,
                        tint = AuroraColors.Cyan,
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricCard(
                        value = "${state.history.size}",
                        label = "Total putar",
                        icon = Icons.Rounded.PlayCircle,
                        tint = AuroraColors.Iris,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (topStats.isNotEmpty()) {
                val topTracks = topStats.map { it.track }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Lagu Terpopuler Kamu", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .auroraTactileClickable { vm.playTrack(topTracks.first(), topTracks, QueueSource.HOME) }
                                .clip(CircleShape)
                                .background(Color.White)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("Putar Semua", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                itemsIndexed(topStats, key = { _, s -> "st_${s.track.id}" }) { idx, stat ->
                    AuroraTrackRow(
                        track = stat.track,
                        indexNumber = idx + 1,
                        isCurrent = state.currentTrack?.id == stat.track.id,
                        isPlaying = state.isPlaying,
                        isLiked = likedIds.contains(stat.track.id),
                        isOffline = offlineIds.contains(stat.track.id),
                        isDownloading = state.downloadingIds.contains(stat.track.id),
                        localPlaylists = state.localPlaylists,
                        onPlay = { vm.playTrack(stat.track, topTracks, QueueSource.HOME) },
                        onToggleLike = { vm.toggleLike(stat.track) },
                        onDownload = { vm.downloadOffline(stat.track) },
                        onOpenPoster = { onOpenPoster(stat.track) },
                        onEnqueueNext = { vm.enqueueNext(stat.track) },
                        onAppendToQueue = { vm.appendToQueue(stat.track) },
                        onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(stat.track, plId) },
                        onRemoveOffline = { vm.removeOffline(stat.track.id) },
                    )
                }
            }

            if (topArtists.isNotEmpty()) {
                item {
                    Text("Artis Teratas", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                itemsIndexed(topArtists, key = { idx, a -> "${idx}_${a.first}" }) { idx, (artist, count, artUrl) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "${idx + 1}",
                            color = AuroraColors.TextTertiary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(22.dp),
                        )
                        AsyncImage(
                            model = artUrl,
                            contentDescription = artist,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(AuroraColors.Surface),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(artist, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${count}x diputar", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(AuroraColors.Surface)
            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(value, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(label, color = AuroraColors.TextSecondary, fontSize = 12.sp)
    }
}

// ============================================================================
// 4. PENGATURAN LENGKAP (1:1 Port of iOS `SettingsView.swift`)
// ============================================================================

@Composable
fun SettingsScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenLiquidGlassSettings: () -> Unit,
) {
    val context = LocalContext.current
    var filterText by remember { mutableStateOf("") }
    var backupCopied by remember { mutableStateOf(false) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }

    fun matches(keywords: String): Boolean {
        val q = filterText.trim().lowercase()
        return q.isEmpty() || keywords.contains(q)
    }

    val totalBytes = remember(state.offlineTracks) { state.offlineTracks.sumOf { it.fileSizeBytes } }
    val storageLabel = remember(totalBytes) {
        val mb = totalBytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1f MB", mb)
    }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(title = "Pengaturan", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Search Bar inside Settings (Matches iOS Frame 00:03)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, tint = AuroraColors.TextSecondary, modifier = Modifier.size(19.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (filterText.isEmpty()) {
                            Text("Cari pengaturan...", color = AuroraColors.TextTertiary, fontSize = 14.5.sp)
                        }
                        BasicTextField(
                            value = filterText,
                            onValueChange = { filterText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(AuroraColors.Cyan),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (matches("youtube music akun login keluar sinkronisasi")) {
                item {
                    SettingsSectionCard(title = "YouTube Music") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Rounded.AccountCircle, null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(44.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (state.session.isSignedIn) state.session.displayName ?: "YouTube Music" else "Mode Tamu", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Sinkronkan riwayat, lagu disukai, pustaka & playlist", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Sinkronisasi otomatis dengan akun", state.autoSyncAccount) { vm.setAutoSyncAccount(it) }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        if (state.session.isSignedIn) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { vm.signOutYouTubeMusic() }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = AuroraColors.Rose, modifier = Modifier.size(20.dp))
                                Text("Keluar", color = AuroraColors.Rose, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenLogin).padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.Key, null, tint = AuroraColors.Cyan, modifier = Modifier.size(20.dp))
                                Text("Masuk dengan Google / YT Music", color = AuroraColors.Cyan, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (matches("tampilan liquid glass refraksi chromatic blur bevel lensa optik dynamic island lirik")) {
                item {
                    SettingsSectionCard(title = "Tampilan & Liquid Glass") {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenLiquidGlassSettings).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text("Liquid Glass Settings", color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                            Text(
                                "Refraksi ${state.liquidGlass.refraction.toInt()} • RGB ${state.liquidGlass.chromatic.toInt()}",
                                color = AuroraColors.TextSecondary,
                                fontSize = 12.sp,
                            )
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Dynamic Island Lirik Melayang", state.dynamicIslandLyricsEnabled) { vm.setDynamicIslandLyrics(it) }
                    }
                }
            }

            if (matches("suara pemutaran audio kualitas autoplay sponsorblock tempo pitch crossfade eq")) {
                item {
                    SettingsSectionCard(title = "Suara dan pemutaran") {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Kualitas Audio", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioQuality.entries.forEach { q ->
                                    val active = state.quality == q
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (active) Color.White else AuroraColors.Elevated)
                                            .clickable { vm.setQuality(q) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = when (q) {
                                                AudioQuality.HIGH -> "Tinggi"
                                                AudioQuality.BALANCED -> "Seimbang"
                                                AudioQuality.DATA_SAVER -> "Hemat"
                                            },
                                            color = if (active) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Radio Putar Otomatis (Smart YT Mix)", state.autoplayEnabled) { vm.setAutoplayEnabled(it) }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("SponsorBlock (Lewati Non-Musik)", state.sponsorBlockEnabled) { vm.setSponsorBlockEnabled(it) }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Varispeed Pitch (Slowed / Sped Up)", state.pitchShiftWithSpeed) { vm.setPitchShift(it) }
                    }
                }
            }

            if (matches("penyimpanan cache offline unduhan hapus")) {
                item {
                    SettingsSectionCard(title = "Penyimpanan") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.DownloadForOffline, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text("Lagu Offline", color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                            Text("${state.offlineTracks.size} lagu ($storageLabel)", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.ytClient.clearStreamCache()
                                    cacheNotice = "Cache stream berhasil dibersihkan."
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(cacheNotice ?: "Bersihkan Cache Stream & Gambar", color = AuroraColors.Cyan, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        }
                        if (state.offlineTracks.isNotEmpty()) {
                            AuroraHairlineDivider(startIndent = 16.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { vm.clearAllOfflineDownloads() }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, null, tint = AuroraColors.Rose, modifier = Modifier.size(19.dp))
                                Text("Hapus Semua Unduhan Offline", color = AuroraColors.Rose, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            if (matches("cadangan impor backup ekspor riwayat")) {
                item {
                    SettingsSectionCard(title = "Cadangan dan impor") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Aurora Backup", vm.exportBackupJson()))
                                    backupCopied = true
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.Share, null, tint = AuroraColors.Cyan, modifier = Modifier.size(19.dp))
                            Text(
                                text = if (backupCopied) "Backup JSON disalin ke Clipboard!" else "Salin Cadangan Statistik & Playlist (JSON)",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            if (matches("tentang aurora versi metrolist auvalys auralys")) {
                item {
                    SettingsSectionCard(title = "Tentang Aurora") {
                        SettingsInfoRow("Aplikasi", "Aurora v1.2.1 (Android • Liquid Glass)")
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsInfoRow("Core Engine", "Smart Shuffle ✨ • 3-Device Sync • Strict Lyrics", AuroraColors.Mint)
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsInfoRow("Fitur Kreatif", "Poster 3D AI (1–5 Lagu + Live) • 12 Audio FX")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            color = AuroraColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AuroraColors.Surface)
                .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
        AuroraSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsInfoRow(
    label: String,
    value: String,
    valueColor: Color = AuroraColors.TextSecondary,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = valueColor, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
