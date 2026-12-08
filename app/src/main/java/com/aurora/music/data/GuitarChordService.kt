package com.aurora.music.data

import com.aurora.music.model.LyricLine
import com.aurora.music.model.Track
import com.aurora.music.model.TrackLyrics

data class GuitarChordDiagram(
    val symbol: String,
    val frets: List<Int>, // 6 strings Low E -> High E (-1 = muted, 0 = open, 1+ = fret)
    val baseFret: Int = 1,
)

data class ChordedLyricSegment(
    val id: Int,
    val chord: String?,
    val words: String,
)

data class ChordedLyricLine(
    val id: Int,
    val timeSeconds: Double?,
    val segments: List<ChordedLyricSegment>,
)

data class SongChordChart(
    val detectedKey: String,
    val isMinorKey: Boolean,
    val progression: List<String>,
    val lines: List<ChordedLyricLine>,
)

data class EasyChordSetting(val capo: Int, val transpose: Int)

object GuitarChordService {
    private val sharpScale = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val flatToSharp = mapOf(
        "Db" to "C#", "Eb" to "D#", "Gb" to "F#", "Ab" to "G#",
        "Bb" to "A#", "Cb" to "B", "Fb" to "E", "E#" to "F", "B#" to "C"
    )

    private val shapes: Map<String, Pair<List<Int>, Int>> = mapOf(
        "C" to (listOf(-1, 3, 2, 0, 1, 0) to 1),
        "C#" to (listOf(-1, 4, 6, 6, 6, 4) to 4),
        "D" to (listOf(-1, -1, 0, 2, 3, 2) to 1),
        "D#" to (listOf(-1, 6, 8, 8, 8, 6) to 6),
        "E" to (listOf(0, 2, 2, 1, 0, 0) to 1),
        "F" to (listOf(1, 3, 3, 2, 1, 1) to 1),
        "F#" to (listOf(2, 4, 4, 3, 2, 2) to 2),
        "G" to (listOf(3, 2, 0, 0, 0, 3) to 1),
        "G#" to (listOf(4, 6, 6, 5, 4, 4) to 4),
        "A" to (listOf(-1, 0, 2, 2, 2, 0) to 1),
        "A#" to (listOf(-1, 1, 3, 3, 3, 1) to 1),
        "B" to (listOf(-1, 2, 4, 4, 4, 2) to 2),
        "Cm" to (listOf(-1, 3, 5, 5, 4, 3) to 3),
        "C#m" to (listOf(-1, 4, 6, 6, 5, 4) to 4),
        "Dm" to (listOf(-1, -1, 0, 2, 3, 1) to 1),
        "D#m" to (listOf(-1, 6, 8, 8, 7, 6) to 6),
        "Em" to (listOf(0, 2, 2, 0, 0, 0) to 1),
        "Fm" to (listOf(1, 3, 3, 1, 1, 1) to 1),
        "F#m" to (listOf(2, 4, 4, 2, 2, 2) to 2),
        "Gm" to (listOf(3, 5, 5, 3, 3, 3) to 3),
        "G#m" to (listOf(4, 6, 6, 4, 4, 4) to 4),
        "Am" to (listOf(-1, 0, 2, 2, 1, 0) to 1),
        "A#m" to (listOf(-1, 1, 3, 3, 2, 1) to 1),
        "Bm" to (listOf(-1, 2, 4, 4, 3, 2) to 2),
        "E7" to (listOf(0, 2, 0, 1, 0, 0) to 1),
        "G7" to (listOf(3, 2, 0, 0, 0, 1) to 1),
        "A7" to (listOf(-1, 0, 2, 0, 2, 0) to 1),
        "Am7" to (listOf(-1, 0, 2, 0, 1, 0) to 1),
        "Em7" to (listOf(0, 2, 2, 0, 3, 0) to 1),
    )

    private fun transposeRoot(token: String, semitones: Int): String {
        if (token.isEmpty()) return token
        var root = token[0].uppercaseChar().toString()
        var suffixStart = 1
        if (token.length > 1 && (token[1] == '#' || token[1] == 'b')) {
            root += token[1]
            suffixStart = 2
        }
        val normalized = flatToSharp[root] ?: root
        val idx = sharpScale.indexOf(normalized)
        if (idx < 0) return token
        val shifted = (((idx + semitones) % 12) + 12) % 12
        return sharpScale[shifted] + token.substring(suffixStart)
    }

    fun transposeChord(chord: String, semitones: Int): String {
        val trimmed = chord.trim()
        if (trimmed.isEmpty() || semitones == 0) return trimmed
        if (trimmed.contains('/')) {
            val parts = trimmed.split('/')
            return "${transposeRoot(parts[0], semitones)}/${transposeRoot(parts.getOrElse(1) { "" }, semitones)}"
        }
        return transposeRoot(trimmed, semitones)
    }

    fun recommendedEasySetting(key: String, isMinor: Boolean): EasyChordSetting {
        val clean = key.replace("m", "")
        val normalized = flatToSharp[clean] ?: clean
        val keyIdx = sharpScale.indexOf(normalized)
        if (keyIdx < 0) return EasyChordSetting(0, 0)
        val targetC = if (isMinor) 9 else 0
        val capoForC = (((keyIdx - targetC) % 12) + 12) % 12
        if (capoForC <= 7) return EasyChordSetting(capoForC, 0)
        val targetG = if (isMinor) 4 else 7
        val capoForG = (((keyIdx - targetG) % 12) + 12) % 12
        if (capoForG <= 7) return EasyChordSetting(capoForG, 0)
        return EasyChordSetting(0, targetC - keyIdx)
    }

    fun getChordDiagram(rawSymbol: String): GuitarChordDiagram {
        val base = rawSymbol.substringBefore('/').trim()
        if (base.isEmpty()) return GuitarChordDiagram("C", listOf(-1, 3, 2, 0, 1, 0), 1)
        var root = base[0].uppercaseChar().toString()
        var suffixStart = 1
        if (base.length > 1 && (base[1] == '#' || base[1] == 'b')) {
            root += base[1]
            suffixStart = 2
        }
        val normalized = (flatToSharp[root] ?: root) + base.substring(suffixStart)
        val direct = shapes[normalized]
        if (direct != null) return GuitarChordDiagram(rawSymbol, direct.first, direct.second)
        val simplified = normalized.replace(Regex("maj7|add9|sus4|7"), "")
        val fallback = shapes[simplified]
        if (fallback != null) return GuitarChordDiagram(rawSymbol, fallback.first, fallback.second)
        return GuitarChordDiagram(rawSymbol, listOf(-1, 3, 2, 0, 1, 0), 1)
    }

    private fun stableHash(text: String): Long {
        var h = 2166136261L
        for (ch in text) {
            h = (h xor ch.code.toLong()) * 16777619L
            h = h and 0xFFFFFFFFL
        }
        return h
    }

    fun generateChordChart(track: Track, lyrics: TrackLyrics?): SongChordChart {
        val hash = stableHash("${track.title.lowercase()}|${track.artist.lowercase()}")
        val lower = track.title.lowercase()
        val isMinor = lower.contains("sad") || lower.contains("slowed") ||
            lower.contains("galau") || lower.contains("alone") || (hash % 3L == 0L)

        val majorKeys = listOf("C", "G", "D", "A", "E", "F", "Bb", "Eb")
        val minorKeys = listOf("Am", "Em", "Dm", "Bm", "F#m", "Cm", "Gm")
        val detectedKey = if (isMinor) minorKeys[(hash % minorKeys.size).toInt()]
        else majorKeys[(hash % majorKeys.size).toInt()]

        val rootNote = detectedKey.replace("m", "")
        val rootOffset = sharpScale.indexOf(flatToSharp[rootNote] ?: rootNote).coerceAtLeast(0)

        val majorTemplates = listOf(
            listOf("C", "G", "Am", "F"),
            listOf("C", "Am", "F", "G"),
            listOf("F", "G", "Em", "Am"),
            listOf("C", "G/B", "Am", "F", "C", "G", "F", "G"),
        )
        val minorTemplates = listOf(
            listOf("Am", "F", "C", "G"),
            listOf("Am", "G", "F", "E7"),
            listOf("Am", "Dm", "G", "C", "F", "Dm", "E7", "Am"),
            listOf("Am", "Em", "F", "C", "Dm", "Am", "F", "G"),
        )

        val template = if (isMinor) minorTemplates[((hash / 7L) % minorTemplates.size).toInt()]
        else majorTemplates[((hash / 7L) % majorTemplates.size).toInt()]

        val delta = if (isMinor) rootOffset - 9 else rootOffset
        val progression = template.map { transposeChord(it, delta) }

        val sourceLines: List<LyricLine> = if (lyrics != null && lyrics.lines.isNotEmpty()) {
            lyrics.lines
        } else {
            listOf(
                LyricLine(0, 0.0, "[Intro] Mainkan progresi utama"),
                LyricLine(1, 12.0, "[Verse] Strumming lembut D - D U - U D U"),
                LyricLine(2, 28.0, "[Chorus] Progresi reff utama"),
                LyricLine(3, 48.0, "[Outro] Akhiri di nada dasar $detectedKey"),
            )
        }

        var cursor = 0
        val lines = sourceLines.map { line ->
            val trimmed = line.text.trim()
            if (trimmed.isEmpty() || trimmed == "•••") {
                val c = progression[cursor++ % progression.size]
                ChordedLyricLine(line.id, line.timeSeconds, listOf(ChordedLyricSegment(0, c, "♪ (Instrumental)")))
            } else {
                val words = trimmed.split(Regex("\\s+"))
                if (words.size <= 4) {
                    val c = progression[cursor++ % progression.size]
                    ChordedLyricLine(line.id, line.timeSeconds, listOf(ChordedLyricSegment(0, c, trimmed)))
                } else {
                    val mid = words.size / 2
                    val c1 = progression[cursor++ % progression.size]
                    val c2 = progression[cursor++ % progression.size]
                    ChordedLyricLine(
                        line.id,
                        line.timeSeconds,
                        listOf(
                            ChordedLyricSegment(0, c1, words.take(mid).joinToString(" ") + " "),
                            ChordedLyricSegment(1, c2, words.drop(mid).joinToString(" ")),
                        ),
                    )
                }
            }
        }

        return SongChordChart(
            detectedKey = detectedKey,
            isMinorKey = isMinor,
            progression = progression.distinct().sorted(),
            lines = lines,
        )
    }
}
