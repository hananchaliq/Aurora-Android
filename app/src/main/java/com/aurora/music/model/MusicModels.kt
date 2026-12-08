package com.aurora.music.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Double = 0.0,
    val thumbnailURL: String? = null,
    val browseId: String? = null,
    val playlistId: String? = null,
    val isExplicit: Boolean = false,
    val playCountEstimate: Long? = null,
) {
    fun upgradedArtworkUrl(): String {
        val raw = thumbnailURL
        if (raw.isNullOrBlank()) {
            return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        }
        return if (raw.contains("googleusercontent.com")) {
            raw.replace(Regex("=w\\d+-h\\d+[^&]*"), "=w800-h800-l90-rj")
        } else {
            raw
        }
    }
}

@Serializable
enum class CollectionKind {
    PLAYLIST, ALBUM, ARTIST, LIKED_SONGS
}

@Serializable
data class MusicCollectionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailURL: String? = null,
    val kind: CollectionKind = CollectionKind.PLAYLIST,
    val browseId: String,
)

@Serializable
data class HomeShelf(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isQuickPicks: Boolean = false,
    val tracks: List<Track> = emptyList(),
    val collections: List<MusicCollectionItem> = emptyList(),
)

@Serializable
data class CollectionDetail(
    val item: MusicCollectionItem,
    val description: String? = null,
    val year: String? = null,
    val tracks: List<Track> = emptyList(),
)

@Serializable
data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val collections: List<MusicCollectionItem> = emptyList(),
)

@Serializable
data class LocalPlaylist(
    val id: String,
    val title: String,
    val tracks: List<Track> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class LyricLine(
    val id: Int,
    val timeSeconds: Double? = null,
    val text: String,
)

@Serializable
data class TrackLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String,
)

@Serializable
data class SponsorBlockSegment(
    val startSeconds: Double,
    val endSeconds: Double,
    val category: String,
)

@Serializable
data class OfflineTrackRecord(
    val id: String,
    val track: Track,
    val localPath: String,
    val fileSizeBytes: Long,
    val downloadedAt: Long,
)

@Serializable
data class PlayHistoryEntry(
    val id: String,
    val track: Track,
    val playedAt: Long,
)

@Serializable
data class TrackPlayStat(
    val track: Track,
    val playCount: Int,
    val totalSeconds: Double,
    val lastPlayedAt: Long,
)

@Serializable
data class YTMusicSessionSummary(
    val isSignedIn: Boolean = false,
    val displayName: String? = null,
    val handle: String? = null,
    val avatarURL: String? = null,
)

enum class ShuffleMode { OFF, STANDARD, SMART }
enum class RepeatMode { OFF, ALL, ONE }
enum class QueueSource { HOME, SEARCH, PLAYLIST, LIBRARY }
enum class AudioQuality { HIGH, BALANCED, DATA_SAVER }
enum class SearchFilter { SONGS, PLAYLISTS, ALBUMS, ARTISTS }
enum class LyricsTranslateLang { OFF, ID, EN }

enum class AudioEQPreset(val label: String, val bandsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(6.5f, 4.0f, 0.5f, 1.0f, 2.0f)),
    PHONK_CLUB("Phonk / Club", listOf(7.5f, 5.0f, -1.0f, 2.5f, 4.5f)),
    VOCAL_CLARITY("Vokal Jernih", listOf(-1.5f, 1.5f, 4.5f, 3.5f, 1.0f)),
    HEADPHONE_IEM("Headphone / IEM", listOf(3.0f, 1.5f, 0.5f, 2.5f, 3.5f)),
    ACOUSTIC("Akustik", listOf(2.5f, 1.0f, 1.5f, 3.0f, 2.5f)),
    LATE_NIGHT("Late Night", listOf(4.0f, 2.0f, -1.5f, 1.0f, -2.0f)),
    CUSTOM("Kustom", listOf(0f, 0f, 0f, 0f, 0f)),
}

enum class PlaybackMoodPreset(val label: String, val rate: Float, val pitchShift: Boolean) {
    ULTRA_SLOWED("Ultra Slowed", 0.78f, true),
    SLOWED("Slowed", 0.87f, true),
    NORMAL("Normal", 1.0f, false),
    SPED_UP("Sped Up", 1.15f, true),
    NIGHTCORE("Nightcore", 1.24f, true),
}

enum class PosterTemplate(val label: String, val badge: String) {
    FOTOLIVE("Fotolive", "Viral TT"),
    VINYL("Vinyl", "Piringan"),
    POLAROID("Polaroid", "Retro"),
    RECEIPT("Struk", "Receiptify"),
    CD_JEWEL("CD Y2K", "2000s"),
    MAGAZINE("Magazine", "Editorial"),
    LOCKSCREEN("Lockscreen 26", "iOS 26"),
    NEON("Neon", "Aura"),
}

@Serializable
data class LiquidGlassConfig(
    val refraction: Float = 13f,
    val chromatic: Float = 6f,
    val bezelWidth: Float = 20f,
    val barBlur: Float = 7f,
    val tintOpacity: Float = 38f,
    val saturation: Float = 220f,
    val loupePop: Float = 1.06f,
    val jelly: Float = 0.70f,
    val alwaysShowLens: Boolean = false,
    val overLight: Boolean = false,
    val labels: List<String> = listOf("Beranda", "Cari", "Pustaka", "Kamu"),
)

data class ListenRoomState(
    val isActive: Boolean = false,
    val isHost: Boolean = false,
    val roomCode: String = "",
    val hostAddress: String = "",
    val peersCount: Int = 0,
    val statusMessage: String = "Siap memulai sesi Dengar Bersama di jaringan Wi-Fi lokal.",
)

fun formatDuration(seconds: Double): String {
    if (!seconds.isFinite() || seconds <= 0.0) return "0:00"
    val total = seconds.toLong()
    val mins = total / 60
    val secs = total % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
