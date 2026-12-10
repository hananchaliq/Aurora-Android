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
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.shadow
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
        listOf("Podcasts", "Feel good", "Relax", "Energize", "Sad", "Commute", "Focus", "Workout")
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
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Clean Non-Overlapping Header ("Beranda" eyebrow + Time-Aware Greeting + Telegram-Style Animated Emoji)
            item {
                val period = remember { currentGreetingPeriod() }
                val headline = remember(state.session.isSignedIn, state.session.displayName, period) {
                    formatHomeGreetingHeadline(state.session.isSignedIn, state.session.displayName, period)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Beranda",
                        color = AuroraColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = headline,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        AnimatedTelegramGreetingEmoji(period = period)
                    }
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

            // 2×3 Speed Dial Grid (Exact iOS 48dp cover, 12dp radius, cardSurface, cyan active hairline)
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
                                            .border(
                                                width = 0.75.dp,
                                                color = if (isCurrent) AuroraColors.Cyan.copy(alpha = 0.55f) else AuroraColors.HairlineBorder,
                                                shape = RoundedCornerShape(12.dp),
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
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = 15.sp,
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

            // Listening Streak Banner Card (Exact iOS Flame Radial Aura Card)
            item {
                StreakBannerCard(
                    streakDays = state.streakDays,
                    listenedToday = state.listenedToday,
                    onClick = onOpenStats,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // 8 Mood Chips Row (Exact iOS Capsule pills)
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
                                .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = mood,
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 14.sp,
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
                                .border(0.65.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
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
// TAB 3 — PUSTAKA (1:1 Port of iOS `LibraryView.swift`)
// ============================================================================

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
    val dockBottom = rememberDockBottomInset(state.currentTrack != null)
    val bottomInset = dockBottom + 64.dp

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

    val segments = remember { listOf("Semua", "Playlist", "Lagu", "Album", "Diunduh") }
    var selectedSegment by remember { mutableIntStateOf(1) } // Default "Playlist" matching iOS!
    var isGridView by remember { mutableStateOf(true) }
    var sortAscending by remember { mutableStateOf(false) }
    var showCreatePlaylistSheet by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var syncToYt by remember { mutableStateOf(state.session.isSignedIn) }

    val topTracks = remember(state.statsById, state.history) {
        val ranked = state.statsById.values.sortedByDescending { it.playCount }.map { it.track }
        if (ranked.isNotEmpty()) ranked else state.history.map { it.track }.distinctBy { it.id }
    }
    val smartMonthly = remember(topTracks) {
        LocalPlaylist(id = "smart_monthly", title = "Terpopuler Bulanan", tracks = topTracks.take(25))
    }
    val smartWeekly = remember(topTracks) {
        LocalPlaylist(id = "smart_weekly", title = "Terpopuler Mingguan", tracks = topTracks.take(15))
    }
    val totalStorage = remember(state.offlineTracks) {
        formatStorageSize(state.offlineTracks.sumOf { it.fileSizeBytes })
    }
    val sortedRemote = remember(state.ytPlaylists, sortAscending) {
        if (sortAscending) state.ytPlaylists.sortedBy { it.title.lowercase() } else state.ytPlaylists
    }
    val albumCollections = remember(state.ytPlaylists, state.homeShelves) {
        val fromYt = state.ytPlaylists.filter { it.kind == CollectionKind.ALBUM }
        if (fromYt.isNotEmpty()) fromYt else state.homeShelves.flatMap { it.collections }.filter { it.kind == CollectionKind.ALBUM }.distinctBy { it.id }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 10.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header + 5 Underline Tabs (Exact iOS Frames 00:14–00:15)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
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
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .auroraTactileClickable(pressedScale = 0.94f) {
                                        newPlaylistName = ""
                                        syncToYt = state.session.isSignedIn
                                        showCreatePlaylistSheet = true
                                    }
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Text("Buat Playlist", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .auroraTactileClickable(pressedScale = 0.94f, onClick = onOpenSpotifyImporter)
                                    .clip(CircleShape)
                                    .background(Color(0x291CBA54))
                                    .border(0.8.dp, Color(0x521FDB66), CircleShape)
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, tint = Color(0xFF1FDB66), modifier = Modifier.size(15.dp))
                                Text("Spotify", color = Color(0xFF1FDB66), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 5 Horizontal Underline Tabs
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
                                verticalArrangement = Arrangement.spacedBy(7.dp),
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

            // Sort & Grid/List Toolbar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AuroraColors.Surface)
                            .clickable { sortAscending = !sortAscending }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = if (sortAscending) "Urut A-Z" else "Tanggal ditambahkan",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = if (sortAscending) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    Text(
                        text = "${sortedRemote.size + state.localPlaylists.size + 2} playlist",
                        color = AuroraColors.TextSecondary,
                        fontSize = 12.sp,
                    )

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { isGridView = !isGridView },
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

            // Segment Body
            when (selectedSegment) {
                0, 1 -> {
                    // Playlists Grid or List
                    val allLocal = listOf(smartMonthly, smartWeekly) + state.localPlaylists
                    if (isGridView) {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                allLocal.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        pair.forEach { pl ->
                                            SmartPlaylistGridCard(
                                                playlist = pl,
                                                onClick = { vm.openLocalPlaylist(pl) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                sortedRemote.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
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
                        items(allLocal, key = { "lpl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .auroraTactileClickable(pressedScale = 0.975f) { vm.openLocalPlaylist(pl) }
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AuroraColors.Surface)
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PlaylistCollageArtwork(
                                    tracks = pl.tracks,
                                    modifier = Modifier.size(52.dp),
                                    cornerRadius = 10.dp,
                                    iconSize = 22.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                        items(sortedRemote, key = { "rpl_${it.id}" }) { col ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .auroraTactileClickable(pressedScale = 0.975f) { vm.openCollection(col) }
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(col.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(col.subtitle, color = AuroraColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // "Koleksi" 4 Shortcut Rows (Exact Match to iOS Frame 00:14)
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Koleksi", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                CollectionShortcutRow(
                                    icon = Icons.Rounded.Favorite,
                                    title = "Disukai",
                                    detail = if (state.likedTracks.isNotEmpty() || state.session.isSignedIn) {
                                        "${state.likedTracks.size} lagu"
                                    } else {
                                        "Masuk untuk sinkronisasi"
                                    },
                                    onClick = { selectedSegment = 2 },
                                )
                                CollectionShortcutRow(
                                    icon = Icons.Rounded.DownloadForOffline,
                                    title = "Diunduh",
                                    detail = "${state.offlineTracks.size} lagu • $totalStorage",
                                    onClick = { selectedSegment = 4 },
                                )
                                CollectionShortcutRow(
                                    icon = Icons.Rounded.CloudDownload,
                                    title = "Tersimpan di cache",
                                    detail = "${state.history.size} lagu terakhir",
                                    onClick = {
                                        vm.openLocalPlaylist(
                                            LocalPlaylist(
                                                id = "cached_recent",
                                                title = "Tersimpan di cache",
                                                tracks = state.history.map { it.track }.distinctBy { it.id },
                                            ),
                                        )
                                    },
                                )
                                CollectionShortcutRow(
                                    icon = Icons.Rounded.Smartphone,
                                    title = "Di perangkat",
                                    detail = "${state.offlineTracks.size} file lokal",
                                    onClick = { selectedSegment = 4 },
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // Lagu (Disukai)
                    if (state.likedTracks.isEmpty()) {
                        item {
                            if (!state.session.isSignedIn) {
                                SignInInlineCard(onSignIn = onOpenLogin)
                            } else {
                                Text(
                                    text = "Belum ada lagu disukai. Ketuk ikon hati pada lagu favoritmu.",
                                    color = AuroraColors.TextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .auroraTactileClickable { vm.playTrack(state.likedTracks.first(), state.likedTracks, QueueSource.LIBRARY) }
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
                                        .auroraTactileClickable { vm.playShuffled(state.likedTracks, QueueSource.LIBRARY) }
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
                        items(state.likedTracks, key = { "lk_${it.id}" }) { track ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                AuroraTrackRow(
                                    track = track,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isPlaying = state.isPlaying,
                                    isLiked = true,
                                    isOffline = offlineIds.contains(track.id),
                                    isDownloading = state.downloadingIds.contains(track.id),
                                    localPlaylists = state.localPlaylists,
                                    onPlay = { vm.playTrack(track, state.likedTracks, QueueSource.LIBRARY) },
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
                    // Album
                    if (!state.session.isSignedIn && albumCollections.isEmpty()) {
                        item { SignInInlineCard(onSignIn = onOpenLogin) }
                    } else if (albumCollections.isEmpty()) {
                        item {
                            Text(
                                text = "Belum ada album tersimpan di akun YouTube Music kamu.",
                                color = AuroraColors.TextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    } else {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                albumCollections.chunked(2).forEach { pair ->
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
                    }
                }

                4 -> {
                    // Diunduh (Offline)
                    if (state.offlineTracks.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 44.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.DownloadForOffline, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(38.dp))
                                Text("Belum ada lagu offline", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Unduh lagu dari menu titik tiga atau Full Player untuk diputar tanpa internet.", color = AuroraColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        val tracks = state.offlineTracks.map { it.track }
                        items(state.offlineTracks, key = { "off_${it.id}" }) { rec ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                AuroraTrackRow(
                                    track = rec.track,
                                    isCurrent = state.currentTrack?.id == rec.track.id,
                                    isPlaying = state.isPlaying,
                                    isLiked = likedIds.contains(rec.track.id),
                                    isOffline = true,
                                    isDownloading = false,
                                    localPlaylists = state.localPlaylists,
                                    onPlay = { vm.playTrack(rec.track, tracks, QueueSource.LIBRARY) },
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

        // Exact iOS Floating Circular '+' Liquid Glass FAB (Frame 00:15 & 00:26 — adapts to 3-button or gesture nav!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = dockBottom - 4.dp)
                .size(54.dp)
                .auroraTactileClickable(pressedScale = 0.90f) {
                    newPlaylistName = ""
                    syncToYt = state.session.isSignedIn
                    showCreatePlaylistSheet = true
                }
                .shadow(16.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xE8242733), Color(0xF0151720)),
                    ),
                )
                .border(0.9.dp, Color.White.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Buat playlist baru", tint = Color.White, modifier = Modifier.size(25.dp))
        }
    }

    // Exact iOS "Buat playlist" Modal Sheet (Frame 00:27)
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Sinkronkan playlist", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "CATATAN: Ini memungkinkan sinkronisasi dengan YouTube Music saat kamu sudah masuk.",
                            color = AuroraColors.TextTertiary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    AuroraSwitch(checked = syncToYt, onCheckedChange = { syncToYt = it })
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
                        Text("Oke", color = Color.Black, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlaylistGridCard(
    playlist: LocalPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.auroraTactileClickable(pressedScale = 0.955f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        PlaylistCollageArtwork(
            tracks = playlist.tracks,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            cornerRadius = 14.dp,
            iconSize = 36.dp,
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(playlist.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${playlist.tracks.size} lagu", color = AuroraColors.TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CollectionShortcutRow(
    icon: ImageVector,
    title: String,
    detail: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.90f), modifier = Modifier.size(21.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = AuroraColors.TextTertiary, fontSize = 12.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AuroraColors.TextTertiary, modifier = Modifier.size(18.dp))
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
            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(20.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Masuk ke YouTube Music", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "Sinkronkan seluruh Playlist, Liked Songs, dan Album langsung dari akun Google kamu.",
            color = AuroraColors.TextSecondary,
            fontSize = 12.sp,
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
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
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

        // Primary Grouped iOS Action List — Exact 5 Rows Matching iOS `ProfileHubView.swift` 1:1!
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp)),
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
                    title = "Liquid Glass Settings",
                    badge = "iOS 26",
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

        // "YouTube Music" Account Sync Grouped Section (Exact Match to iOS ProfileHubView!)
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
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp)),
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
            Text(badge, color = AuroraColors.TextTertiary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
