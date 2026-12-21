package com.aurora.music.data

import android.content.Context
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.OfflineTrackRecord
import com.aurora.music.model.PlayHistoryEntry
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.ShuffleMode
import com.aurora.music.model.Track
import com.aurora.music.model.TrackPlayStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class PersistedAuroraState(
    val likedTracks: List<Track> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val offlineTracks: List<OfflineTrackRecord> = emptyList(),
    val history: List<PlayHistoryEntry> = emptyList(),
    val statsById: Map<String, TrackPlayStat> = emptyMap(),
    val activeDayKeys: List<String> = emptyList(),
    val streakDays: Int = 0,
    val lastStreakDate: String = "",
    val totalSecondsListened: Double = 0.0,
    val autoSyncAccount: Boolean = true,
    val liquidGlass: LiquidGlassConfig = LiquidGlassConfig(),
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
    val maxImageCacheMb: Int = 80,
    val maxOfflineMb: Int = 500,
    val autoplayEnabled: Boolean = true,
    val lyricsTimingOffsetSeconds: Float = 0f,
    val mixAudioInBackground: Boolean = true,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val pinnedPlaylistIds: List<String> = emptyList(),
    val deletedPlaylistIds: List<String> = emptyList(),
    val removedPlaylistTracks: Map<String, List<String>> = emptyMap(),
)

class OfflineAndStatsStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        prettyPrint = false
    }
    private val stateFile = File(context.filesDir, "aurora_state_v1.json")
    private val offlineDir = File(context.filesDir, "offline_audio").apply { mkdirs() }
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val pendingState = AtomicReference<PersistedAuroraState?>(null)
    private val writeScheduled = AtomicBoolean(false)

    fun load(): PersistedAuroraState {
        if (!stateFile.exists()) return PersistedAuroraState()
        return runCatching {
            val loaded = json.decodeFromString<PersistedAuroraState>(stateFile.readText())
            val validOffline = loaded.offlineTracks.filter { File(it.localPath).exists() }
            val lg = loaded.liquidGlass
            val migratedLg = if (
                (lg.refraction == 18f && lg.chromatic == 10f && lg.bezelWidth == 26f && lg.loupePop == 1.18f) ||
                (lg.refraction == 13f && lg.chromatic == 6f && lg.bezelWidth == 20f && lg.loupePop == 1.06f && lg.jelly == 0.70f)
            ) {
                LiquidGlassConfig(
                    alwaysShowLens = lg.alwaysShowLens,
                    overLight = lg.overLight,
                    labels = lg.labels,
                )
            } else {
                lg
            }
            loaded.copy(offlineTracks = validOffline, liquidGlass = migratedLg)
        }.getOrElse { PersistedAuroraState() }
    }

    fun save(state: PersistedAuroraState) {
        pendingState.set(state)
        schedulePendingWrite()
    }

    private fun schedulePendingWrite() {
        if (!writeScheduled.compareAndSet(false, true)) return
        ioExecutor.execute {
            try {
                while (true) {
                    val latest = pendingState.getAndSet(null) ?: break
                    runCatching {
                        val snapshot = json.encodeToString(latest)
                        writeTextAtomically(stateFile, snapshot)
                    }
                }
            } finally {
                writeScheduled.set(false)
                if (pendingState.get() != null) {
                    schedulePendingWrite()
                }
            }
        }
    }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun yesterdayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - 86_400_000L))

    suspend fun downloadOfflineTrack(
        track: Track,
        quality: AudioQuality,
        ytClient: YTMusicClient,
    ): OfflineTrackRecord = withContext(Dispatchers.IO) {
        val stream = ytClient.resolveMp4AudioStream(track.id, quality)
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val req = Request.Builder()
            .url(stream.streamUrl)
            .header("User-Agent", stream.userAgent)
            .build()

        var isMp4 = isMp4AudioFormat(stream.mimeType, stream.badge)
        val tempFile = File(offlineDir, "$safeId.download.tmp")
        try {
            ytClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Gagal mengunduh file audio (${resp.code})")
                val contentType = resp.header("Content-Type").orEmpty()
                val effectiveMime = stream.mimeType.ifBlank { contentType }
                isMp4 = isMp4AudioFormat(effectiveMime, stream.badge)
                val body = resp.body ?: throw IllegalStateException("Stream audio kosong")
                tempFile.outputStream().use { out -> body.byteStream().copyTo(out) }
            }

            val ext = if (isMp4) "m4a" else "webm"
            val staleExt = if (isMp4) "webm" else "m4a"
            val destFile = File(offlineDir, "$safeId.$ext")
            moveFileAtomically(tempFile, destFile)
            runCatching { File(offlineDir, "$safeId.$staleExt").delete() }

            // Normalize fragmented MP4 duration ONLY when the file is actually MP4/M4A
            if (isMp4) {
                MP4DurationNormalizer.normalizeFile(destFile)
            }

            OfflineTrackRecord(
                id = track.id,
                track = track,
                localPath = destFile.absolutePath,
                fileSizeBytes = destFile.length(),
                downloadedAt = System.currentTimeMillis(),
            )
        } finally {
            if (tempFile.exists()) {
                runCatching { tempFile.delete() }
            }
        }
    }

    fun deleteOfflineFile(localPath: String) {
        runCatching { File(localPath).delete() }
    }

    /**
     * Enforces [maxOfflineMb] by deleting oldest-downloaded offline audio files first.
     * `maxOfflineMb <= 0` means unlimited ("Tanpa Batas").
     * Returns `(keptRecords, evictedCount)`.
     */
    fun enforceOfflineStorageLimit(
        tracks: List<OfflineTrackRecord>,
        maxOfflineMb: Int,
    ): Pair<List<OfflineTrackRecord>, Int> {
        if (maxOfflineMb <= 0 || tracks.isEmpty()) return tracks to 0
        val maxBytes = maxOfflineMb.toLong() * 1024L * 1024L
        val (kept, evicted) = selectOfflineTracksWithinLimit(tracks, maxBytes)
        for (rec in evicted) {
            deleteOfflineFile(rec.localPath)
        }
        return kept to evicted.size
    }

    companion object {
        /**
         * Builds true time-windowed top tracks (e.g. 7-day Weekly / 30-day Monthly Smart Collections)
         * strictly from real `playedAt` timestamps in [history] (and recent [statsById] entries within
         * the window after cross-device sync) — NEVER blindly slicing the all-time play list!
         */
        fun buildTimeWindowTopTracks(
            history: List<PlayHistoryEntry>,
            statsById: Map<String, TrackPlayStat>,
            windowDays: Int,
            nowMs: Long = System.currentTimeMillis(),
            limit: Int = 25,
        ): List<Track> {
            val cutoffMs = nowMs - windowDays.coerceAtLeast(1).toLong() * 86_400_000L
            data class WindowBucket(
                val track: Track,
                var plays: Int,
                var listenedSec: Int,
                var lastPlayedAt: Long,
            )

            val buckets = linkedMapOf<String, WindowBucket>()
            for (entry in history) {
                if (entry.playedAt < cutoffMs) continue
                val existing = buckets[entry.track.id]
                if (existing == null) {
                    buckets[entry.track.id] = WindowBucket(
                        track = entry.track,
                        plays = 1,
                        listenedSec = entry.listenedSeconds.coerceAtLeast(0),
                        lastPlayedAt = entry.playedAt,
                    )
                } else {
                    existing.plays += 1
                    existing.listenedSec += entry.listenedSeconds.coerceAtLeast(0)
                    if (entry.playedAt > existing.lastPlayedAt) {
                        existing.lastPlayedAt = entry.playedAt
                    }
                }
            }

            // Include recently synced stats whose lastPlayedAt falls inside the window if missing from local history
            for (stat in statsById.values) {
                if (stat.lastPlayedAt < cutoffMs) continue
                if (!buckets.containsKey(stat.track.id)) {
                    buckets[stat.track.id] = WindowBucket(
                        track = stat.track,
                        plays = 1,
                        listenedSec = stat.totalSeconds.toInt().coerceAtLeast(0),
                        lastPlayedAt = stat.lastPlayedAt,
                    )
                }
            }

            return buckets.values
                .sortedWith(
                    compareByDescending<WindowBucket> { it.plays }
                        .thenByDescending { it.listenedSec }
                        .thenByDescending { it.lastPlayedAt },
                )
                .take(limit)
                .map { it.track }
        }

        internal fun selectOfflineTracksWithinLimit(
            tracks: List<OfflineTrackRecord>,
            maxBytes: Long,
        ): Pair<List<OfflineTrackRecord>, List<OfflineTrackRecord>> {
            if (maxBytes <= 0L || tracks.isEmpty()) return tracks to emptyList()
            val total = tracks.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
            if (total <= maxBytes) return tracks to emptyList()

            // Sort oldest first so we evict the stalest offline downloads first while preserving newest
            val oldestFirst = tracks.sortedBy { it.downloadedAt }
            var currentBytes = total
            val evictedIds = HashSet<String>()
            val evicted = mutableListOf<OfflineTrackRecord>()
            for (rec in oldestFirst) {
                if (currentBytes <= maxBytes) break
                // Always keep at least the newest single downloaded track if its file alone > limit
                if (evicted.size >= tracks.size - 1) break
                evictedIds.add(rec.id)
                evicted.add(rec)
                currentBytes -= rec.fileSizeBytes.coerceAtLeast(0L)
            }
            val kept = tracks.filterNot { evictedIds.contains(it.id) }
            return kept to evicted
        }

        internal fun isMp4AudioFormat(mimeType: String, badge: String = ""): Boolean {
            val mime = mimeType.lowercase(Locale.US)
            if (mime.contains("webm") || mime.contains("opus") || mime.contains("ogg")) return false
            if (mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")) return true
            return !badge.contains("OPUS", ignoreCase = true)
        }

        internal fun moveFileAtomically(source: File, target: File) {
            try {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                try {
                    Files.move(
                        source.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: Exception) {
                    if (!source.renameTo(target)) {
                        source.copyTo(target, overwrite = true)
                        runCatching { source.delete() }
                    }
                }
            }
        }

        internal fun writeTextAtomically(target: File, content: String) {
            val parent = target.parentFile ?: File(".")
            if (!parent.exists()) parent.mkdirs()
            val tmpFile = File(parent, "${target.name}.tmp")
            tmpFile.outputStream().use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            moveFileAtomically(tmpFile, target)
        }
    }
}
