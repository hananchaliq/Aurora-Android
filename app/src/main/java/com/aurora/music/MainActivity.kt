package com.aurora.music

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraPlaybackService
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraTab
import com.aurora.music.ui.components.DynamicIslandLyricsPill
import com.aurora.music.ui.components.FloatingLiquidGlassDockHost
import com.aurora.music.ui.screens.AudioFXScreen
import com.aurora.music.ui.screens.FullPlayerScreen
import com.aurora.music.ui.screens.GoogleLoginWebViewScreen
import com.aurora.music.ui.screens.HomeScreen
import com.aurora.music.ui.screens.LibraryScreen
import com.aurora.music.ui.screens.LiquidGlassSettingsScreen
import com.aurora.music.ui.screens.ListenTogetherScreen
import com.aurora.music.ui.screens.ListeningHistoryScreen
import com.aurora.music.ui.screens.PosterStudioScreen
import com.aurora.music.ui.screens.ProfileHubScreen
import com.aurora.music.ui.screens.SearchScreen
import com.aurora.music.ui.screens.SettingsScreen
import com.aurora.music.ui.screens.SpotifyImporterScreen
import com.aurora.music.ui.screens.StatsRecapScreen
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AuroraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        runCatching { startService(Intent(this, AuroraPlaybackService::class.java)) }

        setContent {
            AuroraTheme {
                AuroraAndroidApp(viewModel)
            }
        }
    }
}

private enum class ModalOverlay {
    NONE,
    FULL_PLAYER,
    HISTORY,
    STATS,
    SETTINGS,
    AUDIO_FX,
    LIQUID_GLASS,
    LISTEN_TOGETHER,
    SPOTIFY_IMPORT,
    GOOGLE_LOGIN,
    POSTER,
}

@Composable
private fun AuroraAndroidApp(vm: AuroraViewModel) {
    val state by vm.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(AuroraTab.HOME) }
    var overlay by remember { mutableStateOf(ModalOverlay.NONE) }
    var lastVisibleOverlay by remember { mutableStateOf(ModalOverlay.FULL_PLAYER) }
    var posterTrack by remember { mutableStateOf<Track?>(null) }
    if (overlay != ModalOverlay.NONE) {
        lastVisibleOverlay = overlay
    }

    // Real GPU Backdrop Layer captured once per frame for 1:1 iOS Liquid Glass Dock refraction & overflowing Loupe!
    val backdropLayer = rememberGraphicsLayer()
    val showDock = overlay == ModalOverlay.NONE || overlay == ModalOverlay.LIQUID_GLASS

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        // Recorded Base Layer: Main Tabs + Liquid Glass Settings (so dragging the navbar refracts live scrolling content!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    backdropLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(backdropLayer)
                },
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "mainTabTransition",
            ) { tab ->
                when (tab) {
                    AuroraTab.HOME -> HomeScreen(
                        state = state,
                        vm = vm,
                        onOpenPoster = { t ->
                            posterTrack = t
                            overlay = ModalOverlay.POSTER
                        },
                        onSearchMood = { mood ->
                            vm.updateSearch(mood)
                            selectedTab = AuroraTab.SEARCH
                        },
                        onOpenStats = { overlay = ModalOverlay.STATS },
                    )
                    AuroraTab.SEARCH -> SearchScreen(
                        state = state,
                        vm = vm,
                        onOpenPoster = { t ->
                            posterTrack = t
                            overlay = ModalOverlay.POSTER
                        },
                    )
                    AuroraTab.LIBRARY -> LibraryScreen(
                        state = state,
                        vm = vm,
                        onOpenPoster = { t ->
                            posterTrack = t
                            overlay = ModalOverlay.POSTER
                        },
                        onOpenSpotifyImporter = { overlay = ModalOverlay.SPOTIFY_IMPORT },
                        onOpenLogin = { overlay = ModalOverlay.GOOGLE_LOGIN },
                    )
                    AuroraTab.PROFILE -> ProfileHubScreen(
                        state = state,
                        vm = vm,
                        onOpenLogin = { overlay = ModalOverlay.GOOGLE_LOGIN },
                        onOpenHistory = { overlay = ModalOverlay.HISTORY },
                        onOpenStats = { overlay = ModalOverlay.STATS },
                        onOpenAudioFX = { overlay = ModalOverlay.AUDIO_FX },
                        onOpenLiquidSettings = { overlay = ModalOverlay.LIQUID_GLASS },
                        onOpenSettings = { overlay = ModalOverlay.SETTINGS },
                    )
                }
            }

            // Liquid Glass Settings lives inside the recorded layer so the live Navbar below refracts it!
            AnimatedVisibility(
                visible = overlay == ModalOverlay.LIQUID_GLASS,
                enter = slideInVertically(
                    initialOffsetY = { it / 3 },
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                ) + fadeIn(tween(200)),
                exit = slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(180)) + fadeOut(tween(150)),
            ) {
                LiquidGlassSettingsScreen(state, vm) { overlay = ModalOverlay.NONE }
            }
        }

        // Dynamic Island Floating Lyrics Pill
        DynamicIslandLyricsPill(
            visible = state.dynamicIslandLyricsEnabled && overlay == ModalOverlay.NONE,
            track = state.currentTrack,
            lyrics = state.lyrics,
            currentTimeSeconds = state.currentTimeSeconds,
            lyricsTimingOffsetSeconds = state.lyricsTimingOffsetSeconds,
            onClick = { overlay = ModalOverlay.FULL_PLAYER },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        )

        // Unified 1:1 iOS 26 Floating Liquid Glass Dock (MiniPlayer + 10dp gap + NavBar + Overflowing 114x80 Loupe!)
        // Rendered unclipped so the overflowing 114×80dp Loupe & drop shadow never get truncated!
        if (showDock) {
            val current = state.currentTrack
            val progress = if (current != null) {
                (state.currentTimeSeconds / state.durationSeconds.coerceAtLeast(1.0)).toFloat()
            } else {
                0f
            }
            FloatingLiquidGlassDockHost(
                backdropLayer = backdropLayer,
                selectedTab = selectedTab,
                config = state.liquidGlass,
                currentTrack = current,
                isPlaying = state.isPlaying,
                isLoading = state.isLoadingStream,
                isLiked = current != null && state.likedTracks.any { it.id == current.id },
                progress = progress,
                showMiniPlayer = true,
                onSelectTab = { selectedTab = it },
                onOpenFullPlayer = { overlay = ModalOverlay.FULL_PLAYER },
                onToggleLike = { current?.let { vm.toggleLike(it) } },
                onTogglePlay = { vm.togglePlayPause() },
                onNext = { vm.nextTrack() },
                onPrevious = { vm.previousTrack() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { clip = false },
            )
        }

        // Full-Screen Modal Sheets (matching iOS fullScreenCover / NavigationStack push)
        val isFullModal = overlay != ModalOverlay.NONE && overlay != ModalOverlay.LIQUID_GLASS
        AnimatedVisibility(
            visible = isFullModal,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(tween(220)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(220),
            ) + fadeOut(tween(180)),
        ) {
            val activeModal = if (isFullModal) overlay else lastVisibleOverlay
            when (activeModal) {
                ModalOverlay.FULL_PLAYER -> FullPlayerScreen(
                    state = state,
                    vm = vm,
                    onDismiss = { overlay = ModalOverlay.NONE },
                    onOpenAudioFX = { overlay = ModalOverlay.AUDIO_FX },
                    onOpenListenTogether = { overlay = ModalOverlay.LISTEN_TOGETHER },
                    onOpenPoster = { t ->
                        posterTrack = t
                        overlay = ModalOverlay.POSTER
                    },
                )
                ModalOverlay.HISTORY -> ListeningHistoryScreen(
                    state = state,
                    vm = vm,
                    onBack = { overlay = ModalOverlay.NONE },
                    onOpenPoster = { t ->
                        posterTrack = t
                        overlay = ModalOverlay.POSTER
                    },
                )
                ModalOverlay.STATS -> StatsRecapScreen(
                    state = state,
                    vm = vm,
                    onBack = { overlay = ModalOverlay.NONE },
                    onOpenPoster = { t ->
                        posterTrack = t
                        overlay = ModalOverlay.POSTER
                    },
                )
                ModalOverlay.SETTINGS -> SettingsScreen(
                    state = state,
                    vm = vm,
                    onBack = { overlay = ModalOverlay.NONE },
                    onOpenLogin = { overlay = ModalOverlay.GOOGLE_LOGIN },
                    onOpenLiquidGlassSettings = { overlay = ModalOverlay.LIQUID_GLASS },
                )
                ModalOverlay.AUDIO_FX -> AudioFXScreen(state, vm) { overlay = ModalOverlay.NONE }
                ModalOverlay.LISTEN_TOGETHER -> ListenTogetherScreen(state, vm) { overlay = ModalOverlay.NONE }
                ModalOverlay.SPOTIFY_IMPORT -> SpotifyImporterScreen(state, vm) { overlay = ModalOverlay.NONE }
                ModalOverlay.GOOGLE_LOGIN -> GoogleLoginWebViewScreen(
                    onCookiesCaptured = { cookies, name ->
                        vm.onGoogleLoginCookiesCaptured(cookies, name)
                        overlay = ModalOverlay.NONE
                    },
                    onClose = { overlay = ModalOverlay.NONE },
                )
                ModalOverlay.POSTER -> {
                    val target = posterTrack ?: state.currentTrack
                    if (target != null) {
                        PosterStudioScreen(target, vm) { overlay = ModalOverlay.NONE }
                    } else {
                        overlay = ModalOverlay.NONE
                    }
                }
                ModalOverlay.LIQUID_GLASS, ModalOverlay.NONE -> Unit
            }
        }
    }
}
