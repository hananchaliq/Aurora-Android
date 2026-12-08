package com.aurora.music.data

import com.aurora.music.model.LyricLine
import com.aurora.music.model.TrackLyrics
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

object LrcParser {
    private val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]")

    fun parseLRC(raw: String): List<LyricLine> {
        val entries = mutableListOf<Pair<Double, String>>()
        for (rawLine in raw.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = timeRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val text = line.replace(timeRegex, "").trim().ifEmpty { "•••" }
            for (m in matches) {
                val mins = m.groupValues[1].toIntOrNull() ?: 0
                val secs = m.groupValues[2].toIntOrNull() ?: 0
                val fracRaw = m.groupValues[3]
                val frac = if (fracRaw.isEmpty()) 0.0 else {
                    val v = fracRaw.toDoubleOrNull() ?: 0.0
                    v / 10.0.pow(fracRaw.length.toDouble())
                }
                entries.add((mins * 60.0 + secs + frac) to text)
            }
        }
        entries.sortBy { it.first }
        return entries.mapIndexed { idx, (time, text) ->
            LyricLine(id = idx, timeSeconds = time, text = text)
        }
    }

    /**
     * Scales synced LRC timestamps proportionally when playing slowed / sped-up uploads
     * whose duration differs substantially (>12%) from the original LRCLIB studio track.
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
            if (t != null) line.copy(timeSeconds = t * ratio) else line
        }
    }

    /**
     * Converts plain lyrics into proportionally timed interactive lines across 4%..92%
     * of track duration so live karaoke highlighting and click-to-seek always work.
     */
    fun plainLines(rawText: String, trackDuration: Double = 0.0): List<LyricLine> {
        val cleaned = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return emptyList()
        val effectiveDuration = if (trackDuration > 15.0) trackDuration else max(160.0, cleaned.size * 3.8)
        val startOffset = (effectiveDuration * 0.04).coerceIn(2.0, 12.0)
        val usableSpan = (effectiveDuration * 0.88 - startOffset).coerceAtLeast(cleaned.size * 1.5)
        val step = usableSpan / cleaned.size.coerceAtLeast(1)
        return cleaned.mapIndexed { idx, text ->
            LyricLine(
                id = idx,
                timeSeconds = startOffset + idx * step,
                text = text,
            )
        }
    }

    fun buildTrackLyrics(
        syncedLrc: String?,
        plainLyrics: String?,
        source: String,
        targetDuration: Double = 0.0,
        lrcDuration: Double = 0.0,
    ): TrackLyrics? {
        if (!syncedLrc.isNullOrBlank()) {
            val parsed = parseLRC(syncedLrc)
            if (parsed.isNotEmpty()) {
                val adjusted = scaleSyncedLines(parsed, lrcDuration, targetDuration)
                return TrackLyrics(lines = adjusted, isSynced = true, source = source)
            }
        }
        if (!plainLyrics.isNullOrBlank()) {
            val lines = plainLines(plainLyrics, targetDuration)
            if (lines.isNotEmpty()) {
                return TrackLyrics(lines = lines, isSynced = true, source = "$source (Auto-Sync)")
            }
        }
        return null
    }

    fun findActiveIndex(lines: List<LyricLine>, currentSeconds: Double): Int {
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeSeconds
            if (t != null && t <= currentSeconds + 0.18) {
                active = i
            }
        }
        return active
    }
}
