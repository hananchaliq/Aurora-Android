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

enum class AudioToneFilterMode(val label: String) {
    OFF("Off"),
    LOFI("Lo-Fi"),
    UNDERWATER("Underwater"),
}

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
    LOCKSCREEN("Lockscreen 26", "iOS 26"),
    NEON("Neon Aura", "Glow"),
}

enum class DepthLayoutPreset(val label: String) {
    VIRAL_3D("Viral 3D"),
    DIAGONAL("Diagonal"),
    CROWN_ARC("Crown Arc"),
    DUAL_SIDE("Dual Side"),
}

data class DepthPosterCardItem(
    val id: String,
    val track: Track,
    val x: Float,          // normalized 0.14..0.86
    val y: Float,          // normalized 0.14..0.86
    val scale: Float = 1.0f,
    val rotateZ: Float = 0f,
    val tiltX: Float = 10f,
    val tiltY: Float = -14f,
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
    val layoutPreset: DepthLayoutPreset = DepthLayoutPreset.VIRAL_3D,
    val cards: List<DepthPosterCardItem> = emptyList(),
    val stickers: List<DepthEmojiSticker> = emptyList(),
    val liquidIntensity: Float = 0.85f,
    val glintStrength: Float = 0.90f,
    val subjectShadow: Float = 0.78f,
    val depthCutoutEnabled: Boolean = true,
    val showWatermark: Boolean = true,
) {
    companion object {
        fun defaultCardsForTracks(
            tracks: List<Track>,
            preset: DepthLayoutPreset = DepthLayoutPreset.VIRAL_3D,
        ): List<DepthPosterCardItem> {
            val limited = tracks.take(5)
            val n = limited.size
            if (n == 0) return emptyList()

            data class Slot(val x: Float, val y: Float, val scale: Float, val rz: Float, val tx: Float, val ty: Float)

            val slots: List<Slot> = when (preset) {
                DepthLayoutPreset.VIRAL_3D -> when (n) {
                    1 -> listOf(Slot(0.50f, 0.34f, 1.18f, -4f, 10f, 14f))
                    2 -> listOf(
                        Slot(0.27f, 0.32f, 1.04f, -6f, 10f, 18f),
                        Slot(0.73f, 0.64f, 1.04f, 6f, 10f, -18f),
                    )
                    3 -> listOf(
                        Slot(0.25f, 0.28f, 0.96f, -5f, 10f, 18f),
                        Slot(0.75f, 0.25f, 0.96f, 5f, 10f, -18f),
                        Slot(0.50f, 0.70f, 0.98f, -2f, 12f, 10f),
                    )
                    4 -> listOf(
                        Slot(0.25f, 0.30f, 0.92f, -4f, 10f, 18f),
                        Slot(0.76f, 0.27f, 0.92f, 5f, 10f, -18f),
                        Slot(0.24f, 0.66f, 0.92f, 4f, -10f, 16f),
                        Slot(0.77f, 0.64f, 0.92f, -4f, -10f, -16f),
                    )
                    else -> listOf(
                        Slot(0.23f, 0.25f, 0.84f, -5f, 10f, 18f),
                        Slot(0.77f, 0.23f, 0.84f, 5f, 10f, -18f),
                        Slot(0.50f, 0.19f, 0.80f, 0f, 12f, 0f),
                        Slot(0.24f, 0.66f, 0.84f, 4f, -10f, 16f),
                        Slot(0.76f, 0.65f, 0.84f, -4f, -10f, -16f),
                    )
                }

                DepthLayoutPreset.DIAGONAL -> limited.indices.map { i ->
                    val frac = if (n == 1) 0.5f else i.toFloat() / (n - 1).toFloat()
                    Slot(
                        x = 0.24f + frac * 0.52f,
                        y = 0.23f + frac * 0.50f,
                        scale = (1.08f - n * 0.05f).coerceIn(0.80f, 1.08f),
                        rz = -7f + frac * 14f,
                        tx = 9f,
                        ty = 16f - frac * 32f,
                    )
                }

                DepthLayoutPreset.CROWN_ARC -> limited.indices.map { i ->
                    val frac = if (n == 1) 0.5f else i.toFloat() / (n - 1).toFloat()
                    val centered = (frac - 0.5f) * 2f // -1..1
                    Slot(
                        x = 0.50f + centered * 0.30f,
                        y = 0.22f + centered * centered * 0.24f,
                        scale = (1.02f - n * 0.04f).coerceIn(0.78f, 1.02f),
                        rz = centered * 11f,
                        tx = 11f,
                        ty = -centered * 20f,
                    )
                }

                DepthLayoutPreset.DUAL_SIDE -> limited.indices.map { i ->
                    val isLeft = i % 2 == 0
                    val row = i / 2
                    val rows = (n + 1) / 2
                    val yFrac = if (rows <= 1) 0.45f else 0.24f + (row.toFloat() / (rows - 1).toFloat()) * 0.46f
                    Slot(
                        x = if (isLeft) 0.24f else 0.76f,
                        y = yFrac,
                        scale = (1.02f - n * 0.04f).coerceIn(0.80f, 1.02f),
                        rz = if (isLeft) -4f else 4f,
                        tx = 9f,
                        ty = if (isLeft) 18f else -18f,
                    )
                }
            }

            return limited.mapIndexed { idx, track ->
                val s = slots[idx]
                DepthPosterCardItem(
                    id = "${track.id}_$idx",
                    track = track,
                    x = s.x,
                    y = s.y,
                    scale = s.scale,
                    rotateZ = s.rz,
                    tiltX = s.tx,
                    tiltY = s.ty,
                    progress = (0.28f + idx * 0.14f).coerceIn(0.18f, 0.82f),
                    liked = idx % 2 == 0,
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
