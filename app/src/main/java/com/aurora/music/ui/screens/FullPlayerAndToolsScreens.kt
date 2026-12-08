package com.aurora.music.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.aurora.music.data.GuitarChordService
import com.aurora.music.data.LrcParser
import com.aurora.music.media.PosterBitmapAndVideoExporter
import com.aurora.music.media.PosterRenderOptions
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterCardTheme
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraPlayingBars
import com.aurora.music.ui.components.GuitarFretboardDiagram
import com.aurora.music.ui.theme.AuroraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun AuroraLivingScrubber(
    currentSeconds: Double,
    durationSeconds: Double,
    isPlaying: Boolean,
    onScrubStartOrMove: (Double) -> Unit,
    onScrubCommit: (Double) -> Unit,
    onScrubCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDur = durationSeconds.coerceAtLeast(1.0)
    val latestDur by rememberUpdatedState(safeDur)
    val latestMove by rememberUpdatedState(onScrubStartOrMove)
    val latestCommit by rememberUpdatedState(onScrubCommit)
    val latestCancel by rememberUpdatedState(onScrubCancel)
    var isDragging by remember { mutableStateOf(false) }
    var dragRatio by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableIntStateOf(1) }

    val displayRatio = if (isDragging) {
        dragRatio.coerceIn(0f, 1f)
    } else {
        (currentSeconds / safeDur).toFloat().coerceIn(0f, 1f)
    }
    val displayTime = displayRatio * safeDur

    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "scrubberHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 7.5.dp else 4.5.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "thumbRadius",
    )

    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        latestCommit(ratio * latestDur)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val ratio = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            dragRatio = ratio
                            latestMove(ratio * latestDur)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            dragRatio = ratio
                            latestMove(ratio * latestDur)
                        },
                        onDragEnd = {
                            val target = dragRatio.coerceIn(0f, 1f) * latestDur
                            isDragging = false
                            latestCommit(target)
                        },
                        onDragCancel = {
                            isDragging = false
                            latestCancel()
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Crisp matte timestamp bubble while scrubbing
            androidx.compose.animation.AnimatedVisibility(
                visible = isDragging,
                enter = fadeIn() + scaleIn(initialScale = 0.88f),
                exit = fadeOut() + scaleOut(targetScale = 0.88f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        val thumbX = (displayRatio * trackWidthPx).roundToInt()
                        val bubbleHalfPx = with(density) { 26.dp.roundToPx() }
                        IntOffset(
                            x = (thumbX - bubbleHalfPx).coerceIn(0, (trackWidthPx - bubbleHalfPx * 2).coerceAtLeast(0)),
                            y = with(density) { (-22).dp.roundToPx() },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xF015161C))
                        .border(1.dp, Color(0x30FFFFFF), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = formatDuration(displayTime),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
                val h = barHeight.toPx()
                val cy = size.height / 2f
                val corner = CornerRadius(h / 2f, h / 2f)
                val fillW = (size.width * displayRatio).coerceIn(0f, size.width)

                // Matte unplayed track (Apple Music / Spotify style — zero neon glow)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.20f),
                    topLeft = Offset(0f, cy - h / 2f),
                    size = Size(size.width, h),
                    cornerRadius = corner,
                )

                // Clean matte pure-white progress fill
                if (fillW > 1f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, cy - h / 2f),
                        size = Size(fillW, h),
                        cornerRadius = corner,
                    )
                }

                // Crisp matte white thumb dot (zero halo)
                val tr = thumbRadius.toPx()
                drawCircle(
                    color = Color.White,
                    radius = tr,
                    center = Offset(fillW.coerceIn(tr, size.width - tr), cy),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                formatDuration(displayTime),
                color = if (isDragging) Color.White else AuroraColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "-${formatDuration((safeDur - displayTime).coerceAtLeast(0.0))}",
                color = AuroraColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun KaraokeWordHighlightedText(
    text: String,
    isActive: Boolean,
    isPast: Boolean,
    lineProgress: Float,
    fontSizeSp: Float,
) {
    if (!isActive) {
        Text(
            text = text,
            color = if (isPast) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.34f),
            fontWeight = FontWeight.Bold,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.32f).sp,
        )
        return
    }
    val words = remember(text) { text.split(" ") }
    val annotated = buildAnnotatedString {
        words.forEachIndexed { i, word ->
            val wordStart = i.toFloat() / words.size.coerceAtLeast(1)
            val wordEnd = (i + 1).toFloat() / words.size.coerceAtLeast(1)
            val lit = ((lineProgress - wordStart) / (wordEnd - wordStart).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val wordColor = when {
                lit >= 0.72f -> Color.White
                lit > 0.15f -> Color.White.copy(alpha = 0.86f)
                else -> Color.White.copy(alpha = 0.44f)
            }
            withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.ExtraBold)) {
                append(word)
            }
            if (i < words.lastIndex) append(" ")
        }
    }
    Text(
        text = annotated,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.32f).sp,
    )
}

@Composable
fun FullPlayerScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onDismiss: () -> Unit,
    onOpenAudioFX: () -> Unit,
    onOpenListenTogether: () -> Unit,
    onOpenPoster: (Track) -> Unit,
) {
    val track = state.currentTrack ?: return
    var mode by remember { mutableIntStateOf(0) } // 0 = Cover, 1 = Lirik, 2 = Chord, 3 = Antrean
    var transpose by remember { mutableIntStateOf(0) }
    var capo by remember { mutableIntStateOf(0) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var showHeartBurst by remember { mutableStateOf(false) }

    val isLiked = state.likedTracks.any { it.id == track.id }
    val isOffline = state.offlineTracks.any { it.id == track.id }
    val safeDur = state.durationSeconds.coerceAtLeast(1.0)
    val chordChart = remember(track, state.lyrics) { GuitarChordService.generateChordChart(track, state.lyrics) }
    val effectiveShift = transpose - capo

    // Living ambient background breathing animation when playing (matching Aurora iOS & Windows!)
    val infinite = rememberInfiniteTransition(label = "ambientBackdrop")
    val ambientScale by infinite.animateFloat(
        initialValue = 1.18f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(tween(9500, easing = FastOutSlowInEasing), AnimRepeatMode.Reverse),
        label = "ambientScale",
    )
    val ambientDriftX by infinite.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(tween(11500, easing = FastOutSlowInEasing), AnimRepeatMode.Reverse),
        label = "ambientDriftX",
    )
    val coverPlayScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "coverPlayScale",
    )
    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "coverDragX",
    )

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(760)
            showHeartBurst = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF050508))) {
        // 1) Vivid Living Blurred Album Cover Photo Backdrop (API 31+ GPU blur + smooth darkened fallback on API 26-30)
        val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        AsyncImage(
            model = track.upgradedArtworkUrl(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = if (state.isPlaying) ambientScale else 1.18f
                    scaleX = s
                    scaleY = s
                    translationX = if (state.isPlaying) ambientDriftX else 0f
                    alpha = if (hasHardwareBlur) 0.68f else 0.34f
                }
                .blur(46.dp),
        )
        // Secondary subtle ambient glow & balanced readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(if (hasHardwareBlur) 0x8805060B else 0xB805060B),
                            0.42f to Color(if (hasHardwareBlur) 0x52080A12 else 0xA8080A12),
                            0.78f to Color(0xC605060A),
                            1.0f to Color(0xEE040508),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Exact iOS Top Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .border(1.dp, Color(0x30FFFFFF), CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x26000000))
                        .border(1.dp, Color(0x2EFFFFFF), CircleShape)
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(AuroraColors.Cyan))
                    Text(
                        text = if (state.effectTemplate != AudioEffectTemplate.ORIGINAL) {
                            "${state.streamBadge.take(12)} • ${state.effectTemplate.label}"
                        } else {
                            state.streamBadge
                        },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0x28FFFFFF))
                        .border(1.dp, Color(0x30FFFFFF), CircleShape)
                        .clickable { onOpenPoster(track) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Poster", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            // Exact Aurora iOS Centered White-Pill Segmented Switcher (Cover | Lirik | Chord)
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x33000000))
                        .border(1.dp, Color(0x24FFFFFF), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf(0 to "Cover", 1 to "Lirik", 2 to "Chord").forEach { (idx, label) ->
                        val selected = mode == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable { mode = idx }
                                .padding(horizontal = 20.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Center Interactive Stage
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (mode) {
                    0 -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = track.upgradedArtworkUrl(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = coverPlayScale
                                    scaleY = coverPlayScale
                                    translationX = animatedDragX * 0.45f
                                    rotationY = (animatedDragX / 24f).coerceIn(-16f, 16f)
                                    cameraDistance = 14f * density
                                }
                                .clip(RoundedCornerShape(28.dp))
                                .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(28.dp))
                                .pointerInput(track.id) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (!isLiked) vm.toggleLike(track)
                                            showHeartBurst = true
                                        },
                                    )
                                }
                                .pointerInput(track.id) {
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { _, dragAmount ->
                                            dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-220f, 220f)
                                        },
                                        onDragEnd = {
                                            if (dragOffsetX < -95f) vm.nextTrack()
                                            else if (dragOffsetX > 95f) vm.previousTrack()
                                            dragOffsetX = 0f
                                        },
                                        onDragCancel = { dragOffsetX = 0f },
                                    )
                                },
                        )

                        // Double-tap pink heart burst overlay
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showHeartBurst,
                            enter = scaleIn(
                                initialScale = 0.35f,
                                animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
                            ) + fadeIn(),
                            exit = scaleOut(targetScale = 1.4f) + fadeOut(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = AuroraColors.Rose,
                                modifier = Modifier.size(92.dp),
                            )
                        }
                    }

                    1 -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    LyricsTranslateLang.OFF to "Asli",
                                    LyricsTranslateLang.ID to "Indonesia",
                                    LyricsTranslateLang.EN to "English",
                                ).forEach { (lang, label) ->
                                    val sel = state.translateLang == lang
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (sel) AuroraColors.Cyan else Color(0x24FFFFFF))
                                            .clickable { vm.setLyricsTranslation(lang) }
                                            .padding(horizontal = 12.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (sel) Color.Black else Color.White.copy(alpha = 0.85f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Ketuk lirik untuk lompat",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 10.5.sp,
                            )
                        }

                        val lines = state.lyrics?.lines.orEmpty()
                        val activeIdx = remember(lines, state.currentTimeSeconds) {
                            LrcParser.findActiveIndex(lines, state.currentTimeSeconds)
                        }
                        val listState = rememberLazyListState()
                        val lyricsScope = rememberCoroutineScope()
                        var viewportHeightPx by remember { mutableIntStateOf(0) }
                        var userPausedAutoScroll by remember(track.id) { mutableStateOf(false) }
                        var isProgrammaticScroll by remember { mutableStateOf(false) }

                        LaunchedEffect(listState.isScrollInProgress) {
                            if (listState.isScrollInProgress && !isProgrammaticScroll) {
                                userPausedAutoScroll = true
                            }
                        }

                        LaunchedEffect(userPausedAutoScroll) {
                            if (userPausedAutoScroll) {
                                delay(3_500L)
                                userPausedAutoScroll = false
                            }
                        }

                        LaunchedEffect(activeIdx, mode, track.id, lines.size, userPausedAutoScroll) {
                            if (mode == 1 && !userPausedAutoScroll && activeIdx in lines.indices) {
                                val centerOffset = -(viewportHeightPx * 0.34f).roundToInt()
                                isProgrammaticScroll = true
                                try {
                                    listState.animateScrollToItem(activeIdx, centerOffset)
                                } finally {
                                    isProgrammaticScroll = false
                                }
                            }
                        }

                        if (state.isLoadingLyrics) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                            }
                        } else if (lines.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Lirik tersinkronisasi tidak tersedia untuk lagu ini.",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .onSizeChanged { viewportHeightPx = it.height },
                            ) {
                                LazyColumn(
                                    state = listState,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(top = 24.dp, bottom = 120.dp),
                                ) {
                                    itemsIndexed(lines, key = { idx, item -> "${track.id}_${item.id}_$idx" }) { idx, line ->
                                        val isActive = idx == activeIdx
                                        val isPast = activeIdx >= 0 && idx < activeIdx
                                        val lineStart = line.timeSeconds ?: 0.0
                                        val lineEnd = lines.getOrNull(idx + 1)?.timeSeconds ?: (lineStart + 4.2)
                                        val lineSpan = (lineEnd - lineStart).coerceAtLeast(0.8)
                                        val lineProgress = ((state.currentTimeSeconds - lineStart) / lineSpan).toFloat().coerceIn(0f, 1f)

                                        val lineScale by animateFloatAsState(
                                            targetValue = if (isActive) 1.02f else 0.97f,
                                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                                            label = "lyricScale",
                                        )
                                        val lineAlpha by animateFloatAsState(
                                            targetValue = if (isActive) 1f else if (abs(idx - activeIdx) <= 1) 0.56f else 0.34f,
                                            animationSpec = tween(240),
                                            label = "lyricAlpha",
                                        )

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer {
                                                    scaleX = lineScale
                                                    scaleY = lineScale
                                                    alpha = lineAlpha
                                                }
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (isActive) Color(0x1CFFFFFF) else Color.Transparent)
                                                .clickable {
                                                    line.timeSeconds?.let { jumpTo ->
                                                        userPausedAutoScroll = false
                                                        vm.seekAndPlay(jumpTo)
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                        ) {
                                            KaraokeWordHighlightedText(
                                                text = line.text,
                                                isActive = isActive,
                                                isPast = isPast,
                                                lineProgress = lineProgress,
                                                fontSizeSp = if (isActive) 22f else 17f,
                                            )
                                            val tr = state.translatedLines?.getOrNull(idx)
                                            if (state.translateLang != LyricsTranslateLang.OFF && !tr.isNullOrBlank()) {
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = tr,
                                                    color = if (isActive) AuroraColors.Cyan else AuroraColors.Cyan.copy(alpha = 0.55f),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                    }
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = userPausedAutoScroll && activeIdx in lines.indices,
                                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xEE15161C))
                                            .border(1.dp, Color(0x33FFFFFF), CircleShape)
                                            .clickable {
                                                userPausedAutoScroll = false
                                                if (activeIdx in lines.indices) {
                                                    lyricsScope.launch {
                                                        val centerOffset = -(viewportHeightPx * 0.34f).roundToInt()
                                                        isProgrammaticScroll = true
                                                        try {
                                                            listState.animateScrollToItem(activeIdx, centerOffset)
                                                        } finally {
                                                            isProgrammaticScroll = false
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = "Ikuti lirik",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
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
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                        .background(Color(0x16FFFFFF))
                                        .clickable { line.timeSeconds?.let { vm.seekAndPlay(it) } }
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
                        itemsIndexed(state.queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, qTrack ->
                            val isCur = idx == state.currentIndex
                            val isSmart = state.smartInjectedTrackIds.contains(qTrack.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCur) Color(0x28FFFFFF) else Color(0x14000000))
                                    .clickable { vm.jumpToQueueIndex(idx) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(modifier = Modifier.size(42.dp)) {
                                    AsyncImage(
                                        model = qTrack.upgradedArtworkUrl(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                    )
                                    if (isCur) {
                                        Box(
                                            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            AuroraPlayingBars(isPlaying = state.isPlaying)
                                        }
                                    }
                                }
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

            // Track Info + Heart Button
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 21.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x1EFFFFFF))
                        .border(1.dp, Color(0x28FFFFFF), CircleShape)
                        .clickable { vm.toggleLike(track) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Suka",
                        tint = if (isLiked) AuroraColors.Rose else Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            // Living Interactive Shimmer Scrubber (Zero-Stutter Instant Seek)
            AuroraLivingScrubber(
                currentSeconds = state.currentTimeSeconds,
                durationSeconds = safeDur,
                isPlaying = state.isPlaying,
                onScrubStartOrMove = { vm.beginSeek(it) },
                onScrubCommit = { vm.commitSeek(it) },
                onScrubCancel = { vm.cancelSeek() },
            )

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
                            ShuffleMode.OFF -> Color.White.copy(alpha = 0.58f)
                        },
                    )
                }
                IconButton(onClick = { vm.previousTrack() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(36.dp))
                }
                val playBtnScale by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1.0f else 0.94f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "playScale",
                )
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .graphicsLayer {
                            scaleX = playBtnScale
                            scaleY = playBtnScale
                        }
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
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                IconButton(onClick = { vm.nextTrack() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { vm.cycleRepeatMode() }) {
                    Icon(
                        if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) AuroraColors.Cyan else Color.White.copy(alpha = 0.58f),
                    )
                }
            }

            // Exact Aurora iOS 6-Icon Bottom Glass Utility Capsule (Lirik | Poster | Bareng | Audio FX | Offline | Antrean)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0x24FFFFFF))
                    .border(1.dp, Color(0x2CFFFFFF), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { mode = if (mode == 1) 0 else 1 }) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = "Lirik",
                        tint = if (mode == 1) AuroraColors.Cyan else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }
                IconButton(onClick = { onOpenPoster(track) }) {
                    Icon(Icons.Rounded.Image, contentDescription = "Poster Studio", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = onOpenListenTogether) {
                    Icon(Icons.Rounded.Groups, contentDescription = "Dengar Bersama", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = onOpenAudioFX) {
                    Icon(
                        Icons.Rounded.Equalizer,
                        contentDescription = "Audio FX",
                        tint = if (state.effectTemplate != AudioEffectTemplate.ORIGINAL) AuroraColors.Mint else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }
                IconButton(onClick = { vm.downloadOffline(track) }) {
                    Icon(
                        if (isOffline) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = "Offline",
                        tint = if (isOffline) AuroraColors.Mint else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }
                IconButton(onClick = { mode = if (mode == 3) 0 else 3 }) {
                    Icon(
                        Icons.Rounded.QueueMusic,
                        contentDescription = "Antrean",
                        tint = if (mode == 3) AuroraColors.Cyan else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }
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
    var template by remember { mutableStateOf(PosterTemplate.DEPTH_COLLAGE) }

    if (template == PosterTemplate.DEPTH_COLLAGE) {
        DepthPosterStudioContent(
            initialTrack = track,
            vm = vm,
            selectedTemplate = template,
            onSelectTemplate = { template = it },
            onClose = onClose,
        )
        return
    }

    var aspect by remember { mutableStateOf(PosterAspect.STORY_9X16) }
    var cardTheme by remember { mutableStateOf(PosterCardTheme.AUTO) }
    var quote by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf(track.title) }
    var customArtist by remember { mutableStateOf(track.artist) }
    var bgBlur by remember { mutableFloatStateOf(0.55f) }
    var progressRatio by remember { mutableFloatStateOf(0.44f) }
    var showControls by remember { mutableStateOf(true) }
    var showHeart by remember { mutableStateOf(true) }
    var showWatermark by remember { mutableStateOf(true) }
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
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                withContext(Dispatchers.Main) { photoBitmap = bmp }
            }
        }
    }

    LaunchedEffect(track.id) {
        customTitle = track.title
        customArtist = track.artist
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                URL(track.upgradedArtworkUrl()).openStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        artBitmap = loaded
    }

    LaunchedEffect(
        track.id, template, aspect, cardTheme, quote, customTitle, customArtist,
        bgBlur, progressRatio, showControls, showHeart, showWatermark, artBitmap, photoBitmap,
    ) {
        delay(65)
        val opts = PosterRenderOptions(
            template = template,
            aspect = aspect,
            cardTheme = cardTheme,
            quote = quote,
            customTitle = customTitle,
            customArtist = customArtist,
            bgBlur = bgBlur,
            progressRatio = progressRatio,
            showControls = showControls,
            showHeart = showHeart,
            showWatermark = showWatermark,
        )
        val rendered = withContext(Dispatchers.Default) {
            PosterBitmapAndVideoExporter.renderPosterBitmap(
                track = track,
                artworkBitmap = artBitmap,
                customPhotoBitmap = photoBitmap,
                options = opts,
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
                Column {
                    Text("Auvalys & Aurora Poster Studio", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text("Depth 3D AI + 12 Template • Kustom Penuh • Watermark Transparan", color = AuroraColors.TextSecondary, fontSize = 11.5.sp)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                previewBitmap?.let { bmp ->
                    val aspectRatio = aspect.width.toFloat() / aspect.height.toFloat()
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Poster Preview",
                        modifier = Modifier
                            .fillMaxWidth(if (aspect == PosterAspect.STORY_9X16) 0.66f else 0.80f)
                            .aspectRatio(aspectRatio)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(22.dp)),
                    )
                }
            }
        }

        item {
            Text("Pilih Template (13 Gaya)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PosterTemplate.entries) { tpl ->
                    FilterChip(
                        selected = template == tpl,
                        onClick = { template = tpl },
                        label = { Text("${tpl.label} · ${tpl.badge}", fontSize = 12.sp) },
                    )
                }
            }
        }

        item {
            Text("Rasio & Warna Kartu", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PosterAspect.entries.forEach { asp ->
                    FilterChip(
                        selected = aspect == asp,
                        onClick = { aspect = asp },
                        label = { Text(asp.label, fontSize = 12.sp) },
                    )
                }
                Button(onClick = { photoPicker.launch("image/*") }, shape = CircleShape) {
                    Text("Foto Kustom", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PosterCardTheme.entries) { theme ->
                    FilterChip(
                        selected = cardTheme == theme,
                        onClick = { cardTheme = theme },
                        label = { Text(theme.label, fontSize = 11.5.sp) },
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x12FFFFFF))
                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Kustomisasi Teks & Visual", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Judul Lagu di Poster") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customArtist,
                    onValueChange = { customArtist = it },
                    label = { Text("Nama Artis di Poster") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = quote,
                    onValueChange = { quote = it },
                    label = { Text("Kutipan Lirik / Caption (Opsional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Blur Latar Belakang: ${(bgBlur * 100).roundToInt()}%", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                Slider(value = bgBlur, valueRange = 0f..1f, onValueChange = { bgBlur = it })
                Text("Posisi Progress Lagu: ${(progressRatio * 100).roundToInt()}%", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                Slider(value = progressRatio, valueRange = 0.08f..0.92f, onValueChange = { progressRatio = it })

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tombol Kontrol (⏮ ⏸ ⏭)", color = Color.White, fontSize = 13.sp)
                    Switch(checked = showControls, onCheckedChange = { showControls = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ikon Hati (Like)", color = Color.White, fontSize = 13.sp)
                    Switch(checked = showHeart, onCheckedChange = { showHeart = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Watermark Ikon Aurora (Transparan)", color = Color.White, fontSize = 13.sp)
                    Switch(checked = showWatermark, onCheckedChange = { showWatermark = it })
                }
            }
        }

        item {
            Text("Klip Musik MP4 • Mulai: ${formatDuration(clipStart.toDouble())} • Durasi: ${clipDur.toInt()} dtk", color = AuroraColors.Cyan, fontSize = 12.sp)
            Slider(value = clipStart, valueRange = 0f..track.durationSeconds.toFloat().coerceAtLeast(30f), onValueChange = { clipStart = it })
            Slider(value = clipDur, valueRange = 10f..15f, onValueChange = { clipDur = it })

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
                Column {
                    Text("Audio FX Studio & 8D DSP", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("12 Template Auralys • 8D Spatial • Hall Reverb • 5-Band EQ", color = AuroraColors.TextSecondary, fontSize = 11.5.sp)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White) }
            }
        }

        // 12 Auralys-Style Audio Effect Templates Grid (2 columns)
        item {
            Text("Template Efek Audio (1-Klik)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioEffectTemplate.entries.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { tpl ->
                            val selected = state.effectTemplate == tpl
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) Color(0x246BDCFF) else Color(0x12FFFFFF))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) AuroraColors.Cyan else Color(0x1FFFFFFF),
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .clickable { vm.applyEffectTemplate(tpl) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = if (selected) AuroraColors.Cyan else Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (selected) AuroraColors.Cyan else Color(0x1FFFFFFF))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = tpl.badge,
                                            color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Text(
                                    text = tpl.label,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tpl.subtitle,
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 2,
                                    lineHeight = 13.5.sp,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Real-Time Spatial 8D + Reverb + Tone Filter Engine Controls
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x12FFFFFF))
                    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Ruang 8D, Reverb & Filter Real-Time", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("8D Spatial Audio (Rotasi 360°)", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Efek suara berputar melingkar kiri–kanan (terbaik pakai earphone)", color = AuroraColors.TextSecondary, fontSize = 11.sp)
                    }
                    Switch(checked = state.spatial8DEnabled, onCheckedChange = { vm.setSpatial8D(it) })
                }
                Text("Kedalaman Hall Reverb: ${(state.reverbWet * 100).roundToInt()}%", color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Slider(value = state.reverbWet, valueRange = 0f..0.85f, onValueChange = { vm.setReverbWet(it) })
                Text("Tone Filter", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioToneFilterMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.toneFilterMode == mode,
                            onClick = { vm.setToneFilterMode(mode) },
                            label = { Text(mode.label, fontSize = 12.sp) },
                        )
                    }
                }
            }
        }

        item {
            Text("5-Band Equalizer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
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
