package com.aurora.music.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.media.DepthPosterRenderer
import com.aurora.music.media.PosterBitmapAndVideoExporter
import com.aurora.music.model.DepthEmojiSticker
import com.aurora.music.model.DepthLayoutPreset
import com.aurora.music.model.DepthPosterCardItem
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterCardTheme
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraHairlineDivider
import com.aurora.music.ui.theme.AuroraSlider
import com.aurora.music.ui.theme.AuroraSwitch
import com.aurora.music.ui.theme.auroraTactileClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val CURATED_EMOJIS = listOf(
    "✨", "🔥", "🖤", "🎧", "💿",
    "🌙", "⚡", "🪽", "🦋", "💫",
    "🥀", "🎶", "👑", "💎", "🤍",
)

private enum class StudioTab(val title: String) {
    PHOTO_SONGS("Foto & Lagu"),
    TILT_LIQUID("3D & Liquid"),
    EMOJI_RATIO("Emoji & Rasio"),
}

private enum class MotionExportMode(val label: String) {
    LIVE_PHOTO("Live Photo 3D"),
    VIDEO_MUSIC("Video + Musik"),
}

/**
 * Exact 1:1 Android Port of iOS `LyricStoryCardSheet.swift` (Flagship 3D Depth AI Poster Studio):
 * - Clean iOS top bar ("Tutup" | "Poster 3D & Story Studio" | "✨ 1080×1920")
 * - Interactive 3D Poster Canvas Stage with grab-point-preserving drag, dashed selection ring, Live preview, AI status pill
 * - Clean 3-tab capsule deck (`Foto & Lagu (N)` | `3D & Liquid` | `Emoji & Rasio`) — ZERO legacy templates, ZERO M3 slop
 * - Pinned bottom dual export bar (`Simpan PNG 1080p` | `Unduh Live Photo 3D` / `Unduh Video MP4`)
 */
@Composable
fun DepthPosterStudioContent(
    initialTrack: Track,
    vm: AuroraViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val uiState by vm.uiState.collectAsState()

    val (watermarkBitmap, cardIconBitmap) = remember(context) {
        DepthPosterRenderer.loadBrandAssets(context)
    }

    var activeTab by remember { mutableStateOf(StudioTab.PHOTO_SONGS) }
    var aspect by remember { mutableStateOf(PosterAspect.STORY_9X16) }
    var motionMode by remember { mutableStateOf(MotionExportMode.LIVE_PHOTO) }
    var scene by remember(initialTrack.id) {
        val seedTracks = buildList {
            add(initialTrack)
            val seen = hashSetOf(initialTrack.id)
            for (cand in (uiState.queue + uiState.likedTracks + uiState.history.map { it.track })) {
                if (seen.add(cand.id)) {
                    add(cand)
                    if (size >= 3) break
                }
            }
        }
        mutableStateOf(
            DepthPosterScene(
                layoutPreset = DepthLayoutPreset.CROWN_ARC,
                cards = DepthPosterScene.defaultCardsForTracks(seedTracks, DepthLayoutPreset.CROWN_ARC),
            ),
        )
    }

    var selectedCardId by remember { mutableStateOf<String?>(null) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    var customPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var subjectCutout by remember { mutableStateOf<Bitmap?>(null) }
    var isSegmenting by remember { mutableStateOf(false) }
    var aiStatusDetail by remember { mutableStateOf<String?>(null) }

    var songSearchQuery by remember { mutableStateOf("") }
    var songSearchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearchingSongs by remember { mutableStateOf(false) }

    var liveMotionPreview by remember { mutableStateOf(false) }
    var livePhase by remember { mutableFloatStateOf(0f) }

    var clipStart by remember { mutableFloatStateOf(0f) }
    var clipDuration by remember { mutableFloatStateOf(6f) }
    var isExporting by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var errorNotice by remember { mutableStateOf<String?>(null) }

    val artworksByTrackId = remember { mutableStateMapOf<String, Bitmap>() }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var canvasWidthPx by remember { mutableIntStateOf(1) }
    var canvasHeightPx by remember { mutableIntStateOf(1) }

    // Preload high-res square artwork for all selected cards
    LaunchedEffect(scene.cards.map { it.track.id }) {
        val missing = scene.cards.map { it.track }.distinctBy { it.id }.filter { !artworksByTrackId.containsKey(it.id) }
        missing.forEach { t ->
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    URL(t.upgradedArtworkUrl()).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (bmp != null) artworksByTrackId[t.id] = bmp
        }
    }

    // Live Photo Floating-Panels-Only 3D preview ticker (smooth 30fps with cached static backdrop!)
    LaunchedEffect(liveMotionPreview) {
        if (!liveMotionPreview) {
            livePhase = 0f
            return@LaunchedEffect
        }
        val startMs = System.currentTimeMillis()
        while (isActive && liveMotionPreview) {
            val elapsed = (System.currentTimeMillis() - startMs) % 3200L
            livePhase = elapsed / 3200f
            delay(33L)
        }
    }

    // Debounced live YouTube Music song search
    LaunchedEffect(songSearchQuery) {
        val q = songSearchQuery.trim()
        if (q.length < 2) {
            songSearchResults = emptyList()
            isSearchingSongs = false
            return@LaunchedEffect
        }
        isSearchingSongs = true
        delay(320L)
        val found = runCatching { vm.searchTracksForPoster(q) }.getOrDefault(emptyList())
        songSearchResults = found.take(8)
        isSearchingSongs = false
    }

    fun runAiSegmentationOn(photo: Bitmap) {
        scope.launch {
            isSegmenting = true
            statusNotice = null
            errorNotice = null
            aiStatusDetail = "AI memisahkan subjek & latar..."
            val outcome = DepthPosterRenderer.segmentForegroundSubject(
                context = context,
                sourcePhoto = photo,
                onStatus = { msg -> aiStatusDetail = msg },
            )
            subjectCutout = outcome.bitmap
            aiStatusDetail = outcome.detailMessage
            isSegmenting = false
        }
    }

    // Photo Picker with strict EXIF orientation normalization + 2-Tier Cinema AI Subject Cutout
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isSegmenting = true
            statusNotice = null
            errorNotice = null
            aiStatusDetail = "Memuat foto HD & kalibrasi EXIF..."
            val normalized = DepthPosterRenderer.loadNormalizedPhotoFromUri(context, uri, maxDim = 1920)
            if (normalized != null) {
                customPhoto = normalized
                subjectCutout = null
                runAiSegmentationOn(normalized)
            } else {
                isSegmenting = false
                aiStatusDetail = "Gagal membaca foto dari galeri."
            }
        }
    }

    // Cache flat 420×664 Spotify Liquid Glass cards so dragging 3D cards on canvas stays super fluid!
    val flatCardCacheKey = remember(scene.cards.map { Triple(it.id, it.progress, it.liked) }, scene.cardTheme, scene.liquidIntensity, artworksByTrackId.size) {
        Triple(
            scene.cards.map { "${it.id}_${(it.progress * 100).roundToInt()}_${it.liked}" },
            scene.cardTheme,
            (scene.liquidIntensity * 100).roundToInt(),
        )
    }
    var cachedFlatCards by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(flatCardCacheKey, artworksByTrackId.size) {
        val artsSnapshot = artworksByTrackId.toMap()
        val built = withContext(Dispatchers.Default) {
            DepthPosterRenderer.prepareFlatCards(scene, artsSnapshot, cardIconBitmap)
        }
        // Let Android API 26+ NativeAllocationRegistry reclaim old card bitmaps safely so in-flight preview renders never race!
        cachedFlatCards = built
    }

    // Cache static preview backdrop (photo + frosted glass + soft subject shadow) ONCE per photo/blur/aspect change!
    val previewW = 540
    val previewH = (previewW * aspect.height / aspect.width.coerceAtLeast(1)).coerceAtLeast(540)
    var cachedPreviewBackdrop by remember { mutableStateOf<com.aurora.music.media.PreparedPosterBackdrop?>(null) }
    LaunchedEffect(
        aspect,
        customPhoto,
        subjectCutout,
        (scene.bgBlur * 10).roundToInt(),
        (scene.liquidIntensity * 25).roundToInt(),
        scene.depthCutoutEnabled,
        (scene.subjectShadow * 25).roundToInt(),
    ) {
        val sceneSnapshot = scene
        val builtBackdrop = withContext(Dispatchers.Default) {
            DepthPosterRenderer.prepareStaticBackdrop(
                scene = sceneSnapshot,
                customPhoto = customPhoto,
                subjectCutout = subjectCutout,
                targetWidth = previewW,
                targetHeight = previewH,
            )
        }
        // Let API 26+ NativeAllocationRegistry reclaim old backdrop safely so in-flight preview frames never race!
        cachedPreviewBackdrop = builtBackdrop
    }

    // Render preview canvas bitmap smoothly on background thread (reuses static backdrop + flat cards -> ~4ms/frame!)
    LaunchedEffect(scene, aspect, customPhoto, subjectCutout, cachedFlatCards, cachedPreviewBackdrop, liveMotionPreview, livePhase) {
        if (!liveMotionPreview) delay(16L)
        val artsSnapshot = artworksByTrackId.toMap()
        val cardsSnapshot = cachedFlatCards
        val backdropSnapshot = cachedPreviewBackdrop
        val rendered = withContext(Dispatchers.Default) {
            DepthPosterRenderer.renderDepthCollageBitmap(
                scene = scene,
                aspect = aspect,
                customPhoto = customPhoto,
                subjectCutout = subjectCutout,
                artworksByTrackId = artsSnapshot,
                targetWidth = previewW,
                targetHeight = previewH,
                animationPhase = if (liveMotionPreview) livePhase else null,
                watermarkBitmap = watermarkBitmap,
                cardIconBitmap = cardIconBitmap,
                preRenderedCards = cardsSnapshot.takeIf { it.isNotEmpty() },
                preparedBackdrop = backdropSnapshot,
            )
        }
        previewBitmap = rendered
    }

    val latestScene by rememberUpdatedState(scene)
    val latestAspect by rememberUpdatedState(aspect)
    val primaryTrack = scene.cards.firstOrNull()?.track ?: initialTrack

    val candidateTracks = remember(songSearchQuery, songSearchResults, uiState.queue, uiState.likedTracks, uiState.history, initialTrack) {
        if (songSearchQuery.trim().length >= 2) {
            songSearchResults
        } else {
            val seen = HashSet<String>()
            val list = ArrayList<Track>()
            (listOf(initialTrack) + uiState.queue + uiState.likedTracks + uiState.history.map { it.track }).forEach { t ->
                if (seen.add(t.id)) list.add(t)
            }
            list.take(10)
        }
    }

    fun toggleTrack(candidate: Track) {
        val currentTracks = scene.cards.map { it.track }
        if (currentTracks.any { it.id == candidate.id }) {
            if (currentTracks.size <= 1) return
            val remaining = currentTracks.filter { it.id != candidate.id }
            val rebuilt = DepthPosterScene.defaultCardsForTracks(remaining, scene.layoutPreset)
            scene = scene.copy(cards = rebuilt)
            if (selectedCardId != null && rebuilt.none { it.id == selectedCardId }) {
                selectedCardId = null
            }
        } else {
            if (currentTracks.size >= 5) return
            val next = currentTracks + candidate
            scene = scene.copy(cards = DepthPosterScene.defaultCardsForTracks(next, scene.layoutPreset))
        }
    }

    fun updateTargetCards(transform: (DepthPosterCardItem) -> DepthPosterCardItem) {
        scene = scene.copy(
            cards = scene.cards.map { c ->
                if (selectedCardId == null || c.id == selectedCardId) transform(c) else c
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        // 1. Clean iOS Navigation Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tutup",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            Text(
                text = "Poster 3D & Story Studio",
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AuroraColors.Elevated)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(12.dp))
                Text(
                    text = "${aspect.width}×${aspect.height}",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // 2. Scrollable Canvas + 3-Tab Editor Deck
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Interactive 3D Poster Canvas Stage
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val stageRatio = aspect.width.toFloat() / aspect.height.toFloat()
                    val stageWidthFraction = when (aspect) {
                        PosterAspect.STORY_9X16 -> 0.62f
                        PosterAspect.FEED_4X5 -> 0.70f
                        PosterAspect.SQUARE_1X1 -> 0.70f
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth(stageWidthFraction)
                            .aspectRatio(stageRatio)
                            .shadow(22.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(RoundedCornerShape(24.dp))
                            .border(0.85.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                            .onSizeChanged {
                                canvasWidthPx = it.width.coerceAtLeast(1)
                                canvasHeightPx = it.height.coerceAtLeast(1)
                            }
                            .pointerInput(Unit) {
                                // Exact grab-point-preserving drag (zero teleporting, 1:1 with iOS!)
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = canvasWidthPx.toFloat().coerceAtLeast(1f)
                                    val h = canvasHeightPx.toFloat().coerceAtLeast(1f)
                                    val sx = down.position.x / w
                                    val sy = down.position.y / h
                                    val sc = latestScene
                                    val baseCardFrac = when (latestAspect) {
                                        PosterAspect.SQUARE_1X1 -> 0.27f
                                        PosterAspect.FEED_4X5 -> 0.32f
                                        PosterAspect.STORY_9X16 -> 0.38f
                                    }

                                    val hitEmoji = sc.stickers.reversed().firstOrNull { hypot(it.x - sx, it.y - sy) < 0.11f }
                                    val hitCard = if (hitEmoji == null) {
                                        sc.cards.reversed().firstOrNull { c ->
                                            val cwFrac = baseCardFrac * c.scale
                                            val chFrac = cwFrac * (664f / 420f) * (w / h)
                                            abs(c.x - sx) <= cwFrac * 0.58f && abs(c.y - sy) <= chFrac * 0.58f
                                        }
                                    } else {
                                        null
                                    }

                                    val startX: Float
                                    val startY: Float
                                    val draggingEmojiId: String?
                                    val draggingCardId: String?

                                    if (hitEmoji != null) {
                                        draggingEmojiId = hitEmoji.id
                                        draggingCardId = null
                                        startX = hitEmoji.x
                                        startY = hitEmoji.y
                                        selectedStickerId = hitEmoji.id
                                        selectedCardId = null
                                    } else if (hitCard != null) {
                                        draggingCardId = hitCard.id
                                        draggingEmojiId = null
                                        startX = hitCard.x
                                        startY = hitCard.y
                                        selectedCardId = hitCard.id
                                        selectedStickerId = null
                                    } else {
                                        selectedCardId = null
                                        selectedStickerId = null
                                        return@awaitEachGesture
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (!change.pressed) break
                                        val tx = change.position.x - down.position.x
                                        val ty = change.position.y - down.position.y
                                        if (hypot(tx, ty) > 2.5f) {
                                            change.consume()
                                            val nx = (startX + tx / w).coerceIn(0.06f, 0.94f)
                                            val ny = (startY + ty / h).coerceIn(0.08f, 0.94f)
                                            if (draggingEmojiId != null) {
                                                scene = scene.copy(
                                                    stickers = scene.stickers.map { if (it.id == draggingEmojiId) it.copy(x = nx, y = ny) else it },
                                                )
                                            } else if (draggingCardId != null) {
                                                scene = scene.copy(
                                                    cards = scene.cards.map { if (it.id == draggingCardId) it.copy(x = nx, y = ny) else it },
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                    ) {
                        previewBitmap?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratinjau Poster 3D",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // Dashed cyan selection indicator matching iOS DepthCollagePosterCanvas
                        if (selectedCardId != null || selectedStickerId != null) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                val baseCardW = when (aspect) {
                                    PosterAspect.SQUARE_1X1 -> size.width * 0.27f
                                    PosterAspect.FEED_4X5 -> size.width * 0.32f
                                    PosterAspect.STORY_9X16 -> size.width * 0.38f
                                }
                                scene.cards.firstOrNull { it.id == selectedCardId }?.let { c ->
                                    val cw = baseCardW * c.scale
                                    val ch = cw * (664f / 420f)
                                    drawRoundRect(
                                        color = AuroraColors.Cyan,
                                        topLeft = Offset(size.width * c.x - cw / 2f, size.height * c.y - ch / 2f),
                                        size = Size(cw, ch),
                                        cornerRadius = CornerRadius(18f, 18f),
                                        style = Stroke(width = 3.5f, pathEffect = dash),
                                    )
                                }
                                scene.stickers.firstOrNull { it.id == selectedStickerId }?.let { em ->
                                    val s = size.width * 0.14f * em.scale
                                    drawRoundRect(
                                        color = AuroraColors.Cyan,
                                        topLeft = Offset(size.width * em.x - s / 2f, size.height * em.y - s / 2f),
                                        size = Size(s, s),
                                        cornerRadius = CornerRadius(12f, 12f),
                                        style = Stroke(width = 2.8f, pathEffect = dash),
                                    )
                                }
                            }
                        }

                        if (isSegmenting) {
                            Box(
                                modifier = Modifier.fillMaxSize().background(Color(0x73000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xDE15161C))
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                                    Text("AI memisahkan subjek...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Under-Canvas Helper Bar + Live Preview Pill
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Geser kartu atau emoji di kanvas", color = AuroraColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.93f) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    liveMotionPreview = !liveMotionPreview
                                }
                                .clip(CircleShape)
                                .background(if (liveMotionPreview) Color.White else AuroraColors.Elevated)
                                .border(0.7.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (liveMotionPreview) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (liveMotionPreview) Color.Black else Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (liveMotionPreview) "Live Aktif" else "Live",
                                color = if (liveMotionPreview) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // AI Subject Cutout Status Banner (Exact iOS cyan tint + retry button if needed!)
                    val hasCutout = subjectCutout != null
                    val aiStatusText = when {
                        isSegmenting -> aiStatusDetail ?: "AI sedang memisahkan subjek dengan halus..."
                        customPhoto == null -> "Upload foto untuk aktifkan efek AI Subjek Timbul 3D"
                        hasCutout && scene.depthCutoutEnabled -> aiStatusDetail ?: "AI Subjek Timbul aktif • Objek tengah tampil di depan kartu"
                        hasCutout -> "AI Subjek Timbul siap (nonaktif sementara)"
                        else -> aiStatusDetail ?: "Foto dimuat • Gunakan foto dengan subjek/orang yang jelas"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (hasCutout) AuroraColors.Cyan.copy(alpha = 0.10f) else AuroraColors.Surface)
                            .border(
                                0.75.dp,
                                if (hasCutout) AuroraColors.Cyan.copy(alpha = 0.28f) else AuroraColors.HairlineBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (hasCutout) Icons.Rounded.Layers else Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = if (hasCutout) AuroraColors.Cyan else AuroraColors.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = aiStatusText,
                            color = if (hasCutout) Color.White.copy(alpha = 0.92f) else AuroraColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (customPhoto != null && !hasCutout && !isSegmenting) {
                            Text(
                                text = "Coba Ulang",
                                color = AuroraColors.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { customPhoto?.let { runAiSegmentationOn(it) } }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // 3. Clean 3-Tab Segmented Capsule Bar (Exact iOS Studio Tab Bar!)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StudioTab.entries.forEach { tab ->
                        val isSel = activeTab == tab
                        val icon = when (tab) {
                            StudioTab.PHOTO_SONGS -> Icons.Rounded.AutoAwesome
                            StudioTab.TILT_LIQUID -> Icons.Rounded.Tune
                            StudioTab.EMOJI_RATIO -> Icons.Rounded.EmojiEmotions
                        }
                        val label = if (tab == StudioTab.PHOTO_SONGS) "Foto & Lagu (${scene.cards.size})" else tab.title
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .auroraTactileClickable(pressedScale = 0.95f) { activeTab = tab }
                                .clip(CircleShape)
                                .background(if (isSel) Color.White else AuroraColors.Elevated)
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, null, tint = if (isSel) Color.Black else Color.White.copy(alpha = 0.78f), modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = label,
                                color = if (isSel) Color.Black else Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // 4. Active Tab Controls Card (cardSurface, 20dp radius, hairlineBorder)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AuroraColors.Surface)
                        .border(0.75.dp, AuroraColors.HairlineBorder, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (activeTab) {
                        StudioTab.PHOTO_SONGS -> {
                            // Top Row: Upload Photo + AI Timbul ON/OFF + Reset
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .auroraTactileClickable { photoPicker.launch("image/*") }
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(Color.White)
                                        .padding(vertical = 11.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Upload, null, tint = Color.Black, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (customPhoto == null) "Upload Foto Subjek" else "Ganti Foto Subjek",
                                        color = Color.Black,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .auroraTactileClickable { scene = scene.copy(depthCutoutEnabled = !scene.depthCutoutEnabled) }
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (scene.depthCutoutEnabled) AuroraColors.Cyan.copy(alpha = 0.14f) else AuroraColors.Elevated)
                                        .border(
                                            0.8.dp,
                                            if (scene.depthCutoutEnabled) AuroraColors.Cyan.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(13.dp),
                                        )
                                        .padding(horizontal = 11.dp, vertical = 11.dp),
                                ) {
                                    Text(
                                        text = if (scene.depthCutoutEnabled) "AI Timbul: ON" else "AI Timbul: OFF",
                                        color = if (scene.depthCutoutEnabled) AuroraColors.Cyan else Color.White.copy(alpha = 0.70f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                if (customPhoto != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .auroraTactileClickable {
                                                customPhoto = null
                                                subjectCutout = null
                                                scene = scene.copy(
                                                    bgBlur = 0f,
                                                    cards = DepthPosterScene.defaultCardsForTracks(scene.cards.map { it.track }, scene.layoutPreset),
                                                )
                                            }
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(AuroraColors.Elevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            // 4 Smart Auto 3D Layouts (2×2 Grid)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Tata Letak 3D Otomatis (${scene.cards.size}/5 Lagu)", color = AuroraColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                DepthLayoutPreset.entries.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        pair.forEach { preset ->
                                            val active = scene.layoutPreset == preset
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .auroraTactileClickable(pressedScale = 0.96f) {
                                                        scene = scene.copy(
                                                            layoutPreset = preset,
                                                            cards = DepthPosterScene.defaultCardsForTracks(scene.cards.map { it.track }, preset),
                                                        )
                                                    }
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (active) Color.White else AuroraColors.Elevated)
                                                    .padding(vertical = 9.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(preset.label, color = if (active) Color.Black else Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // Selected 1–5 Songs Chips
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Lagu Terpilih (1–5 Kartu) — ketuk atur 3D", color = AuroraColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    if (selectedCardId != null) {
                                        Text(
                                            text = "Atur semua",
                                            color = AuroraColors.Cyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { selectedCardId = null },
                                        )
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    itemsIndexed(scene.cards, key = { _, c -> c.id }) { idx, card ->
                                        val isSel = selectedCardId == card.id
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isSel) AuroraColors.Cyan.copy(alpha = 0.20f) else AuroraColors.Elevated)
                                                .border(
                                                    if (isSel) 1.2.dp else 0.7.dp,
                                                    if (isSel) AuroraColors.Cyan else Color.White.copy(alpha = 0.10f),
                                                    CircleShape,
                                                )
                                                .clickable {
                                                    selectedCardId = if (isSel) null else card.id
                                                    selectedStickerId = null
                                                }
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            AsyncImage(
                                                model = card.track.upgradedArtworkUrl(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)),
                                            )
                                            Text(
                                                text = "${idx + 1}. ${card.track.title.take(14)}",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                            if (scene.cards.size > 1) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Hapus lagu",
                                                    tint = Color.White.copy(alpha = 0.65f),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { toggleTrack(card.track) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Live YouTube Music Song Search Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AuroraColors.Elevated)
                                    .padding(horizontal = 11.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(16.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (songSearchQuery.isEmpty()) {
                                        Text("Cari lagu YouTube Music untuk ditambahkan (maks. 5)...", color = AuroraColors.TextTertiary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    BasicTextField(
                                        value = songSearchQuery,
                                        onValueChange = { songSearchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                                        cursorBrush = SolidColor(AuroraColors.Cyan),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (isSearchingSongs) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else if (songSearchQuery.isNotEmpty()) {
                                    Icon(
                                        Icons.Rounded.Cancel,
                                        contentDescription = "Hapus",
                                        tint = AuroraColors.TextTertiary,
                                        modifier = Modifier.size(16.dp).clickable {
                                            songSearchQuery = ""
                                            songSearchResults = emptyList()
                                        },
                                    )
                                }
                            }

                            // Track Picker List
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                candidateTracks.take(8).forEach { cand ->
                                    val added = scene.cards.any { it.track.id == cand.id }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .auroraTactileClickable(pressedScale = 0.975f) { toggleTrack(cand) }
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (added) AuroraColors.Mint.copy(alpha = 0.10f) else AuroraColors.Elevated)
                                            .border(
                                                0.8.dp,
                                                if (added) AuroraColors.Mint.copy(alpha = 0.35f) else Color.Transparent,
                                                RoundedCornerShape(12.dp),
                                            )
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AsyncImage(
                                            model = cand.upgradedArtworkUrl(),
                                            contentDescription = cand.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(cand.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(cand.artist, color = AuroraColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Icon(
                                            imageVector = if (added) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle,
                                            contentDescription = null,
                                            tint = if (added) AuroraColors.Mint else Color.White.copy(alpha = 0.35f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }

                        StudioTab.TILT_LIQUID -> {
                            val selectedCard = scene.cards.firstOrNull { it.id == selectedCardId }
                            val refCard = selectedCard ?: scene.cards.firstOrNull()

                            // Active target banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AuroraColors.Elevated)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (selectedCard != null) "Mengatur Kartu Terpilih" else "Mengatur Semua Kartu (${scene.cards.size})",
                                        color = AuroraColors.Cyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = selectedCard?.track?.title ?: "Ketuk kartu di kanvas untuk atur individual",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (selectedCard != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .clickable { selectedCardId = null }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text("Atur Semua", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Frosted Glass Card Theme Picker
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("Warna Frosted Glass Kartu", color = AuroraColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    items(PosterCardTheme.entries) { theme ->
                                        val active = scene.cardTheme == theme
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (active) Color.White else AuroraColors.Elevated)
                                                .clickable { scene = scene.copy(cardTheme = theme) }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                        ) {
                                            Text(theme.label, color = if (active) Color.Black else Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // 3D Perspective Sliders
                            StudioSliderRow("Kemiringan Y (Kiri–Kanan 3D)", refCard?.tiltY ?: 0f, -30f..30f, "${(refCard?.tiltY ?: 0f).roundToInt()}°") { v ->
                                updateTargetCards { it.copy(tiltY = v) }
                            }
                            StudioSliderRow("Kemiringan X (Atas–Bawah 3D)", refCard?.tiltX ?: 0f, -26f..26f, "${(refCard?.tiltX ?: 0f).roundToInt()}°") { v ->
                                updateTargetCards { it.copy(tiltX = v) }
                            }
                            StudioSliderRow("Rotasi Z (Miring Kartu)", refCard?.rotateZ ?: 0f, -24f..24f, "${(refCard?.rotateZ ?: 0f).roundToInt()}°") { v ->
                                updateTargetCards { it.copy(rotateZ = v) }
                            }
                            StudioSliderRow("Skala Kartu", (refCard?.scale ?: 1f) * 100f, 65f..130f, "${((refCard?.scale ?: 1f) * 100f).roundToInt()}%") { v ->
                                updateTargetCards { it.copy(scale = v / 100f) }
                            }
                            StudioSliderRow("Posisi Progress Lagu", (refCard?.progress ?: 0.42f) * 100f, 8f..92f, "${((refCard?.progress ?: 0.42f) * 100f).roundToInt()}%") { v ->
                                updateTargetCards { it.copy(progress = v / 100f) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tanda Disukai (Spotify ✓)", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                AuroraSwitch(
                                    checked = refCard?.liked ?: true,
                                    activeColor = AuroraColors.SpotifyGreen,
                                    onCheckedChange = { v -> updateTargetCards { it.copy(liked = v) } },
                                )
                            }

                            AuroraHairlineDivider()

                            // Liquid Glass, Optical Lens Flare & Depth Shadow Sliders
                            StudioSliderRow("Transparansi & Blur Liquid Glass", scene.liquidIntensity * 100f, 15f..100f, "${(scene.liquidIntensity * 100f).roundToInt()}%") { v ->
                                scene = scene.copy(liquidIntensity = v / 100f)
                            }
                            StudioSliderRow("Kilau Lensa Optik (Lens Flare)", scene.glintStrength * 100f, 0f..100f, "${(scene.glintStrength * 100f).roundToInt()}%") { v ->
                                scene = scene.copy(glintStrength = v / 100f)
                            }
                            StudioSliderRow("Bayangan Subjek Timbul", scene.subjectShadow * 100f, 0f..100f, "${(scene.subjectShadow * 100f).roundToInt()}%") { v ->
                                scene = scene.copy(subjectShadow = v / 100f)
                            }
                            StudioSliderRow("Blur Latar Foto", scene.bgBlur, 0f..32f, "${scene.bgBlur.roundToInt()}px") { v ->
                                scene = scene.copy(bgBlur = v)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Watermark Ikon Aurora (Tengah Atas)", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                AuroraSwitch(
                                    checked = scene.showWatermark,
                                    onCheckedChange = { scene = scene.copy(showWatermark = it) },
                                )
                            }
                        }

                        StudioTab.EMOJI_RATIO -> {
                            // Canvas Aspect Ratio Segmented Picker
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Rasio Kanvas Poster", color = AuroraColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AuroraColors.Elevated)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    PosterAspect.entries.forEach { asp ->
                                        val active = aspect == asp
                                        val label = when (asp) {
                                            PosterAspect.STORY_9X16 -> "Story 9:16"
                                            PosterAspect.FEED_4X5 -> "Feed 4:5"
                                            PosterAspect.SQUARE_1X1 -> "Square 1:1"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (active) Color.White else Color.Transparent)
                                                .clickable { aspect = asp }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(label, color = if (active) Color.Black else Color.White.copy(alpha = 0.80f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // 5×3 Curated Emoji Stickers Grid
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Tambah Stiker Emoji (Geser bebas di kanvas)", color = AuroraColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                CURATED_EMOJIS.chunked(5).forEach { row ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        row.forEach { em ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .auroraTactileClickable(pressedScale = 0.92f) {
                                                        val idx = scene.stickers.size
                                                        val item = DepthEmojiSticker(
                                                            id = "em_${System.currentTimeMillis()}_$idx",
                                                            emoji = em,
                                                            x = 0.34f + (idx % 3) * 0.16f,
                                                            y = 0.28f + (idx % 2) * 0.24f,
                                                            scale = 1.0f,
                                                            rotation = ((idx % 3) - 1) * 10f,
                                                            inFrontOfSubject = true,
                                                        )
                                                        scene = scene.copy(stickers = scene.stickers + item)
                                                        selectedStickerId = item.id
                                                        selectedCardId = null
                                                    }
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(AuroraColors.Elevated),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(em, fontSize = 20.sp)
                                            }
                                        }
                                    }
                                }

                                val activeEmoji = scene.stickers.firstOrNull { it.id == selectedStickerId }
                                if (activeEmoji != null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(AuroraColors.Elevated)
                                            .padding(11.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Stiker aktif: ${activeEmoji.emoji}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                                    .clickable {
                                                        scene = scene.copy(
                                                            stickers = scene.stickers.map {
                                                                if (it.id == activeEmoji.id) it.copy(inFrontOfSubject = !it.inFrontOfSubject) else it
                                                            },
                                                        )
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                            ) {
                                                Text(if (activeEmoji.inFrontOfSubject) "Depan Subjek" else "Belakang Subjek", color = Color.Black, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Text(
                                                text = "Hapus",
                                                color = AuroraColors.Rose,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clickable {
                                                    scene = scene.copy(stickers = scene.stickers.filterNot { it.id == activeEmoji.id })
                                                    selectedStickerId = null
                                                },
                                            )
                                        }
                                        StudioSliderRow("Ukuran Emoji", activeEmoji.scale * 100f, 55f..190f, "${(activeEmoji.scale * 100f).roundToInt()}%") { v ->
                                            scene = scene.copy(stickers = scene.stickers.map { if (it.id == activeEmoji.id) it.copy(scale = v / 100f) else it })
                                        }
                                        StudioSliderRow("Rotasi Emoji", activeEmoji.rotation, -45f..45f, "${activeEmoji.rotation.roundToInt()}°") { v ->
                                            scene = scene.copy(stickers = scene.stickers.map { if (it.id == activeEmoji.id) it.copy(rotation = v) else it })
                                        }
                                    }
                                }
                            }

                            AuroraHairlineDivider()

                            // Live Photo 3D vs Video + Music Export Selector
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Mode Unduhan Bergerak", color = AuroraColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AuroraColors.Elevated)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    MotionExportMode.entries.forEach { m ->
                                        val active = motionMode == m
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (active) Color.White else Color.Transparent)
                                                .clickable { motionMode = m }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(m.label, color = if (active) Color.Black else Color.White.copy(alpha = 0.80f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                StudioSliderRow("Durasi Animasi 3D", clipDuration, 4f..12f, "${clipDuration.roundToInt()} dtk") { clipDuration = it }

                                if (motionMode == MotionExportMode.VIDEO_MUSIC) {
                                    StudioSliderRow(
                                        "Potongan Audio (${primaryTrack.title.take(18)})",
                                        clipStart,
                                        0f..primaryTrack.durationSeconds.toFloat().coerceAtLeast(30f),
                                        "mulai ${formatDuration(clipStart.toDouble())}",
                                    ) { clipStart = it }
                                } else {
                                    Text(
                                        "Menyimpan animasi Spatial 3D Parallax 1080p MP4 halus ke Galeri/Movies/Aurora.",
                                        color = AuroraColors.TextSecondary,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Pinned Clean Bottom Dual Export Bar (Exact iOS Bottom Export Bar!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AuroraColors.Surface.copy(alpha = 0.96f))
                .navigationBarsPadding(),
        ) {
            AuroraHairlineDivider()
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isExporting) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(statusNotice ?: "Merender 1080p HD...", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        LinearProgressIndicator(
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                        )
                    }
                } else if (statusNotice != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = AuroraColors.Mint, modifier = Modifier.size(15.dp))
                        Text(statusNotice!!, color = AuroraColors.Mint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    }
                } else if (errorNotice != null) {
                    Text(errorNotice!!, color = AuroraColors.Rose, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Secondary Button: Simpan PNG 1080p
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .auroraTactileClickable(enabled = !isExporting) {
                                isExporting = true
                                errorNotice = null
                                statusNotice = "Merender Poster 3D HD 1080p..."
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
                                                watermarkBitmap = watermarkBitmap,
                                                cardIconBitmap = cardIconBitmap,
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
                                        statusNotice = "Poster 3D HD 1080p tersimpan di Galeri/Pictures/Aurora!"
                                    }.onFailure { err ->
                                        statusNotice = null
                                        errorNotice = "Gagal simpan PNG: ${err.message}"
                                    }
                                    isExporting = false
                                }
                            }
                            .clip(RoundedCornerShape(15.dp))
                            .background(AuroraColors.Elevated)
                            .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(15.dp))
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Simpan PNG 1080p", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    // Primary Solid White Button: Unduh Live Photo 3D / Unduh Video MP4
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .auroraTactileClickable(enabled = !isExporting) {
                                isExporting = true
                                errorNotice = null
                                val includeMusic = motionMode == MotionExportMode.VIDEO_MUSIC
                                statusNotice = if (includeMusic) "Merender Video 3D + Musik (MP4)..." else "Merender Live Photo 3D (MP4)..."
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
                                            includeMusic = includeMusic,
                                            ytClient = vm.ytClient,
                                        )
                                    }.onSuccess {
                                        statusNotice = "Live Photo 3D MP4 tersimpan di Galeri/Movies/Aurora!"
                                    }.onFailure { err ->
                                        statusNotice = null
                                        errorNotice = "Gagal ekspor: ${err.message}"
                                    }
                                    isExporting = false
                                }
                            }
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White)
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (motionMode == MotionExportMode.LIVE_PHOTO) Icons.Rounded.AutoAwesome else Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (motionMode == MotionExportMode.LIVE_PHOTO) "Unduh Live Photo" else "Unduh Video MP4",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = AuroraColors.TextSecondary, fontSize = 11.5.sp)
            Text(valueLabel, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
        AuroraSlider(value = value, valueRange = range, onValueChange = onChange, activeTrackColor = Color.White)
    }
}
