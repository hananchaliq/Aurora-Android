package com.aurora.music.data

import com.aurora.music.BuildConfig
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Keyless Spotify Dual-Source Music Catalog Service for Aurora Android:
 * - Zero user API keys required, bounded timeouts, graceful fallback with zero crashes.
 * - Tier 1: Spotify public anonymous web token + Web API catalog search (best-effort)
 * - Tier 2: Deezer Open Public Catalog API (keyless HTTPS JSON, high-res album art)
 * - Tier 3: Apple iTunes Public Search API (keyless HTTPS JSON, 600×600 artwork)
 * - Direct `open.spotify.com/track/<id>` link parsing via Spotify embed metadata
 * - 1-tap background YouTube Music matcher & cache (`spotifyId -> ytVideoId`) for ad-free playback.
 */
class SpotifyCatalogService(baseHttpClient: OkHttpClient) {
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val resolvedTrackCache = ConcurrentHashMap<String, Track>()

    @Volatile private var cachedAnonToken: String? = null
    @Volatile private var cachedAnonExpiryMs: Long = 0L

    suspend fun searchCatalog(query: String, limit: Int = 20): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val safeLimit = limit.coerceIn(1, 30)

        // Direct open.spotify.com/track/<id> link lookup
        extractSpotifyTrackId(trimmed)?.let { directId ->
            fetchSpotifyTrackEmbed(directId)?.let { return@withContext listOf(it) }
        }

        // Tier 1: Spotify public anonymous web search (keyless best-effort)
        val spotifyTracks = runCatching { searchSpotifyWebPublic(trimmed, safeLimit) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse { emptyList() }
        if (spotifyTracks.isNotEmpty()) return@withContext spotifyTracks

        // Tier 2: Deezer open public catalog (keyless HTTPS JSON)
        val deezerTracks = runCatching { searchDeezerPublic(trimmed, safeLimit) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse { emptyList() }
        if (deezerTracks.isNotEmpty()) return@withContext deezerTracks

        // Tier 3: Apple iTunes public catalog (keyless HTTPS JSON)
        runCatching { searchItunesPublic(trimmed, safeLimit) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse { emptyList() }
    }

    fun getCachedResolvedTrack(spotifyTrack: Track): Track? {
        val key = cacheKeyFor(spotifyTrack)
        return resolvedTrackCache[key]
    }

    /**
     * Resolves a Spotify catalog [Track] to a playable ad-free YouTube Music [Track]
     * and caches `spotifyId -> ytVideoId` for instant repeat playback.
     */
    suspend fun resolveToYouTubeTrack(
        spotifyTrack: Track,
        ytClient: YTMusicClient,
    ): Track? = withContext(Dispatchers.IO) {
        if (!spotifyTrack.isSpotifyCatalog) return@withContext spotifyTrack
        val key = cacheKeyFor(spotifyTrack)
        resolvedTrackCache[key]?.let { return@withContext it }

        val query = "${spotifyTrack.title} ${spotifyTrack.artist}".trim()
        val results = ytClient.search(query, SearchFilter.SONGS).tracks
        val best = pickBestYouTubeMatch(spotifyTrack, results)
            ?: ytClient.search(spotifyTrack.title, SearchFilter.SONGS).tracks.firstOrNull()
            ?: return@withContext null

        val enriched = best.copy(
            title = best.title.ifBlank { spotifyTrack.title },
            artist = best.artist.ifBlank { spotifyTrack.artist },
            album = best.album ?: spotifyTrack.album,
            thumbnailURL = best.thumbnailURL?.takeIf { it.isNotBlank() } ?: spotifyTrack.thumbnailURL,
            durationSeconds = if (best.durationSeconds > 1.0) best.durationSeconds else spotifyTrack.durationSeconds,
            source = "ytmusic",
            spotifyId = spotifyTrack.spotifyId ?: spotifyTrack.id.removePrefix("sp_"),
        )
        resolvedTrackCache[key] = enriched
        enriched
    }

    private fun cacheKeyFor(track: Track): String {
        return track.spotifyId?.takeIf { it.isNotBlank() } ?: track.id
    }

    private fun fetchAnonymousSpotifyToken(): String? {
        val now = System.currentTimeMillis()
        val existing = cachedAnonToken
        if (!existing.isNullOrBlank() && now < cachedAnonExpiryMs - 30_000L) {
            return existing
        }
        val req = Request.Builder()
            .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val obj = json.parseToJsonElement(body).jsonObject
            val token = obj["accessToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val exp = obj["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.longOrNull ?: (now + 15 * 60_000L)
            cachedAnonToken = token
            cachedAnonExpiryMs = exp
            token
        }
    }

    private fun searchSpotifyWebPublic(query: String, limit: Int): List<Track> {
        val token = fetchAnonymousSpotifyToken() ?: return emptyList()
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.spotify.com/v1/search?q=$q&type=track&limit=$limit&market=ID"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 401 || resp.code == 403) {
                    cachedAnonToken = null
                    cachedAnonExpiryMs = 0L
                }
                return emptyList()
            }
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["tracks"]?.jsonObject?.get("items")?.jsonArray ?: return emptyList()
            items.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val sid = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artists = obj["artists"]?.jsonArray?.mapNotNull {
                    runCatching { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                }?.joinToString(", ").orEmpty().ifBlank { "Spotify Artist" }
                val albumObj = obj["album"]?.jsonObject
                val albumName = albumObj?.get("name")?.jsonPrimitive?.contentOrNull
                val thumb = albumObj?.get("images")?.jsonArray?.firstOrNull()?.let {
                    runCatching { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                }
                val durationSec = (obj["duration_ms"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 1000.0
                val explicit = obj["explicit"]?.jsonPrimitive?.booleanOrNull == true
                Track(
                    id = "sp_$sid",
                    title = title,
                    artist = artists,
                    album = albumName,
                    durationSeconds = durationSec,
                    thumbnailURL = thumb,
                    isExplicit = explicit,
                    source = "spotify",
                    spotifyId = sid,
                )
            }.distinctBy { it.id }
        }
    }

    private fun fetchSpotifyTrackEmbed(trackId: String): Track? {
        return runCatching {
            val req = Request.Builder()
                .url("https://open.spotify.com/embed/track/$trackId")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            val html = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            val nextMatch = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">([\\s\\S]*?)</script>").find(html)
                ?: return null
            val root = json.parseToJsonElement(nextMatch.groupValues[1]).jsonObject
            val entity = root["props"]?.jsonObject?.get("pageProps")?.jsonObject
                ?.get("state")?.jsonObject?.get("data")?.jsonObject?.get("entity")?.jsonObject
                ?: return null
            val title = entity["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val artists = entity["artists"]?.jsonArray?.mapNotNull {
                runCatching { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }?.joinToString(", ").orEmpty().ifBlank { "Spotify" }
            val durationSec = (entity["duration"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 1000.0
            val thumb = entity["visualIdentity"]?.jsonObject?.get("image")?.jsonArray?.firstOrNull()?.let {
                runCatching { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }
            Track(
                id = "sp_$trackId",
                title = title,
                artist = artists,
                durationSeconds = durationSec,
                thumbnailURL = thumb,
                isExplicit = entity["isExplicit"]?.jsonPrimitive?.booleanOrNull == true,
                source = "spotify",
                spotifyId = trackId,
            )
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    private fun searchDeezerPublic(query: String, limit: Int): List<Track> {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.deezer.com/search?q=$q&limit=$limit"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "AuroraMusic/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/json")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val data = root["data"]?.jsonArray ?: return emptyList()
            data.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Spotify Catalog" }
                val albumObj = obj["album"]?.jsonObject
                val album = albumObj?.get("title")?.jsonPrimitive?.contentOrNull
                val thumb = albumObj?.get("cover_big")?.jsonPrimitive?.contentOrNull
                    ?: albumObj?.get("cover_xl")?.jsonPrimitive?.contentOrNull
                    ?: albumObj?.get("cover_medium")?.jsonPrimitive?.contentOrNull
                val dur = (obj["duration"]?.jsonPrimitive?.intOrNull ?: 0).toDouble()
                val explicit = obj["explicit_lyrics"]?.jsonPrimitive?.booleanOrNull == true
                Track(
                    id = "sp_dz_$rawId",
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = dur,
                    thumbnailURL = thumb,
                    isExplicit = explicit,
                    source = "spotify",
                    spotifyId = "dz_$rawId",
                )
            }.distinctBy { it.id }
        }
    }

    private fun searchItunesPublic(query: String, limit: Int): List<Track> {
        val q = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$q&entity=song&limit=$limit&country=ID"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "AuroraMusic/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/json")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"]?.jsonArray ?: return emptyList()
            results.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val rawId = obj["trackId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["trackName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Spotify Catalog" }
                val album = obj["collectionName"]?.jsonPrimitive?.contentOrNull
                val thumbRaw = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull
                val thumb = thumbRaw?.replace("100x100bb", "600x600bb")
                val dur = (obj["trackTimeMillis"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 1000.0
                val explicit = obj["trackExplicitness"]?.jsonPrimitive?.contentOrNull.equals("explicit", ignoreCase = true)
                Track(
                    id = "sp_it_$rawId",
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = dur,
                    thumbnailURL = thumb,
                    isExplicit = explicit,
                    source = "spotify",
                    spotifyId = "it_$rawId",
                )
            }.distinctBy { it.id }
        }
    }

    companion object {
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"
        private val spotifyTrackUrlRegex = Regex("open\\.spotify\\.com/(?:intl-[a-z]+/)?track/([a-zA-Z0-9]+)")

        internal fun extractSpotifyTrackId(raw: String): String? {
            return spotifyTrackUrlRegex.find(raw)?.groupValues?.getOrNull(1)
        }

        internal fun pickBestYouTubeMatch(spotifyTrack: Track, candidates: List<Track>): Track? {
            if (candidates.isEmpty()) return null
            val targetTitle = LyricsAndSpotifyService.cleanTrackTitle(spotifyTrack.title)
            val targetArtist = LyricsAndSpotifyService.cleanArtistName(spotifyTrack.artist)
            val targetInstrumental = LyricsAndSpotifyService.isInstrumentalTrackTitle(spotifyTrack.title)

            var best: Track? = null
            var bestScore = Double.NEGATIVE_INFINITY
            for (cand in candidates.take(10)) {
                val titleSim = maxOf(
                    LyricsAndSpotifyService.computeTextSimilarity(targetTitle, LyricsAndSpotifyService.cleanTrackTitle(cand.title)),
                    LyricsAndSpotifyService.computeTextSimilarity(spotifyTrack.title, cand.title),
                )
                val artistSim = LyricsAndSpotifyService.computeTextSimilarity(
                    targetArtist,
                    LyricsAndSpotifyService.cleanArtistName(cand.artist),
                )
                val durPenalty = if (spotifyTrack.durationSeconds > 15.0 && cand.durationSeconds > 15.0) {
                    (abs(cand.durationSeconds - spotifyTrack.durationSeconds) / 45.0).coerceAtMost(1.5)
                } else {
                    0.0
                }
                val instPenalty = if (!targetInstrumental && LyricsAndSpotifyService.isInstrumentalTrackTitle(cand.title)) {
                    1.2
                } else {
                    0.0
                }
                val score = titleSim * 2.4 + artistSim * 1.4 - durPenalty - instPenalty
                if (score > bestScore) {
                    bestScore = score
                    best = cand
                }
            }
            return best ?: candidates.firstOrNull()
        }
    }
}
