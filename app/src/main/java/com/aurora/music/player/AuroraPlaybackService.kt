package com.aurora.music.player

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.flow.StateFlow

class AuroraPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = AuroraPlayerHolder.getOrCreatePlayer(applicationContext)
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
object AuroraPlayerHolder {
    @Volatile
    private var exoPlayer: ExoPlayer? = null

    val spatialProcessor: AuroraSpatialAudioProcessor = AuroraSpatialAudioProcessor()

    val audioEnergy: StateFlow<Float> = spatialProcessor.audioEnergy

    fun resetAudioEnergy() {
        spatialProcessor.resetEnergy()
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        return exoPlayer ?: synchronized(this) {
            exoPlayer ?: run {
                val appCtx = context.applicationContext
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
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        true,
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .build()
                    .also { exoPlayer = it }
            }
        }
    }
}
