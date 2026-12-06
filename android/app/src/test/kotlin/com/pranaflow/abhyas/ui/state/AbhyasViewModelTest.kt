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

        // Configure step 0 duration and voice/sound mode
        viewModel.openCircuitStepConfig(0)
        val target = viewModel.uiState.value.activeConfigTarget as ConfigTarget.CircuitStep
        viewModel.applyConfigToCircuitStep(
            target.exercise.copy(
                durationMinutes = 9,
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = SoundPalette.FLUTE_HARMONIC,
            ),
        )
        assertEquals(9 * 60, viewModel.uiState.value.editor.draftSteps.first().durationSeconds)
        assertEquals(GuidanceMode.SOUND_ONLY.key, viewModel.uiState.value.editor.draftSteps.first().guidanceMode)

        // Delete last step and save persistently
        viewModel.removeDraftStep(4)
        assertEquals(4, viewModel.uiState.value.editor.draftSteps.size)

        viewModel.saveDraftCircuit()
        advanceUntilIdle()
        assertEquals(9 * 60, viewModel.uiState.value.morningCircuit.first().durationSeconds)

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
        assertEquals(9 * 60, reloaded.uiState.value.morningCircuit.first().durationSeconds)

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

        // Deliberately pass bahya (12) > antar (4) to verify clamping invariant
        val configured = target.exercise.copy(
            durationMinutes = 8,
            ratio = listOf(4, 4, 8, 12),
            guidanceMode = GuidanceMode.VOICE_AND_SOUND,
            soundPalette = SoundPalette.TEMPLE_BELL,
        )
        viewModel.saveAndStartExercise(configured)

        val savedExercise = viewModel.uiState.value.pranayamaExercises.first { it.id == "nadi_shodhana" }
        assertEquals(listOf(4, 4, 8, 4), savedExercise.ratio)
        assertEquals(8, savedExercise.durationMinutes)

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
        assertEquals("audio/yoga_nidra_ambient.wav", audioDriver.playedTracks.last())
        assertNotNull(vm.uiState.value.player.audioDownloadNotice)
        vm.closePlayerWithoutCheckin()
        advanceUntilIdle()
    }
}
