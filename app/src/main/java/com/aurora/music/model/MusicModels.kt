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
    val source: String? = null,
    val spotifyId: String? = null,
) {
    val isSpotifyCatalog: Boolean
        get() = source.equals("spotify", ignoreCase = true) ||
            (source.isNullOrBlank() && (!spotifyId.isNullOrBlank() || id.startsWith("sp_")))

    fun upgradedArtworkUrl(): String {
        val raw = thumbnailURL
        if (raw.isNullOrBlank()) {
            return if (isSpotifyCatalog) "" else "https://i.ytimg.com/vi/$id/hqdefault.jpg"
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
    val updatedAt: Long = createdAt,
    val remotePlaylistId: String? = null,
)

@Serializable
data class LyricWord(
    val timeSeconds: Double,
    val text: String,
)

@Serializable
data class LyricLine(
    val id: Int,
    val timeSeconds: Double? = null,
    val text: String,
    val words: List<LyricWord> = emptyList(),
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
    val listenedSeconds: Int = 0,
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

@Serializable
enum class ShuffleMode { OFF, STANDARD, SMART }
@Serializable
enum class RepeatMode { OFF, ALL, ONE }
enum class QueueSource { HOME, SEARCH, PLAYLIST, LIBRARY }
@Serializable
enum class AudioQuality { HIGH, BALANCED, DATA_SAVER }
enum class SearchFilter { SONGS, PLAYLISTS, ALBUMS, ARTISTS }
enum class SearchSource(val label: String) {
    ALL("Semua"),
    YOUTUBE("YT Music"),
    SPOTIFY("Spotify"),
}
enum class LyricsTranslateLang { OFF, ID, EN }

@Serializable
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

@Serializable
enum class PlaybackMoodPreset(val label: String, val rate: Float, val pitchShift: Boolean) {
    ULTRA_SLOWED("Ultra Slowed", 0.78f, true),
    SLOWED("Slowed", 0.87f, true),
    NORMAL("Normal", 1.0f, false),
    SPED_UP("Sped Up", 1.15f, true),
    NIGHTCORE("Nightcore", 1.24f, true),
}

@Serializable
enum class AudioToneFilterMode(val label: String) {
    OFF("Off"),
    LOFI("Lo-Fi"),
    UNDERWATER("Underwater"),
}

@Serializable
enum class AudioEffectTemplate(
    val label: String,
    val subtitle: String,
    val badge: String,
    val eqPreset: AudioEQPreset,
    val bandsDb: List<Float>,
    val playbackRate: Float,
    val pitchShift: Boolean,
    val spatial8D: Boolean,
    val reverbWet: Float,
    val toneFilter: AudioToneFilterMode,
) {
    ORIGINAL(
        "Original", "Suara murni studio tanpa efek tambahan", "Pure",
        AudioEQPreset.FLAT, listOf(0f, 0f, 0f, 0f, 0f), 1.0f, false, false, 0f, AudioToneFilterMode.OFF,
    ),
    SPATIAL_8D(
        "8D Audio", "Audio berputar 360° kiri–kanan + ruang luas", "360°",
        AudioEQPreset.HEADPHONE_IEM, listOf(3.0f, 1.5f, 0.5f, 2.5f, 3.5f), 1.0f, false, true, 0.28f, AudioToneFilterMode.OFF,
    ),
    SLOWED_REVERB(
        "Slowed + Reverb", "Tempo melambat + gema aula yang dalam", "Viral",
        AudioEQPreset.LATE_NIGHT, listOf(4.2f, 2.2f, -1.0f, 0.5f, -1.5f), 0.85f, true, false, 0.44f, AudioToneFilterMode.OFF,
    ),
    ULTRA_SLOWED(
        "Ultra Slowed", "Tempo super lambat, bass tebal & atmosfer gelap", "Deep",
        AudioEQPreset.BASS_BOOST, listOf(6.0f, 3.5f, -1.5f, 0.0f, -2.5f), 0.76f, true, false, 0.52f, AudioToneFilterMode.OFF,
    ),
    SPED_UP(
        "Sped Up", "Lebih cepat & energik ala TikTok edit", "TikTok",
        AudioEQPreset.PHONK_CLUB, listOf(3.5f, 1.5f, 1.0f, 2.5f, 3.0f), 1.15f, true, false, 0.08f, AudioToneFilterMode.OFF,
    ),
    NIGHTCORE(
        "Nightcore", "Tempo kencang, pitch cerah & treble berkilau", "1.24x",
        AudioEQPreset.HEADPHONE_IEM, listOf(2.5f, 1.0f, 1.5f, 3.5f, 4.5f), 1.24f, true, false, 0.12f, AudioToneFilterMode.OFF,
    ),
    BASS_BOOST(
        "Bass Boost", "Sub-bass berdentum kencang tetap rapi", "Sub+",
        AudioEQPreset.BASS_BOOST, listOf(8.0f, 5.0f, 0.0f, 1.0f, 2.0f), 1.0f, false, false, 0.0f, AudioToneFilterMode.OFF,
    ),
    PHONK_CLUB(
        "Phonk / Club", "Punchy bass & hi-hat tajam ala sound system", "Club",
        AudioEQPreset.PHONK_CLUB, listOf(8.5f, 5.5f, -1.5f, 3.0f, 5.0f), 1.0f, false, false, 0.16f, AudioToneFilterMode.OFF,
    ),
    CONCERT_HALL(
        "Concert Hall", "Gema panggung live konser megah & lebar", "Live",
        AudioEQPreset.ACOUSTIC, listOf(2.5f, 1.0f, 1.5f, 3.0f, 2.5f), 1.0f, false, false, 0.50f, AudioToneFilterMode.OFF,
    ),
    LOFI_NOSTALGIA(
        "Lo-Fi Nostalgia", "Hangat, vintage radio & tenang untuk fokus", "Warm",
        AudioEQPreset.LATE_NIGHT, listOf(3.0f, 2.5f, -0.5f, -3.5f, -6.5f), 0.94f, true, false, 0.24f, AudioToneFilterMode.LOFI,
    ),
    UNDERWATER(
        "Underwater", "Teredam lembut seolah mendengar dari dalam air", "Muffled",
        AudioEQPreset.LATE_NIGHT, listOf(5.0f, 1.5f, -5.0f, -8.5f, -10.0f), 0.92f, true, false, 0.36f, AudioToneFilterMode.UNDERWATER,
    ),
    VOCAL_STUDIO(
        "Vokal Studio", "Vokal sangat jernih di depan untuk karaoke", "Clear",
        AudioEQPreset.VOCAL_CLARITY, listOf(-1.5f, 1.5f, 5.0f, 4.0f, 1.5f), 1.0f, false, false, 0.10f, AudioToneFilterMode.OFF,
    ),
}

enum class PosterAspect(val label: String, val width: Int, val height: Int) {
    STORY_9X16("9:16", 1080, 1920),
    FEED_4X5("4:5", 1080, 1350),
    SQUARE_1X1("1:1", 1080, 1080),
}

enum class PosterCardTheme(
    val label: String,
    val primaryHex: String,
    val secondaryHex: String,
) {
    AUTO("Auto Cover", "#4B3B3A", "#2C2327"),
    MOCHA("Mocha", "#584440", "#382927"),
    OBSIDIAN("Obsidian", "#23252C", "#121318"),
    MIDNIGHT("Midnight", "#27334F", "#151D33"),
    FOREST("Forest", "#263B32", "#14221C"),
    VELVET("Velvet", "#462B47", "#251629"),
}

enum class PosterTemplate(val label: String, val badge: String) {
    DEPTH_COLLAGE("3D Depth AI", "Viral 1–5"),
    AUVALYS_CARD("Auvalys Card", "Viral TT"),
    AURORA_FLOAT("Aurora 3D", "3D Wave"),
    FOTOLIVE("Fotolive", "Depth"),
    LYRIC_CINEMA("Lyric Cinema", "Lirik"),
    VINYL("Vinyl", "Piringan"),
    CD_JEWEL("CD Y2K", "2000s"),
    CASSETTE("Cassette", "90s Tape"),
    POLAROID("Polaroid", "Retro"),
    MAGAZINE("Magazine", "Editorial"),
    RECEIPT("Struk", "Receiptify"),
    LOCKSCREEN("Lockscreen", "Glass"),
    NEON("Neon Aura", "Glow"),
}

enum class DepthLayoutPreset(val label: String) {
    VIRAL_3D("Viral 3D"),
    DIAGONAL("Diagonal"),
    CROWN_ARC("Crown Arc"),
    DUAL_SIDE("Sisi Kiri-Kanan"),
}

data class DepthPosterCardItem(
    val id: String,
    val track: Track,
    val x: Float,          // normalized 0.06..0.94
    val y: Float,          // normalized 0.08..0.94
    val scale: Float = 1.0f,
    val rotateZ: Float = 0f,
    val tiltX: Float = 7f,
    val tiltY: Float = 0f,
    val progress: Float = 0.44f,
    val liked: Boolean = true,
)

data class DepthEmojiSticker(
    val id: String,
    val emoji: String,
    val x: Float,
    val y: Float,
    val scale: Float = 1.0f,
    val rotation: Float = 0f,
    val inFrontOfSubject: Boolean = true,
)

data class DepthPosterScene(
    val layoutPreset: DepthLayoutPreset = DepthLayoutPreset.CROWN_ARC,
    val cards: List<DepthPosterCardItem> = emptyList(),
    val stickers: List<DepthEmojiSticker> = emptyList(),
    val cardTheme: PosterCardTheme = PosterCardTheme.AUTO,
    val bgBlur: Float = 0f,
    val liquidIntensity: Float = 0.84f,
    val glintStrength: Float = 0.92f,
    val subjectShadow: Float = 0.86f,
    val depthCutoutEnabled: Boolean = true,
) {
    companion object {
        /**
         * Exact 1:1 port of iOS `DepthCardItem.buildDefaults`:
         * Balanced 1–5 card 3D compositions keeping generous TOP-CENTER breathing room
         * for the glossy transparent+fog Aurora app icon watermark!
         */
        fun defaultCardsForTracks(
            tracks: List<Track>,
            preset: DepthLayoutPreset = DepthLayoutPreset.CROWN_ARC,
        ): List<DepthPosterCardItem> {
            val limited = tracks.take(5)
            val n = limited.size
            if (n == 0) return emptyList()

            data class Slot(val x: Float, val y: Float, val scale: Float, val tx: Float, val ty: Float, val rz: Float)

            val slots: List<Slot> = when (preset) {
                DepthLayoutPreset.VIRAL_3D -> when (n) {
                    1 -> listOf(Slot(0.50f, 0.48f, 1.12f, 4f, -10f, -4f))
                    2 -> listOf(
                        Slot(0.24f, 0.38f, 0.98f, 5f, 16f, -7.5f),
                        Slot(0.76f, 0.36f, 0.98f, 4f, -16f, 7f),
                    )
                    3 -> listOf(
                        Slot(0.23f, 0.37f, 0.94f, 4f, 16f, -7f),
                        Slot(0.77f, 0.34f, 0.96f, 5f, -16f, 6.5f),
                        Slot(0.24f, 0.75f, 0.92f, -4f, 14f, -8.5f),
                    )
                    4 -> listOf(
                        Slot(0.23f, 0.34f, 0.90f, 5f, 16f, -7.5f),
                        Slot(0.77f, 0.32f, 0.90f, 5f, -16f, 7f),
                        Slot(0.22f, 0.73f, 0.88f, -4f, 15f, -6.5f),
                        Slot(0.78f, 0.72f, 0.88f, -4f, -15f, 6.5f),
                    )
                    else -> listOf(
                        Slot(0.50f, 0.27f, 0.78f, 8f, 0f, 0f),
                        Slot(0.20f, 0.42f, 0.84f, 4f, 18f, -8.5f),
                        Slot(0.80f, 0.40f, 0.84f, 4f, -18f, 8f),
                        Slot(0.21f, 0.76f, 0.84f, -4f, 16f, -7f),
                        Slot(0.79f, 0.75f, 0.84f, -4f, -16f, 7f),
                    )
                }

                DepthLayoutPreset.DIAGONAL -> when (n) {
                    1 -> listOf(Slot(0.50f, 0.48f, 1.10f, 6f, 12f, -6f))
                    2 -> listOf(
                        Slot(0.27f, 0.34f, 0.96f, 6f, 15f, -9f),
                        Slot(0.73f, 0.68f, 0.96f, -5f, -15f, 8f),
                    )
                    3 -> listOf(
                        Slot(0.24f, 0.30f, 0.90f, 6f, 16f, -10f),
                        Slot(0.76f, 0.50f, 0.92f, 2f, -16f, 8f),
                        Slot(0.25f, 0.76f, 0.90f, -6f, 15f, -8f),
                    )
                    4 -> listOf(
                        Slot(0.23f, 0.28f, 0.86f, 6f, 17f, -11f),
                        Slot(0.76f, 0.41f, 0.86f, 4f, -17f, 9f),
                        Slot(0.24f, 0.63f, 0.86f, -3f, 16f, -9f),
                        Slot(0.77f, 0.78f, 0.85f, -6f, -16f, 10f),
                    )
                    else -> listOf(
                        Slot(0.22f, 0.27f, 0.78f, 7f, 17f, -11f),
                        Slot(0.77f, 0.35f, 0.80f, 5f, -17f, 9f),
                        Slot(0.22f, 0.53f, 0.80f, 0f, 16f, -7f),
                        Slot(0.78f, 0.64f, 0.80f, -3f, -16f, 8f),
                        Slot(0.26f, 0.82f, 0.78f, -6f, 15f, -10f),
                    )
                }

                DepthLayoutPreset.CROWN_ARC -> when (n) {
                    1 -> listOf(Slot(0.50f, 0.36f, 1.06f, 8f, 0f, 0f))
                    2 -> listOf(
                        Slot(0.25f, 0.36f, 0.96f, 6f, 16f, -11f),
                        Slot(0.75f, 0.36f, 0.96f, 6f, -16f, 11f),
                    )
                    3 -> listOf(
                        Slot(0.235f, 0.63f, 0.92f, 4f, 18f, -11f),
                        Slot(0.50f, 0.35f, 0.94f, 7f, 0f, 0f),
                        Slot(0.765f, 0.64f, 0.92f, 4f, -18f, 11f),
                    )
                    4 -> listOf(
                        Slot(0.22f, 0.52f, 0.82f, 4f, 19f, -14f),
                        Slot(0.37f, 0.31f, 0.82f, 7f, 10f, -6f),
                        Slot(0.63f, 0.31f, 0.82f, 7f, -10f, 6f),
                        Slot(0.78f, 0.52f, 0.82f, 4f, -19f, 14f),
                    )
                    else -> listOf(
                        Slot(0.215f, 0.57f, 0.76f, 3f, 20f, -15f),
                        Slot(0.31f, 0.34f, 0.78f, 6f, 12f, -9f),
                        Slot(0.50f, 0.28f, 0.78f, 8f, 0f, 0f),
                        Slot(0.69f, 0.34f, 0.78f, 6f, -12f, 9f),
                        Slot(0.785f, 0.57f, 0.76f, 3f, -20f, 15f),
                    )
                }

                DepthLayoutPreset.DUAL_SIDE -> when (n) {
                    1 -> listOf(Slot(0.73f, 0.48f, 1.04f, 4f, -16f, 6f))
                    2 -> listOf(
                        Slot(0.22f, 0.50f, 0.98f, 2f, 18f, -6f),
                        Slot(0.78f, 0.50f, 0.98f, 2f, -18f, 6f),
                    )
                    3 -> listOf(
                        Slot(0.21f, 0.36f, 0.90f, 4f, 18f, -6f),
                        Slot(0.21f, 0.72f, 0.90f, -4f, 17f, -4f),
                        Slot(0.79f, 0.52f, 0.94f, 2f, -18f, 6f),
                    )
                    4 -> listOf(
                        Slot(0.21f, 0.35f, 0.86f, 4f, 18f, -5f),
                        Slot(0.21f, 0.72f, 0.86f, -4f, 17f, -4f),
                        Slot(0.79f, 0.35f, 0.86f, 4f, -18f, 5f),
                        Slot(0.79f, 0.72f, 0.86f, -4f, -17f, 4f),
                    )
                    else -> listOf(
                        Slot(0.20f, 0.30f, 0.78f, 5f, 18f, -6f),
                        Slot(0.20f, 0.57f, 0.78f, 0f, 18f, -4f),
                        Slot(0.20f, 0.83f, 0.76f, -5f, 17f, -5f),
                        Slot(0.80f, 0.39f, 0.84f, 4f, -18f, 6f),
                        Slot(0.80f, 0.72f, 0.84f, -4f, -18f, 5f),
                    )
                }
            }

            return limited.mapIndexed { idx, track ->
                val s = slots[idx.coerceAtMost(slots.lastIndex)]
                DepthPosterCardItem(
                    id = "${track.id}_$idx",
                    track = track,
                    x = s.x,
                    y = s.y,
                    scale = s.scale,
                    rotateZ = s.rz,
                    tiltX = s.tx,
                    tiltY = s.ty,
                    progress = (0.28f + ((idx * 17) % 45) / 100f).coerceIn(0.18f, 0.82f),
                    liked = idx % 2 == 1,
                )
            }
        }
    }
}

@Serializable
data class LiquidGlassConfig(
    val refraction: Float = 13f,
    val chromatic: Float = 6f,
    val bezelWidth: Float = 20f,
    val barBlur: Float = 7f,
    val tintOpacity: Float = 38f,
    val saturation: Float = 220f,
    val loupePop: Float = 1.08f,
    val jelly: Float = 0.82f,
    val alwaysShowLens: Boolean = false,
    val overLight: Boolean = false,
    val labels: List<String> = listOf("Beranda", "Cari", "Pustaka", "Kamu"),
)

enum class ListenMode(val label: String) {
    INTERNET("Internet"),
    LAN("Wi-Fi LAN"),
}

data class ListenRoomState(
    val isActive: Boolean = false,
    val isHost: Boolean = false,
    val mode: ListenMode = ListenMode.INTERNET,
    val roomCode: String = "",
    val hostAddress: String = "",
    val shareUrl: String = "",
    val deepLinkUrl: String = "",
    val peersCount: Int = 0,
    val clockOffsetMs: Long = 0L,
    val lastDriftMs: Long = 0L,
    val statusMessage: String = "Buat ruang atau masukkan kode AUR-XXXX untuk dengar bareng lintas Android, iOS & Windows.",
)

data class BatchDownloadState(
    val playlistId: String,
    val total: Int,
    val completed: Int,
    val failed: Int = 0,
)

fun formatDuration(seconds: Double): String {
    if (!seconds.isFinite() || seconds <= 0.0) return "0:00"
    val total = seconds.toLong()
    val mins = total / 60
    val secs = total % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
