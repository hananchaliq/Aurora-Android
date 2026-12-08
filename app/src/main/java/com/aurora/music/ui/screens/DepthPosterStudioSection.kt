package com.aurora.music.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.media.DepthPosterRenderer
import com.aurora.music.media.PosterBitmapAndVideoExporter
import com.aurora.music.model.DepthEmojiSticker
import com.aurora.music.model.DepthLayoutPreset
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.theme.AuroraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

private val CURATED_STICKERS = listOf(
    "✨", "🎧", "🔥", "💿", "🖤", "⚡", "🌙", "🦋", "❤️‍🔥", "⭐", "🎵", "🫧", "🤍", "💫",
)

@Composable
fun DepthPosterStudioContent(
    initialTrack: Track,
    vm: AuroraViewModel,
    selectedTemplate: PosterTemplate,
    onSelectTemplate: (PosterTemplate) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by vm.uiState.collectAsState()

    val candidatePool = remember(initialTrack, uiState.queue, uiState.history, uiState.likedTracks, uiState.homeShelves) {
        (listOf(initialTrack) + uiState.queue + uiState.history.map { it.track } + uiState.likedTracks + uiState.homeShelves.flatMap { it.tracks })
            .distinctBy { it.id }
            .take(30)
    }

    var aspect by remember { mutableStateOf(PosterAspect.STORY_9X16) }
    var scene by remember(initialTrack.id) {
        val initialTracks = candidatePool.take(4).ifEmpty { listOf(initialTrack) }
        mutableStateOf(
            DepthPosterScene(
                layoutPreset = DepthLayoutPreset.VIRAL_3D,
                cards = DepthPosterScene.defaultCardsForTracks(initialTracks, DepthLayoutPreset.VIRAL_3D),
            ),
        )
    }
    var selectedCardId by remember(initialTrack.id) { mutableStateOf(scene.cards.firstOrNull()?.id) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    var customPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var subjectCutout by remember { mutableStateOf<Bitmap?>(null) }
    var isSegmenting by remember { mutableStateOf(false) }
    var segmentStatus by remember { mutableStateOf("Unggah foto untuk aktifkan AI Subjek Timbul") }

    val artworksByTrackId = remember { mutableStateMapOf<String, Bitmap>() }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    var isLivePreview by remember { mutableStateOf(false) }
    var segmentationJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    var songSearchQuery by remember { mutableStateOf("") }
    var songSearchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearchingSongs by remember { mutableStateOf(false) }

    var clipStart by remember { mutableFloatStateOf(0f) }
    var clipDuration by remember { mutableFloatStateOf(6f) }
    var includeLiveMusic by remember { mutableStateOf(true) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val latestScene by rememberUpdatedState(scene)
    val latestCanvasSize by rememberUpdatedState(canvasSize)

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            segmentationJob?.cancel()
            segmentationJob = scope.launch {
                isSegmenting = true
                segmentStatus = "Memindai objek utama (ML Kit AI)..."
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sample = 1
                        while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 1440) {
                            sample *= 2
                        }
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    }.getOrNull()
                }
                if (decoded != null) {
                    customPhoto = decoded
                    subjectCutout = null
                    val cutout = DepthPosterRenderer.segmentForegroundSubject(decoded)
                    subjectCutout = cutout
                    segmentStatus = if (cutout != null) {
                        "AI Subjek Timbul aktif — objek tampil di depan kartu!"
                    } else {
                        "Foto dimuat (model AI Play Services akan aktif saat tersedia)"
                    }
                } else {
                    segmentStatus = "Gagal memuat foto terpilih."
                }
                isSegmenting = false
            }
        }
    }

    // Load cover artworks for all active 1–5 cards
    LaunchedEffect(scene.cards.map { it.track.id }) {
        val missing = scene.cards.map { it.track }.filter { !artworksByTrackId.containsKey(it.id) }.distinctBy { it.id }
        for (t in missing) {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val req = okhttp3.Request.Builder().url(t.upgradedArtworkUrl()).build()
                    vm.ytClient.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.byteStream()?.let(BitmapFactory::decodeStream) else null
                    }
                }.getOrNull()
            }
            if (bmp != null) {
                artworksByTrackId[t.id] = bmp
            }
        }
    }

    // Sequential preview renderer: renders crisp 640px static frames or smooth non-thrashing Live Motion loop
    LaunchedEffect(scene, aspect, customPhoto, subjectCutout, artworksByTrackId.size, isLivePreview) {
        val previewW = 640
        val previewH = (previewW.toFloat() * aspect.height / aspect.width.coerceAtLeast(1)).roundToInt()
        val artworkSnapshot = artworksByTrackId.toMap()
        if (!isLivePreview) {
            delay(28L)
            previewBitmap = withContext(Dispatchers.Default) {
                DepthPosterRenderer.renderDepthCollageBitmap(
                    scene = scene,
                    aspect = aspect,
                    customPhoto = customPhoto,
                    subjectCutout = subjectCutout,
                    artworksByTrackId = artworkSnapshot,
                    targetWidth = previewW,
                    targetHeight = previewH,
                    animationPhase = null,
                )
            }
            return@LaunchedEffect
        }
        var phase = 0f
        while (isActive && isLivePreview) {
            val t0 = System.currentTimeMillis()
            val rendered = withContext(Dispatchers.Default) {
                DepthPosterRenderer.renderDepthCollageBitmap(
                    scene = scene,
                    aspect = aspect,
                    customPhoto = customPhoto,
                    subjectCutout = subjectCutout,
                    artworksByTrackId = artworkSnapshot,
                    targetWidth = previewW,
                    targetHeight = previewH,
                    animationPhase = phase,
                )
            }
            previewBitmap = rendered
            phase = (phase + 1f / 48f) % 1f
            val elapsed = System.currentTimeMillis() - t0
            delay((62L - elapsed).coerceAtLeast(16L))
        }
    }

    // Debounced song search for adding 1–5 tracks
    LaunchedEffect(songSearchQuery) {
        val q = songSearchQuery.trim()
        if (q.length < 2) {
            songSearchResults = emptyList()
            isSearchingSongs = false
            return@LaunchedEffect
        }
        delay(320L)
        isSearchingSongs = true
        songSearchResults = vm.searchTracksForPoster(q).take(8)
        isSearchingSongs = false
    }

    val selectedCard = scene.cards.firstOrNull { it.id == selectedCardId } ?: scene.cards.firstOrNull()
    val selectedSticker = scene.stickers.firstOrNull { it.id == selectedStickerId }

    fun addTrackToScene(track: Track) {
        if (scene.cards.size >= 5) {
            statusMsg = "Maksimal 5 kartu lagu dalam satu poster."
            return
        }
        val nextTracks = scene.cards.map { it.track } + track
        val rebuilt = DepthPosterScene.defaultCardsForTracks(nextTracks, scene.layoutPreset)
        scene = scene.copy(cards = rebuilt)
        selectedCardId = rebuilt.lastOrNull()?.id
        selectedStickerId = null
        statusMsg = null
    }

    fun removeCardFromScene(cardId: String) {
        if (scene.cards.size <= 1) return
        val nextTracks = scene.cards.filterNot { it.id == cardId }.map { it.track }
        val rebuilt = DepthPosterScene.defaultCardsForTracks(nextTracks, scene.layoutPreset)
        scene = scene.copy(cards = rebuilt)
        selectedCardId = rebuilt.firstOrNull()?.id
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Aurora 3D Depth Poster Studio",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        "1–5 Lagu • AI Subjek Timbul • Geser Langsung • Foto Live",
                        color = AuroraColors.TextSecondary,
                        fontSize = 11.5.sp,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White)
                }
            }
        }

        // Template switcher (keeps 3D Depth AI #1 + all 12 legacy templates!)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PosterTemplate.entries) { tpl ->
                    FilterChip(
                        selected = selectedTemplate == tpl,
                        onClick = { onSelectTemplate(tpl) },
                        label = { Text("${tpl.label} · ${tpl.badge}", fontSize = 12.sp) },
                    )
                }
            }
        }

        // Interactive Direct-Drag 3D Preview Canvas
        item {
            var activeDragId by remember { mutableStateOf<String?>(null) }
            var activeDragIsSticker by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val aspectRatio = aspect.width.toFloat() / aspect.height.toFloat()
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (aspect == PosterAspect.STORY_9X16) 0.72f else 0.84f)
                        .aspectRatio(aspectRatio)
                        .clip(RoundedCornerShape(22.dp))
                        .background(AuroraColors.Surface)
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(22.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(initialTrack.id) {
                            detectTapGestures { offset ->
                                val w = latestCanvasSize.width.coerceAtLeast(1).toFloat()
                                val h = latestCanvasSize.height.coerceAtLeast(1).toFloat()
                                val nx = offset.x / w
                                val ny = offset.y / h
                                val hitSticker = latestScene.stickers.minByOrNull { hypot(it.x - nx, it.y - ny) }
                                if (hitSticker != null && hypot(hitSticker.x - nx, hitSticker.y - ny) < 0.11f) {
                                    selectedStickerId = hitSticker.id
                                    return@detectTapGestures
                                }
                                val hitCard = latestScene.cards.minByOrNull { hypot(it.x - nx, it.y - ny) }
                                if (hitCard != null && hypot(hitCard.x - nx, hitCard.y - ny) < 0.24f) {
                                    selectedCardId = hitCard.id
                                    selectedStickerId = null
                                }
                            }
                        }
                        .pointerInput(initialTrack.id) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val w = latestCanvasSize.width.coerceAtLeast(1).toFloat()
                                    val h = latestCanvasSize.height.coerceAtLeast(1).toFloat()
                                    val nx = startOffset.x / w
                                    val ny = startOffset.y / h
                                    val hitSticker = latestScene.stickers.minByOrNull { hypot(it.x - nx, it.y - ny) }
                                    if (hitSticker != null && hypot(hitSticker.x - nx, hitSticker.y - ny) < 0.12f) {
                                        activeDragId = hitSticker.id
                                        activeDragIsSticker = true
                                        selectedStickerId = hitSticker.id
                                    } else {
                                        val hitCard = latestScene.cards.minByOrNull { hypot(it.x - nx, it.y - ny) }
                                        if (hitCard != null && hypot(hitCard.x - nx, hitCard.y - ny) < 0.28f) {
                                            activeDragId = hitCard.id
                                            activeDragIsSticker = false
                                            selectedCardId = hitCard.id
                                            selectedStickerId = null
                                        } else {
                                            activeDragId = null
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    val dragId = activeDragId ?: return@detectDragGestures
                                    change.consume()
                                    val w = latestCanvasSize.width.coerceAtLeast(1).toFloat()
                                    val h = latestCanvasSize.height.coerceAtLeast(1).toFloat()
                                    val dx = dragAmount.x / w
                                    val dy = dragAmount.y / h
                                    if (activeDragIsSticker) {
                                        scene = scene.copy(
                                            stickers = scene.stickers.map { st ->
                                                if (st.id == dragId) {
                                                    st.copy(
                                                        x = (st.x + dx).coerceIn(0.08f, 0.92f),
                                                        y = (st.y + dy).coerceIn(0.08f, 0.92f),
                                                    )
                                                } else st
                                            },
                                        )
                                    } else {
                                        scene = scene.copy(
                                            cards = scene.cards.map { c ->
                                                if (c.id == dragId) {
                                                    c.copy(
                                                        x = (c.x + dx).coerceIn(0.14f, 0.86f),
                                                        y = (c.y + dy).coerceIn(0.14f, 0.86f),
                                                    )
                                                } else c
                                            },
                                        )
                                    }
                                },
                                onDragEnd = { activeDragId = null },
                                onDragCancel = { activeDragId = null },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Preview 3D Depth Poster",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (isSegmenting) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x99000000)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                                Text("AI memisahkan subjek...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Quick canvas action bar: Upload Photo + Live Preview + Ratio
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { photoPicker.launch("image/*") },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (customPhoto == null) "Upload Foto" else "Ganti Foto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { isLivePreview = !isLivePreview },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLivePreview) AuroraColors.Cyan else AuroraColors.Elevated,
                            contentColor = if (isLivePreview) Color.Black else Color.White,
                        ),
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isLivePreview) "Live Aktif" else "Pratinjau Live", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "$segmentStatus • Geser kartu/emoji langsung di kanvas",
                    color = AuroraColors.TextSecondary,
                    fontSize = 11.sp,
                )
            }
        }

        // Aspect Ratio + Smart 1-5 Layout Presets
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Layout Otomatis & Rasio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DepthLayoutPreset.entries) { preset ->
                        FilterChip(
                            selected = scene.layoutPreset == preset,
                            onClick = {
                                val tracks = scene.cards.map { it.track }
                                val rebuilt = DepthPosterScene.defaultCardsForTracks(tracks, preset)
                                scene = scene.copy(layoutPreset = preset, cards = rebuilt)
                                selectedCardId = rebuilt.firstOrNull()?.id
                            },
                            label = { Text(preset.label, fontSize = 12.sp) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosterAspect.entries.forEach { asp ->
                        FilterChip(
                            selected = aspect == asp,
                            onClick = { aspect = asp },
                            label = { Text(asp.label, fontSize = 12.sp) },
                        )
                    }
                }
            }
        }

        // 1-5 Songs Picker & Live Search
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Lagu di Poster (${scene.cards.size}/5) — ketuk untuk atur 3D",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(scene.cards, key = { _, c -> c.id }) { idx, card ->
                        val isSel = selectedCard?.id == card.id
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSel) Color.White else AuroraColors.Elevated)
                                .clickable {
                                    selectedCardId = card.id
                                    selectedStickerId = null
                                }
                                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "${idx + 1}. ${card.track.title.take(15)}",
                                color = if (isSel) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            if (scene.cards.size > 1) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Hapus",
                                    tint = if (isSel) Color.Black else AuroraColors.TextSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { removeCardFromScene(card.id) },
                                )
                            }
                        }
                    }
                }

                if (scene.cards.size < 5) {
                    OutlinedTextField(
                        value = songSearchQuery,
                        onValueChange = { songSearchQuery = it },
                        placeholder = { Text("Cari lagu untuk ditambahkan (maks 5)...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isSearchingSongs) {
                        Text("Mencari lagu di YouTube Music...", color = AuroraColors.TextSecondary, fontSize = 11.5.sp)
                    } else if (songSearchResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            songSearchResults.take(5).forEach { track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AuroraColors.Elevated)
                                        .clickable {
                                            addTrackToScene(track)
                                            songSearchQuery = ""
                                            songSearchResults = emptyList()
                                        }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AsyncImage(
                                        model = track.upgradedArtworkUrl(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = AuroraColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.Rounded.Add, contentDescription = "Tambah", tint = AuroraColors.Cyan, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    } else {
                        val quickAdd = candidatePool.filter { cand -> scene.cards.none { it.track.id == cand.id } }.take(8)
                        if (quickAdd.isNotEmpty()) {
                            Text("Tambah Cepat dari Riwayat / Antrean", color = AuroraColors.TextSecondary, fontSize = 11.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(quickAdd, key = { it.id }) { cand ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(AuroraColors.Elevated)
                                            .clickable { addTrackToScene(cand) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = AuroraColors.Mint, modifier = Modifier.size(14.dp))
                                        Text(cand.title.take(18), color = Color.White, fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Card 3D Perspective & Tilt Sliders
        if (selectedCard != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Kemiringan 3D: ${selectedCard.track.title.take(24)}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                    )
                    DepthSliderRow("Tilt X (Atas/Bawah)", selectedCard.tiltX, -32f..32f, "${selectedCard.tiltX.roundToInt()}°") { v ->
                        scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(tiltX = v) else it })
                    }
                    DepthSliderRow("Tilt Y (Kiri/Kanan)", selectedCard.tiltY, -38f..38f, "${selectedCard.tiltY.roundToInt()}°") { v ->
                        scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(tiltY = v) else it })
                    }
                    DepthSliderRow("Rotasi Z", selectedCard.rotateZ, -26f..26f, "${selectedCard.rotateZ.roundToInt()}°") { v ->
                        scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(rotateZ = v) else it })
                    }
                    DepthSliderRow("Skala Kartu", selectedCard.scale, 0.65f..1.35f, "${(selectedCard.scale * 100).roundToInt()}%") { v ->
                        scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(scale = v) else it })
                    }
                    DepthSliderRow("Posisi Progress", selectedCard.progress, 0.08f..0.92f, "${(selectedCard.progress * 100).roundToInt()}%") { v ->
                        scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(progress = v) else it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ikon Hati Merah (Disukai)", color = Color.White, fontSize = 13.sp)
                        Switch(
                            checked = selectedCard.liked,
                            onCheckedChange = { liked ->
                                scene = scene.copy(cards = scene.cards.map { if (it.id == selectedCard.id) it.copy(liked = liked) else it })
                            },
                        )
                    }
                }
            }
        }

        // Global Liquid Glass, 4-Point Glint & AI Depth Controls
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Liquid Glass, Kilau & Depth AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                DepthSliderRow("Intensitas Liquid Glass", scene.liquidIntensity, 0f..1f, "${(scene.liquidIntensity * 100).roundToInt()}%") { v ->
                    scene = scene.copy(liquidIntensity = v)
                }
                DepthSliderRow("Kilau Bintang 4-Titik (Glint)", scene.glintStrength, 0f..1f, "${(scene.glintStrength * 100).roundToInt()}%") { v ->
                    scene = scene.copy(glintStrength = v)
                }
                DepthSliderRow("Bayangan Subjek Timbul", scene.subjectShadow, 0f..1f, "${(scene.subjectShadow * 100).roundToInt()}%") { v ->
                    scene = scene.copy(subjectShadow = v)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("AI Subjek Timbul di Depan Kartu", color = Color.White, fontSize = 13.sp)
                    Switch(checked = scene.depthCutoutEnabled, onCheckedChange = { scene = scene.copy(depthCutoutEnabled = it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Watermark Ikon Aurora (Transparan)", color = Color.White, fontSize = 13.sp)
                    Switch(checked = scene.showWatermark, onCheckedChange = { scene = scene.copy(showWatermark = it) })
                }
            }
        }

        // Draggable Emoji Stickers (Front / Back of AI Subject)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Stiker Emoji (Geser di Kanvas)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CURATED_STICKERS) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.Elevated)
                                .clickable {
                                    val st = DepthEmojiSticker(
                                        id = "em_${System.currentTimeMillis()}_${scene.stickers.size}",
                                        emoji = emoji,
                                        x = 0.25f + (scene.stickers.size % 4) * 0.16f,
                                        y = 0.35f + (scene.stickers.size % 3) * 0.16f,
                                    )
                                    scene = scene.copy(stickers = scene.stickers + st)
                                    selectedStickerId = st.id
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
                if (selectedSticker != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Stiker aktif: ${selectedSticker.emoji}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedSticker.inFrontOfSubject,
                                onClick = {
                                    scene = scene.copy(
                                        stickers = scene.stickers.map {
                                            if (it.id == selectedSticker.id) it.copy(inFrontOfSubject = !it.inFrontOfSubject) else it
                                        },
                                    )
                                },
                                label = { Text(if (selectedSticker.inFrontOfSubject) "Di Depan Subjek" else "Di Belakang", fontSize = 11.sp) },
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    scene = scene.copy(stickers = scene.stickers.filterNot { it.id == selectedSticker.id })
                                    selectedStickerId = null
                                },
                                label = { Text("Hapus", color = AuroraColors.Rose, fontSize = 11.sp) },
                            )
                        }
                    }
                    DepthSliderRow("Ukuran Emoji", selectedSticker.scale, 0.5f..2.0f, "${(selectedSticker.scale * 100).roundToInt()}%") { v ->
                        scene = scene.copy(stickers = scene.stickers.map { if (it.id == selectedSticker.id) it.copy(scale = v) else it })
                    }
                }
            }
        }

        // Export HD PNG & Live Photo Motion MP4
        item {
            val primaryTrack = scene.cards.firstOrNull()?.track ?: initialTrack
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(1.dp, AuroraColors.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Unduh Poster HD & Foto Live 3D", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sertakan Klip Audio Lagu Utama", color = Color.White, fontSize = 12.5.sp)
                    Switch(checked = includeLiveMusic, onCheckedChange = { includeLiveMusic = it })
                }
                DepthSliderRow("Durasi Foto Live 3D", clipDuration, 4f..12f, "${clipDuration.roundToInt()} dtk") { clipDuration = it }
                if (includeLiveMusic) {
                    DepthSliderRow(
                        "Mulai Audio (${primaryTrack.title.take(16)})",
                        clipStart,
                        0f..primaryTrack.durationSeconds.toFloat().coerceAtLeast(30f),
                        formatDuration(clipStart.toDouble()),
                    ) { clipStart = it }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            statusMsg = "Merender PNG 1080p HD..."
                            scope.launch {
                                runCatching {
                                    val hd = withContext(Dispatchers.Default) {
                                        DepthPosterRenderer.renderDepthCollageBitmap(
                                            scene = scene,
                                            aspect = aspect,
                                            customPhoto = customPhoto,
                                            subjectCutout = subjectCutout,
                                            artworksByTrackId = artworksByTrackId.toMap(),
                                            animationPhase = null,
                                        )
                                    }
                                    val uri = try {
                                        PosterBitmapAndVideoExporter.savePosterPngToGallery(
                                            context,
                                            hd,
                                            "Aurora_3DDepth_${primaryTrack.id}.png",
                                        )
                                    } finally {
                                        hd.recycle()
                                    }
                                    uri ?: throw IllegalStateException("Gagal menyimpan PNG.")
                                }.onSuccess {
                                    statusMsg = "Poster 3D HD 1080p tersimpan di Galeri/Pictures/Aurora!"
                                }.onFailure { err ->
                                    statusMsg = "Gagal simpan PNG: ${err.message}"
                                }
                                isExporting = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Simpan PNG", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    Button(
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            statusMsg = "Merender Foto Live 3D Motion MP4..."
                            scope.launch {
                                runCatching {
                                    PosterBitmapAndVideoExporter.exportAnimatedDepthLiveMp4(
                                        context = context,
                                        scene = scene,
                                        aspect = aspect,
                                        customPhoto = customPhoto,
                                        subjectCutout = subjectCutout,
                                        artworksByTrackId = artworksByTrackId.toMap(),
                                        audioTrack = primaryTrack,
                                        clipStartSeconds = clipStart.roundToInt(),
                                        clipDurationSeconds = clipDuration.roundToInt(),
                                        includeMusic = includeLiveMusic,
                                        ytClient = vm.ytClient,
                                    )
                                }.onSuccess {
                                    statusMsg = "Foto Live 3D MP4 tersimpan di Galeri/Movies/Aurora!"
                                }.onFailure { err ->
                                    statusMsg = "Gagal ekspor Live 3D: ${err.message}"
                                }
                                isExporting = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AuroraColors.Mint, contentColor = Color.Black),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isExporting) "Merender..." else "Foto Live 3D", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }

                statusMsg?.let { msg ->
                    Text(msg, color = AuroraColors.Mint, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DepthSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = AuroraColors.TextSecondary, fontSize = 12.sp)
            Text(valueLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = value, valueRange = range, onValueChange = onChange)
    }
}
