package com.aurora.music.data

import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.Track
import com.aurora.music.model.TrackPlayStat
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Cross-Device 1-Account Cloud Sync (`Aurora Sync Vault`) — identical `AURORA_SYNC_V1:` wire format
 * across Windows, iOS, and Android.
 */
object AuroraCloudSync {
    const val VAULT_PLAYLIST_TITLE = "Aurora Sync Vault"
    const val PREFIX = "AURORA_SYNC_V1:"
    private const val MAX_VAULT_CHARS = 4600

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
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
    data class CompactPlaylist(
        val id: String,
        val title: String,
        val createdAt: Long,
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

    private data class CompactionTier(
        val days: Int,
        val tracks: Int,
        val playlists: Int,
        val plTracks: Int,
        val keepThumbs: Boolean,
    )

    fun isValidDayKey(key: String): Boolean = dayKeyRegex.matches(key)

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

    fun buildPayload(local: PersistedAuroraState): PayloadV1 {
        val uniqueDays = local.activeDayKeys
            .filter(::isValidDayKey)
            .toMutableSet()
            .apply {
                if (isValidDayKey(local.lastStreakDate)) add(local.lastStreakDate)
            }
            .sorted()
            .takeLast(180)

        val topTracks = local.statsById.values
            .sortedWith(compareByDescending<TrackPlayStat> { it.playCount }.thenByDescending { it.totalSeconds })
            .take(28)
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

        val playlists = local.localPlaylists.take(10).map { pl ->
            CompactPlaylist(
                id = pl.id,
                title = pl.title.take(48),
                createdAt = pl.createdAt,
                tracks = pl.tracks.take(24).map { tr ->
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

        val statsSumSec = local.statsById.values.sumOf { it.totalSeconds }
        val totalSec = max(local.totalSecondsListened, statsSumSec).roundToInt().coerceAtLeast(0)

        return PayloadV1(
            v = 1,
            updatedAt = System.currentTimeMillis(),
            activeDayKeys = uniqueDays,
            totalSeconds = totalSec,
            topTracks = topTracks,
            playlists = playlists,
        )
    }

    /**
     * Iteratively compacts payload across tiers so the encoded description ALWAYS fits
     * safely below YouTube Music's 5,000-character playlist description limit.
     */
    fun encode(payload: PayloadV1): String {
        fun rawEncode(p: PayloadV1): String {
            val bytes = json.encodeToString(p).toByteArray(Charsets.UTF_8)
            return PREFIX + Base64.getEncoder().encodeToString(bytes)
        }
        val tiers = listOf(
            CompactionTier(180, 28, 10, 24, true),
            CompactionTier(180, 16, 6, 10, true),
            CompactionTier(120, 12, 4, 8, false),
            CompactionTier(90, 8, 3, 5, false),
            CompactionTier(60, 5, 1, 4, false),
            CompactionTier(45, 3, 0, 0, false),
        )
        var lastEncoded = ""
        for (tier in tiers) {
            val candidate = payload.copy(
                activeDayKeys = payload.activeDayKeys.takeLast(tier.days),
                topTracks = payload.topTracks.take(tier.tracks).map {
                    if (tier.keepThumbs) it else it.copy(th = null)
                },
                playlists = payload.playlists.take(tier.playlists).map { pl ->
                    pl.copy(
                        tracks = pl.tracks.take(tier.plTracks).map {
                            if (tier.keepThumbs) it else it.copy(th = null)
                        },
                    )
                },
            )
            val encoded = rawEncode(candidate)
            lastEncoded = encoded
            if (encoded.length <= MAX_VAULT_CHARS) return encoded
        }
        return lastEncoded
    }

    fun decode(rawDescription: String): PayloadV1? {
        val idx = rawDescription.indexOf(PREFIX)
        if (idx < 0) return null
        val remainder = rawDescription.substring(idx + PREFIX.length)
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
        val padded = normalized + "=".repeat(pad)

        return runCatching {
            val decodedBytes = Base64.getDecoder().decode(padded)
            val parsed = json.decodeFromString<PayloadV1>(String(decodedBytes, Charsets.UTF_8))
            if (parsed.v != 1) null else parsed.copy(
                activeDayKeys = parsed.activeDayKeys.filter(::isValidDayKey),
                totalSeconds = parsed.totalSeconds.coerceAtLeast(0),
            )
        }.getOrNull()
    }

    /**
     * Conflict-free deterministic merge across Windows, iOS, and Android.
     */
    fun merge(local: PersistedAuroraState, remote: PayloadV1, todayKey: String): PersistedAuroraState {
        val mergedDays = (local.activeDayKeys + remote.activeDayKeys + listOfNotNull(
            local.lastStreakDate.takeIf(::isValidDayKey),
        ))
            .filter(::isValidDayKey)
            .toSet()
            .sorted()
            .takeLast(180)

        val computedStreak = computeStreakFromDayKeys(mergedDays, todayKey)
        val mergedStreak = max(local.streakDays.coerceAtLeast(1), computedStreak.coerceAtLeast(1))
        val mergedTotalSeconds = max(local.totalSecondsListened, remote.totalSeconds.toDouble())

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
                    playCount = max(existing.playCount, rt.c),
                    totalSeconds = max(existing.totalSeconds, rt.s.toDouble()),
                    lastPlayedAt = max(existing.lastPlayedAt, rt.lp),
                )
            }
        }

        val plMap = LinkedHashMap<String, LocalPlaylist>()
        for (pl in local.localPlaylists) {
            plMap[pl.id] = pl
        }
        for (rpl in remote.playlists) {
            if (rpl.id.isBlank()) continue
            val expanded = rpl.tracks.filter { it.id.isNotBlank() }.map { ct ->
                Track(
                    id = ct.id,
                    title = ct.t.ifBlank { "Tanpa Judul" },
                    artist = ct.a.ifBlank { "YouTube Music" },
                    durationSeconds = (ct.d ?: 0).toDouble(),
                    thumbnailURL = ct.th?.takeIf { it.startsWith("https://") },
                )
            }
            val existing = plMap[rpl.id]
            if (existing == null) {
                plMap[rpl.id] = LocalPlaylist(
                    id = rpl.id,
                    title = rpl.title.ifBlank { "Playlist Aurora" },
                    tracks = expanded,
                    createdAt = rpl.createdAt,
                )
            } else {
                val seen = existing.tracks.map { it.id }.toSet()
                val extras = expanded.filter { !seen.contains(it.id) }
                plMap[rpl.id] = existing.copy(tracks = existing.tracks + extras)
            }
        }

        val mergedPlaylists = plMap.values.sortedByDescending { it.createdAt }
        return local.copy(
            activeDayKeys = mergedDays,
            streakDays = mergedStreak,
            lastStreakDate = mergedDays.lastOrNull() ?: local.lastStreakDate,
            totalSecondsListened = mergedTotalSeconds,
            statsById = mergedStats,
            localPlaylists = mergedPlaylists,
        )
    }
}
