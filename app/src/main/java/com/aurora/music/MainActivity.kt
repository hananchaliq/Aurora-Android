package com.aurora.music

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraDynamicIslandBridge
import com.aurora.music.player.AuroraPlayerHolder
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.AddToPlaylistBottomSheet
import com.aurora.music.ui.components.AuroraTab
import com.aurora.music.ui.components.FloatingLiquidGlassDockHost
import com.aurora.music.ui.components.InAppDynamicIslandOverlay
import com.aurora.music.ui.components.LiquidLoupePhysics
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

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* Result handled gracefully by OS */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        AuroraPlayerHolder.ensureServiceStarted(this)
        requestNotificationsOnceOnAndroid13Plus()
        handleDeepLinkIntent(intent)

        setContent {
            AuroraTheme {
                AuroraAndroidApp(viewModel)
            }
        }
    }

    private fun requestNotificationsOnceOnAndroid13Plus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        val prefs = getSharedPreferences("aurora_perm_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_post_notifications", false)) return
        prefs.edit().putBoolean("asked_post_notifications", true).apply()
        runCatching {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme.equals("aurora-sync", ignoreCase = true) &&
            uri.host.equals("listen", ignoreCase = true)
        ) {
            val room = uri.getQueryParameter("room")
                ?: uri.pathSegments.lastOrNull()
                ?: return
            viewModel.handleDeepLinkListenRoom(room)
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by vm.uiState.collectAsState()
    val audioEnergy by vm.audioEnergy.collectAsState()
    var selectedTab by remember { mutableStateOf(AuroraTab.HOME) }
    var overlay by remember { mutableStateOf(ModalOverlay.NONE) }
    var lastVisibleOverlay by remember { mutableStateOf(ModalOverlay.FULL_PLAYER) }
    var posterTrack by remember { mutableStateOf<Track?>(null) }
    var hasOverlayPermission by remember {
        mutableStateOf(AuroraDynamicIslandBridge.canDrawSystemOverlay(context))
    }

    LaunchedEffect(state.pendingOpenListenTogether) {
        if (state.pendingOpenListenTogether) {
            overlay = ModalOverlay.LISTEN_TOGETHER
            vm.consumePendingListenSheetOpen()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = AuroraDynamicIslandBridge.canDrawSystemOverlay(context)
                vm.refreshDynamicIslandOverlayState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (overlay != ModalOverlay.NONE) {
        lastVisibleOverlay = overlay
    }

    // Real GPU Hardware RenderNode Backdrop Layer:
    // - API 31+ (Android 12+): stays live whenever dock is visible so Mini-Player & Nav Bar glass
    //   track every scroll frame natively at 60/90/120Hz with zero freeze/stutter!
    // - API 26–30: only records during active Loupe touch/drag to stay ultra-lightweight.
    val backdropLayer = rememberGraphicsLayer()
    val dockPhysics = remember { LiquidLoupePhysics(initialTabIndex = selectedTab.index) }
    val showDock = overlay == ModalOverlay.NONE || overlay == ModalOverlay.LIQUID_GLASS
    val shouldRecordBackdrop = showDock && (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ||
            dockPhysics.wantsLoupeRender ||
            state.liquidGlass.alwaysShowLens
    )
    val recordBackdropState = rememberUpdatedState(shouldRecordBackdrop)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg),
    ) {
        // Base Layer: records into hardware GraphicsLayer RenderNode for live glass backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (recordBackdropState.value) {
                        backdropLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(backdropLayer)
                    } else {
                        this@drawWithContent.drawContent()
                    }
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

        // Automatic In-App Dynamic Island fallback when SYSTEM_ALERT_WINDOW is not granted yet
        InAppDynamicIslandOverlay(
            visible = state.dynamicIslandEnabled && !hasOverlayPermission && overlay == ModalOverlay.NONE,
            track = state.currentTrack,
            isPlaying = state.isPlaying,
            currentTimeSeconds = state.currentTimeSeconds,
            durationSeconds = state.durationSeconds,
            audioEnergy = audioEnergy,
            onTogglePlay = { vm.togglePlayPause() },
            onNext = { vm.nextTrack() },
            onPrevious = { vm.previousTrack() },
            onOpenFullPlayer = { overlay = ModalOverlay.FULL_PLAYER },
        )

        // Unified Floating Liquid Glass Dock (live GPU glass on API 31+, on-demand Loupe at 0% idle cost!)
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
                physics = dockPhysics,
                audioEnergy = audioEnergy,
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

        // Global Action Toast Pill (Swipe Quick Actions, Playlist Adds, Batch Download Notices)
        AnimatedVisibility(
            visible = state.actionToastMessage != null,
            enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp),
        ) {
            val msg = state.actionToastMessage.orEmpty()
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AuroraColors.Elevated.copy(alpha = 0.96f))
                    .border(0.8.dp, AuroraColors.Cyan.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Global Quick "Tambah ke Playlist" Bottom Sheet (Accessible from any Track Row & Full Player)
        state.playlistPickerTrack?.let { pickerTrack ->
            AddToPlaylistBottomSheet(
                track = pickerTrack,
                playlists = state.localPlaylists,
                onSelectPlaylist = { plId -> vm.addTrackToLocalPlaylist(pickerTrack, plId) },
                onCreateAndAdd = { newTitle -> vm.createLocalPlaylist(newTitle, listOf(pickerTrack)) },
                onDismiss = { vm.dismissPlaylistPicker() },
            )
        }
    }
}
