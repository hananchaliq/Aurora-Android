package com.aurora.music.player

import com.aurora.music.model.Track
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

object SmartQueueCurator {
    private const val MINIMUM_POPULAR_PLAY_COUNT = 80_000L
    private const val MIN_MUSIC_DURATION = 45.0
    private const val MAX_MUSIC_DURATION = 660.0

    private val vibeKeywords = listOf(
        "slowed", "sped up", "reverb", "super slowed", "ultra slowed",
        "phonk", "brazilian", "funk", "remix", "mashup", "acoustic", "akustik",
        "lofi", "lo-fi", "live", "indie", "galau", "chill", "nightcore", "synthwave",
        "ballad", "sad", "senja", "rock", "metal", "jazz", "rnb", "r&b",
        "hip hop", "rap", "trap", "edm", "house", "kpop", "jpop", "anime",
        "ost", "dangdut", "koplo", "dj", "piano", "orchestra", "instrumental",
    )

    private fun normalizedArtists(raw: String): Set<String> {
        return raw.lowercase()
            .replace(" feat. ", ",")
            .replace(" ft. ", ",")
            .replace(" x ", ",")
            .split(Regex("[,&•·]"))
            .map { it.trim() }
            .filter { it.length >= 2 && it != "youtube music" }
            .toSet()
    }

    private fun primaryArtistKey(raw: String): String {
        return normalizedArtists(raw).sorted().firstOrNull() ?: raw.lowercase()
    }

    fun extractVibeTags(title: String): Set<String> {
        val lower = title.lowercase()
        val tokens = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        val matched = mutableSetOf<String>()
        for (kw in vibeKeywords) {
            if (kw.contains(' ') || kw.contains('-') || kw.contains('&')) {
                if (lower.contains(kw)) matched.add(kw)
            } else if (tokens.contains(kw)) {
                matched.add(kw)
            }
        }
        return matched
    }

    data class CurateContext(
        val seed: Track,
        val radioCandidates: List<Track>,
        val ytMusicHistory: List<Track>,
        val likedTrackIDs: Set<String>,
        val localRecent: List<Track>,
        val recentlyPlayedSessionIDs: Set<String>,
        val allowJitter: Boolean = true,
    )

    fun curateNextTracks(ctx: CurateContext, limit: Int = 25): List<Track> {
        val seedID = ctx.seed.id
        val seedArtists = normalizedArtists(ctx.seed.artist)
        val seedVibes = extractVibeTags(ctx.seed.title)
        val historyIDs = ctx.ytMusicHistory.map { it.id }.toSet()
        val localRecentIDs = ctx.localRecent.map { it.id }.toSet()

        val radioOrder = mutableMapOf<String, Int>()
        ctx.radioCandidates.forEachIndexed { idx, t ->
            radioOrder.putIfAbsent(t.id, idx)
        }
        val radioTopArtists = ctx.radioCandidates.take(8)
            .flatMap { normalizedArtists(it.artist) }
            .toSet()

        val poolByID = linkedMapOf<String, Track>()
        fun ingest(track: Track) {
            if (track.id == seedID || ctx.recentlyPlayedSessionIDs.contains(track.id)) return
            val existing = poolByID[track.id]
            if (existing == null) {
                poolByID[track.id] = track
            } else if (
                (existing.playCountEstimate ?: 0L) < (track.playCountEstimate ?: 0L) ||
                (existing.durationSeconds <= 0.0 && track.durationSeconds > 0.0)
            ) {
                poolByID[track.id] = track
            }
        }

        ctx.radioCandidates.forEach(::ingest)
        ctx.ytMusicHistory.forEach(::ingest)
        ctx.localRecent.forEach(::ingest)

        data class Scored(val track: Track, val score: Double, val order: Int)
        val scored = mutableListOf<Scored>()

        poolByID.values.forEachIndexed { idx, track ->
            val isInHistory = historyIDs.contains(track.id)
            val isLiked = ctx.likedTrackIDs.contains(track.id)
            val isLocalRecent = localRecentIDs.contains(track.id)
            val isFamiliar = isInHistory || isLiked || isLocalRecent
            val radioRank = radioOrder[track.id]

            if (!isFamiliar) {
                if (track.durationSeconds > 0.0 &&
                    (track.durationSeconds < MIN_MUSIC_DURATION || track.durationSeconds > MAX_MUSIC_DURATION)
                ) return@forEachIndexed
                val plays = track.playCountEstimate
                if (plays != null && plays < MINIMUM_POPULAR_PLAY_COUNT) return@forEachIndexed
            }

            val trackArtists = normalizedArtists(track.artist)
            val trackVibes = extractVibeTags(track.title)
            val sharesSeedArtist = seedArtists.any { trackArtists.contains(it) }
            val sharesRadioArtist = radioTopArtists.any { trackArtists.contains(it) }
            val sharesVibe = seedVibes.isNotEmpty() && seedVibes.any { trackVibes.contains(it) }

            var score = 0.0
            score += when {
                isInHistory && (radioRank != null || sharesSeedArtist || sharesRadioArtist || sharesVibe) -> 1700.0
                isLiked && (radioRank != null || sharesSeedArtist || sharesRadioArtist || sharesVibe) -> 1550.0
                isInHistory -> 1150.0
                isLocalRecent && (radioRank != null || sharesSeedArtist || sharesRadioArtist || sharesVibe) -> 1050.0
                isLiked -> 950.0
                else -> 0.0
            }

            if (radioRank != null) {
                score += max(80.0, 520.0 - radioRank * 18.0)
            }
            val plays = track.playCountEstimate ?: 0L
            score += when {
                plays >= 100_000_000L -> 480.0
                plays >= 10_000_000L -> 360.0
                plays >= 1_000_000L -> 240.0
                plays >= 250_000L -> 120.0
                radioRank != null -> 180.0
                else -> 0.0
            }

            if (sharesVibe) score += 160.0
            if (sharesSeedArtist) score += 140.0 else if (sharesRadioArtist) score += 90.0
            if (ctx.allowJitter) score += (Random.nextDouble() - 0.5) * 70.0

            if (score > 0.0) scored.add(Scored(track, score, idx))
        }

        scored.sortWith(compareByDescending<Scored> { it.score }.thenBy { it.order })

        val ordered = mutableListOf<Track>()
        val remaining = scored.map { it.track }.toMutableList()
        var lastArtist = primaryArtistKey(ctx.seed.artist)
        var consecutive = 1

        while (ordered.size < limit && remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst { cand ->
                val k = primaryArtistKey(cand.artist)
                !(k == lastArtist && consecutive >= 2)
            }.let { if (it >= 0) it else 0 }

            val chosen = remaining.removeAt(pickIdx)
            val k = primaryArtistKey(chosen.artist)
            if (k == lastArtist) consecutive++ else {
                lastArtist = k
                consecutive = 1
            }
            ordered.add(chosen)
        }
        return ordered
    }

    fun smartShuffleQueue(
        tracks: List<Track>,
        currentTrack: Track?,
        ytMusicHistory: List<Track>,
        likedTrackIDs: Set<String>,
        recentlyPlayedSessionIDs: Set<String>,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val seed = currentTrack ?: tracks.first()
        val remaining = tracks.filter { it.id != seed.id }
        val historyIDs = ytMusicHistory.map { it.id }.toSet()
        val seedArtists = normalizedArtists(seed.artist)
        val seedVibes = extractVibeTags(seed.title)

        val scored = remaining.map { track ->
            var score = 0.0
            if (historyIDs.contains(track.id)) score += 520.0
            if (likedTrackIDs.contains(track.id)) score += 420.0
            if (seedArtists.any { normalizedArtists(track.artist).contains(it) }) score += 160.0
            if (seedVibes.isNotEmpty() && seedVibes.any { extractVibeTags(track.title).contains(it) }) score += 180.0
            val plays = track.playCountEstimate ?: 0L
            if (plays >= 1_000_000L) score += min(320.0, log10(plays.toDouble()) * 42.0)
            if (recentlyPlayedSessionIDs.contains(track.id)) score -= 900.0
            score += (Random.nextDouble() - 0.5) * 280.0
            track to score
        }.sortedByDescending { it.second }

        return listOf(seed) + scored.map { it.first }
    }

    data class InterleaveResult(val tracks: List<Track>, val injectedIDs: Set<String>)

    fun interleaveSmartRecommendations(
        playlistTail: List<Track>,
        recommendations: List<Track>,
        every: Int = 2,
    ): InterleaveResult {
        val step = max(1, every)
        val existing = playlistTail.map { it.id }.toSet()
        val fresh = recommendations.filter { !existing.contains(it.id) }
        if (fresh.isEmpty()) return InterleaveResult(playlistTail, emptySet())
        if (playlistTail.isEmpty()) return InterleaveResult(fresh, fresh.map { it.id }.toSet())

        val combined = mutableListOf<Track>()
        val injected = mutableSetOf<String>()
        var recIdx = 0
        playlistTail.forEachIndexed { idx, track ->
            combined.add(track)
            if ((idx + 1) % step == 0 && recIdx < fresh.size) {
                val rec = fresh[recIdx++]
                combined.add(rec)
                injected.add(rec.id)
            }
        }
        if (recIdx == 0 && fresh.isNotEmpty()) {
            combined.add(fresh[0])
            injected.add(fresh[0].id)
        }
        return InterleaveResult(combined, injected)
    }
}
