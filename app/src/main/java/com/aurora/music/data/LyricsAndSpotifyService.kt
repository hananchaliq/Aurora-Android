package com.aurora.music.data

import com.aurora.music.BuildConfig
import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SponsorBlockSegment
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs

data class SpotifyTrackSeed(val title: String, val artist: String)
data class SpotifyPreviewResult(val title: String, val seeds: List<SpotifyTrackSeed>)

class LyricsAndSpotifyService(
    private val httpClient: OkHttpClient,
    cacheRootDir: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val userAgent = "AuroraMusic/${BuildConfig.VERSION_NAME}"
    private val diskCacheDir: File? = cacheRootDir?.let { File(it, "aurora_lyrics_v1").apply { mkdirs() } }
    private val memoryCacheLock = Any()
    private val diskCacheLock = Any()
    private val memoryCache = object : LinkedHashMap<String, Pair<TrackLyrics, Long>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<TrackLyrics, Long>>?): Boolean {
            return size > MAX_MEMORY_CACHE_ENTRIES
        }
    }

    companion object {
        private const val MAX_MEMORY_CACHE_ENTRIES = 120
        private const val MAX_DISK_CACHE_FILES = 180
        private const val UNSYNCED_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

        private val parensRegex = Regex("\\([^)]*\\)|\\[[^]]*]")
        private val remixSuffixRegex = Regex(
            "(?i)\\b(slowed(\\s*\\+?\\s*reverb)?|super\\s*slowed|ultra\\s*slowed|sped\\s*up|speed\\s*up|nightcore|reverb|bass\\s*boosted|8d\\s*audio|instrumental|official\\s*(music\\s*)?video|official\\s*audio|lyric\\s*video|lyrics|audio\\s*edit|remix|tiktok\\s*version|version)\\b",
        )
        private val featRegex = Regex("(?i)\\b(feat\\.?|ft\\.?)\\s+.*$")
        private val extraSpacesRegex = Regex("\\s{2,}")
        private val instrumentalRegex = Regex(
            "(?i)\\b(instrumental|karaoke|no\\s*vocals|minus\\s*one|type\\s*beat|backing\\s*track|off\\s*vocal|inst\\.)\\b",
        )
        private val speedModRegex = Regex(
            "(?i)\\b(slowed|super\\s*slowed|ultra\\s*slowed|sped\\s*up|speed\\s*up|nightcore|daycore)\\b",
        )
        private val nonWordRegex = Regex("[^\\p{L}\\p{N}\\s]+")
        private val artistNoiseRegex = Regex(
            "(?i)\\s*(?:-\\s*topic|\\bvevo\\b|\\bofficial\\b|\\brecords\\b|\\bmusic\\s*channel\\b)\\s*",
        )
        private val dashSplitRegex = Regex("\\s+[-–—]\\s+")

        fun isInstrumentalTrackTitle(raw: String): Boolean = instrumentalRegex.containsMatchIn(raw)

        fun isSpeedModifiedTrackTitle(raw: String): Boolean = speedModRegex.containsMatchIn(raw)

        /**
         * Splits YouTube upload titles formatted as `"Artist - Song Title"` when the left segment
         * provides a cleaner artist than a generic channel/uploader name.
         */
        fun splitArtistAndTitle(rawTitle: String, rawArtist: String): Pair<String, String> {
            val parts = rawTitle.split(dashSplitRegex, limit = 2)
            if (parts.size == 2) {
                val left = parts[0].trim()
                val right = parts[1].trim()
                if (left.length in 2..40 && right.length >= 2) {
                    val rightIsJustRemixTag = cleanTrackTitle(right).isBlank()
                    if (!rightIsJustRemixTag) {
                        val cleanedArtist = cleanArtistName(rawArtist)
                        val leftMatchesArtist = cleanedArtist.isNotBlank() &&
                            computeTextSimilarity(left, cleanedArtist) >= 0.45
                        val genericUploader = rawArtist.contains("music", ignoreCase = true) ||
                            rawArtist.contains("lyrics", ignoreCase = true) ||
                            rawArtist.contains("records", ignoreCase = true) ||
                            rawArtist.contains("vevo", ignoreCase = true) ||
                            rawArtist.contains("official", ignoreCase = true) ||
                            rawArtist.equals("YouTube Music", ignoreCase = true)
                        if (leftMatchesArtist || genericUploader) {
                            return left to right
                        }
                    }
                }
            }
            return rawArtist to rawTitle
        }

        fun cleanTrackTitle(raw: String): String {
            var s = raw.replace(parensRegex, " ")
            s = s.replace(featRegex, " ")
            s = s.replace(remixSuffixRegex, " ")
            s = s.replace(Regex("[-|•]+\\s*$"), "")
            s = s.replace(extraSpacesRegex, " ").trim()
            return s.ifBlank { raw.trim() }
        }

        /**
         * Preserves `&` band names (e.g. `"Simon & Garfunkel"`, `"Florence & The Machine"`)
         * while stripping YouTube channel noise (`VEVO`, `Official`, `- Topic`, `Records`).
         */
        fun cleanArtistName(raw: String): String {
            val withoutNoise = raw.replace(artistNoiseRegex, " ")
                .replace(extraSpacesRegex, " ")
                .trim()
            // Split collaboration delimiters EXCEPT `&` when it's likely a band name
            val primary = withoutNoise
                .split(Regex("(?i),|\\s+x\\s+|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+|•"))
                .firstOrNull()
                ?.trim()
                .orEmpty()
            return primary.ifBlank { withoutNoise.ifBlank { raw.trim() } }
        }

        private fun normalizeTokens(raw: String): Set<String> {
            return raw.lowercase()
                .replace(nonWordRegex, " ")
                .split(" ")
                .map { it.trim() }
                .filter { it.length >= 2 }
                .toSet()
        }

        fun computeTextSimilarity(a: String, b: String): Double {
            val cleanA = a.lowercase().replace(nonWordRegex, " ").replace(extraSpacesRegex, " ").trim()
            val cleanB = b.lowercase().replace(nonWordRegex, " ").replace(extraSpacesRegex, " ").trim()
            if (cleanA.isEmpty() || cleanB.isEmpty()) return 0.0
            if (cleanA == cleanB) return 1.0
            if (cleanA.length >= 4 && cleanB.length >= 4 && (cleanA.contains(cleanB) || cleanB.contains(cleanA))) {
                val shorter = minOf(cleanA.length, cleanB.length).toDouble()
                val longer = maxOf(cleanA.length, cleanB.length).toDouble()
                return (0.72 + 0.25 * (shorter / longer)).coerceAtMost(0.98)
            }
            val tokA = normalizeTokens(cleanA)
            val tokB = normalizeTokens(cleanB)
            if (tokA.isEmpty() || tokB.isEmpty()) return 0.0
            val inter = tokA.intersect(tokB).size.toDouble()
            val union = tokA.union(tokB).size.toDouble()
            return inter / union.coerceAtLeast(1.0)
        }

        /**
         * Strict candidate verification:
         * rejects instrumental tracks, mismatched songs, bad durations, and unsynced/too-short LRC.
         */
        fun evaluateCandidate(
            candidateTitle: String,
            candidateArtist: String,
            candidateDuration: Double,
            candidateInstrumental: Boolean,
            syncedLyrics: String?,
            rawTitle: String,
            rawArtist: String,
            targetDuration: Double,
        ): Double? {
            if (candidateInstrumental) return null
            if (isInstrumentalTrackTitle(rawTitle)) return null
            if (syncedLyrics.isNullOrBlank()) return null

            val parsed = LrcParser.parseLRC(syncedLyrics)
            if (parsed.size < 4) return null

            val (splitArtist, splitTitle) = splitArtistAndTitle(rawTitle, rawArtist)
            val cleanTargetTitle = cleanTrackTitle(splitTitle)
            val cleanTargetArtist = cleanArtistName(splitArtist)
            val cleanCandTitle = cleanTrackTitle(candidateTitle)
            val cleanCandArtist = cleanArtistName(candidateArtist)
            val speedModified = isSpeedModifiedTrackTitle(rawTitle)

            val titleSim = maxOf(
                computeTextSimilarity(cleanTargetTitle, cleanCandTitle),
                computeTextSimilarity(cleanTrackTitle(rawTitle), cleanCandTitle),
                computeTextSimilarity(rawTitle, candidateTitle),
            )
            val minTitleSim = if (speedModified) 0.72 else 0.62
            if (titleSim < minTitleSim) return null

            val artistSim = maxOf(
                computeTextSimilarity(cleanTargetArtist, cleanCandArtist),
                computeTextSimilarity(cleanArtistName(rawArtist), cleanCandArtist),
            )
            val artistMentionedInRaw = cleanCandArtist.length >= 3 &&
                (rawTitle.contains(cleanCandArtist, ignoreCase = true) ||
                    rawArtist.contains(cleanCandArtist, ignoreCase = true))
            val targetMentionedInCand = cleanTargetArtist.length >= 3 &&
                candidateArtist.contains(cleanTargetArtist, ignoreCase = true)

            val artistMatches = artistSim >= 0.50 || artistMentionedInRaw || targetMentionedInCand
            if (!artistMatches) {
                if (!(speedModified && titleSim >= 0.90)) return null
            }

            if (targetDuration > 20.0 && candidateDuration > 20.0) {
                val diff = abs(candidateDuration - targetDuration)
                if (speedModified) {
                    val ratio = targetDuration / candidateDuration
                    if (ratio < 0.62 || ratio > 1.55) return null
                } else {
                    if (diff > 14.0) return null
                }
            }

            val durPenalty = if (targetDuration > 20.0 && candidateDuration > 20.0) {
                abs(candidateDuration - targetDuration) / 60.0
            } else {
                0.0
            }
            return titleSim * 2.0 + (if (artistMatches) 1.0 else 0.0) + artistSim - durPenalty
        }

        /**
         * Tier-2 Relaxed Fuzzy LRCLIB candidate scoring:
         * supports synced LRC (preferred) or plain text lyrics while rejecting instrumentals & unrelated songs.
         */
        fun evaluateRelaxedCandidate(
            candidateTitle: String,
            candidateArtist: String,
            candidateDuration: Double,
            candidateInstrumental: Boolean,
            syncedLyrics: String?,
            plainLyrics: String?,
            rawTitle: String,
            rawArtist: String,
            targetDuration: Double,
        ): Double? {
            if (candidateInstrumental) return null
            if (isInstrumentalTrackTitle(rawTitle)) return null

            val hasSynced = !syncedLyrics.isNullOrBlank() && LrcParser.parseLRC(syncedLyrics).size >= 4
            val hasPlain = !plainLyrics.isNullOrBlank() && plainLyrics.lines().count { it.trim().isNotEmpty() } >= 4
            if (!hasSynced && !hasPlain) return null

            val (splitArtist, splitTitle) = splitArtistAndTitle(rawTitle, rawArtist)
            val cleanTargetTitle = cleanTrackTitle(splitTitle)
            val cleanTargetArtist = cleanArtistName(splitArtist)
            val cleanCandTitle = cleanTrackTitle(candidateTitle)
            val cleanCandArtist = cleanArtistName(candidateArtist)
            val speedModified = isSpeedModifiedTrackTitle(rawTitle)

            val titleSim = maxOf(
                computeTextSimilarity(cleanTargetTitle, cleanCandTitle),
                computeTextSimilarity(cleanTrackTitle(rawTitle), cleanCandTitle),
                computeTextSimilarity(rawTitle, candidateTitle),
            )
            if (titleSim < 0.48) return null

            val artistSim = maxOf(
                computeTextSimilarity(cleanTargetArtist, cleanCandArtist),
                computeTextSimilarity(cleanArtistName(rawArtist), cleanCandArtist),
            )
            val artistMentioned = cleanCandArtist.length >= 3 &&
                (rawTitle.contains(cleanCandArtist, ignoreCase = true) ||
                    rawArtist.contains(cleanCandArtist, ignoreCase = true) ||
                    candidateArtist.contains(cleanTargetArtist, ignoreCase = true))
            val artistOk = artistSim >= 0.30 || artistMentioned
            if (!artistOk && titleSim < 0.78) return null

            if (targetDuration > 20.0 && candidateDuration > 20.0) {
                val diff = abs(candidateDuration - targetDuration)
                if (speedModified) {
                    val ratio = targetDuration / candidateDuration
                    if (ratio < 0.52 || ratio > 1.78) return null
                } else if (diff > 36.0) {
                    return null
                }
            }

            val durPenalty = if (targetDuration > 20.0 && candidateDuration > 20.0) {
                abs(candidateDuration - targetDuration) / 90.0
            } else {
                0.0
            }
            val syncedBonus = if (hasSynced) 1.5 else 0.0
            return syncedBonus + titleSim * 2.0 + artistSim + (if (artistOk) 0.6 else 0.0) - durPenalty
        }
    }

    private fun readCachedLyrics(videoId: String): TrackLyrics? {
        val now = System.currentTimeMillis()
        synchronized(memoryCacheLock) {
            val hit = memoryCache[videoId]
            if (hit != null) {
                val (lyrics, cachedAt) = hit
                if (lyrics.isSynced || (now - cachedAt) < UNSYNCED_CACHE_TTL_MS) {
                    return lyrics
                }
                memoryCache.remove(videoId)
            }
        }
        val dir = diskCacheDir ?: return null
        val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(dir, "$safeId.json")
        return synchronized(diskCacheLock) {
            if (!file.isFile) return@synchronized null
            val modifiedAt = file.lastModified()
            runCatching {
                val decoded = json.decodeFromString<TrackLyrics>(file.readText())
                if (!decoded.isSynced && (now - modifiedAt) >= UNSYNCED_CACHE_TTL_MS) {
                    return@synchronized null
                }
                synchronized(memoryCacheLock) { memoryCache[videoId] = decoded to modifiedAt }
                decoded
            }.getOrNull()
        }
    }

    private fun writeCachedLyrics(videoId: String, lyrics: TrackLyrics) {
        val now = System.currentTimeMillis()
        synchronized(memoryCacheLock) {
            memoryCache[videoId] = lyrics to now
        }
        val dir = diskCacheDir ?: return
        synchronized(diskCacheLock) {
            runCatching {
                val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val file = File(dir, "$safeId.json")
                OfflineAndStatsStore.writeTextAtomically(file, json.encodeToString(lyrics))
                val files = dir.listFiles()
                    ?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
                    .orEmpty()
                if (files.size > MAX_DISK_CACHE_FILES) {
                    files.sortedBy { it.lastModified() }
                        .take(files.size - MAX_DISK_CACHE_FILES)
                        .forEach { runCatching { it.delete() } }
                }
            }
        }
    }

    private fun pickVerifiedSyncedCandidate(
        items: List<JsonObject>,
        rawTitle: String,
        rawArtist: String,
        targetDuration: Double,
    ): JsonObject? {
        var bestObj: JsonObject? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (obj in items) {
            val candTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candDur = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val candInst = obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            val score = evaluateCandidate(
                candidateTitle = candTitle,
                candidateArtist = candArtist,
                candidateDuration = candDur,
                candidateInstrumental = candInst,
                syncedLyrics = synced,
                rawTitle = rawTitle,
                rawArtist = rawArtist,
                targetDuration = targetDuration,
            ) ?: continue
            if (score > bestScore) {
                bestScore = score
                bestObj = obj
            }
        }
        return bestObj
    }

    private fun pickRelaxedCandidate(
        items: List<JsonObject>,
        rawTitle: String,
        rawArtist: String,
        targetDuration: Double,
    ): JsonObject? {
        var bestObj: JsonObject? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (obj in items) {
            val candTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candDur = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val candInst = obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
            val score = evaluateRelaxedCandidate(
                candidateTitle = candTitle,
                candidateArtist = candArtist,
                candidateDuration = candDur,
                candidateInstrumental = candInst,
                syncedLyrics = synced,
                plainLyrics = plain,
                rawTitle = rawTitle,
                rawArtist = rawArtist,
                targetDuration = targetDuration,
            ) ?: continue
            if (score > bestScore) {
                bestScore = score
                bestObj = obj
            }
        }
        return bestObj
    }

    private fun queryLrclibSearch(query: String): List<JsonObject> {
        val url = "https://lrclib.net/api/search?q=${URLEncoder.encode(query, "UTF-8")}"
        val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray.mapNotNull {
                    runCatching { it.jsonObject }.getOrNull()
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrElse { emptyList() }
    }

    /**
     * 3-Tier Multi-Source Lyrics Lookup with in-memory + disk caching keyed by [videoId]:
     * 1) LRCLIB strict synced match (`/api/get` + `/api/search`)
     * 2) LRCLIB relaxed fuzzy synced/plain match (looser duration/artist check; still rejects instrumentals)
     * 3) YouTube Music native timed/plain lyrics fallback (`ytNativeFallback` -> `"Lirik YT Music"`)
     */
    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationSeconds: Double,
        videoId: String? = null,
        forceRefresh: Boolean = false,
        ytNativeFallback: (suspend () -> TrackLyrics?)? = null,
    ): TrackLyrics? =
        withContext(Dispatchers.IO) {
            if (isInstrumentalTrackTitle(title)) return@withContext null

            val canCache = !videoId.isNullOrBlank() && durationSeconds > 15.0
            if (canCache && !forceRefresh) {
                readCachedLyrics(videoId!!)?.let { return@withContext it }
            }

            fun cacheAndReturn(result: TrackLyrics): TrackLyrics {
                if (canCache) writeCachedLyrics(videoId!!, result)
                return result
            }

            runCatching {
                val (splitArtist, splitTitle) = splitArtistAndTitle(title, artist)
                val cleanTitle = cleanTrackTitle(splitTitle)
                val cleanArtist = cleanArtistName(splitArtist)
                // CRITICAL: ONLY run timestamp scaling on confirmed speed-modified tracks!
                val allowSpeedScale = isSpeedModifiedTrackTitle(title)
                val collectedPool = mutableListOf<JsonObject>()

                // Tier 1A: Exact LRCLIB /api/get — verify strictly before accepting
                if (!allowSpeedScale && cleanArtist.isNotBlank()) {
                    val qTitle = URLEncoder.encode(cleanTitle, "UTF-8")
                    val qArtist = URLEncoder.encode(cleanArtist, "UTF-8")
                    val durParam = if (durationSeconds > 15.0) "&duration=${durationSeconds.toInt()}" else ""
                    val url = "https://lrclib.net/api/get?track_name=$qTitle&artist_name=$qArtist$durParam"
                    val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
                    runCatching {
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                                collectedPool.add(obj)
                                val candTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull ?: cleanTitle
                                val candArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull ?: cleanArtist
                                val lrcDur = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                                val candInst = obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true
                                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                                if (evaluateCandidate(
                                        candTitle, candArtist, lrcDur, candInst, synced,
                                        title, artist, durationSeconds,
                                    ) != null
                                ) {
                                    LrcParser.buildTrackLyrics(
                                        syncedLrc = synced,
                                        plainLyrics = null,
                                        source = "LRCLIB Synced",
                                        targetDuration = durationSeconds,
                                        lrcDuration = lrcDur,
                                        allowSpeedScale = false,
                                    )?.let { return@withContext cacheAndReturn(it) }
                                }
                            }
                        }
                    }.onFailure {
                        if (it is CancellationException) throw it
                    }
                }

                // Tier 1B: Search with cleanTitle + cleanArtist, strictly verified
                val search1 = queryLrclibSearch("$cleanTitle $cleanArtist".trim())
                collectedPool.addAll(search1)
                val verified1 = pickVerifiedSyncedCandidate(search1, title, artist, durationSeconds)
                if (verified1 != null) {
                    val lrcDur = verified1["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    LrcParser.buildTrackLyrics(
                        syncedLrc = verified1["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
                        plainLyrics = null,
                        source = "LRCLIB Synced",
                        targetDuration = durationSeconds,
                        lrcDuration = lrcDur,
                        allowSpeedScale = allowSpeedScale,
                    )?.let { return@withContext cacheAndReturn(it) }
                }

                // Tier 1C: Title-only search (for remixer channels / slowed uploads / split titles)
                val searchTitle = if (cleanTitle.length >= 3) queryLrclibSearch(cleanTitle) else emptyList()
                collectedPool.addAll(searchTitle)
                if (searchTitle.isNotEmpty()) {
                    val verified2 = pickVerifiedSyncedCandidate(searchTitle, title, artist, durationSeconds)
                    if (verified2 != null) {
                        val lrcDur = verified2["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                        LrcParser.buildTrackLyrics(
                            syncedLrc = verified2["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
                            plainLyrics = null,
                            source = "LRCLIB Synced",
                            targetDuration = durationSeconds,
                            lrcDuration = lrcDur,
                            allowSpeedScale = allowSpeedScale,
                        )?.let { return@withContext cacheAndReturn(it) }
                    }
                }

                // Tier 2: LRCLIB relaxed fuzzy match (prefers synced, cleanly allows plain text fallback)
                val relaxed = pickRelaxedCandidate(collectedPool, title, artist, durationSeconds)
                if (relaxed != null) {
                    val lrcDur = relaxed["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    val synced = relaxed["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                    val plain = relaxed["plainLyrics"]?.jsonPrimitive?.contentOrNull
                    LrcParser.buildTrackLyrics(
                        syncedLrc = synced,
                        plainLyrics = null,
                        source = "LRCLIB Synced",
                        targetDuration = durationSeconds,
                        lrcDuration = lrcDur,
                        allowSpeedScale = allowSpeedScale,
                    )?.let { return@withContext cacheAndReturn(it) }
                    LrcParser.buildPlainTrackLyrics(
                        plainLyrics = plain,
                        source = "LRCLIB",
                    )?.let { return@withContext cacheAndReturn(it) }
                }

                // Tier 3: YouTube Music native lyrics (timed synced or plain)
                ytNativeFallback?.invoke()?.let { return@withContext cacheAndReturn(it) }

                null
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrNull()
        }

    /**
     * Translates lyrics in bounded chunks (<= 24 lines / <= 1200 encoded chars) so long songs never hit HTTP 414.
     */
    suspend fun translateLyrics(lines: List<String>, lang: LyricsTranslateLang): List<String> =
        withContext(Dispatchers.IO) {
            if (lang == LyricsTranslateLang.OFF || lines.isEmpty()) return@withContext lines
            val target = if (lang == LyricsTranslateLang.ID) "id" else "en"
            runCatching {
                val chunks = mutableListOf<List<String>>()
                var currentChunk = mutableListOf<String>()
                var currentLen = 0
                for (line in lines) {
                    // Exact UTF-8 percent-encoded length protects CJK/Hangul/Cyrillic from HTTP 414!
                    val encodedLen = URLEncoder.encode(line, "UTF-8").length + 3
                    if (currentChunk.isNotEmpty() && (currentChunk.size >= 24 || currentLen + encodedLen > 1200)) {
                        chunks.add(currentChunk)
                        currentChunk = mutableListOf()
                        currentLen = 0
                    }
                    currentChunk.add(line)
                    currentLen += encodedLen
                }
                if (currentChunk.isNotEmpty()) chunks.add(currentChunk)

                val out = ArrayList<String>(lines.size)
                for (chunk in chunks) {
                    val translatedChunk = translateSingleChunk(chunk, target)
                    out.addAll(translatedChunk)
                }
                lines.indices.map { i -> out.getOrElse(i) { lines[i] } }
            }.onFailure {
                if (it is CancellationException) throw it
            }.getOrElse { lines }
        }

    private fun translateSingleChunk(chunk: List<String>, targetLang: String): List<String> {
        val joined = chunk.joinToString("\n")
        val encoded = URLEncoder.encode(joined, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return chunk
            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
            val segs = arr.getOrNull(0)?.jsonArray ?: return chunk
            val full = segs.mapNotNull { it.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull }.joinToString("")
            val split = full.lines()
            chunk.indices.map { i -> split.getOrElse(i) { chunk[i] } }
        }
    }

    suspend fun fetchSponsorBlock(videoId: String): List<SponsorBlockSegment> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=[%22music_offtopic%22,%22sponsor%22,%22intro%22,%22outro%22]"
            val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                arr.mapNotNull { el ->
                    val obj = el.jsonObject
                    val seg = obj["segment"]?.jsonArray ?: return@mapNotNull null
                    val start = seg.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val end = seg.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val cat = obj["category"]?.jsonPrimitive?.contentOrNull ?: "music_offtopic"
                    SponsorBlockSegment(start, end, cat)
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrElse { emptyList() }
    }

    suspend fun previewSpotifyUrl(rawUrl: String): SpotifyPreviewResult = withContext(Dispatchers.IO) {
        val match = Regex("open\\.spotify\\.com/(?:intl-[a-z]+/)?(playlist|album)/([a-zA-Z0-9]+)").find(rawUrl)
            ?: throw IllegalArgumentException("Tautan Spotify tidak valid. Gunakan link playlist atau album open.spotify.com.")
        val kind = match.groupValues[1]
        val id = match.groupValues[2]
        val embedUrl = "https://open.spotify.com/embed/$kind/$id"
        val req = Request.Builder().url(embedUrl).header("User-Agent", "Mozilla/5.0").build()
        val html = httpClient.newCall(req).execute().use { it.body?.string().orEmpty() }
        val nextMatch = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">([\\s\\S]*?)</script>").find(html)
            ?: throw IllegalStateException("Gagal membaca daftar lagu publik Spotify.")
        val root = json.parseToJsonElement(nextMatch.groupValues[1]).jsonObject
        val entity = root["props"]?.jsonObject?.get("pageProps")?.jsonObject
            ?.get("state")?.jsonObject?.get("data")?.jsonObject?.get("entity")?.jsonObject
            ?: throw IllegalStateException("Playlist atau album Spotify bersifat privat.")

        val title = entity["name"]?.jsonPrimitive?.contentOrNull ?: "Playlist Spotify"
        val trackList = entity["trackList"]?.jsonArray ?: throw IllegalStateException("Daftar lagu kosong.")
        val seeds = trackList.mapNotNull { el ->
            val obj = el.jsonObject
            val t = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val a = obj["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty()
            SpotifyTrackSeed(t, a)
        }
        SpotifyPreviewResult(title, seeds)
    }

    suspend fun matchSpotifySeeds(seeds: List<SpotifyTrackSeed>, ytClient: YTMusicClient): List<Track> =
        coroutineScope {
            val semaphore = Semaphore(4)
            seeds.take(60).map { seed ->
                async {
                    semaphore.withPermit {
                        val res = ytClient.search("${seed.title} ${seed.artist}", SearchFilter.SONGS)
                        res.tracks.firstOrNull()
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.id }
        }
}
