package com.aurora.music.data

import com.aurora.music.BuildConfig
import com.aurora.music.model.ListenMode
import com.aurora.music.model.ListenRoomState
import com.aurora.music.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToLong

@Serializable
data class ListenSyncTrack(
    val id: String = "",
    val videoId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    val durationSeconds: Double = 0.0,
    val duration: Double? = null,
    val thumbnailURL: String? = null,
    val thumbnailUrl: String? = null,
    val thumbnail: String? = null,
) {
    fun toTrack(): Track? {
        val resolvedId = id.ifBlank { videoId.orEmpty() }.trim()
        if (resolvedId.isBlank()) return null
        return Track(
            id = resolvedId,
            title = title.ifBlank { "Tanpa Judul" },
            artist = artist.ifBlank { "YouTube Music" },
            album = album,
            durationSeconds = if (durationSeconds > 0.0) durationSeconds else (duration ?: 0.0),
            thumbnailURL = thumbnailURL ?: thumbnailUrl ?: thumbnail,
        )
    }

    companion object {
        fun fromTrack(track: Track): ListenSyncTrack = ListenSyncTrack(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSeconds = track.durationSeconds,
            thumbnailURL = track.thumbnailURL,
        )
    }
}

@Serializable
data class ListenRelayRequest(
    val action: String,
    val roomCode: String? = null,
    val hostToken: String? = null,
    val guestId: String? = null,
    val track: ListenSyncTrack? = null,
    val positionSeconds: Double? = null,
    val isPlaying: Boolean? = null,
    val hostName: String? = null,
)

@Serializable
data class ListenRelayRoomState(
    val roomCode: String = "",
    val hostName: String = "",
    val track: ListenSyncTrack? = null,
    val positionSeconds: Double = 0.0,
    val isPlaying: Boolean = false,
    val updatedAtMs: Long = 0L,
    val peersCount: Int = 1,
)

@Serializable
data class ListenRelayResponse(
    val ok: Boolean = false,
    val roomCode: String? = null,
    val hostToken: String? = null,
    val serverNowMs: Long = 0L,
    val error: String? = null,
    val state: ListenRelayRoomState? = null,
)

@Serializable
data class LanWsMessage(
    val type: String = "sync",
    val roomCode: String = "",
    val track: ListenSyncTrack? = null,
    val positionSeconds: Double = 0.0,
    val isPlaying: Boolean = false,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class RemoteSyncPayload(
    val roomCode: String,
    val track: Track? = null,
    val currentTimeSeconds: Double = 0.0,
    val isPlaying: Boolean = false,
    val updatedAtMs: Long = 0L,
    val serverClockOffsetMs: Long = 0L,
)

data class ZeroGapSyncCorrection(
    val shouldHardSeek: Boolean,
    val targetSeekSeconds: Double,
    val nudgeMultiplier: Float,
    val driftSeconds: Double,
)

/**
 * Cross-OS Listen Together Engine (Android <-> iOS <-> Windows):
 * - Mode 1 (Default): Internet Room via HTTPS `https://aurora.naan.my.id/api/listen` with NTP clock offset estimation
 *   & shareable `https://aurora.naan.my.id/listen/AUR-XXXX` + `aurora-sync://listen?room=AUR-XXXX`.
 * - Mode 2: Unified LAN WebSocket (`ws://<private-rfc1918-ip>:41729`) using a strictly RFC1918-gated
 *   RFC 6455 `java.net.Socket` client & host server so global `usesCleartextTraffic="false"` remains enforced!
 */
class ListenTogetherManager(
    baseHttpClient: OkHttpClient,
    private val onRemoteSync: (RemoteSyncPayload) -> Unit,
) {
    private val httpClient: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val roomGeneration = AtomicLong(0L)
    private val secureRandom = SecureRandom()

    private val _state = MutableStateFlow(ListenRoomState())
    val state: StateFlow<ListenRoomState> = _state.asStateFlow()

    @Volatile private var activeJob: Job? = null
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var clientSocket: Socket? = null
    private val lanWsPeers = CopyOnWriteArrayList<LanWsPeer>()

    @Volatile private var internetHostToken: String? = null
    @Volatile private var internetGuestId: String? = null
    @Volatile private var smoothedClockOffsetMs: Long = 0L
    @Volatile private var hasClockSample: Boolean = false
    @Volatile private var lastBroadcastJson: String? = null
    @Volatile private var lastInternetSyncPostMs: Long = 0L

    private class LanWsPeer(val socket: Socket, val out: OutputStream)

    // ========================================================================
    // MODE 1 (DEFAULT): INTERNET ROOM (`https://aurora.naan.my.id/api/listen`)
    // ========================================================================

    fun hostInternetRoom(
        hostName: String = "Aurora Android",
        initialTrack: Track? = null,
        initialPositionSeconds: Double = 0.0,
        isPlaying: Boolean = false,
    ) {
        leaveRoom()
        val gen = roomGeneration.incrementAndGet()
        _state.value = ListenRoomState(
            mode = ListenMode.INTERNET,
            statusMessage = "Membuat ruang Internet lintas OS...",
        )
        activeJob = scope.launch {
            try {
                val reqBody = ListenRelayRequest(
                    action = "create",
                    hostName = hostName.trim().ifBlank { "Aurora Android" }.take(32),
                    track = initialTrack?.takeUnless { it.isSpotifyCatalog }?.let(ListenSyncTrack::fromTrack),
                    positionSeconds = initialPositionSeconds.coerceAtLeast(0.0),
                    isPlaying = isPlaying,
                )
                val (resp, sampleOffset) = postRelay(reqBody)
                if (roomGeneration.get() != gen) return@launch

                val code = resp.roomCode?.trim()?.uppercase().orEmpty()
                val token = resp.hostToken?.trim().orEmpty()
                if (!resp.ok || code.isBlank() || token.isBlank()) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.INTERNET,
                        statusMessage = resp.error?.takeIf { it.isNotBlank() }
                            ?: "Gagal membuat ruang Internet. Periksa koneksi internetmu.",
                    )
                    return@launch
                }

                internetHostToken = token
                updateSmoothedOffset(sampleOffset)
                _state.value = ListenRoomState(
                    isActive = true,
                    isHost = true,
                    mode = ListenMode.INTERNET,
                    roomCode = code,
                    hostAddress = "aurora.naan.my.id",
                    shareUrl = "$SHARE_BASE_URL$code",
                    deepLinkUrl = "$DEEP_LINK_PREFIX$code",
                    peersCount = (resp.state?.peersCount ?: 1).coerceAtLeast(1),
                    clockOffsetMs = smoothedClockOffsetMs,
                    statusMessage = "Ruang Internet aktif! Bagikan kode $code ke Android, iOS, atau Windows.",
                )

                // Keep room alive & refresh listener count every 6s
                while (isActive && roomGeneration.get() == gen && _state.value.isActive && _state.value.isHost) {
                    delay(6_000L)
                    if (roomGeneration.get() != gen) break
                    runCatching {
                        val (hb, hbOffset) = postRelay(
                            ListenRelayRequest(
                                action = "heartbeat",
                                roomCode = code,
                                hostToken = token,
                            ),
                        )
                        if (hb.ok && roomGeneration.get() == gen) {
                            updateSmoothedOffset(hbOffset)
                            val peers = (hb.state?.peersCount ?: _state.value.peersCount).coerceAtLeast(1)
                            _state.value = _state.value.copy(
                                peersCount = peers,
                                clockOffsetMs = smoothedClockOffsetMs,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (roomGeneration.get() == gen) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.INTERNET,
                        statusMessage = "Gagal membuat ruang Internet: ${e.message ?: "kesalahan jaringan"}",
                    )
                }
            }
        }
    }

    fun joinInternetRoom(rawCodeOrUrl: String) {
        leaveRoom()
        val cleanedCode = extractRoomCode(rawCodeOrUrl)
        if (cleanedCode == null) {
            _state.value = ListenRoomState(
                mode = ListenMode.INTERNET,
                statusMessage = "Masukkan kode ruang valid (misal AUR-7X2K) atau tempel tautan undangan Aurora.",
            )
            return
        }

        val gen = roomGeneration.incrementAndGet()
        val guestId = generateGuestId()
        internetGuestId = guestId
        _state.value = ListenRoomState(
            mode = ListenMode.INTERNET,
            roomCode = cleanedCode,
            statusMessage = "Menghubungkan ke ruang $cleanedCode...",
        )

        activeJob = scope.launch {
            var consecutiveErrors = 0
            try {
                while (isActive && roomGeneration.get() == gen) {
                    val fetched = runCatching { getRelayState(cleanedCode, guestId) }
                    if (roomGeneration.get() != gen) break

                    val pair = fetched.getOrNull()
                    if (pair == null) {
                        consecutiveErrors++
                        if (!_state.value.isActive && consecutiveErrors >= 2) {
                            _state.value = ListenRoomState(
                                mode = ListenMode.INTERNET,
                                statusMessage = "Tidak dapat menjangkau server Dengar Bersama. Cek internetmu.",
                            )
                            break
                        }
                        if (consecutiveErrors >= 6) {
                            _state.value = ListenRoomState(
                                mode = ListenMode.INTERNET,
                                statusMessage = "Koneksi ke ruang $cleanedCode terputus.",
                            )
                            break
                        }
                        delay(1_800L)
                        continue
                    }

                    val (resp, sampleOffset) = pair
                    val roomSt = resp.state
                    if (!resp.ok || roomSt == null) {
                        if (roomGeneration.get() == gen) {
                            _state.value = ListenRoomState(
                                mode = ListenMode.INTERNET,
                                statusMessage = resp.error?.takeIf { it.isNotBlank() }
                                    ?: "Ruang $cleanedCode tidak ditemukan atau sudah berakhir.",
                            )
                        }
                        break
                    }

                    consecutiveErrors = 0
                    updateSmoothedOffset(sampleOffset)
                    val hostLabel = roomSt.hostName.ifBlank { "Host Aurora" }
                    if (roomGeneration.get() != gen) break

                    _state.value = ListenRoomState(
                        isActive = true,
                        isHost = false,
                        mode = ListenMode.INTERNET,
                        roomCode = cleanedCode,
                        hostAddress = hostLabel,
                        shareUrl = "$SHARE_BASE_URL$cleanedCode",
                        deepLinkUrl = "$DEEP_LINK_PREFIX$cleanedCode",
                        peersCount = roomSt.peersCount.coerceAtLeast(2),
                        clockOffsetMs = smoothedClockOffsetMs,
                        lastDriftMs = _state.value.lastDriftMs,
                        statusMessage = "Tersinkron zero-gap dengan $hostLabel ($cleanedCode).",
                    )

                    onRemoteSync(
                        RemoteSyncPayload(
                            roomCode = cleanedCode,
                            track = roomSt.track?.toTrack(),
                            currentTimeSeconds = roomSt.positionSeconds,
                            isPlaying = roomSt.isPlaying,
                            updatedAtMs = roomSt.updatedAtMs,
                            serverClockOffsetMs = smoothedClockOffsetMs,
                        ),
                    )
                    delay(1_800L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (roomGeneration.get() == gen) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.INTERNET,
                        statusMessage = "Sesi terhenti: ${e.message ?: "kesalahan jaringan"}",
                    )
                }
            }
        }
    }

    // ========================================================================
    // MODE 2: UNIFIED LAN WEBSOCKET (`ws://<rfc1918-ip>:41729`) VIA SOCKET
    // ========================================================================

    fun hostRoom() = hostLanRoom()

    fun hostLanRoom() {
        leaveRoom()
        val gen = roomGeneration.incrementAndGet()
        val code = generateRoomCode()
        activeJob = scope.launch {
            try {
                val server = runCatching { ServerSocket(DEFAULT_LAN_WS_PORT) }
                    .getOrElse { ServerSocket(0) }
                serverSocket = server
                if (roomGeneration.get() != gen) {
                    runCatching { server.close() }
                    return@launch
                }
                val ip = localLanIp()
                val address = "$ip:${server.localPort}"
                _state.value = ListenRoomState(
                    isActive = true,
                    isHost = true,
                    mode = ListenMode.LAN,
                    roomCode = code,
                    hostAddress = address,
                    deepLinkUrl = "$DEEP_LINK_PREFIX$code",
                    peersCount = 1,
                    statusMessage = "Host LAN WebSocket aktif di ws://$address ($code).",
                )

                while (isActive && roomGeneration.get() == gen && !server.isClosed) {
                    val peerSocket = server.accept()
                    if (lanWsPeers.size >= 12) {
                        runCatching { peerSocket.close() }
                        continue
                    }
                    launch { handleIncomingLanWebSocketPeer(peerSocket, code, gen) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (roomGeneration.get() == gen && _state.value.isActive) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.LAN,
                        statusMessage = "Host LAN dihentikan: ${e.message}",
                    )
                }
            }
        }
    }

    fun joinRoom(hostAddress: String, roomCode: String) = joinLanRoom(hostAddress, roomCode)

    /**
     * Connects to a private RFC1918 LAN WebSocket host via raw `java.net.Socket` + RFC 6455 handshake/framing
     * so `android:usesCleartextTraffic="false"` stays globally enforced across all HTTP/OkHttp traffic!
     */
    fun joinLanRoom(hostAddress: String, rawCodeOrUrl: String) {
        leaveRoom()
        val cleanedCode = extractRoomCode(rawCodeOrUrl)
        val rawAddr = hostAddress.trim()
            .removePrefix("ws://")
            .removePrefix("http://")
            .substringBefore("/")
        val parts = rawAddr.split(":")
        val host = parts.getOrNull(0).orEmpty().trim()
        val port = parts.getOrNull(1)?.toIntOrNull() ?: DEFAULT_LAN_WS_PORT

        if (!isPrivateLanIpv4(host) || port !in 1024..65535 || cleanedCode == null) {
            _state.value = ListenRoomState(
                mode = ListenMode.LAN,
                statusMessage = "Masukkan IP Wi-Fi lokal (misal 192.168.1.5:$DEFAULT_LAN_WS_PORT) & kode AUR-XXXX valid.",
            )
            return
        }

        val gen = roomGeneration.incrementAndGet()
        _state.value = ListenRoomState(
            mode = ListenMode.LAN,
            roomCode = cleanedCode,
            hostAddress = "$host:$port",
            statusMessage = "Menghubungkan LAN WebSocket ke ws://$host:$port...",
        )

        activeJob = scope.launch {
            var socket: Socket? = null
            var pingJob: Job? = null
            try {
                val sock = Socket()
                sock.connect(InetSocketAddress(host, port), 5_000)
                sock.soTimeout = 10_000
                socket = sock
                clientSocket = sock
                if (roomGeneration.get() != gen) {
                    runCatching { sock.close() }
                    return@launch
                }

                val out = sock.getOutputStream()
                val input = BufferedInputStream(sock.getInputStream())

                // RFC 6455 Client Opening Handshake
                val nonce = ByteArray(16).also { secureRandom.nextBytes(it) }
                val clientKey = Base64.getEncoder().encodeToString(nonce)
                val handshakeReq = buildString {
                    append("GET / HTTP/1.1\r\n")
                    append("Host: $host:$port\r\n")
                    append("Upgrade: websocket\r\n")
                    append("Connection: Upgrade\r\n")
                    append("Sec-WebSocket-Key: $clientKey\r\n")
                    append("Sec-WebSocket-Version: 13\r\n\r\n")
                }
                synchronized(out) {
                    out.write(handshakeReq.toByteArray(Charsets.US_ASCII))
                    out.flush()
                }

                val respHeader = readHttpHeaderBlock(input)
                if (respHeader == null || !respHeader.startsWith("HTTP/1.1 101", ignoreCase = true)) {
                    throw IllegalStateException("Host menolak upgrade WebSocket")
                }
                val expectedAccept = computeWebSocketAcceptKey(clientKey)
                val actualAccept = respHeader.lines()
                    .firstOrNull { it.startsWith("Sec-WebSocket-Accept:", ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                if (actualAccept != expectedAccept) {
                    throw IllegalStateException("Handshake Sec-WebSocket-Accept tidak valid")
                }

                // Send masked RFC 6455 join message
                val joinMsg = LanWsMessage(
                    type = "join",
                    roomCode = cleanedCode,
                    updatedAtMs = System.currentTimeMillis(),
                )
                if (!writeWebSocketFrame(out, opcode = 0x1, payload = json.encodeToString(joinMsg).toByteArray(Charsets.UTF_8), masked = true)) {
                    throw IllegalStateException("Gagal mengirim pesan join")
                }

                sock.soTimeout = 60_000
                if (roomGeneration.get() != gen) return@launch
                _state.value = ListenRoomState(
                    isActive = true,
                    isHost = false,
                    mode = ListenMode.LAN,
                    roomCode = cleanedCode,
                    hostAddress = "$host:$port",
                    peersCount = 2,
                    statusMessage = "Terhubung LAN WebSocket ke $host:$port ($cleanedCode).",
                )

                // Client keepalive Ping every 20s (masked per RFC 6455)
                pingJob = launch {
                    while (isActive && roomGeneration.get() == gen && !sock.isClosed) {
                        delay(20_000L)
                        if (roomGeneration.get() != gen || sock.isClosed) break
                        if (!writeWebSocketFrame(out, opcode = 0x9, payload = ByteArray(0), masked = true)) {
                            runCatching { sock.close() }
                            break
                        }
                    }
                }

                val dataIn = DataInputStream(input)
                while (isActive && roomGeneration.get() == gen && !sock.isClosed) {
                    val text = readWebSocketTextFrame(dataIn, pongOut = out, maskPong = true) ?: break
                    if (text == WS_CLOSE_SENTINEL) break
                    if (roomGeneration.get() != gen) break

                    val wsMsg = runCatching { json.decodeFromString<LanWsMessage>(text) }.getOrNull()
                    if (wsMsg != null && wsMsg.type.equals("sync", ignoreCase = true) &&
                        (wsMsg.roomCode.isBlank() || wsMsg.roomCode.equals(cleanedCode, ignoreCase = true))
                    ) {
                        onRemoteSync(
                            RemoteSyncPayload(
                                roomCode = cleanedCode,
                                track = wsMsg.track?.toTrack(),
                                currentTimeSeconds = wsMsg.positionSeconds,
                                isPlaying = wsMsg.isPlaying,
                                updatedAtMs = wsMsg.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                serverClockOffsetMs = 0L,
                            ),
                        )
                        continue
                    }
                    val legacy = runCatching { json.decodeFromString<RemoteSyncPayload>(text) }.getOrNull()
                    if (legacy != null && legacy.roomCode.equals(cleanedCode, ignoreCase = true)) {
                        onRemoteSync(legacy)
                    }
                }

                if (roomGeneration.get() == gen) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.LAN,
                        statusMessage = "Koneksi LAN WebSocket ditutup.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (roomGeneration.get() == gen) {
                    _state.value = ListenRoomState(
                        mode = ListenMode.LAN,
                        statusMessage = "Gagal terhubung LAN WebSocket: ${e.message ?: "host tidak merespons"}",
                    )
                }
            } finally {
                pingJob?.cancel()
                runCatching { socket?.close() }
                if (clientSocket === socket) {
                    clientSocket = null
                }
            }
        }
    }

    // ========================================================================
    // HOST BROADCAST & ROOM LIFECYCLE
    // ========================================================================

    fun broadcastIfHost(
        track: Track?,
        currentTime: Double,
        isPlaying: Boolean,
        force: Boolean = false,
    ) {
        val st = _state.value
        if (!st.isActive || !st.isHost) return
        val gen = roomGeneration.get()
        val safeTrack = track?.takeUnless { it.isSpotifyCatalog }

        when (st.mode) {
            ListenMode.INTERNET -> {
                val token = internetHostToken ?: return
                val now = System.currentTimeMillis()
                if (!force && now - lastInternetSyncPostMs < 450L) return
                lastInternetSyncPostMs = now
                scope.launch {
                    runCatching {
                        val (resp, offsetSample) = postRelay(
                            ListenRelayRequest(
                                action = "sync",
                                roomCode = st.roomCode,
                                hostToken = token,
                                track = safeTrack?.let(ListenSyncTrack::fromTrack),
                                positionSeconds = currentTime.coerceAtLeast(0.0),
                                isPlaying = isPlaying,
                            ),
                        )
                        if (resp.ok && roomGeneration.get() == gen) {
                            updateSmoothedOffset(offsetSample)
                            val peers = (resp.state?.peersCount ?: _state.value.peersCount).coerceAtLeast(1)
                            _state.value = _state.value.copy(
                                peersCount = peers,
                                clockOffsetMs = smoothedClockOffsetMs,
                            )
                        }
                    }
                }
            }

            ListenMode.LAN -> {
                val msg = LanWsMessage(
                    type = "sync",
                    roomCode = st.roomCode,
                    track = safeTrack?.let(ListenSyncTrack::fromTrack),
                    positionSeconds = currentTime.coerceAtLeast(0.0),
                    isPlaying = isPlaying,
                    updatedAtMs = System.currentTimeMillis(),
                )
                val encoded = json.encodeToString(msg)
                lastBroadcastJson = encoded
                if (lanWsPeers.isEmpty()) return
                scope.launch {
                    val dead = mutableListOf<LanWsPeer>()
                    val payloadBytes = encoded.toByteArray(Charsets.UTF_8)
                    for (peer in lanWsPeers) {
                        val ok = writeWebSocketFrame(peer.out, opcode = 0x1, payload = payloadBytes, masked = false)
                        if (!ok) dead.add(peer)
                    }
                    if (dead.isNotEmpty()) {
                        dead.forEach { runCatching { it.socket.close() } }
                        lanWsPeers.removeAll(dead.toSet())
                        if (roomGeneration.get() == gen) {
                            _state.value = _state.value.copy(peersCount = 1 + lanWsPeers.size)
                        }
                    }
                }
            }
        }
    }

    fun reportGuestDriftMs(driftMs: Long) {
        val st = _state.value
        if (st.isActive && !st.isHost && abs(st.lastDriftMs - driftMs) >= 15L) {
            _state.value = st.copy(lastDriftMs = driftMs)
        }
    }

    fun leaveRoom() {
        roomGeneration.incrementAndGet()
        val prev = _state.value
        val prevToken = internetHostToken
        if (prev.isActive && prev.isHost && prev.mode == ListenMode.INTERNET && !prevToken.isNullOrBlank()) {
            val codeToLeave = prev.roomCode
            scope.launch {
                runCatching {
                    postRelay(
                        ListenRelayRequest(
                            action = "leave",
                            roomCode = codeToLeave,
                            hostToken = prevToken,
                        ),
                    )
                }
            }
        }

        activeJob?.cancel()
        activeJob = null
        internetHostToken = null
        internetGuestId = null
        hasClockSample = false
        smoothedClockOffsetMs = 0L
        lastBroadcastJson = null

        val sock = clientSocket
        clientSocket = null
        runCatching { sock?.close() }

        for (peer in lanWsPeers) runCatching { peer.socket.close() }
        lanWsPeers.clear()
        val srv = serverSocket
        serverSocket = null
        runCatching { srv?.close() }
        _state.value = ListenRoomState()
    }

    // ========================================================================
    // INTERNAL HTTP RELAY & RFC 6455 LAN WEBSOCKET HELPERS
    // ========================================================================

    private fun updateSmoothedOffset(sampleMs: Long) {
        if (!hasClockSample) {
            smoothedClockOffsetMs = sampleMs
            hasClockSample = true
        } else {
            smoothedClockOffsetMs = (smoothedClockOffsetMs * 0.70 + sampleMs * 0.30).roundToLong()
        }
    }

    private fun postRelay(body: ListenRelayRequest): Pair<ListenRelayResponse, Long> {
        val payloadStr = json.encodeToString(body)
        val req = Request.Builder()
            .url(RELAY_API_URL)
            .post(payloadStr.toRequestBody(jsonMediaType))
            .header("User-Agent", "AuroraMusic/${BuildConfig.VERSION_NAME} (Android)")
            .header("Accept", "application/json")
            .build()
        val reqStart = System.currentTimeMillis()
        httpClient.newCall(req).execute().use { resp ->
            val reqEnd = System.currentTimeMillis()
            val raw = resp.body?.string().orEmpty()
            val parsed = if (raw.isNotBlank()) {
                runCatching { json.decodeFromString<ListenRelayResponse>(raw) }
                    .getOrElse { ListenRelayResponse(ok = false, error = "Respons server tidak valid (${resp.code})") }
            } else {
                ListenRelayResponse(ok = false, error = "Server tidak merespons (${resp.code})")
            }
            val offset = if (parsed.serverNowMs > 0L) {
                computeNtpClockOffsetMs(parsed.serverNowMs, reqStart, reqEnd)
            } else {
                smoothedClockOffsetMs
            }
            return parsed to offset
        }
    }

    private fun getRelayState(roomCode: String, guestId: String): Pair<ListenRelayResponse, Long> {
        val encRoom = URLEncoder.encode(roomCode, "UTF-8")
        val encGuest = URLEncoder.encode(guestId, "UTF-8")
        val req = Request.Builder()
            .url("$RELAY_API_URL?room=$encRoom&guestId=$encGuest")
            .header("User-Agent", "AuroraMusic/${BuildConfig.VERSION_NAME} (Android)")
            .header("Accept", "application/json")
            .build()
        val reqStart = System.currentTimeMillis()
        httpClient.newCall(req).execute().use { resp ->
            val reqEnd = System.currentTimeMillis()
            val raw = resp.body?.string().orEmpty()
            val parsed = if (raw.isNotBlank()) {
                runCatching { json.decodeFromString<ListenRelayResponse>(raw) }
                    .getOrElse { ListenRelayResponse(ok = false, error = "Respons tidak valid (${resp.code})") }
            } else {
                ListenRelayResponse(ok = false, error = "Ruang tidak ditemukan (${resp.code})")
            }
            val offset = if (parsed.serverNowMs > 0L) {
                computeNtpClockOffsetMs(parsed.serverNowMs, reqStart, reqEnd)
            } else {
                smoothedClockOffsetMs
            }
            return parsed to offset
        }
    }

    private fun readHttpHeaderBlock(input: BufferedInputStream): String? {
        val headerBytes = ByteArrayOutputStream()
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (headerBytes.size() < 8192) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                return headerBytes.toString("UTF-8")
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        return null
    }

    private fun handleIncomingLanWebSocketPeer(socket: Socket, expectedRoomCode: String, gen: Long) {
        var registeredPeer: LanWsPeer? = null
        try {
            socket.soTimeout = 8_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            val headerStr = readHttpHeaderBlock(input) ?: return
            val wsKey = headerStr.lines()
                .firstOrNull { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }
                ?.substringAfter(":")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return

            val acceptKey = computeWebSocketAcceptKey(wsKey)
            val handshakeResp = buildString {
                append("HTTP/1.1 101 Switching Protocols\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Accept: $acceptKey\r\n\r\n")
            }
            synchronized(output) {
                output.write(handshakeResp.toByteArray(Charsets.UTF_8))
                output.flush()
            }

            val dataIn = DataInputStream(input)
            val joinText = readWebSocketTextFrame(dataIn, pongOut = output, maskPong = false) ?: return
            val joinMsg = runCatching { json.decodeFromString<LanWsMessage>(joinText) }.getOrNull()
            if (joinMsg == null || !joinMsg.roomCode.equals(expectedRoomCode, ignoreCase = true)) {
                return
            }

            socket.soTimeout = 0
            val peer = LanWsPeer(socket, output)
            registeredPeer = peer
            lanWsPeers.add(peer)
            if (roomGeneration.get() == gen) {
                _state.value = _state.value.copy(peersCount = 1 + lanWsPeers.size)
            }

            lastBroadcastJson?.let { cached ->
                writeWebSocketFrame(peer.out, opcode = 0x1, payload = cached.toByteArray(Charsets.UTF_8), masked = false)
            }

            // Keep socket open, answering client Ping frames with RFC 6455 Pong frames until disconnect
            while (!socket.isClosed && roomGeneration.get() == gen) {
                val nextMsg = readWebSocketTextFrame(dataIn, pongOut = output, maskPong = false) ?: break
                if (nextMsg == WS_CLOSE_SENTINEL) break
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Peer disconnected cleanly
        } finally {
            registeredPeer?.let { peer ->
                lanWsPeers.remove(peer)
                if (roomGeneration.get() == gen && _state.value.isActive && _state.value.isHost && _state.value.mode == ListenMode.LAN) {
                    _state.value = _state.value.copy(peersCount = 1 + lanWsPeers.size)
                }
            }
            runCatching { socket.close() }
        }
    }

    private fun readWebSocketTextFrame(
        input: DataInputStream,
        pongOut: OutputStream?,
        maskPong: Boolean,
    ): String? {
        while (true) {
            val b0 = input.read()
            if (b0 == -1) return null
            val b1 = input.read()
            if (b1 == -1) return null

            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var length = (b1 and 0x7F).toLong()
            if (length == 126L) {
                length = input.readUnsignedShort().toLong()
            } else if (length == 127L) {
                length = input.readLong()
            }
            if (length < 0L || length > 32_768L) return null

            val mask = if (masked) ByteArray(4).also { input.readFully(it) } else null
            val payload = ByteArray(length.toInt())
            if (payload.isNotEmpty()) {
                input.readFully(payload)
                if (mask != null) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                    }
                }
            }

            when (opcode) {
                0x8 -> return WS_CLOSE_SENTINEL // Close frame
                0x9 -> {
                    // RFC 6455 Ping -> reply immediately with Pong (`0x8A`, echoing payload <= 125 bytes)
                    if (pongOut != null) {
                        val pongPayload = if (payload.size <= 125) payload else payload.copyOf(125)
                        writeWebSocketFrame(pongOut, opcode = 0xA, payload = pongPayload, masked = maskPong)
                    }
                    continue
                }
                0xA -> continue // Pong frame
                0x1 -> return String(payload, Charsets.UTF_8)
                else -> continue
            }
        }
    }

    private fun writeWebSocketFrame(
        out: OutputStream,
        opcode: Int,
        payload: ByteArray,
        masked: Boolean,
    ): Boolean {
        return runCatching {
            val frame = ByteArrayOutputStream(payload.size + 14)
            frame.write(0x80 or (opcode and 0x0F)) // FIN=1 + opcode
            val maskBit = if (masked) 0x80 else 0x00
            when {
                payload.size <= 125 -> frame.write(maskBit or payload.size)
                payload.size <= 65535 -> {
                    frame.write(maskBit or 126)
                    frame.write((payload.size ushr 8) and 0xFF)
                    frame.write(payload.size and 0xFF)
                }
                else -> {
                    frame.write(maskBit or 127)
                    val len64 = payload.size.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        frame.write(((len64 ushr shift) and 0xFFL).toInt())
                    }
                }
            }
            if (masked) {
                val maskKey = ByteArray(4).also { secureRandom.nextBytes(it) }
                frame.write(maskKey)
                val maskedPayload = ByteArray(payload.size)
                for (i in payload.indices) {
                    maskedPayload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                }
                frame.write(maskedPayload)
            } else {
                frame.write(payload)
            }
            synchronized(out) {
                out.write(frame.toByteArray())
                out.flush()
            }
            true
        }.getOrElse { false }
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (0 until 4).map { chars[secureRandom.nextInt(chars.length)] }.joinToString("")
        return "AUR-$suffix"
    }

    private fun generateGuestId(): String {
        val bytes = ByteArray(6)
        secureRandom.nextBytes(bytes)
        return "and_" + bytes.joinToString("") { "%02x".format(it) }
    }

    private fun localLanIp(): String {
        return runCatching {
            val candidates = NetworkInterface.getNetworkInterfaces().toList()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { iface ->
                    val name = iface.name.orEmpty().lowercase()
                    iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .filter { !it.isLoopbackAddress }
                        .mapNotNull { addr ->
                            val ip = addr.hostAddress ?: return@mapNotNull null
                            name to ip
                        }
                }

            val excludedPrefixes = listOf("tun", "tap", "ppp", "wg", "rmnet", "ccmni", "dummy", "lo")
            val nonExcluded = candidates.filter { (name, _) ->
                excludedPrefixes.none { name.startsWith(it) }
            }

            // Priority: 1) wlan* RFC1918, 2) any non-VPN/cellular RFC1918, 3) any non-excluded IPv4, 4) fallback
            nonExcluded.firstOrNull { (name, ip) -> name.startsWith("wlan") && isPrivateLanIpv4(ip) }?.second
                ?: nonExcluded.firstOrNull { (_, ip) -> isPrivateLanIpv4(ip) }?.second
                ?: nonExcluded.firstOrNull()?.second
                ?: candidates.firstOrNull { (_, ip) -> isPrivateLanIpv4(ip) }?.second
                ?: "127.0.0.1"
        }.getOrElse { "127.0.0.1" }
    }

    companion object {
        const val RELAY_API_URL = "https://aurora.naan.my.id/api/listen"
        const val SHARE_BASE_URL = "https://aurora.naan.my.id/listen/"
        const val DEEP_LINK_PREFIX = "aurora-sync://listen?room="
        const val DEFAULT_LAN_WS_PORT = 41729
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val WS_CLOSE_SENTINEL = "\u0000WS_CLOSE"
        private val roomCodePattern = Regex("\\bAUR-[A-Z0-9]{4,8}\\b")
        private val bareSuffixPattern = Regex("^[A-Z0-9]{4,8}$")

        fun isPrivateLanIpv4(host: String): Boolean {
            val parts = host.split(".")
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            return octets[0] == 10 ||
                (octets[0] == 172 && octets[1] in 16..31) ||
                (octets[0] == 192 && octets[1] == 168) ||
                (octets[0] == 127 && octets[1] == 0 && octets[2] == 0 && octets[3] == 1)
        }

        /**
         * Extracts a normalized `AUR-XXXX` room code from bare code (`AUR-7X2K` or `7X2K`),
         * web invite link (`https://aurora.naan.my.id/listen/AUR-7X2K`), or deep link (`aurora-sync://listen?room=AUR-7X2K`).
         * Rejects overlong codes such as `AUR-1234567890` cleanly via word boundaries.
         */
        fun extractRoomCode(rawInput: String): String? {
            val upper = rawInput.trim().uppercase()
            if (upper.isBlank()) return null
            roomCodePattern.find(upper)?.value?.let { return it }
            if (bareSuffixPattern.matches(upper)) return "AUR-$upper"
            return null
        }

        /**
         * NTP-style clock offset calculation:
         * `offsetMs = serverNowMs - (reqStartMs + reqEndMs) / 2`
         */
        fun computeNtpClockOffsetMs(serverNowMs: Long, reqStartMs: Long, reqEndMs: Long): Long {
            val midpoint = reqStartMs + (reqEndMs - reqStartMs) / 2L
            return serverNowMs - midpoint
        }

        /**
         * Predicts exact target playback position in seconds compensating for server clock offset & network latency:
         * `isPlaying ? positionSeconds + (nowMs + clockOffsetMs - updatedAtMs) / 1000.0 : positionSeconds`
         */
        fun predictTargetPositionSeconds(
            positionSeconds: Double,
            isPlaying: Boolean,
            updatedAtMs: Long,
            nowMs: Long,
            clockOffsetMs: Long,
        ): Double {
            if (!isPlaying || updatedAtMs <= 0L) return positionSeconds.coerceAtLeast(0.0)
            val serverNowEstimate = nowMs + clockOffsetMs
            val elapsedSec = ((serverNowEstimate - updatedAtMs) / 1000.0).coerceIn(-2.0, 20.0)
            return (positionSeconds + elapsedSec).coerceAtLeast(0.0)
        }

        /**
         * Zero-gap playback sync decision:
         * - `|drift| <= 0.20s` -> aligned (`nudgeMultiplier = 1.0f`, no seek)
         * - `0.20s..1.40s` -> silky micro playback-rate nudge (`0.985f..1.015f`, zero stutter!)
         * - `|drift| > 1.50s` -> hard seek to predicted target + restore `1.0f`
         */
        fun computeZeroGapCorrection(
            localPositionSeconds: Double,
            predictedTargetSeconds: Double,
            isPlaying: Boolean,
        ): ZeroGapSyncCorrection {
            val drift = predictedTargetSeconds - localPositionSeconds
            val absDrift = abs(drift)
            if (!isPlaying) {
                return ZeroGapSyncCorrection(
                    shouldHardSeek = absDrift > 0.35,
                    targetSeekSeconds = predictedTargetSeconds,
                    nudgeMultiplier = 1.0f,
                    driftSeconds = drift,
                )
            }
            return when {
                absDrift > 1.50 -> ZeroGapSyncCorrection(
                    shouldHardSeek = true,
                    targetSeekSeconds = predictedTargetSeconds,
                    nudgeMultiplier = 1.0f,
                    driftSeconds = drift,
                )
                absDrift >= 0.20 -> {
                    val delta = (drift / 1.40 * 0.015).toFloat().coerceIn(-0.015f, 0.015f)
                    val mult = (1.0f + delta).coerceIn(0.985f, 1.015f)
                    ZeroGapSyncCorrection(
                        shouldHardSeek = false,
                        targetSeekSeconds = predictedTargetSeconds,
                        nudgeMultiplier = mult,
                        driftSeconds = drift,
                    )
                }
                else -> ZeroGapSyncCorrection(
                    shouldHardSeek = false,
                    targetSeekSeconds = predictedTargetSeconds,
                    nudgeMultiplier = 1.0f,
                    driftSeconds = drift,
                )
            }
        }

        internal fun computeWebSocketAcceptKey(clientKey: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest((clientKey + WS_GUID).toByteArray(Charsets.US_ASCII))
            return Base64.getEncoder().encodeToString(digest)
        }
    }
}
