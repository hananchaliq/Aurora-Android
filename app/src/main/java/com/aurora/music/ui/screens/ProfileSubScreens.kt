package com.aurora.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.AuroraApplication
import com.aurora.music.BuildConfig
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.BatchDownloadState
import com.aurora.music.model.CollectionDetail
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.QueueSource
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraDynamicIslandBridge
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraTrackRow
import com.aurora.music.ui.components.AuroraUpdateBanner
import com.aurora.music.ui.components.PlaylistCollageArtwork
import com.aurora.music.ui.components.StreakBannerCard
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraHairlineDivider
import com.aurora.music.ui.theme.AuroraSwitch
import com.aurora.music.ui.theme.TabularTextStyle
import com.aurora.music.ui.theme.auroraTactileClickable
import kotlinx.coroutines.delay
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

                        PlaylistBatchDownloadBar(
                            playlistId = detail.item.id,
                            tracks = detail.tracks,
                            offlineIds = offlineIds,
                            batchDownload = state.batchDownload,
                            onDownloadAll = { vm.downloadPlaylistOffline(detail.item.id, detail.tracks) },
                            onCancel = { vm.cancelBatchDownload() },
                        )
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
                    onOpenAddToPlaylist = { vm.openPlaylistPicker(track) },
                    onRemoveOffline = { vm.removeOffline(track.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalPlaylistDetailScreen(
    playlist: LocalPlaylist,
    state: AuroraUiState,
    vm: AuroraViewModel,
    onBack: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val livePlaylist = remember(state.localPlaylists, playlist) {
        state.localPlaylists.firstOrNull { it.id == playlist.id } ?: playlist
    }
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = if (state.currentTrack != null) AuroraColors.BottomInsetWithMiniPlayer else AuroraColors.BottomInsetTabOnly
    val isUserPlaylist = state.localPlaylists.any { it.id == livePlaylist.id }

    var isReorderMode by remember { mutableStateOf(false) }
    var showRenameSheet by remember { mutableStateOf(false) }
    var renameDraft by remember(livePlaylist.title) { mutableStateOf(livePlaylist.title) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddTracksSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        SubScreenTopBar(
            title = livePlaylist.title,
            onBack = onBack,
            trailingAction = if (isUserPlaylist) {
                {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.Surface)
                                .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                                .clickable {
                                    renameDraft = livePlaylist.title
                                    showRenameSheet = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Ganti nama playlist", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.Surface)
                                .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                                .clickable { showDeleteConfirm = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus playlist", tint = AuroraColors.Rose, modifier = Modifier.size(18.dp))
                        }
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
                    PlaylistCollageArtwork(
                        tracks = livePlaylist.tracks,
                        modifier = Modifier.size(200.dp),
                        cornerRadius = 20.dp,
                        iconSize = 48.dp,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(livePlaylist.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text("${livePlaylist.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.5.sp)
                    }
                    if (livePlaylist.tracks.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable { vm.playTrack(livePlaylist.tracks.first(), livePlaylist.tracks, QueueSource.PLAYLIST) }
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
                                    .auroraTactileClickable { vm.playShuffled(livePlaylist.tracks, QueueSource.PLAYLIST) }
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

                        PlaylistBatchDownloadBar(
                            playlistId = livePlaylist.id,
                            tracks = livePlaylist.tracks,
                            offlineIds = offlineIds,
                            batchDownload = state.batchDownload,
                            onDownloadAll = { vm.downloadPlaylistOffline(livePlaylist.id, livePlaylist.tracks) },
                            onCancel = { vm.cancelBatchDownload() },
                        )
                    }

                    if (isUserPlaylist) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .auroraTactileClickable(pressedScale = 0.95f) { showAddTracksSheet = true }
                                    .clip(CircleShape)
                                    .background(AuroraColors.Elevated)
                                    .border(0.75.dp, AuroraColors.Cyan.copy(alpha = 0.35f), CircleShape)
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = AuroraColors.Cyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Tambah Lagu", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            if (livePlaylist.tracks.size >= 2) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .auroraTactileClickable(pressedScale = 0.95f) { isReorderMode = !isReorderMode }
                                        .clip(CircleShape)
                                        .background(if (isReorderMode) AuroraColors.Cyan else AuroraColors.Surface)
                                        .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.SwapVert,
                                        null,
                                        tint = if (isReorderMode) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (isReorderMode) "Selesai Atur" else "Atur Urutan",
                                        color = if (isReorderMode) Color.Black else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    if (livePlaylist.tracks.isEmpty()) {
                        Text(
                            text = if (isUserPlaylist) {
                                "Playlist ini masih kosong. Ketuk \"Tambah Lagu\" untuk mencari dan menambahkan lagu favoritmu."
                            } else {
                                "Playlist ini masih kosong. Putar beberapa lagu agar daftar otomatis terisi."
                            },
                            color = AuroraColors.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            itemsIndexed(livePlaylist.tracks, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                AuroraTrackRow(
                    track = track,
                    indexNumber = idx + 1,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                    isLiked = likedIds.contains(track.id),
                    isOffline = offlineIds.contains(track.id),
                    isDownloading = state.downloadingIds.contains(track.id),
                    localPlaylists = state.localPlaylists,
                    onPlay = { vm.playTrack(track, livePlaylist.tracks, QueueSource.PLAYLIST) },
                    onToggleLike = { vm.toggleLike(track) },
                    onDownload = { vm.downloadOffline(track) },
                    onOpenPoster = { onOpenPoster(track) },
                    onEnqueueNext = { vm.enqueueNext(track) },
                    onAppendToQueue = { vm.appendToQueue(track) },
                    onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(track, plId) },
                    onOpenAddToPlaylist = { vm.openPlaylistPicker(track) },
                    onRemoveFromPlaylist = if (isUserPlaylist) {
                        { vm.removeTrackFromLocalPlaylist(livePlaylist.id, track.id) }
                    } else {
                        null
                    },
                    onRemoveOffline = { vm.removeOffline(track.id) },
                    isReorderMode = isUserPlaylist && isReorderMode,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < livePlaylist.tracks.lastIndex,
                    onMoveUp = { vm.moveTrackInLocalPlaylist(livePlaylist.id, idx, idx - 1) },
                    onMoveDown = { vm.moveTrackInLocalPlaylist(livePlaylist.id, idx, idx + 1) },
                )
            }
        }
    }

    // Rename Playlist Sheet
    if (showRenameSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRenameSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AuroraColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Ganti Nama Playlist", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AuroraColors.Elevated)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    if (renameDraft.isEmpty()) {
                        Text("Nama playlist...", color = AuroraColors.TextTertiary, fontSize = 14.5.sp)
                    }
                    BasicTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it.take(64) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(AuroraColors.Cyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "Batal",
                        color = AuroraColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showRenameSheet = false }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (renameDraft.isNotBlank()) Color.White else AuroraColors.Elevated)
                            .clickable(enabled = renameDraft.isNotBlank()) {
                                vm.renameLocalPlaylist(livePlaylist.id, renameDraft)
                                showRenameSheet = false
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            "Simpan",
                            color = if (renameDraft.isNotBlank()) Color.Black else AuroraColors.TextTertiary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    // Delete Confirmation Sheet
    if (showDeleteConfirm) {
        ModalBottomSheet(
            onDismissRequest = { showDeleteConfirm = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AuroraColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Hapus Playlist?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Playlist \"${livePlaylist.title}\" akan dihapus dan disinkronkan ke perangkat lain.",
                    color = AuroraColors.TextSecondary,
                    fontSize = 13.5.sp,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(AuroraColors.Elevated)
                            .clickable { showDeleteConfirm = false }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Batal", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(AuroraColors.Rose)
                            .clickable {
                                showDeleteConfirm = false
                                vm.deleteLocalPlaylist(livePlaylist.id)
                                onBack()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Hapus", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Quick Search & Add Tracks Sheet
    if (showAddTracksSheet) {
        AddTracksToPlaylistModal(
            playlist = livePlaylist,
            state = state,
            vm = vm,
            onDismiss = { showAddTracksSheet = false },
        )
    }
}

@Composable
private fun PlaylistBatchDownloadBar(
    playlistId: String,
    tracks: List<Track>,
    offlineIds: Set<String>,
    batchDownload: BatchDownloadState?,
    onDownloadAll: () -> Unit,
    onCancel: () -> Unit,
) {
    val isThisBatch = batchDownload?.playlistId == playlistId
    val totalUnique = remember(tracks) { tracks.distinctBy { it.id }.size }
    val offlineCount = remember(tracks, offlineIds) {
        tracks.distinctBy { it.id }.count { offlineIds.contains(it.id) }
    }
    val allOffline = totalUnique > 0 && offlineCount >= totalUnique

    if (isThisBatch && batchDownload != null) {
        val frac = (batchDownload.completed.toFloat() / batchDownload.total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AuroraColors.Surface)
                .border(0.75.dp, AuroraColors.Cyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Mengunduh ${batchDownload.completed}/${batchDownload.total} lagu...",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "Batal",
                    color = AuroraColors.Rose,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(AuroraColors.Elevated),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac.coerceAtLeast(0.05f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(AuroraColors.Cyan),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .auroraTactileClickable(pressedScale = 0.96f, enabled = !allOffline && batchDownload == null) {
                    onDownloadAll()
                }
                .clip(CircleShape)
                .background(if (allOffline) AuroraColors.Mint.copy(alpha = 0.14f) else AuroraColors.Surface)
                .border(
                    width = 0.75.dp,
                    color = if (allOffline) AuroraColors.Mint.copy(alpha = 0.40f) else AuroraColors.HairlineBorder,
                    shape = CircleShape,
                )
                .padding(vertical = 10.dp, horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (allOffline) Icons.Rounded.CheckCircle else Icons.Rounded.DownloadForOffline,
                contentDescription = null,
                tint = if (allOffline) AuroraColors.Mint else AuroraColors.Cyan,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    allOffline -> "Semua Tersimpan Offline ($totalUnique lagu)"
                    offlineCount > 0 -> "Unduh Semua (${totalUnique - offlineCount} tersisa)"
                    else -> "Unduh Semua Offline ($totalUnique lagu)"
                },
                color = if (allOffline) AuroraColors.Mint else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTracksToPlaylistModal(
    playlist: LocalPlaylist,
    state: AuroraUiState,
    vm: AuroraViewModel,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    val existingIds = remember(playlist.tracks) { playlist.tracks.map { it.id }.toSet() }
    val suggested = remember(state.likedTracks, state.history) {
        (state.likedTracks + state.history.map { it.track }).distinctBy { it.id }.take(20)
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(320)
        results = vm.searchTracksForPlaylist(trimmed)
        searching = false
    }

    val displayed = if (query.isBlank()) suggested else results

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AuroraColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tambah ke \"${playlist.title}\"", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    "Selesai",
                    color = AuroraColors.Cyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(AuroraColors.Elevated)
                    .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Search, null, tint = AuroraColors.TextSecondary, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Cari lagu untuk ditambahkan...", color = AuroraColors.TextTertiary, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(AuroraColors.Cyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Hapus",
                        tint = AuroraColors.TextTertiary,
                        modifier = Modifier.size(18.dp).clickable { query = "" },
                    )
                }
            }

            if (searching) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                }
            } else if (displayed.isEmpty()) {
                Text(
                    text = if (query.isBlank()) "Ketik judul lagu atau artis di kolom pencarian di atas." else "Tidak ditemukan hasil untuk \"$query\".",
                    color = AuroraColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(displayed, key = { "add_${it.id}" }) { tr ->
                        val added = existingIds.contains(tr.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AuroraColors.DeepSurface)
                                .clickable {
                                    if (!added) vm.addTrackToLocalPlaylist(tr, playlist.id)
                                }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = tr.upgradedArtworkUrl(),
                                contentDescription = tr.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(AuroraColors.Elevated),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(tr.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tr.artist, color = AuroraColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(
                                imageVector = if (added) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                                contentDescription = if (added) "Sudah ada" else "Tambahkan",
                                tint = if (added) AuroraColors.Mint else AuroraColors.Cyan,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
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
                        onOpenAddToPlaylist = { vm.openPlaylistPicker(track) },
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
                        onOpenAddToPlaylist = { vm.openPlaylistPicker(entry.track) },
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
                        onOpenAddToPlaylist = { vm.openPlaylistPicker(stat.track) },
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(value, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, style = TabularTextStyle)
        Text(label, color = AuroraColors.TextSecondary, fontSize = 13.sp)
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
    val lifecycleOwner = LocalLifecycleOwner.current
    var filterText by remember { mutableStateOf("") }
    var backupCopied by remember { mutableStateOf(false) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }
    var hasOverlayPerm by remember {
        mutableStateOf(AuroraDynamicIslandBridge.canDrawSystemOverlay(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = AuroraDynamicIslandBridge.canDrawSystemOverlay(context)
                vm.refreshDynamicIslandOverlayState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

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
            // Automatic In-App Update Banner inside Settings when a newer build is available
            state.availableUpdate?.let { update ->
                item {
                    AuroraUpdateBanner(
                        update = update,
                        onDismiss = { vm.dismissAvailableUpdate() },
                    )
                }
            }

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

            if (matches("tampilan liquid glass refraksi chromatic blur bevel lensa optik dynamic island overlay")) {
                item {
                    SettingsSectionCard(title = "Tampilan & Liquid Glass") {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenLiquidGlassSettings).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Text("Liquid Glass", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Dynamic Island", state.dynamicIslandEnabled) {
                            vm.setDynamicIslandEnabled(it)
                        }
                        if (state.dynamicIslandEnabled) {
                            AuroraHairlineDivider(startIndent = 16.dp)
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (hasOverlayPerm) {
                                        "Izin overlay aktif — Dynamic Island tetap tampil meski keluar dari Aurora."
                                    } else {
                                        "Aktif di dalam Aurora. Berikan izin overlay agar tetap hidup di layar lain."
                                    },
                                    color = if (hasOverlayPerm) AuroraColors.Mint else AuroraColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (hasOverlayPerm) AuroraColors.Elevated else Color.White)
                                        .clickable {
                                            runCatching {
                                                val intent = Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}"),
                                                )
                                                context.startActivity(intent)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = if (hasOverlayPerm) "Kelola Izin Overlay Sistem" else "Izinkan Tampil di Luar Aplikasi",
                                        color = if (hasOverlayPerm) Color.White else Color.Black,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (matches("suara pemutaran audio kualitas autoplay sponsorblock tempo pitch crossfade eq jeda latar background tiktok instagram game panggilan")) {
                item {
                    SettingsSectionCard(title = "Suara dan pemutaran") {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Kualitas Audio", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Putar Tanpa Jeda di Aplikasi Lain", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Tetap berputar saat membuka TikTok, Instagram, game, atau panggilan.",
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                            AuroraSwitch(
                                checked = state.mixAudioInBackground,
                                onCheckedChange = { vm.updateMixAudioInBackground(it) },
                            )
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Radio Putar Otomatis", state.autoplayEnabled) { vm.setAutoplayEnabled(it) }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("SponsorBlock (Lewati Non-Musik)", state.sponsorBlockEnabled) { vm.setSponsorBlockEnabled(it) }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        SettingsToggleRow("Varispeed Pitch (Slowed / Sped Up)", state.pitchShiftWithSpeed) { vm.setPitchShift(it) }
                    }
                }
            }

            if (matches("penyimpanan cache offline unduhan hapus batas storage")) {
                item {
                    val usedMb = totalBytes / (1024.0 * 1024.0)
                    val limitFraction = if (state.maxOfflineMb > 0) {
                        (usedMb / state.maxOfflineMb.toDouble()).toFloat().coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    SettingsSectionCard(title = "Penyimpanan") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                Text("Lagu Offline", color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                                Text(
                                    text = if (state.maxOfflineMb > 0) {
                                        "${state.offlineTracks.size} lagu • $storageLabel / ${state.maxOfflineMb} MB"
                                    } else {
                                        "${state.offlineTracks.size} lagu ($storageLabel)"
                                    },
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            if (state.maxOfflineMb > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(AuroraColors.Elevated),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(limitFraction.coerceAtLeast(if (totalBytes > 0L) 0.03f else 0f))
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    limitFraction > 0.88f -> AuroraColors.Rose
                                                    limitFraction > 0.65f -> AuroraColors.StreakFlame
                                                    else -> AuroraColors.Mint
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Batas Cache Offline (Auto-Hapus Terlama)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = when (state.maxOfflineMb) {
                                        0 -> "Tanpa Batas"
                                        1000 -> "1 GB"
                                        else -> "${state.maxOfflineMb} MB"
                                    },
                                    color = AuroraColors.Mint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(200 to "200 MB", 500 to "500 MB", 1000 to "1 GB", 0 to "Tanpa Batas").forEach { (mb, label) ->
                                    val active = state.maxOfflineMb == mb
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (active) Color.White else AuroraColors.Elevated)
                                            .clickable { vm.setMaxOfflineMb(mb) }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) Color.Black else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Batas Cache Gambar (Hemat RAM/Storage)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("${state.maxImageCacheMb} MB", color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(50, 80, 150, 240).forEach { mb ->
                                    val active = state.maxImageCacheMb == mb
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (active) Color.White else AuroraColors.Elevated)
                                            .clickable { vm.setMaxImageCacheMb(mb) }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${mb}MB",
                                            color = if (active) Color.Black else Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.ytClient.clearStreamCache()
                                    AuroraApplication.clearImageCache(context)
                                    cacheNotice = "Cache stream & gambar berhasil dibersihkan."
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

            if (matches("tentang aurora versi update pembaruan")) {
                item {
                    SettingsSectionCard(title = "Tentang Aurora") {
                        SettingsInfoRow("Versi", "Aurora v${BuildConfig.VERSION_NAME}")
                        AuroraHairlineDivider(startIndent = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.isCheckingUpdate) { vm.checkUpdateNow() }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, null, tint = AuroraColors.Cyan, modifier = Modifier.size(19.dp))
                            Text(
                                text = state.updateCheckNotice ?: "Periksa Pembaruan Aurora",
                                color = AuroraColors.Cyan,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.isCheckingUpdate) {
                                CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            }
                        }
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
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(AuroraColors.Surface),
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
