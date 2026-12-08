package com.aurora.music.data

import com.aurora.music.model.ListenRoomState
import com.aurora.music.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList

@Serializable
data class RemoteSyncPayload(
    val roomCode: String,
    val track: Track? = null,
    val currentTimeSeconds: Double = 0.0,
    val isPlaying: Boolean = false,
)

class ListenTogetherManager(
    private val onRemoteSync: (RemoteSyncPayload) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ListenRoomState())
    val state: StateFlow<ListenRoomState> = _state.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private val authedWriters = CopyOnWriteArrayList<BufferedWriter>()
    private var activeJob: Job? = null
    @Volatile private var lastBroadcastJson: String? = null

    private fun isPrivateLanIpv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 10 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168) ||
            (octets[0] == 127 && octets[1] == 0 && octets[2] == 0 && octets[3] == 1)
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rng = SecureRandom()
        val suffix = (0 until 6).map { chars[rng.nextInt(chars.length)] }.joinToString("")
        return "AUR-$suffix"
    }

    private fun readBoundedLine(reader: BufferedReader, maxChars: Int = 16_384): String? {
        val sb = StringBuilder()
        while (sb.length < maxChars) {
            val ch = reader.read()
            if (ch == -1) return if (sb.isEmpty()) null else sb.toString()
            if (ch == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(ch.toChar())
        }
        return null // Line too long
    }

    fun hostRoom() {
        leaveRoom()
        val code = generateRoomCode()
        activeJob = scope.launch {
            try {
                val server = ServerSocket(0)
                serverSocket = server
                val ip = localLanIp()
                val address = "$ip:${server.localPort}"
                _state.value = ListenRoomState(
                    isActive = true,
                    isHost = true,
                    roomCode = code,
                    hostAddress = address,
                    peersCount = 1,
                    statusMessage = "Ruang aktif! Bagikan alamat & kode ke teman di Wi-Fi yang sama.",
                )

                while (isActive && !server.isClosed) {
                    val peer = server.accept()
                    if (authedWriters.size >= 12) {
                        runCatching { peer.close() }
                        continue
                    }
                    launch {
                        try {
                            peer.soTimeout = 5000
                            val reader = BufferedReader(InputStreamReader(peer.getInputStream()))
                            val hello = readBoundedLine(reader, 256)?.trim()
                            if (hello != "JOIN:$code") {
                                runCatching { peer.close() }
                                return@launch
                            }
                            peer.soTimeout = 0
                            val writer = BufferedWriter(OutputStreamWriter(peer.getOutputStream()))
                            authedWriters.add(writer)
                            _state.value = _state.value.copy(peersCount = 1 + authedWriters.size)
                            lastBroadcastJson?.let { cached ->
                                runCatching {
                                    writer.write(cached)
                                    writer.newLine()
                                    writer.flush()
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            runCatching { peer.close() }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.isActive) {
                    _state.value = ListenRoomState(statusMessage = "Sesi dihentikan: ${e.message}")
                }
            }
        }
    }

    fun joinRoom(hostAddress: String, roomCode: String) {
        leaveRoom()
        val cleanedCode = roomCode.trim().uppercase()
        val parts = hostAddress.trim().split(":")
        val host = parts.getOrNull(0).orEmpty()
        val port = parts.getOrNull(1)?.toIntOrNull()
        if (!isPrivateLanIpv4(host) || port == null || port !in 1024..65535 || !Regex("^AUR-[A-Z0-9]{4,8}$").matches(cleanedCode)) {
            _state.value = ListenRoomState(
                statusMessage = "Alamat harus IP Wi-Fi lokal (misal 192.168.1.5:41729) & kode AUR-XXXXXX valid.",
            )
            return
        }

        activeJob = scope.launch {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 5000)
                socket.soTimeout = 60_000
                clientSocket = socket

                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream()))
                writer.write("JOIN:$cleanedCode")
                writer.newLine()
                writer.flush()

                _state.value = ListenRoomState(
                    isActive = true,
                    isHost = false,
                    roomCode = cleanedCode,
                    hostAddress = "$host:$port",
                    peersCount = 2,
                    statusMessage = "Terhubung ke host $host:$port ($cleanedCode).",
                )
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (isActive && !socket.isClosed) {
                    val line = readBoundedLine(reader) ?: break
                    val payload = runCatching { json.decodeFromString<RemoteSyncPayload>(line) }.getOrNull()
                    if (payload != null && payload.roomCode.equals(cleanedCode, ignoreCase = true)) {
                        onRemoteSync(payload)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ListenRoomState(statusMessage = "Gagal terhubung: ${e.message}")
            }
        }
    }

    fun broadcastIfHost(track: Track?, currentTime: Double, isPlaying: Boolean) {
        val st = _state.value
        if (!st.isActive || !st.isHost) return
        val encoded = json.encodeToString(RemoteSyncPayload(st.roomCode, track, currentTime, isPlaying))
        lastBroadcastJson = encoded
        if (authedWriters.isEmpty()) return
        scope.launch {
            val dead = mutableListOf<BufferedWriter>()
            for (w in authedWriters) {
                try {
                    w.write(encoded)
                    w.newLine()
                    w.flush()
                } catch (_: Exception) {
                    dead.add(w)
                }
            }
            if (dead.isNotEmpty()) {
                authedWriters.removeAll(dead.toSet())
                _state.value = _state.value.copy(peersCount = 1 + authedWriters.size)
            }
        }
    }

    fun leaveRoom() {
        activeJob?.cancel()
        activeJob = null
        lastBroadcastJson = null
        for (w in authedWriters) runCatching { w.close() }
        authedWriters.clear()
        runCatching { serverSocket?.close() }
        runCatching { clientSocket?.close() }
        serverSocket = null
        clientSocket = null
        _state.value = ListenRoomState()
    }

    private fun localLanIp(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "127.0.0.1"
        }.getOrElse { "127.0.0.1" }
    }
}
