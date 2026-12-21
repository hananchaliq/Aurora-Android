package com.aurora.music.data

import com.aurora.music.model.LyricLine
import com.aurora.music.model.LyricWord
import com.aurora.music.model.TrackLyrics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object LrcParser {
    // Supports [mm:ss.xx], [mm:ss.xxx], and [mm:ss:cc] colon fraction timestamps
    private val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val offsetHeaderRegex = Regex("\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)
    // Enhanced LRC inline word timestamps: <mm:ss.xx> or <mm:ss:cc>
    private val elrcWordRegex = Regex("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>")

    private fun parseTimestampSeconds(minStr: String, secStr: String, fracRaw: String): Double {
        val mins = minStr.toIntOrNull() ?: 0
        val secs = secStr.toIntOrNull() ?: 0
        val frac = if (fracRaw.isEmpty()) 0.0 else {
            val v = fracRaw.toDoubleOrNull() ?: 0.0
            v / 10.0.pow(fracRaw.length.toDouble())
        }
        return mins * 60.0 + secs + frac
    }

    private fun parseEnhancedWords(rawContent: String, offsetSec: Double): Pair<String, List<LyricWord>> {
        val matches = elrcWordRegex.findAll(rawContent).toList()
        if (matches.isEmpty()) {
            return rawContent.trim() to emptyList()
        }
        val words = mutableListOf<LyricWord>()
        val cleanBuilder = StringBuilder()

        val prefix = rawContent.substring(0, matches.first().range.first)
        if (prefix.isNotBlank()) {
            cleanBuilder.append(prefix.trimStart())
        }

        matches.forEachIndexed { idx, m ->
            val t = (parseTimestampSeconds(m.groupValues[1], m.groupValues[2], m.groupValues[3]) - offsetSec)
                .coerceAtLeast(0.0)
            val segStart = m.range.last + 1
            val segEnd = if (idx + 1 < matches.size) matches[idx + 1].range.first else rawContent.length
            val segText = rawContent.substring(segStart, segEnd)
            if (segText.isNotEmpty()) {
                // Preserve exact original spacing so syllable-level ELRC (<00:05.00>Hel<00:05.20>lo -> "Hello")
                // and word-level ELRC (<00:05.00>Hello <00:05.50>world -> "Hello world") both render identically!
                val normalizedSeg = segText.replace(Regex("\\s{2,}"), " ")
                val displaySeg = when {
                    idx == 0 && idx == matches.lastIndex -> normalizedSeg.trim()
                    idx == 0 -> normalizedSeg.trimStart()
                    idx == matches.lastIndex -> normalizedSeg.trimEnd()
                    else -> normalizedSeg
                }
                if (displaySeg.isNotEmpty()) {
                    words.add(LyricWord(timeSeconds = t, text = displaySeg))
                    cleanBuilder.append(displaySeg)
                }
            }
        }
        val cleanText = cleanBuilder.toString().replace(Regex("\\s{2,}"), " ").trim()
        return cleanText to words
    }

    fun parseLRC(raw: String): List<LyricLine> {
        var offsetSeconds = 0.0
        for (rawLine in raw.lines()) {
            val m = offsetHeaderRegex.find(rawLine.trim())
            if (m != null) {
                val ms = m.groupValues[1].toLongOrNull() ?: 0L
                offsetSeconds = ms / 1000.0
                break
            }
        }

        data class RawEntry(val time: Double, val text: String, val words: List<LyricWord>)
        val entries = mutableListOf<RawEntry>()

        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = timeRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val contentAfterTags = line.replace(timeRegex, "")
            val (cleanText, elrcWords) = parseEnhancedWords(contentAfterTags, offsetSeconds)
            val firstMatch = matches.first()
            val baseAdjustedTime = (parseTimestampSeconds(
                firstMatch.groupValues[1],
                firstMatch.groupValues[2],
                firstMatch.groupValues[3],
            ) - offsetSeconds).coerceAtLeast(0.0)
            for (m in matches) {
                val rawTime = parseTimestampSeconds(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                val adjustedTime = (rawTime - offsetSeconds).coerceAtLeast(0.0)
                val delta = adjustedTime - baseAdjustedTime
                val shiftedWords = if (elrcWords.isNotEmpty() && abs(delta) > 0.001) {
                    elrcWords.map { w -> w.copy(timeSeconds = (w.timeSeconds + delta).coerceAtLeast(0.0)) }
                } else {
                    elrcWords
                }
                entries.add(RawEntry(adjustedTime, cleanText, shiftedWords))
            }
        }

        entries.sortBy { it.time }

        // Only emit instrumental breather "•••" for blank timestamps if NOT trailing AND gap to next line >= 5.0s
        val filtered = mutableListOf<RawEntry>()
        for (i in entries.indices) {
            val item = entries[i]
            if (item.text.isNotEmpty()) {
                filtered.add(item)
            } else {
                val nextNonBlank = entries.drop(i + 1).firstOrNull { it.text.isNotEmpty() }
                if (nextNonBlank != null && (nextNonBlank.time - item.time) >= 5.0) {
                    if (filtered.lastOrNull()?.text != "•••") {
                        filtered.add(item.copy(text = "•••", words = emptyList()))
                    }
                }
            }
        }

        return filtered.mapIndexed { idx, entry ->
            LyricLine(
                id = idx,
                timeSeconds = entry.time,
                text = entry.text,
                words = entry.words,
            )
        }
    }

    /**
     * Scales synced LRC timestamps proportionally ONLY when playing confirmed slowed / sped-up
     * uploads whose duration differs substantially (>12%) from the original LRCLIB studio track.
     */
    fun scaleSyncedLines(
        lines: List<LyricLine>,
        originalDuration: Double,
        targetDuration: Double,
    ): List<LyricLine> {
        if (lines.isEmpty() || originalDuration <= 20.0 || targetDuration <= 20.0) return lines
        val ratio = targetDuration / originalDuration
        if (abs(ratio - 1.0) < 0.12 || ratio < 0.55 || ratio > 1.85) return lines
        return lines.map { line ->
            val t = line.timeSeconds
            val scaledWords = line.words.map { w -> w.copy(timeSeconds = w.timeSeconds * ratio) }
            if (t != null) line.copy(timeSeconds = t * ratio, words = scaledWords) else line
        }
    }

    /**
     * Strict Aurora policy: NEVER fabricate fake linear timestamps for unsynced plain lyrics.
     * Only scales timestamps when [allowSpeedScale] is explicitly true (confirmed slowed/sped-up upload).
     */
    fun buildTrackLyrics(
        syncedLrc: String?,
        plainLyrics: String?,
        source: String,
        targetDuration: Double = 0.0,
        lrcDuration: Double = 0.0,
        allowSpeedScale: Boolean = false,
    ): TrackLyrics? {
        if (syncedLrc.isNullOrBlank()) return null
        val parsed = parseLRC(syncedLrc)
        if (parsed.size < 4) return null
        val adjusted = if (allowSpeedScale) {
            scaleSyncedLines(parsed, lrcDuration, targetDuration)
        } else {
            parsed
        }
        return TrackLyrics(lines = adjusted, isSynced = true, source = source)
    }

    /**
     * Builds clean unsynced plain lyrics without fabricating fake timestamps.
     */
    fun buildPlainTrackLyrics(plainLyrics: String?, source: String): TrackLyrics? {
        if (plainLyrics.isNullOrBlank()) return null
        val cleaned = plainLyrics
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (cleaned.size < 4) return null
        val lines = cleaned.mapIndexed { idx, text ->
            LyricLine(id = idx, timeSeconds = null, text = text)
        }
        return TrackLyrics(lines = lines, isSynced = false, source = source)
    }

    fun findActiveIndex(
        lines: List<LyricLine>,
        currentSeconds: Double,
        playbackRate: Float = 1.0f,
    ): Int {
        val lead = 0.15 * playbackRate.coerceIn(0.65f, 1.5f).toDouble()
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeSeconds
            if (t != null && t <= currentSeconds + lead) {
                active = i
            }
        }
        return active
    }

    /**
     * CJK-safe character weight: East Asian syllabic scripts (CJK / Hiragana / Katakana / Hangul)
     * carry ~2.2x vocal time per character compared to Latin characters.
     */
    fun computeVocalCharWeight(text: String): Double {
        var weight = 0.0
        for (ch in text) {
            if (ch.isWhitespace()) {
                weight += 0.35
            } else {
                val code = ch.code
                val isCjkOrHangul = (code in 0x3040..0x30FF) ||
                    (code in 0x4E00..0x9FFF) ||
                    (code in 0xAC00..0xD7AF)
                weight += if (isCjkOrHangul) 2.2 else 1.0
            }
        }
        return weight.coerceAtLeast(1.0)
    }

    /**
     * Realistic vocal-paced karaoke line progress (`0f..1f`):
     * - Caps active vocal fill duration to `min(lineSpan, max(1.4, weightedLen * 0.085))` (max `5.5s`)
     *   so lines before long instrumental breaks finish illuminating naturally with the singer!
     * - Applies rate-scaled visual lead (`0.15 * playbackRate`).
     */
    fun computeVocalKaraokeProgress(
        text: String,
        currentSeconds: Double,
        lineStartSeconds: Double,
        lineEndSeconds: Double,
        playbackRate: Float = 1.0f,
    ): Float {
        val safeRate = playbackRate.coerceIn(0.65f, 1.5f).toDouble()
        val lead = 0.15 * safeRate
        val rawSpan = (lineEndSeconds - lineStartSeconds).coerceAtLeast(0.6)
        val weightedLen = computeVocalCharWeight(text)
        val estimatedVocalSpan = max(1.4, weightedLen * 0.085).coerceAtMost(5.5)
        val effectiveSpan = min(rawSpan, estimatedVocalSpan).coerceAtLeast(0.6)
        val elapsed = (currentSeconds + lead - lineStartSeconds).coerceAtLeast(0.0)
        return (elapsed / effectiveSpan).toFloat().coerceIn(0f, 1f)
    }
}
