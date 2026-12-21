package com.aurora.music.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aurora.music.data.OfflineAndStatsStore
import com.aurora.music.model.CollectionKind
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.QueueSource
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SearchSource
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraCollectionCard
import com.aurora.music.ui.components.AuroraSquareTrackCard
import com.aurora.music.ui.components.AuroraTrackRow
import com.aurora.music.ui.components.AuroraUpdateBanner
import com.aurora.music.ui.components.LiquidLoupePhysics
import com.aurora.music.ui.components.PlaylistCollageArtwork
import com.aurora.music.ui.components.StreakBannerCard
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraHairlineDivider
import com.aurora.music.ui.theme.AuroraSwitch
import com.aurora.music.ui.theme.TabularTextStyle
import com.aurora.music.ui.theme.auroraTactileClickable
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class TimeGreetingPeriod(val label: String) {
    MORNING("Selamat Pagi"),
    NOON("Selamat Siang"),
    AFTERNOON("Selamat Sore"),
    NIGHT("Selamat Malam"),
}

internal fun currentGreetingPeriod(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): TimeGreetingPeriod {
    return when (hourOfDay) {
        in 4..10 -> TimeGreetingPeriod.MORNING
        in 11..14 -> TimeGreetingPeriod.NOON
        in 15..18 -> TimeGreetingPeriod.AFTERNOON
        else -> TimeGreetingPeriod.NIGHT
    }
}

internal fun extractGreetingFirstName(displayName: String?): String? {
    val raw = displayName?.trim()?.removePrefix("@").orEmpty()
    if (raw.isBlank()) return null
    if (raw.equals("YouTube Music", ignoreCase = true) ||
        raw.equals("Mode Tamu", ignoreCase = true) ||
        raw.equals("Google", ignoreCase = true)
    ) {
        return null
    }
    val token = raw.split(Regex("\\s+")).firstOrNull()?.trim(',', '.', '!', '?').orEmpty()
    return token.takeIf { it.isNotBlank() }?.take(16)
}

internal fun formatHomeGreetingHeadline(
    isSignedIn: Boolean,
    displayName: String?,
    period: TimeGreetingPeriod = currentGreetingPeriod(),
): String {
    if (!isSignedIn) return period.label
    val first = extractGreetingFirstName(displayName)
    return if (first != null) "${period.label}, $first" else period.label
}

@Composable
private fun AnimatedTelegramGreetingEmoji(
    period: TimeGreetingPeriod,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "telegramGreetingEmoji")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing), AnimRepeatMode.Restart),
        label = "sunSpin",
    )
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3_200, easing = LinearEasing), AnimRepeatMode.Restart),
        label = "emojiPhase",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1_800, easing = FastOutSlowInEasing), AnimRepeatMode.Reverse),
        label = "emojiPulse",
    )

    Canvas(modifier = modifier.size(34.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        when (period) {
            TimeGreetingPeriod.MORNING, TimeGreetingPeriod.NOON -> {
                val isNoon = period == TimeGreetingPeriod.NOON
                val coreR = w * (if (isNoon) 0.25f else 0.23f)
                // Soft warm radial sunlight aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(if (isNoon) 0x70FFE066 else 0x62FFB84D),
                            Color(0x00FFB84D),
                        ),
                        center = Offset(cx, cy),
                        radius = w * 0.52f * pulse,
                    ),
                    radius = w * 0.52f * pulse,
                    center = Offset(cx, cy),
                )
                // 8 Rotating Rounded Sun Rays
                rotate(degrees = spinDeg, pivot = Offset(cx, cy)) {
                    val rayCount = 8
                    val innerR = coreR + w * 0.08f
                    val outerR = coreR + w * (if (isNoon) 0.21f else 0.17f) * (0.94f + 0.06f * pulse)
                    for (i in 0 until rayCount) {
                        val ang = (i * 2.0 * PI / rayCount)
                        val cosA = cos(ang).toFloat()
                        val sinA = sin(ang).toFloat()
                        drawLine(
                            color = if (isNoon) Color(0xFFFFD84D) else Color(0xFFFFBA49),
                            start = Offset(cx + cosA * innerR, cy + sinA * innerR),
                            end = Offset(cx + cosA * outerR, cy + sinA * outerR),
                            strokeWidth = w * 0.075f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                // Glowing Sun Sphere + glossy top highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFF5B8), Color(0xFFFFC933), Color(0xFFFF8F1F)),
                        center = Offset(cx - coreR * 0.25f, cy - coreR * 0.28f),
                        radius = coreR * 1.45f,
                    ),
                    radius = coreR,
                    center = Offset(cx, cy),
                )
            }

            TimeGreetingPeriod.AFTERNOON -> {
                val driftX = sin(phase.toDouble()).toFloat() * w * 0.07f
                val bobY = cos(phase.toDouble()).toFloat() * h * 0.04f
                val sunCx = cx + w * 0.14f
                val sunCy = cy - h * 0.08f + bobY
                val sunR = w * 0.24f

                // Warm coral-gold sunset glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x66FF7B47), Color(0x00FF7B47)),
                        center = Offset(sunCx, sunCy),
                        radius = w * 0.48f * pulse,
                    ),
                    radius = w * 0.48f * pulse,
                    center = Offset(sunCx, sunCy),
                )
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFCA61), Color(0xFFFF6D3B)),
                        startY = sunCy - sunR,
                        endY = sunCy + sunR,
                    ),
                    radius = sunR,
                    center = Offset(sunCx, sunCy),
                )

                // Drifting Fluffy Warm-Tinted Cumulus Cloud in front of sunset
                val cloudCx = cx - w * 0.06f + driftX
                val cloudBaseY = cy + h * 0.22f
                val cloudColor = Color(0xFFF4ECFF)
                drawCircle(color = cloudColor, radius = w * 0.17f, center = Offset(cloudCx - w * 0.14f, cloudBaseY - h * 0.08f))
                drawCircle(color = Color(0xFFFFF8FF), radius = w * 0.21f, center = Offset(cloudCx + w * 0.02f, cloudBaseY - h * 0.14f))
                drawCircle(color = Color(0xFFEDE4FA), radius = w * 0.15f, center = Offset(cloudCx + w * 0.18f, cloudBaseY - h * 0.06f))
                drawLine(
                    color = cloudColor,
                    start = Offset(cloudCx - w * 0.18f, cloudBaseY - h * 0.01f),
                    end = Offset(cloudCx + w * 0.19f, cloudBaseY - h * 0.01f),
                    strokeWidth = h * 0.19f,
                    cap = StrokeCap.Round,
                )
            }

            TimeGreetingPeriod.NIGHT -> {
                val rockDeg = sin(phase.toDouble()).toFloat() * 7f
                // Soft lunar aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x45FFE58F), Color(0x00FFE58F)),
                        center = Offset(cx - w * 0.06f, cy + h * 0.02f),
                        radius = w * 0.46f * pulse,
                    ),
                    radius = w * 0.46f * pulse,
                    center = Offset(cx - w * 0.06f, cy + h * 0.02f),
                )

                // Rocking Golden Crescent Moon
                rotate(degrees = rockDeg, pivot = Offset(cx - w * 0.06f, cy + h * 0.04f)) {
                    val mx = cx - w * 0.06f
                    val my = cy + h * 0.04f
                    val r = w * 0.31f
                    val moonPath = Path().apply {
                        moveTo(mx + r * 0.15f, my - r * 0.96f)
                        cubicTo(mx - r * 0.85f, my - r * 0.80f, mx - r * 0.96f, my + r * 0.48f, mx - r * 0.12f, my + r * 0.92f)
                        cubicTo(mx + r * 0.42f, my + r * 1.06f, mx + r * 0.88f, my + r * 0.68f, mx + r * 0.92f, my + r * 0.30f)
                        cubicTo(mx + r * 0.30f, my + r * 0.56f, mx - r * 0.34f, my + r * 0.02f, mx - r * 0.14f, my - r * 0.54f)
                        cubicTo(mx - r * 0.06f, my - r * 0.74f, mx + r * 0.04f, my - r * 0.86f, mx + r * 0.15f, my - r * 0.96f)
                        close()
                    }
                    drawPath(
                        path = moonPath,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFF4B8), Color(0xFFFFCE45), Color(0xFFF5A623)),
                            start = Offset(mx - r, my - r),
                            end = Offset(mx + r, my + r),
                        ),
                    )
                    // Expressive subtle Telegram-style blinking sleepy eye on moon
                    val blinkCycle = sin((phase * 0.5f).toDouble()).toFloat()
                    val isBlinking = blinkCycle > 0.92f
                    val eyeX = mx - r * 0.34f
                    val eyeY = my + r * 0.12f
                    if (isBlinking) {
                        drawLine(
                            color = Color(0xFF4A3106),
                            start = Offset(eyeX - w * 0.04f, eyeY),
                            end = Offset(eyeX + w * 0.04f, eyeY),
                            strokeWidth = w * 0.036f,
                            cap = StrokeCap.Round,
                        )
                    } else {
                        drawCircle(color = Color(0xFF4A3106), radius = w * 0.036f, center = Offset(eyeX, eyeY))
                    }
                }

                // 3 Out-of-Phase Twinkling 4-Point Stars
                val stars = listOf(
                    Triple(cx + w * 0.26f, cy - h * 0.24f, 0.0f),
                    Triple(cx + w * 0.36f, cy + h * 0.02f, 2.1f),
                    Triple(cx + w * 0.04f, cy - h * 0.34f, 4.2f),
                )
                stars.forEachIndexed { idx, (sx, sy, offsetRad) ->
                    val tw = (0.35f + 0.65f * (0.5f + 0.5f * sin((phase * 2.0f + offsetRad).toDouble()).toFloat()))
                    val sr = w * (if (idx == 0) 0.105f else 0.075f) * tw
                    val starColor = if (idx == 1) Color(0xFF8BE9FD).copy(alpha = tw) else Color(0xFFFFF2B2).copy(alpha = tw)
                    val sp = Path().apply {
                        moveTo(sx, sy - sr)
                        quadraticTo(sx, sy, sx + sr, sy)
                        quadraticTo(sx, sy, sx, sy + sr)
                        quadraticTo(sx, sy, sx - sr, sy)
                        quadraticTo(sx, sy, sx, sy - sr)
                        close()
                    }
                    drawPath(path = sp, color = starColor)
                }
            }
        }
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

@Composable
private fun rememberDockBottomInset(hasMiniPlayer: Boolean): androidx.compose.ui.unit.Dp {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val margin = LiquidLoupePhysics.bottomMarginDp(navInset)
    val base = if (hasMiniPlayer) {
        margin + LiquidLoupePhysics.BAR_HEIGHT_DP + LiquidLoupePhysics.DOCK_GAP_DP + LiquidLoupePhysics.MINI_HEIGHT_DP + 20f
    } else {
        margin + LiquidLoupePhysics.BAR_HEIGHT_DP + 20f
    }
    return base.dp
}

// ============================================================================
// TAB 1 — BERANDA (1:1 Port of iOS `HomeView.swift`)
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
    onSearchMood: (String) -> Unit,
    onOpenStats: () -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = rememberDockBottomInset(state.currentTrack != null)

    state.selectedCollection?.let { detail ->
        CollectionDetailScreen(
            detail = detail,
            state = state,
            vm = vm,
            onBack = { vm.closeCollection() },
            onOpenPoster = onOpenPoster,
        )
        return
    }

    // 6 Speed Dial tracks (Recent -> Top Stats -> Live YT Music Home feed — exact iOS priority!)
    val speedDialTracks = remember(state.history, state.statsById, state.homeShelves) {
        val out = ArrayList<Track>(6)
        val seen = HashSet<String>()
        for (h in state.history) {
            if (seen.add(h.track.id)) out.add(h.track)
            if (out.size >= 6) break
        }
        if (out.size < 6) {
            for (stat in state.statsById.values.sortedByDescending { it.playCount }) {
                if (seen.add(stat.track.id)) out.add(stat.track)
                if (out.size >= 6) break
            }
        }
        if (out.size < 6) {
            for (shelf in state.homeShelves) {
                for (t in shelf.tracks) {
                    if (seen.add(t.id)) out.add(t)
                    if (out.size >= 6) break
                }
                if (out.size >= 6) break
            }
        }
        out
    }

    val continueTracks = remember(state.history, state.homeShelves) {
        if (state.history.isNotEmpty()) {
            state.history.map { it.track }.distinctBy { it.id }.take(10)
        } else {
            state.homeShelves.flatMap { it.tracks }.distinctBy { it.id }.take(10)
        }
    }

    val moodChips = remember {
        listOf("Santai", "Fokus", "Olahraga", "Perjalanan", "Pesta", "Galau", "Senja", "Akustik")
    }

    PullToRefreshBox(
        isRefreshing = state.isLoadingHome,
        onRefresh = { vm.refreshHomeAndAccount() },
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Clean Greeting Header (no redundant "Beranda" eyebrow — keeps animated greeting emoji + user name!)
            item {
                val period = remember { currentGreetingPeriod() }
                val headline = remember(state.session.isSignedIn, state.session.displayName, period) {
                    formatHomeGreetingHeadline(state.session.isSignedIn, state.session.displayName, period)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = headline,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.55).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    AnimatedTelegramGreetingEmoji(period = period)
                }
            }

            // Automatic In-App Update Banner (dismissible, once per session / 24h throttle)
            state.availableUpdate?.let { update ->
                item {
                    AuroraUpdateBanner(
                        update = update,
                        onDismiss = { vm.dismissAvailableUpdate() },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            // 2×3 Speed Dial Grid (clean tonal surface, cyan highlight border only on active playing track)
            if (speedDialTracks.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        speedDialTracks.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { track ->
                                    val isCurrent = state.currentTrack?.id == track.id
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .auroraTactileClickable(pressedScale = 0.955f) {
                                                vm.playTrack(track, speedDialTracks, QueueSource.HOME)
                                            }
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AuroraColors.Surface)
                                            .then(
                                                if (isCurrent) {
                                                    Modifier.border(0.85.dp, AuroraColors.Cyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AsyncImage(
                                            model = track.upgradedArtworkUrl(),
                                            contentDescription = track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AuroraColors.Elevated),
                                        )
                                        Text(
                                            text = track.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = 16.sp,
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

            // Listening Streak Banner Card
            item {
                StreakBannerCard(
                    streakDays = state.streakDays,
                    listenedToday = state.listenedToday,
                    onClick = onOpenStats,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // Indonesian Mood Chips Row (borderless clean tonal pills)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(moodChips) { mood ->
                        Box(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.93f) { onSearchMood(mood) }
                                .clip(CircleShape)
                                .background(AuroraColors.Surface)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = mood,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // "Lanjutkan" Horizontal Square Cards with Solid White Play Badge (154×154dp)
            if (continueTracks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Lanjutkan",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(continueTracks, key = { "cont_${it.id}" }) { track ->
                                AuroraSquareTrackCard(
                                    track = track,
                                    size = 154.dp,
                                    showPlayBadge = true,
                                    showDuration = true,
                                    onClick = { vm.playTrack(track, continueTracks, QueueSource.HOME) },
                                )
                            }
                        }
                    }
                }
            }

            // Loading state when shelves empty
            if (state.isLoadingHome && state.homeShelves.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        Text(
                            text = "Memuat rekomendasi YouTube Music...",
                            color = AuroraColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            // Dynamic YouTube Music Shelves (Exact iOS grouped quickPicks card & horizontal carousels)
            items(state.homeShelves, key = { it.id }) { shelf ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!shelf.subtitle.isNullOrBlank()) {
                            Text(
                                text = shelf.subtitle.uppercase(),
                                color = AuroraColors.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            )
                        }
                        Text(
                            text = shelf.title,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (shelf.isQuickPicks && shelf.tracks.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(AuroraColors.Surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            shelf.tracks.take(5).forEach { track ->
                                AuroraTrackRow(
                                    track = track,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isPlaying = state.isPlaying,
                                    isLiked = likedIds.contains(track.id),
                                    isOffline = offlineIds.contains(track.id),
                                    isDownloading = state.downloadingIds.contains(track.id),
                                    localPlaylists = state.localPlaylists,
                                    onPlay = { vm.playTrack(track, shelf.tracks, QueueSource.HOME) },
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
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(shelf.tracks, key = { "${shelf.id}_t_${it.id}" }) { track ->
                                AuroraSquareTrackCard(
                                    track = track,
                                    size = 150.dp,
                                    showPlayBadge = true,
                                    showDuration = false,
                                    onClick = { vm.playTrack(track, shelf.tracks, QueueSource.HOME) },
                                )
                            }
                            items(shelf.collections, key = { "${shelf.id}_c_${it.id}" }) { col ->
                                AuroraCollectionCard(
                                    item = col,
                                    width = 150.dp,
                                    onClick = { vm.openCollection(col) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// TAB 2 — CARI (1:1 Port of iOS `SearchView.swift`)
// ============================================================================

@Composable
fun SearchScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = rememberDockBottomInset(state.currentTrack != null)
    var scopeIdx by remember { mutableIntStateOf(0) } // 0 = YouTube, 1 = Perangkat

    state.selectedCollection?.let { detail ->
        CollectionDetailScreen(
            detail = detail,
            state = state,
            vm = vm,
            onBack = { vm.closeCollection() },
            onOpenPoster = onOpenPoster,
        )
        return
    }

    val localMatchingTracks = remember(state.searchQuery, state.offlineTracks, state.localPlaylists, state.history) {
        val q = state.searchQuery.trim().lowercase()
        val seen = HashSet<String>()
        val pool = ArrayList<Track>()
        state.offlineTracks.forEach { if (seen.add(it.track.id)) pool.add(it.track) }
        state.localPlaylists.forEach { pl -> pl.tracks.forEach { if (seen.add(it.id)) pool.add(it) } }
        state.history.forEach { if (seen.add(it.track.id)) pool.add(it.track) }
        if (q.isEmpty()) pool else pool.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }

    val recentTracks = remember(state.history) {
        state.history.map { it.track }.distinctBy { it.id }.take(10)
    }

    val topTracks = remember(state.statsById) {
        state.statsById.values.sortedByDescending { it.playCount }.take(10).map { it.track }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg)
            .statusBarsPadding(),
    ) {
        // Top Search Capsule + Segmented Toggle (Exact iOS Frame 00:11–00:13)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .border(0.8.dp, AuroraColors.HairlineBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = AuroraColors.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "Cari lagu, album, artis...",
                            color = AuroraColors.TextTertiary,
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = { vm.updateSearch(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Normal),
                        cursorBrush = SolidColor(AuroraColors.Cyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { vm.updateSearch(state.searchQuery) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Cancel,
                        contentDescription = "Hapus pencarian",
                        tint = AuroraColors.TextTertiary,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { vm.updateSearch("") },
                    )
                }
            }

            // Capsule Segmented Toggle: Online | Perangkat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Online", "Perangkat").forEachIndexed { idx, label ->
                    val selected = scopeIdx == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) AuroraColors.Elevated else Color.Transparent)
                            .clickable { scopeIdx = idx }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else AuroraColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Dual-Source Music Catalog Switcher Chips: Semua | YT Music | Spotify
            if (scopeIdx == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchSource.entries.forEach { src ->
                        val selected = state.searchSource == src
                        val isSpotify = src == SearchSource.SPOTIFY
                        Row(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.94f) {
                                    vm.updateSearch(state.searchQuery, state.searchFilter, src)
                                }
                                .clip(CircleShape)
                                .background(
                                    when {
                                        selected && isSpotify -> AuroraColors.SpotifyGreen
                                        selected -> Color.White
                                        else -> AuroraColors.Surface
                                    },
                                )
                                .border(
                                    width = 0.7.dp,
                                    color = if (selected) Color.Transparent else AuroraColors.HairlineBorder,
                                    shape = CircleShape,
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isSpotify) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) Color.Black else AuroraColors.SpotifyGreen),
                                )
                            }
                            Text(
                                text = src.label,
                                color = if (selected) Color.Black else Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Capsule Filter Pills (shown when Online + non-Spotify-only + non-empty query)
            if (scopeIdx == 0 && state.searchSource != SearchSource.SPOTIFY && state.searchQuery.isNotBlank()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SearchFilter.entries) { filter ->
                        val selected = state.searchFilter == filter
                        val label = when (filter) {
                            SearchFilter.SONGS -> "Lagu"
                            SearchFilter.PLAYLISTS -> "Playlist"
                            SearchFilter.ALBUMS -> "Album"
                            SearchFilter.ARTISTS -> "Artis"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White else AuroraColors.Surface)
                                .clickable { vm.updateSearch(state.searchQuery, filter) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // Main Scroll Results / Idle Discovery
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (scopeIdx == 1) {
                // Perangkat (Offline & Local)
                if (localMatchingTracks.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 36.dp, vertical = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Smartphone, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(36.dp))
                            Text("Belum ada lagu tersimpan di perangkat", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text("Unduh lagu favoritmu agar bisa dicari & diputar 100% offline.", color = AuroraColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    items(localMatchingTracks, key = { "dev_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            AuroraTrackRow(
                                track = track,
                                isCurrent = state.currentTrack?.id == track.id,
                                isPlaying = state.isPlaying,
                                isLiked = likedIds.contains(track.id),
                                isOffline = offlineIds.contains(track.id),
                                isDownloading = state.downloadingIds.contains(track.id),
                                localPlaylists = state.localPlaylists,
                                onPlay = { vm.playTrack(track, localMatchingTracks, QueueSource.LIBRARY) },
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
            } else if (state.searchQuery.isBlank()) {
                // IDLE DISCOVERY: "Terakhir diputar" + "Paling sering diputar" + "Pencarian terakhir"
                if (recentTracks.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Terakhir diputar",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(recentTracks, key = { "rec_${it.id}" }) { track ->
                                    AuroraSquareTrackCard(
                                        track = track,
                                        size = 132.dp,
                                        showPlayBadge = false,
                                        showDuration = false,
                                        onClick = { vm.playTrack(track, recentTracks, QueueSource.HOME) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (topTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "Paling sering diputar",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    itemsIndexed(topTracks, key = { _, t -> "top_${t.id}" }) { idx, track ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            AuroraTrackRow(
                                track = track,
                                indexNumber = idx + 1,
                                isCurrent = state.currentTrack?.id == track.id,
                                isPlaying = state.isPlaying,
                                isLiked = likedIds.contains(track.id),
                                isOffline = offlineIds.contains(track.id),
                                isDownloading = state.downloadingIds.contains(track.id),
                                localPlaylists = state.localPlaylists,
                                onPlay = { vm.playTrack(track, topTracks, QueueSource.HOME) },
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
                } else if (state.recentSearches.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Pencarian terakhir", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Hapus",
                                    color = AuroraColors.Cyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { vm.clearRecentSearches() },
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AuroraColors.Surface)
                                    .border(0.65.dp, AuroraColors.HairlineBorder, RoundedCornerShape(16.dp)),
                            ) {
                                state.recentSearches.forEachIndexed { idx, term ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { vm.updateSearch(term) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(Icons.Rounded.History, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                                        Text(term, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        Icon(Icons.Rounded.NorthWest, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(15.dp))
                                    }
                                    if (idx < state.recentSearches.lastIndex) {
                                        AuroraHairlineDivider(startIndent = 44.dp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 36.dp, vertical = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            WaveformSearchIcon(tint = AuroraColors.TextTertiary, modifier = Modifier.size(44.dp))
                            Text(
                                text = when (state.searchSource) {
                                    SearchSource.SPOTIFY -> "Cari Katalog Spotify"
                                    SearchSource.YOUTUBE -> "Cari di YouTube Music"
                                    SearchSource.ALL -> "Cari di YT Music & Spotify"
                                },
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Temukan jutaan lagu dari katalog YT Music & Spotify — ketuk 1x langsung putar bebas iklan.",
                                color = AuroraColors.TextSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else if (state.isSearching) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AuroraColors.Cyan, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                }
            } else if (state.searchResults.tracks.isEmpty() && state.searchResults.collections.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(34.dp))
                        Text("Tidak ada hasil untuk \"${state.searchQuery}\"", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                if (state.searchResults.tracks.isNotEmpty()) {
                    items(state.searchResults.tracks, key = { "sr_${it.id}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            AuroraTrackRow(
                                track = track,
                                isCurrent = state.currentTrack?.id == track.id,
                                isPlaying = state.isPlaying,
                                isLiked = likedIds.contains(track.id),
                                isOffline = offlineIds.contains(track.id),
                                isDownloading = state.downloadingIds.contains(track.id),
                                localPlaylists = state.localPlaylists,
                                onPlay = { vm.playTrack(track, listOf(track), QueueSource.SEARCH) },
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

                if (state.searchResults.collections.isNotEmpty()) {
                    items(state.searchResults.collections, key = { "sc_${it.id}" }) { col ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .auroraTactileClickable(pressedScale = 0.975f) { vm.openCollection(col) }
                                .clip(RoundedCornerShape(14.dp))
                                .background(AuroraColors.Surface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = col.thumbnailURL,
                                contentDescription = col.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(if (col.kind == CollectionKind.ARTIST) CircleShape else RoundedCornerShape(10.dp))
                                    .background(AuroraColors.Elevated),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(col.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(col.subtitle, color = AuroraColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// TAB 3 — PUSTAKA (Aurora v1.6.0 Flagship Unified Library — 1:1 with iOS v1.6.0)
// ============================================================================

private enum class LibrarySortOrder(val label: String) {
    RECENT("Terbaru"),
    ALPHA("A–Z"),
    COUNT("Jumlah Lagu"),
}

private data class LibraryArtistBucket(
    val name: String,
    val tracks: List<Track>,
    val totalPlays: Int,
    val artworkUrl: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenPoster: (Track) -> Unit,
    onOpenSpotifyImporter: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val likedIds = remember(state.likedTracks) { state.likedTracks.map { it.id }.toSet() }
    val offlineIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toSet() }
    val bottomInset = rememberDockBottomInset(state.currentTrack != null)

    state.selectedCollection?.let { detail ->
        CollectionDetailScreen(
            detail = detail,
            state = state,
            vm = vm,
            onBack = { vm.closeCollection() },
            onOpenPoster = onOpenPoster,
        )
        return
    }

    state.selectedLocalPlaylist?.let { localPl ->
        LocalPlaylistDetailScreen(
            playlist = localPl,
            state = state,
            vm = vm,
            onBack = { vm.closeLocalPlaylist() },
            onOpenPoster = onOpenPoster,
        )
        return
    }

    val segments = remember { listOf("Semua", "Playlist", "Lagu", "Album", "Artis", "Diunduh") }
    var selectedSegment by remember { mutableIntStateOf(0) } // Default "Semua" (unified flagship view!)
    var isGridView by remember { mutableStateOf(true) }
    var sortOrder by remember { mutableStateOf(LibrarySortOrder.RECENT) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var libraryQuery by remember { mutableStateOf("") }
    var showCreatePlaylistSheet by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val q = libraryQuery.trim().lowercase(Locale.ROOT)
    val remoteCountRegex = remember { Regex("(\\d+)\\s*(?:lagu|track|song|item)", RegexOption.IGNORE_CASE) }
    fun parseSubtitleTrackCount(subtitle: String): Int {
        return remoteCountRegex.find(subtitle)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    val recentUnique = remember(state.history) {
        state.history.map { it.track }.distinctBy { it.id }
    }
    val allTimeTopTracks = remember(state.statsById, recentUnique) {
        val ranked = state.statsById.values.sortedByDescending { it.playCount }.map { it.track }
        if (ranked.isNotEmpty()) ranked else recentUnique
    }

    // Real time-windowed Smart Collections based strictly on real play timestamps!
    val weeklyTracks = remember(state.history, state.statsById) {
        OfflineAndStatsStore.buildTimeWindowTopTracks(state.history, state.statsById, windowDays = 7, limit = 20)
    }
    val monthlyTracks = remember(state.history, state.statsById) {
        OfflineAndStatsStore.buildTimeWindowTopTracks(state.history, state.statsById, windowDays = 30, limit = 30)
    }
    val smartWeekly = remember(weeklyTracks) {
        LocalPlaylist(id = "smart_weekly", title = "Terpopuler Minggu Ini", tracks = weeklyTracks)
    }
    val smartMonthly = remember(monthlyTracks) {
        LocalPlaylist(id = "smart_monthly", title = "Terpopuler Bulan Ini", tracks = monthlyTracks)
    }

    val totalOfflineBytes = remember(state.offlineTracks) { state.offlineTracks.sumOf { it.fileSizeBytes } }
    val totalStorage = remember(totalOfflineBytes) { formatStorageSize(totalOfflineBytes) }

    val sortedLocalPlaylists = remember(state.localPlaylists, state.pinnedPlaylistIds, sortOrder, q) {
        val filtered = if (q.isEmpty()) state.localPlaylists else state.localPlaylists.filter { pl ->
            pl.title.lowercase(Locale.ROOT).contains(q) || pl.tracks.any {
                it.title.lowercase(Locale.ROOT).contains(q) || it.artist.lowercase(Locale.ROOT).contains(q)
            }
        }
        val comparator = when (sortOrder) {
            LibrarySortOrder.RECENT -> compareByDescending<LocalPlaylist> { state.pinnedPlaylistIds.contains(it.id) }
                .thenByDescending { it.updatedAt }
            LibrarySortOrder.ALPHA -> compareByDescending<LocalPlaylist> { state.pinnedPlaylistIds.contains(it.id) }
                .thenBy { it.title.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> compareByDescending<LocalPlaylist> { state.pinnedPlaylistIds.contains(it.id) }
                .thenByDescending { it.tracks.size }
        }
        filtered.sortedWith(comparator)
    }

    val visibleSmartPlaylists = remember(smartWeekly, smartMonthly, q) {
        listOf(smartWeekly, smartMonthly).filter { pl ->
            pl.tracks.isNotEmpty() && (q.isEmpty() || pl.title.lowercase(Locale.ROOT).contains(q))
        }
    }

    val sortedRemotePlaylists = remember(state.ytPlaylists, sortOrder, q) {
        val filtered = state.ytPlaylists.filter { it.kind != CollectionKind.ALBUM }.filter { col ->
            q.isEmpty() || col.title.lowercase(Locale.ROOT).contains(q) || col.subtitle.lowercase(Locale.ROOT).contains(q)
        }
        when (sortOrder) {
            LibrarySortOrder.ALPHA -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> filtered.sortedByDescending { parseSubtitleTrackCount(it.subtitle) }
            LibrarySortOrder.RECENT -> filtered
        }
    }

    val filteredLikedTracks = remember(state.likedTracks, sortOrder, q) {
        val filtered = if (q.isEmpty()) state.likedTracks else state.likedTracks.filter {
            it.title.lowercase(Locale.ROOT).contains(q) || it.artist.lowercase(Locale.ROOT).contains(q)
        }
        when (sortOrder) {
            LibrarySortOrder.ALPHA -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> filtered.sortedByDescending { state.statsById[it.id]?.playCount ?: 0 }
            LibrarySortOrder.RECENT -> filtered
        }
    }

    // Real saved albums from YouTube Music `FEmusic_liked_albums` (fallback to YT library / home albums)
    val filteredAlbums = remember(state.ytAlbums, state.ytPlaylists, state.homeShelves, sortOrder, q) {
        val primary = when {
            state.ytAlbums.isNotEmpty() -> state.ytAlbums
            state.ytPlaylists.any { it.kind == CollectionKind.ALBUM } -> state.ytPlaylists.filter { it.kind == CollectionKind.ALBUM }
            else -> state.homeShelves.flatMap { it.collections }.filter { it.kind == CollectionKind.ALBUM }.distinctBy { it.id }
        }
        val filtered = if (q.isEmpty()) primary else primary.filter {
            it.title.lowercase(Locale.ROOT).contains(q) || it.subtitle.lowercase(Locale.ROOT).contains(q)
        }
        when (sortOrder) {
            LibrarySortOrder.ALPHA -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> filtered.sortedByDescending { parseSubtitleTrackCount(it.subtitle) }
            LibrarySortOrder.RECENT -> filtered
        }
    }

    val filteredArtists = remember(state.statsById, state.likedTracks, recentUnique, sortOrder, q) {
        val allPool = (state.statsById.values.map { it.track } + state.likedTracks + recentUnique).distinctBy { it.id }
        val grouped = allPool
            .filter { it.artist.isNotBlank() && !it.artist.equals("YouTube Music", ignoreCase = true) }
            .groupBy { it.artist.trim().lowercase(Locale.ROOT) }
            .map { (_, artistTracks) ->
                val displayName = artistTracks.first().artist.trim()
                val plays = artistTracks.sumOf { state.statsById[it.id]?.playCount ?: 1 }
                LibraryArtistBucket(
                    name = displayName,
                    tracks = artistTracks,
                    totalPlays = plays,
                    artworkUrl = artistTracks.firstOrNull()?.upgradedArtworkUrl(),
                )
            }
            .filter { q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) }
        when (sortOrder) {
            LibrarySortOrder.ALPHA -> grouped.sortedBy { it.name.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> grouped.sortedByDescending { it.tracks.size }
            LibrarySortOrder.RECENT -> grouped.sortedByDescending { it.totalPlays }
        }
    }

    val filteredOffline = remember(state.offlineTracks, sortOrder, q) {
        val filtered = if (q.isEmpty()) state.offlineTracks else state.offlineTracks.filter {
            it.track.title.lowercase(Locale.ROOT).contains(q) || it.track.artist.lowercase(Locale.ROOT).contains(q)
        }
        when (sortOrder) {
            LibrarySortOrder.ALPHA -> filtered.sortedBy { it.track.title.lowercase(Locale.ROOT) }
            LibrarySortOrder.COUNT -> filtered.sortedByDescending { it.fileSizeBytes }
            LibrarySortOrder.RECENT -> filtered.sortedByDescending { it.downloadedAt }
        }
    }

    val segmentCountLabel = when (selectedSegment) {
        0 -> "${sortedLocalPlaylists.size + visibleSmartPlaylists.size + sortedRemotePlaylists.size + filteredAlbums.size} koleksi"
        1 -> "${sortedLocalPlaylists.size + visibleSmartPlaylists.size + sortedRemotePlaylists.size} playlist"
        2 -> "${filteredLikedTracks.size} lagu"
        3 -> "${filteredAlbums.size} album"
        4 -> "${filteredArtists.size} artis"
        else -> "${filteredOffline.size} lagu"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Clean Header + Inline Library Search + 6 Underline Segments
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Pustaka",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.55).sp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .auroraTactileClickable(pressedScale = 0.94f, onClick = onOpenSpotifyImporter)
                                    .clip(CircleShape)
                                    .background(AuroraColors.Surface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(16.dp))
                                Text("Impor", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(
                                modifier = Modifier
                                    .auroraTactileClickable(pressedScale = 0.94f) {
                                        newPlaylistName = ""
                                        showCreatePlaylistSheet = true
                                    }
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Text("Buat", color = Color.Black, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Inline Library Search / Filter Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(CircleShape)
                            .background(AuroraColors.Surface)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AuroraColors.TextSecondary, modifier = Modifier.size(18.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (libraryQuery.isEmpty()) {
                                Text("Cari di pustaka...", color = AuroraColors.TextTertiary, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = libraryQuery,
                                onValueChange = { libraryQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(AuroraColors.Cyan),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (libraryQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = "Hapus filter",
                                tint = AuroraColors.TextTertiary,
                                modifier = Modifier.size(18.dp).clickable { libraryQuery = "" },
                            )
                        }
                    }

                    // 6 Horizontal Underline Tabs: Semua | Playlist | Lagu | Album | Artis | Diunduh
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        itemsIndexed(segments) { idx, title ->
                            val isSelected = selectedSegment == idx
                            Column(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .clickable { selectedSegment = idx },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = title,
                                    color = if (isSelected) Color.White else AuroraColors.TextSecondary,
                                    fontSize = 14.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color.Transparent),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Working Sort Menu + Accurate Per-Segment Count + Grid/List Toggle
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .auroraTactileClickable(pressedScale = 0.94f) { sortMenuExpanded = true }
                                .clip(CircleShape)
                                .background(AuroraColors.Surface)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = sortOrder.label,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            modifier = Modifier.background(AuroraColors.Elevated),
                        ) {
                            LibrarySortOrder.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = opt.label,
                                            color = if (sortOrder == opt) AuroraColors.Cyan else Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (sortOrder == opt) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    onClick = {
                                        sortOrder = opt
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Text(
                        text = segmentCountLabel,
                        color = AuroraColors.TextSecondary,
                        fontSize = 12.5.sp,
                        style = TabularTextStyle,
                    )

                    if (selectedSegment == 0 || selectedSegment == 1 || selectedSegment == 3) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .auroraTactileClickable(pressedScale = 0.90f) { isGridView = !isGridView },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.List,
                                contentDescription = "Ubah tampilan grid atau daftar",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }

            // 3. Segment Body
            when (selectedSegment) {
                0 -> {
                    // SEMUA — True Unified Flagship View!
                    if (q.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    LibraryQuickAccessCard(
                                        icon = Icons.Rounded.Favorite,
                                        iconTint = AuroraColors.Rose,
                                        title = "Lagu Disukai",
                                        subtitle = "${state.likedTracks.size} lagu",
                                        onClick = { selectedSegment = 2 },
                                        modifier = Modifier.weight(1f),
                                    )
                                    LibraryQuickAccessCard(
                                        icon = Icons.Rounded.BarChart,
                                        iconTint = AuroraColors.Cyan,
                                        title = "Sering Diputar",
                                        subtitle = "${allTimeTopTracks.size} lagu",
                                        onClick = {
                                            vm.openLocalPlaylist(
                                                LocalPlaylist("smart_top", "Sering Diputar", allTimeTopTracks.take(30)),
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    LibraryQuickAccessCard(
                                        icon = Icons.Rounded.History,
                                        iconTint = AuroraColors.Iris,
                                        title = "Baru Diputar",
                                        subtitle = "${recentUnique.size} lagu",
                                        onClick = {
                                            vm.openLocalPlaylist(
                                                LocalPlaylist("smart_recent", "Baru Diputar", recentUnique.take(40)),
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    LibraryQuickAccessCard(
                                        icon = Icons.Rounded.DownloadForOffline,
                                        iconTint = AuroraColors.Mint,
                                        title = "Koleksi Offline",
                                        subtitle = "${state.offlineTracks.size} • $totalStorage",
                                        onClick = { selectedSegment = 5 },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // Pinned + Local + Smart + YouTube Playlists
                    val combinedLocal = sortedLocalPlaylists + visibleSmartPlaylists
                    if (combinedLocal.isNotEmpty() || sortedRemotePlaylists.isNotEmpty()) {
                        item {
                            Text(
                                text = "Playlist",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        if (isGridView) {
                            item {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    combinedLocal.chunked(2).forEach { pair ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            pair.forEach { pl ->
                                                val isCustom = state.localPlaylists.any { it.id == pl.id }
                                                SmartPlaylistGridCard(
                                                    playlist = pl,
                                                    isPinned = state.pinnedPlaylistIds.contains(pl.id),
                                                    onTogglePin = if (isCustom) {
                                                        { vm.togglePinPlaylist(pl.id) }
                                                    } else {
                                                        null
                                                    },
                                                    onClick = { vm.openLocalPlaylist(pl) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                    sortedRemotePlaylists.chunked(2).forEach { pair ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            pair.forEach { col ->
                                                AuroraCollectionCard(
                                                    item = col,
                                                    width = null,
                                                    onClick = { vm.openCollection(col) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        } else {
                            items(combinedLocal, key = { "all_lpl_${it.id}" }) { pl ->
                                val isCustom = state.localPlaylists.any { it.id == pl.id }
                                LibraryPlaylistListRow(
                                    playlist = pl,
                                    isPinned = state.pinnedPlaylistIds.contains(pl.id),
                                    onTogglePin = if (isCustom) {
                                        { vm.togglePinPlaylist(pl.id) }
                                    } else {
                                        null
                                    },
                                    onClick = { vm.openLocalPlaylist(pl) },
                                )
                            }
                            items(sortedRemotePlaylists, key = { "all_rpl_${it.id}" }) { col ->
                                LibraryRemoteCollectionRow(col = col, onClick = { vm.openCollection(col) })
                            }
                        }
                    }

                    // Circular Top Artists Rail
                    if (filteredArtists.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Artis Teratas", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Lihat semua",
                                        color = AuroraColors.Cyan,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { selectedSegment = 4 },
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(filteredArtists.take(12), key = { "rail_art_${it.name}" }) { artist ->
                                        Column(
                                            modifier = Modifier
                                                .width(82.dp)
                                                .auroraTactileClickable(pressedScale = 0.94f) {
                                                    vm.openLocalPlaylist(
                                                        LocalPlaylist("artist_${artist.name.hashCode()}", artist.name, artist.tracks),
                                                    )
                                                },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            AsyncImage(
                                                model = artist.artworkUrl,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .clip(CircleShape)
                                                    .background(AuroraColors.Surface),
                                            )
                                            Text(
                                                text = artist.name,
                                                color = Color.White,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Real Saved Albums Section
                    if (filteredAlbums.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Album Tersimpan", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Lihat semua",
                                        color = AuroraColors.Cyan,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { selectedSegment = 3 },
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(filteredAlbums.take(12), key = { "rail_alb_${it.id}" }) { album ->
                                        AuroraCollectionCard(
                                            item = album,
                                            width = 144.dp,
                                            onClick = { vm.openCollection(album) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!state.session.isSignedIn && combinedLocal.isEmpty() && filteredLikedTracks.isEmpty() && filteredOffline.isEmpty()) {
                        item { SignInInlineCard(onSignIn = onOpenLogin) }
                    }
                }

                1 -> {
                    // PLAYLIST
                    val combinedLocal = sortedLocalPlaylists + visibleSmartPlaylists
                    if (combinedLocal.isEmpty() && sortedRemotePlaylists.isEmpty()) {
                        item {
                            Text(
                                text = if (q.isNotEmpty()) "Tidak ada playlist cocok untuk \"$libraryQuery\"." else "Belum ada playlist. Ketuk \"Buat\" di kanan atas untuk memulai.",
                                color = AuroraColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    } else if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                combinedLocal.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        pair.forEach { pl ->
                                            val isCustom = state.localPlaylists.any { it.id == pl.id }
                                            SmartPlaylistGridCard(
                                                playlist = pl,
                                                isPinned = state.pinnedPlaylistIds.contains(pl.id),
                                                onTogglePin = if (isCustom) {
                                                    { vm.togglePinPlaylist(pl.id) }
                                                } else {
                                                    null
                                                },
                                                onClick = { vm.openLocalPlaylist(pl) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                sortedRemotePlaylists.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        pair.forEach { col ->
                                            AuroraCollectionCard(
                                                item = col,
                                                width = null,
                                                onClick = { vm.openCollection(col) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(combinedLocal, key = { "lpl_${it.id}" }) { pl ->
                            val isCustom = state.localPlaylists.any { it.id == pl.id }
                            LibraryPlaylistListRow(
                                playlist = pl,
                                isPinned = state.pinnedPlaylistIds.contains(pl.id),
                                onTogglePin = if (isCustom) {
                                    { vm.togglePinPlaylist(pl.id) }
                                } else {
                                    null
                                },
                                onClick = { vm.openLocalPlaylist(pl) },
                            )
                        }
                        items(sortedRemotePlaylists, key = { "rpl_${it.id}" }) { col ->
                            LibraryRemoteCollectionRow(col = col, onClick = { vm.openCollection(col) })
                        }
                    }
                }

                2 -> {
                    // LAGU (Disukai)
                    if (filteredLikedTracks.isEmpty()) {
                        item {
                            if (!state.session.isSignedIn && state.likedTracks.isEmpty()) {
                                SignInInlineCard(onSignIn = onOpenLogin)
                            } else {
                                Text(
                                    text = if (q.isNotEmpty()) "Tidak ada lagu cocok untuk \"$libraryQuery\"." else "Belum ada lagu disukai. Ketuk ikon hati pada lagu favoritmu.",
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    } else {
                        item {
                            LibraryPlayShuffleBar(
                                onPlayAll = { vm.playTrack(filteredLikedTracks.first(), filteredLikedTracks, QueueSource.LIBRARY) },
                                onShuffle = { vm.playShuffled(filteredLikedTracks, QueueSource.LIBRARY) },
                            )
                        }
                        items(filteredLikedTracks, key = { "lk_${it.id}" }) { track ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                AuroraTrackRow(
                                    track = track,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isPlaying = state.isPlaying,
                                    isLiked = true,
                                    isOffline = offlineIds.contains(track.id),
                                    isDownloading = state.downloadingIds.contains(track.id),
                                    localPlaylists = state.localPlaylists,
                                    onPlay = { vm.playTrack(track, filteredLikedTracks, QueueSource.LIBRARY) },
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

                3 -> {
                    // ALBUM (Real saved YT Music albums via FEmusic_liked_albums)
                    if (!state.session.isSignedIn && filteredAlbums.isEmpty()) {
                        item { SignInInlineCard(onSignIn = onOpenLogin) }
                    } else if (filteredAlbums.isEmpty()) {
                        item {
                            Text(
                                text = if (q.isNotEmpty()) "Tidak ada album cocok untuk \"$libraryQuery\"." else "Belum ada album tersimpan di akun YouTube Music kamu.",
                                color = AuroraColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    } else if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                filteredAlbums.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        pair.forEach { album ->
                                            AuroraCollectionCard(
                                                item = album,
                                                width = null,
                                                onClick = { vm.openCollection(album) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredAlbums, key = { "alb_${it.id}" }) { album ->
                            LibraryRemoteCollectionRow(col = album, onClick = { vm.openCollection(album) })
                        }
                    }
                }

                4 -> {
                    // ARTIS
                    if (filteredArtists.isEmpty()) {
                        item {
                            Text(
                                text = if (q.isNotEmpty()) "Tidak ada artis cocok untuk \"$libraryQuery\"." else "Putar atau sukai beberapa lagu untuk membangun koleksi artis kamu.",
                                color = AuroraColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    } else {
                        items(filteredArtists, key = { "art_${it.name}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .auroraTactileClickable(pressedScale = 0.975f) {
                                        vm.openLocalPlaylist(
                                            LocalPlaylist("artist_${artist.name.hashCode()}", artist.name, artist.tracks),
                                        )
                                    }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AuroraColors.Surface)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(AuroraColors.Elevated),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = artist.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${artist.tracks.size} lagu • ${artist.totalPlays}x diputar",
                                        color = AuroraColors.TextSecondary,
                                        fontSize = 12.5.sp,
                                        style = TabularTextStyle,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                5 -> {
                    // DIUNDUH (Offline) with storage summary bar + Putar Semua / Acak
                    if (filteredOffline.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 44.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(38.dp))
                                Text(
                                    text = if (q.isNotEmpty()) "Tidak ada lagu offline cocok" else "Belum ada lagu offline",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Unduh lagu dari menu titik tiga atau pemutar penuh untuk diputar tanpa internet.",
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        val offlineTracksList = filteredOffline.map { it.track }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AuroraColors.Surface)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Penyimpanan Offline", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (state.maxOfflineMb > 0) "$totalStorage / ${state.maxOfflineMb} MB" else totalStorage,
                                        color = AuroraColors.Mint,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TabularTextStyle,
                                    )
                                }
                                if (state.maxOfflineMb > 0) {
                                    val frac = ((totalOfflineBytes / (1024.0 * 1024.0)) / state.maxOfflineMb.toDouble()).toFloat().coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(AuroraColors.Elevated),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(if (frac > 0.88f) AuroraColors.Rose else AuroraColors.Mint),
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            LibraryPlayShuffleBar(
                                onPlayAll = { vm.playTrack(offlineTracksList.first(), offlineTracksList, QueueSource.LIBRARY) },
                                onShuffle = { vm.playShuffled(offlineTracksList, QueueSource.LIBRARY) },
                            )
                        }
                        items(filteredOffline, key = { "off_${it.id}" }) { rec ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                AuroraTrackRow(
                                    track = rec.track,
                                    isCurrent = state.currentTrack?.id == rec.track.id,
                                    isPlaying = state.isPlaying,
                                    isLiked = likedIds.contains(rec.track.id),
                                    isOffline = true,
                                    isDownloading = false,
                                    localPlaylists = state.localPlaylists,
                                    onPlay = { vm.playTrack(rec.track, offlineTracksList, QueueSource.LIBRARY) },
                                    onToggleLike = { vm.toggleLike(rec.track) },
                                    onDownload = {},
                                    onOpenPoster = { onOpenPoster(rec.track) },
                                    onEnqueueNext = { vm.enqueueNext(rec.track) },
                                    onAppendToQueue = { vm.appendToQueue(rec.track) },
                                    onAddToPlaylist = { plId -> vm.addTrackToLocalPlaylist(rec.track, plId) },
                                    onOpenAddToPlaylist = { vm.openPlaylistPicker(rec.track) },
                                    onRemoveOffline = { vm.removeOffline(rec.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Clean "Buat playlist" Modal Sheet (no fake syncToYt switch!)
    if (showCreatePlaylistSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreatePlaylistSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AuroraColors.Surface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, tint = AuroraColors.TextSecondary, modifier = Modifier.size(24.dp))
                    Text("Buat playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AuroraColors.Elevated)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    if (newPlaylistName.isEmpty()) {
                        Text("Nama playlist...", color = AuroraColors.TextTertiary, fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(AuroraColors.Cyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Batal",
                        color = AuroraColors.TextSecondary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showCreatePlaylistSheet = false }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                if (newPlaylistName.isNotBlank()) {
                                    vm.createLocalPlaylist(newPlaylistName)
                                }
                                showCreatePlaylistSheet = false
                            }
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text("Simpan", color = Color.Black, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryQuickAccessCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .auroraTactileClickable(pressedScale = 0.96f, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(AuroraColors.Surface)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = AuroraColors.TextSecondary, fontSize = 12.sp, style = TabularTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LibraryPlayShuffleBar(
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .auroraTactileClickable(onClick = onPlayAll)
                .clip(CircleShape)
                .background(Color.White)
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("Putar Semua", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .auroraTactileClickable(onClick = onShuffle)
                .clip(CircleShape)
                .background(AuroraColors.Surface)
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Shuffle, null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text("Acak", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LibraryPlaylistListRow(
    playlist: LocalPlaylist,
    isPinned: Boolean,
    onTogglePin: (() -> Unit)?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .auroraTactileClickable(pressedScale = 0.975f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(AuroraColors.Surface)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlaylistCollageArtwork(
            tracks = playlist.tracks,
            modifier = Modifier.size(52.dp),
            cornerRadius = 10.dp,
            iconSize = 22.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (isPinned) {
                    Icon(Icons.Rounded.PushPin, null, tint = AuroraColors.Cyan, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = playlist.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("${playlist.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.5.sp, style = TabularTextStyle)
        }
        if (onTogglePin != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .auroraTactileClickable(pressedScale = 0.88f, onClick = onTogglePin),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (isPinned) "Lepas sematan" else "Sematkan",
                    tint = if (isPinned) AuroraColors.Cyan else AuroraColors.TextTertiary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun LibraryRemoteCollectionRow(
    col: MusicCollectionItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .auroraTactileClickable(pressedScale = 0.975f, onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(AuroraColors.Surface)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = col.thumbnailURL,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(AuroraColors.Elevated),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(col.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(col.subtitle, color = AuroraColors.TextSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SmartPlaylistGridCard(
    playlist: LocalPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.auroraTactileClickable(pressedScale = 0.955f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            PlaylistCollageArtwork(
                tracks = playlist.tracks,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 14.dp,
                iconSize = 36.dp,
            )
            if (onTogglePin != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(28.dp)
                        .auroraTactileClickable(pressedScale = 0.86f, onClick = onTogglePin)
                        .clip(CircleShape)
                        .background(if (isPinned) AuroraColors.Cyan else Color(0x88000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (isPinned) "Lepas sematan" else "Sematkan",
                        tint = if (isPinned) Color.Black else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(playlist.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${playlist.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.5.sp, style = TabularTextStyle)
        }
    }
}

@Composable
private fun SignInInlineCard(onSignIn: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AuroraColors.Surface)
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Masuk ke YouTube Music", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "Sinkronkan seluruh Playlist, Liked Songs, dan Album langsung dari akun Google kamu.",
            color = AuroraColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Box(
            modifier = Modifier
                .auroraTactileClickable(onClick = onSignIn)
                .clip(CircleShape)
                .background(Color.White)
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text("Masuk dengan Google", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ============================================================================
// TAB 4 — KAMU (1:1 Port of iOS `ProfileHubView.swift`)
// ============================================================================

@Composable
fun ProfileHubScreen(
    state: AuroraUiState,
    vm: AuroraViewModel,
    onOpenLogin: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenAudioFX: () -> Unit,
    onOpenLiquidSettings: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val bottomInset = rememberDockBottomInset(state.currentTrack != null)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
        contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header Row ("Kamu" + circular gear button)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Kamu",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.55).sp,
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .auroraTactileClickable(pressedScale = 0.92f, onClick = onOpenSettings)
                        .clip(CircleShape)
                        .background(AuroraColors.Surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Streak Card
        item {
            StreakBannerCard(
                streakDays = state.streakDays,
                listenedToday = state.listenedToday,
                onClick = onOpenStats,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        // Primary Grouped Action List
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface),
            ) {
                HubGroupRow(
                    icon = Icons.Rounded.History,
                    title = "Riwayat",
                    badge = "${state.history.size}",
                    onClick = onOpenHistory,
                )
                AuroraHairlineDivider(startIndent = 52.dp)

                HubGroupRow(
                    icon = Icons.Rounded.BarChart,
                    title = "Statistik dan recap",
                    badge = "${state.totalMinutesListened} mnt",
                    onClick = onOpenStats,
                )
                AuroraHairlineDivider(startIndent = 52.dp)

                HubGroupRow(
                    icon = Icons.Rounded.Tune,
                    title = "Ekualiser & Tempo / Pitch",
                    badge = if (state.playbackRate == 1.0f) "Normal" else String.format(Locale.US, "%.2fx", state.playbackRate),
                    onClick = onOpenAudioFX,
                )
                AuroraHairlineDivider(startIndent = 52.dp)

                HubGroupRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Liquid Glass",
                    badge = null,
                    onClick = onOpenLiquidSettings,
                )
                AuroraHairlineDivider(startIndent = 52.dp)

                HubGroupRow(
                    icon = Icons.Rounded.Settings,
                    title = "Pengaturan lengkap",
                    badge = null,
                    onClick = onOpenSettings,
                )
            }
        }

        // "YouTube Music" Account Sync Grouped Section
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "YouTube Music",
                    color = AuroraColors.TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface),
                ) {
                    // Account Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (!state.session.avatarURL.isNullOrBlank()) {
                            AsyncImage(
                                model = state.session.avatarURL,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(AuroraColors.Elevated),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.size(42.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (state.session.isSignedIn) state.session.displayName ?: "YouTube Music" else "Masuk YouTube Music",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (state.session.isSignedIn) {
                                    when {
                                        state.isSyncingCloudVault -> "Menyinkronkan 3 perangkat..."
                                        state.lastCloudSyncAt != null -> "Tersinkron di Windows, iOS & Android"
                                        else -> "Streak, Statistik & Playlist lintas perangkat aktif"
                                    }
                                } else {
                                    "Masuk untuk sinkronisasi 1 akun di Windows, iOS & Android"
                                },
                                color = AuroraColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                            )
                        }

                        if (state.session.isSignedIn) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(AuroraColors.Elevated)
                                    .clickable(enabled = !state.isSyncingCloudVault) { vm.syncCloudVaultNow() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = "Sinkronkan", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    AuroraHairlineDivider(startIndent = 52.dp)

                    // Auto-sync Toggle Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Rounded.Sync, null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(20.dp))
                        Text(
                            text = "Sinkronisasi otomatis dengan akun",
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        AuroraSwitch(
                            checked = state.autoSyncAccount,
                            onCheckedChange = { vm.setAutoSyncAccount(it) },
                        )
                    }

                    AuroraHairlineDivider(startIndent = 52.dp)

                    // Sign Out / Sign In Row
                    if (state.session.isSignedIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.signOutYouTubeMusic() }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(20.dp))
                            Text("Keluar", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenLogin)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Rounded.Key, null, tint = AuroraColors.Cyan, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Masuk dengan Google",
                                color = AuroraColors.Cyan,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubGroupRow(
    icon: ImageVector,
    title: String,
    badge: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .auroraTactileClickable(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(21.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (!badge.isNullOrBlank()) {
            Text(badge, color = AuroraColors.TextTertiary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, style = TabularTextStyle)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
    }
}

/**
 * Exact 1:1 vector port of iOS SF Symbol `waveform.and.magnifyingglass` for Tab 2 ("Cari") empty discovery state.
 */
@Composable
private fun WaveformSearchIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.055f).coerceAtLeast(1.8f)

        // 5 vertical audio waveform bars (shifted slightly left)
        val bars = listOf(
            Triple(0.16f, 0.34f, 0.62f),
            Triple(0.30f, 0.20f, 0.74f),
            Triple(0.44f, 0.12f, 0.80f),
            Triple(0.58f, 0.24f, 0.56f),
            Triple(0.72f, 0.34f, 0.48f),
        )
        bars.forEach { (xFrac, y1Frac, y2Frac) ->
            drawLine(
                color = tint,
                start = Offset(w * xFrac, h * y1Frac),
                end = Offset(w * xFrac, h * y2Frac),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        // Magnifying glass at bottom-right
        val cx = w * 0.68f
        val cy = h * 0.68f
        val r = w * 0.16f
        drawCircle(
            color = tint,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = tint,
            start = Offset(cx + r * 0.72f, cy + r * 0.72f),
            end = Offset(w * 0.90f, h * 0.90f),
            strokeWidth = stroke * 1.15f,
            cap = StrokeCap.Round,
        )
    }
}
