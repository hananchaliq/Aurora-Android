package com.aurora.music.data

import java.io.File

/**
 * ISO/IEC 14496-12 Fragmented MP4 Duration Normalizer (exact 1:1 port from Aurora iOS & Windows).
 * Zeroes `mvhd` (v0=16, v1=24), `tkhd` (v0=20, v1=28), and `mdhd` (v0=16, v1=24) duration fields
 * ONLY inside fragmented MP4 files containing an `mvex` box so media players report exact 1.0x length
 * without double-counting moov + moof segments.
 */
object MP4DurationNormalizer {

    data class NormalizationResult(val bytes: ByteArray, val didPatch: Boolean)

    fun normalizeBuffer(input: ByteArray): NormalizationResult {
        val bytes = input.copyOf()
        var didPatch = false
        var offset = 0

        while (offset + 8 <= bytes.size) {
            val header = parseBoxHeader(bytes, offset, bytes.size) ?: break
            if (header.boxEnd <= offset + header.headerLen || header.boxEnd > bytes.size) break

            if (header.boxType == "moov") {
                if (containsBoxType(bytes, offset + header.headerLen, header.boxEnd, "mvex")) {
                    if (zeroMoovDurations(bytes, offset + header.headerLen, header.boxEnd)) {
                        didPatch = true
                    }
                }
                break
            }
            offset = header.boxEnd
        }

        return NormalizationResult(bytes, didPatch)
    }

    fun normalizeFile(file: File): Boolean {
        return try {
            val raw = file.readBytes()
            val result = normalizeBuffer(raw)
            if (result.didPatch) {
                file.writeBytes(result.bytes)
            }
            result.didPatch
        } catch (_: Exception) {
            false
        }
    }

    private data class BoxHeader(val boxEnd: Int, val headerLen: Int, val boxType: String)

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    private fun readUInt64BE(bytes: ByteArray, offset: Int): Long {
        val hi = readUInt32BE(bytes, offset)
        val lo = readUInt32BE(bytes, offset + 4)
        return (hi shl 32) or lo
    }

    private fun parseBoxHeader(bytes: ByteArray, start: Int, limit: Int): BoxHeader? {
        if (start + 8 > limit) return null
        val rawSize = readUInt32BE(bytes, start)
        val boxType = String(bytes, start + 4, 4, Charsets.US_ASCII)
        return when (rawSize) {
            0L -> BoxHeader(limit, 8, boxType)
            1L -> {
                if (start + 16 > limit) return null
                val extSize = readUInt64BE(bytes, start + 8)
                val end = minOf(limit.toLong(), start.toLong() + extSize).toInt()
                BoxHeader(end, 16, boxType)
            }
            else -> {
                val end = minOf(limit.toLong(), start.toLong() + rawSize).toInt()
                BoxHeader(end, 8, boxType)
            }
        }
    }

    private fun containsBoxType(bytes: ByteArray, start: Int, end: Int, target: String): Boolean {
        var pos = start
        while (pos + 8 <= end) {
            val header = parseBoxHeader(bytes, pos, end) ?: break
            if (header.boxEnd <= pos + header.headerLen) break
            if (header.boxType == target) return true
            pos = header.boxEnd
        }
        return false
    }

    private fun zeroMoovDurations(bytes: ByteArray, start: Int, end: Int): Boolean {
        var patched = false
        var pos = start
        while (pos + 8 <= end) {
            val header = parseBoxHeader(bytes, pos, end) ?: break
            if (header.boxEnd <= pos + header.headerLen) break
            val contentStart = pos + header.headerLen
            when (header.boxType) {
                "mvhd", "mdhd" -> if (zeroFullBoxDuration(bytes, contentStart, header.boxEnd, 16, 24)) patched = true
                "tkhd" -> if (zeroFullBoxDuration(bytes, contentStart, header.boxEnd, 20, 28)) patched = true
                "trak", "mdia" -> if (zeroMoovDurations(bytes, contentStart, header.boxEnd)) patched = true
            }
            pos = header.boxEnd
        }
        return patched
    }

    private fun zeroFullBoxDuration(
        bytes: ByteArray,
        contentStart: Int,
        boxEnd: Int,
        v0Offset: Int,
        v1Offset: Int,
    ): Boolean {
        if (contentStart + 4 > boxEnd) return false
        val version = bytes[contentStart].toInt() and 0xFF
        if (version != 0 && version != 1) return false
        val fieldStart = contentStart + if (version == 0) v0Offset else v1Offset
        val fieldLen = if (version == 0) 4 else 8
        if (fieldStart + fieldLen > boxEnd) return false

        var nonZero = false
        for (i in fieldStart until (fieldStart + fieldLen)) {
            if (bytes[i] != 0.toByte()) {
                nonZero = true
                bytes[i] = 0
            }
        }
        return nonZero
    }
}
