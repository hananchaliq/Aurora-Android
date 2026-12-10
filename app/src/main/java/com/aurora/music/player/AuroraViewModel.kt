package com.aurora.music.player

import android.app.Application
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.aurora.music.AuroraApplication
import com.aurora.music.data.AuroraAvailableUpdate
import com.aurora.music.data.AuroraCloudSync
import com.aurora.music.data.AuroraUpdateChecker
import com.aurora.music.data.ListenTogetherManager
import com.aurora.music.data.LyricsAndSpotifyService
import com.aurora.music.data.OfflineAndStatsStore
import com.aurora.music.data.PersistedAuroraState
import com.aurora.music.data.RemoteSyncPayload
import com.aurora.music.data.SpotifyCatalogService
import com.aurora.music.data.SpotifyPreviewResult
import com.aurora.music.data.YTMusicAuthStore
import com.aurora.music.data.YTMusicClient
import com.aurora.music.media.DepthPosterRenderer
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.BatchDownloadState
import com.aurora.music.model.CollectionDetail
import com.aurora.music.model.HomeShelf
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.ListenRoomState
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.OfflineTrackRecord
import com.aurora.music.model.PlayHistoryEntry
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.QueueSource
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SearchResults
import com.aurora.music.model.SearchSource
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.SponsorBlockSegment
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import com.aurora.music.model.TrackPlayStat
import com.aurora.music.model.YTMusicSessionSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToLong

data class AuroraUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val smartInjectedTrackIds: Set<String> = emptySet(),
    val isPlaying: Boolean = false,
    val isLoadingStream: Boolean = false,
    val isSeeking: Boolean = false,
    val currentTimeSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val streamBadge: String = "AAC • AD-FREE",
    val playbackError: String? = null,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val quality: AudioQuality = AudioQuality.HIGH,
    val eqPreset: AudioEQPreset = AudioEQPreset.FLAT,
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val effectTemplate: AudioEffectTemplate = AudioEffectTemplate.ORIGINAL,
    val spatial8DEnabled: Boolean = false,
    val reverbWet: Float = 0f,
    val toneFilterMode: AudioToneFilterMode = AudioToneFilterMode.OFF,
    val moodPreset: PlaybackMoodPreset = PlaybackMoodPreset.NORMAL,
    val playbackRate: Float = 1.0f,
    val pitchShiftWithSpeed: Boolean = false,
    val crossfadeSeconds: Int = 2,
    val sponsorBlockEnabled: Boolean = true,
    val dynamicIslandEnabled: Boolean = true,
    val maxImageCacheMb: Int = AuroraApplication.DEFAULT_MAX_IMAGE_CACHE_MB,
    val maxOfflineMb: Int = 500,
    val autoSyncAccount: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val lyricsTimingOffsetSeconds: Float = 0f,
    val sleepTimerRemainingSeconds: Int? = null,
    val shuffleToastMessage: String? = null,
    val actionToastMessage: String? = null,
    val sponsorBlockNotice: String? = null,

    val lyrics: TrackLyrics? = null,
    val isLoadingLyrics: Boolean = false,
    val translateLang: LyricsTranslateLang = LyricsTranslateLang.OFF,
    val translatedLines: List<String>? = null,
    val isTranslatingLyrics: Boolean = false,

    val session: YTMusicSessionSummary = YTMusicSessionSummary(),
    val homeShelves: List<HomeShelf> = emptyList(),
    val isLoadingHome: Boolean = false,
    val selectedCollection: CollectionDetail? = null,
    val selectedLocalPlaylist: LocalPlaylist? = null,
    val playlistPickerTrack: Track? = null,
    val searchQuery: String = "",
    val searchFilter: SearchFilter = SearchFilter.SONGS,
    val searchSource: SearchSource = SearchSource.ALL,
    val searchResults: SearchResults = SearchResults(),
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,

    val ytHistory: List<Track> = emptyList(),
    val ytPlaylists: List<MusicCollectionItem> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val offlineTracks: List<OfflineTrackRecord> = emptyList(),
    val downloadingIds: Set<String> = emptySet(),
    val batchDownload: BatchDownloadState? = null,
    val history: List<PlayHistoryEntry> = emptyList(),
    val statsById: Map<String, TrackPlayStat> = emptyMap(),
    val streakDays: Int = 0,
    val listenedToday: Boolean = false,
    val totalMinutesListened: Int = 0,
    val isSyncingCloudVault: Boolean = false,
    val lastCloudSyncAt: Long? = null,

    val liquidGlass: LiquidGlassConfig = LiquidGlassConfig(),
    val listenRoom: ListenRoomState = ListenRoomState(),
    val pendingOpenListenTogether: Boolean = false,
    val pendingDeepLinkRoomCode: String? = null,
    val availableUpdate: AuroraAvailableUpdate? = null,
    val isCheckingUpdate: Boolean = false,
    val updateCheckNotice: String? = null,
    val spotifyPreview: SpotifyPreviewResult? = null,
    val spotifyStatus: String? = null,
    val isImportingSpotify: Boolean = false,
)

class AuroraViewModel(application: Application) : AndroidViewModel(application) {
    val authStore = YTMusicAuthStore(application)
    val ytClient = YTMusicClient(authStore)
    val lyricsSpotifyService = LyricsAndSpotifyService(ytClient.httpClient)
    val spotifyCatalog = SpotifyCatalogService(ytClient.httpClient)
    val updateChecker = AuroraUpdateChecker(application, ytClient.httpClient)
    val store = OfflineAndStatsStore(application)

    private val exoPlayer: ExoPlayer = AuroraPlayerHolder.getOrCreatePlayer(application)
    private var playerListener: Player.Listener? = null
    private var equalizer: Equalizer? = null
    private var attachedAudioSessionId: Int = AudioManager.AUDIO_SESSION_ID_GENERATE
    private var lastAttemptedEqSessionId: Int = AudioManager.AUDIO_SESSION_ID_GENERATE

    private val _uiState = MutableStateFlow(AuroraUiState())
    val uiState: StateFlow<AuroraUiState> = _uiState.asStateFlow()

    val audioEnergy: StateFlow<Float> = AuroraPlayerHolder.audioEnergy

    private var persisted: PersistedAuroraState = store.load()
    private var originalPlaylistOrder: List<Track> = emptyList()
    private var activeQueueSource: QueueSource = QueueSource.HOME
    private val recentlyPlayedSessionIds = LinkedHashSet<String>()
    private var sponsorSegments: List<SponsorBlockSegment> = emptyList()
    private val skippedSegments = mutableSetOf<String>()
    private var playGeneration = 0
    private var seekResumePlaying = false
    private var sleepTimerJob: Job? = null
    private var searchJob: Job? = null
    private var cloudSyncPushJob: Job? = null
    private var toastClearJob: Job? = null
    private var actionToastClearJob: Job? = null
    private var sponsorNoticeJob: Job? = null
    private var autoplayRadioJob: Job? = null
    private var crossfadeFadeInJob: Job? = null
    private var batchDownloadJob: Job? = null
    private var pendingFadeInOnReady = false
    private var isCrossfadeAttenuated = false
    private var vaultPlaylistId: String? = null
    private var isApplyingRemoteSync = false
    private var listenSyncNudgeMultiplier: Float = 1.0f
    private var lastHostTickerBroadcastMs: Long = 0L

    val listenTogether = ListenTogetherManager(ytClient.httpClient) { payload ->
        viewModelScope.launch { applyRemoteSync(payload) }
    }

    init {
        val restoredBands = if (persisted.eqBandsDb.size == 5) {
            persisted.eqBandsDb.map { it.coerceIn(-12f, 12f) }
        } else {
            AudioEQPreset.FLAT.bandsDb
        }
        val restoredReverb = persisted.reverbWet.coerceIn(0f, 0.85f)
        val restoredRate = persisted.playbackRate.coerceIn(0.65f, 1.5f)
        val restoredCrossfade = persisted.crossfadeSeconds.coerceIn(0, 8)
        val restoredLyricsOffset = persisted.lyricsTimingOffsetSeconds.coerceIn(-2.0f, 2.0f)
        val restoredCacheMb = persisted.maxImageCacheMb.coerceIn(32, 320)
        val restoredMaxOfflineMb = persisted.maxOfflineMb.let { if (it <= 0) 0 else it.coerceIn(200, 4000) }
        val today = store.todayKey()
        val effectiveDays = (persisted.activeDayKeys + listOfNotNull(
            persisted.lastStreakDate.takeIf(AuroraCloudSync::isValidDayKey),
        )).filter(AuroraCloudSync::isValidDayKey).distinct().sorted()
        val restoredStreak = AuroraCloudSync.computeStreakFromDayKeys(effectiveDays, today)
        val restoredListenedToday = persisted.lastStreakDate == today || effectiveDays.contains(today)

        _uiState.update {
            it.copy(
                session = authStore.getSummary(),
                likedTracks = persisted.likedTracks,
                localPlaylists = persisted.localPlaylists,
                offlineTracks = persisted.offlineTracks,
                history = persisted.history,
                statsById = persisted.statsById,
                streakDays = restoredStreak,
                listenedToday = restoredListenedToday,
                totalMinutesListened = (persisted.totalSecondsListened / 60.0).toInt(),
                autoSyncAccount = persisted.autoSyncAccount,
                liquidGlass = persisted.liquidGlass,
                quality = persisted.quality,
                eqPreset = persisted.eqPreset,
                eqBandsDb = restoredBands,
                effectTemplate = persisted.effectTemplate,
                spatial8DEnabled = persisted.spatial8DEnabled,
                reverbWet = restoredReverb,
                toneFilterMode = persisted.toneFilterMode,
                moodPreset = persisted.moodPreset,
                playbackRate = restoredRate,
                pitchShiftWithSpeed = persisted.pitchShiftWithSpeed,
                crossfadeSeconds = restoredCrossfade,
                sponsorBlockEnabled = persisted.sponsorBlockEnabled,
                dynamicIslandEnabled = persisted.dynamicIslandEnabled,
                maxImageCacheMb = restoredCacheMb,
                maxOfflineMb = restoredMaxOfflineMb,
                autoplayEnabled = persisted.autoplayEnabled,
                lyricsTimingOffsetSeconds = restoredLyricsOffset,
            )
        }

        AuroraDynamicIslandBridge.onTogglePlay = { togglePlayPause() }
        AuroraDynamicIslandBridge.onNext = { nextTrack() }
        AuroraDynamicIslandBridge.onPrevious = { previousTrack() }
        syncDynamicIslandBridge(updateService = true)

        applyRestoredAudioSettingsToEngine(
            spatial8D = persisted.spatial8DEnabled,
            reverbWet = restoredReverb,
            toneFilterMode = persisted.toneFilterMode,
        )
        applyPlaybackSpeedAndPitch()
        bindPlayerListener()
        initEqualizerSafe()
        startProgressTicker()
        viewModelScope.launch {
            listenTogether.state.collect { room ->
                if (!room.isActive && listenSyncNudgeMultiplier != 1.0f) {
                    listenSyncNudgeMultiplier = 1.0f
                    applyPlaybackSpeedAndPitch()
                }
                _uiState.update { it.copy(listenRoom = room) }
            }
        }
        viewModelScope.launch {
            DepthPosterRenderer.ensureAiSubjectModelRequested(application)
        }
        viewModelScope.launch {
            val found = updateChecker.checkForUpdate(force = false)
            if (found != null) {
                _uiState.update { it.copy(availableUpdate = found) }
            }
        }
        refreshHomeAndAccount()
    }

    @OptIn(UnstableApi::class)
    private fun applyRestoredAudioSettingsToEngine(
        spatial8D: Boolean,
        reverbWet: Float,
        toneFilterMode: AudioToneFilterMode,
    ) {
        AuroraPlayerHolder.spatialProcessor.updateDSP(
            spatial8D = spatial8D,
            reverb = reverbWet,
            toneFilter = toneFilterMode,
        )
    }

    private fun bindPlayerListener() {
        playerListener?.let { exoPlayer.removeListener(it) }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    initEqualizerSafe()
                    if (pendingFadeInOnReady) {
                        startCrossfadeFadeIn()
                    }
                } else {
                    AuroraPlayerHolder.resetAudioEnergy()
                    if (!exoPlayer.playWhenReady) {
                        resetCrossfadeVolume()
                    }
                }
                _uiState.update { it.copy(isPlaying = isPlaying) }
                syncDynamicIslandBridge(updateService = true)
                if (!isApplyingRemoteSync) {
                    listenTogether.broadcastIfHost(
                        track = _uiState.value.currentTrack,
                        currentTime = exoPlayer.currentPosition / 1000.0,
                        isPlaying = isPlaying,
                        force = true,
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val durSec = (exoPlayer.duration / 1000.0).takeIf { it > 0.0 }
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            durationSeconds = durSec ?: it.durationSeconds,
                        )
                    }
                    initEqualizerSafe()
                    if (exoPlayer.isPlaying && pendingFadeInOnReady) {
                        startCrossfadeFadeIn()
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    val st = _uiState.value
                    if (st.repeatMode == RepeatMode.ONE) {
                        if (st.crossfadeSeconds > 0) {
                            crossfadeFadeInJob?.cancel()
                            pendingFadeInOnReady = true
                            isCrossfadeAttenuated = true
                            exoPlayer.volume = 0.15f
                        } else {
                            resetCrossfadeVolume()
                        }
                        exoPlayer.seekTo(0)
                        exoPlayer.playWhenReady = true
                        if (exoPlayer.isPlaying && pendingFadeInOnReady) {
                            startCrossfadeFadeIn()
                        }
                    } else {
                        nextTrack(fromAutoAdvance = true)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                resetCrossfadeVolume()
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isPlaying = false,
                        playbackError = "Stream terhenti: ${error.localizedMessage ?: "Coba muat ulang."}",
                    )
                }
            }
        }
        playerListener = listener
        exoPlayer.addListener(listener)
    }

    private fun resetCrossfadeVolume() {
        crossfadeFadeInJob?.cancel()
        crossfadeFadeInJob = null
        pendingFadeInOnReady = false
        isCrossfadeAttenuated = false
        if (exoPlayer.volume != 1.0f) {
            exoPlayer.volume = 1.0f
        }
    }

    private fun startCrossfadeFadeIn() {
        crossfadeFadeInJob?.cancel()
        pendingFadeInOnReady = false
        isCrossfadeAttenuated = true
        exoPlayer.volume = 0.15f
        crossfadeFadeInJob = viewModelScope.launch {
            val steps = 14
            val stepDelayMs = 50L
            for (i in 1..steps) {
                delay(stepDelayMs)
                if (!exoPlayer.isPlaying) {
                    exoPlayer.volume = 1.0f
                    isCrossfadeAttenuated = false
                    return@launch
                }
                val t = i.toFloat() / steps.toFloat()
                exoPlayer.volume = 0.15f + 0.85f * t
            }
            exoPlayer.volume = 1.0f
            isCrossfadeAttenuated = false
        }
    }

    @OptIn(UnstableApi::class)
    private fun initEqualizerSafe() {
        val sessionId = exoPlayer.audioSessionId
        if (sessionId == AudioManager.AUDIO_SESSION_ID_GENERATE || sessionId <= 0) return
        if (equalizer != null && attachedAudioSessionId == sessionId) return
        if (lastAttemptedEqSessionId == sessionId) return
        lastAttemptedEqSessionId = sessionId
        runCatching { equalizer?.release() }
        equalizer = null
        attachedAudioSessionId = AudioManager.AUDIO_SESSION_ID_GENERATE
        runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
            attachedAudioSessionId = sessionId
            applyEqBands(_uiState.value.eqBandsDb)
        }
    }

    @OptIn(UnstableApi::class)
    private fun startProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                val st = _uiState.value
                val tickMs = if (st.isPlaying) 100L else 350L
                delay(tickMs)
                val latest = _uiState.value
                if (!latest.isSeeking && latest.currentTrack != null) {
                    val sid = exoPlayer.audioSessionId
                    if (sid != AudioManager.AUDIO_SESSION_ID_GENERATE &&
                        sid > 0 &&
                        sid != attachedAudioSessionId &&
                        sid != lastAttemptedEqSessionId
                    ) {
                        initEqualizerSafe()
                    }
                    val ct = (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
                    val dur = (exoPlayer.duration / 1000.0).takeIf { it > 0.0 } ?: latest.durationSeconds
                    _uiState.update { it.copy(currentTimeSeconds = ct, durationSeconds = dur) }
                    syncDynamicIslandBridge(updateService = false)

                    // SponsorBlock auto-skip
                    if (latest.sponsorBlockEnabled && sponsorSegments.isNotEmpty()) {
                        for (seg in sponsorSegments) {
                            val key = "${seg.startSeconds}-${seg.endSeconds}"
                            if (!skippedSegments.contains(key) && ct >= seg.startSeconds && ct < seg.endSeconds - 0.5) {
                                skippedSegments.add(key)
                                resetCrossfadeVolume()
                                exoPlayer.seekTo((seg.endSeconds * 1000.0).toLong())
                                showSponsorBlockNotice("Melewati segmen ${seg.category}")
                                break
                            }
                        }
                    }

                    // Smooth crossfade volume ramp over final crossfadeSeconds when next track / repeat / autoplay is active
                    if (latest.isPlaying && crossfadeFadeInJob?.isActive != true && !pendingFadeInOnReady) {
                        val hasNext = latest.currentIndex in 0 until (latest.queue.size - 1)
                        val canCrossfade = shouldCrossfadeOut(
                            crossfadeSeconds = latest.crossfadeSeconds,
                            hasNextInQueue = hasNext,
                            repeatMode = latest.repeatMode,
                            autoplayEnabled = latest.autoplayEnabled,
                            durationSeconds = dur,
                        )
                        val remaining = (dur - ct).coerceAtLeast(0.0)
                        if (canCrossfade && remaining <= latest.crossfadeSeconds.toDouble()) {
                            val targetVol = computeCrossfadeOutVolume(remaining, latest.crossfadeSeconds)
                            exoPlayer.volume = targetVol
                            isCrossfadeAttenuated = targetVol < 0.999f
                        } else if (isCrossfadeAttenuated) {
                            exoPlayer.volume = 1.0f
                            isCrossfadeAttenuated = false
                        }
                    }

                    // Listening streak accumulation + periodic host sync for Internet Listen Together
                    if (latest.isPlaying) {
                        accumulateListening(latest.currentTrack, tickMs / 1000.0)
                        if (latest.listenRoom.isActive && latest.listenRoom.isHost && !isApplyingRemoteSync) {
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastHostTickerBroadcastMs >= 3_000L) {
                                lastHostTickerBroadcastMs = nowMs
                                listenTogether.broadcastIfHost(latest.currentTrack, ct, true)
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshHomeAndAccount() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHome = true, session = authStore.getSummary()) }
            val shelves = ytClient.getHome()
            _uiState.update {
                it.copy(
                    homeShelves = shelves,
                    isLoadingHome = false,
                )
            }
            if (authStore.getSummary().isSignedIn) {
                val ytHist = ytClient.getHistory()
                val ytLiked = ytClient.getLiked()
                val ytPls = ytClient.getLibraryPlaylists()
                val mergedLiked = (ytLiked + persisted.likedTracks).distinctBy { it.id }
                persisted = persisted.copy(likedTracks = mergedLiked)
                store.save(persisted)
                _uiState.update {
                    it.copy(
                        ytHistory = ytHist,
                        ytPlaylists = ytPls,
                        likedTracks = mergedLiked,
                    )
                }
                syncCloudVaultInternal()
            }
        }
    }

    fun syncCloudVaultNow() {
        if (!authStore.getSummary().isSignedIn) return
        viewModelScope.launch { syncCloudVaultInternal() }
    }

    private fun scheduleCloudVaultPush() {
        if (!authStore.getSummary().isSignedIn || !_uiState.value.autoSyncAccount) return
        cloudSyncPushJob?.cancel()
        cloudSyncPushJob = viewModelScope.launch {
            delay(4_000L)
            syncCloudVaultInternal()
        }
    }

    private suspend fun syncCloudVaultInternal() {
        if (!authStore.getSummary().isSignedIn || _uiState.value.isSyncingCloudVault) return
        _uiState.update { it.copy(isSyncingCloudVault = true) }
        try {
            val (pid, rawBlob) = ytClient.readAuroraSyncVault()
            if (pid != null) vaultPlaylistId = pid
            if (!rawBlob.isNullOrBlank()) {
                AuroraCloudSync.decode(rawBlob)?.let { remote ->
                    val merged = AuroraCloudSync.merge(persisted, remote, store.todayKey())
                    persisted = merged
                    store.save(persisted)
                    val today = store.todayKey()
                    _uiState.update { st ->
                        val refreshedOpen = st.selectedLocalPlaylist?.let { open ->
                            val isUserPl = persisted.localPlaylists.any { it.id == open.id }
                            if (isUserPl) {
                                persisted.localPlaylists.firstOrNull { it.id == open.id }
                            } else if (persisted.deletedPlaylistIds.contains(open.id)) {
                                null
                            } else {
                                open
                            }
                        }
                        st.copy(
                            history = persisted.history,
                            localPlaylists = persisted.localPlaylists,
                            selectedLocalPlaylist = refreshedOpen,
                            statsById = persisted.statsById,
                            streakDays = persisted.streakDays.coerceAtLeast(0),
                            listenedToday = persisted.activeDayKeys.contains(today) || persisted.lastStreakDate == today,
                            totalMinutesListened = (persisted.totalSecondsListened / 60.0).toInt(),
                        )
                    }
                }
            }
            val payload = AuroraCloudSync.buildPayload(persisted)
            val encoded = AuroraCloudSync.encode(payload)
            val (ok, savedId) = ytClient.writeAuroraSyncVault(encoded, vaultPlaylistId)
            if (savedId != null) vaultPlaylistId = savedId
            if (ok) {
                _uiState.update { it.copy(lastCloudSyncAt = System.currentTimeMillis()) }
            }
        } finally {
            _uiState.update { it.copy(isSyncingCloudVault = false) }
        }
    }

    suspend fun searchTracksForPoster(query: String): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        return ytClient.search(trimmed, SearchFilter.SONGS).tracks
    }

    suspend fun searchTracksForPlaylist(query: String): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        return ytClient.search(trimmed, SearchFilter.SONGS).tracks
    }

    fun onGoogleLoginCookiesCaptured(cookieHeader: String, displayName: String?) {
        authStore.saveSession(cookieHeader, displayName)
        refreshHomeAndAccount()
    }

    fun signOutYouTubeMusic() {
        cloudSyncPushJob?.cancel()
        vaultPlaylistId = null
        authStore.signOut()
        _uiState.update {
            it.copy(
                session = YTMusicSessionSummary(),
                ytHistory = emptyList(),
                ytPlaylists = emptyList(),
                lastCloudSyncAt = null,
            )
        }
        refreshHomeAndAccount()
    }

    fun openCollection(item: MusicCollectionItem) {
        viewModelScope.launch {
            val detail = ytClient.getCollection(item.browseId, item)
            _uiState.update { it.copy(selectedCollection = detail) }
        }
    }

    fun closeCollection() {
        _uiState.update { it.copy(selectedCollection = null) }
    }

    fun openLocalPlaylist(playlist: LocalPlaylist) {
        _uiState.update { it.copy(selectedLocalPlaylist = playlist) }
    }

    fun closeLocalPlaylist() {
        _uiState.update { it.copy(selectedLocalPlaylist = null) }
    }

    fun updateSearch(
        query: String,
        filter: SearchFilter = _uiState.value.searchFilter,
        source: SearchSource = _uiState.value.searchSource,
    ) {
        _uiState.update { it.copy(searchQuery = query, searchFilter = filter, searchSource = source) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = SearchResults(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280)
            val trimmed = query.trim()
            _uiState.update { it.copy(isSearching = true) }
            val res = when (source) {
                SearchSource.YOUTUBE -> ytClient.search(trimmed, filter)
                SearchSource.SPOTIFY -> SearchResults(tracks = spotifyCatalog.searchCatalog(trimmed, limit = 24))
                SearchSource.ALL -> coroutineScope {
                    val ytDeferred = async { ytClient.search(trimmed, filter) }
                    val spDeferred = async {
                        if (filter == SearchFilter.SONGS) {
                            spotifyCatalog.searchCatalog(trimmed, limit = 14)
                        } else {
                            emptyList()
                        }
                    }
                    val ytRes = ytDeferred.await()
                    val spTracks = spDeferred.await()
                    val mergedTracks = interleaveDualSourceTracks(ytRes.tracks, spTracks)
                    SearchResults(tracks = mergedTracks, collections = ytRes.collections)
                }
            }
            _uiState.update { st ->
                val updatedRecent = if (res.tracks.isNotEmpty() || res.collections.isNotEmpty()) {
                    (listOf(trimmed) + st.recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) }).take(10)
                } else {
                    st.recentSearches
                }
                st.copy(searchResults = res, recentSearches = updatedRecent, isSearching = false)
            }
        }
    }

    private fun interleaveDualSourceTracks(ytTracks: List<Track>, spTracks: List<Track>): List<Track> {
        if (spTracks.isEmpty()) return ytTracks
        if (ytTracks.isEmpty()) return spTracks
        val out = ArrayList<Track>(ytTracks.size + spTracks.size)
        val seenKeys = HashSet<String>()
        fun normKey(t: Track): String {
            val cleanT = LyricsAndSpotifyService.cleanTrackTitle(t.title).lowercase().trim()
            val cleanA = LyricsAndSpotifyService.cleanArtistName(t.artist).lowercase().trim()
            return "$cleanT|$cleanA"
        }
        var yi = 0
        var si = 0
        // Interleave 2 YT Music + 1 Spotify while skipping exact title+artist duplicates
        while (yi < ytTracks.size || si < spTracks.size) {
            repeat(2) {
                if (yi < ytTracks.size) {
                    val t = ytTracks[yi++]
                    if (seenKeys.add(normKey(t))) out.add(t)
                }
            }
            if (si < spTracks.size) {
                val t = spTracks[si++]
                if (seenKeys.add(normKey(t))) out.add(t)
            }
        }
        return out
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun playTrack(track: Track, contextQueue: List<Track> = emptyList(), source: QueueSource = QueueSource.HOME) {
        val initialTrack = if (track.isSpotifyCatalog) {
            spotifyCatalog.getCachedResolvedTrack(track) ?: track
        } else {
            track
        }
        activeQueueSource = source
        recentlyPlayedSessionIds.add(initialTrack.id)
        if (recentlyPlayedSessionIds.size > 60) {
            recentlyPlayedSessionIds.remove(recentlyPlayedSessionIds.first())
        }

        val st = _uiState.value
        val mappedContext = contextQueue.map { item ->
            if (item.id == track.id) initialTrack else item
        }
        val fullList = if (mappedContext.any { it.id == initialTrack.id }) {
            mappedContext
        } else {
            (listOf(initialTrack) + mappedContext).distinctBy { it.id }
        }

        val nextQueue: List<Track> = if (source == QueueSource.SEARCH && (st.shuffleMode != ShuffleMode.OFF || contextQueue.size <= 1)) {
            originalPlaylistOrder = listOf(initialTrack)
            listOf(initialTrack)
        } else {
            originalPlaylistOrder = fullList
            if (st.shuffleMode != ShuffleMode.OFF && fullList.size > 1) {
                SmartQueueCurator.smartShuffleQueue(
                    tracks = fullList,
                    currentTrack = initialTrack,
                    ytMusicHistory = st.ytHistory,
                    likedTrackIDs = st.likedTracks.map { it.id }.toSet(),
                    recentlyPlayedSessionIDs = recentlyPlayedSessionIds,
                )
            } else {
                fullList
            }
        }

        val idx = nextQueue.indexOfFirst { it.id == initialTrack.id }.coerceAtLeast(0)
        _uiState.update {
            it.copy(
                currentTrack = initialTrack,
                queue = nextQueue,
                currentIndex = idx,
                smartInjectedTrackIds = emptySet(),
                currentTimeSeconds = 0.0,
                durationSeconds = initialTrack.durationSeconds,
                playbackError = null,
                translateLang = LyricsTranslateLang.OFF,
                translatedLines = null,
            )
        }

        autoplayRadioJob?.cancel()
        loadAndStartTrack(initialTrack, forceRefresh = false)

        if (!initialTrack.isSpotifyCatalog && (
                st.shuffleMode == ShuffleMode.SMART ||
                    (st.autoplayEnabled && ((source == QueueSource.SEARCH && st.shuffleMode != ShuffleMode.OFF) || nextQueue.size <= 2))
                )
        ) {
            hydrateSmartQueueTail(initialTrack, source)
        }
    }

    private fun hydrateSmartQueueTail(seed: Track, source: QueueSource) {
        viewModelScope.launch {
            val radio = ytClient.getNext(seed.id, seed.playlistId)
            val st = _uiState.value
            if (st.currentTrack?.id != seed.id) return@launch
            val curated = SmartQueueCurator.curateNextTracks(
                SmartQueueCurator.CurateContext(
                    seed = seed,
                    radioCandidates = radio,
                    ytMusicHistory = st.ytHistory,
                    likedTrackIDs = st.likedTracks.map { it.id }.toSet(),
                    localRecent = st.history.map { it.track },
                    recentlyPlayedSessionIDs = recentlyPlayedSessionIds,
                ),
                limit = 24,
            )
            if (curated.isEmpty()) return@launch

            if (source == QueueSource.SEARCH || originalPlaylistOrder.size <= 1) {
                _uiState.update {
                    it.copy(
                        queue = listOf(seed) + curated,
                        currentIndex = 0,
                        smartInjectedTrackIds = curated.map { c -> c.id }.toSet(),
                    )
                }
            } else if (st.shuffleMode == ShuffleMode.SMART) {
                val head = st.queue.take(st.currentIndex + 1)
                val tail = st.queue.drop(st.currentIndex + 1)
                val interleaved = SmartQueueCurator.interleaveSmartRecommendations(tail, curated, every = 2)
                _uiState.update {
                    it.copy(
                        queue = head + interleaved.tracks,
                        smartInjectedTrackIds = interleaved.injectedIDs,
                    )
                }
            } else if (st.queue.size <= 2) {
                val existing = st.queue.map { it.id }.toSet()
                val extras = curated.filter { !existing.contains(it.id) }
                _uiState.update { it.copy(queue = it.queue + extras) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun loadAndStartTrack(
        track: Track,
        forceRefresh: Boolean,
        initialSeekMs: Long? = null,
        fadeInFromCrossfade: Boolean = false,
        autoPlay: Boolean = true,
    ) {
        val gen = ++playGeneration
        sponsorSegments = emptyList()
        skippedSegments.clear()
        if (fadeInFromCrossfade && _uiState.value.crossfadeSeconds > 0) {
            crossfadeFadeInJob?.cancel()
            pendingFadeInOnReady = true
            isCrossfadeAttenuated = true
            exoPlayer.volume = 0.15f
        } else {
            resetCrossfadeVolume()
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStream = true, playbackError = null, isLoadingLyrics = true, lyrics = null) }

            val resolvedTrack = if (track.isSpotifyCatalog) {
                val matched = spotifyCatalog.resolveToYouTubeTrack(track, ytClient)
                if (gen != playGeneration) return@launch
                if (matched == null) {
                    resetCrossfadeVolume()
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            isLoadingLyrics = false,
                            isPlaying = false,
                            playbackError = "Tidak menemukan audio streaming untuk lagu Spotify ini.",
                        )
                    }
                    return@launch
                }
                // Replace placeholder Spotify ID in active queue & currentTrack with real playable YT track
                recentlyPlayedSessionIds.add(matched.id)
                originalPlaylistOrder = originalPlaylistOrder.map { if (it.id == track.id) matched else it }
                _uiState.update { st ->
                    val updatedQueue = st.queue.map { if (it.id == track.id) matched else it }
                    st.copy(
                        currentTrack = matched,
                        queue = updatedQueue,
                        durationSeconds = if (matched.durationSeconds > 1.0) matched.durationSeconds else st.durationSeconds,
                    )
                }
                val stNow = _uiState.value
                if (stNow.shuffleMode == ShuffleMode.SMART || (stNow.autoplayEnabled && stNow.queue.size <= 2)) {
                    hydrateSmartQueueTail(matched, activeQueueSource)
                }
                matched
            } else {
                track
            }

            recordHistory(resolvedTrack)
            if (!isApplyingRemoteSync) {
                listenTogether.broadcastIfHost(
                    track = resolvedTrack,
                    currentTime = (initialSeekMs ?: 0L) / 1000.0,
                    isPlaying = autoPlay,
                    force = true,
                )
            }

            // Fetch 3-tier lyrics (LRCLIB strict -> LRCLIB relaxed -> YT Music native) + SponsorBlock in parallel
            launch {
                val fetchedLyrics = lyricsSpotifyService.fetchLyrics(
                    title = resolvedTrack.title,
                    artist = resolvedTrack.artist,
                    durationSeconds = resolvedTrack.durationSeconds,
                    ytNativeFallback = { ytClient.fetchNativeLyrics(resolvedTrack.id) },
                )
                val segments = lyricsSpotifyService.fetchSponsorBlock(resolvedTrack.id)
                if (gen == playGeneration) {
                    sponsorSegments = segments
                    _uiState.update { it.copy(lyrics = fetchedLyrics, isLoadingLyrics = false) }
                }
            }
            syncDynamicIslandBridge(updateService = true)

            try {
                val offlineRecord = _uiState.value.offlineTracks.firstOrNull { it.id == resolvedTrack.id && File(it.localPath).exists() }
                val metadata = MediaMetadata.Builder()
                    .setTitle(resolvedTrack.title)
                    .setArtist(resolvedTrack.artist)
                    .setAlbumTitle(resolvedTrack.album ?: "Aurora Music")
                    .setArtworkUri(Uri.parse(resolvedTrack.upgradedArtworkUrl()))
                    .build()

                if (offlineRecord != null) {
                    val item = MediaItem.Builder()
                        .setUri(Uri.fromFile(File(offlineRecord.localPath)))
                        .setMediaMetadata(metadata)
                        .build()
                    exoPlayer.setMediaItem(item)
                    val offlineCodec = if (offlineRecord.localPath.endsWith(".webm", ignoreCase = true)) "OFFLINE OPUS" else "OFFLINE M4A"
                    _uiState.update { it.copy(streamBadge = "$offlineCodec • AD-FREE") }
                } else {
                    val stream = ytClient.resolveAudioStream(resolvedTrack.id, _uiState.value.quality, forceRefresh)
                    if (gen != playGeneration) return@launch
                    val dataSourceFactory = OkHttpDataSource.Factory(ytClient.httpClient)
                        .setUserAgent(stream.userAgent)
                    val item = MediaItem.Builder()
                        .setUri(stream.streamUrl)
                        .setMediaMetadata(metadata)
                        .build()
                    val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                    exoPlayer.setMediaSource(source)
                    _uiState.update {
                        it.copy(
                            streamBadge = stream.badge,
                            durationSeconds = stream.durationSeconds ?: resolvedTrack.durationSeconds,
                        )
                    }
                }

                applyPlaybackSpeedAndPitch()
                if (initialSeekMs != null && initialSeekMs > 0L) {
                    exoPlayer.seekTo(initialSeekMs)
                }
                exoPlayer.prepare()
                exoPlayer.playWhenReady = autoPlay
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (gen == playGeneration) {
                    resetCrossfadeVolume()
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            isPlaying = false,
                            playbackError = e.message ?: "Gagal memuat stream audio.",
                        )
                    }
                }
            }
        }
    }

    fun togglePlayPause() {
        val track = _uiState.value.currentTrack
        if (track == null) {
            val first = _uiState.value.homeShelves.flatMap { it.tracks }.firstOrNull()
            if (first != null) playTrack(first, _uiState.value.homeShelves.flatMap { it.tracks }, QueueSource.HOME)
            return
        }
        if (exoPlayer.isPlaying) {
            resetCrossfadeVolume()
            exoPlayer.pause()
        } else {
            if (!pendingFadeInOnReady) {
                resetCrossfadeVolume()
            }
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                loadAndStartTrack(track, forceRefresh = true)
            } else {
                exoPlayer.play()
            }
        }
    }

    fun retryCurrentStream() {
        autoplayRadioJob?.cancel()
        resetCrossfadeVolume()
        _uiState.value.currentTrack?.let { loadAndStartTrack(it, forceRefresh = true) }
    }

    fun beginSeek(previewSeconds: Double) {
        resetCrossfadeVolume()
        if (!_uiState.value.isSeeking) {
            seekResumePlaying = exoPlayer.isPlaying || _uiState.value.isPlaying
        }
        _uiState.update {
            it.copy(
                isSeeking = true,
                currentTimeSeconds = previewSeconds.coerceIn(0.0, it.durationSeconds.coerceAtLeast(1.0)),
            )
        }
    }

    fun commitSeek(targetSeconds: Double) {
        resetCrossfadeVolume()
        val dur = _uiState.value.durationSeconds.coerceAtLeast(1.0)
        val clamped = targetSeconds.coerceIn(0.0, (dur - 0.25).coerceAtLeast(0.0))
        val shouldResume = seekResumePlaying || _uiState.value.isPlaying || exoPlayer.playWhenReady
        seekResumePlaying = false
        _uiState.update { it.copy(isSeeking = false, currentTimeSeconds = clamped) }
        exoPlayer.seekTo((clamped * 1000.0).toLong())
        if (shouldResume) {
            exoPlayer.playWhenReady = true
            if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                exoPlayer.play()
            }
        }
        listenTogether.broadcastIfHost(_uiState.value.currentTrack, clamped, shouldResume, force = true)
    }

    fun cancelSeek() {
        resetCrossfadeVolume()
        seekResumePlaying = false
        _uiState.update { it.copy(isSeeking = false) }
    }

    /**
     * Immediately jumps to [targetSeconds] and starts/resumes playback — used by
     * interactive synced karaoke lyrics and chord lines.
     */
    fun seekAndPlay(targetSeconds: Double) {
        val track = _uiState.value.currentTrack ?: return
        resetCrossfadeVolume()
        val dur = _uiState.value.durationSeconds.coerceAtLeast(1.0)
        val clamped = targetSeconds.coerceIn(0.0, (dur - 0.25).coerceAtLeast(0.0))
        val targetMs = (clamped * 1000.0).toLong()
        seekResumePlaying = false
        _uiState.update { it.copy(isSeeking = false, currentTimeSeconds = clamped) }
        if (exoPlayer.playbackState == Player.STATE_IDLE) {
            loadAndStartTrack(track, forceRefresh = false, initialSeekMs = targetMs)
            return
        }
        exoPlayer.seekTo(targetMs)
        exoPlayer.playWhenReady = true
        exoPlayer.play()
        listenTogether.broadcastIfHost(track, clamped, true, force = true)
    }

    fun nextTrack(fromAutoAdvance: Boolean = false) {
        val st = _uiState.value
        if (st.queue.isEmpty()) return
        if (!fromAutoAdvance) {
            autoplayRadioJob?.cancel()
            resetCrossfadeVolume()
        }
        var nextIdx = st.currentIndex + 1
        if (nextIdx >= st.queue.size) {
            if (st.repeatMode == RepeatMode.ALL) {
                nextIdx = 0
            } else if (!fromAutoAdvance) {
                nextIdx = 0
            } else if (st.autoplayEnabled) {
                val seed = st.currentTrack
                if (seed != null) {
                    continueWithAutoplayRadio(seed)
                    return
                }
                resetCrossfadeVolume()
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                return
            } else {
                resetCrossfadeVolume()
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                return
            }
        }
        val target = st.queue[nextIdx]
        _uiState.update {
            it.copy(
                currentTrack = target,
                currentIndex = nextIdx,
                currentTimeSeconds = 0.0,
                durationSeconds = target.durationSeconds,
                translateLang = LyricsTranslateLang.OFF,
                translatedLines = null,
            )
        }
        loadAndStartTrack(
            track = target,
            forceRefresh = false,
            fadeInFromCrossfade = fromAutoAdvance && st.crossfadeSeconds > 0,
        )
    }

    private fun continueWithAutoplayRadio(seed: Track) {
        val expectedGen = playGeneration
        autoplayRadioJob?.cancel()
        autoplayRadioJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStream = true) }
            val radio = ytClient.getNext(seed.id, seed.playlistId)
            if (expectedGen != playGeneration) return@launch
            val st = _uiState.value
            if (!st.autoplayEnabled || st.currentTrack?.id != seed.id) {
                resetCrossfadeVolume()
                if (!st.autoplayEnabled) {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }
                _uiState.update { it.copy(isLoadingStream = false) }
                return@launch
            }
            val existingIds = st.queue.map { it.id }.toSet()
            val curated = SmartQueueCurator.curateNextTracks(
                SmartQueueCurator.CurateContext(
                    seed = seed,
                    radioCandidates = radio,
                    ytMusicHistory = st.ytHistory,
                    likedTrackIDs = st.likedTracks.map { it.id }.toSet(),
                    localRecent = st.history.map { it.track },
                    recentlyPlayedSessionIDs = recentlyPlayedSessionIds,
                ),
                limit = 20,
            ).filterNot { existingIds.contains(it.id) }

            if (curated.isEmpty()) {
                resetCrossfadeVolume()
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
                _uiState.update { it.copy(isLoadingStream = false, isPlaying = false) }
                return@launch
            }

            val nextIdx = st.queue.size
            val nextTarget = curated.first()
            _uiState.update {
                it.copy(
                    currentTrack = nextTarget,
                    queue = it.queue + curated,
                    currentIndex = nextIdx,
                    smartInjectedTrackIds = it.smartInjectedTrackIds + curated.map { c -> c.id },
                    currentTimeSeconds = 0.0,
                    durationSeconds = nextTarget.durationSeconds,
                    translateLang = LyricsTranslateLang.OFF,
                    translatedLines = null,
                )
            }
            loadAndStartTrack(
                track = nextTarget,
                forceRefresh = false,
                fadeInFromCrossfade = st.crossfadeSeconds > 0,
            )
        }
    }

    fun previousTrack() {
        autoplayRadioJob?.cancel()
        resetCrossfadeVolume()
        if (_uiState.value.currentTimeSeconds > 3.5) {
            commitSeek(0.0)
            return
        }
        val st = _uiState.value
        if (st.queue.isEmpty()) return
        val prevIdx = if (st.currentIndex > 0) st.currentIndex - 1 else (st.queue.size - 1)
        val target = st.queue[prevIdx]
        _uiState.update {
            it.copy(
                currentTrack = target,
                currentIndex = prevIdx,
                currentTimeSeconds = 0.0,
                durationSeconds = target.durationSeconds,
                translateLang = LyricsTranslateLang.OFF,
                translatedLines = null,
            )
        }
        loadAndStartTrack(target, forceRefresh = false)
    }

    fun jumpToQueueIndex(index: Int) {
        autoplayRadioJob?.cancel()
        resetCrossfadeVolume()
        val st = _uiState.value
        val target = st.queue.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                currentTrack = target,
                currentIndex = index,
                currentTimeSeconds = 0.0,
                durationSeconds = target.durationSeconds,
                translateLang = LyricsTranslateLang.OFF,
                translatedLines = null,
            )
        }
        loadAndStartTrack(target, forceRefresh = false)
    }

    fun showActionToast(message: String) {
        actionToastClearJob?.cancel()
        _uiState.update { it.copy(actionToastMessage = message) }
        actionToastClearJob = viewModelScope.launch {
            delay(2_200L)
            _uiState.update { it.copy(actionToastMessage = null) }
        }
    }

    private fun showShuffleToast(message: String) {
        toastClearJob?.cancel()
        _uiState.update { it.copy(shuffleToastMessage = message) }
        toastClearJob = viewModelScope.launch {
            delay(2_200L)
            _uiState.update { it.copy(shuffleToastMessage = null) }
        }
    }

    private fun showSponsorBlockNotice(message: String) {
        sponsorNoticeJob?.cancel()
        _uiState.update { it.copy(sponsorBlockNotice = message) }
        sponsorNoticeJob = viewModelScope.launch {
            delay(2_400L)
            _uiState.update { it.copy(sponsorBlockNotice = null) }
        }
    }

    fun cycleShuffleMode() {
        val st = _uiState.value
        val next = when (st.shuffleMode) {
            ShuffleMode.OFF -> ShuffleMode.STANDARD
            ShuffleMode.STANDARD -> ShuffleMode.SMART
            ShuffleMode.SMART -> ShuffleMode.OFF
        }
        val toastText = when (next) {
            ShuffleMode.OFF -> "Urut Asli"
            ShuffleMode.STANDARD -> "Acak Aktif"
            ShuffleMode.SMART -> "Acak Pintar ✨ Aktif"
        }
        showShuffleToast(toastText)
        val current = st.currentTrack
        if (current == null || originalPlaylistOrder.isEmpty()) {
            _uiState.update { it.copy(shuffleMode = next) }
            return
        }

        when (next) {
            ShuffleMode.OFF -> {
                val restored = originalPlaylistOrder
                val idx = restored.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
                _uiState.update {
                    it.copy(shuffleMode = next, queue = restored, currentIndex = idx, smartInjectedTrackIds = emptySet())
                }
            }
            ShuffleMode.STANDARD -> {
                if (activeQueueSource == QueueSource.SEARCH) {
                    _uiState.update { it.copy(shuffleMode = next) }
                    hydrateSmartQueueTail(current, QueueSource.SEARCH)
                } else {
                    val shuffled = SmartQueueCurator.smartShuffleQueue(
                        originalPlaylistOrder, current, st.ytHistory,
                        st.likedTracks.map { it.id }.toSet(), recentlyPlayedSessionIds,
                    )
                    _uiState.update {
                        it.copy(shuffleMode = next, queue = shuffled, currentIndex = 0, smartInjectedTrackIds = emptySet())
                    }
                }
            }
            ShuffleMode.SMART -> {
                val shuffled = SmartQueueCurator.smartShuffleQueue(
                    originalPlaylistOrder, current, st.ytHistory,
                    st.likedTracks.map { it.id }.toSet(), recentlyPlayedSessionIds,
                )
                _uiState.update { it.copy(shuffleMode = next, queue = shuffled, currentIndex = 0) }
                hydrateSmartQueueTail(current, activeQueueSource)
            }
        }
    }

    fun cycleRepeatMode() {
        _uiState.update {
            val next = when (it.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            it.copy(repeatMode = next)
        }
    }

    fun setLyricsTranslation(lang: LyricsTranslateLang) {
        if (lang == LyricsTranslateLang.OFF) {
            _uiState.update { it.copy(translateLang = lang, translatedLines = null, isTranslatingLyrics = false) }
            return
        }
        val lines = _uiState.value.lyrics?.lines?.map { it.text } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(translateLang = lang, isTranslatingLyrics = true) }
            val translated = lyricsSpotifyService.translateLyrics(lines, lang)
            _uiState.update { it.copy(translatedLines = translated, isTranslatingLyrics = false) }
        }
    }

    fun setEqPreset(preset: AudioEQPreset) {
        _uiState.update { it.copy(eqPreset = preset, eqBandsDb = preset.bandsDb) }
        persisted = persisted.copy(eqPreset = preset, eqBandsDb = preset.bandsDb)
        store.save(persisted)
        initEqualizerSafe()
        applyEqBands(preset.bandsDb)
    }

    fun setEqBand(index: Int, db: Float) {
        val next = _uiState.value.eqBandsDb.toMutableList()
        if (index in next.indices) next[index] = db.coerceIn(-12f, 12f)
        val immutableNext = next.toList()
        _uiState.update { it.copy(eqPreset = AudioEQPreset.CUSTOM, eqBandsDb = immutableNext) }
        persisted = persisted.copy(eqPreset = AudioEQPreset.CUSTOM, eqBandsDb = immutableNext)
        store.save(persisted)
        initEqualizerSafe()
        applyEqBands(immutableNext)
    }

    private fun applyEqBands(bandsDb: List<Float>) {
        val eq = equalizer ?: return
        runCatching {
            val num = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            for (i in 0 until minOf(num, bandsDb.size)) {
                val millibels = (bandsDb[i] * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                eq.setBandLevel(i.toShort(), millibels)
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun applyEffectTemplate(template: AudioEffectTemplate) {
        AuroraPlayerHolder.spatialProcessor.updateDSP(
            spatial8D = template.spatial8D,
            reverb = template.reverbWet,
            toneFilter = template.toneFilter,
        )
        _uiState.update {
            it.copy(
                effectTemplate = template,
                eqPreset = template.eqPreset,
                eqBandsDb = template.bandsDb,
                playbackRate = template.playbackRate,
                pitchShiftWithSpeed = template.pitchShift,
                spatial8DEnabled = template.spatial8D,
                reverbWet = template.reverbWet,
                toneFilterMode = template.toneFilter,
            )
        }
        persisted = persisted.copy(
            effectTemplate = template,
            eqPreset = template.eqPreset,
            eqBandsDb = template.bandsDb,
            playbackRate = template.playbackRate,
            pitchShiftWithSpeed = template.pitchShift,
            spatial8DEnabled = template.spatial8D,
            reverbWet = template.reverbWet,
            toneFilterMode = template.toneFilter,
        )
        store.save(persisted)
        initEqualizerSafe()
        applyEqBands(template.bandsDb)
        applyPlaybackSpeedAndPitch()
    }

    @OptIn(UnstableApi::class)
    fun setSpatial8D(enabled: Boolean) {
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(enabled, st.reverbWet, st.toneFilterMode)
        persisted = persisted.copy(spatial8DEnabled = enabled)
        store.save(persisted)
        _uiState.update { it.copy(spatial8DEnabled = enabled) }
    }

    @OptIn(UnstableApi::class)
    fun setReverbWet(wet: Float) {
        val clamped = wet.coerceIn(0f, 0.85f)
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(st.spatial8DEnabled, clamped, st.toneFilterMode)
        persisted = persisted.copy(reverbWet = clamped)
        store.save(persisted)
        _uiState.update { it.copy(reverbWet = clamped) }
    }

    @OptIn(UnstableApi::class)
    fun setToneFilterMode(mode: AudioToneFilterMode) {
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(st.spatial8DEnabled, st.reverbWet, mode)
        persisted = persisted.copy(toneFilterMode = mode)
        store.save(persisted)
        _uiState.update { it.copy(toneFilterMode = mode) }
    }

    fun setMoodPreset(mood: PlaybackMoodPreset) {
        persisted = persisted.copy(
            moodPreset = mood,
            playbackRate = mood.rate,
            pitchShiftWithSpeed = mood.pitchShift,
        )
        store.save(persisted)
        _uiState.update {
            it.copy(moodPreset = mood, playbackRate = mood.rate, pitchShiftWithSpeed = mood.pitchShift)
        }
        applyPlaybackSpeedAndPitch()
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.65f, 1.5f)
        persisted = persisted.copy(playbackRate = clamped)
        store.save(persisted)
        _uiState.update { it.copy(playbackRate = clamped) }
        applyPlaybackSpeedAndPitch()
    }

    fun setPitchShift(enabled: Boolean) {
        persisted = persisted.copy(pitchShiftWithSpeed = enabled)
        store.save(persisted)
        _uiState.update { it.copy(pitchShiftWithSpeed = enabled) }
        applyPlaybackSpeedAndPitch()
    }

    private fun applyPlaybackSpeedAndPitch() {
        val st = _uiState.value
        val effectiveSpeed = (st.playbackRate * listenSyncNudgeMultiplier).coerceIn(0.50f, 2.0f)
        val pitch = if (st.pitchShiftWithSpeed) st.playbackRate else 1.0f
        exoPlayer.playbackParameters = PlaybackParameters(effectiveSpeed, pitch)
    }

    fun setCrossfadeSeconds(sec: Int) {
        val clamped = sec.coerceIn(0, 8)
        if (clamped == 0) {
            resetCrossfadeVolume()
        }
        persisted = persisted.copy(crossfadeSeconds = clamped)
        store.save(persisted)
        _uiState.update { it.copy(crossfadeSeconds = clamped) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        persisted = persisted.copy(sponsorBlockEnabled = enabled)
        store.save(persisted)
        _uiState.update { it.copy(sponsorBlockEnabled = enabled) }
    }

    fun setDynamicIslandEnabled(enabled: Boolean) {
        persisted = persisted.copy(dynamicIslandEnabled = enabled)
        store.save(persisted)
        _uiState.update { it.copy(dynamicIslandEnabled = enabled) }
        syncDynamicIslandBridge(updateService = true)
    }

    fun refreshDynamicIslandOverlayState() {
        syncDynamicIslandBridge(updateService = true)
    }

    fun setMaxImageCacheMb(limitMb: Int) {
        val clamped = limitMb.coerceIn(32, 320)
        persisted = persisted.copy(maxImageCacheMb = clamped)
        store.save(persisted)
        _uiState.update { it.copy(maxImageCacheMb = clamped) }
        AuroraApplication.updateDiskCacheLimitMb(getApplication(), clamped)
    }

    fun setMaxOfflineMb(limitMb: Int) {
        val normalized = if (limitMb <= 0) 0 else limitMb.coerceIn(200, 4000)
        val (kept, evictedCount) = store.enforceOfflineStorageLimit(persisted.offlineTracks, normalized)
        persisted = persisted.copy(maxOfflineMb = normalized, offlineTracks = kept)
        store.save(persisted)
        _uiState.update { it.copy(maxOfflineMb = normalized, offlineTracks = kept) }
        if (evictedCount > 0) {
            showActionToast("$evictedCount lagu offline terlama dibersihkan sesuai batas ${normalized} MB")
        }
    }

    fun checkUpdateNow() {
        if (_uiState.value.isCheckingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateCheckNotice = null) }
            val found = updateChecker.checkForUpdate(force = true)
            _uiState.update {
                it.copy(
                    isCheckingUpdate = false,
                    availableUpdate = found,
                    updateCheckNotice = if (found != null) {
                        "Aurora v${found.version} siap diunduh!"
                    } else {
                        "Aurora sudah menggunakan versi terbaru."
                    },
                )
            }
        }
    }

    fun dismissAvailableUpdate() {
        val current = _uiState.value.availableUpdate ?: return
        updateChecker.dismissUpdate(current.version)
        _uiState.update { it.copy(availableUpdate = null) }
    }

    private fun syncDynamicIslandBridge(updateService: Boolean) {
        val st = _uiState.value
        AuroraDynamicIslandBridge.update(
            enabled = st.dynamicIslandEnabled,
            track = st.currentTrack,
            isPlaying = st.isPlaying,
            currentTimeSeconds = st.currentTimeSeconds,
            durationSeconds = st.durationSeconds,
        )
        if (updateService) {
            AuroraDynamicIslandBridge.syncServiceState(getApplication())
        }
    }

    fun setAutoSyncAccount(enabled: Boolean) {
        persisted = persisted.copy(autoSyncAccount = enabled)
        store.save(persisted)
        _uiState.update { it.copy(autoSyncAccount = enabled) }
        if (enabled && authStore.getSummary().isSignedIn) {
            syncCloudVaultNow()
        }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        persisted = persisted.copy(autoplayEnabled = enabled)
        store.save(persisted)
        _uiState.update { it.copy(autoplayEnabled = enabled) }
    }

    fun setLyricsTimingOffset(offsetSeconds: Float) {
        val clamped = offsetSeconds.coerceIn(-2.0f, 2.0f)
        persisted = persisted.copy(lyricsTimingOffsetSeconds = clamped)
        store.save(persisted)
        _uiState.update { it.copy(lyricsTimingOffsetSeconds = clamped) }
    }

    fun enqueueNext(track: Track) {
        val st = _uiState.value
        if (st.currentTrack == null) {
            playTrack(track, listOf(track), QueueSource.HOME)
            showActionToast("Memutar \"${track.title}\"")
            return
        }
        val mutable = st.queue.toMutableList()
        val insertAt = (st.currentIndex + 1).coerceIn(0, mutable.size)
        mutable.add(insertAt, track)
        _uiState.update { it.copy(queue = mutable) }
        showActionToast("Putar Berikutnya: ${track.title}")
    }

    fun appendToQueue(track: Track) {
        val st = _uiState.value
        if (st.currentTrack == null) {
            playTrack(track, listOf(track), QueueSource.HOME)
            return
        }
        _uiState.update { it.copy(queue = it.queue + track) }
        showActionToast("Ditambahkan ke antrean")
    }

    fun playShuffled(tracks: List<Track>, source: QueueSource = QueueSource.LIBRARY) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        _uiState.update { it.copy(shuffleMode = ShuffleMode.STANDARD) }
        playTrack(shuffled.first(), shuffled, source)
    }

    fun openPlaylistPicker(track: Track) {
        _uiState.update { it.copy(playlistPickerTrack = track) }
    }

    fun dismissPlaylistPicker() {
        _uiState.update { it.copy(playlistPickerTrack = null) }
    }

    fun addTrackToLocalPlaylist(track: Track, playlistId: String) {
        val now = System.currentTimeMillis()
        var targetName: String? = null
        var added = false
        val next = persisted.localPlaylists.map { pl ->
            if (pl.id == playlistId) {
                targetName = pl.title
                if (pl.tracks.none { it.id == track.id }) {
                    added = true
                    pl.copy(tracks = pl.tracks + track, updatedAt = now)
                } else {
                    pl
                }
            } else {
                pl
            }
        }
        // Clear track tombstone when re-added so cross-OS sync preserves the re-added track
        val updatedRemoved = persisted.removedPlaylistTracks.toMutableMap()
        updatedRemoved[playlistId]?.let { existingRemoved ->
            val filtered = existingRemoved.filterNot { it == track.id }
            if (filtered.isEmpty()) updatedRemoved.remove(playlistId) else updatedRemoved[playlistId] = filtered
        }

        persisted = persisted.copy(
            localPlaylists = next,
            removedPlaylistTracks = updatedRemoved,
        )
        store.save(persisted)
        _uiState.update { st ->
            val refreshedOpen = st.selectedLocalPlaylist?.let { open ->
                next.firstOrNull { it.id == open.id } ?: open
            }
            st.copy(localPlaylists = next, selectedLocalPlaylist = refreshedOpen)
        }
        targetName?.let { name ->
            showActionToast(if (added) "Ditambahkan ke \"$name\"" else "Sudah ada di \"$name\"")
        }
        scheduleCloudVaultPush()
    }

    fun removeTrackFromLocalPlaylist(playlistId: String, trackId: String) {
        val now = System.currentTimeMillis()
        val next = persisted.localPlaylists.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(
                    tracks = pl.tracks.filterNot { it.id == trackId },
                    updatedAt = now,
                )
            } else {
                pl
            }
        }
        val updatedRemoved = persisted.removedPlaylistTracks.toMutableMap()
        val existing = updatedRemoved[playlistId].orEmpty()
        updatedRemoved[playlistId] = (existing + trackId).distinct().takeLast(60)

        persisted = persisted.copy(
            localPlaylists = next,
            removedPlaylistTracks = updatedRemoved,
        )
        store.save(persisted)
        _uiState.update { st ->
            val refreshedOpen = st.selectedLocalPlaylist?.let { open ->
                next.firstOrNull { it.id == open.id } ?: open
            }
            st.copy(localPlaylists = next, selectedLocalPlaylist = refreshedOpen)
        }
        showActionToast("Lagu dihapus dari playlist")
        scheduleCloudVaultPush()
    }

    fun moveTrackInLocalPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        val now = System.currentTimeMillis()
        val next = persisted.localPlaylists.map { pl ->
            if (pl.id == playlistId &&
                fromIndex in pl.tracks.indices &&
                toIndex in pl.tracks.indices &&
                fromIndex != toIndex
            ) {
                val mutable = pl.tracks.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                pl.copy(tracks = mutable.toList(), updatedAt = now)
            } else {
                pl
            }
        }
        persisted = persisted.copy(localPlaylists = next)
        store.save(persisted)
        _uiState.update { st ->
            val refreshedOpen = st.selectedLocalPlaylist?.let { open ->
                next.firstOrNull { it.id == open.id } ?: open
            }
            st.copy(localPlaylists = next, selectedLocalPlaylist = refreshedOpen)
        }
        scheduleCloudVaultPush()
    }

    fun renameLocalPlaylist(playlistId: String, newTitle: String) {
        val clean = newTitle.trim().take(64)
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        val next = persisted.localPlaylists.map { pl ->
            if (pl.id == playlistId) pl.copy(title = clean, updatedAt = now) else pl
        }
        persisted = persisted.copy(localPlaylists = next)
        store.save(persisted)
        _uiState.update { st ->
            val refreshedOpen = st.selectedLocalPlaylist?.let { open ->
                next.firstOrNull { it.id == open.id } ?: open
            }
            st.copy(localPlaylists = next, selectedLocalPlaylist = refreshedOpen)
        }
        showActionToast("Playlist diganti nama ke \"$clean\"")
        scheduleCloudVaultPush()
    }

    fun clearHistory() {
        persisted = persisted.copy(history = emptyList())
        store.save(persisted)
        _uiState.update { it.copy(history = emptyList()) }
    }

    fun clearAllOfflineDownloads() {
        persisted.offlineTracks.forEach { store.deleteOfflineFile(it.localPath) }
        persisted = persisted.copy(offlineTracks = emptyList())
        store.save(persisted)
        _uiState.update { it.copy(offlineTracks = emptyList()) }
    }

    fun exportBackupJson(): String {
        return kotlinx.serialization.json.Json { prettyPrint = true }
            .encodeToString(PersistedAuroraState.serializer(), persisted)
    }

    fun setQuality(q: AudioQuality) {
        ytClient.clearStreamCache()
        persisted = persisted.copy(quality = q)
        store.save(persisted)
        _uiState.update { it.copy(quality = q) }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingSeconds = null) }
            return
        }
        _uiState.update { it.copy(sleepTimerRemainingSeconds = minutes * 60) }
        sleepTimerJob = viewModelScope.launch {
            var rem = minutes * 60
            while (rem > 0) {
                delay(1000)
                rem--
                _uiState.update { it.copy(sleepTimerRemainingSeconds = rem) }
            }
            resetCrossfadeVolume()
            exoPlayer.pause()
            _uiState.update { it.copy(sleepTimerRemainingSeconds = null, isPlaying = false) }
        }
    }

    fun toggleLike(track: Track) {
        val target = if (track.isSpotifyCatalog) {
            spotifyCatalog.getCachedResolvedTrack(track) ?: track
        } else {
            track
        }
        val exists = persisted.likedTracks.any { it.id == target.id }
        val next = if (exists) persisted.likedTracks.filter { it.id != target.id }
        else listOf(target) + persisted.likedTracks
        persisted = persisted.copy(likedTracks = next)
        store.save(persisted)
        _uiState.update { it.copy(likedTracks = next) }
        showActionToast(if (exists) "Dihapus dari Disukai" else "Disukai: ${target.title}")
        if (authStore.getSummary().isSignedIn && !target.isSpotifyCatalog) {
            viewModelScope.launch { ytClient.setLike(target.id, !exists) }
        }
    }

    fun createLocalPlaylist(title: String, tracks: List<Track> = emptyList()): LocalPlaylist {
        val now = System.currentTimeMillis()
        val pl = LocalPlaylist(
            id = "pl_$now",
            title = title.trim().ifBlank { "Playlist Aurora" }.take(64),
            tracks = tracks,
            createdAt = now,
            updatedAt = now,
        )
        val next = listOf(pl) + persisted.localPlaylists
        val cleanedDeleted = persisted.deletedPlaylistIds.filterNot { it == pl.id }
        persisted = persisted.copy(
            localPlaylists = next,
            deletedPlaylistIds = cleanedDeleted,
        )
        store.save(persisted)
        _uiState.update { it.copy(localPlaylists = next) }
        showActionToast("Playlist \"${pl.title}\" dibuat")
        scheduleCloudVaultPush()
        return pl
    }

    fun deleteLocalPlaylist(id: String) {
        val next = persisted.localPlaylists.filter { it.id != id }
        val nextDeleted = (persisted.deletedPlaylistIds + id).distinct().takeLast(80)
        val nextRemoved = persisted.removedPlaylistTracks - id
        persisted = persisted.copy(
            localPlaylists = next,
            deletedPlaylistIds = nextDeleted,
            removedPlaylistTracks = nextRemoved,
        )
        store.save(persisted)
        _uiState.update { st ->
            st.copy(
                localPlaylists = next,
                selectedLocalPlaylist = if (st.selectedLocalPlaylist?.id == id) null else st.selectedLocalPlaylist,
            )
        }
        showActionToast("Playlist dihapus")
        scheduleCloudVaultPush()
    }

    fun downloadOffline(track: Track) {
        if (_uiState.value.downloadingIds.contains(track.id)) return
        viewModelScope.launch {
            _uiState.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
            try {
                val targetTrack = if (track.isSpotifyCatalog) {
                    spotifyCatalog.resolveToYouTubeTrack(track, ytClient) ?: return@launch
                } else {
                    track
                }
                val rec = store.downloadOfflineTrack(targetTrack, _uiState.value.quality, ytClient)
                val combined = listOf(rec) + persisted.offlineTracks.filter { it.id != rec.id }
                val (kept, evicted) = store.enforceOfflineStorageLimit(combined, persisted.maxOfflineMb)
                persisted = persisted.copy(offlineTracks = kept)
                store.save(persisted)
                _uiState.update { it.copy(offlineTracks = kept) }
                if (evicted > 0) {
                    showActionToast("Tersimpan offline ($evicted lagu terlama dibersihkan)")
                } else {
                    showActionToast("Tersimpan offline: ${targetTrack.title}")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                showActionToast("Gagal mengunduh \"${track.title}\"")
            } finally {
                _uiState.update { it.copy(downloadingIds = it.downloadingIds - track.id) }
            }
        }
    }

    /**
     * Batch downloads all tracks in a playlist/collection offline with bounded concurrency (2),
     * skipping already-offline tracks and enforcing [PersistedAuroraState.maxOfflineMb].
     */
    fun downloadPlaylistOffline(playlistId: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val offlineIds = persisted.offlineTracks
            .filter { File(it.localPath).exists() }
            .map { it.id }
            .toSet()
        val pending = tracks.distinctBy { it.id }.filterNot { offlineIds.contains(it.id) }
        if (pending.isEmpty()) {
            showActionToast("Semua lagu di playlist ini sudah tersimpan offline")
            return
        }

        batchDownloadJob?.cancel()
        _uiState.update {
            it.copy(
                batchDownload = BatchDownloadState(
                    playlistId = playlistId,
                    total = pending.size,
                    completed = 0,
                    failed = 0,
                ),
            )
        }
        batchDownloadJob = viewModelScope.launch {
            val semaphore = Semaphore(2)
            try {
                coroutineScope {
                    pending.map { rawTrack ->
                        async {
                            semaphore.withPermit {
                                withContext(Dispatchers.Main.immediate) {
                                    _uiState.update { it.copy(downloadingIds = it.downloadingIds + rawTrack.id) }
                                }
                                var downloaded: OfflineTrackRecord? = null
                                try {
                                    val playable = if (rawTrack.isSpotifyCatalog) {
                                        spotifyCatalog.resolveToYouTubeTrack(rawTrack, ytClient)
                                    } else {
                                        rawTrack
                                    }
                                    if (playable != null) {
                                        downloaded = store.downloadOfflineTrack(playable, _uiState.value.quality, ytClient)
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    downloaded = null
                                } finally {
                                    val rec = downloaded
                                    withContext(NonCancellable + Dispatchers.Main.immediate) {
                                        if (rec != null) {
                                            val combined = listOf(rec) + persisted.offlineTracks.filter { it.id != rec.id }
                                            val (kept, _) = store.enforceOfflineStorageLimit(combined, persisted.maxOfflineMb)
                                            persisted = persisted.copy(offlineTracks = kept)
                                            store.save(persisted)
                                            _uiState.update { st ->
                                                val cur = st.batchDownload
                                                st.copy(
                                                    offlineTracks = kept,
                                                    downloadingIds = st.downloadingIds - rawTrack.id,
                                                    batchDownload = cur?.copy(completed = cur.completed + 1),
                                                )
                                            }
                                        } else {
                                            _uiState.update { st ->
                                                val cur = st.batchDownload
                                                st.copy(
                                                    downloadingIds = st.downloadingIds - rawTrack.id,
                                                    batchDownload = cur?.copy(
                                                        completed = cur.completed + 1,
                                                        failed = cur.failed + 1,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                val finalBatch = _uiState.value.batchDownload
                val okCount = ((finalBatch?.completed ?: 0) - (finalBatch?.failed ?: 0)).coerceAtLeast(0)
                showActionToast("Selesai mengunduh $okCount/${pending.size} lagu offline")
            } catch (ce: CancellationException) {
                showActionToast("Unduhan massal dibatalkan")
                throw ce
            } finally {
                _uiState.update { it.copy(batchDownload = null) }
            }
        }
    }

    fun cancelBatchDownload() {
        batchDownloadJob?.cancel()
        batchDownloadJob = null
        _uiState.update { it.copy(batchDownload = null) }
    }

    fun removeOffline(trackId: String) {
        val target = persisted.offlineTracks.firstOrNull { it.id == trackId }
        target?.let { store.deleteOfflineFile(it.localPath) }
        val next = persisted.offlineTracks.filter { it.id != trackId }
        persisted = persisted.copy(offlineTracks = next)
        store.save(persisted)
        _uiState.update { it.copy(offlineTracks = next) }
    }

    fun updateLiquidGlass(transform: (LiquidGlassConfig) -> LiquidGlassConfig) {
        val updated = transform(_uiState.value.liquidGlass)
        persisted = persisted.copy(liquidGlass = updated)
        store.save(persisted)
        _uiState.update { it.copy(liquidGlass = updated) }
    }

    fun resetLiquidGlass() {
        updateLiquidGlass { LiquidGlassConfig() }
    }

    fun previewSpotify(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingSpotify = true, spotifyStatus = "Membaca tautan Spotify...") }
            runCatching {
                val preview = lyricsSpotifyService.previewSpotifyUrl(url.trim())
                _uiState.update {
                    it.copy(
                        spotifyPreview = preview,
                        isImportingSpotify = false,
                        spotifyStatus = "Ditemukan ${preview.seeds.size} lagu di \"${preview.title}\".",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isImportingSpotify = false, spotifyStatus = err.message ?: "Gagal membaca Spotify.")
                }
            }
        }
    }

    fun importSpotifyPreview() {
        val preview = _uiState.value.spotifyPreview ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingSpotify = true, spotifyStatus = "Mencocokkan lagu ke YouTube Music...") }
            val matched = lyricsSpotifyService.matchSpotifySeeds(preview.seeds, ytClient)
            createLocalPlaylist(preview.title, matched)
            _uiState.update {
                it.copy(
                    isImportingSpotify = false,
                    spotifyPreview = null,
                    spotifyStatus = "Berhasil mengimpor ${matched.size} lagu ke \"${preview.title}\"!",
                )
            }
        }
    }

    fun hostInternetListenRoom() {
        val st = _uiState.value
        val hostLabel = st.session.displayName?.takeIf { st.session.isSignedIn && it.isNotBlank() } ?: "Aurora Android"
        listenTogether.hostInternetRoom(
            hostName = hostLabel,
            initialTrack = st.currentTrack,
            initialPositionSeconds = exoPlayer.currentPosition / 1000.0,
            isPlaying = exoPlayer.isPlaying,
        )
    }

    fun joinInternetListenRoom(codeOrUrl: String) {
        listenTogether.joinInternetRoom(codeOrUrl)
    }

    fun hostLanListenRoom() {
        listenTogether.hostLanRoom()
    }

    fun joinLanListenRoom(hostAddress: String, codeOrUrl: String) {
        listenTogether.joinLanRoom(hostAddress, codeOrUrl)
    }

    fun leaveListenRoom() {
        listenSyncNudgeMultiplier = 1.0f
        applyPlaybackSpeedAndPitch()
        listenTogether.leaveRoom()
        if (!exoPlayer.isPlaying) {
            AuroraDynamicIslandBridge.stopService(getApplication())
        }
    }

    fun handleDeepLinkListenRoom(rawCodeOrUrl: String) {
        val code = ListenTogetherManager.extractRoomCode(rawCodeOrUrl) ?: return
        // Pre-fill room code & open Listen Together for 1-tap confirmation instead of silently hijacking playback
        _uiState.update {
            it.copy(
                pendingOpenListenTogether = true,
                pendingDeepLinkRoomCode = code,
            )
        }
    }

    fun confirmJoinDeepLinkRoom() {
        val code = _uiState.value.pendingDeepLinkRoomCode ?: return
        _uiState.update { it.copy(pendingDeepLinkRoomCode = null) }
        listenTogether.joinInternetRoom(code)
    }

    fun dismissPendingDeepLinkRoom() {
        _uiState.update { it.copy(pendingDeepLinkRoomCode = null) }
    }

    fun consumePendingListenSheetOpen() {
        if (_uiState.value.pendingOpenListenTogether) {
            _uiState.update { it.copy(pendingOpenListenTogether = false) }
        }
    }

    private fun applyRemoteSync(payload: RemoteSyncPayload) {
        val room = _uiState.value.listenRoom
        if (!room.isActive || room.isHost || !room.roomCode.equals(payload.roomCode, ignoreCase = true)) return
        isApplyingRemoteSync = true
        try {
            val predictedTarget = ListenTogetherManager.predictTargetPositionSeconds(
                positionSeconds = payload.currentTimeSeconds,
                isPlaying = payload.isPlaying,
                updatedAtMs = payload.updatedAtMs,
                nowMs = System.currentTimeMillis(),
                clockOffsetMs = payload.serverClockOffsetMs,
            )
            val remoteTrack = payload.track
            if (remoteTrack != null && remoteTrack.id != _uiState.value.currentTrack?.id) {
                listenSyncNudgeMultiplier = 1.0f
                applyPlaybackSpeedAndPitch()
                val seekMs = (predictedTarget * 1000.0).toLong().coerceAtLeast(0L)
                _uiState.update {
                    it.copy(
                        currentTrack = remoteTrack,
                        queue = listOf(remoteTrack),
                        currentIndex = 0,
                        currentTimeSeconds = predictedTarget,
                        durationSeconds = remoteTrack.durationSeconds,
                        playbackError = null,
                        translateLang = LyricsTranslateLang.OFF,
                        translatedLines = null,
                    )
                }
                loadAndStartTrack(
                    track = remoteTrack,
                    forceRefresh = false,
                    initialSeekMs = seekMs,
                    autoPlay = payload.isPlaying,
                )
                return
            }

            if (payload.isPlaying && !exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            } else if (!payload.isPlaying && exoPlayer.isPlaying) {
                resetCrossfadeVolume()
                exoPlayer.playWhenReady = false
                exoPlayer.pause()
            }

            val localSec = (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
            val correction = ListenTogetherManager.computeZeroGapCorrection(
                localPositionSeconds = localSec,
                predictedTargetSeconds = predictedTarget,
                isPlaying = payload.isPlaying,
            )
            listenTogether.reportGuestDriftMs((correction.driftSeconds * 1000.0).roundToLong())

            if (correction.shouldHardSeek) {
                if (listenSyncNudgeMultiplier != 1.0f) {
                    listenSyncNudgeMultiplier = 1.0f
                    applyPlaybackSpeedAndPitch()
                }
                resetCrossfadeVolume()
                exoPlayer.seekTo((correction.targetSeekSeconds * 1000.0).toLong().coerceAtLeast(0L))
            } else if (abs(listenSyncNudgeMultiplier - correction.nudgeMultiplier) > 0.001f) {
                listenSyncNudgeMultiplier = correction.nudgeMultiplier
                applyPlaybackSpeedAndPitch()
            }
        } finally {
            isApplyingRemoteSync = false
        }
    }

    private fun recordHistory(track: Track) {
        val today = store.todayKey()
        val now = System.currentTimeMillis()
        val entry = PlayHistoryEntry(
            id = "${track.id}_$now",
            track = track,
            playedAt = now,
            listenedSeconds = 0,
        )
        val nextHistory = (listOf(entry) + persisted.history.filterNot {
            it.track.id == track.id && (it.playedAt / 60_000L) == (now / 60_000L)
        }).take(150)
        val prev = persisted.statsById[track.id]
        val nextStats = persisted.statsById.toMutableMap()
        nextStats[track.id] = TrackPlayStat(
            track = track,
            playCount = (prev?.playCount ?: 0) + 1,
            totalSeconds = prev?.totalSeconds ?: 0.0,
            lastPlayedAt = now,
        )
        val updatedDays = (persisted.activeDayKeys + today).filter(AuroraCloudSync::isValidDayKey).distinct().sorted().takeLast(365)
        val computedStreak = AuroraCloudSync.computeStreakFromDayKeys(updatedDays, today)
        persisted = persisted.copy(
            history = nextHistory,
            statsById = nextStats,
            activeDayKeys = updatedDays,
            streakDays = computedStreak,
            lastStreakDate = today,
        )
        store.save(persisted)
        _uiState.update { it.copy(history = nextHistory, statsById = nextStats, streakDays = computedStreak, listenedToday = true) }
        scheduleCloudVaultPush()
    }

    private fun accumulateListening(track: Track, deltaSec: Double) {
        val today = store.todayKey()
        val updatedDays = if (persisted.activeDayKeys.contains(today)) {
            persisted.activeDayKeys
        } else {
            (persisted.activeDayKeys + today).filter(AuroraCloudSync::isValidDayKey).distinct().sorted().takeLast(365)
        }
        val computedStreak = AuroraCloudSync.computeStreakFromDayKeys(updatedDays, today)
        val days = computedStreak
        val totalSec = persisted.totalSecondsListened + deltaSec
        val nextStats = persisted.statsById.toMutableMap()
        val prevStat = nextStats[track.id]
        if (prevStat != null) {
            nextStats[track.id] = prevStat.copy(totalSeconds = prevStat.totalSeconds + deltaSec)
        }
        // Increment listenedSeconds on the active top history entry
        val currentHist = persisted.history
        val nextHistory = if (currentHist.isNotEmpty() && currentHist.first().track.id == track.id) {
            val head = currentHist.first()
            val updatedHead = head.copy(listenedSeconds = (prevStat?.totalSeconds?.toInt() ?: head.listenedSeconds).coerceAtLeast(head.listenedSeconds))
            listOf(updatedHead) + currentHist.drop(1)
        } else {
            currentHist
        }
        persisted = persisted.copy(
            history = nextHistory,
            activeDayKeys = updatedDays,
            streakDays = days,
            lastStreakDate = today,
            totalSecondsListened = totalSec,
            statsById = nextStats,
        )
        val mins = (totalSec / 60.0).toInt()
        if (mins != _uiState.value.totalMinutesListened || days != _uiState.value.streakDays) {
            store.save(persisted)
            _uiState.update {
                it.copy(
                    history = nextHistory,
                    streakDays = days,
                    listenedToday = true,
                    totalMinutesListened = mins,
                    statsById = nextStats,
                )
            }
            scheduleCloudVaultPush()
        }
    }

    override fun onCleared() {
        AuroraDynamicIslandBridge.onTogglePlay = null
        AuroraDynamicIslandBridge.onNext = null
        AuroraDynamicIslandBridge.onPrevious = null
        playerListener?.let { exoPlayer.removeListener(it) }
        playerListener = null
        autoplayRadioJob?.cancel()
        batchDownloadJob?.cancel()
        resetCrossfadeVolume()
        listenSyncNudgeMultiplier = 1.0f
        applyPlaybackSpeedAndPitch()
        listenTogether.leaveRoom()
        if (!exoPlayer.isPlaying) {
            AuroraDynamicIslandBridge.stopService(getApplication())
        }
        runCatching { equalizer?.release() }
        equalizer = null
        attachedAudioSessionId = AudioManager.AUDIO_SESSION_ID_GENERATE
        lastAttemptedEqSessionId = AudioManager.AUDIO_SESSION_ID_GENERATE
        super.onCleared()
    }

    companion object {
        internal fun shouldCrossfadeOut(
            crossfadeSeconds: Int,
            hasNextInQueue: Boolean,
            repeatMode: RepeatMode,
            autoplayEnabled: Boolean,
            durationSeconds: Double,
        ): Boolean {
            if (crossfadeSeconds <= 0) return false
            if (durationSeconds <= crossfadeSeconds + 2.0) return false
            return hasNextInQueue || repeatMode != RepeatMode.OFF || autoplayEnabled
        }

        internal fun computeCrossfadeOutVolume(
            remainingSeconds: Double,
            crossfadeSeconds: Int,
            minVolume: Float = 0.12f,
        ): Float {
            if (crossfadeSeconds <= 0) return 1.0f
            val window = crossfadeSeconds.toDouble()
            if (remainingSeconds >= window) return 1.0f
            val ratio = (remainingSeconds / window).coerceIn(0.0, 1.0).toFloat()
            return (minVolume + (1.0f - minVolume) * ratio).coerceIn(minVolume, 1.0f)
        }
    }
}
