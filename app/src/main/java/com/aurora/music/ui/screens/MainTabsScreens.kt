package com.aurora.music.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.model.QueueSource
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraCollectionCard
import com.aurora.music.ui.components.AuroraTrackRow
import com.aurora.music.ui.theme.AuroraColors
import java.util.Calendar

private fun greetingText(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 11 -> "Selamat pagi"
        h < 15 -> "Selamat siang"
        h < 18 -> "Selamat sore"
        else -> "Selamat malam"
    }
}

@Composable
fun HomeScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
    onSearchMood: (String) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }

    val detail = state.selectedCollection
    if (detail != null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.closeCollection() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
                    }
                    Text(detail.item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0x12FFFFFF))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = detail.item.thumbnailURL,
                        contentDescription = detail.item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(detail.item.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(detail.item.subtitle, color = AuroraColors.TextSecondary, fontSize = 12.sp)
                        Button(
                            onClick = {
                                detail.tracks.firstOrNull()?.let { vm.playTrack(it, detail.tracks, QueueSource.PLAYLIST) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Putar Semua", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
            items(detail.tracks, key = { it.id }) { track ->
                AuroraTrackRow(
                    track = track,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                    isLiked = likedIds.contains(track.id),
                    isOffline = offlineIds.contains(track.id),
                    isDownloading = state.downloadingIds.contains(track.id),
                    onPlay = { vm.playTrack(track, detail.tracks, QueueSource.PLAYLIST) },
                    onToggleLike = { vm.toggleLike(track) },
                    onDownload = { vm.downloadOffline(track) },
                    onOpenPoster = { onOpenPoster(track) },
                )
            }
        }
        return
    }

    val quickPicks = remember(state.homeShelves) {
        state.homeShelves.flatMap { it.tracks }.distinctBy { it.id }.take(6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 185.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Greeting + Refresh
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(greetingText(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
                    Text("Aurora v1.2.0 • YouTube Music Ad-Free", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                }
                IconButton(onClick = { vm.refreshHomeAndAccount() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Segarkan", tint = AuroraColors.Cyan)
                }
            }
        }

        // 2x3 Quick Picks Grid
        if (quickPicks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickPicks.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { track ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x14FFFFFF))
                                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                                        .clickable { vm.playTrack(track, quickPicks, QueueSource.HOME) }
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AsyncImage(
                                        model = track.upgradedArtworkUrl(),
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                                    )
                                    Text(
                                        text = track.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Matte Listening Streak Card (synced across Windows, iOS & Android)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x26F59E0B)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = AuroraColors.Amber, modifier = Modifier.size(25.dp))
                }
                Column {
                    Text(
                        text = "${state.streakDays} hari berturut-turut",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = (-0.2).sp,
                    )
                    Text(
                        text = "Berkobar • ${state.totalMinutesListened} menit didengarkan",
                        color = AuroraColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Mood Chips
        item {
            val moods = listOf("Feel good", "Relax", "Sad", "Phonk", "Commute", "Focus")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(moods) { mood ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x16FFFFFF))
                            .border(1.dp, Color(0x1FFFFFFF), CircleShape)
                            .clickable { onSearchMood("$mood music") }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(mood, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Dynamic YouTube Music Shelves
        items(state.homeShelves, key = { it.id }) { shelf ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(shelf.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (shelf.collections.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shelf.collections, key = { it.id }) { col ->
                            AuroraCollectionCard(item = col, onClick = { vm.openCollection(col) })
                        }
                    }
                }
                if (shelf.tracks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shelf.tracks.take(6).forEach { track ->
                            AuroraTrackRow(
                                track = track,
                                isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                                isLiked = likedIds.contains(track.id),
                                isOffline = offlineIds.contains(track.id),
                                isDownloading = state.downloadingIds.contains(track.id),
                                onPlay = { vm.playTrack(track, shelf.tracks, QueueSource.HOME) },
                                onToggleLike = { vm.toggleLike(track) },
                                onDownload = { vm.downloadOffline(track) },
                                onOpenPoster = { onOpenPoster(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 185.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Pencarian", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { vm.updateSearch(it) },
                placeholder = { Text("Cari lagu, artis, atau playlist YouTube Music...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchFilter.entries) { filter ->
                    FilterChip(
                        selected = state.searchFilter == filter,
                        onClick = { vm.updateSearch(state.searchQuery, filter) },
                        label = {
                            Text(
                                when (filter) {
                                    SearchFilter.SONGS -> "Lagu"
                                    SearchFilter.PLAYLISTS -> "Playlist"
                                    SearchFilter.ALBUMS -> "Album"
                                    SearchFilter.ARTISTS -> "Artis"
                                }
                            )
                        },
                    )
                }
            }
        }

        if (state.searchResults.collections.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.searchResults.collections, key = { it.id }) { col ->
                        AuroraCollectionCard(item = col, onClick = { vm.openCollection(col) })
                    }
                }
            }
        }

        items(state.searchResults.tracks, key = { it.id }) { track ->
            AuroraTrackRow(
                track = track,
                isCurrent = state.currentTrack?.id == track.id,
                isLiked = likedIds.contains(track.id),
                isOffline = offlineIds.contains(track.id),
                isDownloading = state.downloadingIds.contains(track.id),
                onPlay = { vm.playTrack(track, state.searchResults.tracks, QueueSource.SEARCH) },
                onToggleLike = { vm.toggleLike(track) },
                onDownload = { vm.downloadOffline(track) },
                onOpenPoster = { onOpenPoster(track) },
            )
        }
    }
}

@Composable
fun LibraryScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
    onOpenSpotifyImporter: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var newPlName by remember { mutableStateOf("") }
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 185.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pustaka", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Button(
                    onClick = onOpenSpotifyImporter,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x286EF3C5), contentColor = AuroraColors.Mint),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Impor Spotify", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Disukai (${state.likedTracks.size})", "Playlist (${state.localPlaylists.size})", "Offline (${state.offlineTracks.size})").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(label, fontSize = 12.sp) },
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> items(state.likedTracks, key = { it.id }) { track ->
                AuroraTrackRow(
                    track = track,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying,
                    isLiked = true,
                    isOffline = offlineIds.contains(track.id),
                    isDownloading = state.downloadingIds.contains(track.id),
                    onPlay = { vm.playTrack(track, state.likedTracks, QueueSource.LIBRARY) },
                    onToggleLike = { vm.toggleLike(track) },
                    onDownload = { vm.downloadOffline(track) },
                    onOpenPoster = { onOpenPoster(track) },
                )
            }
            1 -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newPlName,
                            onValueChange = { newPlName = it },
                            placeholder = { Text("Nama playlist baru...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = {
                            if (newPlName.isNotBlank()) {
                                vm.createLocalPlaylist(newPlName)
                                newPlName = ""
                            }
                        }) { Text("Buat") }
                    }
                }
                items(state.localPlaylists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x12FFFFFF))
                            .clickable {
                                pl.tracks.firstOrNull()?.let { vm.playTrack(it, pl.tracks, QueueSource.PLAYLIST) }
                            }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.title, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${pl.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                        }
                        IconButton(onClick = { vm.deleteLocalPlaylist(pl.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = AuroraColors.Rose)
                        }
                    }
                }
            }
            2 -> items(state.offlineTracks, key = { it.id }) { rec ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        AuroraTrackRow(
                            track = rec.track,
                            isCurrent = state.currentTrack?.id == rec.track.id,
                    isPlaying = state.isPlaying,
                            isLiked = likedIds.contains(rec.track.id),
                            isOffline = true,
                            isDownloading = false,
                            onPlay = { vm.playTrack(rec.track, state.offlineTracks.map { it.track }, QueueSource.LIBRARY) },
                            onToggleLike = { vm.toggleLike(rec.track) },
                            onDownload = {},
                            onOpenPoster = { onOpenPoster(rec.track) },
                        )
                    }
                    IconButton(onClick = { vm.removeOffline(rec.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = AuroraColors.Rose)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileHubScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenLogin: () -> Unit,
    onOpenAudioFX: () -> Unit,
    onOpenLiquidSettings: () -> Unit,
    onOpenListenTogether: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 185.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Kamu", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
            Text("Aurora Android v1.2.0 • 1 Akun 3 Perangkat", color = AuroraColors.TextSecondary, fontSize = 12.sp)
        }

        // YouTube Music Account + Cross-Device Cloud Sync Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.session.isSignedIn) state.session.displayName ?: "YouTube Music" else "Mode Tamu Aurora",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = if (state.session.isSignedIn) {
                                when {
                                    state.isSyncingCloudVault -> "Menyinkronkan Streak & Playlist lintas perangkat..."
                                    state.lastCloudSyncAt != null -> "Tersinkron lintas Windows, iOS & Android"
                                    else -> "Riwayat, Streak & Smart Shuffle tersinkron"
                                }
                            } else {
                                "Masuk untuk sinkronisasi 3 perangkat"
                            },
                            color = if (state.lastCloudSyncAt != null && state.session.isSignedIn) AuroraColors.Mint else AuroraColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (state.session.isSignedIn) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                enabled = !state.isSyncingCloudVault,
                                onClick = { vm.syncCloudVaultNow() },
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Sinkronkan", tint = AuroraColors.Cyan)
                            }
                            IconButton(onClick = { vm.signOutYouTubeMusic() }) {
                                Icon(Icons.Rounded.Logout, contentDescription = "Keluar", tint = AuroraColors.Rose)
                            }
                        }
                    } else {
                        Button(
                            onClick = onOpenLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Masuk", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Pro Studio Shortcuts
        item {
            val posterSeedTrack = state.currentTrack
                ?: state.history.firstOrNull()?.track
                ?: state.homeShelves.flatMap { it.tracks }.firstOrNull()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioActionTile("Audio FX & EQ", Icons.Rounded.Equalizer, AuroraColors.Cyan, onOpenAudioFX, Modifier.weight(1f))
                    StudioActionTile("Liquid Glass", Icons.Rounded.WaterDrop, AuroraColors.Iris, onOpenLiquidSettings, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioActionTile("Dengar Bersama", Icons.Rounded.Radio, AuroraColors.Mint, onOpenListenTogether, Modifier.weight(1f))
                    StudioActionTile(
                        "Poster 3D AI",
                        Icons.Rounded.AutoAwesome,
                        AuroraColors.Amber,
                        { posterSeedTrack?.let(onOpenPoster) },
                        Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            Text("Riwayat Terakhir", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        items(state.history.take(20), key = { it.id }) { entry ->
            AuroraTrackRow(
                track = entry.track,
                isCurrent = state.currentTrack?.id == entry.track.id,
                isPlaying = state.isPlaying,
                isLiked = likedIds.contains(entry.track.id),
                isOffline = offlineIds.contains(entry.track.id),
                isDownloading = state.downloadingIds.contains(entry.track.id),
                onPlay = { vm.playTrack(entry.track, state.history.map { it.track }, QueueSource.HOME) },
                onToggleLike = { vm.toggleLike(entry.track) },
                onDownload = { vm.downloadOffline(entry.track) },
                onOpenPoster = { onOpenPoster(entry.track) },
            )
        }
    }
}

@Composable
private fun StudioActionTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x12FFFFFF))
            .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}
