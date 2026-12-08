package com.aurora.music.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.aurora.music.data.GuitarChordService
import com.aurora.music.data.LrcParser
import com.aurora.music.media.PosterBitmapAndVideoExporter
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.GuitarFretboardDiagram
import com.aurora.music.ui.theme.AuroraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

@Composable
fun FullPlayerScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onDismiss: () -> Unit,
    onOpenAudioFX: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val track = state.currentTrack ?: return
    var mode by remember { mutableIntStateOf(0) } // 0 = Cover, 1 = Lirik, 2 = Chord, 3 = Antrean
    var transpose by remember { mutableIntStateOf(0) }
    var capo by remember { mutableIntStateOf(0) }

    val isLiked = state.likedTracks.any { it.id == track.id }
    val safeDur = state.durationSeconds.coerceAtLeast(1.0)
    val chordChart = remember(track, state.lyrics) { GuitarChordService.generateChordChart(track, state.lyrics) }
    val effectiveShift = transpose - capo

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF151929), Color(0xFF0A0C14), Color(0xFF05060A))
                )
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x1FFFFFFF))
                        .border(1.dp, Color(0x2EFFFFFF), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(state.streamBadge, color = AuroraColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { onOpenPoster(track) }) {
                    Icon(Icons.Rounded.Image, contentDescription = "Poster", tint = Color.White)
                }
            }

            // 4-Mode switcher
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Cover", "Lirik", "Chord", "Antrean").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = mode == idx,
                        onClick = { mode = idx },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Center Stage
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (mode) {
                    0 -> Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        AsyncImage(
                            model = track.upgradedArtworkUrl(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(28.dp))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(28.dp))
                                .pointerInput(track.id) {
                                    detectTapGestures(onDoubleTap = { vm.toggleLike(track) })
                                },
                        )
                    }

                    1 -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            listOf(
                                LyricsTranslateLang.OFF to "Asli",
                                LyricsTranslateLang.ID to "Indonesia",
                                LyricsTranslateLang.EN to "English",
                            ).forEach { (lang, label) ->
                                FilterChip(
                                    selected = state.translateLang == lang,
                                    onClick = { vm.setLyricsTranslation(lang) },
                                    label = { Text(label, fontSize = 11.sp) },
                                )
                            }
                        }
                        val lines = state.lyrics?.lines.orEmpty()
                        val activeIdx = remember(lines, state.currentTimeSeconds) {
                            if (state.lyrics?.isSynced == true) LrcParser.findActiveIndex(lines, state.currentTimeSeconds) else -1
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(lines) { idx, line ->
                                val active = idx == activeIdx
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (active) Color(0x1FFFFFFF) else Color.Transparent)
                                        .clickable { line.timeSeconds?.let { vm.commitSeek(it) } }
                                        .padding(10.dp),
                                ) {
                                    Text(
                                        text = line.text,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.55f),
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = if (active) 19.sp else 15.sp,
                                    )
                                    val tr = state.translatedLines?.getOrNull(idx)
                                    if (state.translateLang != LyricsTranslateLang.OFF && !tr.isNullOrBlank()) {
                                        Text(tr, color = AuroraColors.Cyan, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    2 -> Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Nada Dasar: ${GuitarChordService.transposeChord(chordChart.detectedKey, effectiveShift)}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Button(
                                onClick = {
                                    val easy = GuitarChordService.recommendedEasySetting(chordChart.detectedKey, chordChart.isMinorKey)
                                    transpose = easy.transpose
                                    capo = easy.capo
                                },
                                shape = CircleShape,
                            ) { Text("Kunci Mudah", fontSize = 11.sp) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Transpose: $transpose", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                            Button(onClick = { transpose = (transpose - 1).coerceAtLeast(-6) }) { Text("-") }
                            Button(onClick = { transpose = (transpose + 1).coerceAtMost(6) }) { Text("+") }
                            Text("Capo: $capo", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                            Button(onClick = { capo = (capo + 1) % 8 }) { Text("+Capo") }
                        }
                        GuitarFretboardDiagram(
                            chordSymbol = GuitarChordService.transposeChord(chordChart.detectedKey, effectiveShift),
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(chordChart.lines) { line ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x0FFFFFFF))
                                        .clickable { line.timeSeconds?.let { vm.commitSeek(it) } }
                                        .padding(10.dp),
                                ) {
                                    val chordsText = line.segments.mapNotNull { it.chord }
                                        .joinToString("  ") { GuitarChordService.transposeChord(it, effectiveShift) }
                                    Text(chordsText, color = AuroraColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(line.segments.joinToString("") { it.words }, color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(state.queue) { idx, qTrack ->
                            val isCur = idx == state.currentIndex
                            val isSmart = state.smartInjectedTrackIds.contains(qTrack.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCur) Color(0x22FFFFFF) else Color(0x0AFFFFFF))
                                    .clickable { vm.jumpToQueueIndex(idx) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = qTrack.upgradedArtworkUrl(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            qTrack.title,
                                            color = if (isCur) AuroraColors.Cyan else Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isSmart) {
                                            Text("✨ Smart", color = AuroraColors.Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Text(qTrack.artist, color = AuroraColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Track Info + Like
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = AuroraColors.TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { vm.toggleLike(track) }) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Suka",
                        tint = if (isLiked) AuroraColors.Rose else Color.White,
                    )
                }
            }

            // Zero-Stall Scrubber
            Slider(
                value = state.currentTimeSeconds.toFloat().coerceIn(0f, safeDur.toFloat()),
                valueRange = 0f..safeDur.toFloat(),
                onValueChange = { vm.beginSeek(it.toDouble()) },
                onValueChangeFinished = { vm.commitSeek(state.currentTimeSeconds) },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(state.currentTimeSeconds), color = AuroraColors.TextSecondary, fontSize = 11.sp)
                Text(formatDuration(safeDur), color = AuroraColors.TextSecondary, fontSize = 11.sp)
            }

            // Transport Controls (with 3-Mode Spotify Smart Shuffle!)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.cycleShuffleMode() }) {
                    Icon(
                        imageVector = if (state.shuffleMode == ShuffleMode.SMART) Icons.Rounded.AutoAwesome else Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = when (state.shuffleMode) {
                            ShuffleMode.SMART -> AuroraColors.Mint
                            ShuffleMode.STANDARD -> AuroraColors.Cyan
                            ShuffleMode.OFF -> Color.White.copy(alpha = 0.55f)
                        },
                    )
                }
                IconButton(onClick = { vm.previousTrack() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { vm.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoadingStream) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                IconButton(onClick = { vm.nextTrack() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = { vm.cycleRepeatMode() }) {
                    Icon(
                        if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) AuroraColors.Cyan else Color.White.copy(alpha = 0.55f),
                    )
                }
            }

            // Bottom quick tools pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0x16FFFFFF))
                    .border(1.dp, Color(0x22FFFFFF), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { mode = 1 }) { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Lirik", tint = Color.White) }
                IconButton(onClick = onOpenAudioFX) { Icon(Icons.Rounded.Equalizer, contentDescription = "EQ", tint = Color.White) }
                IconButton(onClick = { vm.downloadOffline(track) }) { Icon(Icons.Rounded.Download, contentDescription = "Offline", tint = Color.White) }
                IconButton(onClick = { mode = 3 }) { Icon(Icons.Rounded.QueueMusic, contentDescription = "Antrean", tint = Color.White) }
            }
        }
    }
}

@Composable
fun PosterStudioScreen(
    track: Track,
    vm: AuroraViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var template by remember { mutableStateOf(PosterTemplate.FOTOLIVE) }
    var isStory9x16 by remember { mutableStateOf(true) }
    var quote by remember { mutableStateOf("") }
    var clipStart by remember { mutableFloatStateOf(0f) }
    var clipDur by remember { mutableFloatStateOf(12f) }
    var artBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                withContext(Dispatchers.Main) { photoBitmap = bmp }
            }
        }
    }

    LaunchedEffect(track.id) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                URL(track.upgradedArtworkUrl()).openStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        artBitmap = loaded
    }

    LaunchedEffect(track.id, template, isStory9x16, quote, artBitmap, photoBitmap) {
        val rendered = withContext(Dispatchers.Default) {
            PosterBitmapAndVideoExporter.renderPosterBitmap(
                track = track,
                template = template,
                quote = quote,
                artworkBitmap = artBitmap,
                customPhotoBitmap = photoBitmap,
                isStory9x16 = isStory9x16,
            )
        }
        previewBitmap = rendered
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auvalys Poster & Video Studio", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Poster Preview",
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .aspectRatio(if (isStory9x16) 9f / 16f else 4f / 5f)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp)),
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PosterTemplate.entries) { tpl ->
                    FilterChip(
                        selected = template == tpl,
                        onClick = { template = tpl },
                        label = { Text(tpl.label, fontSize = 12.sp) },
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = isStory9x16, onClick = { isStory9x16 = true }, label = { Text("9:16 TikTok") })
                FilterChip(selected = !isStory9x16, onClick = { isStory9x16 = false }, label = { Text("4:5 Feed") })
                Button(onClick = { photoPicker.launch("image/*") }) { Text("Foto Kustom") }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = quote,
                onValueChange = { quote = it },
                placeholder = { Text("Kutipan lirik / caption poster...") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text("Mulai Klip: ${formatDuration(clipStart.toDouble())} • Durasi: ${clipDur.toInt()} dtk", color = AuroraColors.Cyan, fontSize = 12.sp)
            Slider(value = clipStart, valueRange = 0f..track.durationSeconds.toFloat().coerceAtLeast(30f), onValueChange = { clipStart = it })
            Slider(value = clipDur, valueRange = 10f..15f, onValueChange = { clipDur = it })
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val bmp = previewBitmap ?: return@Button
                        scope.launch {
                            val uri = PosterBitmapAndVideoExporter.savePosterPngToGallery(context, bmp, "Aurora_${track.id}.png")
                            statusMsg = if (uri != null) "Poster 1080p PNG tersimpan di Galeri/Pictures/Aurora!" else "Gagal menyimpan PNG."
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan PNG")
                }
                Button(
                    enabled = !isExporting,
                    onClick = {
                        val bmp = previewBitmap ?: return@Button
                        isExporting = true
                        statusMsg = "Merender MP4 1080p + Musik..."
                        scope.launch {
                            runCatching {
                                PosterBitmapAndVideoExporter.exportPosterMp4WithMusic(
                                    context, bmp, track, clipStart.toInt(), clipDur.toInt(), vm.ytClient
                                )
                            }.onSuccess {
                                statusMsg = "Video MP4 + Musik tersimpan di Galeri/Movies/Aurora!"
                            }.onFailure { err ->
                                statusMsg = "Gagal ekspor MP4: ${err.message}"
                            }
                            isExporting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.Mint, contentColor = Color.Black),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isExporting) "Merender..." else "Ekspor MP4")
                }
            }
            statusMsg?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(msg, color = AuroraColors.Mint, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun AudioFXScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Audio FX & 5-Band EQ", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AudioEQPreset.entries) { preset ->
                    FilterChip(
                        selected = state.eqPreset == preset,
                        onClick = { vm.setEqPreset(preset) },
                        label = { Text(preset.label, fontSize = 12.sp) },
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.eqBandsDb.forEachIndexed { idx, db ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(bandLabels[idx], color = AuroraColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(54.dp))
                        Slider(
                            value = db,
                            valueRange = -12f..12f,
                            onValueChange = { vm.setEqBand(idx, it) },
                            modifier = Modifier.weight(1f),
                        )
                        Text("${"%.1f".format(db)} dB", color = AuroraColors.Cyan, fontSize = 11.sp, modifier = Modifier.width(48.dp))
                    }
                }
            }
        }
        item {
            Text("Mood Tempo (Slowed / Nightcore)", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PlaybackMoodPreset.entries) { mood ->
                    FilterChip(
                        selected = state.moodPreset == mood,
                        onClick = { vm.setMoodPreset(mood) },
                        label = { Text(mood.label, fontSize = 12.sp) },
                    )
                }
            }
            Text("Kecepatan: ${"%.2f".format(state.playbackRate)}x", color = AuroraColors.TextSecondary, fontSize = 12.sp)
            Slider(value = state.playbackRate, valueRange = 0.7f..1.4f, onValueChange = { vm.setPlaybackRate(it) })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Pitch mengikuti tempo", color = Color.White, fontSize = 13.sp)
                Switch(checked = state.pitchShiftWithSpeed, onCheckedChange = { vm.setPitchShift(it) })
            }
            Text("Crossfade: ${state.crossfadeSeconds} detik", color = AuroraColors.TextSecondary, fontSize = 12.sp)
            Slider(value = state.crossfadeSeconds.toFloat(), valueRange = 0f..8f, steps = 7, onValueChange = { vm.setCrossfadeSeconds(it.toInt()) })
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("SponsorBlock (Lewati non-musik)", color = Color.White, fontSize = 13.sp)
                Switch(checked = state.sponsorBlockEnabled, onCheckedChange = { vm.setSponsorBlockEnabled(it) })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Dynamic Island Lirik Melayang", color = Color.White, fontSize = 13.sp)
                Switch(checked = state.dynamicIslandLyricsEnabled, onCheckedChange = { vm.setDynamicIslandLyrics(it) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioQuality.entries.forEach { q ->
                    FilterChip(selected = state.quality == q, onClick = { vm.setQuality(q) }, label = { Text(q.name, fontSize = 11.sp) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Timer Mati", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (m, label) ->
                    FilterChip(
                        selected = (m == null && state.sleepTimerRemainingSeconds == null),
                        onClick = { vm.setSleepTimer(m) },
                        label = { Text(label, fontSize = 11.sp) },
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidGlassSettingsScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    val cfg = state.liquidGlass
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Liquid Glass Settings", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
            }
            Text("Optik Snell's Law AGSL (Default: 13 / 6 / 20% / 7px / 38% / 220% / 1.06x / 0.70)", color = AuroraColors.TextSecondary, fontSize = 11.sp)
        }
        item {
            GlassSlider("Refraksi Kaca (Liquid Bend)", cfg.refraction, 0f..40f) { v -> vm.updateLiquidGlass { it.copy(refraction = v) } }
            GlassSlider("Chromatic Aberration (RGB)", cfg.chromatic, 0f..24f) { v -> vm.updateLiquidGlass { it.copy(chromatic = v) } }
            GlassSlider("Lebar Bezel Kaca (%)", cfg.bezelWidth, 8f..48f) { v -> vm.updateLiquidGlass { it.copy(bezelWidth = v) } }
            GlassSlider("Blur Navbar (px)", cfg.barBlur, 0f..30f) { v -> vm.updateLiquidGlass { it.copy(barBlur = v) } }
            GlassSlider("Tint Opacity Navbar (%)", cfg.tintOpacity, 5f..85f) { v -> vm.updateLiquidGlass { it.copy(tintOpacity = v) } }
            GlassSlider("Saturation (%)", cfg.saturation, 100f..260f) { v -> vm.updateLiquidGlass { it.copy(saturation = v) } }
            GlassSlider("Ukuran Keluar Lensa (Pop)", cfg.loupePop, 1.0f..1.35f) { v -> vm.updateLiquidGlass { it.copy(loupePop = v) } }
            GlassSlider("Elastisitas Jelly Motion", cfg.jelly, 0.1f..1.2f) { v -> vm.updateLiquidGlass { it.copy(jelly = v) } }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tampilkan Lensa Terus", color = Color.White, fontSize = 13.sp)
                Switch(checked = cfg.alwaysShowLens, onCheckedChange = { b -> vm.updateLiquidGlass { it.copy(alwaysShowLens = b) } })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Mode Terang (Light Glass)", color = Color.White, fontSize = 13.sp)
                Switch(checked = cfg.overLight, onCheckedChange = { b -> vm.updateLiquidGlass { it.copy(overLight = b) } })
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.resetLiquidGlass() }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset Default (13 / 6 / 20% / 7px / 38% / 220%)")
            }
        }
    }
}

@Composable
private fun GlassSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 13.sp)
            Text("${"%.2f".format(value)}", color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = value, valueRange = range, onValueChange = onChange)
    }
}

@Composable
fun ListenTogetherScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    var hostAddr by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Dengar Bersama (Wi-Fi LAN)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
        }
        Text(state.listenRoom.statusMessage, color = AuroraColors.TextSecondary, fontSize = 13.sp)
        if (state.listenRoom.isActive) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x16FFFFFF)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Kode Ruang: ${state.listenRoom.roomCode}", color = AuroraColors.Cyan, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("Alamat Host: ${state.listenRoom.hostAddress}", color = Color.White, fontSize = 13.sp)
                Text("Pendengar Aktif: ${state.listenRoom.peersCount}", color = AuroraColors.Mint, fontSize = 13.sp)
            }
            Button(
                onClick = { vm.listenTogether.leaveRoom() },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.Rose),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Keluar Ruang") }
        } else {
            Button(onClick = { vm.listenTogether.hostRoom() }, modifier = Modifier.fillMaxWidth()) {
                Text("Buat Ruang Host (AUR-XXXX)")
            }
            OutlinedTextField(value = hostAddr, onValueChange = { hostAddr = it }, label = { Text("IP:Port Host") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Kode Ruang (AUR-XXXX)") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { vm.listenTogether.joinRoom(hostAddr, code) }, modifier = Modifier.fillMaxWidth()) {
                Text("Gabung Ruang Teman")
            }
        }
    }
}

@Composable
fun SpotifyImporterScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    var url by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Impor Playlist Spotify (Gratis)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            placeholder = { Text("https://open.spotify.com/playlist/...") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !state.isImportingSpotify && url.isNotBlank(),
            onClick = { vm.previewSpotify(url) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Pratinjau Tautan Spotify") }
        state.spotifyStatus?.let { Text(it, color = AuroraColors.Mint, fontSize = 13.sp) }
        state.spotifyPreview?.let { preview ->
            Button(
                enabled = !state.isImportingSpotify,
                onClick = { vm.importSpotifyPreview() },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.Mint, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Impor ${preview.seeds.size} Lagu ke Aurora") }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleLoginWebViewScreen(
    onCookiesCaptured: (String, String?) -> Unit,
    onClose: () -> Unit,
) {
    var captured by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val allowedHosts = remember {
        listOf(
            "music.youtube.com",
            "youtube.com",
            "www.youtube.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "consent.google.com",
            "consent.youtube.com",
            "myaccount.google.com",
            "google.com",
            "www.google.com",
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Masuk YouTube Music", color = Color.White, fontWeight = FontWeight.Bold)
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val uri = request?.url ?: return true
                            if (!uri.scheme.equals("https", ignoreCase = true)) return true
                            val host = uri.host?.lowercase().orEmpty()
                            val allowed = allowedHosts.any { host == it || host.endsWith(".$it") }
                            return !allowed
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (captured) return
                            val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                            if (cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=")) {
                                captured = true
                                onCookiesCaptured(cookies, "Akun YouTube Music")
                            }
                        }
                    }
                    loadUrl("https://music.youtube.com")
                }
            },
        )
    }
}
