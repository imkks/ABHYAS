package com.pranaflow.abhyas.ui.state

import android.content.Context
import com.pranaflow.abhyas.core.audio.RecordingAudioPlaybackDriver
import com.pranaflow.abhyas.core.di.AbhyasContainer
import com.pranaflow.abhyas.core.haptic.NoOpHapticDriver
import com.pranaflow.abhyas.data.models.ReminderSettings
import com.pranaflow.abhyas.data.repositories.YogaNidraTrackRepository
import com.pranaflow.abhyas.data.store.InMemoryKeyValueStore
import com.pranaflow.abhyas.engine.clock.FakeMonotonicClock
import com.pranaflow.abhyas.engine.meditation.BreathAnchor
import com.pranaflow.abhyas.engine.meditation.JapaStage
import com.pranaflow.abhyas.engine.player.PracticePhase
import com.pranaflow.abhyas.engine.player.SoundPalette
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlin.io.path.createTempDirectory

@OptIn(ExperimentalCoroutinesApi::class)
class AbhyasViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var store: InMemoryKeyValueStore
    private lateinit var audioDriver: RecordingAudioPlaybackDriver
    private lateinit var clock: FakeMonotonicClock
    private lateinit var nidraCacheDir: File
    private lateinit var viewModel: AbhyasViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        store = InMemoryKeyValueStore()
        audioDriver = RecordingAudioPlaybackDriver()
        clock = FakeMonotonicClock()
        nidraCacheDir = createTempDirectory("vm_nidra_cache").toFile()
        val mockContext = mockk<Context>(relaxed = true)
        val container = AbhyasContainer(
            appContext = mockContext,
            store = store,
            customAudioDriver = audioDriver,
            customHapticDriver = NoOpHapticDriver(),
            customYogaNidraTrackRepository = YogaNidraTrackRepository(
                storageDir = nidraCacheDir,
                ioDispatcher = testDispatcher,
            ),
        )
        viewModel = AbhyasViewModel(
            container = container,
            clock = clock,
            tickerDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        nidraCacheDir.deleteRecursively()
    }

    @Test
    fun `initial load populates morning and night default circuits plus pranayama and dhyan catalogs`() = runTest {
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(4, state.morningCircuit.size)
        assertEquals(3, state.nightCircuit.size)
        assertEquals(6, state.pranayamaExercises.size)
        assertEquals(5, state.dhyanExercises.size)
    }

    @Test
    fun `editing morning circuit reorders, adds, configures, removes, persists and resets cleanly`() = runTest {
        advanceUntilIdle()

        viewModel.openCircuitEditor(CircuitSlot.MORNING)
        val firstBefore = viewModel.uiState.value.editor.draftSteps.first().id
        val secondBefore = viewModel.uiState.value.editor.draftSteps[1].id

        // Move step 0 down to index 1
        viewModel.moveDraftStep(0, 1)
        assertEquals(secondBefore, viewModel.uiState.value.editor.draftSteps.first().id)
        assertEquals(firstBefore, viewModel.uiState.value.editor.draftSteps[1].id)

        // Add Trataka to circuit
        viewModel.addExerciseToDraft("trataka")
        assertEquals(5, viewModel.uiState.value.editor.draftSteps.size)

        // Configure step 0 (nadi_shodhana) rounds & voice/sound mode -> duration auto-syncs cleanly
        viewModel.openCircuitStepConfig(0)
        val target = viewModel.uiState.value.activeConfigTarget as ConfigTarget.CircuitStep
        viewModel.applyConfigToCircuitStep(
            target.exercise.copy(
                ratio = listOf(4, 0, 8, 0),
                rounds = 10,
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = SoundPalette.FLUTE_HARMONIC,
            ),
        )
        val expectedNadiSeconds = 10 * 2 * (4 + 0 + 8 + 0) // 240s exact
        assertEquals(expectedNadiSeconds, viewModel.uiState.value.editor.draftSteps.first().durationSeconds)
        assertEquals(GuidanceMode.SOUND_ONLY.key, viewModel.uiState.value.editor.draftSteps.first().guidanceMode)

        // Delete last step and save persistently
        viewModel.removeDraftStep(4)
        assertEquals(4, viewModel.uiState.value.editor.draftSteps.size)

        viewModel.saveDraftCircuit()
        advanceUntilIdle()
        assertEquals(expectedNadiSeconds, viewModel.uiState.value.morningCircuit.first().durationSeconds)

        // Reload fresh ViewModel over same store to confirm persistence
        val reloaded = AbhyasViewModel(
            container = AbhyasContainer(
                appContext = mockk(relaxed = true),
                store = store,
                customAudioDriver = audioDriver,
                customHapticDriver = NoOpHapticDriver(),
            ),
            clock = clock,
            tickerDispatcher = testDispatcher,
        )
        advanceUntilIdle()
        assertEquals(expectedNadiSeconds, reloaded.uiState.value.morningCircuit.first().durationSeconds)

        // Reset restores defaults
        viewModel.openCircuitEditor(CircuitSlot.MORNING)
        viewModel.resetDraftCircuitToDefault()
        assertEquals("kapalbhati", viewModel.uiState.value.editor.draftSteps.first().id)
    }

    @Test
    fun `configuring individual pranayama enforces bahya invariant, starts player, and logs progress`() = runTest {
        advanceUntilIdle()
        val fixedDay = LocalDate.of(2026, 11, 30)

        viewModel.openExerciseConfig("nadi_shodhana")
        val target = viewModel.uiState.value.activeConfigTarget as ConfigTarget.StandaloneExercise

        // Deliberately pass bahya (12) > antar (4) to verify clamping invariant + synced duration
        val configured = target.exercise.copy(
            ratio = listOf(4, 4, 8, 12),
            rounds = 6,
            guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            soundPalette = SoundPalette.TEMPLE_BELL,
        )
        viewModel.saveAndStartExercise(configured)

        val savedExercise = viewModel.uiState.value.pranayamaExercises.first { it.id == "nadi_shodhana" }
        assertEquals(listOf(4, 4, 8, 4), savedExercise.ratio)
        assertEquals(6 * 2 * (4 + 4 + 8 + 4), savedExercise.resolvedDurationSeconds())

        val player = viewModel.uiState.value.player
        assertTrue(player.isActive)
        assertEquals(PracticePhase.PURAKA, player.phaseFrame?.phase)
        assertEquals(SoundPalette.TEMPLE_BELL, player.soundPalette)

        // Cycle guidance mode live in player
        viewModel.cyclePlayerGuidanceMode()
        assertEquals(GuidanceMode.SOUND_ONLY, viewModel.uiState.value.player.guidanceMode)

        // Safe release to natural breath opens minimal check-in
        viewModel.returnToNaturalBreathAndStop()
        assertFalse(viewModel.uiState.value.player.isActive)
        assertTrue(viewModel.uiState.value.player.isNaturalBreathReturn)
        assertNotNull(viewModel.uiState.value.pendingCheckin)

        viewModel.submitPostSessionCheckin("calm", "Peaceful morning breath", today = fixedDay)
        advanceUntilIdle()

        val after = viewModel.uiState.value
        assertNull(after.pendingCheckin)
        assertEquals(1, after.progress.totalSessions)
        assertTrue(after.progress.practicedEpochDays.contains(fixedDay.toEpochDay()))
        assertEquals(1, after.progress.rhythmDays)
        assertEquals(7, after.progress.weeklyBars.size)
    }

    @Test
    fun `naam japa mala reaches meru bell and supports custom mantra and stage switching`() = runTest {
        advanceUntilIdle()
        viewModel.addCustomMantra("So-Ham", "सोऽहम्")
        advanceUntilIdle()
        assertEquals("So-Ham", viewModel.uiState.value.selectedMantra.name)

        val japa = viewModel.uiState.value.dhyanExercises.first { it.id == "naam_jaap" }
        viewModel.saveAndStartExercise(
            japa.copy(
                durationMinutes = 5,
                mantraId = viewModel.uiState.value.selectedMantra.id,
                malaTargetBeads = 27,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            ),
        )

        assertEquals(PlayerMode.NAAM_JAPA, viewModel.uiState.value.player.mode)
        viewModel.selectPlayerJapaStage(JapaStage.MANASIKA)
        assertEquals(JapaStage.MANASIKA, viewModel.uiState.value.player.japaStage)

        repeat(27) { viewModel.tapMalaBead() }
        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.malaCurrentBead)
        assertEquals(1, viewModel.uiState.value.malaRoundsCompleted)
        assertTrue(audioDriver.playedBells.isNotEmpty())
    }

    @Test
    fun `minimal preferences persist default guidance mode, sound palette, and reminders`() = runTest {
        advanceUntilIdle()
        viewModel.updateDefaultGuidanceMode(GuidanceMode.SOUND_ONLY)
        viewModel.updateSoundPalette(SoundPalette.FLUTE_HARMONIC)
        viewModel.saveReminderSettings(
            ReminderSettings(
                morningEnabled = true,
                morningHour = 6,
                morningMinute = 30,
                bedtimeEnabled = true,
                bedtimeHour = 21,
                bedtimeMinute = 30,
            ),
        )
        advanceUntilIdle()

        val st = viewModel.uiState.value
        assertFalse(st.audioPreferences.voiceEnabled)
        assertTrue(st.audioPreferences.audioTonesEnabled)
        assertEquals(SoundPalette.FLUTE_HARMONIC, st.audioPreferences.soundPalette)
        assertEquals(2, st.scheduledReminders.size)
    }

    @Test
    fun `breath awareness standalone starts prana dharana mode cleanly`() = runTest {
        advanceUntilIdle()
        val dhyan = viewModel.uiState.value.dhyanExercises.first { it.id == "breath_awareness" }
        viewModel.saveAndStartExercise(
            dhyan.copy(
                durationMinutes = 10,
                breathAnchor = BreathAnchor.NAVEL,
                guidanceMode = GuidanceMode.SILENT,
            ),
        )

        val player = viewModel.uiState.value.player
        assertTrue(player.isActive)
        assertEquals(PlayerMode.PRANA_DHARANA, player.mode)
        assertEquals(BreathAnchor.NAVEL, player.dharanaAnchor)
        assertEquals(GuidanceMode.SILENT, player.guidanceMode)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `yoga nidra downloads from R2 once, plays cached file offline, and falls back cleanly when offline`() = runTest {
        var downloads = 0
        var offline = false
        val vm = AbhyasViewModel(
            container = AbhyasContainer(
                appContext = mockk(relaxed = true),
                store = store,
                customAudioDriver = audioDriver,
                customHapticDriver = NoOpHapticDriver(),
                customYogaNidraTrackRepository = YogaNidraTrackRepository(
                    storageDir = nidraCacheDir,
                    ioDispatcher = testDispatcher,
                    downloader = { _, partFile, onProgress ->
                        downloads++
                        if (offline) throw IOException("No network")
                        onProgress(0.6f)
                        partFile.writeBytes(ByteArray(1024) { 1 })
                        onProgress(1.0f)
                    },
                ),
            ),
            clock = clock,
            tickerDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        // 1. First play of 10m downloads and caches locally
        val nightNidraStep = vm.uiState.value.nightCircuit.last()
        vm.startCycleSession("Night Nidra Check", listOf(nightNidraStep))
        testDispatcher.scheduler.advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()

        assertEquals(1, downloads)
        assertTrue(audioDriver.playedTracks.last().endsWith("yoga_nidra_10m.mp3"))
        assertTrue(10 in vm.uiState.value.downloadedNidraDurations)
        assertFalse(vm.uiState.value.player.isDownloadingAudio)
        vm.closePlayerWithoutCheckin()
        advanceUntilIdle()

        // 2. Subsequent play when offline uses the locally stored file without downloading
        offline = true
        val nidraExercise = vm.uiState.value.dhyanExercises.first { it.id == "yoga_nidra" }
        vm.saveAndStartExercise(nidraExercise.copy(durationMinutes = 10, guidanceMode = GuidanceMode.VOICE_AND_SOUND))
        testDispatcher.scheduler.advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, downloads)
        assertNull(vm.uiState.value.player.audioDownloadNotice)
        assertTrue(vm.uiState.value.player.yogaNidraStage.contains("Savasana"))
        vm.closePlayerWithoutCheckin()
        advanceUntilIdle()

        // 3. Uncached 30m track while offline falls back smoothly to ambient soundscape
        vm.saveAndStartExercise(nidraExercise.copy(durationMinutes = 30, guidanceMode = GuidanceMode.VOICE_AND_SOUND))
        testDispatcher.scheduler.advanceTimeBy(100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals("audio/ambient/ambient_drone.mp3", audioDriver.playedTracks.last())
        assertNotNull(vm.uiState.value.player.audioDownloadNotice)
        vm.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `kapalbhati fires opening lead-in, ticks strictly on active strokes, and stays silent during hold`() = runTest {
        advanceUntilIdle()
        val kapal = viewModel.uiState.value.pranayamaExercises.first { it.id == "kapalbhati" }
        viewModel.saveAndStartExercise(
            kapal.copy(
                durationMinutes = 2,
                strokesPerRound = 10,
                ratio = listOf(0, 0, 0, 6),
                rounds = 2,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            ),
        )

        // Opening 5-second "Let's begin" lead-in
        assertTrue(viewModel.uiState.value.player.isTransitioning)
        assertEquals(5, viewModel.uiState.value.player.transitionSecondsLeft)
        assertTrue(audioDriver.playedVoices.any { it.endsWith("voice_lets_begin.wav") })

        // Advance through 5s lead-in -> starts Stroke 1 cleanly
        testDispatcher.scheduler.advanceTimeBy(5_000L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(viewModel.uiState.value.player.isTransitioning)
        assertEquals(PracticePhase.RECHAKA, viewModel.uiState.value.player.phaseFrame?.phase)
        assertTrue(audioDriver.tickCount >= 1)

        // Advance remaining 9 strokes (total 10 active strokes) -> then enter 6s Bahir Kumbhaka hold
        testDispatcher.scheduler.advanceTimeBy(9_000L)
        testDispatcher.scheduler.runCurrent()
        val ticksAfterStrokes = audioDriver.tickCount
        assertEquals(10, ticksAfterStrokes)

        // Advance 4 seconds into Bahir Kumbhaka (Hold Empty) -> ZERO ticks must fire during hold!
        testDispatcher.scheduler.advanceTimeBy(4_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(PracticePhase.BAHYA_KUMBHAKA, viewModel.uiState.value.player.phaseFrame?.phase)
        assertEquals(ticksAfterStrokes, audioDriver.tickCount)
        assertTrue(audioDriver.playedVoices.any { it.endsWith("voice_exhale_empty.wav") })

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `trataka cycles alternate open-eye gaze and closed-eye rest with voice cues`() = runTest {
        advanceUntilIdle()
        val trataka = viewModel.uiState.value.dhyanExercises.first { it.id == "trataka" }
        viewModel.saveAndStartExercise(
            trataka.copy(
                tratakaOpenSeconds = 30,
                tratakaClosedSeconds = 30,
                rounds = 2,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            ),
        )

        assertEquals(120, viewModel.uiState.value.player.stepDurationSeconds)
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Cycle 1 of 2"))
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Bahiranga"))

        // Advance past 5s lead-in + 30s open gaze -> transitions to Antaranga (eyes closed)
        testDispatcher.scheduler.advanceTimeBy(35_000L)
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Cycle 1 of 2"))
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Antaranga"))
        assertTrue(audioDriver.playedVoices.any { it.endsWith("voice_trataka_close.wav") })

        // Advance 30s closed rest -> Cycle 2 open gaze begins
        testDispatcher.scheduler.advanceTimeBy(30_000L)
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Cycle 2 of 2"))
        assertTrue(viewModel.uiState.value.player.yogaNidraStage.contains("Bahiranga"))

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `naam japa fixed chant mode starts directly in selected stage`() = runTest {
        advanceUntilIdle()
        val japa = viewModel.uiState.value.dhyanExercises.first { it.id == "naam_jaap" }
        viewModel.saveAndStartExercise(
            japa.copy(
                japaChantMode = "manasika",
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            ),
        )

        assertEquals(PlayerMode.NAAM_JAPA, viewModel.uiState.value.player.mode)
        assertEquals(JapaStage.MANASIKA, viewModel.uiState.value.player.japaStage)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `selecting naam japa stage manually persists across subsequent timer ticks`() = runTest {
        advanceUntilIdle()
        val japa = viewModel.uiState.value.dhyanExercises.first { it.id == "naam_jaap" }
        viewModel.saveAndStartExercise(japa.copy(durationMinutes = 5, japaChantMode = "progressive"))

        assertEquals(JapaStage.VAIKHARI, viewModel.uiState.value.player.japaStage)

        viewModel.selectPlayerJapaStage(JapaStage.UPAMSHU)
        assertEquals(JapaStage.UPAMSHU, viewModel.uiState.value.player.japaStage)

        // Advance several seconds — stage must stay UPAMSHU and not snap back to VAIKHARI
        testDispatcher.scheduler.advanceTimeBy(3_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(JapaStage.UPAMSHU, viewModel.uiState.value.player.japaStage)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `skipCurrentStep immediately activates next circuit step including breath awareness`() = runTest {
        advanceUntilIdle()
        viewModel.startCircuit(CircuitSlot.MORNING)
        val firstNonce = viewModel.uiState.value.player.launchNonce
        assertEquals("kapalbhati", viewModel.uiState.value.player.primaryPracticeId)
        assertTrue(viewModel.uiState.value.player.isTransitioning)

        // Skip from opening lead-in directly to step 1 (Nadi Shodhana)
        viewModel.skipCurrentStep()
        assertEquals(1, viewModel.uiState.value.player.currentStepIndex)
        assertEquals("nadi_shodhana", viewModel.uiState.value.player.primaryPracticeId)
        assertFalse(viewModel.uiState.value.player.isTransitioning)

        // Skip to Bhramari, then to Breath Dhyan (step 3)
        viewModel.skipCurrentStep()
        assertEquals("bhramari", viewModel.uiState.value.player.primaryPracticeId)
        viewModel.skipCurrentStep()
        assertEquals("breath_awareness", viewModel.uiState.value.player.primaryPracticeId)
        assertTrue(viewModel.uiState.value.player.dharanaPrompt.isNotBlank())

        // Starting a new circuit while already active increments launchNonce so UI navigates to player
        viewModel.startCircuit(CircuitSlot.NIGHT)
        assertTrue(viewModel.uiState.value.player.launchNonce > firstNonce)
        assertTrue(viewModel.uiState.value.player.isActive)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `cycling player guidance mode to silent pauses track and unmuting resumes without killing audio`() = runTest {
        advanceUntilIdle()
        val nadi = viewModel.uiState.value.pranayamaExercises.first { it.id == "nadi_shodhana" }
        viewModel.saveAndStartExercise(nadi.copy(guidanceMode = GuidanceMode.VOICE_AND_SOUND))

        val stopAllBefore = audioDriver.stoppedCount
        assertFalse(audioDriver.paused)

        // VOICE_AND_SOUND -> SOUND_ONLY -> SILENT
        viewModel.cyclePlayerGuidanceMode()
        assertEquals(GuidanceMode.SOUND_ONLY, viewModel.uiState.value.player.guidanceMode)
        viewModel.cyclePlayerGuidanceMode()
        assertEquals(GuidanceMode.SILENT, viewModel.uiState.value.player.guidanceMode)
        assertTrue(audioDriver.paused)
        assertEquals(stopAllBefore, audioDriver.stoppedCount) // Did not destroy trackPlayer

        // SILENT -> VOICE_AND_SOUND resumes ambient track cleanly
        viewModel.cyclePlayerGuidanceMode()
        assertEquals(GuidanceMode.VOICE_AND_SOUND, viewModel.uiState.value.player.guidanceMode)
        assertFalse(audioDriver.paused)

        // Audio focus interruption pauses session cleanly
        viewModel.pauseForAudioInterruption()
        assertTrue(viewModel.uiState.value.player.isPaused)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }

    @Test
    fun `preferences voice and bells toggles apply to standalone exercises and circuits`() = runTest {
        advanceUntilIdle()
        // Disable voice cues globally in Preferences
        viewModel.toggleVoiceEnabled()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.audioPreferences.voiceEnabled)

        val nadi = viewModel.uiState.value.pranayamaExercises.first { it.id == "nadi_shodhana" }
        assertEquals(GuidanceMode.SOUND_ONLY, nadi.guidanceMode)

        // Disable bells too -> everything becomes SILENT
        viewModel.toggleBellsEnabled()
        advanceUntilIdle()
        viewModel.startCircuit(CircuitSlot.MORNING)
        assertEquals(GuidanceMode.SILENT, viewModel.uiState.value.player.guidanceMode)

        viewModel.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }
}
