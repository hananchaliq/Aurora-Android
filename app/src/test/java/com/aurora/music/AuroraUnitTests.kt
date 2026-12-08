package com.aurora.music

import com.aurora.music.data.GuitarChordService
import com.aurora.music.data.LrcParser
import com.aurora.music.data.LyricsAndSpotifyService
import com.aurora.music.data.MP4DurationNormalizer
import com.aurora.music.data.YTMusicClient
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.LyricLine
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import com.aurora.music.player.SmartQueueCurator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class AuroraUnitTests {

    private fun buildMinimalMp4(timescale: Int, durationTicks: Int, includeMvex: Boolean): ByteArray {
        val mvhd = ByteBuffer.allocate(8 + 32).apply {
            putInt(40)
            put("mvhd".toByteArray(Charsets.US_ASCII))
            put(0) // version 0
            put(ByteArray(11))
            putInt(timescale)
            putInt(durationTicks)
            put(ByteArray(12))
        }.array()

        val mvex = if (includeMvex) {
            ByteBuffer.allocate(16).apply {
                putInt(16)
                put("mvex".toByteArray(Charsets.US_ASCII))
                put(ByteArray(8))
            }.array()
        } else {
            ByteArray(0)
        }

        val moov = ByteBuffer.allocate(8 + mvhd.size + mvex.size).apply {
            putInt(8 + mvhd.size + mvex.size)
            put("moov".toByteArray(Charsets.US_ASCII))
            put(mvhd)
            if (includeMvex) put(mvex)
        }.array()

        return moov
    }

    @Test
    fun liquidGlassDefaultsMatchExactReferenceSettings() {
        val cfg = LiquidGlassConfig()
        assertEquals(13f, cfg.refraction, 0.01f)
        assertEquals(6f, cfg.chromatic, 0.01f)
        assertEquals(20f, cfg.bezelWidth, 0.01f)
        assertEquals(7f, cfg.barBlur, 0.01f)
        assertEquals(38f, cfg.tintOpacity, 0.01f)
        assertEquals(220f, cfg.saturation, 0.01f)
        assertEquals(1.06f, cfg.loupePop, 0.01f)
        assertEquals(0.70f, cfg.jelly, 0.01f)
        assertFalse(cfg.alwaysShowLens)
        assertFalse(cfg.overLight)
    }

    @Test
    fun smartQueuePrioritizesYtMusicHistoryAndFiltersLowViews() {
        val seed = Track("seed", "YAD (Slowed Down)", "Vanna Rainelle", durationSeconds = 198.0, playCountEstimate = 90_000_000)
        val hist = Track("hist1", "circus (super slowed)", "Altare", durationSeconds = 210.0, playCountEstimate = 50_000_000)
        val obscure = Track("low1", "Random Upload", "Nobody", durationSeconds = 200.0, playCountEstimate = 1200)
        val popular = Track("pop1", "KISS IT BETTER (Slowed)", "LIBERTO", durationSeconds = 214.0, playCountEstimate = 40_000_000)

        val curated = SmartQueueCurator.curateNextTracks(
            SmartQueueCurator.CurateContext(
                seed = seed,
                radioCandidates = listOf(obscure, popular, hist),
                ytMusicHistory = listOf(hist),
                likedTrackIDs = emptySet(),
                localRecent = emptyList(),
                recentlyPlayedSessionIDs = emptySet(),
                allowJitter = false,
            ),
            limit = 10,
        )

        assertEquals("hist1", curated.first().id)
        assertFalse(curated.any { it.id == "low1" })
        assertTrue(curated.any { it.id == "pop1" })
    }

    @Test
    fun spotifySmartShuffleInterleavesRecommendations() {
        val base = listOf(
            Track("a", "A", "Art 1"),
            Track("b", "B", "Art 2"),
            Track("c", "C", "Art 3"),
            Track("d", "D", "Art 4"),
        )
        val recs = listOf(
            Track("rec1", "Smart 1", "Art 5"),
            Track("rec2", "Smart 2", "Art 6"),
        )
        val res = SmartQueueCurator.interleaveSmartRecommendations(base, recs, every = 2)
        assertEquals(6, res.tracks.size)
        assertEquals("rec1", res.tracks[2].id)
        assertEquals("rec2", res.tracks[5].id)
        assertTrue(res.injectedIDs.contains("rec1"))
        assertTrue(res.injectedIDs.contains("rec2"))
    }

    @Test
    fun mp4NormalizerZeroesFragmentedMvexDurationOnly() {
        val frag = buildMinimalMp4(1000, 400_000, includeMvex = true)
        val patched = MP4DurationNormalizer.normalizeBuffer(frag)
        assertTrue(patched.didPatch)
        val durAfter = ByteBuffer.wrap(patched.bytes, 8 + 8 + 16, 4).int
        assertEquals(0, durAfter)

        val progressive = buildMinimalMp4(1000, 200_000, includeMvex = false)
        val untouched = MP4DurationNormalizer.normalizeBuffer(progressive)
        assertFalse(untouched.didPatch)
        val durKeep = ByteBuffer.wrap(untouched.bytes, 8 + 8 + 16, 4).int
        assertEquals(200_000, durKeep)
    }

    @Test
    fun lrcParserAndGuitarChordsWorkAccurately() {
        val lines = LrcParser.parseLRC("[00:05.00]Baris 1\n[00:12.50]Baris 2\n[00:25.00]Baris 3")
        assertEquals(3, lines.size)
        assertEquals(1, LrcParser.findActiveIndex(lines, 13.0))

        assertEquals("D", GuitarChordService.transposeChord("C", 2))
        assertEquals("Cm", GuitarChordService.transposeChord("Am", 3))
        assertEquals(2, GuitarChordService.recommendedEasySetting("D", false).capo)
        assertEquals(6, GuitarChordService.getChordDiagram("Em").frets.size)
    }

    @Test
    fun parsersAndDurationFormatter() {
        assertEquals("4:07", formatDuration(247.0))
        assertEquals(247.0, YTMusicClient.parseDurationString("4:07"), 0.01)
        assertEquals(267_000_000L, YTMusicClient.parsePlayCountEstimate("267 jt pemutaran"))
    }

    @Test
    fun v110AudioTemplatesLyricsAutoSyncAndAuvalysPosters() {
        // 12 Auralys Audio Effect Templates
        assertEquals(12, AudioEffectTemplate.entries.size)
        assertTrue(AudioEffectTemplate.SPATIAL_8D.spatial8D)
        assertTrue(AudioEffectTemplate.SLOWED_REVERB.reverbWet > 0.3f)
        assertTrue(AudioEffectTemplate.SLOWED_REVERB.playbackRate < 0.9f)

        // 12 Poster Templates starting with Auvalys Card + even MP4 aspect dimensions
        assertEquals(12, PosterTemplate.entries.size)
        assertEquals(PosterTemplate.AUVALYS_CARD, PosterTemplate.entries.first())
        for (aspect in PosterAspect.entries) {
            assertEquals(0, aspect.width % 2)
            assertEquals(0, aspect.height % 2)
        }

        // Remix / slowed title cleaning & plain lyrics proportional auto-sync
        assertEquals("bye", LyricsAndSpotifyService.cleanTrackTitle("bye (instrumental slowed)"))
        val plain = LrcParser.plainLines("Baris satu\nBaris dua\nBaris tiga\nBaris empat", 200.0)
        assertEquals(4, plain.size)
        assertNotNull(plain.first().timeSeconds)
        assertTrue((plain.last().timeSeconds ?: 0.0) > (plain.first().timeSeconds ?: 999.0))

        // Slowed upload LRC timestamp scaling
        val raw = listOf(LyricLine(0, 10.0, "A"), LyricLine(1, 100.0, "B"))
        val scaled = LrcParser.scaleSyncedLines(raw, originalDuration = 180.0, targetDuration = 240.0)
        assertEquals(133.33, scaled[1].timeSeconds ?: 0.0, 0.25)
    }
}
