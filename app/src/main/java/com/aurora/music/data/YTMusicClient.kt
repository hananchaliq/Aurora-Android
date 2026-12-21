package com.aurora.music.data

import com.aurora.music.model.AudioQuality
import com.aurora.music.model.CollectionDetail
import com.aurora.music.model.CollectionKind
import com.aurora.music.model.HomeShelf
import com.aurora.music.model.LyricLine
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SearchResults
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class ResolvedAndroidStream(
    val streamUrl: String,
    val durationSeconds: Double?,
    val bitrate: Int,
    val badge: String,
    val userAgent: String,
    val isOffline: Boolean = false,
    val mimeType: String = "",
    val isHls: Boolean = false,
    val isProgressiveFallback: Boolean = false,
    val expiresAtMs: Long = System.currentTimeMillis() + 3 * 3_600_000L,
    val clientLabel: String = "",
)

class YTMusicClient(private val authStore: YTMusicAuthStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val probeHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheEpoch = AtomicLong(0L)
    private val streamCache = ConcurrentHashMap<String, ResolvedAndroidStream>()
    private val inFlightStreams = ConcurrentHashMap<String, CompletableDeferred<ResolvedAndroidStream>>()

    @Volatile
    private var anonymousVisitorData: String? = null

    @Volatile
    private var anonymousVisitorFetchedAtMs: Long = 0L

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val host: String = "https://music.youtube.com",
        val osName: String? = null,
        val osVersion: String? = null,
        val platform: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val clientHeaderId: String = "67",
        val label: String = clientName,
    )

    private data class StreamAttempt(
        val profile: ClientProfile,
        val refreshAnonymousVisitor: Boolean = false,
        val useAuth: Boolean = false,
    )

    private val webRemix = ClientProfile(
        clientName = "WEB_REMIX",
        clientVersion = "1.20260707.12.00",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
        host = "https://music.youtube.com",
        clientHeaderId = "67",
        label = "WEB_REMIX",
    )

    private val visionOs01 = ClientProfile(
        clientName = "VISIONOS",
        clientVersion = "0.1",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
        host = "https://music.youtube.com",
        osName = "VISION_OS",
        osVersion = "1.3",
        platform = "MOBILE",
        deviceMake = "Apple",
        deviceModel = "RealityDevice14,1",
        clientHeaderId = "101",
        label = "VISIONOS",
    )

    private val ios21 = ClientProfile(
        clientName = "IOS",
        clientVersion = "21.26.4",
        userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
        host = "https://www.youtube.com",
        osName = "iPhone",
        osVersion = "18.3.2.22D82",
        deviceMake = "Apple",
        deviceModel = "iPhone16,2",
        clientHeaderId = "5",
        label = "IOS",
    )

    private val androidVr = ClientProfile(
        clientName = "ANDROID_VR",
        clientVersion = "1.60.19",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        host = "https://www.youtube.com",
        osName = "Android",
        osVersion = "12L",
        deviceMake = "Oculus",
        deviceModel = "Quest 3",
        clientHeaderId = "28",
        label = "ANDROID_VR",
    )

    private val visionOs102 = ClientProfile(
        clientName = "VISIONOS",
        clientVersion = "1.02",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.4 Safari/605.1.15",
        host = "https://music.youtube.com",
        osName = "visionOS",
        osVersion = "26.5.23O471",
        deviceMake = "Apple",
        deviceModel = "RealityDevice17,1",
        clientHeaderId = "101",
        label = "VISIONOS2",
    )

    private val iosProducer = ClientProfile(
        clientName = "IOS_PRODUCER",
        clientVersion = "0.10",
        userAgent = "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X)",
        host = "https://www.youtube.com",
        osName = "iPhone",
        osVersion = "18.6.2.22G100",
        deviceMake = "Apple",
        deviceModel = "iPhone16,2",
        clientHeaderId = "92",
        label = "IOS_PRODUCER",
    )

    private fun buildStreamAttempts(): List<StreamAttempt> {
        val list = mutableListOf(
            StreamAttempt(visionOs01, refreshAnonymousVisitor = false, useAuth = false),
            StreamAttempt(visionOs01, refreshAnonymousVisitor = true, useAuth = false),
            StreamAttempt(ios21, refreshAnonymousVisitor = false, useAuth = false),
            StreamAttempt(androidVr, refreshAnonymousVisitor = false, useAuth = false),
            StreamAttempt(visionOs102, refreshAnonymousVisitor = false, useAuth = false),
            StreamAttempt(iosProducer, refreshAnonymousVisitor = false, useAuth = false),
        )
        // Authenticated WEB_REMIX fallback ONLY when signed in and all anonymous clients failed
        if (authStore.getSummary().isSignedIn) {
            list.add(StreamAttempt(webRemix, refreshAnonymousVisitor = false, useAuth = true))
        }
        return list
    }

    fun clearStreamCache() {
        cacheEpoch.incrementAndGet()
        streamCache.clear()
        inFlightStreams.clear()
        anonymousVisitorData = null
        anonymousVisitorFetchedAtMs = 0L
    }

    /**
     * Separate anonymous `visitorData` pool strictly isolated from logged-in `authStore.getVisitorData()`.
     * Prevents leaking authenticated session visitor IDs into unauthenticated native playback clients.
     */
    private suspend fun fetchAnonymousVisitorData(forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = anonymousVisitorData
        if (!forceRefresh && !cached.isNullOrBlank() && (now - anonymousVisitorFetchedAtMs) < 30 * 60_000L) {
            return@withContext cached
        }

        // Primary: lightweight anonymous visitor_id InnerTube call
        val fromVisitorApi = runCatching {
            val payload = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", webRemix.clientVersion)
                        put("hl", "id")
                        put("gl", "ID")
                    }
                }
            }
            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("User-Agent", webRemix.userAgent)
                .build()
            probeHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@use null
                json.parseToJsonElement(raw).jsonObject["responseContext"]
                    ?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()

        if (!fromVisitorApi.isNullOrBlank()) {
            anonymousVisitorData = fromVisitorApi
            anonymousVisitorFetchedAtMs = System.currentTimeMillis()
            return@withContext fromVisitorApi
        }

        // Secondary: anonymous sw.js_data token extraction
        val fromSwData = runCatching {
            val req = Request.Builder()
                .url("https://music.youtube.com/sw.js_data")
                .header("User-Agent", webRemix.userAgent)
                .build()
            probeHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty()
                Regex("\"visitorData\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
                    ?: Regex("Cgt[a-zA-Z0-9_%-]{10,}").find(raw)?.value
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()

        if (!fromSwData.isNullOrBlank()) {
            anonymousVisitorData = fromSwData
            anonymousVisitorFetchedAtMs = System.currentTimeMillis()
            return@withContext fromSwData
        }

        cached
    }

    private suspend fun postInnerTube(
        endpoint: String,
        bodyExtras: Map<String, JsonElement>,
        profile: ClientProfile = webRemix,
        host: String = profile.host,
        useAuth: Boolean = true,
        forceAnonymousVisitorRefresh: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val isWebRemix = profile.clientName == "WEB_REMIX"
        val visitor = if (useAuth) {
            authStore.getVisitorData()
        } else {
            fetchAnonymousVisitorData(forceRefresh = forceAnonymousVisitorRefresh)
        }

        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", "id")
                    put("gl", "ID")
                    if (!visitor.isNullOrBlank()) put("visitorData", visitor)
                    profile.osName?.let { put("osName", it) }
                    profile.osVersion?.let { put("osVersion", it) }
                    profile.platform?.let { put("platform", it) }
                    profile.deviceMake?.let { put("deviceMake", it) }
                    profile.deviceModel?.let { put("deviceModel", it) }
                }
            }
            for ((k, v) in bodyExtras) put(k, v)
        }

        val reqBuilder = Request.Builder()
            .url("$host/youtubei/v1/$endpoint?prettyPrint=false")
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("User-Agent", profile.userAgent)
            .header("X-YouTube-Client-Name", profile.clientHeaderId)
            .header("X-YouTube-Client-Version", profile.clientVersion)

        // NEVER leak Origin / Referer browser headers onto native iOS/VisionOS/VR clients!
        if (isWebRemix) {
            reqBuilder.header("Origin", host)
            reqBuilder.header("Referer", "$host/")
        }

        if (!visitor.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitor)
        }

        if (useAuth) {
            authStore.getCookieHeader()?.let { reqBuilder.header("Cookie", it) }
            authStore.buildSapisidHashHeader(host)?.let {
                reqBuilder.header("Authorization", it)
                reqBuilder.header("X-Origin", host)
            }
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) return@withContext buildJsonObject {}
            val parsed = json.parseToJsonElement(raw).jsonObject
            parsed["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.let { returnedVisitor ->
                    if (useAuth) {
                        authStore.saveVisitorData(returnedVisitor)
                    } else {
                        anonymousVisitorData = returnedVisitor
                        anonymousVisitorFetchedAtMs = System.currentTimeMillis()
                    }
                }
            parsed
        }
    }

    suspend fun getHome(): List<HomeShelf> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_home")))
        parseHomeShelves(data)
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    suspend fun search(query: String, filter: SearchFilter): SearchResults = runCatching {
        val params = when (filter) {
            SearchFilter.SONGS -> "EgWKAQIIAWoMEAMQBBAJEAoQBRAV"
            SearchFilter.PLAYLISTS -> "EgeKAQQoAEABagwQAxAEEAkQChAFEBU%3D"
            SearchFilter.ALBUMS -> "EgWKAQIYAWoMEAMQBBAJEAoQBRAV"
            SearchFilter.ARTISTS -> "EgWKAQIgAWoMEAMQBBAJEAoQBRAV"
        }
        val data = postInnerTube(
            "search",
            mapOf("query" to JsonPrimitive(query), "params" to JsonPrimitive(params)),
        )
        val tracks = mutableListOf<Track>()
        val collections = mutableListOf<MusicCollectionItem>()
        collectRenderers(data, tracks, collections)
        SearchResults(tracks.distinctBy { it.id }, collections.distinctBy { it.id })
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { SearchResults() }

    /**
     * Fetches pure seed-matched mood/vibe Radio candidates via `RDAMVM<videoId>` without polluted URL-encoded params.
     */
    suspend fun getNext(videoId: String, playlistId: String? = null): List<Track> = runCatching {
        val radioList = playlistId?.takeIf { it.isNotBlank() } ?: "RDAMVM$videoId"
        val data = postInnerTube(
            "next",
            mapOf(
                "videoId" to JsonPrimitive(videoId),
                "playlistId" to JsonPrimitive(radioList),
                "isAudioOnly" to JsonPrimitive(true),
            ),
        )
        val tracks = mutableListOf<Track>()
        collectPlaylistPanelTracks(data, tracks)
        tracks.distinctBy { it.id }.filter { it.id != videoId }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    /**
     * Tier-3 YouTube Music native lyrics lookup:
     * Calls `next` -> finds lyrics tab `browseId` (`MPLYt...`) -> calls `browse` ->
     * preserves `cueRange.startTimeMilliseconds` from `timedLyricsData` for true synced lyrics (`isSynced = true`),
     * or falls back cleanly to plain lyrics (`isSynced = false`) badged `"Lirik YT Music"`.
     */
    suspend fun fetchNativeLyrics(videoId: String): TrackLyrics? = runCatching {
        val nextData = postInnerTube(
            "next",
            mapOf(
                "videoId" to JsonPrimitive(videoId),
                "isAudioOnly" to JsonPrimitive(true),
            ),
        )
        var lyricsBrowseId: String? = null
        walkJson(nextData) { obj ->
            if (lyricsBrowseId != null) return@walkJson
            val bid = obj["browseEndpoint"]?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
            if (bid != null && bid.startsWith("MPLYt")) {
                lyricsBrowseId = bid
            }
        }
        val browseId = lyricsBrowseId ?: return null

        val browseData = postInnerTube("browse", mapOf("browseId" to JsonPrimitive(browseId)))
        var rawText: String? = null
        val syncedEntries = mutableListOf<Pair<Double, String>>()
        val plainTimedFallback = mutableListOf<String>()

        walkJson(browseData) { obj ->
            if (rawText == null) {
                val shelfDesc = obj["musicDescriptionShelfRenderer"]?.jsonObject?.get("description")
                    ?: obj["descriptionShelfRenderer"]?.jsonObject?.get("description")
                val extracted = extractRunsText(shelfDesc).trim()
                if (extracted.lines().count { it.isNotBlank() } >= 4) {
                    rawText = extracted
                }
            }
            val lyricText = obj["lyricLine"]?.jsonPrimitive?.contentOrNull?.trim()
            if (!lyricText.isNullOrEmpty()) {
                plainTimedFallback.add(lyricText)
                val startMs = obj["cueRange"]?.jsonObject
                    ?.get("startTimeMilliseconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    ?: obj["cueRange"]?.jsonObject
                        ?.get("startTimeMilliseconds")?.jsonPrimitive?.longOrNull
                if (startMs != null && startMs >= 0L) {
                    syncedEntries.add((startMs / 1000.0) to lyricText)
                }
            }
        }

        if (syncedEntries.size >= 4) {
            syncedEntries.sortBy { it.first }
            val lines = syncedEntries.mapIndexed { idx, (timeSec, text) ->
                LyricLine(id = idx, timeSeconds = timeSec, text = text)
            }
            return TrackLyrics(lines = lines, isSynced = true, source = "Lirik YT Music")
        }

        val finalText = rawText ?: plainTimedFallback.takeIf { it.size >= 4 }?.joinToString("\n")
        LrcParser.buildPlainTrackLyrics(finalText, source = "Lirik YT Music")
    }.onFailure {
        if (it is CancellationException) throw it
    }.getOrNull()

    suspend fun getCollection(browseId: String, fallback: MusicCollectionItem): CollectionDetail = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive(browseId)))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        CollectionDetail(item = fallback, tracks = tracks.distinctBy { it.id })
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { CollectionDetail(item = fallback, tracks = emptyList()) }

    suspend fun getHistory(): List<Track> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_history")))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        tracks.distinctBy { it.id }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    suspend fun getLiked(): List<Track> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("VLLM")))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        tracks.distinctBy { it.id }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    suspend fun getLibraryPlaylists(): List<MusicCollectionItem> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_liked_playlists")))
        val cols = mutableListOf<MusicCollectionItem>()
        collectRenderers(data, mutableListOf(), cols)
        cols.distinctBy { it.id }
            .filterNot { it.title.trim().equals(AuroraCloudSync.VAULT_PLAYLIST_TITLE, ignoreCase = true) }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    /**
     * Fetches the user's real saved albums from YouTube Music (`FEmusic_liked_albums`).
     */
    suspend fun fetchLikedAlbums(): List<MusicCollectionItem> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_liked_albums")))
        val cols = mutableListOf<MusicCollectionItem>()
        collectRenderers(data, mutableListOf(), cols)
        cols.distinctBy { it.id }
            .filterNot { it.title.trim().equals(AuroraCloudSync.VAULT_PLAYLIST_TITLE, ignoreCase = true) }
            .map { it.copy(kind = CollectionKind.ALBUM) }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { emptyList() }

    /**
     * Reads the hidden private "Aurora Sync Vault" playlist description for 3-device sync.
     */
    suspend fun readAuroraSyncVault(): Pair<String?, String?> = runCatching {
        if (!authStore.getSummary().isSignedIn) return null to null
        val listData = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_liked_playlists")))
        val allCols = mutableListOf<MusicCollectionItem>()
        collectRenderers(listData, mutableListOf(), allCols)
        val vault = allCols.firstOrNull {
            it.title.trim().equals(AuroraCloudSync.VAULT_PLAYLIST_TITLE, ignoreCase = true)
        } ?: return null to null

        val rawBrowseId = if (vault.browseId.startsWith("VL")) vault.browseId else "VL${vault.browseId}"
        val cleanId = rawBrowseId.removePrefix("VL")
        val detail = postInnerTube("browse", mapOf("browseId" to JsonPrimitive(rawBrowseId)))
        val blob = findSyncBlob(detail)
        cleanId to blob
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { null to null }

    /**
     * Creates or updates the hidden private "Aurora Sync Vault" playlist description.
     */
    suspend fun writeAuroraSyncVault(
        encodedBlob: String,
        knownPlaylistId: String? = null,
    ): Pair<Boolean, String?> = runCatching {
        if (!authStore.getSummary().isSignedIn) return false to knownPlaylistId
        var targetId = knownPlaylistId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
        if (targetId == null) {
            targetId = readAuroraSyncVault().first
        }
        if (targetId != null) {
            val actions = kotlinx.serialization.json.buildJsonArray {
                add(
                    buildJsonObject {
                        put("action", "ACTION_SET_PLAYLIST_DESCRIPTION")
                        put("playlistDescription", encodedBlob)
                    },
                )
            }
            val editResp = postInnerTube(
                "browse/edit_playlist",
                mapOf(
                    "playlistId" to JsonPrimitive(targetId),
                    "actions" to actions,
                ),
            )
            val statusStr = editResp["status"]?.jsonPrimitive?.contentOrNull
            val hasError = editResp.containsKey("error") ||
                (statusStr != null && !statusStr.equals("STATUS_SUCCEEDED", ignoreCase = true))
            if (hasError || editResp.isEmpty()) {
                false to null
            } else {
                true to targetId
            }
        } else {
            val created = postInnerTube(
                "playlist/create",
                mapOf(
                    "title" to JsonPrimitive(AuroraCloudSync.VAULT_PLAYLIST_TITLE),
                    "description" to JsonPrimitive(encodedBlob),
                    "privacyStatus" to JsonPrimitive("PRIVATE"),
                ),
            )
            val newId = created["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            (newId != null) to newId
        }
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { false to null }

    private fun findSyncBlob(el: JsonElement): String? {
        var best: String? = null
        fun consider(candidate: String?) {
            if (candidate == null || !AuroraCloudSync.containsSyncBlob(candidate)) return
            val currentBest = best
            if (currentBest == null) {
                best = candidate
                return
            }
            val candIsV2 = candidate.contains(AuroraCloudSync.PREFIX_V2)
            val bestIsV2 = currentBest.contains(AuroraCloudSync.PREFIX_V2)
            if (candIsV2 && !bestIsV2) {
                best = candidate
            } else if (candIsV2 == bestIsV2 && candidate.length > currentBest.length) {
                best = candidate
            }
        }
        fun walk(node: JsonElement) {
            when (node) {
                is JsonPrimitive -> consider(node.contentOrNull)
                is JsonArray -> node.forEach(::walk)
                is JsonObject -> {
                    if (node.containsKey("runs")) {
                        consider(extractRunsText(node))
                    }
                    node.values.forEach(::walk)
                }
            }
        }
        walk(el)
        return best
    }

    suspend fun setLike(videoId: String, like: Boolean): Boolean = runCatching {
        val endpoint = if (like) "like/like" else "like/removelike"
        postInnerTube(endpoint, mapOf("target" to buildJsonObject { put("videoId", videoId) }))
        true
    }.onFailure { if (it is CancellationException) throw it }.getOrElse { false }

    /**
     * Resolves a verified audio stream with:
     * - Cache keyed by `"${videoId}_${quality.name}"` honoring real `?expire=` URL expiry
     * - In-flight coalescing so prefetch + immediate user tap share a single network extraction
     * - 6-client cascade aligned 1:1 with Aurora iOS v1.6.0 + top-2 candidate probing + audio-only HLS fallback
     */
    suspend fun resolveAudioStream(
        videoId: String,
        quality: AudioQuality,
        forceRefresh: Boolean = false,
    ): ResolvedAndroidStream {
        val cacheKey = "${videoId}_${quality.name}"
        val epochAtStart = cacheEpoch.get()

        if (forceRefresh) {
            streamCache.remove(cacheKey)
            val refreshDeferred = CompletableDeferred<ResolvedAndroidStream>()
            inFlightStreams[cacheKey] = refreshDeferred
            extractionScope.launch {
                try {
                    val resolved = resolveAudioStreamUncached(videoId, quality, requireMp4Aac = false, allowHls = true)
                    if (cacheEpoch.get() == epochAtStart) {
                        streamCache[cacheKey] = resolved
                    }
                    refreshDeferred.complete(resolved)
                } catch (t: Throwable) {
                    refreshDeferred.completeExceptionally(t)
                } finally {
                    inFlightStreams.remove(cacheKey, refreshDeferred)
                }
            }
            return refreshDeferred.await()
        }

        val cached = streamCache[cacheKey]
        if (cached != null && isStreamFresh(cached)) {
            return cached
        }
        inFlightStreams[cacheKey]?.let { existing ->
            return existing.await()
        }

        val created = CompletableDeferred<ResolvedAndroidStream>()
        val raced = inFlightStreams.putIfAbsent(cacheKey, created)
        if (raced != null) {
            return raced.await()
        }

        // Run extraction on non-caller-bound scope so cancelling prefetchJob NEVER poisons a foreground awaiter!
        extractionScope.launch {
            try {
                val resolved = resolveAudioStreamUncached(videoId, quality, requireMp4Aac = false, allowHls = true)
                if (cacheEpoch.get() == epochAtStart) {
                    streamCache[cacheKey] = resolved
                }
                created.complete(resolved)
            } catch (t: Throwable) {
                created.completeExceptionally(t)
            } finally {
                inFlightStreams.remove(cacheKey, created)
            }
        }
        return created.await()
    }

    suspend fun resolveMp4AudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.BALANCED,
    ): ResolvedAndroidStream {
        val directMp4 = runCatching {
            resolveAudioStreamUncached(videoId, quality, requireMp4Aac = true, allowHls = false)
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
        if (directMp4 != null) return directMp4
        return resolveAudioStream(videoId, quality, forceRefresh = false)
    }

    private suspend fun resolveAudioStreamUncached(
        videoId: String,
        quality: AudioQuality,
        requireMp4Aac: Boolean,
        allowHls: Boolean,
    ): ResolvedAndroidStream {
        val attempts = buildStreamAttempts()
        var lastErrorReason: String? = null

        for (attempt in attempts) {
            val profile = attempt.profile
            val data = try {
                postInnerTube(
                    endpoint = "player",
                    bodyExtras = mapOf(
                        "videoId" to JsonPrimitive(videoId),
                        "contentCheckOk" to JsonPrimitive(true),
                        "racyCheckOk" to JsonPrimitive(true),
                    ),
                    profile = profile,
                    host = profile.host,
                    useAuth = attempt.useAuth,
                    forceAnonymousVisitorRefresh = attempt.refreshAnonymousVisitor,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastErrorReason = e.localizedMessage ?: lastErrorReason
                continue
            }

            val playabilityErr = extractPlayabilityError(data)
            if (playabilityErr != null) {
                lastErrorReason = playabilityErr
                continue
            }

            val candidates = pickAudioCandidates(
                data = data,
                quality = quality,
                userAgent = profile.userAgent,
                requireMp4Aac = requireMp4Aac,
                clientLabel = profile.label,
            )

            // Probe up to top 2 candidates per client via fast probeHttpClient
            for (cand in candidates.take(2)) {
                if (probeUrlReachable(cand.streamUrl, profile.userAgent)) {
                    return cand
                }
            }

            // Audio-only HLS fallback when direct adaptive/progressive formats aren't reachable
            if (allowHls) {
                val hlsCandidate = resolveAudioOnlyHlsCandidate(data, quality, profile.userAgent, profile.label)
                if (hlsCandidate != null) {
                    return hlsCandidate
                }
            }
        }

        val reason = lastErrorReason?.takeIf { it.isNotBlank() }
        throw IllegalStateException(
            if (reason != null) "Lagu tidak dapat diputar: $reason"
            else "Tidak dapat menemukan stream audio untuk lagu ini.",
        )
    }

    private suspend fun resolveAudioOnlyHlsCandidate(
        data: JsonObject,
        quality: AudioQuality,
        userAgent: String,
        clientLabel: String,
    ): ResolvedAndroidStream? = withContext(Dispatchers.IO) {
        val streaming = data["streamingData"]?.jsonObject ?: return@withContext null
        val masterUrl = streaming["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            ?: return@withContext null
        val durationSec = extractDurationSeconds(data)

        runCatching {
            val req = Request.Builder()
                .url(masterUrl)
                .header("User-Agent", userAgent)
                .build()
            val manifestText = probeHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.contains("text/html", ignoreCase = true)) return@use null
                resp.body?.string()?.takeIf { it.contains("#EXTM3U") }
            } ?: return@withContext null

            val audioUrl = extractAudioOnlyHlsUrl(manifestText, quality, masterUrl) ?: masterUrl
            val bitrate = if (quality == AudioQuality.DATA_SAVER) 48_000 else 128_000
            val kbps = bitrate / 1000
            ResolvedAndroidStream(
                streamUrl = audioUrl,
                durationSeconds = durationSec,
                bitrate = bitrate,
                badge = "HLS ${kbps}K",
                userAgent = userAgent,
                mimeType = "application/x-mpegURL",
                isHls = true,
                isProgressiveFallback = false,
                expiresAtMs = parseUrlExpiryMs(audioUrl),
                clientLabel = "$clientLabel-HLS",
            )
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    private suspend fun probeUrlReachable(url: String, ua: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=0-1023")
                .build()
            probeHttpClient.newCall(req).execute().use { resp ->
                val okCode = resp.code == 200 || resp.code == 206
                if (!okCode) return@use false
                val ct = resp.header("Content-Type").orEmpty()
                if (ct.contains("text/html", ignoreCase = true)) return@use false
                val body = resp.body ?: return@use false
                // Peek only 1 byte without buffering full 200 OK body into RAM!
                body.source().request(1L)
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrElse { false }
    }

    // ---- Recursive InnerTube JSON Parsers ----

    private fun parseHomeShelves(root: JsonObject): List<HomeShelf> {
        val shelves = mutableListOf<HomeShelf>()
        walkJson(root) { obj ->
            val carousel = obj["musicCarouselShelfRenderer"]?.jsonObject
            if (carousel != null) {
                val title = extractRunsText(
                    carousel["header"]?.jsonObject
                        ?.get("musicCarouselShelfBasicHeaderRenderer")?.jsonObject
                        ?.get("title"),
                ).ifBlank { "Rekomendasi" }
                val tracks = mutableListOf<Track>()
                val cols = mutableListOf<MusicCollectionItem>()
                carousel["contents"]?.let { collectRenderers(it, tracks, cols) }
                if (tracks.isNotEmpty() || cols.isNotEmpty()) {
                    shelves.add(
                        HomeShelf(
                            id = "shelf_${shelves.size}_${title.hashCode()}",
                            title = title,
                            isQuickPicks = tracks.isNotEmpty() && cols.isEmpty(),
                            tracks = tracks.distinctBy { it.id },
                            collections = cols.distinctBy { it.id },
                        ),
                    )
                }
            }
        }
        return shelves
    }

    private fun collectRenderers(
        node: JsonElement,
        tracks: MutableList<Track>,
        collections: MutableList<MusicCollectionItem>,
    ) {
        walkJson(node) { obj ->
            obj["musicResponsiveListItemRenderer"]?.jsonObject?.let { parseListItem(it, tracks, collections) }
            obj["musicTwoRowItemRenderer"]?.jsonObject?.let { parseTwoRowItem(it, tracks, collections) }
        }
    }

    private fun collectPlaylistPanelTracks(node: JsonElement, tracks: MutableList<Track>) {
        walkJson(node) { obj ->
            val item = obj["playlistPanelVideoRenderer"]?.jsonObject ?: return@walkJson
            val videoId = item["videoId"]?.jsonPrimitive?.contentOrNull ?: return@walkJson
            val title = extractRunsText(item["title"]).ifBlank { return@walkJson }
            val byline = extractRunsText(item["longBylineText"]).ifBlank { extractRunsText(item["shortBylineText"]) }
            val artist = byline.split("•").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" }
            val durText = extractRunsText(item["lengthText"])
            val thumb = extractBestThumbnail(item["thumbnail"])
            tracks.add(
                Track(
                    id = videoId,
                    title = title,
                    artist = artist,
                    durationSeconds = parseDurationString(durText),
                    thumbnailURL = thumb,
                ),
            )
        }
    }

    private fun parseListItem(
        item: JsonObject,
        tracks: MutableList<Track>,
        collections: MutableList<MusicCollectionItem>,
    ) {
        val videoId = item["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: item["overlay"]?.jsonObject?.get("musicItemThumbnailOverlayRenderer")?.jsonObject
                ?.get("content")?.jsonObject?.get("musicPlayButtonRenderer")?.jsonObject
                ?.get("playNavigationEndpoint")?.jsonObject?.get("watchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.contentOrNull

        val flexCols = item["flexColumns"]?.jsonArray ?: JsonArray(emptyList())
        val title = flexCols.getOrNull(0)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.let(::extractRunsText).orEmpty()
        val subtitleRaw = flexCols.getOrNull(1)?.jsonObject
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
            ?.get("text")?.let(::extractRunsText).orEmpty()
        val thumb = extractBestThumbnail(item["thumbnail"])

        if (!videoId.isNullOrBlank() && title.isNotBlank()) {
            val parts = subtitleRaw.split("•").map { it.trim() }.filter { it.isNotEmpty() }
            val durStr = parts.lastOrNull { it.contains(":") } ?: ""
            val playCount = parts.firstNotNullOfOrNull(::parsePlayCountEstimate)
            val artist = parts.firstOrNull { !it.contains(":") && !it.contains("pemutaran", true) && !it.contains("plays", true) }
                ?: "YouTube Music"
            tracks.add(
                Track(
                    id = videoId,
                    title = title,
                    artist = artist,
                    durationSeconds = parseDurationString(durStr),
                    thumbnailURL = thumb,
                    playCountEstimate = playCount,
                ),
            )
            return
        }

        val browseId = item["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject
            ?.get("browseId")?.jsonPrimitive?.contentOrNull
        if (!browseId.isNullOrBlank() && title.isNotBlank()) {
            val kind = when {
                browseId.startsWith("MPREb") -> CollectionKind.ALBUM
                browseId.startsWith("UC") -> CollectionKind.ARTIST
                else -> CollectionKind.PLAYLIST
            }
            collections.add(
                MusicCollectionItem(
                    id = browseId,
                    title = title,
                    subtitle = subtitleRaw.ifBlank { "Playlist" },
                    thumbnailURL = thumb,
                    kind = kind,
                    browseId = browseId,
                ),
            )
        }
    }

    private fun parseTwoRowItem(
        item: JsonObject,
        tracks: MutableList<Track>,
        collections: MutableList<MusicCollectionItem>,
    ) {
        val title = extractRunsText(item["title"])
        if (title.isBlank()) return
        val subtitle = extractRunsText(item["subtitle"])
        val thumb = extractBestThumbnail(item["thumbnailRenderer"])
        val nav = item["navigationEndpoint"]?.jsonObject
        val watchId = nav?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        if (!watchId.isNullOrBlank()) {
            tracks.add(
                Track(
                    id = watchId,
                    title = title,
                    artist = subtitle.split("•").firstOrNull()?.trim().orEmpty().ifBlank { "YouTube Music" },
                    thumbnailURL = thumb,
                ),
            )
            return
        }
        val browseId = nav?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
        if (!browseId.isNullOrBlank()) {
            val kind = when {
                browseId.startsWith("MPREb") -> CollectionKind.ALBUM
                browseId.startsWith("UC") -> CollectionKind.ARTIST
                else -> CollectionKind.PLAYLIST
            }
            collections.add(
                MusicCollectionItem(
                    id = browseId,
                    title = title,
                    subtitle = subtitle.ifBlank { "YouTube Music" },
                    thumbnailURL = thumb,
                    kind = kind,
                    browseId = browseId,
                ),
            )
        }
    }

    private fun walkJson(el: JsonElement, visit: (JsonObject) -> Unit) {
        when (el) {
            is JsonObject -> {
                visit(el)
                el.values.forEach { walkJson(it, visit) }
            }
            is JsonArray -> el.forEach { walkJson(it, visit) }
            else -> Unit
        }
    }

    private fun extractRunsText(el: JsonElement?): String {
        val obj = el as? JsonObject ?: return ""
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun extractBestThumbnail(el: JsonElement?): String? {
        if (el == null) return null
        var bestUrl: String? = null
        var bestW = -1
        walkJson(el) { obj ->
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@walkJson
            if (url.startsWith("http")) {
                val w = obj["width"]?.jsonPrimitive?.intOrNull ?: 0
                if (w >= bestW) {
                    bestW = w
                    bestUrl = url
                }
            }
        }
        return bestUrl
    }

    companion object {
        private const val STREAM_EXPIRY_SAFETY_MARGIN_MS = 5 * 60_000L
        private const val DEFAULT_STREAM_TTL_MS = 20 * 60_000L

        internal fun isStreamFresh(stream: ResolvedAndroidStream, nowMs: Long = System.currentTimeMillis()): Boolean {
            return nowMs < (stream.expiresAtMs - STREAM_EXPIRY_SAFETY_MARGIN_MS)
        }

        internal fun parseUrlExpiryMs(url: String, nowMs: Long = System.currentTimeMillis()): Long {
            val match = Regex("(?:[?&]expire=|/expire/)(\\d{9,13})").find(url)
            val rawEpoch = match?.groupValues?.get(1)?.toLongOrNull()
            if (rawEpoch != null) {
                val ms = if (rawEpoch > 10_000_000_000L) rawEpoch else rawEpoch * 1000L
                if (ms > nowMs) return ms
            }
            return nowMs + DEFAULT_STREAM_TTL_MS
        }

        internal fun extractPlayabilityError(data: JsonObject): String? {
            val ps = data["playabilityStatus"]?.jsonObject ?: return null
            val status = ps["status"]?.jsonPrimitive?.contentOrNull ?: return null
            if (status.equals("OK", ignoreCase = true)) return null
            val reason = ps["reason"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: ps["messages"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: ps["errorScreen"]?.jsonObject?.get("playerErrorMessageRenderer")?.jsonObject
                    ?.get("reason")?.jsonObject?.get("simpleText")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            return reason ?: status
        }

        private fun extractDurationSeconds(data: JsonObject): Double? {
            val fromDetails = data["videoDetails"]?.jsonObject
                ?.get("lengthSeconds")?.jsonPrimitive?.doubleOrNull
                ?.takeIf { it > 0.0 }
            if (fromDetails != null) return fromDetails
            val streaming = data["streamingData"]?.jsonObject ?: return null
            val adaptive = streaming["adaptiveFormats"]?.jsonArray
            if (adaptive != null) {
                for (el in adaptive) {
                    val ms = el.jsonObject["approxDurationMs"]?.jsonPrimitive?.doubleOrNull
                    if (ms != null && ms > 1000.0) return ms / 1000.0
                }
            }
            return null
        }

        /**
         * Selects ranked audio candidates from InnerTube `streamingData`:
         * 1) Adaptive audio MIME formats ranked by [quality]
         * 2) Progressive MP4 (`itag == 18` prioritized) fallback candidates so Made-for-Kids &
         *    VISIONOS-restricted songs never fail because of `!mime.startsWith("audio/")`!
         */
        internal fun pickAudioCandidates(
            data: JsonObject,
            quality: AudioQuality,
            userAgent: String,
            requireMp4Aac: Boolean = false,
            clientLabel: String = "",
        ): List<ResolvedAndroidStream> {
            val streaming = data["streamingData"]?.jsonObject ?: return emptyList()
            val durationSec = extractDurationSeconds(data)

            data class RawFmt(
                val itag: Int,
                val url: String,
                val mime: String,
                val bitrate: Int,
                val isProgressive: Boolean,
            )

            val adaptiveAudio = mutableListOf<RawFmt>()
            streaming["adaptiveFormats"]?.jsonArray?.forEach { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@forEach
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: return@forEach
                val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (!mime.startsWith("audio/", ignoreCase = true)) return@forEach
                if (requireMp4Aac && !mime.contains("mp4", ignoreCase = true)) return@forEach
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                val bitrate = obj["averageBitrate"]?.jsonPrimitive?.intOrNull
                    ?: obj["bitrate"]?.jsonPrimitive?.intOrNull
                    ?: 128_000
                adaptiveAudio.add(RawFmt(itag, url, mime, bitrate, isProgressive = false))
            }

            val progressiveMp4 = mutableListOf<RawFmt>()
            streaming["formats"]?.jsonArray?.forEach { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@forEach
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: return@forEach
                val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                val isAudioOrProgressiveMp4 = mime.startsWith("audio/", ignoreCase = true) ||
                    itag == 18 ||
                    mime.contains("mp4", ignoreCase = true)
                if (!isAudioOrProgressiveMp4) return@forEach
                if (requireMp4Aac && !mime.contains("mp4", ignoreCase = true) && itag != 18) return@forEach
                val bitrate = obj["averageBitrate"]?.jsonPrimitive?.intOrNull
                    ?: obj["bitrate"]?.jsonPrimitive?.intOrNull
                    ?: 96_000
                progressiveMp4.add(RawFmt(itag, url, mime, bitrate, isProgressive = !mime.startsWith("audio/", ignoreCase = true)))
            }

            val sortedAdaptive = when (quality) {
                AudioQuality.HIGH -> adaptiveAudio.sortedByDescending { it.bitrate }
                AudioQuality.BALANCED -> adaptiveAudio.sortedWith(
                    compareByDescending<RawFmt> { it.itag == 140 }
                        .thenBy { abs(it.bitrate - 135_000) },
                )
                AudioQuality.DATA_SAVER -> adaptiveAudio.sortedBy { it.bitrate }
            }

            val sortedProgressive = progressiveMp4.sortedWith(
                compareByDescending<RawFmt> { it.itag == 18 }
                    .thenBy { abs(it.bitrate - 128_000) },
            )

            val combined = (sortedAdaptive + sortedProgressive).distinctBy { it.url }
            return combined.map { fmt ->
                val codec = when {
                    fmt.isProgressive -> "MP4"
                    fmt.mime.contains("opus", ignoreCase = true) -> "OPUS"
                    else -> "AAC"
                }
                val kbps = (fmt.bitrate / 1000).coerceAtLeast(48)
                ResolvedAndroidStream(
                    streamUrl = fmt.url,
                    durationSeconds = durationSec,
                    bitrate = fmt.bitrate,
                    badge = "$codec ${kbps}K",
                    userAgent = userAgent,
                    mimeType = fmt.mime,
                    isHls = false,
                    isProgressiveFallback = fmt.isProgressive,
                    expiresAtMs = parseUrlExpiryMs(fmt.url),
                    clientLabel = clientLabel,
                )
            }
        }

        internal fun pickBestAudioFormat(
            data: JsonObject,
            quality: AudioQuality,
            userAgent: String,
            requireMp4Aac: Boolean = false,
        ): ResolvedAndroidStream? {
            return pickAudioCandidates(data, quality, userAgent, requireMp4Aac).firstOrNull()
        }

        internal fun extractAudioOnlyHlsUrl(
            manifest: String,
            quality: AudioQuality = AudioQuality.HIGH,
            baseUrl: String? = null,
        ): String? {
            data class HlsAudioTrack(val isDefault: Boolean, val isHighBitrate: Boolean, val url: String)
            val tracks = mutableListOf<HlsAudioTrack>()
            val baseUri = baseUrl?.let { runCatching { URI(it) }.getOrNull() }

            for (rawLine in manifest.lines()) {
                val line = rawLine.trim()
                if (!line.contains("TYPE=AUDIO") || !line.contains("URI=\"")) continue
                val uriMatch = Regex("URI=\"([^\"]+)\"").find(line) ?: continue
                val rawUri = uriMatch.groupValues[1].trim()
                if (rawUri.isEmpty()) continue
                val resolvedUrl = if (rawUri.startsWith("http", ignoreCase = true)) {
                    rawUri
                } else {
                    baseUri?.let { runCatching { it.resolve(rawUri).toString() }.getOrNull() } ?: continue
                }
                val isDefault = line.contains("DEFAULT=YES", ignoreCase = true)
                val isHigh = resolvedUrl.contains("/itag/140/") ||
                    resolvedUrl.contains("/itag/234/") ||
                    line.contains("GROUP-ID=\"234\"", ignoreCase = true)
                tracks.add(HlsAudioTrack(isDefault, isHigh, resolvedUrl))
            }

            if (tracks.isEmpty()) return null
            val defaultPool = tracks.filter { it.isDefault }
            val activePool = if (defaultPool.isNotEmpty()) defaultPool else tracks
            if (quality == AudioQuality.DATA_SAVER) {
                activePool.firstOrNull { !it.isHighBitrate }?.let { return it.url }
            }
            activePool.firstOrNull { it.isHighBitrate }?.let { return it.url }
            return activePool.last().url
        }

        fun parseDurationString(raw: String): Double {
            val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).toDouble()
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toDouble()
                else -> 0.0
            }
        }

        fun parsePlayCountEstimate(text: String): Long? {
            val lower = text.lowercase(Locale.US).replace(",", ".")
            val match = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(rb|k|jt|m|b|miliar)?").find(lower) ?: return null
            val base = match.groupValues[1].toDoubleOrNull() ?: return null
            val mult = when (match.groupValues[2]) {
                "rb", "k" -> 1_000.0
                "jt", "m" -> 1_000_000.0
                "b", "miliar" -> 1_000_000_000.0
                else -> 1.0
            }
            val value = (base * mult).toLong()
            return if (value >= 100L) value else null
        }
    }
}
