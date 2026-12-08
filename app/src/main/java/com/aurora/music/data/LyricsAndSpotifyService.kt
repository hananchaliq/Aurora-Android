package com.aurora.music.data

import com.aurora.music.model.LyricsTranslateLang
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SponsorBlockSegment
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class SpotifyTrackSeed(val title: String, val artist: String)
data class SpotifyPreviewResult(val title: String, val seeds: List<SpotifyTrackSeed>)

class LyricsAndSpotifyService(private val httpClient: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchLyrics(title: String, artist: String, durationSeconds: Double): TrackLyrics? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanTitle = title.replace(Regex("\\([^)]*\\)"), "").trim().ifBlank { title }
                val qTitle = URLEncoder.encode(cleanTitle, "UTF-8")
                val qArtist = URLEncoder.encode(artist, "UTF-8")
                val dur = durationSeconds.toInt().coerceAtLeast(1)
                val url = "https://lrclib.net/api/get?track_name=$qTitle&artist_name=$qArtist&duration=$dur"
                val req = Request.Builder().url(url).header("User-Agent", "AuroraMusic/1.0.1").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull
                        LrcParser.buildTrackLyrics(synced, plain, "LRCLIB Synced")?.let { return@withContext it }
                    }
                }

                val searchUrl = "https://lrclib.net/api/search?q=${URLEncoder.encode("$cleanTitle $artist", "UTF-8")}"
                val sReq = Request.Builder().url(searchUrl).header("User-Agent", "AuroraMusic/1.0.1").build()
                httpClient.newCall(sReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                    val best = arr.firstOrNull()?.jsonObject ?: return@withContext null
                    LrcParser.buildTrackLyrics(
                        best["syncedLyrics"]?.jsonPrimitive?.contentOrNull,
                        best["plainLyrics"]?.jsonPrimitive?.contentOrNull,
                        "LRCLIB",
                    )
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
            val req = Request.Builder().url(url).header("User-Agent", "AuroraMusic/1.0.1").build()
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
