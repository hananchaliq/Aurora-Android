package com.aurora.music.player

import com.aurora.music.model.Track
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Aurora v1.6.0 Mood/Theme-Aware Smart Shuffle & Queue Curator (1:1 parity with Aurora iOS v1.6.0):
 * - Rich 14-cluster [TrackThemeProfile] analyzing `title + artist + album`, language/script, and energy tier.
 * - Strict theme-coherence gate on user history & liked songs so off-theme frequent songs NEVER hijack a different mood!
 * - Organic jitter + play-count fatigue penalty + artist-spacing interleave pass so queues stay fresh and varied.
 * - True uniform Fisher-Yates shuffle with artist de-clustering for [com.aurora.music.model.ShuffleMode.STANDARD].
 */
object SmartQueueCurator {
    private const val MINIMUM_POPULAR_PLAY_COUNT = 80_000L
    private const val MIN_MUSIC_DURATION = 45.0
    private const val MAX_MUSIC_DURATION = 660.0

    enum class EnergyTier { CALM, MID, HIGH }

    enum class LanguageScript {
        INDONESIAN,
        ENGLISH,
        KOREAN,
        JAPANESE,
        PORTUGUESE_BRAZIL,
        SPANISH_LATIN,
        OTHER,
    }

    data class TrackThemeProfile(
        val clusters: Set<String>,
        val language: LanguageScript,
        val energy: EnergyTier,
        val vibes: Set<String>,
    )

    private val vibeKeywords = listOf(
        "slowed", "sped up", "reverb", "super slowed", "ultra slowed",
        "phonk", "brazilian", "funk", "remix", "mashup", "acoustic", "akustik",
        "lofi", "lo-fi", "live", "indie", "galau", "chill", "nightcore", "synthwave",
        "ballad", "sad", "senja", "rock", "metal", "jazz", "rnb", "r&b",
        "hip hop", "rap", "trap", "edm", "house", "kpop", "jpop", "anime",
        "ost", "dangdut", "koplo", "dj", "piano", "orchestra", "instrumental",
    )

    private val clusterKeywords: Map<String, List<String>> = mapOf(
        "phonk_funk" to listOf(
            "phonk", "brazilian", "funk", "montagem", "automotivo", "drift phonk",
            "krush", "memphis", "jedag", "breakbeat", "favela", "mandelao", "megafunk",
            "baile", "bruxaria", "slxughter", "kordhell", "dvrst", "playaphonk", "dj fku",
        ),
        "slowed_ambient" to listOf(
            "slowed", "super slowed", "ultra slowed", "reverb", "ambient", "dreamy",
            "ethereal", "atmospheric", "night drive", "midnight", "sleep", "rain", "drone",
        ),
        "galau_ballad" to listOf(
            "galau", "sedih", "sad", "ballad", "patah hati", "rindu", "kenangan",
            "luka", "menangis", "heartbroken", "pilu", "sendu", "kecewa", "bertahan",
            "melepaskan", "sakit hati", "tangis", "sepi", "berpisah", "menyesal",
        ),
        "indie_chill" to listOf(
            "indie", "chill", "lofi", "lo-fi", "senja", "kopi", "acoustic", "akustik",
            "folk", "bedroom pop", "mellow", "santai", "tenang", "soft", "unplugged",
            "fiersa", "fourtwnty", "payung teduh", "danilla", "nadin amizah", "hindia",
            "feast", "pamungkas", "reality club", "sal priadi", "kunto aji", "tulus",
        ),
        "pop_indo" to listOf(
            "pop indo", "lagu indo", "indonesia", "pop indonesia", "cinta", "kamu",
            "aku", "kita", "hati", "sayang", "peluk", "selamanya", "janji", "kisah",
            "mahalini", "tiara andini", "lyodra", "bernadya", "rizky febian", "judika",
            "noah", "sheila on 7", "dewa 19", "nidji", "vierratale", "raisa", "afgan",
            "yura yunita", "fabio asher", "andmesh", "budi doremi", "juicy luicy",
            "anggi marito", "keisya levronka", "ziva magnolya", "arash buana",
        ),
        "dangdut_koplo" to listOf(
            "dangdut", "koplo", "campursari", "ambyar", "tarling", "pantura", "jawa",
            "om adella", "new pallapa", "denny caknan", "happy asmara", "guyon waton",
            "ndarboy", "ndx aka", "gilga sahid", "aftershine", "tresno", "ati", "kangen",
            "sawangen", "rungkad", "ngawi",
        ),
        "hiphop_rap" to listOf(
            "hip hop", "hip-hop", "hiphop", "rap", "trap", "drill", "boom bap",
            "freestyle", "cypher", "travis scott", "kendrick lamar", "drake", "future",
            "metro boomin", "playboi carti", "eminem", "kanye west", "21 savage",
            "central cee", "lil uzi", "lil baby", "pop smoke", "juice wrld", "xxxtentacion",
            "rich brian", "ramengvrl",
        ),
        "rnb_soul" to listOf(
            "rnb", "r&b", "soul", "neo soul", "smooth", "sensual", "late night",
            "sza", "frank ocean", "daniel caesar", "the weeknd", "brent faiyaz",
            "bryson tiller", "summer walker", "giveon", "khalid", "keshi", "joji",
            "niki", "kali uchis", "clairo", "laufey", "billie eilish",
        ),
        "rock_metal" to listOf(
            "rock", "metal", "punk", "grunge", "emo", "alternative", "alt rock",
            "metalcore", "hard rock", "heavy", "guitar solo", "linkin park", "nirvana",
            "metallica", "bring me the horizon", "green day", "my chemical romance",
            "slipknot", "deftones", "radiohead", "arctic monkeys", "oasis", "coldplay",
            "muse", "foo fighters", "avenged sevenfold", "paramore",
        ),
        "edm_club" to listOf(
            "edm", "house", "techno", "trance", "dubstep", "dnb", "drum and bass",
            "club", "rave", "dj", "remix", "mashup", "electro", "future bass",
            "synthwave", "nightcore", "sped up", "speed up", "festival", "hardstyle",
            "avicii", "martin garrix", "calvin harris", "alan walker", "marshmello",
            "skrillex", "fred again", "david guetta", "tiesto", "zedd", "kygo",
        ),
        "kpop" to listOf(
            "kpop", "k-pop", "korean", "bts", "blackpink", "newjeans", "aespa", "ive",
            "le sserafim", "stray kids", "seventeen", "twice", "exo", "nct", "enhypen",
            "txt", "illit", "babymonster", "jungkook", "jennie", "lalisa", "jisoo",
            "bigbang", "g-dragon", "iu", "day6", "red velvet", "itzy", "kiss of life",
        ),
        "jpop_anime" to listOf(
            "jpop", "j-pop", "anime", "ost anime", "anime opening", "anime ending", "op theme", "ed theme",
            "gurenge", "demon slayer", "yoasobi", "ado", "kenshi yonezu", "fujii kaze",
            "official hige dandism", "aimer", "radwimps", "king gnu", "vaundy",
            "back number", "imase", "creepy nuts", "vocaloid", "hatsune miku",
            "one ok rock", "mrs green apple",
        ),
        "latin_reggaeton" to listOf(
            "reggaeton", "latin", "bachata", "salsa", "cumbia", "perreo", "corridos",
            "bad bunny", "feid", "karol g", "peso pluma", "rauw alejandro", "j balvin",
            "maluma", "daddy yankee", "shakira", "ozuna", "bizarrap", "anuel",
        ),
        "instrumental_ost" to listOf(
            "instrumental", "ost", "soundtrack", "score", "piano", "orchestra",
            "orchestral", "classical", "violin", "cello", "cinematic", "epic", "bgm",
            "theme", "study", "focus", "meditation", "hans zimmer", "joe hisaishi",
            "yiruma", "ludovico einaudi", "max richter",
        ),
    )

    private val relatedClusterPairs: Set<Pair<String, String>> = setOf(
        "galau_ballad" to "pop_indo",
        "galau_ballad" to "indie_chill",
        "galau_ballad" to "rnb_soul",
        "galau_ballad" to "slowed_ambient",
        "indie_chill" to "pop_indo",
        "indie_chill" to "rnb_soul",
        "indie_chill" to "slowed_ambient",
        "phonk_funk" to "edm_club",
        "phonk_funk" to "hiphop_rap",
        "phonk_funk" to "slowed_ambient",
        "edm_club" to "kpop",
        "edm_club" to "latin_reggaeton",
        "kpop" to "jpop_anime",
        "rnb_soul" to "hiphop_rap",
        "rnb_soul" to "slowed_ambient",
        "rock_metal" to "indie_chill",
        "instrumental_ost" to "slowed_ambient",
        "instrumental_ost" to "indie_chill",
        "pop_indo" to "dangdut_koplo",
    )

    private val calmClusters = setOf("slowed_ambient", "galau_ballad", "indie_chill", "instrumental_ost")
    private val highClusters = setOf("phonk_funk", "dangdut_koplo", "hiphop_rap", "rock_metal", "edm_club", "kpop", "latin_reggaeton")

    private val indonesianMarkers = setOf(
        "aku", "kamu", "cinta", "hati", "rindu", "kita", "selamanya", "jangan", "pergi",
        "tentang", "kenangan", "sayang", "luka", "senja", "malam", "hujan", "tresno",
        "kangen", "galau", "sepi", "bertahan", "terindah", "menunggu", "kembali", "tak",
        "untuk", "dengan", "yang", "dan", "dalam", "kau", "ku", "mu", "bukan", "sakit",
        "indah", "sendiri", "berdua", "jiwa", "rasa", "janji", "lagu",
    )

    private val portugueseBrazilMarkers = setOf(
        "montagem", "automotivo", "favela", "voce", "você", "coracao", "coração",
        "nao", "não", "saudade", "baile", "proibidao", "proibidão", "bruxaria",
        "mandelao", "megafunk", "funk", "brazilian", "brasil", "senta", "toma", "novinha",
    )

    private val spanishLatinMarkers = setOf(
        "corazon", "corazón", "amor", "noche", "siempre", "contigo", "bailar",
        "reggaeton", "vida", "quiere", "quiero", "dime", "perreo", "beso", "fuego",
        "sola", "loco", "baila", "mami", "papi",
    )

    private val englishMarkers = setOf(
        "the", "you", "love", "night", "heart", "time", "back", "down", "never",
        "feel", "eyes", "baby", "home", "life", "mind", "world", "away", "alone",
        "dream", "lights", "fire", "kiss", "better", "with", "without", "your", "this",
    )

    private fun normalizedArtists(raw: String): Set<String> {
        return raw.lowercase(Locale.US)
            .replace(" feat. ", ",")
            .replace(" ft. ", ",")
            .replace(" x ", ",")
            .split(Regex("[,&•·]"))
            .map { it.trim() }
            .filter { it.length >= 2 && it != "youtube music" }
            .toSet()
    }

    private fun primaryArtistKey(raw: String): String {
        return normalizedArtists(raw).sorted().firstOrNull() ?: raw.lowercase(Locale.US)
    }

    fun extractVibeTags(title: String): Set<String> {
        val lower = title.lowercase(Locale.US)
        val tokens = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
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

    fun analyzeTheme(track: Track): TrackThemeProfile {
        val combined = buildString {
            append(track.title)
            append(' ')
            append(track.artist)
            if (!track.album.isNullOrBlank()) {
                append(' ')
                append(track.album)
            }
        }
        val lower = combined.lowercase(Locale.US)
        val tokens = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()

        val matchedClusters = mutableSetOf<String>()
        for ((cluster, kws) in clusterKeywords) {
            for (kw in kws) {
                val hit = if (kw.contains(' ') || kw.contains('-') || kw.contains('&')) {
                    lower.contains(kw)
                } else {
                    tokens.contains(kw)
                }
                if (hit) {
                    matchedClusters.add(cluster)
                    break
                }
            }
        }

        val language = detectLanguage(combined, lower, tokens, matchedClusters)
        val vibes = extractVibeTags(track.title)

        val hasSlowed = vibes.contains("slowed") || vibes.contains("super slowed") || vibes.contains("ultra slowed") || vibes.contains("reverb")
        val hasSpedUp = vibes.contains("sped up") || vibes.contains("nightcore")
        val hasCalm = matchedClusters.any { calmClusters.contains(it) }
        val hasHigh = matchedClusters.any { highClusters.contains(it) }

        val energy = when {
            hasSpedUp -> EnergyTier.HIGH
            hasHigh && hasSlowed -> EnergyTier.MID
            hasHigh -> EnergyTier.HIGH
            hasCalm -> EnergyTier.CALM
            hasSlowed -> EnergyTier.CALM
            else -> EnergyTier.MID
        }

        return TrackThemeProfile(
            clusters = matchedClusters,
            language = language,
            energy = energy,
            vibes = vibes,
        )
    }

    private fun detectLanguage(
        raw: String,
        lower: String,
        tokens: Set<String>,
        clusters: Set<String>,
    ): LanguageScript {
        var hasHangul = false
        var hasKana = false
        for (ch in raw) {
            val code = ch.code
            if (code in 0xAC00..0xD7AF || code in 0x1100..0x11FF) hasHangul = true
            if (code in 0x3040..0x30FF) hasKana = true
        }
        if (hasHangul || clusters.contains("kpop")) return LanguageScript.KOREAN
        if (hasKana || clusters.contains("jpop_anime")) return LanguageScript.JAPANESE
        if (clusters.contains("phonk_funk") && (tokens.any { portugueseBrazilMarkers.contains(it) } || tokens.contains("mc"))) {
            return LanguageScript.PORTUGUESE_BRAZIL
        }
        if (tokens.count { portugueseBrazilMarkers.contains(it) } >= 2 || lower.contains("montagem")) {
            return LanguageScript.PORTUGUESE_BRAZIL
        }
        if (clusters.contains("latin_reggaeton") || tokens.count { spanishLatinMarkers.contains(it) } >= 2) {
            return LanguageScript.SPANISH_LATIN
        }
        if (clusters.contains("pop_indo") || clusters.contains("dangdut_koplo") || tokens.count { indonesianMarkers.contains(it) } >= 2) {
            return LanguageScript.INDONESIAN
        }
        if (tokens.any { indonesianMarkers.contains(it) } && tokens.none { englishMarkers.contains(it) }) {
            return LanguageScript.INDONESIAN
        }
        if (tokens.any { englishMarkers.contains(it) } || lower.any { it in 'a'..'z' }) {
            return LanguageScript.ENGLISH
        }
        return LanguageScript.OTHER
    }

    private fun areClustersRelated(a: String, b: String): Boolean {
        return relatedClusterPairs.contains(a to b) || relatedClusterPairs.contains(b to a)
    }

    /**
     * Computes mood/theme compatibility in `[0.0, 1.0]`, strongly rewarding shared/related clusters,
     * language coherence, and shared vibes while heavily penalizing opposite energy clashes (`CALM` vs `HIGH`).
     */
    fun themeCompatibility(seed: TrackThemeProfile, candidate: TrackThemeProfile): Double {
        var score = 0.0

        // 1. Cluster affinity (up to 0.56)
        if (seed.clusters.isNotEmpty() && candidate.clusters.isNotEmpty()) {
            val shared = seed.clusters.intersect(candidate.clusters).size
            val union = seed.clusters.union(candidate.clusters).size.coerceAtLeast(1)
            if (shared > 0) {
                score += 0.36 + 0.20 * (shared.toDouble() / union.toDouble())
            } else {
                val relatedHit = seed.clusters.any { s -> candidate.clusters.any { c -> areClustersRelated(s, c) } }
                if (relatedHit) {
                    score += 0.24
                } else {
                    score -= 0.14
                }
            }
        } else if (seed.clusters.isEmpty() && candidate.clusters.isEmpty()) {
            score += 0.38
        } else {
            score += 0.16
        }

        // 2. Energy alignment (heavily penalize opposite energy clash CALM vs HIGH)
        score += when {
            seed.energy == candidate.energy -> 0.24
            (seed.energy == EnergyTier.CALM && candidate.energy == EnergyTier.HIGH) ||
                (seed.energy == EnergyTier.HIGH && candidate.energy == EnergyTier.CALM) -> -0.38
            else -> 0.08
        }

        // 3. Language / script coherence
        if (seed.language != LanguageScript.OTHER && candidate.language != LanguageScript.OTHER) {
            score += when {
                seed.language == candidate.language -> 0.22
                (seed.language == LanguageScript.INDONESIAN && candidate.language == LanguageScript.ENGLISH) ||
                    (seed.language == LanguageScript.ENGLISH && candidate.language == LanguageScript.INDONESIAN) -> 0.05
                (seed.language == LanguageScript.PORTUGUESE_BRAZIL && candidate.language == LanguageScript.SPANISH_LATIN) ||
                    (seed.language == LanguageScript.SPANISH_LATIN && candidate.language == LanguageScript.PORTUGUESE_BRAZIL) -> 0.08
                else -> -0.10
            }
        } else {
            score += 0.06
        }

        // 4. Shared explicit vibe modifiers (slowed, acoustic, phonk, reverb, etc.)
        val sharedVibes = if (seed.vibes.isNotEmpty() && candidate.vibes.isNotEmpty()) {
            seed.vibes.intersect(candidate.vibes).size
        } else {
            0
        }
        if (sharedVibes > 0) {
            score += min(0.20, 0.12 + sharedVibes * 0.04)
        }

        // Prevent sparse neutral-title history tracks (zero genre clusters AND zero shared vibes)
        // from bypassing the >= 0.45 theme gate on unrelated neutral tracks!
        if (seed.clusters.isEmpty() && candidate.clusters.isEmpty() && sharedVibes == 0) {
            return score.coerceIn(0.0, 0.36)
        }

        return score.coerceIn(0.0, 1.0)
    }

    data class CurateContext(
        val seed: Track,
        val radioCandidates: List<Track>,
        val ytMusicHistory: List<Track>,
        val likedTrackIDs: Set<String>,
        val localRecent: List<Track>,
        val recentlyPlayedSessionIDs: Set<String>,
        val allowJitter: Boolean = true,
        val playCountsById: Map<String, Int> = emptyMap(),
    )

    fun curateNextTracks(ctx: CurateContext, limit: Int = 25): List<Track> {
        val seedID = ctx.seed.id
        val seedArtists = normalizedArtists(ctx.seed.artist)
        val seedProfile = analyzeTheme(ctx.seed)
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
            val inRadio = radioRank != null

            if (!isFamiliar) {
                if (track.durationSeconds > 0.0 &&
                    (track.durationSeconds < MIN_MUSIC_DURATION || track.durationSeconds > MAX_MUSIC_DURATION)
                ) return@forEachIndexed
                val plays = track.playCountEstimate
                if (plays != null && plays < MINIMUM_POPULAR_PLAY_COUNT) return@forEachIndexed
            }

            val trackArtists = normalizedArtists(track.artist)
            val sharesSeedArtist = seedArtists.any { trackArtists.contains(it) }
            val sharesRadioArtist = radioTopArtists.any { trackArtists.contains(it) }
            val sharesArtist = sharesSeedArtist || sharesRadioArtist
            val candProfile = analyzeTheme(track)
            val themeCompat = themeCompatibility(seedProfile, candProfile)

            // CRITICAL THEME GATE: off-theme frequent/history/liked songs MUST NEVER hijack a different mood!
            val passesThemeGate = inRadio || sharesArtist || themeCompat >= 0.45
            if (!passesThemeGate) return@forEachIndexed

            var score = 0.0

            // 1) Radio rank priority (+680 down to +280)
            if (radioRank != null) {
                score += max(280.0, 680.0 - radioRank * 20.0)
            }

            // 2) Mood/Theme compatibility (+0..+420)
            score += themeCompat * 420.0

            // 3) Artist coherence (+160 seed artist / +95 radio artist)
            if (sharesSeedArtist) {
                score += 160.0
            } else if (sharesRadioArtist) {
                score += 95.0
            }

            // 4) Strictly theme-gated, capped familiarity bonus (+240..+320)
            score += when {
                isInHistory && (inRadio || themeCompat >= 0.45 || sharesArtist) -> 320.0
                isLiked && (inRadio || themeCompat >= 0.45 || sharesArtist) -> 280.0
                isLocalRecent && (inRadio || themeCompat >= 0.45 || sharesArtist) -> 240.0
                else -> 0.0
            }

            // 5) Popularity signal (moderate)
            val plays = track.playCountEstimate ?: 0L
            score += when {
                plays >= 100_000_000L -> 180.0
                plays >= 10_000_000L -> 140.0
                plays >= 1_000_000L -> 100.0
                plays >= 250_000L -> 60.0
                inRadio -> 75.0
                else -> 0.0
            }

            // 6) Play-count fatigue penalty so overplayed songs don't dominate endlessly
            val playCount = ctx.playCountsById[track.id] ?: 0
            if (playCount > 3) {
                score -= min(220.0, (playCount - 3) * 28.0)
            }

            // 7) Organic jitter (±95)
            if (ctx.allowJitter) {
                score += (Random.nextDouble() - 0.5) * 190.0
            }

            if (score > 0.0) scored.add(Scored(track, score, idx))
        }

        scored.sortWith(compareByDescending<Scored> { it.score }.thenBy { it.order })
        return spaceByArtist(
            tracks = scored.map { it.track },
            initialArtistKey = primaryArtistKey(ctx.seed.artist),
            maxConsecutive = 1,
            limit = limit,
        )
    }

    /**
     * Theme-aware Smart Shuffle ordering for an existing playlist/queue:
     * scores by theme compatibility + moderate capped familiarity (+180 max) - fatigue penalty + wide organic jitter (±220),
     * followed by an artist-spacing interleave pass.
     */
    fun smartShuffleQueue(
        tracks: List<Track>,
        currentTrack: Track?,
        ytMusicHistory: List<Track>,
        likedTrackIDs: Set<String>,
        recentlyPlayedSessionIDs: Set<String>,
        playCountsById: Map<String, Int> = emptyMap(),
        allowJitter: Boolean = true,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val seed = currentTrack ?: tracks.first()
        val remaining = tracks.filter { it.id != seed.id }
        val historyIDs = ytMusicHistory.map { it.id }.toSet()
        val seedArtists = normalizedArtists(seed.artist)
        val seedProfile = analyzeTheme(seed)

        val scored = remaining.map { track ->
            val candProfile = analyzeTheme(track)
            val themeCompat = themeCompatibility(seedProfile, candProfile)
            val sharesArtist = seedArtists.any { normalizedArtists(track.artist).contains(it) }
            val passesFamiliarityGate = themeCompat >= 0.45 || sharesArtist

            var score = themeCompat * 380.0
            if (passesFamiliarityGate) {
                if (historyIDs.contains(track.id)) {
                    score += 180.0
                } else if (likedTrackIDs.contains(track.id)) {
                    score += 140.0
                }
            }
            if (sharesArtist) score += 70.0

            val plays = track.playCountEstimate ?: 0L
            if (plays >= 1_000_000L) {
                score += min(160.0, log10(plays.toDouble()) * 20.0)
            }

            val playCount = playCountsById[track.id] ?: 0
            if (playCount > 2) {
                score -= min(240.0, (playCount - 2) * 32.0)
            }
            if (recentlyPlayedSessionIDs.contains(track.id)) {
                score -= 900.0
            }
            if (allowJitter) {
                score += (Random.nextDouble() - 0.5) * 440.0 // ±220 organic spread
            }
            track to score
        }.sortedByDescending { it.second }.map { it.first }

        val spaced = spaceByArtist(
            tracks = scored,
            initialArtistKey = primaryArtistKey(seed.artist),
            maxConsecutive = 1,
            limit = scored.size,
        )
        return listOf(seed) + spaced
    }

    /**
     * True uniform Fisher-Yates shuffle with artist de-clustering for [com.aurora.music.model.ShuffleMode.STANDARD].
     */
    fun fisherYatesShuffleWithArtistSpacing(
        tracks: List<Track>,
        currentTrack: Track?,
        random: Random = Random.Default,
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        val seed = currentTrack?.takeIf { c -> tracks.any { it.id == c.id } } ?: tracks.first()
        val tail = tracks.filter { it.id != seed.id }.toMutableList()

        // Classic unbiased Fisher-Yates in-place shuffle
        for (i in tail.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = tail[i]
            tail[i] = tail[j]
            tail[j] = tmp
        }

        val spaced = spaceByArtist(
            tracks = tail,
            initialArtistKey = primaryArtistKey(seed.artist),
            maxConsecutive = 1,
            limit = tail.size,
        )
        return listOf(seed) + spaced
    }

    private fun spaceByArtist(
        tracks: List<Track>,
        initialArtistKey: String,
        maxConsecutive: Int,
        limit: Int,
    ): List<Track> {
        val ordered = ArrayList<Track>(min(limit, tracks.size))
        val remaining = tracks.toMutableList()
        var lastArtist = initialArtistKey
        var consecutive = if (initialArtistKey.isNotBlank()) 1 else 0

        while (ordered.size < limit && remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst { cand ->
                val k = primaryArtistKey(cand.artist)
                !(k == lastArtist && consecutive >= maxConsecutive)
            }.let { if (it >= 0) it else 0 }

            val chosen = remaining.removeAt(pickIdx)
            val k = primaryArtistKey(chosen.artist)
            if (k == lastArtist) {
                consecutive++
            } else {
                lastArtist = k
                consecutive = 1
            }
            ordered.add(chosen)
        }
        return ordered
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
