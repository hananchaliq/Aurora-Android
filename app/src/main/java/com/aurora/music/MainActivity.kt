package com.aurora.music

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraPlaybackService
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AuroraTab
import com.aurora.music.ui.components.DynamicIslandLyricsPill
import com.aurora.music.ui.components.FloatingLiquidGlassNavBar
import com.aurora.music.ui.components.FloatingLiquidMiniPlayer
import com.aurora.music.ui.screens.AudioFXScreen
import com.aurora.music.ui.screens.FullPlayerScreen
import com.aurora.music.ui.screens.GoogleLoginWebViewScreen
import com.aurora.music.ui.screens.HomeScreen
import com.aurora.music.ui.screens.LibraryScreen
import com.aurora.music.ui.screens.LiquidGlassSettingsScreen
import com.aurora.music.ui.screens.ListenTogetherScreen
import com.aurora.music.ui.screens.PosterStudioScreen
import com.aurora.music.ui.screens.ProfileHubScreen
import com.aurora.music.ui.screens.SearchScreen
import com.aurora.music.ui.screens.SpotifyImporterScreen
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AuroraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        runCatching { startService(Intent(this, AuroraPlaybackService::class.java)) }

        setContent {
            AuroraTheme {
                AuroraAndroidApp(viewModel)
            }
        }
    }
}

private enum class ModalOverlay {
    NONE, FULL_PLAYER, AUDIO_FX, LIQUID_GLASS, LISTEN_TOGETHER, SPOTIFY_IMPORT, GOOGLE_LOGIN, POSTER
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(160))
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
                )
                AuroraTab.PROFILE -> ProfileHubScreen(
                    state = state,
                    vm = vm,
                    onOpenLogin = { overlay = ModalOverlay.GOOGLE_LOGIN },
                    onOpenAudioFX = { overlay = ModalOverlay.AUDIO_FX },
                    onOpenLiquidSettings = { overlay = ModalOverlay.LIQUID_GLASS },
                    onOpenListenTogether = { overlay = ModalOverlay.LISTEN_TOGETHER },
                    onOpenPoster = { t ->
                        posterTrack = t
                        overlay = ModalOverlay.POSTER
                    },
                )
            }
        }

        DynamicIslandLyricsPill(
            visible = state.dynamicIslandLyricsEnabled && overlay == ModalOverlay.NONE,
            track = state.currentTrack,
            lyrics = state.lyrics,
            currentTimeSeconds = state.currentTimeSeconds,
            onClick = { overlay = ModalOverlay.FULL_PLAYER },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        AnimatedVisibility(
            visible = overlay == ModalOverlay.NONE,
            enter = fadeIn(tween(200)) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(tween(160)) + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                state.currentTrack?.let { current ->
                    val progress = (state.currentTimeSeconds / state.durationSeconds.coerceAtLeast(1.0)).toFloat()
                    FloatingLiquidMiniPlayer(
                        track = current,
                        isPlaying = state.isPlaying,
                        isLoading = state.isLoadingStream,
                        isLiked = state.likedTracks.any { it.id == current.id },
                        progress = progress,
                        config = state.liquidGlass,
                        onOpenFullPlayer = { overlay = ModalOverlay.FULL_PLAYER },
                        onToggleLike = { vm.toggleLike(current) },
                        onTogglePlay = { vm.togglePlayPause() },
                        onNext = { vm.nextTrack() },
                    )
                }
                FloatingLiquidGlassNavBar(
                    selectedTab = selectedTab,
                    config = state.liquidGlass,
                    onSelectTab = { selectedTab = it },
                )
            }
        }

        // Smooth Spring Sheet Presentation (matching iOS fullScreenCover / sheet motion!)
        AnimatedVisibility(
            visible = overlay != ModalOverlay.NONE,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(tween(220)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(220),
            ) + fadeOut(tween(180)),
        ) {
            when (if (overlay != ModalOverlay.NONE) overlay else lastVisibleOverlay) {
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
                ModalOverlay.AUDIO_FX -> AudioFXScreen(state, vm) { overlay = ModalOverlay.NONE }
                ModalOverlay.LIQUID_GLASS -> LiquidGlassSettingsScreen(state, vm) { overlay = ModalOverlay.NONE }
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
                ModalOverlay.NONE -> Unit
            }
        }
    }
}
