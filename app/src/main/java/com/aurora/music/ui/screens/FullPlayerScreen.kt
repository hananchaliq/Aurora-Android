package com.aurora.music.ui.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.GuitarChordService
import com.aurora.music.data.LrcParser
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.LyricLine
import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraPlayingBars
import com.aurora.music.ui.components.GuitarFretboardDiagram
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.TabularTextStyle
import com.aurora.music.ui.theme.auroraTactileClickable
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Exact 1:1 port of iOS `FullPlayerView.swift`:
 * - Living blurred full-bleed album cover backdrop
 * - 44dp frosted glass circles (chevron.down & ••• menu) + tappable Codec/Speed badge
 * - Fluid white-pill 3-mode switcher (`Cover | Lirik | Chord`)
 * - 3D swipe-to-skip hero cover + double-tap heart burst
 * - Interactive word-by-word synced karaoke lyrics with timing offset & auto-scroll
 * - Rest 5.5dp clean hairline scrubber -> expands to 10dp + 18dp white thumb + floating time bubble on drag
 * - Spotify 3-mode Smart Shuffle (mint halo + sparkles + dot) + 72dp white Play/Pause circle
 * - 6-icon Liquid Glass bottom utility capsule + Queue ModalBottomSheet
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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
    val view = LocalView.current
    var mode by remember { mutableIntStateOf(0) } // 0 = Cover, 1 = Lirik, 2 = Chord
    var showQueueSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var transpose by remember { mutableIntStateOf(0) }
    var capo by remember { mutableIntStateOf(0) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var showHeartBurst by remember { mutableStateOf(false) }

    val isLiked = state.likedTracks.any { it.id == track.id }
    val isOffline = state.offlineTracks.any { it.id == track.id }
    val isDownloading = state.downloadingIds.contains(track.id)
    val safeDur = state.durationSeconds.coerceAtLeast(1.0)
    val chordChart = remember(track, state.lyrics) { GuitarChordService.generateChordChart(track, state.lyrics) }
    val effectiveShift = transpose - capo
    val hasActiveFx = state.playbackRate != 1.0f ||
        state.eqPreset != AudioEQPreset.FLAT ||
        state.spatial8DEnabled ||
        state.reverbWet > 0.01f ||
        state.toneFilterMode != AudioToneFilterMode.OFF
    val rawAudioEnergy by vm.audioEnergy.collectAsState()
    val beatGlow by animateFloatAsState(
        targetValue = if (state.isPlaying) rawAudioEnergy.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        label = "playerBeatGlow",
    )

    // Breathing blurred album cover ambient backdrop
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
        targetValue = if (state.isPlaying) 1.0f else 0.89f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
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
        val hasHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (hasHardwareBlur) {
            AsyncImage(
                model = track.upgradedArtworkUrl(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = if (state.isPlaying) ambientScale + beatGlow * 0.032f else 1.18f
                        scaleX = s
                        scaleY = s
                        translationX = if (state.isPlaying) ambientDriftX else 0f
                        alpha = (0.70f + beatGlow * 0.14f).coerceAtMost(0.88f)
                    }
                    .blur(54.dp),
            )
        } else {
            // Multi-radial atmospheric mesh fallback for Android 8–11 (API < 31) where Modifier.blur is a no-op
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0x553A4422), Color(0x381E2434), Color(0xFF06070A)),
                            center = Offset(320f, 380f),
                            radius = 960f,
                        ),
                    ),
            )
        }
        // Subtle real beat-reactive ambient aura behind artwork (strictly 0% when paused!)
        if (state.isPlaying && beatGlow > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AuroraColors.Cyan.copy(alpha = (0.14f * beatGlow).coerceIn(0f, 0.16f)),
                                AuroraColors.Iris.copy(alpha = (0.08f * beatGlow).coerceIn(0f, 0.10f)),
                                Color.Transparent,
                            ),
                            radius = 920f,
                        ),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(if (hasHardwareBlur) 0x7605060B else 0x8805060B),
                            0.38f to Color(if (hasHardwareBlur) 0x48080A12 else 0x70080A12),
                            0.74f to Color(0xCC05060A),
                            1.0f to Color(0xF5040508),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // 1. Clean Top Bar (44dp glass circle ↓ | optional active-FX indicator | 44dp glass circle •••)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerGlassCircleButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup pemutar", tint = Color.White, modifier = Modifier.size(24.dp))
                }

                if (hasActiveFx) {
                    Row(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.94f, onClick = onOpenAudioFX)
                            .clip(CircleShape)
                            .background(Color(0x6612141B))
                            .border(0.75.dp, Color(0x22FFFFFF), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AuroraColors.Mint),
                        )
                        Text(
                            text = "Efek Aktif",
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Box {
                    PlayerGlassCircleButton(onClick = { showTopMenu = true }) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Opsi pemutar", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    DropdownMenu(
                        expanded = showTopMenu,
                        onDismissRequest = { showTopMenu = false },
                        modifier = Modifier
                            .background(AuroraColors.Elevated)
                            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp)),
                    ) {
                        DropdownMenuItem(
                            text = { Text("Efek Suara", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Equalizer, null, tint = AuroraColors.Cyan, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onOpenAudioFX()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Lirik", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Lyrics, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                mode = if (mode == 1) 0 else 1
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Poster 3D", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = AuroraColors.Cyan, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onOpenPoster(track)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Antrean", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                showQueueSheet = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Tambah ke Playlist...", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = AuroraColors.Iris, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                vm.openPlaylistPicker(track)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.listenRoom.isActive) "Dengar Bareng (${state.listenRoom.roomCode})" else "Dengar Bareng",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Groups, null, tint = AuroraColors.Mint, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                onOpenListenTogether()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Timer Tidur: 15 Menit", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                vm.setSleepTimer(15)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Timer Tidur: 30 Menit", color = Color.White, fontSize = 13.5.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showTopMenu = false
                                vm.setSleepTimer(30)
                            },
                        )
                        if (state.sleepTimerRemainingSeconds != null) {
                            DropdownMenuItem(
                                text = { Text("Matikan Timer Tidur", color = AuroraColors.Rose, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = AuroraColors.Rose, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showTopMenu = false
                                    vm.setSleepTimer(null)
                                },
                            )
                        }
                        if (isOffline) {
                            DropdownMenuItem(
                                text = { Text("Hapus Offline", color = AuroraColors.Rose, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = AuroraColors.Rose, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showTopMenu = false
                                    vm.removeOffline(track.id)
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Simpan Offline", color = Color.White, fontSize = 13.5.sp) },
                                leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null, tint = AuroraColors.Mint, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showTopMenu = false
                                    vm.downloadOffline(track)
                                },
                            )
                        }
                    }
                }
            }

            // 1b. Shuffle Toast & SponsorBlock Notice Pills (1:1 iOS `FullPlayerView.swift`)
            val activeToast = state.shuffleToastMessage
            val activeNotice = state.sponsorBlockNotice
            if (activeToast != null) {
                val isSmart = state.shuffleMode == ShuffleMode.SMART
                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isSmart) {
                                    Brush.horizontalGradient(listOf(AuroraColors.Mint, AuroraColors.Cyan))
                                } else {
                                    Brush.horizontalGradient(listOf(AuroraColors.Elevated, AuroraColors.Elevated))
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isSmart) Icons.Rounded.AutoAwesome else Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = if (isSmart) Color.Black else Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = activeToast,
                            color = if (isSmart) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            } else if (activeNotice != null) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AuroraColors.Mint)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.FastForward, null, tint = Color.Black, modifier = Modifier.size(13.dp))
                        Text(activeNotice, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            // 2. Exact iOS Centered Fluid Pill Switcher: Cover | Lirik | Chord
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x6612141B))
                        .border(0.85.dp, Color(0x28FFFFFF), CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(0 to "Cover", 1 to "Lirik", 2 to "Chord").forEach { (idx, label) ->
                        val selected = mode == idx
                        Box(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.93f) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    mode = idx
                                }
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // 3. Center Stage (Animated transitions matching iOS)
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220))) togetherWith
                        (fadeOut(tween(160)) + scaleOut(targetScale = 0.97f, animationSpec = tween(160)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                label = "playerCenterStage",
            ) { activeMode ->
                when (activeMode) {
                    0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val dragScale = 1.0f - (abs(animatedDragX) / 1400f).coerceAtMost(0.06f)
                        // Attach gesture pointerInput on an untransformed parent container so graphicsLayer translation/rotation never causes coordinate jitter
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .pointerInput(track.id) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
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
                                            if (dragOffsetX < -86f) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                vm.nextTrack()
                                            } else if (dragOffsetX > 86f) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                vm.previousTrack()
                                            }
                                            dragOffsetX = 0f
                                        },
                                        onDragCancel = { dragOffsetX = 0f },
                                    )
                                },
                        ) {
                            AsyncImage(
                                model = track.upgradedArtworkUrl(),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val s = coverPlayScale * dragScale
                                        scaleX = s
                                        scaleY = s
                                        translationX = animatedDragX * 0.65f
                                        rotationY = (animatedDragX / 16f).coerceIn(-16f, 16f)
                                        cameraDistance = 14f * density
                                    }
                                    .shadow(
                                        elevation = if (state.isPlaying) 28.dp else 14.dp,
                                        shape = RoundedCornerShape(24.dp),
                                        ambientColor = Color.Black,
                                        spotColor = Color.Black,
                                    )
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(0.85.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                            )
                        }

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

                    1 -> SyncedLyricsStage(
                        state = state,
                        track = track,
                        vm = vm,
                    )

                    else -> GuitarChordStage(
                        chordChart = chordChart,
                        transpose = transpose,
                        capo = capo,
                        effectiveShift = effectiveShift,
                        onTranspose = { transpose = it },
                        onCapo = { capo = it },
                        onSeekAndPlay = { vm.seekAndPlay(it) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 4. Bottom Controls Stack (Exact iOS `padding(.horizontal, 24)` + `spacing: 16`)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Track Title (Marquee) + Artist + 46dp Frosted Glass Circle Heart Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        AuroraSmoothMarqueeText(
                            text = track.title,
                            color = Color.White,
                            fontSizeSp = 22f,
                            fontWeight = FontWeight.Bold,
                        )
                        AuroraSmoothMarqueeText(
                            text = track.artist,
                            color = AuroraColors.TextSecondary,
                            fontSizeSp = 15.5f,
                            fontWeight = FontWeight.Medium,
                        )
                        state.playbackError?.let { err ->
                            Row(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clickable { vm.retryCurrentStream() },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, tint = AuroraColors.Rose, modifier = Modifier.size(13.dp))
                                Text("$err • Ketuk coba lagi", color = AuroraColors.Rose, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    PlayerGlassCircleButton(
                        size = 44.dp,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            vm.openPlaylistPicker(track)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = "Tambah ke Playlist",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    PlayerGlassCircleButton(
                        size = 46.dp,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            vm.toggleLike(track)
                        },
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Suka",
                            tint = if (isLiked) AuroraColors.Rose else Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Exact iOS Living Hairline-to-Expanded Glass Scrubber
                AuroraLivingScrubber(
                    currentSeconds = state.currentTimeSeconds,
                    durationSeconds = safeDur,
                    sleepTimerRemaining = state.sleepTimerRemainingSeconds,
                    onScrubStartOrMove = { vm.beginSeek(it) },
                    onScrubCommit = { vm.commitSeek(it) },
                    onScrubCancel = { vm.cancelSeek() },
                )

                // Exact iOS Primary Transport Controls (Shuffle w/ Smart Halo + Prev + 72dp White Circle + Next + Repeat)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Shuffle (3-mode: OFF, STANDARD, SMART w/ mint glow halo + sparkle + dot)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                vm.cycleShuffleMode()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.shuffleMode == ShuffleMode.SMART) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(AuroraColors.Mint.copy(alpha = 0.18f)),
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = when (state.shuffleMode) {
                                        ShuffleMode.SMART -> AuroraColors.Mint
                                        ShuffleMode.STANDARD -> AuroraColors.Cyan
                                        ShuffleMode.OFF -> AuroraColors.TextSecondary
                                    },
                                    modifier = Modifier.size(21.dp),
                                )
                                if (state.shuffleMode == ShuffleMode.SMART) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = AuroraColors.Mint,
                                        modifier = Modifier
                                            .size(11.dp)
                                            .align(Alignment.TopEnd)
                                            .offset(x = 5.dp, y = (-4).dp),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (state.shuffleMode) {
                                            ShuffleMode.SMART -> AuroraColors.Mint
                                            ShuffleMode.STANDARD -> AuroraColors.Cyan
                                            ShuffleMode.OFF -> Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }

                    // Previous (Exact iOS `backward.fill` double-triangle!)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                vm.previousTrack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "Sebelumnya", tint = Color.White, modifier = Modifier.size(34.dp))
                    }

                    // Center Hero: 72dp Solid Pure White Play/Pause Circle
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .auroraTactileClickable(pressedScale = 0.89f) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                vm.togglePlayPause()
                            }
                            .shadow(16.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isLoadingStream) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                                tint = Color.Black,
                                modifier = Modifier
                                    .size(34.dp)
                                    .offset(x = if (state.isPlaying) 0.dp else 2.dp),
                            )
                        }
                    }

                    // Next (Exact iOS `forward.fill` double-triangle!)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                vm.nextTrack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "Berikutnya", tint = Color.White, modifier = Modifier.size(34.dp))
                    }

                    // Repeat (with bottom indicator dot matching iOS!)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                vm.cycleRepeatMode()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Mode ulangi",
                                tint = if (state.repeatMode != RepeatMode.OFF) AuroraColors.Cyan else AuroraColors.TextSecondary,
                                modifier = Modifier.size(21.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (state.repeatMode != RepeatMode.OFF) AuroraColors.Cyan else Color.Transparent),
                            )
                        }
                    }
                }

                // Clean 5-Action Deduplicated Utility Capsule (Lirik lives in the top switcher -> crisp 11.5sp labels!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .clip(RoundedCornerShape(31.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x6E161820), Color(0x88101218)),
                            ),
                        )
                        .border(0.8.dp, Color(0x24FFFFFF), RoundedCornerShape(31.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UtilityBarIcon(
                        icon = Icons.Rounded.AutoAwesomeMotion,
                        label = "Poster",
                        tint = Color.White.copy(alpha = 0.88f),
                        onClick = { onOpenPoster(track) },
                        modifier = Modifier.weight(1f),
                    )
                    UtilityBarIcon(
                        icon = Icons.Rounded.Groups,
                        label = "Bareng",
                        tint = if (state.listenRoom.isActive) AuroraColors.Mint else Color.White.copy(alpha = 0.88f),
                        onClick = onOpenListenTogether,
                        modifier = Modifier.weight(1f),
                    )
                    UtilityBarIcon(
                        icon = Icons.Rounded.Tune,
                        label = "Efek",
                        tint = if (hasActiveFx) AuroraColors.Cyan else Color.White.copy(alpha = 0.88f),
                        onClick = onOpenAudioFX,
                        modifier = Modifier.weight(1f),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                if (isOffline) vm.removeOffline(track.id) else vm.downloadOffline(track)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = if (isOffline) Icons.Rounded.CheckCircle else Icons.Rounded.ArrowCircleDown,
                                contentDescription = "Offline",
                                tint = if (isOffline) AuroraColors.Mint else Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Offline",
                            color = if (isOffline) AuroraColors.Mint else Color.White.copy(alpha = 0.80f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    UtilityBarIcon(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        label = "Antrean",
                        tint = if (showQueueSheet) AuroraColors.Cyan else Color.White.copy(alpha = 0.88f),
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    // Queue Modal Sheet with remove & clear-up-next controls
    if (showQueueSheet) {
        val hasUpNext = state.currentIndex in 0 until (state.queue.size - 1)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
            containerColor = AuroraColors.Surface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                )
            },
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Antrean Putar", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${state.queue.size} lagu",
                            color = AuroraColors.TextSecondary,
                            fontSize = 13.sp,
                            style = TabularTextStyle,
                        )
                    }
                    if (hasUpNext) {
                        Box(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.93f) { vm.clearUpNext() }
                                .clip(CircleShape)
                                .background(AuroraColors.Elevated)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("Bersihkan", color = AuroraColors.Rose, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(380.dp),
                ) {
                    itemsIndexed(state.queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, qTrack ->
                        val isCur = idx == state.currentIndex
                        val isSmart = state.smartInjectedTrackIds.contains(qTrack.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCur) Color(0x22FFFFFF) else AuroraColors.Elevated.copy(alpha = 0.55f))
                                .clickable { vm.jumpToQueueIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.size(44.dp)) {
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        qTrack.title,
                                        color = if (isCur) AuroraColors.Cyan else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isSmart) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Rekomendasi pintar",
                                            tint = AuroraColors.Mint,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                                Text(qTrack.artist, color = AuroraColors.TextSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!isCur) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .auroraTactileClickable(pressedScale = 0.86f) { vm.removeFromQueueAt(idx) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Hapus dari antrean",
                                        tint = AuroraColors.TextTertiary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerGlassCircleButton(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .auroraTactileClickable(pressedScale = 0.90f, onClick = onClick)
            .clip(CircleShape)
            .background(Color(0x6612141B))
            .border(0.85.dp, Color(0x28FFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun UtilityBarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(54.dp)
            .auroraTactileClickable(pressedScale = 0.88f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = tint.copy(alpha = 0.88f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AuroraSmoothMarqueeText(
    text: String,
    color: Color,
    fontSizeSp: Float,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = color,
        fontSize = fontSizeSp.sp,
        fontWeight = fontWeight,
        maxLines = 1,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fadePx = 18.dp.toPx().coerceAtMost(size.width * 0.14f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - fadePx,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - fadePx, 0f),
                    size = Size(fadePx, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            .basicMarquee(
                iterations = Int.MAX_VALUE,
                repeatDelayMillis = 2200,
                initialDelayMillis = 1200,
                spacing = MarqueeSpacing(36.dp),
                velocity = 34.dp,
            ),
    )
}

@Composable
private fun AuroraLivingScrubber(
    currentSeconds: Double,
    durationSeconds: Double,
    sleepTimerRemaining: Int?,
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

    val displayRatio = if (isDragging) dragRatio.coerceIn(0f, 1f) else (currentSeconds / safeDur).toFloat().coerceIn(0f, 1f)
    val displayTime = displayRatio * safeDur

    // Exact iOS: rests at 5.5dp with no thumb dot, expands to 10dp + 18dp thumb on drag!
    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 5.5.dp,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "scrubberHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
        label = "thumbRadius",
    )
    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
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
            androidx.compose.animation.AnimatedVisibility(
                visible = isDragging,
                enter = fadeIn() + scaleIn(initialScale = 0.75f),
                exit = fadeOut() + scaleOut(targetScale = 0.75f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        val thumbX = (displayRatio * trackWidthPx).roundToInt()
                        val bubbleHalfPx = with(density) { 26.dp.roundToPx() }
                        IntOffset(
                            x = (thumbX - bubbleHalfPx).coerceIn(0, (trackWidthPx - bubbleHalfPx * 2).coerceAtLeast(0)),
                            y = with(density) { (-26).dp.roundToPx() },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xEB15161C))
                        .border(0.8.dp, Color(0x36FFFFFF), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = formatDuration(displayTime),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = TabularTextStyle,
                    )
                }
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
                val h = barHeight.toPx()
                val cy = size.height / 2f
                val corner = CornerRadius(h / 2f, h / 2f)
                val fillW = (size.width * displayRatio).coerceIn(h, size.width)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.20f),
                    topLeft = Offset(0f, cy - h / 2f),
                    size = Size(size.width, h),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(0f, cy - h / 2f),
                    size = Size(fillW, h),
                    cornerRadius = corner,
                )
                val tr = thumbRadius.toPx()
                if (tr > 0.5f) {
                    drawCircle(
                        color = Color.White,
                        radius = tr,
                        center = Offset(fillW.coerceIn(tr, size.width - tr), cy),
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatDuration(displayTime),
                color = if (isDragging) Color.White else AuroraColors.TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularTextStyle,
            )
            if (sleepTimerRemaining != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Bedtime, null, tint = AuroraColors.Cyan, modifier = Modifier.size(13.dp))
                    Text(
                        text = formatDuration(sleepTimerRemaining.toDouble()),
                        color = AuroraColors.Cyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularTextStyle,
                    )
                }
            }
            Text(
                text = "-${formatDuration((safeDur - displayTime).coerceAtLeast(0.0))}",
                color = AuroraColors.TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularTextStyle,
            )
        }
    }
}

@Composable
private fun SyncedLyricsStage(
    state: AuroraUiState,
    track: Track,
    vm: AuroraViewModel,
) {
    val lyricsObj = state.lyrics
    val lines = lyricsObj?.lines.orEmpty()
    val isSynced = lyricsObj?.isSynced == true
    val listState = rememberLazyListState()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var userPausedAutoScroll by remember(track.id) { mutableStateOf(false) }
    var manualScrollTick by remember(track.id) { mutableIntStateOf(0) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var hasInitialSnapped by remember(track.id, lines.size) { mutableStateOf(false) }
    var scrollRequestNonce by remember(track.id) { mutableIntStateOf(0) }
    var pendingTapScrollIndex by remember(track.id) { mutableIntStateOf(-1) }

    // Smooth 60fps interpolated playback clock — keyed ONLY on (isPlaying, isSynced, track.id) so it NEVER restarts 10x/sec!
    var interpolatedTimeSec by remember(track.id) { mutableFloatStateOf(state.currentTimeSeconds.toFloat()) }
    val latestCurrentTime by rememberUpdatedState(state.currentTimeSeconds)
    val latestPlaybackRate by rememberUpdatedState(state.playbackRate)
    val latestTimingOffset by rememberUpdatedState(state.lyricsTimingOffsetSeconds)

    LaunchedEffect(state.currentTimeSeconds, state.isPlaying, isSynced, track.id) {
        if (!state.isPlaying || !isSynced) {
            interpolatedTimeSec = state.currentTimeSeconds.toFloat()
        }
    }

    LaunchedEffect(state.isPlaying, isSynced, track.id) {
        interpolatedTimeSec = latestCurrentTime.toFloat()
        if (!state.isPlaying || !isSynced) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val target = latestCurrentTime
                if (lastFrameNanos != 0L) {
                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                    val drift = target - interpolatedTimeSec.toDouble()
                    interpolatedTimeSec = if (abs(drift) > 0.45) {
                        target.toFloat()
                    } else {
                        val gentlePull = (drift * 0.12).coerceIn(-0.04, 0.04)
                        (interpolatedTimeSec.toDouble() + dtSec * latestPlaybackRate + gentlePull)
                            .coerceIn((target - 0.18).coerceAtLeast(0.0), target + 0.22)
                            .toFloat()
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val adjustedTimeProvider: () -> Double = {
        (interpolatedTimeSec.toDouble() + latestTimingOffset.toDouble()).coerceAtLeast(0.0)
    }

    // derivedStateOf ensures SyncedLyricsStage & LazyColumn ONLY recompose on line changes (not 60-120x/sec)!
    val activeIdx by remember(lines, isSynced, state.lyricsTimingOffsetSeconds, state.playbackRate) {
        derivedStateOf {
            if (isSynced) LrcParser.findActiveIndex(lines, adjustedTimeProvider(), state.playbackRate) else -1
        }
    }

    // Reset manual-scroll auto-resume timer on EVERY scroll tick!
    LaunchedEffect(
        listState.isScrollInProgress,
        listState.firstVisibleItemIndex,
        listState.firstVisibleItemScrollOffset,
    ) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            userPausedAutoScroll = true
            manualScrollTick++
        }
    }
    LaunchedEffect(userPausedAutoScroll, manualScrollTick) {
        if (userPausedAutoScroll) {
            delay(3_500L)
            userPausedAutoScroll = false
        }
    }

    // Single programmatic scroll owner: upper-third centering (~35%), instant initial snap, zero competing animateScrollToItem calls!
    LaunchedEffect(activeIdx, viewportHeightPx, isSynced, track.id, lines.size, userPausedAutoScroll, scrollRequestNonce) {
        val targetIdx = if (pendingTapScrollIndex in lines.indices) {
            val chosen = pendingTapScrollIndex
            pendingTapScrollIndex = -1
            chosen
        } else {
            activeIdx
        }
        if (isSynced && !userPausedAutoScroll && viewportHeightPx > 0 && targetIdx in lines.indices) {
            val centerOffset = -(viewportHeightPx * 0.35f).roundToInt()
            isProgrammaticScroll = true
            try {
                if (!hasInitialSnapped) {
                    listState.scrollToItem(targetIdx, centerOffset)
                    hasInitialSnapped = true
                } else {
                    listState.animateScrollToItem(targetIdx, centerOffset)
                }
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean Lyrics Toolbar: Language Switcher (Asli | ID | EN) + Compact Timing Calibration (-0.2s | 0.0s | +0.2s)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    LyricsTranslateLang.OFF to "Asli",
                    LyricsTranslateLang.ID to "ID",
                    LyricsTranslateLang.EN to "EN",
                ).forEach { (lang, label) ->
                    val sel = state.translateLang == lang
                    Box(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.92f) { vm.setLyricsTranslation(lang) }
                            .clip(CircleShape)
                            .background(if (sel) Color.White else Color(0x22FFFFFF))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color.Black else Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (isSynced) {
                val offsetSec = state.lyricsTimingOffsetSeconds
                val offsetLabel = if (abs(offsetSec) < 0.05f) {
                    "0.0s"
                } else {
                    String.format(Locale.US, "%+.1fs", offsetSec)
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x22FFFFFF))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                vm.setLyricsTimingOffset(((offsetSec - 0.2f) * 10f).roundToInt() / 10f)
                            }
                            .clip(CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text("-0.2", color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, style = TabularTextStyle)
                    }
                    Box(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.90f) { vm.setLyricsTimingOffset(0f) }
                            .clip(CircleShape)
                            .background(if (abs(offsetSec) >= 0.05f) AuroraColors.Cyan.copy(alpha = 0.22f) else Color.Transparent)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = offsetLabel,
                            color = if (abs(offsetSec) >= 0.05f) AuroraColors.Cyan else Color.White.copy(alpha = 0.92f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularTextStyle,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.88f) {
                                vm.setLyricsTimingOffset(((offsetSec + 0.2f) * 10f).roundToInt() / 10f)
                            }
                            .clip(CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text("+0.2", color = Color.White.copy(alpha = 0.85f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, style = TabularTextStyle)
                    }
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
                    text = "Lirik tidak tersedia untuk lagu ini.",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 14.5.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { viewportHeightPx = it.height }
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val fadeH = 34.dp.toPx().coerceAtMost(size.height * 0.18f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = 0f,
                                endY = fadeH,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(size.width, fadeH),
                            blendMode = BlendMode.DstIn,
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startY = size.height - fadeH,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, size.height - fadeH),
                            size = Size(size.width, fadeH),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(top = 36.dp, bottom = 140.dp),
                ) {
                    itemsIndexed(lines, key = { idx, item -> "${track.id}_${item.id}_$idx" }) { idx, line ->
                        val isActive = isSynced && idx == activeIdx
                        val isPast = isSynced && activeIdx >= 0 && idx < activeIdx
                        val lineStart = line.timeSeconds ?: 0.0
                        val lineEnd = lines.getOrNull(idx + 1)?.timeSeconds ?: (lineStart + 4.2)

                        // Constant 22.sp Bold with GPU scaleX/scaleY from left-center pivot -> ZERO layout reflow jitter!
                        val lineScale by animateFloatAsState(
                            targetValue = when {
                                !isSynced -> 1.0f
                                isActive -> 1.05f
                                else -> 0.90f
                            },
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
                            label = "lyricScale",
                        )
                        val lineAlpha by animateFloatAsState(
                            targetValue = when {
                                !isSynced -> 0.92f
                                isActive -> 1.0f
                                isPast -> 0.30f
                                abs(idx - activeIdx) <= 1 -> 0.52f
                                else -> 0.34f
                            },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow),
                            label = "lyricAlpha",
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = lineScale
                                    scaleY = lineScale
                                    alpha = lineAlpha
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clickable(enabled = line.timeSeconds != null) {
                                    line.timeSeconds?.let { jumpTo ->
                                        userPausedAutoScroll = false
                                        val seekTarget = (jumpTo - state.lyricsTimingOffsetSeconds.toDouble()).coerceAtLeast(0.0)
                                        interpolatedTimeSec = seekTarget.toFloat()
                                        vm.seekAndPlay(seekTarget)
                                        pendingTapScrollIndex = idx
                                        scrollRequestNonce++
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            if (isSynced) {
                                KaraokeWordHighlightedText(
                                    line = line,
                                    isActive = isActive,
                                    isPast = isPast,
                                    adjustedTimeProvider = adjustedTimeProvider,
                                    lineStartSeconds = lineStart,
                                    lineEndSeconds = lineEnd,
                                    playbackRate = state.playbackRate,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 19.sp,
                                    lineHeight = 26.sp,
                                )
                            }
                            val tr = state.translatedLines?.getOrNull(idx)
                            if (state.translateLang != LyricsTranslateLang.OFF && !tr.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tr,
                                    color = if (isActive || !isSynced) AuroraColors.Cyan else AuroraColors.Cyan.copy(alpha = 0.55f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isSynced && userPausedAutoScroll && activeIdx in lines.indices,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .auroraTactileClickable(pressedScale = 0.93f) {
                                userPausedAutoScroll = false
                                pendingTapScrollIndex = activeIdx
                                scrollRequestNonce++
                            }
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("Ikuti lirik", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun KaraokeWordHighlightedText(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    adjustedTimeProvider: () -> Double,
    lineStartSeconds: Double,
    lineEndSeconds: Double,
    playbackRate: Float,
) {
    if (!isActive) {
        Text(
            text = line.text,
            color = if (isPast) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.90f),
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.3).sp,
        )
        return
    }

    // Read 60fps interpolated clock ONLY on the single active lyric line!
    val adjustedTimeSeconds = adjustedTimeProvider()

    // 1) Exact Enhanced LRC word/syllable timestamps (<mm:ss.xx>) preserving exact source spacing
    if (line.words.isNotEmpty()) {
        val lead = 0.15 * playbackRate.coerceIn(0.65f, 1.5f).toDouble()
        val now = adjustedTimeSeconds + lead
        val annotated = buildAnnotatedString {
            line.words.forEachIndexed { i, w ->
                val nextT = line.words.getOrNull(i + 1)?.timeSeconds ?: (w.timeSeconds + 0.45)
                val lit = ((now - w.timeSeconds) / (nextT - w.timeSeconds).coerceAtLeast(0.15)).toFloat().coerceIn(0f, 1f)
                val wordColor = when {
                    lit >= 0.65f -> Color.White
                    lit > 0.10f -> Color.White.copy(alpha = 0.82f)
                    else -> Color.White.copy(alpha = 0.36f)
                }
                withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.Bold)) {
                    append(w.text)
                }
            }
        }
        Text(text = annotated, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp)
        return
    }

    // 2) Char-weighted, CJK-safe vocal-paced smooth karaoke fill
    val progress = LrcParser.computeVocalKaraokeProgress(
        text = line.text,
        currentSeconds = adjustedTimeSeconds,
        lineStartSeconds = lineStartSeconds,
        lineEndSeconds = lineEndSeconds,
        playbackRate = playbackRate,
    )
    val words = remember(line.text) { line.text.split(" ") }
    val wordWeights = remember(words) {
        words.map { w -> LrcParser.computeVocalCharWeight(w) }
    }
    val totalWeight = remember(wordWeights) { wordWeights.sum().coerceAtLeast(1.0) }

    val annotated = buildAnnotatedString {
        var acc = 0.0
        words.forEachIndexed { i, word ->
            val w = wordWeights[i]
            val startFrac = (acc / totalWeight).toFloat()
            acc += w
            val endFrac = (acc / totalWeight).toFloat()
            val lit = ((progress - startFrac) / (endFrac - startFrac).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val wordColor = when {
                lit >= 0.68f -> Color.White
                lit > 0.12f -> Color.White.copy(alpha = 0.82f)
                else -> Color.White.copy(alpha = 0.36f)
            }
            withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.Bold)) {
                append(word)
            }
            if (i < words.lastIndex) append(" ")
        }
    }
    Text(text = annotated, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp)
}

@Composable
private fun GuitarChordStage(
    chordChart: com.aurora.music.data.SongChordChart,
    transpose: Int,
    capo: Int,
    effectiveShift: Int,
    onTranspose: (Int) -> Unit,
    onCapo: (Int) -> Unit,
    onSeekAndPlay: (Double) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Nada Dasar: ${GuitarChordService.transposeChord(chordChart.detectedKey, effectiveShift)}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable {
                        val easy = GuitarChordService.recommendedEasySetting(chordChart.detectedKey, chordChart.isMinorKey)
                        onTranspose(easy.transpose)
                        onCapo(easy.capo)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Kunci Mudah", color = Color.Black, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Transpose: $transpose", color = AuroraColors.TextSecondary, fontSize = 12.sp)
            ChordPillButton("-") { onTranspose((transpose - 1).coerceAtLeast(-6)) }
            ChordPillButton("+") { onTranspose((transpose + 1).coerceAtMost(6)) }
            Spacer(Modifier.width(4.dp))
            Text("Capo: $capo", color = AuroraColors.TextSecondary, fontSize = 12.sp)
            ChordPillButton("+Capo") { onCapo((capo + 1) % 8) }
        }
        GuitarFretboardDiagram(
            chordSymbol = GuitarChordService.transposeChord(chordChart.detectedKey, effectiveShift),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(
                chordChart.lines,
                key = { idx, line -> "${idx}_${line.timeSeconds ?: -1.0}_${line.segments.firstOrNull()?.words.orEmpty().hashCode()}" },
            ) { _, line ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x18FFFFFF))
                        .clickable { line.timeSeconds?.let(onSeekAndPlay) }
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
}

@Composable
private fun ChordPillButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0x28FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
