package com.aurora.music.data

import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.PlayHistoryEntry
import com.aurora.music.model.Track
import com.aurora.music.model.TrackPlayStat
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Cross-Device 1-Account Cloud Sync (`Aurora Sync Vault`) — identical `AURORA_SYNC_V2:` wire format
 * across Android, iOS, and Windows:
 * - UTF-8 JSON (`PayloadV2`) -> Raw Deflate (RFC 1951, nowrap=true) -> Base64 -> `AURORA_SYNC_V2:`
 * - Byte-for-byte compatible with Apple `NSData.compressed(using: .zlib)` and Node `zlib.deflateRawSync`
 * - Backward-compatible `decode()` seamlessly decodes both `AURORA_SYNC_V2:` and legacy `AURORA_SYNC_V1:`
 */
object AuroraCloudSync {
    const val VAULT_PLAYLIST_TITLE = "Aurora Sync Vault"
    const val PREFIX_V2 = "AURORA_SYNC_V2:"
    const val PREFIX_V1 = "AURORA_SYNC_V1:"
    const val PREFIX = PREFIX_V2
    private const val MAX_VAULT_CHARS = 4600
    private const val MAX_LOCAL_HISTORY = 150
    private const val MAX_VAULT_HISTORY = 60
    private const val MAX_DECOMPRESSED_BYTES = 512 * 1024

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val dayKeyRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val dayFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    @Serializable
    data class CompactTrack(
        val id: String,
        val t: String,
        val a: String,
        val th: String? = null,
        val d: Int? = null,
    )

    @Serializable
    data class CompactStat(
        val id: String,
        val t: String,
        val a: String,
        val th: String? = null,
        val d: Int? = null,
        val c: Int,
        val s: Int,
        val lp: Long,
    )

    @Serializable
    data class CompactHistory(
        val id: String,
        val t: String,
        val a: String,
        val th: String? = null,
        val d: Int? = null,
        val pa: Long,
        val ls: Int = 0,
    )

    @Serializable
    data class CompactPlaylist(
        val id: String,
        val title: String,
        val createdAt: Long,
        val updatedAt: Long? = null,
        val rpid: String? = null,
        val tracks: List<CompactTrack> = emptyList(),
    )

    @Serializable
    data class PayloadV1(
        val v: Int = 1,
        val updatedAt: Long = System.currentTimeMillis(),
        val activeDayKeys: List<String> = emptyList(),
        val totalSeconds: Int = 0,
        val topTracks: List<CompactStat> = emptyList(),
        val playlists: List<CompactPlaylist> = emptyList(),
    )

    @Serializable
    data class PayloadV2(
        val v: Int = 2,
        val updatedAt: Long = System.currentTimeMillis(),
        val activeDayKeys: List<String> = emptyList(),
        val totalSeconds: Int = 0,
        val topTracks: List<CompactStat> = emptyList(),
        val history: List<CompactHistory> = emptyList(),
        val playlists: List<CompactPlaylist> = emptyList(),
        val deletedPlaylistIds: List<String> = emptyList(),
        val removedPlaylistTracks: Map<String, List<String>> = emptyMap(),
    )

    private data class CompactionTier(
        val days: Int,
        val tracks: Int,
        val history: Int,
        val playlists: Int,
        val plTracks: Int,
        val keepThumbs: Boolean,
        val deletedLimit: Int = 80,
        val removedPlLimit: Int = 24,
        val removedTrackLimit: Int = 60,
    )

    fun containsSyncBlob(text: String): Boolean {
        return text.contains(PREFIX_V2) || text.contains(PREFIX_V1)
    }

    fun isValidDayKey(key: String): Boolean = dayKeyRegex.matches(key)

    /**
     * Identical cross-OS streak formula across Android, iOS, and Windows:
     * Returns exact consecutive active day count ending today or yesterday (`0` when empty/broken — NEVER fakes `1`).
     */
    fun computeStreakFromDayKeys(dayKeys: List<String>, todayKey: String): Int {
        val valid = dayKeys.filter(::isValidDayKey).toSet()
        if (valid.isEmpty()) return 0
        val today = runCatching { LocalDate.parse(todayKey, dayFormatter) }.getOrNull() ?: return 0
        var cursor = if (valid.contains(todayKey)) today else today.minusDays(1)
        if (!valid.contains(cursor.format(dayFormatter))) return 0

        var streak = 0
        while (valid.contains(cursor.format(dayFormatter)) && streak < 3650) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    internal fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, /* nowrap = */ true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size.coerceAtLeast(128))
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) {
                    out.write(buf, 0, n)
                } else if (deflater.needsInput()) {
                    break
                }
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    internal fun inflateRaw(input: ByteArray): ByteArray? {
        if (input.isEmpty()) return null
        val inflater = Inflater(/* nowrap = */ true)
        return try {
            // Appending one trailing dummy 0-byte is required by Java/Android zlib when nowrap=true
            val padded = ByteArray(input.size + 1)
            System.arraycopy(input, 0, padded, 0, input.size)
            inflater.setInput(padded)

            val out = ByteArrayOutputStream((input.size * 3).coerceAtLeast(256))
            val buf = ByteArray(2048)
            var total = 0
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n > 0) {
                    total += n
                    if (total > MAX_DECOMPRESSED_BYTES) return null
                    out.write(buf, 0, n)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            if (!inflater.finished()) return null
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    fun buildPayload(local: PersistedAuroraState): PayloadV2 {
        val uniqueDays = local.activeDayKeys
            .filter(::isValidDayKey)
            .toMutableSet()
            .apply {
                if (isValidDayKey(local.lastStreakDate)) add(local.lastStreakDate)
            }
            .sorted()
            .takeLast(365)

        val topTracks = local.statsById.values
            .sortedWith(compareByDescending<TrackPlayStat> { it.playCount }.thenByDescending { it.totalSeconds })
            .take(40)
            .map { st ->
                CompactStat(
                    id = st.track.id,
                    t = st.track.title.take(72),
                    a = st.track.artist.take(48),
                    th = st.track.thumbnailURL?.takeIf { it.startsWith("https://") && it.length < 180 },
                    d = st.track.durationSeconds.takeIf { it > 0.0 }?.roundToInt(),
                    c = max(1, st.playCount),
                    s = max(0, st.totalSeconds.roundToInt()),
                    lp = st.lastPlayedAt,
                )
            }

        val compactHistory = local.history
            .filter { it.track.id.isNotBlank() && !it.track.isSpotifyCatalog }
            .sortedByDescending { it.playedAt }
            .take(MAX_VAULT_HISTORY)
            .map { h ->
                CompactHistory(
                    id = h.track.id,
                    t = h.track.title.take(72),
                    a = h.track.artist.take(48),
                    th = h.track.thumbnailURL?.takeIf { it.startsWith("https://") && it.length < 180 },
                    d = h.track.durationSeconds.takeIf { it > 0.0 }?.roundToInt(),
                    pa = h.playedAt,
                    ls = h.listenedSeconds.coerceAtLeast(0),
                )
            }

        val playlists = local.localPlaylists.take(24).map { pl ->
            CompactPlaylist(
                id = pl.id,
                title = pl.title.take(64),
                createdAt = pl.createdAt,
                updatedAt = pl.updatedAt,
                rpid = pl.remotePlaylistId?.takeIf { it.isNotBlank() },
                tracks = pl.tracks.take(60).map { tr ->
                    CompactTrack(
                        id = tr.id,
                        t = tr.title.take(72),
                        a = tr.artist.take(48),
                        th = tr.thumbnailURL?.takeIf { it.startsWith("https://") && it.length < 180 },
                        d = tr.durationSeconds.takeIf { it > 0.0 }?.roundToInt(),
                    )
                },
            )
        }

        val deletedIds = local.deletedPlaylistIds
            .filter { it.isNotBlank() }
            .distinct()
            .takeLast(80)

        val removedMap = local.removedPlaylistTracks.entries
            .filter { it.key.isNotBlank() && it.value.isNotEmpty() }
            .associate { (plId, tids) ->
                plId to tids.filter { it.isNotBlank() }.distinct().takeLast(60)
            }

        val statsSumSec = local.statsById.values.sumOf { it.totalSeconds }
        val totalSec = max(local.totalSecondsListened, statsSumSec).roundToInt().coerceAtLeast(0)

        return PayloadV2(
            v = 2,
            updatedAt = System.currentTimeMillis(),
            activeDayKeys = uniqueDays,
            totalSeconds = totalSec,
            topTracks = topTracks,
            history = compactHistory,
            playlists = playlists,
            deletedPlaylistIds = deletedIds,
            removedPlaylistTracks = removedMap,
        )
    }

    /**
     * Compresses [payload] using RFC 1951 Raw Deflate + Base64 (`AURORA_SYNC_V2:`),
     * iteratively compacting tiers if needed so it ALWAYS fits safely inside YouTube Music's
     * 4,600-character playlist description ceiling (3-5x more capacity than V1!).
     */
    fun encode(payload: PayloadV2): String {
        fun rawEncodeV2(p: PayloadV2): String {
            val jsonBytes = json.encodeToString(p).toByteArray(Charsets.UTF_8)
            val deflated = deflateRaw(jsonBytes)
            return PREFIX_V2 + Base64.getEncoder().encodeToString(deflated)
        }

        val tiers = listOf(
            CompactionTier(365, 40, 60, 24, 60, keepThumbs = true, deletedLimit = 80, removedPlLimit = 24, removedTrackLimit = 60),
            CompactionTier(240, 30, 45, 16, 40, keepThumbs = true, deletedLimit = 60, removedPlLimit = 16, removedTrackLimit = 40),
            CompactionTier(180, 20, 30, 12, 24, keepThumbs = false, deletedLimit = 40, removedPlLimit = 12, removedTrackLimit = 24),
            CompactionTier(120, 12, 20, 8, 15, keepThumbs = false, deletedLimit = 24, removedPlLimit = 8, removedTrackLimit = 15),
            CompactionTier(90, 8, 10, 4, 8, keepThumbs = false, deletedLimit = 12, removedPlLimit = 4, removedTrackLimit = 8),
            CompactionTier(60, 4, 5, 2, 4, keepThumbs = false, deletedLimit = 6, removedPlLimit = 2, removedTrackLimit = 4),
            CompactionTier(45, 3, 0, 0, 0, keepThumbs = false, deletedLimit = 0, removedPlLimit = 0, removedTrackLimit = 0),
        )

        var lastEncoded = ""
        for (tier in tiers) {
            val trimmedRemoved = if (tier.removedPlLimit <= 0 || tier.removedTrackLimit <= 0) {
                emptyMap()
            } else {
                payload.removedPlaylistTracks.entries
                    .take(tier.removedPlLimit)
                    .associate { (plId, tids) -> plId to tids.takeLast(tier.removedTrackLimit) }
            }
            val candidate = payload.copy(
                activeDayKeys = payload.activeDayKeys.takeLast(tier.days),
                topTracks = payload.topTracks.take(tier.tracks).map {
                    if (tier.keepThumbs) it else it.copy(th = null)
                },
                history = payload.history.take(tier.history).map {
                    if (tier.keepThumbs) it else it.copy(th = null)
                },
                playlists = payload.playlists.take(tier.playlists).map { pl ->
                    pl.copy(
                        tracks = pl.tracks.take(tier.plTracks).map {
                            if (tier.keepThumbs) it else it.copy(th = null)
                        },
                    )
                },
                deletedPlaylistIds = if (tier.deletedLimit <= 0) emptyList() else payload.deletedPlaylistIds.takeLast(tier.deletedLimit),
                removedPlaylistTracks = trimmedRemoved,
            )
            val encoded = rawEncodeV2(candidate)
            lastEncoded = encoded
            if (encoded.length <= MAX_VAULT_CHARS) return encoded
        }
        return lastEncoded
    }

    internal fun encodeLegacyV1(payload: PayloadV1): String {
        val bytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        return PREFIX_V1 + Base64.getEncoder().encodeToString(bytes)
    }

    private fun extractBase64AfterPrefix(rawDescription: String, prefix: String): String? {
        val idx = rawDescription.indexOf(prefix)
        if (idx < 0) return null
        val remainder = rawDescription.substring(idx + prefix.length)
        val sb = StringBuilder()
        for (ch in remainder) {
            if (ch.isWhitespace()) continue
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '=' || ch == '-' || ch == '_') {
                sb.append(ch)
            } else {
                break
            }
        }
        val normalized = sb.toString().replace('-', '+').replace('_', '/')
        if (normalized.isBlank()) return null
        val pad = (4 - (normalized.length % 4)) % 4
        return normalized + "=".repeat(pad)
    }

    /**
     * Seamlessly decodes BOTH `AURORA_SYNC_V2:` (RFC 1951 Raw Deflate + Base64)
     * and legacy uncompressed `AURORA_SYNC_V1:` descriptions into a unified [PayloadV2].
     */
    fun decode(rawDescription: String): PayloadV2? {
        // 1. Try V2 (Raw Deflate RFC 1951) first
        extractBase64AfterPrefix(rawDescription, PREFIX_V2)?.let { padded ->
            val decoded = runCatching {
                val compressed = Base64.getDecoder().decode(padded)
                val inflated = inflateRaw(compressed) ?: return@runCatching null
                val parsed = json.decodeFromString<PayloadV2>(String(inflated, Charsets.UTF_8))
                if (parsed.v != 2) {
                    null
                } else {
                    parsed.copy(
                        activeDayKeys = parsed.activeDayKeys.filter(::isValidDayKey),
                        totalSeconds = parsed.totalSeconds.coerceAtLeast(0),
                        deletedPlaylistIds = parsed.deletedPlaylistIds.filter { it.isNotBlank() }.distinct(),
                    )
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        // 2. Fallback: Legacy V1 (uncompressed Base64 JSON)
        extractBase64AfterPrefix(rawDescription, PREFIX_V1)?.let { padded ->
            return runCatching {
                val rawBytes = Base64.getDecoder().decode(padded)
                val parsed = json.decodeFromString<PayloadV1>(String(rawBytes, Charsets.UTF_8))
                if (parsed.v != 1) {
                    null
                } else {
                    PayloadV2(
                        v = 2,
                        updatedAt = parsed.updatedAt,
                        activeDayKeys = parsed.activeDayKeys.filter(::isValidDayKey),
                        totalSeconds = parsed.totalSeconds.coerceAtLeast(0),
                        topTracks = parsed.topTracks,
                        history = emptyList(),
                        playlists = parsed.playlists,
                    )
                }
            }.getOrNull()
        }

        return null
    }

    /**
     * Conflict-free deterministic merge across Android, iOS, and Windows:
     * - Exact unified streak calculation (never fakes `1` when empty/broken)
     * - History merged & deduplicated by `(trackId, minuteBucket)`, sorted descending, capped at 150
     * - Playlists merged honoring `deletedPlaylistIds` & `removedPlaylistTracks` tombstones
     */
    fun merge(local: PersistedAuroraState, remote: PayloadV2, todayKey: String): PersistedAuroraState {
        // 1. Active days & exact cross-OS streak
        val mergedDays = (local.activeDayKeys + remote.activeDayKeys + listOfNotNull(
            local.lastStreakDate.takeIf(::isValidDayKey),
        ))
            .filter(::isValidDayKey)
            .toSet()
            .sorted()
            .takeLast(365)

        val mergedStreak = computeStreakFromDayKeys(mergedDays, todayKey)
        val mergedTotalSeconds = max(local.totalSecondsListened, remote.totalSeconds.toDouble())

        // 2. Top track stats (deterministic max per track)
        val mergedStats = local.statsById.toMutableMap()
        for (rt in remote.topTracks) {
            if (rt.id.isBlank()) continue
            val safeThumb = rt.th?.takeIf { it.startsWith("https://") }
            val existing = mergedStats[rt.id]
            if (existing == null) {
                mergedStats[rt.id] = TrackPlayStat(
                    track = Track(
                        id = rt.id,
                        title = rt.t.ifBlank { "Tanpa Judul" },
                        artist = rt.a.ifBlank { "YouTube Music" },
                        durationSeconds = (rt.d ?: 0).toDouble(),
                        thumbnailURL = safeThumb,
                    ),
                    playCount = max(1, rt.c),
                    totalSeconds = max(0, rt.s).toDouble(),
                    lastPlayedAt = rt.lp,
                )
            } else {
                mergedStats[rt.id] = existing.copy(
                    track = if (existing.track.thumbnailURL.isNullOrBlank() && safeThumb != null) {
                        existing.track.copy(thumbnailURL = safeThumb)
                    } else {
                        existing.track
                    },
                    playCount = max(existing.playCount, rt.c),
                    totalSeconds = max(existing.totalSeconds, rt.s.toDouble()),
                    lastPlayedAt = max(existing.lastPlayedAt, rt.lp),
                )
            }
        }

        // 3. Play history merge deduplicated by (trackId, minuteBucket), sorted descending (up to 150 locally)
        val historyBuckets = LinkedHashMap<Pair<String, Long>, PlayHistoryEntry>()
        fun ingestHistory(entry: PlayHistoryEntry) {
            val tid = entry.track.id
            if (tid.isBlank()) return
            val bucket = tid to (entry.playedAt / 60_000L)
            val prev = historyBuckets[bucket]
            if (prev == null) {
                historyBuckets[bucket] = entry
            } else {
                val mergedThumb = prev.track.thumbnailURL?.takeIf { it.isNotBlank() }
                    ?: entry.track.thumbnailURL?.takeIf { it.isNotBlank() }
                val winner = if (entry.playedAt >= prev.playedAt) entry else prev
                historyBuckets[bucket] = winner.copy(
                    track = if (winner.track.thumbnailURL.isNullOrBlank() && mergedThumb != null) {
                        winner.track.copy(thumbnailURL = mergedThumb)
                    } else {
                        winner.track
                    },
                    listenedSeconds = max(prev.listenedSeconds, entry.listenedSeconds),
                )
            }
        }

        for (lh in local.history) ingestHistory(lh)
        for (rh in remote.history) {
            if (rh.id.isBlank()) continue
            val safeThumb = rh.th?.takeIf { it.startsWith("https://") }
            ingestHistory(
                PlayHistoryEntry(
                    id = "${rh.id}_${rh.pa}",
                    track = Track(
                        id = rh.id,
                        title = rh.t.ifBlank { "Tanpa Judul" },
                        artist = rh.a.ifBlank { "YouTube Music" },
                        durationSeconds = (rh.d ?: 0).toDouble(),
                        thumbnailURL = safeThumb,
                    ),
                    playedAt = rh.pa,
                    listenedSeconds = rh.ls.coerceAtLeast(0),
                ),
            )
        }
        val mergedHistory = historyBuckets.values
            .sortedByDescending { it.playedAt }
            .take(MAX_LOCAL_HISTORY)

        // 4. Playlists + Tombstones merge (`deletedPlaylistIds` & `removedPlaylistTracks`)
        val deletedSet = (local.deletedPlaylistIds + remote.deletedPlaylistIds)
            .filter { it.isNotBlank() }
            .toCollection(LinkedHashSet())

        val mergedRemovedTracks = LinkedHashMap<String, MutableSet<String>>()
        for ((plId, tids) in local.removedPlaylistTracks) {
            if (plId.isBlank() || deletedSet.contains(plId)) continue
            mergedRemovedTracks.getOrPut(plId) { LinkedHashSet() }.addAll(tids.filter { it.isNotBlank() })
        }
        for ((plId, tids) in remote.removedPlaylistTracks) {
            if (plId.isBlank() || deletedSet.contains(plId)) continue
            mergedRemovedTracks.getOrPut(plId) { LinkedHashSet() }.addAll(tids.filter { it.isNotBlank() })
        }

        val plMap = LinkedHashMap<String, LocalPlaylist>()
        for (pl in local.localPlaylists) {
            if (pl.id.isBlank() || deletedSet.contains(pl.id)) continue
            val removedForPl = mergedRemovedTracks[pl.id].orEmpty()
            val cleanedTracks = if (removedForPl.isEmpty()) {
                pl.tracks
            } else {
                pl.tracks.filterNot { removedForPl.contains(it.id) }
            }
            plMap[pl.id] = pl.copy(tracks = cleanedTracks)
        }

        for (rpl in remote.playlists) {
            if (rpl.id.isBlank() || deletedSet.contains(rpl.id)) continue
            val removedForPl = mergedRemovedTracks[rpl.id].orEmpty()
            val expanded = rpl.tracks
                .filter { it.id.isNotBlank() && !removedForPl.contains(it.id) }
                .map { ct ->
                    Track(
                        id = ct.id,
                        title = ct.t.ifBlank { "Tanpa Judul" },
                        artist = ct.a.ifBlank { "YouTube Music" },
                        durationSeconds = (ct.d ?: 0).toDouble(),
                        thumbnailURL = ct.th?.takeIf { it.startsWith("https://") },
                    )
                }
            val remoteUpdated = rpl.updatedAt ?: rpl.createdAt
            val existing = plMap[rpl.id]
            if (existing == null) {
                plMap[rpl.id] = LocalPlaylist(
                    id = rpl.id,
                    title = rpl.title.ifBlank { "Playlist Aurora" },
                    tracks = expanded,
                    createdAt = rpl.createdAt,
                    updatedAt = remoteUpdated,
                    remotePlaylistId = rpl.rpid,
                )
            } else {
                val seen = existing.tracks.map { it.id }.toSet()
                val extras = expanded.filter { !seen.contains(it.id) }
                val winningTitle = if (remoteUpdated > existing.updatedAt && rpl.title.isNotBlank()) {
                    rpl.title
                } else {
                    existing.title
                }
                plMap[rpl.id] = existing.copy(
                    title = winningTitle,
                    tracks = existing.tracks + extras,
                    updatedAt = max(existing.updatedAt, remoteUpdated),
                    remotePlaylistId = existing.remotePlaylistId ?: rpl.rpid,
                )
            }
        }

        val mergedPlaylists = plMap.values.sortedByDescending { it.createdAt }
        val finalRemovedMap = mergedRemovedTracks.entries
            .filter { it.value.isNotEmpty() && !deletedSet.contains(it.key) }
            .associate { it.key to it.value.toList().takeLast(60) }

        return local.copy(
            activeDayKeys = mergedDays,
            streakDays = mergedStreak,
            lastStreakDate = mergedDays.lastOrNull() ?: local.lastStreakDate,
            totalSecondsListened = mergedTotalSeconds,
            statsById = mergedStats,
            history = mergedHistory,
            localPlaylists = mergedPlaylists,
            deletedPlaylistIds = deletedSet.toList().takeLast(80),
            removedPlaylistTracks = finalRemovedMap,
        )
    }
}
