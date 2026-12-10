package com.aurora.music.data

import com.aurora.music.model.AudioQuality
import com.aurora.music.model.CollectionDetail
import com.aurora.music.model.CollectionKind
import com.aurora.music.model.HomeShelf
import com.aurora.music.model.MusicCollectionItem
import com.aurora.music.model.SearchFilter
import com.aurora.music.model.SearchResults
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedAndroidStream(
    val streamUrl: String,
    val durationSeconds: Double?,
    val bitrate: Int,
    val badge: String,
    val userAgent: String,
    val isOffline: Boolean = false,
    val mimeType: String = "",
)

class YTMusicClient(private val authStore: YTMusicAuthStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val streamCache = ConcurrentHashMap<String, Pair<Long, ResolvedAndroidStream>>()

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val clientHeaderId: String = "67",
    )

    private val webRemix = ClientProfile(
        clientName = "WEB_REMIX",
        clientVersion = "1.20260707.12.00",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
        clientHeaderId = "67",
    )

    private val streamProfiles = listOf(
        ClientProfile(
            clientName = "VISIONOS",
            clientVersion = "0.1",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "1.0",
            deviceMake = "Apple",
            deviceModel = "RealityDevice14,1",
            clientHeaderId = "101",
        ),
        ClientProfile(
            clientName = "VISIONOS",
            clientVersion = "1.02",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "1.2",
            deviceMake = "Apple",
            deviceModel = "RealityDevice14,1",
            clientHeaderId = "101",
        ),
        ClientProfile(
            clientName = "IOS_PRODUCER",
            clientVersion = "0.10",
            userAgent = "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)",
            osName = "iPhone",
            osVersion = "17.5.1.21F90",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            clientHeaderId = "92",
        ),
        ClientProfile(
            clientName = "ANDROID_VR",
            clientVersion = "1.60.19",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            clientHeaderId = "28",
        ),
    )

    fun clearStreamCache() {
        streamCache.clear()
    }

    private suspend fun postInnerTube(
        endpoint: String,
        bodyExtras: Map<String, JsonElement>,
        profile: ClientProfile = webRemix,
        host: String = "https://music.youtube.com",
        useAuth: Boolean = true,
    ): JsonObject = withContext(Dispatchers.IO) {
        val visitor = authStore.getVisitorData()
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
            .header("Origin", host)
            .header("Referer", "$host/")
            .header("X-YouTube-Client-Name", profile.clientHeaderId)
            .header("X-YouTube-Client-Version", profile.clientVersion)

        if (!visitor.isNullOrBlank()) reqBuilder.header("X-Goog-Visitor-Id", visitor)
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
            parsed["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull?.let {
                authStore.saveVisitorData(it)
            }
            parsed
        }
    }

    suspend fun getHome(): List<HomeShelf> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_home")))
        parseHomeShelves(data)
    }.getOrElse { emptyList() }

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
    }.getOrElse { SearchResults() }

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
    }.getOrElse { emptyList() }

    /**
     * Tier-3 YouTube Music native lyrics lookup:
     * Calls `next` -> finds the lyrics tab `browseId` (`MPLYt...`) -> calls `browse` -> extracts clean plain lyrics
     * badged `"Lirik YT Music"`.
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
        val timedLines = mutableListOf<String>()
        walkJson(browseData) { obj ->
            if (rawText == null) {
                val shelfDesc = obj["musicDescriptionShelfRenderer"]?.jsonObject?.get("description")
                    ?: obj["descriptionShelfRenderer"]?.jsonObject?.get("description")
                val extracted = extractRunsText(shelfDesc).trim()
                if (extracted.lines().count { it.isNotBlank() } >= 4) {
                    rawText = extracted
                }
            }
            obj["lyricLine"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let {
                timedLines.add(it)
            }
        }
        val finalText = rawText ?: timedLines.takeIf { it.size >= 4 }?.joinToString("\n")
        LrcParser.buildPlainTrackLyrics(finalText, source = "Lirik YT Music")
    }.onFailure {
        if (it is kotlinx.coroutines.CancellationException) throw it
    }.getOrNull()

    suspend fun getCollection(browseId: String, fallback: MusicCollectionItem): CollectionDetail = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive(browseId)))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        CollectionDetail(item = fallback, tracks = tracks.distinctBy { it.id })
    }.getOrElse { CollectionDetail(item = fallback, tracks = emptyList()) }

    suspend fun getHistory(): List<Track> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_history")))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        tracks.distinctBy { it.id }
    }.getOrElse { emptyList() }

    suspend fun getLiked(): List<Track> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("VLLM")))
        val tracks = mutableListOf<Track>()
        collectRenderers(data, tracks, mutableListOf())
        tracks.distinctBy { it.id }
    }.getOrElse { emptyList() }

    suspend fun getLibraryPlaylists(): List<MusicCollectionItem> = runCatching {
        val data = postInnerTube("browse", mapOf("browseId" to JsonPrimitive("FEmusic_liked_playlists")))
        val cols = mutableListOf<MusicCollectionItem>()
        collectRenderers(data, mutableListOf(), cols)
        cols.distinctBy { it.id }
            .filterNot { it.title.trim().equals(AuroraCloudSync.VAULT_PLAYLIST_TITLE, ignoreCase = true) }
    }.getOrElse { emptyList() }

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
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrElse { null to null }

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
                // Self-heal stale playlist ID if remote vault was deleted externally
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
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrElse { false to null }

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
    }.getOrElse { false }

    suspend fun resolveAudioStream(
        videoId: String,
        quality: AudioQuality,
        forceRefresh: Boolean = false,
    ): ResolvedAndroidStream {
        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && System.currentTimeMillis() - cached.first < 20 * 60 * 1000L) {
                return cached.second
            }
        }

        for (profile in streamProfiles) {
            val resolved = runCatching {
                val data = postInnerTube(
                    endpoint = "player",
                    bodyExtras = mapOf(
                        "videoId" to JsonPrimitive(videoId),
                        "contentCheckOk" to JsonPrimitive(true),
                        "racyCheckOk" to JsonPrimitive(true),
                    ),
                    profile = profile,
                    host = "https://www.youtube.com",
                    useAuth = false,
                )
                pickBestAudioFormat(data, quality, profile.userAgent)
            }.getOrNull()

            if (resolved != null && probeUrlReachable(resolved.streamUrl, profile.userAgent)) {
                streamCache[videoId] = System.currentTimeMillis() to resolved
                return resolved
            }
        }
        throw IllegalStateException("Tidak dapat menemukan stream audio untuk lagu ini.")
    }

    suspend fun resolveMp4AudioStream(
        videoId: String,
        quality: AudioQuality = AudioQuality.BALANCED,
    ): ResolvedAndroidStream {
        for (profile in streamProfiles) {
            val resolved = runCatching {
                val data = postInnerTube(
                    endpoint = "player",
                    bodyExtras = mapOf(
                        "videoId" to JsonPrimitive(videoId),
                        "contentCheckOk" to JsonPrimitive(true),
                        "racyCheckOk" to JsonPrimitive(true),
                    ),
                    profile = profile,
                    host = "https://www.youtube.com",
                    useAuth = false,
                )
                pickBestAudioFormat(data, quality, profile.userAgent, requireMp4Aac = true)
            }.getOrNull()

            if (resolved != null && probeUrlReachable(resolved.streamUrl, profile.userAgent)) {
                return resolved
            }
        }
        return resolveAudioStream(videoId, quality, forceRefresh = false)
    }

    private fun pickBestAudioFormat(
        data: JsonObject,
        quality: AudioQuality,
        userAgent: String,
        requireMp4Aac: Boolean = false,
    ): ResolvedAndroidStream? {
        val streaming = data["streamingData"]?.jsonObject ?: return null
        val durationSec = data["videoDetails"]?.jsonObject?.get("lengthSeconds")?.jsonPrimitive?.doubleOrNull
        val formats = buildList {
            streaming["adaptiveFormats"]?.jsonArray?.forEach { add(it.jsonObject) }
            streaming["formats"]?.jsonArray?.forEach { add(it.jsonObject) }
        }

        val audioFormats = formats.mapNotNull { obj ->
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!mime.startsWith("audio/")) return@mapNotNull null
            if (requireMp4Aac && !mime.contains("mp4", ignoreCase = true)) return@mapNotNull null
            val bitrate = obj["averageBitrate"]?.jsonPrimitive?.intOrNull
                ?: obj["bitrate"]?.jsonPrimitive?.intOrNull
                ?: 128_000
            Triple(url, mime, bitrate)
        }
        if (audioFormats.isEmpty()) return null

        val sorted = when (quality) {
            AudioQuality.HIGH -> audioFormats.sortedByDescending { it.third }
            AudioQuality.BALANCED -> audioFormats.sortedBy { kotlin.math.abs(it.third - 135_000) }
            AudioQuality.DATA_SAVER -> audioFormats.sortedBy { it.third }
        }

        val best = sorted.first()
        val codec = if (best.second.contains("opus", ignoreCase = true)) "OPUS" else "AAC"
        val kbps = (best.third / 1000).coerceAtLeast(64)
        return ResolvedAndroidStream(
            streamUrl = best.first,
            durationSeconds = durationSec,
            bitrate = best.third,
            badge = "$codec ${kbps}K • AD-FREE",
            userAgent = userAgent,
            mimeType = best.second,
        )
    }

    private suspend fun probeUrlReachable(url: String, ua: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=0-1023")
                .build()
            httpClient.newCall(req).execute().use { it.code in 200..299 || it.code == 206 }
        }.getOrElse { false }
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
                        ?.get("title")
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
                        )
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
                )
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
                )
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
                )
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
                )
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
                )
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
        fun parseDurationString(raw: String): Double {
            val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).toDouble()
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toDouble()
                else -> 0.0
            }
        }

        fun parsePlayCountEstimate(text: String): Long? {
            val lower = text.lowercase().replace(",", ".")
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
