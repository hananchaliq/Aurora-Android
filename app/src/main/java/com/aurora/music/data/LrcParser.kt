package com.aurora.music.data

import com.aurora.music.model.LyricLine
import com.aurora.music.model.TrackLyrics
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

    fun buildTrackLyrics(syncedLrc: String?, plainLyrics: String?, source: String): TrackLyrics? {
        if (!syncedLrc.isNullOrBlank()) {
            val parsed = parseLRC(syncedLrc)
            if (parsed.isNotEmpty()) {
                return TrackLyrics(lines = parsed, isSynced = true, source = source)
            }
        }
        if (!plainLyrics.isNullOrBlank()) {
            val lines = plainLyrics.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapIndexed { idx, text -> LyricLine(id = idx, timeSeconds = null, text = text) }
            if (lines.isNotEmpty()) {
                return TrackLyrics(lines = lines, isSynced = false, source = source)
            }
        }
        return null
    }

    fun findActiveIndex(lines: List<LyricLine>, currentSeconds: Double): Int {
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeSeconds
            if (t != null && t <= currentSeconds + 0.25) {
                active = i
            }
        }
        return active
    }
}
