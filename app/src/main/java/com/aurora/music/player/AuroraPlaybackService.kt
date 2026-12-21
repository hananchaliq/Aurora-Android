package com.aurora.music.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aurora.music.MainActivity
import com.aurora.music.data.OfflineAndStatsStore
import com.aurora.music.data.YTMusicAuthStore
import com.aurora.music.data.YTMusicClient
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.OfflineTrackRecord
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Uninterrupted Background Playback Service (Aurora v1.6.0):
 * - Media3 `MediaSessionService` with `ForwardingPlayer` wiring Lock Screen, Notification, and Bluetooth Next/Prev.
 * - Survives `MainActivity` eviction on 4–6 GB RAM phones (e.g. during Free Fire) with service-level `STATE_ENDED` fallback.
 * - Survives swipe-away in `onTaskRemoved` while actively playing; stops cleanly only when paused or ended.
 */
class AuroraPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var serviceFallbackListener: Player.Listener? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val rawPlayer = AuroraPlayerHolder.getOrCreatePlayer(applicationContext)

        val fallbackListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !AuroraPlayerHolder.isViewModelAttached) {
                    val customFallback = AuroraPlayerHolder.onTrackEndedFallback
                    if (customFallback != null) {
                        customFallback.invoke()
                    } else {
                        AuroraPlayerHolder.handleBackgroundTrackEnded(applicationContext)
                    }
                }
            }
        }
        serviceFallbackListener = fallbackListener
        rawPlayer.addListener(fallbackListener)

        val forwardingPlayer = object : ForwardingPlayer(rawPlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                        AuroraPlayerHolder.hasQueueTracks() ||
                            AuroraPlayerHolder.onSkipNext != null ||
                            super.isCommandAvailable(command)
                    }
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean =
                AuroraPlayerHolder.hasQueueTracks() || AuroraPlayerHolder.onSkipNext != null || super.hasNextMediaItem()

            override fun hasPreviousMediaItem(): Boolean =
                AuroraPlayerHolder.hasQueueTracks() || AuroraPlayerHolder.onSkipPrevious != null || super.hasPreviousMediaItem()

            override fun seekToNext() {
                AuroraPlayerHolder.dispatchSkipNext(applicationContext)
            }

            override fun seekToNextMediaItem() {
                AuroraPlayerHolder.dispatchSkipNext(applicationContext)
            }

            override fun seekToPrevious() {
                AuroraPlayerHolder.dispatchSkipPrevious(applicationContext)
            }

            override fun seekToPreviousMediaItem() {
                AuroraPlayerHolder.dispatchSkipPrevious(applicationContext)
            }

            override fun pause() {
                val smoothPause = AuroraPlayerHolder.onSmoothPause
                if (smoothPause != null) {
                    smoothPause.invoke()
                } else {
                    super.pause()
                }
            }

            override fun play() {
                val smoothResume = AuroraPlayerHolder.onSmoothResume
                if (smoothResume != null) {
                    smoothResume.invoke()
                } else {
                    if (volume < 0.05f) volume = 1.0f
                    super.play()
                }
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
        // When actively playing, keep the foreground service alive across task swipe-away!
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        AuroraPlayerHolder.cancelBackgroundLoad()
        serviceFallbackListener?.let { listener ->
            AuroraPlayerHolder.peekPlayer()?.removeListener(listener)
        }
        serviceFallbackListener = null
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
object AuroraPlayerHolder {
    data class BackgroundQueueSnapshot(
        val queue: List<Track> = emptyList(),
        val currentIndex: Int = -1,
        val repeatMode: RepeatMode = RepeatMode.OFF,
        val quality: AudioQuality = AudioQuality.HIGH,
        val offlineTracks: List<OfflineTrackRecord> = emptyList(),
    )

    @Volatile
    private var exoPlayer: ExoPlayer? = null

    @Volatile
    private var mixAudioInBackground: Boolean = true

    @Volatile
    var isViewModelAttached: Boolean = false

    @Volatile
    var onSkipNext: (() -> Unit)? = null

    @Volatile
    var onSkipPrevious: (() -> Unit)? = null

    @Volatile
    var onTrackEndedFallback: (() -> Unit)? = null

    @Volatile
    var onSmoothPause: (() -> Unit)? = null

    @Volatile
    var onSmoothResume: (() -> Unit)? = null

    @Volatile
    var sharedYtClient: YTMusicClient? = null

    @Volatile
    private var fallbackYtClient: YTMusicClient? = null

    @Volatile
    private var queueSnapshot: BackgroundQueueSnapshot = BackgroundQueueSnapshot()

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var backgroundLoadJob: Job? = null

    val spatialProcessor: AuroraSpatialAudioProcessor = AuroraSpatialAudioProcessor()

    val audioEnergy: StateFlow<Float> = spatialProcessor.audioEnergy

    fun resetAudioEnergy() {
        spatialProcessor.resetEnergy()
    }

    fun peekPlayer(): ExoPlayer? = exoPlayer

    fun cancelBackgroundLoad() {
        backgroundLoadJob?.cancel()
        backgroundLoadJob = null
    }

    fun hasQueueTracks(): Boolean = queueSnapshot.queue.isNotEmpty()

    fun updateBackgroundQueueSnapshot(
        queue: List<Track>,
        currentIndex: Int,
        repeatMode: RepeatMode,
        quality: AudioQuality,
        offlineTracks: List<OfflineTrackRecord>,
    ) {
        queueSnapshot = BackgroundQueueSnapshot(
            queue = queue,
            currentIndex = currentIndex,
            repeatMode = repeatMode,
            quality = quality,
            offlineTracks = offlineTracks,
        )
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        return exoPlayer ?: synchronized(this) {
            exoPlayer ?: run {
                val appCtx = context.applicationContext
                val initialMix = runCatching {
                    OfflineAndStatsStore(appCtx).load().mixAudioInBackground
                }.getOrDefault(true)
                mixAudioInBackground = initialMix

                val renderersFactory = object : DefaultRenderersFactory(appCtx) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean,
                    ): AudioSink {
                        return DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(false)
                            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                            .setAudioProcessors(arrayOf(spatialProcessor))
                            .build()
                    }
                }
                ExoPlayer.Builder(appCtx, renderersFactory)
                    .setLooper(Looper.getMainLooper())
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        /* handleAudioFocus = */ !initialMix,
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .build()
                    .also { exoPlayer = it }
            }
        }
    }

    /**
     * Live audio-focus policy switch:
     * - `mixInBackground == true`: `handleAudioFocus = false` so Aurora stays playing cleanly over
     *   TikTok, Instagram, Free Fire, and VoIP/calls without pausing!
     * - `mixInBackground == false`: standard Android audio focus (`handleAudioFocus = true`).
     */
    fun updateAudioFocusPolicy(mixInBackground: Boolean) {
        mixAudioInBackground = mixInBackground
        val player = exoPlayer ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player.setAudioAttributes(attrs, /* handleAudioFocus = */ !mixInBackground)
    }

    fun ensureServiceStarted(context: Context, allowForegroundFallback: Boolean = false) {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, AuroraPlaybackService::class.java)
        runCatching {
            appCtx.startService(intent)
        }.onFailure {
            val player = exoPlayer
            val hasActivePlayback = player != null &&
                player.mediaItemCount > 0 &&
                (player.playWhenReady || player.isPlaying)
            if (allowForegroundFallback && hasActivePlayback) {
                runCatching { ContextCompat.startForegroundService(appCtx, intent) }
            }
        }
    }

    fun dispatchSkipNext(context: Context) {
        val handler = onSkipNext
        if (handler != null) {
            handler.invoke()
        } else {
            advanceInBackground(context, delta = 1, fromEnded = false)
        }
    }

    fun dispatchSkipPrevious(context: Context) {
        val handler = onSkipPrevious
        if (handler != null) {
            handler.invoke()
        } else {
            val player = exoPlayer
            if (player != null && player.currentPosition > 3_500L) {
                player.seekTo(0L)
                return
            }
            advanceInBackground(context, delta = -1, fromEnded = false)
        }
    }

    fun handleBackgroundTrackEnded(context: Context) {
        val snap = queueSnapshot
        val player = exoPlayer ?: return
        if (snap.repeatMode == RepeatMode.ONE) {
            if (player.volume < 0.05f) player.volume = 1.0f
            player.seekTo(0L)
            player.playWhenReady = true
            player.play()
            return
        }
        advanceInBackground(context, delta = 1, fromEnded = true)
    }

    private fun advanceInBackground(context: Context, delta: Int, fromEnded: Boolean) {
        if (isViewModelAttached) return
        val snap = queueSnapshot
        val player = exoPlayer ?: return
        if (snap.queue.isEmpty()) return

        var targetIndex = snap.currentIndex + delta
        if (targetIndex >= snap.queue.size) {
            if (snap.repeatMode == RepeatMode.ALL) {
                targetIndex = 0
            } else if (fromEnded) {
                player.playWhenReady = false
                player.pause()
                return
            } else {
                targetIndex = 0
            }
        } else if (targetIndex < 0) {
            targetIndex = if (snap.repeatMode == RepeatMode.ALL) snap.queue.lastIndex else 0
        }

        val track = snap.queue.getOrNull(targetIndex) ?: return
        queueSnapshot = snap.copy(currentIndex = targetIndex)

        backgroundLoadJob?.cancel()
        backgroundLoadJob = backgroundScope.launch {
            val appCtx = context.applicationContext
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album ?: "Aurora")
                .setArtworkUri(Uri.parse(track.upgradedArtworkUrl()))
                .build()

            val offline = snap.offlineTracks.firstOrNull { it.id == track.id && File(it.localPath).exists() }
            if (offline != null) {
                val item = MediaItem.Builder()
                    .setUri(Uri.fromFile(File(offline.localPath)))
                    .setMediaMetadata(metadata)
                    .build()
                player.setMediaItem(item)
                player.volume = 1.0f
                player.prepare()
                player.playWhenReady = true
                return@launch
            }

            try {
                val ytClient = sharedYtClient ?: fallbackYtClient ?: synchronized(this@AuroraPlayerHolder) {
                    sharedYtClient ?: fallbackYtClient ?: YTMusicClient(YTMusicAuthStore(appCtx)).also {
                        fallbackYtClient = it
                    }
                }
                val stream = withContext(Dispatchers.IO) {
                    ytClient.resolveAudioStream(track.id, snap.quality, forceRefresh = false)
                }
                if (isViewModelAttached) return@launch
                val dataSourceFactory = OkHttpDataSource.Factory(ytClient.httpClient)
                    .setUserAgent(stream.userAgent)
                val item = MediaItem.Builder()
                    .setUri(stream.streamUrl)
                    .setMediaMetadata(metadata)
                    .build()
                val mediaSource = if (stream.isHls) {
                    HlsMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                } else {
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
                }
                player.setMediaSource(mediaSource)
                player.volume = 1.0f
                player.prepare()
                player.playWhenReady = true
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Leave player stopped cleanly if network fails in background
            }
        }
    }
}
