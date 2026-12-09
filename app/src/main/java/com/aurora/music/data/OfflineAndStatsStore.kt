package com.aurora.music.data

import android.content.Context
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.OfflineTrackRecord
import com.aurora.music.model.PlayHistoryEntry
import com.aurora.music.model.Track
import com.aurora.music.model.TrackPlayStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class PersistedAuroraState(
    val likedTracks: List<Track> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val offlineTracks: List<OfflineTrackRecord> = emptyList(),
    val history: List<PlayHistoryEntry> = emptyList(),
    val statsById: Map<String, TrackPlayStat> = emptyMap(),
    val activeDayKeys: List<String> = emptyList(),
    val streakDays: Int = 1,
    val lastStreakDate: String = "",
    val totalSecondsListened: Double = 0.0,
    val autoSyncAccount: Boolean = true,
    val liquidGlass: LiquidGlassConfig = LiquidGlassConfig(),
)

class OfflineAndStatsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val stateFile = File(context.filesDir, "aurora_state_v1.json")
    private val offlineDir = File(context.filesDir, "offline_audio").apply { mkdirs() }
    private val ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun load(): PersistedAuroraState {
        if (!stateFile.exists()) return PersistedAuroraState()
        return runCatching {
            val loaded = json.decodeFromString<PersistedAuroraState>(stateFile.readText())
            val validOffline = loaded.offlineTracks.filter { File(it.localPath).exists() }
            loaded.copy(offlineTracks = validOffline)
        }.getOrElse { PersistedAuroraState() }
    }

    fun save(state: PersistedAuroraState) {
        val snapshot = runCatching { json.encodeToString(state) }.getOrNull() ?: return
        ioExecutor.execute {
            runCatching { stateFile.writeText(snapshot) }
        }
    }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun yesterdayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 86_400_000L))

    suspend fun downloadOfflineTrack(
        track: Track,
        quality: AudioQuality,
        ytClient: YTMusicClient,
    ): OfflineTrackRecord = withContext(Dispatchers.IO) {
        val stream = ytClient.resolveAudioStream(track.id, quality, forceRefresh = false)
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val destFile = File(offlineDir, "$safeId.m4a")
        val req = Request.Builder()
            .url(stream.streamUrl)
            .header("User-Agent", stream.userAgent)
            .build()

        ytClient.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Gagal mengunduh file audio (${resp.code})")
            val body = resp.body ?: throw IllegalStateException("Stream audio kosong")
            destFile.outputStream().use { out -> body.byteStream().copyTo(out) }
        }

        // Normalize fragmented MP4 duration so ExoPlayer reports exact 1.0x length
        MP4DurationNormalizer.normalizeFile(destFile)

        OfflineTrackRecord(
            id = track.id,
            track = track,
            localPath = destFile.absolutePath,
            fileSizeBytes = destFile.length(),
            downloadedAt = System.currentTimeMillis(),
        )
    }

    fun deleteOfflineFile(localPath: String) {
        runCatching { File(localPath).delete() }
    }
}
