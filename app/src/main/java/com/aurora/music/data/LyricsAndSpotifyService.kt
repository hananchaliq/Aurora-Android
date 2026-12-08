package com.aurora.music.data

import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SponsorBlockSegment
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import kotlin.math.abs

data class SpotifyTrackSeed(val title: String, val artist: String)
data class SpotifyPreviewResult(val title: String, val seeds: List<SpotifyTrackSeed>)

class LyricsAndSpotifyService(private val httpClient: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private val parensRegex = Regex("\\([^)]*\\)|\\[[^]]*]")
        private val remixSuffixRegex = Regex(
            "(?i)\\b(slowed(\\s*\\+?\\s*reverb)?|super\\s*slowed|ultra\\s*slowed|sped\\s*up|speed\\s*up|nightcore|reverb|bass\\s*boosted|8d\\s*audio|instrumental|official\\s*(music\\s*)?video|official\\s*audio|lyric\\s*video|lyrics|audio\\s*edit|remix|tiktok\\s*version|version)\\b",
        )
        private val featRegex = Regex("(?i)\\b(feat\\.?|ft\\.?)\\s+.*$")
        private val extraSpacesRegex = Regex("\\s{2,}")

        fun cleanTrackTitle(raw: String): String {
            var s = raw.replace(parensRegex, " ")
            s = s.replace(featRegex, " ")
            s = s.replace(remixSuffixRegex, " ")
            s = s.replace(Regex("[-|•]+\\s*$"), "")
            s = s.replace(extraSpacesRegex, " ").trim()
            return s.ifBlank { raw.trim() }
        }

        fun cleanArtistName(raw: String): String {
            val first = raw.split(",", "&", " x ", " X ", " feat.", " ft.", "•").firstOrNull()?.trim().orEmpty()
            return first.replace(Regex("(?i)\\s*-\\s*topic$"), "").trim().ifBlank { raw.trim() }
        }
    }

    private fun pickBestLrcCandidate(items: List<JsonObject>, targetDuration: Double): Pair<JsonObject?, JsonObject?> {
        val syncedList = items.filter { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
        val plainList = items.filter { !it["plainLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
        val bestSynced = syncedList.minByOrNull { obj ->
            val d = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: targetDuration
            if (targetDuration > 0.0) abs(d - targetDuration) else 0.0
        }
        val bestPlain = plainList.firstOrNull()
        return bestSynced to bestPlain
    }

    private fun queryLrclibSearch(query: String): List<JsonObject> {
        val url = "https://lrclib.net/api/search?q=${URLEncoder.encode(query, "UTF-8")}"
        val req = Request.Builder().url(url).header("User-Agent", "AuroraMusic/1.1.0").build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray.mapNotNull {
                    runCatching { it.jsonObject }.getOrNull()
                }
            }
        }.getOrElse { emptyList() }
    }

    suspend fun fetchLyrics(title: String, artist: String, durationSeconds: Double): TrackLyrics? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanTitle = cleanTrackTitle(title)
                val cleanArtist = cleanArtistName(artist)
                var plainFallback: Pair<String, Double>? = null

                // 1) Try exact LRCLIB /api/get — immediately return ONLY if syncedLyrics exists
                val qTitle = URLEncoder.encode(cleanTitle, "UTF-8")
                val qArtist = URLEncoder.encode(cleanArtist, "UTF-8")
                val dur = durationSeconds.toInt().coerceAtLeast(1)
                val url = "https://lrclib.net/api/get?track_name=$qTitle&artist_name=$qArtist&duration=$dur"
                val req = Request.Builder().url(url).header("User-Agent", "AuroraMusic/1.1.0").build()
                runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
                            val lrcDur = obj["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                            if (!synced.isNullOrBlank()) {
                                LrcParser.buildTrackLyrics(synced, null, "LRCLIB Synced", durationSeconds, lrcDur)
                                    ?.let { return@withContext it }
                            }
                            if (!plain.isNullOrBlank()) {
                                plainFallback = plain to lrcDur
                            }
                        }
                    }
                }

                // 2) Search with cleanTitle + cleanArtist, strongly preferring syncedLyrics
                val search1 = queryLrclibSearch("$cleanTitle $cleanArtist")
                val (synced1, plain1) = pickBestLrcCandidate(search1, durationSeconds)
                if (synced1 != null) {
                    val lrcDur = synced1["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    LrcParser.buildTrackLyrics(
                        synced1["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
                        null,
                        "LRCLIB Synced",
                        durationSeconds,
                        lrcDur,
                    )?.let { return@withContext it }
                }
                if (plainFallback == null && plain1 != null) {
                    plain1["plainLyrics"]?.jsonPrimitive?.contentOrNull?.let {
                        plainFallback = it to (plain1["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0)
                    }
                }

                // 3) Title-only fallback (critical for slowed/reverb reuploads with remixer channel names!)
                if (cleanTitle.length >= 2) {
                    val search2 = queryLrclibSearch(cleanTitle)
                    val (synced2, plain2) = pickBestLrcCandidate(search2, durationSeconds)
                    if (synced2 != null) {
                        val lrcDur = synced2["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                        LrcParser.buildTrackLyrics(
                            synced2["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
                            null,
                            "LRCLIB Synced",
                            durationSeconds,
                            lrcDur,
                        )?.let { return@withContext it }
                    }
                    if (plainFallback == null && plain2 != null) {
                        plain2["plainLyrics"]?.jsonPrimitive?.contentOrNull?.let {
                            plainFallback = it to (plain2["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0)
                        }
                    }
                }

                // 4) Auto-synced proportional plain fallback so lyrics ALWAYS animate and seek on tap
                plainFallback?.let { (plainText, lrcDur) ->
                    LrcParser.buildTrackLyrics(null, plainText, "LRCLIB", durationSeconds, lrcDur)
                }
            }.getOrNull()
        }

    suspend fun translateLyrics(lines: List<String>, lang: LyricsTranslateLang): List<String> =
        withContext(Dispatchers.IO) {
            if (lang == LyricsTranslateLang.OFF || lines.isEmpty()) return@withContext lines
            val target = if (lang == LyricsTranslateLang.ID) "id" else "en"
            runCatching {
                val joined = lines.joinToString("\n")
                val encoded = URLEncoder.encode(joined, "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t&q=$encoded"
                val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext lines
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                    val segs = arr.getOrNull(0)?.jsonArray ?: return@withContext lines
                    val full = segs.mapNotNull { it.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull }.joinToString("")
                    val split = full.lines()
                    lines.indices.map { i -> split.getOrElse(i) { lines[i] } }
                }
            }.getOrElse { lines }
        }

    suspend fun fetchSponsorBlock(videoId: String): List<SponsorBlockSegment> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=[%22music_offtopic%22,%22sponsor%22,%22intro%22,%22outro%22]"
            val req = Request.Builder().url(url).header("User-Agent", "AuroraMusic/1.1.0").build()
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

    suspend fun matchSpotifySeeds(seeds: List<SpotifyTrackSeed>, ytClient: YTMusicClient): List<Track> {
        val matched = mutableListOf<Track>()
        for (seed in seeds.take(60)) {
            val res = ytClient.search("${seed.title} ${seed.artist}", SearchFilter.SONGS)
            res.tracks.firstOrNull()?.let { matched.add(it) }
        }
        return matched.distinctBy { it.id }
    }
}
