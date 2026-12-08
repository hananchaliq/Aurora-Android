package com.aurora.music.data

import com.aurora.music.model.LyricLine
import com.aurora.music.model.TrackLyrics
import kotlin.math.abs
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
            if (t != null) line.copy(timeSeconds = t * ratio) else line
        }
    }

    /**
     * Strict Aurora v1.2.0 policy: NEVER fabricate fake linear timestamps for unsynced plain lyrics.
     * Returns verified synced LRC only (>= 4 timed lines), or null cleanly.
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

    fun findActiveIndex(lines: List<LyricLine>, currentSeconds: Double): Int {
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeSeconds
            if (t != null && t <= currentSeconds + 0.12) {
                active = i
            }
        }
        return active
    }
}
