package com.aurora.music.player

import android.app.Application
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
import com.aurora.music.data.AuroraCloudSync
import com.aurora.music.data.ListenTogetherManager
import com.aurora.music.data.LyricsAndSpotifyService
import com.aurora.music.data.OfflineAndStatsStore
import com.aurora.music.data.PersistedAuroraState
import com.aurora.music.data.RemoteSyncPayload
import com.aurora.music.data.SpotifyPreviewResult
import com.aurora.music.data.YTMusicAuthStore
import com.aurora.music.data.YTMusicClient
import com.aurora.music.media.DepthPosterRenderer
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.AudioToneFilterMode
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
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.SponsorBlockSegment
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import com.aurora.music.model.TrackPlayStat
import com.aurora.music.model.YTMusicSessionSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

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
    val dynamicIslandLyricsEnabled: Boolean = true,
    val autoSyncAccount: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val lyricsTimingOffsetSeconds: Float = 0f,
    val sleepTimerRemainingSeconds: Int? = null,
    val shuffleToastMessage: String? = null,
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
    val searchQuery: String = "",
    val searchFilter: SearchFilter = SearchFilter.SONGS,
    val searchResults: SearchResults = SearchResults(),
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,

    val ytHistory: List<Track> = emptyList(),
    val ytPlaylists: List<MusicCollectionItem> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val offlineTracks: List<OfflineTrackRecord> = emptyList(),
    val downloadingIds: Set<String> = emptySet(),
    val history: List<PlayHistoryEntry> = emptyList(),
    val statsById: Map<String, TrackPlayStat> = emptyMap(),
    val streakDays: Int = 1,
    val listenedToday: Boolean = true,
    val totalMinutesListened: Int = 0,
    val isSyncingCloudVault: Boolean = false,
    val lastCloudSyncAt: Long? = null,

    val liquidGlass: LiquidGlassConfig = LiquidGlassConfig(),
    val listenRoom: ListenRoomState = ListenRoomState(),
    val spotifyPreview: SpotifyPreviewResult? = null,
    val spotifyStatus: String? = null,
    val isImportingSpotify: Boolean = false,
)

class AuroraViewModel(application: Application) : AndroidViewModel(application) {
    val authStore = YTMusicAuthStore(application)
    val ytClient = YTMusicClient(authStore)
    val lyricsSpotifyService = LyricsAndSpotifyService(ytClient.httpClient)
    val store = OfflineAndStatsStore(application)

    private val exoPlayer: ExoPlayer = AuroraPlayerHolder.getOrCreatePlayer(application)
    private var equalizer: Equalizer? = null

    private val _uiState = MutableStateFlow(AuroraUiState())
    val uiState: StateFlow<AuroraUiState> = _uiState.asStateFlow()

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
    private var sponsorNoticeJob: Job? = null
    private var vaultPlaylistId: String? = null
    private var isApplyingRemoteSync = false

    val listenTogether = ListenTogetherManager { payload ->
        viewModelScope.launch { applyRemoteSync(payload) }
    }

    init {
        _uiState.update {
            it.copy(
                session = authStore.getSummary(),
                likedTracks = persisted.likedTracks,
                localPlaylists = persisted.localPlaylists,
                offlineTracks = persisted.offlineTracks,
                history = persisted.history,
                statsById = persisted.statsById,
                streakDays = persisted.streakDays.coerceAtLeast(1),
                listenedToday = persisted.lastStreakDate == store.todayKey() || persisted.history.isNotEmpty(),
                totalMinutesListened = (persisted.totalSecondsListened / 60.0).toInt(),
                autoSyncAccount = persisted.autoSyncAccount,
                liquidGlass = persisted.liquidGlass,
            )
        }

        bindPlayerListener()
        initEqualizerSafe()
        startProgressTicker()
        viewModelScope.launch {
            listenTogether.state.collect { room ->
                _uiState.update { it.copy(listenRoom = room) }
            }
        }
        viewModelScope.launch {
            DepthPosterRenderer.ensureAiSubjectModelRequested(application)
        }
        refreshHomeAndAccount()
    }

    private fun bindPlayerListener() {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (!isApplyingRemoteSync) {
                    listenTogether.broadcastIfHost(
                        _uiState.value.currentTrack,
                        exoPlayer.currentPosition / 1000.0,
                        isPlaying,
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
                } else if (playbackState == Player.STATE_ENDED) {
                    if (_uiState.value.repeatMode == RepeatMode.ONE) {
                        exoPlayer.seekTo(0)
                        exoPlayer.playWhenReady = true
                    } else {
                        nextTrack(fromAutoAdvance = true)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isPlaying = false,
                        playbackError = "Stream terhenti: ${error.localizedMessage ?: "Coba muat ulang."}",
                    )
                }
            }
        })
    }

    @OptIn(UnstableApi::class)
    private fun initEqualizerSafe() {
        if (equalizer != null) return
        val sessionId = exoPlayer.audioSessionId
        if (sessionId <= 0) return
        runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
            applyEqBands(_uiState.value.eqBandsDb)
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                val st = _uiState.value
                val tickMs = if (st.isPlaying) 100L else 350L
                delay(tickMs)
                val latest = _uiState.value
                if (!latest.isSeeking && latest.currentTrack != null) {
                    val ct = (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
                    val dur = (exoPlayer.duration / 1000.0).takeIf { it > 0.0 } ?: latest.durationSeconds
                    _uiState.update { it.copy(currentTimeSeconds = ct, durationSeconds = dur) }

                    // SponsorBlock auto-skip
                    if (latest.sponsorBlockEnabled && sponsorSegments.isNotEmpty()) {
                        for (seg in sponsorSegments) {
                            val key = "${seg.startSeconds}-${seg.endSeconds}"
                            if (!skippedSegments.contains(key) && ct >= seg.startSeconds && ct < seg.endSeconds - 0.5) {
                                skippedSegments.add(key)
                                exoPlayer.seekTo((seg.endSeconds * 1000.0).toLong())
                                showSponsorBlockNotice("Melewati segmen ${seg.category}")
                                break
                            }
                        }
                    }

                    // Listening streak accumulation
                    if (latest.isPlaying) {
                        accumulateListening(latest.currentTrack, tickMs / 1000.0)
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
            delay(8_000L)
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
                    _uiState.update {
                        it.copy(
                            localPlaylists = persisted.localPlaylists,
                            statsById = persisted.statsById,
                            streakDays = persisted.streakDays.coerceAtLeast(1),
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

    fun updateSearch(query: String, filter: SearchFilter = _uiState.value.searchFilter) {
        _uiState.update { it.copy(searchQuery = query, searchFilter = filter) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = SearchResults(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280)
            val trimmed = query.trim()
            _uiState.update { it.copy(isSearching = true) }
            val res = ytClient.search(trimmed, filter)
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

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun playTrack(track: Track, contextQueue: List<Track> = emptyList(), source: QueueSource = QueueSource.HOME) {
        activeQueueSource = source
        recentlyPlayedSessionIds.add(track.id)
        if (recentlyPlayedSessionIds.size > 60) {
            recentlyPlayedSessionIds.remove(recentlyPlayedSessionIds.first())
        }

        val st = _uiState.value
        val fullList = if (contextQueue.any { it.id == track.id }) contextQueue else (listOf(track) + contextQueue).distinctBy { it.id }

        val nextQueue: List<Track> = if (source == QueueSource.SEARCH && (st.shuffleMode != ShuffleMode.OFF || contextQueue.size <= 1)) {
            originalPlaylistOrder = listOf(track)
            listOf(track)
        } else {
            originalPlaylistOrder = fullList
            if (st.shuffleMode != ShuffleMode.OFF && fullList.size > 1) {
                SmartQueueCurator.smartShuffleQueue(
                    tracks = fullList,
                    currentTrack = track,
                    ytMusicHistory = st.ytHistory,
                    likedTrackIDs = st.likedTracks.map { it.id }.toSet(),
                    recentlyPlayedSessionIDs = recentlyPlayedSessionIds,
                )
            } else {
                fullList
            }
        }

        val idx = nextQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _uiState.update {
            it.copy(
                currentTrack = track,
                queue = nextQueue,
                currentIndex = idx,
                smartInjectedTrackIds = emptySet(),
                currentTimeSeconds = 0.0,
                durationSeconds = track.durationSeconds,
                playbackError = null,
                translateLang = LyricsTranslateLang.OFF,
                translatedLines = null,
            )
        }

        loadAndStartTrack(track, forceRefresh = false)

        if ((source == QueueSource.SEARCH && st.shuffleMode != ShuffleMode.OFF) ||
            st.shuffleMode == ShuffleMode.SMART ||
            nextQueue.size <= 2
        ) {
            hydrateSmartQueueTail(track, source)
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
    private fun loadAndStartTrack(track: Track, forceRefresh: Boolean, initialSeekMs: Long? = null) {
        val gen = ++playGeneration
        sponsorSegments = emptyList()
        skippedSegments.clear()
        recordHistory(track)

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStream = true, playbackError = null, isLoadingLyrics = true, lyrics = null) }

            // Fetch lyrics + SponsorBlock in parallel
            launch {
                val fetchedLyrics = lyricsSpotifyService.fetchLyrics(track.title, track.artist, track.durationSeconds)
                val segments = lyricsSpotifyService.fetchSponsorBlock(track.id)
                if (gen == playGeneration) {
                    sponsorSegments = segments
                    _uiState.update { it.copy(lyrics = fetchedLyrics, isLoadingLyrics = false) }
                }
            }

            try {
                val offlineRecord = _uiState.value.offlineTracks.firstOrNull { it.id == track.id && File(it.localPath).exists() }
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album ?: "Aurora Music")
                    .setArtworkUri(Uri.parse(track.upgradedArtworkUrl()))
                    .build()

                if (offlineRecord != null) {
                    val item = MediaItem.Builder()
                        .setUri(Uri.fromFile(File(offlineRecord.localPath)))
                        .setMediaMetadata(metadata)
                        .build()
                    exoPlayer.setMediaItem(item)
                    _uiState.update { it.copy(streamBadge = "OFFLINE M4A • AD-FREE") }
                } else {
                    val stream = ytClient.resolveAudioStream(track.id, _uiState.value.quality, forceRefresh)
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
                            durationSeconds = stream.durationSeconds ?: track.durationSeconds,
                        )
                    }
                }

                applyPlaybackSpeedAndPitch()
                if (initialSeekMs != null && initialSeekMs > 0L) {
                    exoPlayer.seekTo(initialSeekMs)
                }
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (gen == playGeneration) {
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
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                loadAndStartTrack(track, forceRefresh = true)
            } else {
                exoPlayer.play()
            }
        }
    }

    fun retryCurrentStream() {
        _uiState.value.currentTrack?.let { loadAndStartTrack(it, forceRefresh = true) }
    }

    fun beginSeek(previewSeconds: Double) {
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
        listenTogether.broadcastIfHost(_uiState.value.currentTrack, clamped, shouldResume)
    }

    fun cancelSeek() {
        seekResumePlaying = false
        _uiState.update { it.copy(isSeeking = false) }
    }

    /**
     * Immediately jumps to [targetSeconds] and starts/resumes playback — used by
     * interactive synced karaoke lyrics and chord lines.
     */
    fun seekAndPlay(targetSeconds: Double) {
        val track = _uiState.value.currentTrack ?: return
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
        listenTogether.broadcastIfHost(track, clamped, true)
    }

    fun nextTrack(fromAutoAdvance: Boolean = false) {
        val st = _uiState.value
        if (st.queue.isEmpty()) return
        var nextIdx = st.currentIndex + 1
        if (nextIdx >= st.queue.size) {
            if (st.repeatMode == RepeatMode.ALL) {
                nextIdx = 0
            } else if (!fromAutoAdvance) {
                nextIdx = 0
            } else {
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
        loadAndStartTrack(target, forceRefresh = false)
    }

    fun previousTrack() {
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
        val st = _uiState.value
        val target = st.queue.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                currentTrack = target,
                currentIndex = index,
                currentTimeSeconds = 0.0,
                durationSeconds = target.durationSeconds,
            )
        }
        loadAndStartTrack(target, forceRefresh = false)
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
        applyEqBands(preset.bandsDb)
        _uiState.update { it.copy(eqPreset = preset, eqBandsDb = preset.bandsDb) }
    }

    fun setEqBand(index: Int, db: Float) {
        val next = _uiState.value.eqBandsDb.toMutableList()
        if (index in next.indices) next[index] = db.coerceIn(-12f, 12f)
        applyEqBands(next)
        _uiState.update { it.copy(eqPreset = AudioEQPreset.CUSTOM, eqBandsDb = next) }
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
        applyEqBands(template.bandsDb)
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
        applyPlaybackSpeedAndPitch()
    }

    @OptIn(UnstableApi::class)
    fun setSpatial8D(enabled: Boolean) {
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(enabled, st.reverbWet, st.toneFilterMode)
        _uiState.update { it.copy(spatial8DEnabled = enabled) }
    }

    @OptIn(UnstableApi::class)
    fun setReverbWet(wet: Float) {
        val clamped = wet.coerceIn(0f, 0.85f)
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(st.spatial8DEnabled, clamped, st.toneFilterMode)
        _uiState.update { it.copy(reverbWet = clamped) }
    }

    @OptIn(UnstableApi::class)
    fun setToneFilterMode(mode: AudioToneFilterMode) {
        val st = _uiState.value
        AuroraPlayerHolder.spatialProcessor.updateDSP(st.spatial8DEnabled, st.reverbWet, mode)
        _uiState.update { it.copy(toneFilterMode = mode) }
    }

    fun setMoodPreset(mood: PlaybackMoodPreset) {
        _uiState.update {
            it.copy(moodPreset = mood, playbackRate = mood.rate, pitchShiftWithSpeed = mood.pitchShift)
        }
        applyPlaybackSpeedAndPitch()
    }

    fun setPlaybackRate(rate: Float) {
        _uiState.update { it.copy(playbackRate = rate.coerceIn(0.65f, 1.5f)) }
        applyPlaybackSpeedAndPitch()
    }

    fun setPitchShift(enabled: Boolean) {
        _uiState.update { it.copy(pitchShiftWithSpeed = enabled) }
        applyPlaybackSpeedAndPitch()
    }

    private fun applyPlaybackSpeedAndPitch() {
        val st = _uiState.value
        val pitch = if (st.pitchShiftWithSpeed) st.playbackRate else 1.0f
        exoPlayer.playbackParameters = PlaybackParameters(st.playbackRate, pitch)
    }

    fun setCrossfadeSeconds(sec: Int) {
        _uiState.update { it.copy(crossfadeSeconds = sec.coerceIn(0, 8)) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        _uiState.update { it.copy(sponsorBlockEnabled = enabled) }
    }

    fun setDynamicIslandLyrics(enabled: Boolean) {
        _uiState.update { it.copy(dynamicIslandLyricsEnabled = enabled) }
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
        _uiState.update { it.copy(autoplayEnabled = enabled) }
    }

    fun setLyricsTimingOffset(offsetSeconds: Float) {
        _uiState.update { it.copy(lyricsTimingOffsetSeconds = offsetSeconds.coerceIn(-2.0f, 2.0f)) }
    }

    fun enqueueNext(track: Track) {
        val st = _uiState.value
        if (st.currentTrack == null) {
            playTrack(track, listOf(track), QueueSource.HOME)
            return
        }
        val mutable = st.queue.toMutableList()
        val insertAt = (st.currentIndex + 1).coerceIn(0, mutable.size)
        mutable.add(insertAt, track)
        _uiState.update { it.copy(queue = mutable) }
    }

    fun appendToQueue(track: Track) {
        val st = _uiState.value
        if (st.currentTrack == null) {
            playTrack(track, listOf(track), QueueSource.HOME)
            return
        }
        _uiState.update { it.copy(queue = it.queue + track) }
    }

    fun playShuffled(tracks: List<Track>, source: QueueSource = QueueSource.LIBRARY) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        _uiState.update { it.copy(shuffleMode = ShuffleMode.STANDARD) }
        playTrack(shuffled.first(), shuffled, source)
    }

    fun addTrackToLocalPlaylist(track: Track, playlistId: String) {
        val next = persisted.localPlaylists.map { pl ->
            if (pl.id == playlistId && pl.tracks.none { it.id == track.id }) {
                pl.copy(tracks = pl.tracks + track)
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
            exoPlayer.pause()
            _uiState.update { it.copy(sleepTimerRemainingSeconds = null, isPlaying = false) }
        }
    }

    fun toggleLike(track: Track) {
        val exists = persisted.likedTracks.any { it.id == track.id }
        val next = if (exists) persisted.likedTracks.filter { it.id != track.id }
        else listOf(track) + persisted.likedTracks
        persisted = persisted.copy(likedTracks = next)
        store.save(persisted)
        _uiState.update { it.copy(likedTracks = next) }
        if (authStore.getSummary().isSignedIn) {
            viewModelScope.launch { ytClient.setLike(track.id, !exists) }
        }
    }

    fun createLocalPlaylist(title: String, tracks: List<Track> = emptyList()) {
        val pl = LocalPlaylist(
            id = "pl_${System.currentTimeMillis()}",
            title = title.trim().ifBlank { "Playlist Aurora" },
            tracks = tracks,
        )
        val next = listOf(pl) + persisted.localPlaylists
        persisted = persisted.copy(localPlaylists = next)
        store.save(persisted)
        _uiState.update { it.copy(localPlaylists = next) }
        scheduleCloudVaultPush()
    }

    fun deleteLocalPlaylist(id: String) {
        val next = persisted.localPlaylists.filter { it.id != id }
        persisted = persisted.copy(localPlaylists = next)
        store.save(persisted)
        _uiState.update { it.copy(localPlaylists = next) }
        scheduleCloudVaultPush()
    }

    fun downloadOffline(track: Track) {
        if (_uiState.value.downloadingIds.contains(track.id)) return
        viewModelScope.launch {
            _uiState.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
            runCatching {
                val rec = store.downloadOfflineTrack(track, _uiState.value.quality, ytClient)
                val next = listOf(rec) + persisted.offlineTracks.filter { it.id != track.id }
                persisted = persisted.copy(offlineTracks = next)
                store.save(persisted)
                _uiState.update { it.copy(offlineTracks = next) }
            }
            _uiState.update { it.copy(downloadingIds = it.downloadingIds - track.id) }
        }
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

    private fun applyRemoteSync(payload: RemoteSyncPayload) {
        if (_uiState.value.listenRoom.isHost) return
        isApplyingRemoteSync = true
        try {
            val remoteTrack = payload.track
            if (remoteTrack != null && remoteTrack.id != _uiState.value.currentTrack?.id) {
                playTrack(remoteTrack, listOf(remoteTrack), QueueSource.HOME)
            }
            val currentSec = exoPlayer.currentPosition / 1000.0
            if (kotlin.math.abs(currentSec - payload.currentTimeSeconds) > 1.8) {
                exoPlayer.seekTo((payload.currentTimeSeconds * 1000.0).toLong())
            }
            if (payload.isPlaying && !exoPlayer.isPlaying) exoPlayer.play()
            if (!payload.isPlaying && exoPlayer.isPlaying) exoPlayer.pause()
        } finally {
            isApplyingRemoteSync = false
        }
    }

    private fun recordHistory(track: Track) {
        val today = store.todayKey()
        val entry = PlayHistoryEntry("${track.id}_${System.currentTimeMillis()}", track, System.currentTimeMillis())
        val nextHistory = (listOf(entry) + persisted.history.filter { it.track.id != track.id }).take(120)
        val prev = persisted.statsById[track.id]
        val nextStats = persisted.statsById.toMutableMap()
        nextStats[track.id] = TrackPlayStat(
            track = track,
            playCount = (prev?.playCount ?: 0) + 1,
            totalSeconds = prev?.totalSeconds ?: 0.0,
            lastPlayedAt = System.currentTimeMillis(),
        )
        val updatedDays = (persisted.activeDayKeys + today).filter(AuroraCloudSync::isValidDayKey).distinct().sorted().takeLast(180)
        val computedStreak = AuroraCloudSync.computeStreakFromDayKeys(updatedDays, today).coerceAtLeast(persisted.streakDays.coerceAtLeast(1))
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
            (persisted.activeDayKeys + today).filter(AuroraCloudSync::isValidDayKey).distinct().sorted().takeLast(180)
        }
        val computedStreak = AuroraCloudSync.computeStreakFromDayKeys(updatedDays, today)
        var days = maxOf(persisted.streakDays.coerceAtLeast(1), computedStreak.coerceAtLeast(1))
        if (persisted.lastStreakDate != today && persisted.lastStreakDate == store.yesterdayKey() && computedStreak < 2) {
            days = persisted.streakDays + 1
        }
        val totalSec = persisted.totalSecondsListened + deltaSec
        val nextStats = persisted.statsById.toMutableMap()
        val prevStat = nextStats[track.id]
        if (prevStat != null) {
            nextStats[track.id] = prevStat.copy(totalSeconds = prevStat.totalSeconds + deltaSec)
        }
        persisted = persisted.copy(
            activeDayKeys = updatedDays,
            streakDays = days,
            lastStreakDate = today,
            totalSecondsListened = totalSec,
            statsById = nextStats,
        )
        val mins = (totalSec / 60.0).toInt()
        if (mins != _uiState.value.totalMinutesListened || days != _uiState.value.streakDays) {
            store.save(persisted)
            _uiState.update { it.copy(streakDays = days, totalMinutesListened = mins, statsById = nextStats) }
            scheduleCloudVaultPush()
        }
    }

    override fun onCleared() {
        listenTogether.leaveRoom()
        runCatching { equalizer?.release() }
        super.onCleared()
    }
}
