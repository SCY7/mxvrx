package com.mxvrx.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.mxvrx.player.core.DecoderChoice
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.RustDspAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlaybackCoreTest {

    @Test
    fun decoderChoiceNormalizesAllRustAliases() {
        assertEquals(DecoderChoice.HW, DecoderChoice.fromId("hw"))
        assertEquals(DecoderChoice.HW, DecoderChoice.fromId("HW"))
        assertEquals(DecoderChoice.HW_PLUS, DecoderChoice.fromId("hw+"))
        assertEquals(DecoderChoice.HW_PLUS, DecoderChoice.fromId("hw_plus"))
        assertEquals(DecoderChoice.HW_PLUS, DecoderChoice.fromId("hwplus"))
        assertEquals(DecoderChoice.SW, DecoderChoice.fromId("sw"))
        assertEquals(DecoderChoice.AUTO, DecoderChoice.fromId("auto"))
        assertEquals(DecoderChoice.AUTO, DecoderChoice.fromId(null))
        assertEquals(DecoderChoice.AUTO, DecoderChoice.fromId("unknown"))
    }

    @UnstableApi
    @Test
    fun audioProcessorPassesThroughNonPcm16WithoutThrowing() {
        val proc = RustDspAudioProcessor(
            dspInvoker = { _, _ -> throw AssertionError("DSP must not run on non-PCM16") },
            onConfigureCallback = { _, _ -> },
            isBackendReady = { true }
        )
        val floatFmt = AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        val configured = proc.configure(floatFmt)
        assertEquals(AudioFormat.NOT_SET, configured)
        assertFalse(proc.isActive)

        val pcm24Fmt = AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT)
        assertEquals(AudioFormat.NOT_SET, proc.configure(pcm24Fmt))
        assertFalse(proc.isActive)
    }

    @UnstableApi
    @Test
    fun audioProcessorBypassesDspWhenNeutralAndProcessesWhenActive() {
        var dspCalls = 0
        var lastRate = 0
        var lastChannels = 0
        val proc = RustDspAudioProcessor(
            dspInvoker = { buf, len ->
                dspCalls++
                for (i in 0 until len) buf[i] = (buf[i] * 2).coerceIn(-32767, 32767).toShort()
            },
            onConfigureCallback = { sr, ch -> lastRate = sr; lastChannels = ch },
            isBackendReady = { true }
        )

        val fmt = AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        assertEquals(fmt, proc.configure(fmt))
        proc.flush()
        assertEquals(48_000, lastRate)
        assertEquals(2, lastChannels)
        assertTrue(proc.isActive)

        // Neutral bypass: zero DSP invocations, exact sample preservation
        proc.isBypassed = true
        val inNeutral = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN)
        inNeutral.putShort(100).putShort(-100).putShort(200).putShort(-200).flip()
        proc.queueInput(inNeutral)
        val outNeutral = proc.output
        assertEquals(0, dspCalls)
        assertEquals(100.toShort(), outNeutral.order(ByteOrder.LITTLE_ENDIAN).short)

        // Active mode: DSP invoked and samples scaled
        proc.isBypassed = false
        val inActive = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN)
        inActive.putShort(100).putShort(-100).putShort(200).putShort(-200).flip()
        proc.queueInput(inActive)
        val outActive = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, dspCalls)
        assertEquals(200.toShort(), outActive.short)
        assertEquals((-200).toShort(), outActive.short)
    }

    @Test
    fun naturalSortAndFormattingWork() {
        val list = listOf("Ep 10.mkv", "Ep 2.mkv", "Ep 1.mkv")
        assertEquals(listOf("Ep 1.mkv", "Ep 2.mkv", "Ep 10.mkv"), list.sortedWith(MediaRepository::compareNatural))
        assertEquals("0:00", MediaRepository.formatDuration(0))
        assertEquals("1:05", MediaRepository.formatDuration(65_000))
        assertEquals("1:02:03", MediaRepository.formatDuration(3_723_000))
        assertEquals("2.0 MB", MediaRepository.formatSize(2L * 1024L * 1024L))
    }

    @Test
    fun chapterLoaderParsesTxtAndCueFormats() {
        val txt = """
            CHAPTER01=00:00:00.000
            CHAPTER01NAME=Intro
            CHAPTER02=00:01:25.500
            CHAPTER02NAME=Main Story
        """.trimIndent()
        val parsedTxt = com.mxvrx.player.core.ChapterLoader.parseChaptersText(txt)
        assertEquals(2, parsedTxt.size)
        assertEquals("Intro", parsedTxt[0].title)
        assertEquals(85_500L, parsedTxt[1].startMs)

        val cue = """
            TRACK 01 AUDIO
              TITLE "Opening"
              INDEX 01 00:00:00
            TRACK 02 AUDIO
              TITLE "Act One"
              INDEX 01 02:10:00
        """.trimIndent()
        val parsedCue = com.mxvrx.player.core.ChapterLoader.parseCueChapters(cue)
        assertEquals(2, parsedCue.size)
        assertEquals("Act One", parsedCue[1].title)
        assertEquals(130_000L, parsedCue[1].startMs)
    }

    @Test
    fun settingsBackupAndRestoreRoundTripsCleanly() {
        val original = com.mxvrx.player.core.UserSettings(
            themeId = com.mxvrx.player.core.AppThemeId.TOKYO_NIGHT,
            volumeSwipeSensitivity = 1.4f,
            seekSwipeSensitivity = 0.7f,
            skipIntroSeconds = 95,
            respectNoMedia = false,
            newBadgeHours = 48,
            hiddenFolders = setOf("/storage/emulated/0/Private"),
            fabSingleTapAction = com.mxvrx.player.core.FabAction.PLAY_LAST,
            fabLongPressAction = com.mxvrx.player.core.FabAction.STREAM_URL,
            subtitleFontStyle = com.mxvrx.player.core.SubtitleFontStyle.BOLD,
            hideStatusBarInPlayer = false
        )
        val restored = com.mxvrx.player.core.UserSettings.fromJson(original.toJson().toString())
        assertEquals(original.themeId, restored.themeId)
        assertEquals(original.volumeSwipeSensitivity, restored.volumeSwipeSensitivity, 0.001f)
        assertEquals(original.seekSwipeSensitivity, restored.seekSwipeSensitivity, 0.001f)
        assertEquals(original.skipIntroSeconds, restored.skipIntroSeconds)
        assertEquals(original.respectNoMedia, restored.respectNoMedia)
        assertEquals(original.newBadgeHours, restored.newBadgeHours)
        assertEquals(original.hiddenFolders, restored.hiddenFolders)
        assertEquals(original.fabSingleTapAction, restored.fabSingleTapAction)
        assertEquals(original.fabLongPressAction, restored.fabLongPressAction)
        assertEquals(original.subtitleFontStyle, restored.subtitleFontStyle)
        assertEquals(original.hideStatusBarInPlayer, restored.hideStatusBarInPlayer)
    }

    @Test
    fun settingsV2OpacityZeroPitchAmbientAndNestedRoundTrip() {
        val original = com.mxvrx.player.core.UserSettings(
            playerOverlayOpacity = 0.0f,
            defaultPitch = 1.25f,
            ambientModeEnabled = true,
            nestedFoldersMode = true,
            playerLayoutPreset = com.mxvrx.player.core.PlayerLayoutPreset.FULL,
            showBgPlayShortcut = false,
            showAmbientShortcut = true,
            subtitleBgOpacity = 1.0f,
            subtitleBottomMarginDp = 190
        )
        val restored = com.mxvrx.player.core.UserSettings.fromJson(original.toJson().toString())
        assertEquals(0.0f, restored.playerOverlayOpacity, 0.0001f)
        assertEquals(1.25f, restored.defaultPitch, 0.0001f)
        assertTrue(restored.ambientModeEnabled)
        assertTrue(restored.nestedFoldersMode)
        assertEquals(com.mxvrx.player.core.PlayerLayoutPreset.FULL, restored.playerLayoutPreset)
        assertFalse(restored.showBgPlayShortcut)
        assertTrue(restored.showAmbientShortcut)
        assertEquals(1.0f, restored.subtitleBgOpacity, 0.0001f)
        assertEquals(190, restored.subtitleBottomMarginDp)
    }

    @Test
    fun languageMatcherSelectsEnglishOverHindiDefault() {
        val tracks = listOf(
            "hin" to "Hindi [Default AC3 5.1]",
            "und" to "English Commentary",
            "eng" to "English [AAC 2.0]"
        )
        assertEquals(2, com.mxvrx.player.core.LanguageMatcher.findBestTrackIndex("en", tracks))
        assertEquals(2, com.mxvrx.player.core.LanguageMatcher.findBestTrackIndex("English", tracks))
        assertEquals(0, com.mxvrx.player.core.LanguageMatcher.findBestTrackIndex("hi", tracks))
        assertEquals(-1, com.mxvrx.player.core.LanguageMatcher.findBestTrackIndex("ja", tracks))
    }

    @Test
    fun chapterLoaderParsesBinaryMp4ChplAndMkvEbml() {
        // Construct minimal valid MP4 `chpl` box with 2 chapters
        val name1 = "Opening".toByteArray(Charsets.UTF_8)
        val name2 = "Main Act".toByteArray(Charsets.UTF_8)
        val bodySize = 4 + 4 + 1 + (8 + 1 + name1.size) + (8 + 1 + name2.size)
        val boxSize = 8 + bodySize
        val mp4Buf = ByteBuffer.allocate(boxSize + 8).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // leading padding
            putInt(boxSize)
            put("chpl".toByteArray(Charsets.US_ASCII))
            put(1.toByte()) // version 1
            put(0); put(0); put(0) // flags
            putInt(0) // reserved
            put(2.toByte()) // 2 chapters
            putLong(0L)
            put(name1.size.toByte())
            put(name1)
            putLong(90_000L * 10_000L) // 90s in 100ns units
            put(name2.size.toByte())
            put(name2)
        }.array()
        val mp4Chapters = com.mxvrx.player.core.ChapterLoader.parseMp4ChplInBuffer(mp4Buf)
        assertEquals(2, mp4Chapters?.size)
        assertEquals("Opening", mp4Chapters?.get(0)?.title)
        assertEquals("intro", mp4Chapters?.get(0)?.kind)
        assertEquals(90_000L, mp4Chapters?.get(1)?.startMs)

        // Construct minimal valid MKV EBML Chapters element containing 1 ChapterAtom
        val chapName = "Episode Intro".toByteArray(Charsets.UTF_8)
        val dispPayload = byteArrayOf(0x85.toByte(), (0x80 or chapName.size).toByte()) + chapName
        val dispElem = byteArrayOf(0x80.toByte(), (0x80 or dispPayload.size).toByte()) + dispPayload
        val timeNs = 15_000L * 1_000_000L
        val tsBytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(timeNs).array()
        val tsElem = byteArrayOf(0x91.toByte(), (0x80 or 8).toByte()) + tsBytes
        val atomPayload = tsElem + dispElem
        val atomElem = byteArrayOf(0xB6.toByte(), (0x80 or atomPayload.size).toByte()) + atomPayload
        val edElem = byteArrayOf(0x45, 0xB9.toByte(), (0x80 or atomElem.size).toByte()) + atomElem
        val mkvBuf = byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70, (0x80 or edElem.size).toByte()) + edElem
        val mkvChapters = com.mxvrx.player.core.ChapterLoader.parseMkvChaptersInBuffer(mkvBuf)
        assertEquals(1, mkvChapters?.size)
        assertEquals("Episode Intro", mkvChapters?.get(0)?.title)
        assertEquals(15_000L, mkvChapters?.get(0)?.startMs)
        assertEquals("intro", mkvChapters?.get(0)?.kind)
    }

    @Test
    fun folderTreeBuilderHandlesNestedHierarchyAndBreadcrumbs() {
        val entries = listOf(
            Triple("/storage/emulated/0/Movies", 2, 100L to 10L),
            Triple("/storage/emulated/0/Movies/SciFi", 3, 300L to 20L),
            Triple("/storage/emulated/0/Movies/SciFi/Dune", 1, 500L to 30L),
            Triple("/storage/emulated/0/Downloads", 4, 200L to 15L)
        )
        val root = com.mxvrx.player.core.FolderTreeBuilder.buildLevel(entries, com.mxvrx.player.core.FolderTreeBuilder.ROOT_SENTINEL)
        assertEquals("/storage/emulated/0", root.currentPath)
        assertEquals(2, root.subFolders.size)
        assertEquals(6, root.subFolders.first { it.name == "Movies" }.totalVideoCount)
        assertEquals(2, root.subFolders.first { it.name == "Movies" }.subFolderCount)

        val sciFi = com.mxvrx.player.core.FolderTreeBuilder.buildLevel(entries, "/storage/emulated/0/Movies/SciFi")
        assertEquals(3, sciFi.breadcrumbs.size)
        assertEquals("SciFi", sciFi.breadcrumbs.last().label)
        assertEquals(1, sciFi.subFolders.size)
        assertEquals("Dune", sciFi.subFolders[0].name)
        assertEquals("/storage/emulated/0/Movies", com.mxvrx.player.core.FolderTreeBuilder.parentOf(sciFi.currentPath, "/storage/emulated/0"))
    }

    @Test
    fun seekPreviewProgressiveOrderCoversEntireTimelineWithoutDuplicates() {
        val total = 120
        val order = com.mxvrx.player.core.SeekPreviewManager.buildProgressiveOrder(total)
        assertEquals(total, order.size)
        assertEquals(total, order.toSet().size)
        assertEquals(0, order.first())
        assertTrue(com.mxvrx.player.core.SeekPreviewManager.computeSlotCount(3_000L) == 0)
        // Dense 1-3s cache: 15 min -> 600 cap, 60 min -> 900 cap, 120 min -> 1200 cap
        assertEquals(600, com.mxvrx.player.core.SeekPreviewManager.computeSlotCount(15L * 60_000L))
        assertEquals(900, com.mxvrx.player.core.SeekPreviewManager.computeSlotCount(60L * 60_000L))
        assertEquals(1200, com.mxvrx.player.core.SeekPreviewManager.computeSlotCount(120L * 60_000L))

        val centered = com.mxvrx.player.core.SeekPreviewManager.buildCenterOutOrder(200, 100)
        assertEquals(200, centered.size)
        assertEquals(200, centered.toSet().size)
        assertEquals(100, centered.first())
        assertEquals(101, centered[1])
        assertEquals(99, centered[2])
    }

    @Test
    fun seekPhysicsPhysicalCmCurveAndAdaptiveIntervalWork() {
        // 160dp density -> ~63 px per cm
        val cm = com.mxvrx.player.core.SeekPhysics.pixelsToCm(160f, 160f, 1f)
        assertEquals(2.54f, cm, 0.02f)

        // Small 0.5cm nudge at 0.30x should give gentle sub-2s precision (NOT minutes!)
        val gentle = com.mxvrx.player.core.SeekPhysics.computeSeekDeltaMs(0.5f, 0.30f)
        assertTrue("Expected gentle nudge < 1500ms, got $gentle", gentle in 200L..1500L)

        // Longer 6cm drag accelerates non-linearly much faster than 12x a 0.5cm nudge
        val big = com.mxvrx.player.core.SeekPhysics.computeSeekDeltaMs(6.0f, 1.0f)
        val small = com.mxvrx.player.core.SeekPhysics.computeSeekDeltaMs(0.5f, 1.0f)
        assertTrue("Expected non-linear acceleration", big > small * 15L)
        assertTrue(com.mxvrx.player.core.SeekPhysics.computeSeekDeltaMs(-2.0f, 1.0f) < 0L)

        // Adaptive 1-3s intervals
        assertEquals(1_000L, com.mxvrx.player.core.SeekPhysics.adaptivePreviewIntervalMs(10L * 60_000L))
        assertEquals(2_000L, com.mxvrx.player.core.SeekPhysics.adaptivePreviewIntervalMs(45L * 60_000L))
        assertEquals(3_000L, com.mxvrx.player.core.SeekPhysics.adaptivePreviewIntervalMs(120L * 60_000L))
    }

    @Test
    fun bakedInBlackBarDetectionCropsTopAndBottomStrips() {
        val w = 48
        val h = 27
        val px = IntArray(w * h) { idx ->
            val y = idx / w
            if (y < 4 || y >= h - 4) 0xFF050505.toInt() // baked-in letterbox bars
            else 0xFF6088CC.toInt() // bright blue active picture
        }
        val bounds = com.mxvrx.player.core.SeekPhysics.detectActivePictureBounds(px, w, h)
        assertTrue(bounds.hasTopOrBottomBars)
        assertFalse(bounds.hasSideBars)
        assertTrue(bounds.top in 0.12f..0.18f)
        assertTrue(bounds.bottom in 0.82f..0.88f)
    }

    @Test
    fun onlineSubtitleClientCleansReleaseFilenames() {
        assertEquals("Dune Part Two", com.mxvrx.player.core.OnlineSubtitleClient.cleanSearchQuery("Dune.Part.Two.2024.2160p.WEB-DL.x265.HDR-GRP.mkv"))
        assertEquals("Inception", com.mxvrx.player.core.OnlineSubtitleClient.cleanSearchQuery("Inception [1080p] [BluRay] (YTS).mp4"))
        assertEquals("eng", com.mxvrx.player.core.OnlineSubtitleClient.toOpenSubLangCode("en"))
        assertEquals("hin", com.mxvrx.player.core.OnlineSubtitleClient.toOpenSubLangCode("Hindi"))
    }

    @Test
    fun thumbnailCacheKeyInvalidatesOnSizeOrDateChange() {
        val k1 = com.mxvrx.player.core.ThumbnailCache.cacheKey("content://v/1", "/Movies/a.mkv", 1000L, 50L)
        val k2 = com.mxvrx.player.core.ThumbnailCache.cacheKey("content://v/1", "/Movies/a.mkv", 1000L, 50L)
        val k3 = com.mxvrx.player.core.ThumbnailCache.cacheKey("content://v/1", "/Movies/a.mkv", 1001L, 50L)
        val k4 = com.mxvrx.player.core.ThumbnailCache.cacheKey("content://v/1", "/Movies/a.mkv", 1000L, 51L)
        assertEquals(k1, k2)
        assertFalse(k1 == k3)
        assertFalse(k1 == k4)
    }

    @Test
    fun settingsV3SeekbarAmbientAndInteractiveSubsRoundTrip() {
        val original = com.mxvrx.player.core.UserSettings(
            seekbarStyle = com.mxvrx.player.core.SeekbarStyle.PILL,
            ambientGlowIntensity = 0.65f,
            playerDockCompactness = 2,
            interactiveSubtitles = false,
            subtitleBackgroundRemoved = true,
            subtitleCustomFontPath = "/data/user/0/com.mxvrx.player.debug/files/custom_fonts/test.ttf",
            subtitleFontStyle = com.mxvrx.player.core.SubtitleFontStyle.ROUNDED,
            doubleTapSeekSeconds = 20
        )
        val restored = com.mxvrx.player.core.UserSettings.fromJson(original.toJson().toString())
        assertEquals(com.mxvrx.player.core.SeekbarStyle.PILL, restored.seekbarStyle)
        assertEquals(0.65f, restored.ambientGlowIntensity, 0.0001f)
        assertEquals(2, restored.playerDockCompactness)
        assertFalse(restored.interactiveSubtitles)
        assertTrue(restored.subtitleBackgroundRemoved)
        assertEquals("/data/user/0/com.mxvrx.player.debug/files/custom_fonts/test.ttf", restored.subtitleCustomFontPath)
        assertEquals(com.mxvrx.player.core.SubtitleFontStyle.ROUNDED, restored.subtitleFontStyle)
        assertEquals(20, restored.doubleTapSeekSeconds)
    }

    @Test
    fun trackLabelFormatterEliminatesDuplicateAudioTrackNames() {
        val tracks = listOf(
            com.mxvrx.player.core.TrackLabelFormatter.RawTrackMeta(label = "Audio", language = "eng", mimeType = "audio/mp4a-latm", channelCount = 6),
            com.mxvrx.player.core.TrackLabelFormatter.RawTrackMeta(label = "Audio", language = "hin", mimeType = "audio/ac3", channelCount = 6),
            com.mxvrx.player.core.TrackLabelFormatter.RawTrackMeta(label = null, language = "jpn", mimeType = "audio/opus", channelCount = 2),
            com.mxvrx.player.core.TrackLabelFormatter.RawTrackMeta(label = null, language = "eng", mimeType = "audio/mp4a-latm", channelCount = 6)
        )
        val labels = com.mxvrx.player.core.TrackLabelFormatter.formatAudioLabels(tracks)
        assertEquals(4, labels.size)
        assertEquals(4, labels.toSet().size) // every track name strictly unique!
        assertTrue(labels[0].startsWith("English — AAC 5.1"))
        assertTrue(labels[1].startsWith("Hindi — AC3 5.1"))
        assertTrue(labels[2].startsWith("Japanese — Opus 2.0"))
        assertTrue(labels[3].startsWith("English — AAC 5.1"))
    }

    @Test
    fun ambientStabilizerSmoothsLuminanceAndDebouncesCropBounds() {
        val ema = com.mxvrx.player.core.SeekPhysics.AmbientLuminanceSmoother(alpha = 0.2f)
        assertEquals(0.2f, ema.update(0.2f), 0.001f)
        val afterSpike = ema.update(1.0f)
        assertTrue("Expected smoothed luminance well below 1.0, got $afterSpike", afterSpike < 0.45f)

        val hyst = com.mxvrx.player.core.SeekPhysics.CropHysteresis(deadband = 0.03f, confirmFrames = 4)
        val bars = com.mxvrx.player.core.SeekPhysics.ActivePictureFractions(top = 0.14f, bottom = 0.86f)
        // 3 consecutive frames should NOT flip crop yet
        repeat(3) {
            assertFalse(hyst.update(bars).hasTopOrBottomBars)
        }
        // 4th confirming frame commits the crop
        assertTrue(hyst.update(bars).hasTopOrBottomBars)
        // Single dark-scene bounce must NOT reset crop
        assertTrue(hyst.update(com.mxvrx.player.core.SeekPhysics.ActivePictureFractions()).hasTopOrBottomBars)
    }

    @Test
    fun seekPreviewProfilesDifferForPhoneAndTablet() {
        val phone = com.mxvrx.player.core.SeekPreviewManager.previewProfile(isLargeScreen = false)
        val tablet = com.mxvrx.player.core.SeekPreviewManager.previewProfile(isLargeScreen = true)
        assertEquals(480, phone.width)
        assertEquals(270, phone.height)
        assertEquals(640, tablet.width)
        assertEquals(360, tablet.height)
        assertTrue(tablet.width > phone.width)
    }

    @UnstableApi
    @Test
    fun audioDelayProcessorHandlesPassThroughAndPositiveDelay() {
        val proc = com.mxvrx.player.core.AudioDelayProcessor()
        val fmt = AudioFormat(1000, 1, C.ENCODING_PCM_16BIT) // 1 sample/ms makes math exact
        assertEquals(fmt, proc.configure(fmt))
        proc.flush()

        // 0ms pass-through preserves samples identically
        val buf0 = ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN)
        buf0.putShort(123).putShort(-456).flip()
        proc.queueInput(buf0)
        val out0 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(123.toShort(), out0.short)
        assertEquals((-456).toShort(), out0.short)

        // +2ms delay prepends 2 silent samples (4 bytes) before signal
        proc.setDelayMs(2L)
        val buf1 = ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN)
        buf1.putShort(777).putShort(888).flip()
        proc.queueInput(buf1)
        val out1 = proc.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0.toShort(), out1.short)
        assertEquals(0.toShort(), out1.short)
    }

    @Test
    fun watchPartySyncMathLatencyAndTieredDriftWork() {
        val code = com.mxvrx.player.core.WatchPartySyncMath.generateRoomCode()
        assertEquals(6, code.length)
        assertEquals("AB12CD", com.mxvrx.player.core.WatchPartySyncMath.normalizeRoomCode(" ab-12 cd "))

        val payload = com.mxvrx.player.core.WatchPartyPayload(
            senderId = "host_1",
            nickname = "Ajeet",
            action = com.mxvrx.player.core.WatchPartyAction.HEARTBEAT,
            positionMs = 10_000L,
            isPlaying = true,
            playbackSpeed = 1.5f,
            sentAtEpochMs = 100_000L
        )
        val decoded = com.mxvrx.player.core.WatchPartySyncMath.decodePayload(
            com.mxvrx.player.core.WatchPartySyncMath.encodePayload(payload)
        )
        assertEquals(payload, decoded)

        // 400ms network transit at 1.5x -> +600ms
        val target = com.mxvrx.player.core.WatchPartySyncMath.computeTargetPositionMs(10_000L, true, 1.5f, 100_000L, 100_400L)
        assertEquals(10_600L, target)

        // Tiered drift correction
        assertEquals(com.mxvrx.player.core.DriftCorrection.None, com.mxvrx.player.core.WatchPartySyncMath.decideDriftCorrection(10_000L, 10_200L, 1.0f, false))
        val nudgeFast = com.mxvrx.player.core.WatchPartySyncMath.decideDriftCorrection(10_000L, 10_800L, 1.0f, false)
        assertTrue(nudgeFast is com.mxvrx.player.core.DriftCorrection.SpeedNudge && nudgeFast.temporarySpeed > 1.0f)
        val nudgeSlow = com.mxvrx.player.core.WatchPartySyncMath.decideDriftCorrection(10_800L, 10_000L, 1.0f, false)
        assertTrue(nudgeSlow is com.mxvrx.player.core.DriftCorrection.SpeedNudge && nudgeSlow.temporarySpeed < 1.0f)
        assertTrue(com.mxvrx.player.core.WatchPartySyncMath.decideDriftCorrection(10_000L, 13_000L, 1.0f, false) is com.mxvrx.player.core.DriftCorrection.DirectSeek)
        assertTrue(com.mxvrx.player.core.WatchPartySyncMath.decideDriftCorrection(10_000L, 10_100L, 1.0f, true) is com.mxvrx.player.core.DriftCorrection.DirectSeek)
    }

    @Test
    fun keylessOnlineSubtitleParsersHandleSeriesImdbOsV3AndPodnapisiZip() {
        val ep = com.mxvrx.player.core.OnlineSubtitleClient.parseMediaQuery("Breaking.Bad.S02E05.1080p.BluRay.x265-GRP.mkv")
        assertEquals("Breaking Bad", ep.title)
        assertEquals(2, ep.season)
        assertEquals(5, ep.episode)
        assertTrue(ep.isSeries)
        assertEquals("Breaking Bad S02E05", ep.displayQuery)

        val imdbJson = """{"d":[{"id":"tt0903747","qid":"tvSeries","l":"Breaking Bad"}]}"""
        assertEquals("tt0903747", com.mxvrx.player.core.OnlineSubtitleClient.parseImdbSuggestionId(imdbJson, true))

        val osv3 = """{"subtitles":[{"id":"42","lang":"eng","url":"https://subs-v3.example/42.srt"}]}"""
        val v3List = com.mxvrx.player.core.OnlineSubtitleClient.parseOpenSubtitlesV3Json(osv3, "Breaking Bad S02E05", "eng")
        assertEquals(1, v3List.size)
        assertEquals("OpenSubtitles v3", v3List[0].source)

        val podXml = """<results><subtitle><pid>99</pid><release>Dune.2021.1080p</release><languageName>English</languageName><downloads>500</downloads><rating>9.0</rating></subtitle></results>"""
        val podList = com.mxvrx.player.core.OnlineSubtitleClient.parsePodnapisiXml(podXml, "en")
        assertEquals(1, podList.size)
        assertEquals("Dune.2021.1080p", podList[0].fileName)

        // Verify ZIP extraction for Podnapisi archives
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("movie.srt"))
            zos.write("1\n00:00:01,000 --> 00:00:03,000\nHello MXG\n".toByteArray())
            zos.closeEntry()
        }
        val (name, ext, bytes) = com.mxvrx.player.core.OnlineSubtitleClient.extractSubtitleBytes(baos.toByteArray(), "fallback", "srt")
        assertEquals("movie.srt", name)
        assertEquals("srt", ext)
        assertTrue(String(bytes).contains("Hello MXG"))
    }

    @Test
    fun settingsThemeModeAndNewColorProfilesRoundTrip() {
        val original = com.mxvrx.player.core.UserSettings(
            themeMode = com.mxvrx.player.core.ThemeMode.SYSTEM
        )
        val restored = com.mxvrx.player.core.UserSettings.fromJson(original.toJson().toString())
        assertEquals(com.mxvrx.player.core.ThemeMode.SYSTEM, restored.themeMode)
        assertEquals(8, com.mxvrx.player.core.VideoFilterPreset.entries.size)
    }
}
