package com.pranaflow.abhyas.core

import com.pranaflow.abhyas.core.audio.AudioService
import com.pranaflow.abhyas.core.audio.BellType
import com.pranaflow.abhyas.core.audio.PracticeAudioService
import com.pranaflow.abhyas.core.audio.RecordingAudioPlaybackDriver
import com.pranaflow.abhyas.core.haptic.HapticPattern
import com.pranaflow.abhyas.core.haptic.HapticService
import com.pranaflow.abhyas.core.haptic.NoOpHapticDriver
import com.pranaflow.abhyas.data.repositories.YogaNidraTrackRepository
import com.pranaflow.abhyas.data.repositories.YogaNidraTrackResolution
import com.pranaflow.abhyas.engine.meditation.JapaStage
import com.pranaflow.abhyas.engine.player.AudioCueEvent
import com.pranaflow.abhyas.engine.player.AudioCueType
import com.pranaflow.abhyas.engine.player.PracticePhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.io.path.createTempDirectory

class AudioAndHapticServiceTest {

    @Test
    fun `PracticeAudioService dispatches cues to driver, haptics, and event history`() {
        val audioDriver = RecordingAudioPlaybackDriver()
        val hapticDriver = NoOpHapticDriver()
        val hapticService = HapticService(hapticDriver).apply { isEnabled = true }
        val service = PracticeAudioService(audioDriver, hapticService)

        val cue = AudioCueEvent(
            type = AudioCueType.PHASE_TRANSITION,
            phase = PracticePhase.PURAKA,
            spokenText = "Inhale",
            voiceAssetIdentifier = "audio/voice/en/voice_puraka.wav",
            soundIdentifier = "audio/cues/chime_soft.wav",
            soundPitch = 1.06f,
            triggerHaptic = true,
        )

        service.dispatchCue(cue, weaningStage = 1)
        assertEquals(1, service.eventHistory.size)
        assertEquals(listOf("audio/cues/chime_soft.wav"), audioDriver.playedBells)
        assertEquals(listOf(1.06f), audioDriver.playedBellPitches)
        assertEquals(listOf("audio/voice/en/voice_puraka.wav"), audioDriver.playedVoices)
        assertEquals(listOf(HapticPattern.PHASE_TRANSITION), hapticDriver.recordedPatterns)
    }

    @Test
    fun `AudioService routes Naam Japa stages, bells, ticks, and tracks properly`() {
        val driver = RecordingAudioPlaybackDriver()
        val audioService = AudioService(driver)

        audioService.playBell(BellType.START)
        audioService.playNaamJapaPhase(JapaStage.UPAMSHU)
        audioService.playTick()
        audioService.playTrack("audio/yoga_nidra_20min.mp3")

        assertTrue(driver.playedBells.any { it.contains("bell_deep") })
        assertTrue(driver.playedVoices.any { it.contains("voice/en/voice_japa_upamshu") })
        assertEquals(1, driver.tickCount)
        assertTrue(audioService.isPlaying)

        audioService.pauseTrack()
        assertTrue(driver.paused)
        audioService.stopAll()
        assertEquals(1, driver.stoppedCount)
    }

    @Test
    fun `HapticService respects weaning stage silencing`() {
        val hapticDriver = NoOpHapticDriver()
        val service = HapticService(hapticDriver)
        service.isEnabled = true

        service.pulseForMatra(weaningStage = 5)
        service.phaseTransitionPulse(weaningStage = 5)
        service.roundCompletePulse(weaningStage = 5)
        assertTrue(hapticDriver.recordedPatterns.isEmpty())

        service.safetyStopPulse()
        assertEquals(listOf(HapticPattern.SAFETY_STOP), hapticDriver.recordedPatterns)
    }

    @Test
    fun `bundled audio assets include 21 voice cues and ambient track without heavy mp3 bloat`() {
        val audioRoot = listOf(
            java.io.File("src/main/assets/audio"),
            java.io.File("android/app/src/main/assets/audio"),
        ).first { it.isDirectory }

        val requiredVoices = listOf(
            "voice_bahya.wav",
            "voice_begin.wav",
            "voice_breath_complete.wav",
            "voice_breath_intro.wav",
            "voice_breath_nostril.wav",
            "voice_breath_pause.wav",
            "voice_breath_return.wav",
            "voice_complete.wav",
            "voice_count_1.wav",
            "voice_count_2.wav",
            "voice_count_3.wav",
            "voice_exhale_empty.wav",
            "voice_exhale_left.wav",
            "voice_exhale_right.wav",
            "voice_hum.wav",
            "voice_inhale_left.wav",
            "voice_inhale_right.wav",
            "voice_japa_laya.wav",
            "voice_japa_manasika.wav",
            "voice_japa_upamshu.wav",
            "voice_japa_vaikhari.wav",
            "voice_kumbhaka.wav",
            "voice_lets_begin.wav",
            "voice_next_practice.wav",
            "voice_next_round.wav",
            "voice_open_eyes.wav",
            "voice_puraka.wav",
            "voice_rechaka.wav",
            "voice_rest.wav",
            "voice_round_rest.wav",
            "voice_settle.wav",
            "voice_trataka_close.wav",
        )
        requiredVoices.forEach { fileName ->
            val file = java.io.File(audioRoot, "voice/en/$fileName")
            assertTrue("Missing English voice asset $fileName", file.isFile && file.length() > 1000L)
        }

        listOf("cues/bell_deep.wav", "cues/chime_soft.wav", "cues/pulse_soft.wav").forEach { rel ->
            val file = java.io.File(audioRoot, rel)
            assertTrue("Missing cue asset $rel", file.isFile && file.length() > 1000L)
        }

        listOf("ambient/tanpura_drone.mp3", "ambient/ambient_drone.mp3").forEach { rel ->
            val file = java.io.File(audioRoot, rel)
            assertTrue("Missing ambient asset $rel", file.isFile && file.length() > 100_000L)
        }

        // Heavy Yoga Nidra MP3s are downloaded on demand instead of bundled in base APK
        listOf(10, 20, 30, 45).forEach { mins ->
            assertFalse(java.io.File(audioRoot, "yoga_nidra_${mins}min.mp3").exists())
        }
    }

    @Test
    fun `YogaNidraTrackRepository downloads from R2 URLs once, caches offline, and falls back gracefully`() = runTest {
        val tempDir = createTempDirectory("nidra_repo_test").toFile()
        try {
            var fetchCount = 0
            var shouldFail = false
            val repo = YogaNidraTrackRepository(
                storageDir = tempDir,
                ioDispatcher = Dispatchers.Unconfined,
                downloader = { url, partFile, onProgress ->
                    fetchCount++
                    if (shouldFail) throw IOException("Network offline")
                    assertEquals("https://pub-2abad21c42c44ffba3158c8ba8e81756.r2.dev/yoga_nidra_20m.mp3", url)
                    onProgress(0.5f)
                    partFile.writeBytes(ByteArray(2048) { 0x42 })
                    onProgress(1.0f)
                },
            )

            assertEquals(
                "https://pub-2abad21c42c44ffba3158c8ba8e81756.r2.dev/yoga_nidra_10m.mp3",
                repo.remoteUrlFor(10),
            )
            assertTrue(repo.downloadedTrackDurations().isEmpty())

            // First request downloads from R2 and stores locally
            val first = repo.ensureTrack(20)
            assertTrue(first is YogaNidraTrackResolution.Ready)
            first as YogaNidraTrackResolution.Ready
            assertTrue(first.downloadedFresh)
            assertEquals(1, fetchCount)
            assertTrue(20 in repo.downloadedTrackDurations())

            // Subsequent call serves cached local file offline without network call
            val second = repo.ensureTrack(20)
            assertTrue(second is YogaNidraTrackResolution.Ready)
            second as YogaNidraTrackResolution.Ready
            assertFalse(second.downloadedFresh)
            assertEquals(first.localFilePath, second.localFilePath)
            assertEquals(1, fetchCount)

            // Network error on an uncached duration yields calm ambient fallback and cleans temp files
            shouldFail = true
            val offlineResult = repo.ensureTrack(45)
            assertTrue(offlineResult is YogaNidraTrackResolution.FallbackAmbient)
            assertEquals("audio/ambient/ambient_drone.mp3", (offlineResult as YogaNidraTrackResolution.FallbackAmbient).ambientAssetPath)
            assertFalse(java.io.File(tempDir, "yoga_nidra_45m.mp3.part").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
