package com.aurora.music

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.aurora.music.data.AuroraCloudSync
import com.aurora.music.data.AuroraUpdateChecker
import com.aurora.music.data.GuitarChordService
import com.aurora.music.data.ListenTogetherManager
import com.aurora.music.data.LrcParser
import com.aurora.music.data.LyricsAndSpotifyService
import com.aurora.music.data.MP4DurationNormalizer
import com.aurora.music.data.OfflineAndStatsStore
import com.aurora.music.data.PersistedAuroraState
import com.aurora.music.data.SpotifyCatalogService
import com.aurora.music.data.YTMusicClient
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioQuality
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.DepthLayoutPreset
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.LiquidGlassConfig
import com.aurora.music.model.LocalPlaylist
import com.aurora.music.model.LyricLine
import com.aurora.music.model.OfflineTrackRecord
import com.aurora.music.model.PlayHistoryEntry
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.RepeatMode
import com.aurora.music.model.Track
import com.aurora.music.model.TrackPlayStat
import com.aurora.music.model.formatDuration
import com.aurora.music.player.AuroraSpatialAudioProcessor
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.player.SmartQueueCurator
import com.aurora.music.ui.components.LiquidLoupePhysics
import com.aurora.music.ui.screens.TimeGreetingPeriod
import com.aurora.music.ui.screens.formatHomeGreetingHeadline
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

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
    fun v120AudioTemplatesStrictLyricsDepthPostersAndCloudSync() {
        // 12 Auralys Audio Effect Templates preserved
        assertEquals(12, AudioEffectTemplate.entries.size)
        assertTrue(AudioEffectTemplate.SPATIAL_8D.spatial8D)
        assertTrue(AudioEffectTemplate.SLOWED_REVERB.reverbWet > 0.3f)
        assertTrue(AudioEffectTemplate.SLOWED_REVERB.playbackRate < 0.9f)

        // 13 Poster Templates (Flagship 3D Depth AI + all 12 legacy templates preserved!)
        assertEquals(13, PosterTemplate.entries.size)
        assertEquals(PosterTemplate.DEPTH_COLLAGE, PosterTemplate.entries.first())
        for (aspect in PosterAspect.entries) {
            assertEquals(0, aspect.width % 2)
            assertEquals(0, aspect.height % 2)
        }

        // 1–5 Songs 3D Depth Collage smart layouts across all 4 presets
        val tracks5 = (1..6).map { i -> Track("t$i", "Song $i", "Artist $i", durationSeconds = 200.0) }
        for (preset in DepthLayoutPreset.entries) {
            val cards = DepthPosterScene.defaultCardsForTracks(tracks5, preset)
            assertEquals(5, cards.size)
            assertTrue(cards.all { it.x in 0.10f..0.90f && it.y in 0.10f..0.90f })
        }

        // Strict anti-hallucination lyrics policy: reject instrumentals, mismatched songs, and plain-only lyrics
        assertEquals("bye", LyricsAndSpotifyService.cleanTrackTitle("bye (instrumental slowed)"))
        assertTrue(LyricsAndSpotifyService.isInstrumentalTrackTitle("bye (instrumental slowed)"))
        assertNull(LrcParser.buildTrackLyrics(null, "Plain line 1\nPlain line 2\nPlain line 3\nPlain line 4", "LRCLIB"))
        val sampleSynced = "[00:05.00]Line 1\n[00:12.00]Line 2\n[00:20.00]Line 3\n[00:28.00]Line 4"
        assertNull(
            LyricsAndSpotifyService.evaluateCandidate(
                candidateTitle = "Completely Different Song",
                candidateArtist = "Other Artist",
                candidateDuration = 200.0,
                candidateInstrumental = false,
                syncedLyrics = sampleSynced,
                rawTitle = "Blinding Lights",
                rawArtist = "The Weeknd",
                targetDuration = 200.0,
            ),
        )
        assertNull(
            LyricsAndSpotifyService.evaluateCandidate(
                candidateTitle = "bye",
                candidateArtist = "Ariana Grande",
                candidateDuration = 164.0,
                candidateInstrumental = false,
                syncedLyrics = sampleSynced,
                rawTitle = "bye (instrumental slowed)",
                rawArtist = "Altare",
                targetDuration = 205.0,
            ),
        )
        assertNotNull(
            LyricsAndSpotifyService.evaluateCandidate(
                candidateTitle = "Blinding Lights",
                candidateArtist = "The Weeknd",
                candidateDuration = 200.0,
                candidateInstrumental = false,
                syncedLyrics = sampleSynced,
                rawTitle = "Blinding Lights",
                rawArtist = "The Weeknd",
                targetDuration = 201.0,
            ),
        )

        // Slowed upload LRC timestamp scaling
        val raw = listOf(LyricLine(0, 10.0, "A"), LyricLine(1, 100.0, "B"))
        val scaled = LrcParser.scaleSyncedLines(raw, originalDuration = 180.0, targetDuration = 240.0)
        assertEquals(133.33, scaled[1].timeSeconds ?: 0.0, 0.25)

        // Cross-device AuroraCloudSync encode/decode + deterministic 3-device merge
        val localState = PersistedAuroraState(
            activeDayKeys = listOf("2026-12-06", "2026-12-07"),
            streakDays = 2,
            totalSecondsListened = 600.0,
            statsById = mapOf(
                "t1" to TrackPlayStat(tracks5[0], playCount = 3, totalSeconds = 500.0, lastPlayedAt = 1000L),
            ),
            localPlaylists = listOf(LocalPlaylist("pl1", "Mix Lokal", listOf(tracks5[0]), createdAt = 1000L)),
        )
        val remoteState = PersistedAuroraState(
            activeDayKeys = listOf("2026-12-07", "2026-12-08"),
            streakDays = 2,
            totalSecondsListened = 950.0,
            statsById = mapOf(
                "t1" to TrackPlayStat(tracks5[0], playCount = 7, totalSeconds = 950.0, lastPlayedAt = 2000L),
            ),
            localPlaylists = listOf(LocalPlaylist("pl2", "Mix Windows", listOf(tracks5[1]), createdAt = 2000L)),
        )
        val blob = AuroraCloudSync.encode(AuroraCloudSync.buildPayload(remoteState))
        assertTrue(blob.startsWith(AuroraCloudSync.PREFIX))
        val decoded = AuroraCloudSync.decode("Synced by Aurora $blob")
        assertNotNull(decoded)
        val merged = AuroraCloudSync.merge(localState, decoded!!, todayKey = "2026-12-08")
        assertEquals(3, merged.streakDays)
        assertEquals(950.0, merged.totalSecondsListened, 0.1)
        assertEquals(7, merged.statsById["t1"]?.playCount)
        assertEquals(2, merged.localPlaylists.size)
    }

    @Test
    fun liquidLoupePhysicsMatchesExactIosGeometryAndSprings() {
        assertEquals(368f, LiquidLoupePhysics.dockWidthDp(412f), 0.01f)
        assertEquals(332f, LiquidLoupePhysics.dockWidthDp(360f), 0.01f)
        assertEquals(16f, LiquidLoupePhysics.bottomMarginDp(16f), 0.01f)
        assertEquals(42f, LiquidLoupePhysics.bottomMarginDp(48f), 0.01f)
        assertEquals(114f, LiquidLoupePhysics.LOUPE_BASE_WIDTH_DP, 0.01f)
        assertEquals(80f, LiquidLoupePhysics.LOUPE_BASE_HEIGHT_DP, 0.01f)

        val physics = LiquidLoupePhysics(initialTabIndex = 0)
        val cfg = LiquidGlassConfig()
        physics.updateTrackWidthDp(360f, alwaysShowLens = false)
        assertEquals(90f, physics.tabWidthDp, 0.01f)
        assertEquals(0f, physics.posDp, 0.01f)

        // Drag to Tab 2 ("Pustaka") and verify hover callback + spring glide + settle to 0% idle CPU
        var lastHovered = -1
        physics.handleDragChanged(45f) { lastHovered = it }
        physics.handleDragChanged(225f) { lastHovered = it }
        assertEquals(2, lastHovered)
        assertTrue(physics.isAnimating)

        // Advance simulation while holding — Loupe morph must inflate toward 1.0
        repeat(25) { physics.step(1f / 120f, cfg) }
        assertTrue(physics.clampedMorph > 0.55f)
        assertTrue(physics.loupeScaleX(cfg.loupePop) > 0.90f)

        // Commit release — must land on Tab 2 and settle cleanly with isAnimating == false
        var committed = -1
        physics.handleDragEnded(225f) { committed = it }
        assertEquals(2, committed)
        repeat(220) { if (physics.isAnimating) physics.step(1f / 120f, cfg) }
        assertFalse(physics.isAnimating)
        assertEquals(180f, physics.posDp, 0.25f)
        assertEquals(0f, physics.clampedMorph, 0.01f)
        assertFalse(physics.wantsLoupeRender)

        // Pressing the Mini-Player keeps tactile press spring without waking Loupe or water ripple
        physics.updateMiniPlayerPressed(true)
        assertFalse(physics.wantsLoupeRender)
        repeat(15) { physics.step(1f / 120f, cfg) }
        assertTrue(physics.miniPressScale < 0.99f)
        physics.updateMiniPlayerPressed(false)
        repeat(120) { if (physics.isAnimating) physics.step(1f / 120f, cfg) }
        assertFalse(physics.isAnimating)
        assertEquals(1.0f, physics.miniPressScale, 0.005f)
    }

    @Test
    fun persistedStateBackwardCompatibilityAudioFxRoundTripAndAtomicSave() {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            prettyPrint = false
        }

        // Legacy v1.3.0 payload missing all v1.4.0 AudioFX & playback preference keys
        val legacyJson = """
            {
              "streakDays": 9,
              "lastStreakDate": "2026-12-09",
              "totalSecondsListened": 1840.5,
              "autoSyncAccount": false,
              "unknownFutureKey": "ignored"
            }
        """.trimIndent()
        val legacy = json.decodeFromString<PersistedAuroraState>(legacyJson)
        assertEquals(9, legacy.streakDays)
        assertFalse(legacy.autoSyncAccount)
        assertEquals(AudioQuality.HIGH, legacy.quality)
        assertEquals(AudioEQPreset.FLAT, legacy.eqPreset)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f), legacy.eqBandsDb)
        assertEquals(AudioEffectTemplate.ORIGINAL, legacy.effectTemplate)
        assertFalse(legacy.spatial8DEnabled)
        assertEquals(0f, legacy.reverbWet, 0.001f)
        assertEquals(AudioToneFilterMode.OFF, legacy.toneFilterMode)
        assertEquals(PlaybackMoodPreset.NORMAL, legacy.moodPreset)
        assertEquals(1.0f, legacy.playbackRate, 0.001f)
        assertFalse(legacy.pitchShiftWithSpeed)
        assertEquals(2, legacy.crossfadeSeconds)
        assertTrue(legacy.sponsorBlockEnabled)
        assertTrue(legacy.dynamicIslandEnabled)
        assertEquals(80, legacy.maxImageCacheMb)
        assertEquals(500, legacy.maxOfflineMb)
        assertTrue(legacy.deletedPlaylistIds.isEmpty())
        assertTrue(legacy.removedPlaylistTracks.isEmpty())
        assertTrue(legacy.autoplayEnabled)
        assertEquals(0f, legacy.lyricsTimingOffsetSeconds, 0.001f)

        // Full v1.5.0 AudioFX + Dynamic Island + cache limit settings round-trip
        val customized = PersistedAuroraState(
            quality = AudioQuality.DATA_SAVER,
            eqPreset = AudioEQPreset.CUSTOM,
            eqBandsDb = listOf(5.5f, 2.0f, -1.5f, 3.0f, 4.5f),
            effectTemplate = AudioEffectTemplate.SLOWED_REVERB,
            spatial8DEnabled = true,
            reverbWet = 0.44f,
            toneFilterMode = AudioToneFilterMode.LOFI,
            moodPreset = PlaybackMoodPreset.SLOWED,
            playbackRate = 0.85f,
            pitchShiftWithSpeed = true,
            crossfadeSeconds = 5,
            sponsorBlockEnabled = false,
            dynamicIslandEnabled = false,
            maxImageCacheMb = 150,
            autoplayEnabled = false,
            lyricsTimingOffsetSeconds = -0.75f,
        )
        val encoded = json.encodeToString(customized)
        val decoded = json.decodeFromString<PersistedAuroraState>(encoded)
        assertEquals(customized, decoded)

        // Atomic write creates target cleanly, updates it, and leaves no stray .tmp file
        val tempDir = Files.createTempDirectory("aurora_atomic_test").toFile()
        try {
            val stateFile = File(tempDir, "aurora_state_v1.json")
            OfflineAndStatsStore.writeTextAtomically(stateFile, """{"streakDays":1}""")
            assertTrue(stateFile.exists())
            assertFalse(File(tempDir, "aurora_state_v1.json.tmp").exists())
            OfflineAndStatsStore.writeTextAtomically(stateFile, encoded)
            assertEquals(customized, json.decodeFromString<PersistedAuroraState>(stateFile.readText()))
            assertFalse(File(tempDir, "aurora_state_v1.json.tmp").exists())
        } finally {
            tempDir.deleteRecursively()
        }

        // Offline audio format detection for .m4a vs .webm
        assertTrue(OfflineAndStatsStore.isMp4AudioFormat("audio/mp4; codecs=\"mp4a.40.2\"", "AAC 128K • AD-FREE"))
        assertFalse(OfflineAndStatsStore.isMp4AudioFormat("audio/webm; codecs=\"opus\"", "OPUS 160K • AD-FREE"))
        assertFalse(OfflineAndStatsStore.isMp4AudioFormat("", "OPUS 160K • AD-FREE"))
        assertTrue(OfflineAndStatsStore.isMp4AudioFormat("", "AAC 128K • AD-FREE"))
    }

    @OptIn(UnstableApi::class)
    @Test
    fun dspSoftLimiterMonoReverbBeatEnergyMultiSourceLyricsAndGreeting() {
        // 1. Soft-clipping tanh safety limiter: linear below knee, smoothly bounded inside (-1, 1) above knee
        assertEquals(0.45f, AuroraSpatialAudioProcessor.softLimitSample(0.45f), 0.0001f)
        assertEquals(-0.80f, AuroraSpatialAudioProcessor.softLimitSample(-0.80f), 0.0001f)
        val modPos = AuroraSpatialAudioProcessor.softLimitSample(1.10f)
        assertTrue(modPos > 0.95f && modPos < 0.995f)
        val modNeg = AuroraSpatialAudioProcessor.softLimitSample(-1.10f)
        assertTrue(modNeg < -0.95f && modNeg > -0.995f)
        val highPos = AuroraSpatialAudioProcessor.softLimitSample(3.5f)
        assertTrue(highPos > 0.90f && highPos < 1.0f)
        val highNeg = AuroraSpatialAudioProcessor.softLimitSample(-3.5f)
        assertTrue(highNeg < -0.90f && highNeg > -1.0f)
        assertEquals(0f, AuroraSpatialAudioProcessor.softLimitSample(Float.NaN), 0.0001f)
        assertEquals(0f, AuroraSpatialAudioProcessor.softLimitSample(Float.POSITIVE_INFINITY), 0.0001f)
        assertTrue(AuroraSpatialAudioProcessor.floatToPcm16(5.0f) <= Short.MAX_VALUE)
        assertTrue(AuroraSpatialAudioProcessor.floatToPcm16(-5.0f) >= Short.MIN_VALUE)

        // 2. Mono reverb tail + real-time beat bass energy emission on AuroraSpatialAudioProcessor
        val processor = AuroraSpatialAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44100, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.updateDSP(spatial8D = false, reverb = 0.55f, toneFilter = AudioToneFilterMode.OFF)

        val totalSamples = 4096
        val inputBuf = ByteBuffer.allocate(totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val sample = if (i < 16) 24000.toShort() else 0.toShort()
            inputBuf.putShort(sample)
        }
        inputBuf.flip()
        processor.queueInput(inputBuf)
        val outBuf = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(totalSamples * 2, outBuf.remaining())
        var tailEnergy = 0L
        for (i in 0 until totalSamples) {
            val s = outBuf.short.toInt()
            if (i >= 1100) {
                tailEnergy += kotlin.math.abs(s)
            }
        }
        assertTrue("Expected audible mono reverb tail after comb delay", tailEnergy > 0L)

        // Passthrough bass beat energy meter verification
        processor.updateDSP(spatial8D = false, reverb = 0f, toneFilter = AudioToneFilterMode.OFF)
        processor.resetEnergy()
        assertEquals(0f, processor.audioEnergy.value, 0.001f)
        val bassBuf = ByteBuffer.allocate(totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val s = (kotlin.math.sin(2.0 * kotlin.math.PI * 80.0 * i / 44100.0) * 26000.0).toInt().toShort()
            bassBuf.putShort(s)
        }
        bassBuf.flip()
        processor.queueInput(bassBuf)
        assertTrue("Expected non-zero beat bass energy from 80Hz bass wave", processor.audioEnergy.value > 0.1f)
        processor.resetEnergy()
        assertEquals(0f, processor.audioEnergy.value, 0.001f)

        // 3. Multi-source lyrics Tier-2 relaxed matching & Tier-3 plain lyrics builder
        val plain = "Line 1\nLine 2\nLine 3\nLine 4"
        assertNotNull(
            LyricsAndSpotifyService.evaluateRelaxedCandidate(
                candidateTitle = "Blinding Lights",
                candidateArtist = "The Weeknd",
                candidateDuration = 225.0,
                candidateInstrumental = false,
                syncedLyrics = null,
                plainLyrics = plain,
                rawTitle = "Blinding Lights (Radio Edit)",
                rawArtist = "Weeknd VEVO",
                targetDuration = 200.0,
            ),
        )
        assertNull(
            LyricsAndSpotifyService.evaluateRelaxedCandidate(
                candidateTitle = "Blinding Lights",
                candidateArtist = "The Weeknd",
                candidateDuration = 200.0,
                candidateInstrumental = true,
                syncedLyrics = null,
                plainLyrics = plain,
                rawTitle = "Blinding Lights",
                rawArtist = "The Weeknd",
                targetDuration = 200.0,
            ),
        )
        val ytFallback = LrcParser.buildPlainTrackLyrics(plain, "Lirik YT Music")
        assertNotNull(ytFallback)
        assertFalse(ytFallback!!.isSynced)
        assertEquals("Lirik YT Music", ytFallback.source)
        assertEquals(4, ytFallback.lines.size)

        // 4. Streak zero accuracy (never fake 1 when empty/broken) + Telegram-style Greeting formatter
        assertEquals(0, AuroraCloudSync.computeStreakFromDayKeys(emptyList(), "2026-12-10"))
        assertEquals(0, AuroraCloudSync.computeStreakFromDayKeys(listOf("2026-12-01"), "2026-12-10"))
        assertEquals("Selamat Malam, Hanan", formatHomeGreetingHeadline(true, "Hanan Al-Farizi", TimeGreetingPeriod.NIGHT))
        assertEquals("Selamat Malam", formatHomeGreetingHeadline(false, "Hanan Al-Farizi", TimeGreetingPeriod.NIGHT))
        assertEquals("Selamat Pagi", formatHomeGreetingHeadline(true, "YouTube Music", TimeGreetingPeriod.MORNING))

        // 5. Crossfade gating & smooth ramp curve
        assertFalse(AuroraViewModel.shouldCrossfadeOut(0, hasNextInQueue = true, RepeatMode.OFF, autoplayEnabled = true, durationSeconds = 180.0))
        assertFalse(AuroraViewModel.shouldCrossfadeOut(4, hasNextInQueue = false, RepeatMode.OFF, autoplayEnabled = false, durationSeconds = 180.0))
        assertFalse(AuroraViewModel.shouldCrossfadeOut(4, hasNextInQueue = true, RepeatMode.OFF, autoplayEnabled = true, durationSeconds = 5.0))
        assertTrue(AuroraViewModel.shouldCrossfadeOut(4, hasNextInQueue = false, RepeatMode.OFF, autoplayEnabled = true, durationSeconds = 180.0))
        assertTrue(AuroraViewModel.shouldCrossfadeOut(4, hasNextInQueue = false, RepeatMode.ONE, autoplayEnabled = false, durationSeconds = 180.0))
        assertEquals(1.0f, AuroraViewModel.computeCrossfadeOutVolume(remainingSeconds = 5.0, crossfadeSeconds = 4), 0.001f)
        assertEquals(0.56f, AuroraViewModel.computeCrossfadeOutVolume(remainingSeconds = 2.0, crossfadeSeconds = 4), 0.01f)
        assertEquals(0.12f, AuroraViewModel.computeCrossfadeOutVolume(remainingSeconds = 0.0, crossfadeSeconds = 4), 0.001f)
    }

    @Test
    fun auroraSyncV2RawDeflateRoundTripLegacyV1HistoryMergeTombstonesAndStreakZero() {
        val t1 = Track("vid1", "After Hours", "The Weeknd", durationSeconds = 361.0, thumbnailURL = "https://img.example/1.jpg")
        val t2 = Track("vid2", "Starboy", "The Weeknd", durationSeconds = 230.0, thumbnailURL = "https://img.example/2.jpg")
        val t3 = Track("vid3", "Blinding Lights", "The Weeknd", durationSeconds = 200.0)
        val t4 = Track("vid4", "Die For You", "The Weeknd", durationSeconds = 260.0)

        // 1. Raw Deflate RFC-1951 round-trip + compression efficiency over uncompressed V1
        val rawText = ("Aurora Music Sync V2 RFC-1951 Payload " + (1..40).joinToString(",") { "track_$it" }).toByteArray(Charsets.UTF_8)
        val deflated = AuroraCloudSync.deflateRaw(rawText)
        assertTrue("Expected raw deflate to shrink JSON payload substantially", deflated.size < rawText.size / 2)
        val inflated = AuroraCloudSync.inflateRaw(deflated)
        assertNotNull(inflated)
        assertEquals(String(rawText, Charsets.UTF_8), String(inflated!!, Charsets.UTF_8))
        // Truncated deflate stream must fail cleanly when inflater.finished() is false
        assertNull(AuroraCloudSync.inflateRaw(deflated.copyOf(deflated.size / 2)))

        // Massive tombstone payload must progressively trim to stay <= 4600 chars
        val heavyTombstones = AuroraCloudSync.PayloadV2(
            activeDayKeys = (1..365).map { d -> "2026-01-${(d % 28 + 1).toString().padStart(2, '0')}" }.distinct(),
            deletedPlaylistIds = (1..80).map { "pl_deleted_very_long_identifier_number_$it" },
            removedPlaylistTracks = (1..24).associate { pl ->
                "pl_active_$pl" to (1..60).map { tr -> "removed_track_id_${pl}_$tr" }
            },
        )
        assertTrue(AuroraCloudSync.encode(heavyTombstones).length <= 4600)

        // 2. Full PayloadV2 encode/decode + history deduplication by (trackId, minuteBucket) + tombstones
        val minuteBucketBase = 1_760_000_040_000L // aligned to minute boundary
        val localState = PersistedAuroraState(
            activeDayKeys = listOf("2026-12-06", "2026-12-07", "2026-12-08"),
            streakDays = 3,
            totalSecondsListened = 1200.0,
            history = listOf(
                PlayHistoryEntry("vid1_local", t1, playedAt = minuteBucketBase + 10_000L, listenedSeconds = 45),
                PlayHistoryEntry("vid2_local", t2, playedAt = minuteBucketBase - 300_000L, listenedSeconds = 180),
            ),
            localPlaylists = listOf(
                LocalPlaylist("pl_keep", "Old Title", listOf(t1, t2), createdAt = 1000L, updatedAt = 1500L),
                LocalPlaylist("pl_to_delete", "Should Be Deleted", listOf(t3), createdAt = 900L, updatedAt = 900L),
            ),
            deletedPlaylistIds = listOf("pl_local_del"),
            removedPlaylistTracks = mapOf("pl_keep" to listOf("vid4")),
        )

        val remoteState = PersistedAuroraState(
            activeDayKeys = listOf("2026-12-08", "2026-12-09", "2026-12-10"),
            streakDays = 3,
            totalSecondsListened = 2400.0,
            history = listOf(
                // Same track + same minute bucket as local -> must deduplicate & keep larger listenedSeconds (120)
                PlayHistoryEntry("vid1_remote", t1, playedAt = minuteBucketBase + 25_000L, listenedSeconds = 120),
                // Distinct track played later -> must sort first
                PlayHistoryEntry("vid3_remote", t3, playedAt = minuteBucketBase + 120_000L, listenedSeconds = 200),
            ),
            localPlaylists = listOf(
                LocalPlaylist("pl_keep", "Renamed On iOS", listOf(t1, t3, t4), createdAt = 1000L, updatedAt = 5000L, remotePlaylistId = "PL_REMOTE"),
                LocalPlaylist("pl_local_del", "Deleted Locally", listOf(t2), createdAt = 800L, updatedAt = 800L),
            ),
            deletedPlaylistIds = listOf("pl_to_delete"),
            removedPlaylistTracks = mapOf("pl_keep" to listOf("vid2")),
        )

        val v2Blob = AuroraCloudSync.encode(AuroraCloudSync.buildPayload(remoteState))
        assertTrue(v2Blob.startsWith(AuroraCloudSync.PREFIX_V2))
        assertTrue(AuroraCloudSync.containsSyncBlob(v2Blob))
        assertTrue(v2Blob.length <= 4600)

        val decodedV2 = AuroraCloudSync.decode("Aurora Vault $v2Blob")
        assertNotNull(decodedV2)
        assertEquals(2, decodedV2!!.v)
        assertEquals(2, decodedV2.history.size)

        val merged = AuroraCloudSync.merge(localState, decodedV2, todayKey = "2026-12-10")
        // Exact 5 consecutive days (Dec 06..10) across Android + iOS
        assertEquals(5, merged.streakDays)
        assertEquals(2400.0, merged.totalSecondsListened, 0.1)

        // History deduplicated (vid1 collapsed into 1 entry with max listenedSeconds=120), sorted descending (vid3, vid1, vid2)
        assertEquals(3, merged.history.size)
        assertEquals("vid3", merged.history[0].track.id)
        assertEquals("vid1", merged.history[1].track.id)
        assertEquals(120, merged.history[1].listenedSeconds)
        assertEquals("vid2", merged.history[2].track.id)

        // Playlists: both locally-deleted and remotely-deleted playlists removed; remaining playlist honors newer title & removed track tombstones
        assertEquals(1, merged.localPlaylists.size)
        val keptPl = merged.localPlaylists.first()
        assertEquals("pl_keep", keptPl.id)
        assertEquals("Renamed On iOS", keptPl.title)
        assertEquals("PL_REMOTE", keptPl.remotePlaylistId)
        assertEquals(listOf("vid1", "vid3"), keptPl.tracks.map { it.id })
        assertTrue(merged.deletedPlaylistIds.containsAll(listOf("pl_local_del", "pl_to_delete")))

        // 3. Backward-compatible Legacy AURORA_SYNC_V1 decoding
        val legacyV1 = AuroraCloudSync.PayloadV1(
            v = 1,
            updatedAt = 9999L,
            activeDayKeys = listOf("2026-12-09", "2026-12-10"),
            totalSeconds = 720,
            playlists = listOf(AuroraCloudSync.CompactPlaylist("pl_v1", "Legacy V1 Mix", 500L)),
        )
        val v1Blob = AuroraCloudSync.encodeLegacyV1(legacyV1)
        assertTrue(v1Blob.startsWith(AuroraCloudSync.PREFIX_V1))
        assertTrue(AuroraCloudSync.containsSyncBlob(v1Blob))
        val decodedFromV1 = AuroraCloudSync.decode(v1Blob)
        assertNotNull(decodedFromV1)
        assertEquals(2, decodedFromV1!!.v)
        assertEquals(720, decodedFromV1.totalSeconds)
        assertEquals(1, decodedFromV1.playlists.size)
        assertEquals("Legacy V1 Mix", decodedFromV1.playlists.first().title)

        // 4. Streak zero accuracy (empty, stale, yesterday-alive, today-alive)
        assertEquals(0, AuroraCloudSync.computeStreakFromDayKeys(emptyList(), "2026-12-10"))
        assertEquals(0, AuroraCloudSync.computeStreakFromDayKeys(listOf("2026-12-07", "2026-12-08"), "2026-12-10"))
        assertEquals(2, AuroraCloudSync.computeStreakFromDayKeys(listOf("2026-12-08", "2026-12-09"), "2026-12-10"))
        assertEquals(3, AuroraCloudSync.computeStreakFromDayKeys(listOf("2026-12-08", "2026-12-09", "2026-12-10"), "2026-12-10"))
    }

    @Test
    fun listenTogetherNtpClockOffsetZeroGapNudgeAndRoomCodeExtraction() {
        // 1. NTP clock offset: serverNowMs - (reqStart + reqEnd) / 2
        assertEquals(250L, ListenTogetherManager.computeNtpClockOffsetMs(serverNowMs = 10_300L, reqStartMs = 10_000L, reqEndMs = 10_100L))
        assertEquals(-400L, ListenTogetherManager.computeNtpClockOffsetMs(serverNowMs = 9_650L, reqStartMs = 10_000L, reqEndMs = 10_100L))

        // 2. Target position prediction compensating clock offset & elapsed time
        val predictedPlaying = ListenTogetherManager.predictTargetPositionSeconds(
            positionSeconds = 30.0,
            isPlaying = true,
            updatedAtMs = 100_000L,
            nowMs = 101_000L,
            clockOffsetMs = 500L, // server is 500ms ahead -> elapsed = 1.5s
        )
        assertEquals(31.5, predictedPlaying, 0.001)

        val predictedPaused = ListenTogetherManager.predictTargetPositionSeconds(
            positionSeconds = 30.0,
            isPlaying = false,
            updatedAtMs = 100_000L,
            nowMs = 105_000L,
            clockOffsetMs = 500L,
        )
        assertEquals(30.0, predictedPaused, 0.001)

        // 3. Zero-gap micro speed-nudge vs aligned vs hard seek
        val aligned = ListenTogetherManager.computeZeroGapCorrection(localPositionSeconds = 40.05, predictedTargetSeconds = 40.15, isPlaying = true)
        assertFalse(aligned.shouldHardSeek)
        assertEquals(1.0f, aligned.nudgeMultiplier, 0.0001f)

        val behind = ListenTogetherManager.computeZeroGapCorrection(localPositionSeconds = 40.0, predictedTargetSeconds = 40.70, isPlaying = true)
        assertFalse(behind.shouldHardSeek)
        assertTrue("Expected positive speed-up nudge in (1.0, 1.015]", behind.nudgeMultiplier in 1.001f..1.015f)

        val ahead = ListenTogetherManager.computeZeroGapCorrection(localPositionSeconds = 40.80, predictedTargetSeconds = 40.0, isPlaying = true)
        assertFalse(ahead.shouldHardSeek)
        assertTrue("Expected slight slow-down nudge in [0.985, 1.0)", ahead.nudgeMultiplier in 0.985f..0.999f)

        val largeDrift = ListenTogetherManager.computeZeroGapCorrection(localPositionSeconds = 40.0, predictedTargetSeconds = 43.2, isPlaying = true)
        assertTrue(largeDrift.shouldHardSeek)
        assertEquals(1.0f, largeDrift.nudgeMultiplier, 0.0001f)
        assertEquals(43.2, largeDrift.targetSeekSeconds, 0.001)

        // 4. Room code extraction across bare code, invite URL, and deep link
        assertEquals("AUR-7X2K", ListenTogetherManager.extractRoomCode("AUR-7X2K"))
        assertEquals("AUR-7X2K", ListenTogetherManager.extractRoomCode("7x2k"))
        assertEquals("AUR-7X2K", ListenTogetherManager.extractRoomCode("https://aurora.naan.my.id/listen/AUR-7X2K"))
        assertEquals("AUR-7X2K", ListenTogetherManager.extractRoomCode("aurora-sync://listen?room=aur-7x2k"))
        assertNull(ListenTogetherManager.extractRoomCode("AUR-1234567890"))
        assertNull(ListenTogetherManager.extractRoomCode("not valid!"))

        // 5. Official RFC 6455 Sec-WebSocket-Accept vector
        assertEquals(
            "s3pPLMBiTxaQ9kYGzzhZRbK+xOo=",
            ListenTogetherManager.computeWebSocketAcceptKey("dGhlIHNhbXBsZSBub25jZQ=="),
        )
    }

    @Test
    fun updateCheckerSemVerTrustValidationSpotifyMatcherAndOfflineStorageLimit() {
        // 1. SemVer comparison
        assertTrue(AuroraUpdateChecker.isNewerVersion("1.5.1", "1.5.0"))
        assertTrue(AuroraUpdateChecker.isNewerVersion("v1.10.0", "1.9.9"))
        assertTrue(AuroraUpdateChecker.isNewerVersion("2.0.0", "1.5.0"))
        assertFalse(AuroraUpdateChecker.isNewerVersion("v1.5.0", "1.5.0"))
        assertFalse(AuroraUpdateChecker.isNewerVersion("1.4.9", "1.5.0"))
        assertFalse(AuroraUpdateChecker.isNewerVersion("bad", "1.5.0"))

        // 2. Strict download URL allowlist validation
        assertTrue(AuroraUpdateChecker.isTrustedDownloadUrl("https://github.com/naan/Aurora-Android/releases/download/v1.5.1/Aurora-Android-v1.5.1.apk"))
        assertTrue(AuroraUpdateChecker.isTrustedDownloadUrl("https://aurora.naan.my.id/downloads/Aurora-Android-v1.5.1.apk"))
        assertFalse(AuroraUpdateChecker.isTrustedDownloadUrl("http://github.com/naan/Aurora-Android/releases"))
        assertFalse(AuroraUpdateChecker.isTrustedDownloadUrl("https://github.com.evil.com/fake.apk"))
        assertFalse(AuroraUpdateChecker.isTrustedDownloadUrl("https://evil.example/Aurora.apk"))
        assertFalse(AuroraUpdateChecker.isTrustedDownloadUrl("javascript:alert(1)"))

        // 3. Spotify Catalog URL parser + YouTube match ranking
        assertEquals(
            "0VjIjW4GlUZAMYd2vXMi3b",
            SpotifyCatalogService.extractSpotifyTrackId("https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b?si=abc"),
        )
        val spTrack = Track("sp_1", "Blinding Lights", "The Weeknd", durationSeconds = 200.0, source = "spotify", spotifyId = "1")
        val resolvedYtTrack = Track("yt_orig", "Blinding Lights", "The Weeknd", durationSeconds = 201.0, source = "ytmusic", spotifyId = "sp123")
        val legacySpPrefix = Track("sp_raw", "Song", "Artist")
        assertTrue(spTrack.isSpotifyCatalog)
        assertTrue(legacySpPrefix.isSpotifyCatalog)
        assertFalse(resolvedYtTrack.isSpotifyCatalog)

        val ytInst = Track("yt_inst", "Blinding Lights (Instrumental Karaoke)", "Karaoke Channel", durationSeconds = 200.0)
        val ytOrig = Track("yt_orig", "Blinding Lights", "The Weeknd", durationSeconds = 201.0)
        val best = SpotifyCatalogService.pickBestYouTubeMatch(spTrack, listOf(ytInst, ytOrig))
        assertEquals("yt_orig", best?.id)

        // 4. Offline storage auto-limit oldest-first eviction
        val t = Track("x", "Song", "Artist")
        val r1 = OfflineTrackRecord("1", t.copy(id = "1"), "/tmp/1.m4a", fileSizeBytes = 100L, downloadedAt = 1000L)
        val r2 = OfflineTrackRecord("2", t.copy(id = "2"), "/tmp/2.m4a", fileSizeBytes = 100L, downloadedAt = 2000L)
        val r3 = OfflineTrackRecord("3", t.copy(id = "3"), "/tmp/3.m4a", fileSizeBytes = 100L, downloadedAt = 3000L)
        val (kept, evicted) = OfflineAndStatsStore.selectOfflineTracksWithinLimit(listOf(r3, r2, r1), maxBytes = 210L)
        assertEquals(listOf("3", "2"), kept.map { it.id })
        assertEquals(listOf("1"), evicted.map { it.id })

        val (keptAll, evictedNone) = OfflineAndStatsStore.selectOfflineTracksWithinLimit(listOf(r3, r2, r1), maxBytes = 0L)
        assertEquals(3, keptAll.size)
        assertTrue(evictedNone.isEmpty())
    }
}
