package com.pranaflow.abhyas.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pranaflow.abhyas.core.audio.BellType
import com.pranaflow.abhyas.core.di.AbhyasContainer
import com.pranaflow.abhyas.core.reminder.ReminderScheduler
import com.pranaflow.abhyas.core.reminder.ScheduledReminder
import com.pranaflow.abhyas.core.service.PracticePlaybackService
import com.pranaflow.abhyas.data.models.AudioPreferences
import com.pranaflow.abhyas.data.models.CustomMantra
import com.pranaflow.abhyas.data.models.ReminderSettings
import com.pranaflow.abhyas.data.models.SessionRecord
import com.pranaflow.abhyas.data.repositories.YogaNidraTrackResolution
import com.pranaflow.abhyas.engine.clock.MonotonicClock
import com.pranaflow.abhyas.engine.clock.SystemMonotonicClock
import com.pranaflow.abhyas.engine.config.PracticeConfig
import com.pranaflow.abhyas.engine.config.SeedConfig
import com.pranaflow.abhyas.engine.meditation.BreathAnchor
import com.pranaflow.abhyas.engine.meditation.DigitalMalaEngine
import com.pranaflow.abhyas.engine.meditation.JapaStage
import com.pranaflow.abhyas.engine.meditation.PranaDharanaEngine
import com.pranaflow.abhyas.engine.meditation.ProgressiveJapaEngine
import com.pranaflow.abhyas.engine.player.AudioGuidanceEngine
import com.pranaflow.abhyas.engine.player.CycleSequencer
import com.pranaflow.abhyas.engine.player.CycleStepItem
import com.pranaflow.abhyas.engine.player.PlayerEngine
import com.pranaflow.abhyas.engine.player.PracticePhase
import com.pranaflow.abhyas.engine.player.PracticePhaseFrame
import com.pranaflow.abhyas.engine.player.SoundPalette
import com.pranaflow.abhyas.engine.player.YogaNidraPlayer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class CircuitSlot { MORNING, NIGHT }

enum class ExploreCategory { PRANAYAMA, DHYAN }

enum class GuidanceMode(val key: String, val label: String, val shortLabel: String) {
    VOICE_AND_SOUND("voice_sound", "Voice + Sound", "Voice"),
    SOUND_ONLY("sound_only", "Sound Only", "Bowl"),
    SILENT("silent", "Silent", "Silent");

    fun toWeaningStage(): Int = when (this) {
        VOICE_AND_SOUND -> 1
        SOUND_ONLY -> 3
        SILENT -> 4
    }

    companion object {
        fun fromKey(key: String?): GuidanceMode =
            entries.firstOrNull { it.key == key } ?: VOICE_AND_SOUND
    }
}

data class ExerciseConfigModel(
    val id: String,
    val title: String,
    val essence: String,
    val category: ExploreCategory,
    val durationMinutes: Int,
    val isPranayamaWithPacer: Boolean,
    val ratio: List<Int> = listOf(4, 0, 8, 0), // [puraka, antar, rechaka, bahya]
    val strokesPerRound: Int = 30,
    val rounds: Int = 3,
    val strokePaceBpm: Int = 60,
    val mudra: String = "Jnana Mudra",
    val styleOption: String = "Sheetali",
    val breathAnchor: BreathAnchor = BreathAnchor.NOSTRILS,
    val mantraId: String = "om_namah_shivaya",
    val japaChantMode: String = "progressive", // progressive | vaikhari | upamshu | manasika
    val malaTargetBeads: Int = 108,
    val tratakaOpenSeconds: Int = 60,
    val tratakaClosedSeconds: Int = 60,
    val antarMounaStages: Int = 3,
    val guidanceMode: GuidanceMode = GuidanceMode.VOICE_AND_SOUND,
    val soundPalette: SoundPalette = SoundPalette.SINGING_BOWL,
    val hapticsEnabled: Boolean = true,
    val techniqueTip: String = "",
) {
    val isCycleDriven: Boolean
        get() = id in CYCLE_DRIVEN_IDS

    fun resolvedDurationSeconds(): Int = if (isCycleDriven) {
        PlayerEngine.recommendedDurationSeconds(
            practiceId = id,
            ratio = ratio,
            strokesPerRound = strokesPerRound,
            totalRounds = rounds,
            strokePaceBpm = strokePaceBpm,
            tratakaOpenSeconds = tratakaOpenSeconds,
            tratakaClosedSeconds = tratakaClosedSeconds,
        )
    } else {
        durationMinutes.coerceAtLeast(1) * 60
    }

    fun formattedDuration(): String = formatDurationCompact(resolvedDurationSeconds())

    fun conciseConfigTag(): String = when (id) {
        "nadi_shodhana" -> {
            val r = if (ratio[3] > 0) "${ratio[0]}:${ratio[1]}:${ratio[2]}:${ratio[3]}"
            else if (ratio[1] > 0) "${ratio[0]}:${ratio[1]}:${ratio[2]}"
            else "${ratio[0]}:${ratio[2]}"
            "$r · $rounds rnds"
        }
        "kapalbhati", "bhastrika" -> "${strokesPerRound}×${rounds} · ${formattedDuration()}"
        "ujjayi" -> "${ratio[0]}:${ratio[2]} · $rounds cyc"
        "bhramari", "sheetali" -> "$rounds cyc · ${formattedDuration()}"
        "trataka" -> "${tratakaOpenSeconds}s/${tratakaClosedSeconds}s × $rounds"
        "antar_mouna" -> "${durationMinutes}m · ${antarMounaStages} stages"
        "naam_jaap" -> {
            val beadLbl = if (malaTargetBeads > 0) "$malaTargetBeads" else "${durationMinutes}m"
            "$beadLbl · ${audioShortLabel()}"
        }
        else -> "${durationMinutes}m · ${audioShortLabel()}"
    }

    fun stepConfigSummary(): String = when (id) {
        "nadi_shodhana" -> {
            val r = if (ratio[3] > 0) "${ratio[0]}:${ratio[1]}:${ratio[2]}:${ratio[3]}"
            else if (ratio[1] > 0) "${ratio[0]}:${ratio[1]}:${ratio[2]}"
            else "${ratio[0]}:${ratio[2]}"
            "$r · $rounds full rounds"
        }
        "kapalbhati" -> "$strokesPerRound strokes × $rounds @ $strokePaceBpm bpm"
        "bhastrika" -> "$strokesPerRound bellows × $rounds @ $strokePaceBpm bpm"
        "ujjayi" -> "${ratio[0]}:${ratio[2]} · $rounds cycles"
        "bhramari" -> "$mudra · $rounds cycles"
        "sheetali" -> "$styleOption · $rounds cycles"
        "naam_jaap" -> if (malaTargetBeads > 0) "$malaTargetBeads-bead mantra flow" else "Free mantra flow"
        "breath_awareness" -> when (breathAnchor) {
            BreathAnchor.NOSTRILS -> "Nostril awareness"
            BreathAnchor.NAVEL -> "Navel awareness"
            BreathAnchor.CHEST -> "Heart awareness"
            BreathAnchor.SPONTANEOUS_PAUSE -> "Natural pause stillness"
        }
        "yoga_nidra" -> "Guided deep rest"
        "trataka" -> "${tratakaOpenSeconds}s gaze / ${tratakaClosedSeconds}s rest × $rounds"
        "antar_mouna" -> "$antarMounaStages-stage silent witness"
        else -> essence
    }

    fun audioShortLabel(): String = when (guidanceMode) {
        GuidanceMode.VOICE_AND_SOUND -> "Voice"
        GuidanceMode.SOUND_ONLY -> when (soundPalette) {
            SoundPalette.SINGING_BOWL -> "Bowl"
            SoundPalette.TEMPLE_BELL -> "Bell"
            SoundPalette.FLUTE_HARMONIC -> "Flute"
            SoundPalette.WOODBLOCK -> "Chime"
        }
        GuidanceMode.SILENT -> "Silent"
    }

    fun toCycleStepItem(): CycleStepItem = CycleStepItem(
        id = id,
        title = title,
        subtitle = stepConfigSummary(),
        durationSeconds = resolvedDurationSeconds(),
        ratio = if (isPranayamaWithPacer) ratio else null,
        strokes = if (id == "kapalbhati" || id == "bhastrika") strokesPerRound else null,
        rounds = if (isCycleDriven) rounds else null,
        strokePaceBpm = if (id == "kapalbhati" || id == "bhastrika") strokePaceBpm else null,
        mudra = mudra,
        mantraId = if (id == "naam_jaap") mantraId else null,
        japaChantMode = if (id == "naam_jaap") japaChantMode else null,
        breathAnchor = if (id == "breath_awareness") breathAnchor.name else null,
        guidanceMode = guidanceMode.key,
        soundPalette = soundPalette.name,
        malaTargetBeads = if (id == "naam_jaap") malaTargetBeads else null,
        styleOption = if (id == "sheetali") styleOption else null,
        tratakaOpenSeconds = if (id == "trataka") tratakaOpenSeconds else null,
        tratakaClosedSeconds = if (id == "trataka") tratakaClosedSeconds else null,
        antarMounaStages = if (id == "antar_mouna") antarMounaStages else null,
        isPranayamaWithPacer = isPranayamaWithPacer,
    )

    companion object {
        val CYCLE_DRIVEN_IDS: Set<String> = setOf(
            "nadi_shodhana",
            "kapalbhati",
            "ujjayi",
            "bhramari",
            "sheetali",
            "bhastrika",
            "trataka",
        )

        fun formatDurationCompact(totalSeconds: Int): String {
            val clamped = totalSeconds.coerceAtLeast(1)
            val mins = clamped / 60
            val secs = clamped % 60
            return when {
                mins == 0 -> "${secs}s"
                secs == 0 -> "${mins}m"
                else -> "${mins}m ${secs}s"
            }
        }
    }
}

sealed class ConfigTarget {
    data class StandaloneExercise(val exercise: ExerciseConfigModel) : ConfigTarget()
    data class CircuitStep(val slot: CircuitSlot, val stepIndex: Int, val exercise: ExerciseConfigModel) : ConfigTarget()
}

data class CircuitEditorState(
    val slot: CircuitSlot = CircuitSlot.MORNING,
    val draftSteps: List<CycleStepItem> = emptyList(),
) {
    val totalMinutes: Int
        get() = (draftSteps.sumOf { it.durationSeconds } / 60).coerceAtLeast(1)
}

data class DayMinutesBar(
    val dayInitial: String,
    val epochDay: Long,
    val minutes: Int,
    val isToday: Boolean,
)

data class ProgressSnapshot(
    val totalMinutes: Int = 0,
    val totalSessions: Int = 0,
    val rhythmDays: Int = 0,
    val practicedEpochDays: Set<Long> = emptySet(),
    val displayedMonth: YearMonth = YearMonth.now(),
    val weeklyBars: List<DayMinutesBar> = emptyList(),
    val weeklyTotalMinutes: Int = 0,
    val weeklyAverageMinutes: Int = 0,
    val recentSessions: List<SessionRecord> = emptyList(),
)

enum class PlayerMode { PRANAYAMA_OR_CYCLE, NAAM_JAPA, PRANA_DHARANA, YOGA_NIDRA }

data class PlayerUiState(
    val isActive: Boolean = false,
    val launchNonce: Int = 0,
    val mode: PlayerMode = PlayerMode.PRANAYAMA_OR_CYCLE,
    val sessionName: String = "",
    val stepTitle: String = "",
    val circuitContextLabel: String = "",
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isCompleted: Boolean = false,
    val isNaturalBreathReturn: Boolean = false,
    val isTransitioning: Boolean = false,
    val transitionSecondsLeft: Int = 0,
    val transitionCompletedTitle: String = "",
    val transitionNextTitle: String = "",
    val transitionMudraGuidance: String = "",
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 1,
    val elapsedStepSeconds: Int = 0,
    val stepDurationSeconds: Int = 60,
    val totalElapsedSeconds: Int = 0,
    val totalCycleDurationSeconds: Int = 60,
    val phaseFrame: PracticePhaseFrame? = null,
    val japaStage: JapaStage = JapaStage.VAIKHARI,
    val japaInstruction: String = "",
    val selectedMantra: CustomMantra? = null,
    val dharanaAnchor: BreathAnchor = BreathAnchor.NOSTRILS,
    val dharanaPrompt: String = "",
    val yogaNidraStage: String = "",
    val isDownloadingAudio: Boolean = false,
    val audioDownloadProgress: Float? = null,
    val audioDownloadNotice: String? = null,
    val guidanceMode: GuidanceMode = GuidanceMode.VOICE_AND_SOUND,
    val soundPalette: SoundPalette = SoundPalette.SINGING_BOWL,
    val hapticsEnabled: Boolean = true,
    val primaryPracticeId: String = "nadi_shodhana",
    val isPranayamaStep: Boolean = true,
) {
    val overallProgress: Float
        get() = if (totalCycleDurationSeconds > 0) {
            (totalElapsedSeconds.toFloat() / totalCycleDurationSeconds.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class PendingCheckinSession(
    val practiceId: String,
    val practiceName: String,
    val durationSeconds: Int,
)

data class AbhyasUiState(
    val isLoading: Boolean = true,
    val config: PracticeConfig = SeedConfig.defaultConfig,
    val selectedCircuitSlot: CircuitSlot = defaultCircuitSlotForNow(),
    val morningCircuit: List<CycleStepItem> = emptyList(),
    val nightCircuit: List<CycleStepItem> = emptyList(),
    val exploreCategory: ExploreCategory = ExploreCategory.PRANAYAMA,
    val exercises: List<ExerciseConfigModel> = emptyList(),
    val editor: CircuitEditorState = CircuitEditorState(),
    val activeConfigTarget: ConfigTarget? = null,
    val mantras: List<CustomMantra> = emptyList(),
    val selectedMantra: CustomMantra = CustomMantra("om_namah_shivaya", "Om Namah Shivaya", "ॐ नमः शिवाय", "Oṁ Namaḥ Śivāya"),
    val malaTargetBeads: Int = 108,
    val malaCurrentBead: Int = 0,
    val malaRoundsCompleted: Int = 0,
    val audioPreferences: AudioPreferences = AudioPreferences(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val scheduledReminders: List<ScheduledReminder> = emptyList(),
    val downloadedNidraDurations: Set<Int> = emptySet(),
    val progress: ProgressSnapshot = ProgressSnapshot(),
    val player: PlayerUiState = PlayerUiState(),
    val pendingCheckin: PendingCheckinSession? = null,
    val statusBanner: String? = null,
) {
    val activeCircuitSteps: List<CycleStepItem>
        get() = if (selectedCircuitSlot == CircuitSlot.MORNING) morningCircuit else nightCircuit

    val pranayamaExercises: List<ExerciseConfigModel>
        get() = exercises.filter { it.category == ExploreCategory.PRANAYAMA }

    val dhyanExercises: List<ExerciseConfigModel>
        get() = exercises.filter { it.category == ExploreCategory.DHYAN }
}

private fun defaultCircuitSlotForNow(): CircuitSlot {
    val hour = LocalTime.now().hour
    return if (hour in 4..16) CircuitSlot.MORNING else CircuitSlot.NIGHT
}

class AbhyasViewModel(
    private val container: AbhyasContainer,
    private val clock: MonotonicClock = SystemMonotonicClock,
    private val onStartForeground: () -> Unit = {},
    private val onUpdateForeground: (title: String, isPaused: Boolean) -> Unit = { _, _ -> },
    private val onStopForeground: () -> Unit = {},
    private val onSyncReminders: (ReminderSettings) -> Unit = {},
    private val tickerDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AbhyasUiState())
    val uiState: StateFlow<AbhyasUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var strokePulseJob: Job? = null
    private var activeStrokeIntervalMs: Long = 0L
    private var nidraDownloadJob: Job? = null
    private var cycleSequencer: CycleSequencer? = null
    private var playerEngine: PlayerEngine? = null
    private var guidanceEngine: AudioGuidanceEngine? = null
    private var japaEngine: ProgressiveJapaEngine? = null
    private var dharanaEngine: PranaDharanaEngine? = null
    private var yogaNidraPlayer: YogaNidraPlayer? = null
    private var malaEngine: DigitalMalaEngine = DigitalMalaEngine()
    private var lastPhaseKey: String? = null
    private var lastActivatedStepIndex: Int = -1
    private var activeCycleSessionTitle: String = ""
    private var openingLeadInSeconds: Int = 0
    private var lastTratakaStateKey: String? = null
    private var antarMounaStageIndex: Int = 0
    private var activeStepTanpuraStarted: Boolean = false

    init {
        container.audioFocusInterruptedHandler = { pauseForAudioInterruption() }
        refreshAll()
    }

    fun refreshAll(today: LocalDate = LocalDate.now()) {
        viewModelScope.launch {
            val config = container.configRepository.getActiveConfig()
            val audioPrefs = container.userRepository.loadAudioPreferences()
            val reminders = container.userRepository.loadReminderSettings()
            val sessions = container.sessionRepository.getSessions()
            val mantras = container.mantraAndRoutineRepository.getAllMantras()
            val savedMantra = container.mantraAndRoutineRepository.getSelectedMantra()
            val malaBeads = container.mantraAndRoutineRepository.getMalaBeadCount()
            val malaRounds = container.mantraAndRoutineRepository.getMalaRoundsCompleted()
            val savedExerciseOverrides = container.mantraAndRoutineRepository.getSavedExerciseConfigs()

            malaEngine = DigitalMalaEngine(
                initialBeadCount = malaBeads,
                initialRoundsCompleted = malaRounds,
                targetBeads = _uiState.value.malaTargetBeads,
            )

            syncAudioPreferencesToDrivers(audioPrefs)

            val builtExercises = buildExerciseCatalog(
                config = config,
                defaultAudio = audioPrefs,
                defaultMantraId = savedMantra.id,
                overrides = savedExerciseOverrides,
            )

            val morningSteps = container.mantraAndRoutineRepository.getMorningCircuit()
                ?: buildDefaultMorningCircuit(config, audioPrefs)
            val nightSteps = container.mantraAndRoutineRepository.getNightCircuit()
                ?: buildDefaultNightCircuit(audioPrefs, savedMantra.id)

            val displayedMonth = _uiState.value.progress.displayedMonth
            val progressSnap = computeProgressSnapshot(
                sessions = sessions,
                today = today,
                displayedMonth = displayedMonth,
            )

            _uiState.update { prev ->
                prev.copy(
                    isLoading = false,
                    config = config,
                    morningCircuit = morningSteps,
                    nightCircuit = nightSteps,
                    exercises = builtExercises,
                    mantras = mantras,
                    selectedMantra = savedMantra,
                    malaCurrentBead = malaEngine.currentBead,
                    malaRoundsCompleted = malaEngine.roundsCompleted,
                    audioPreferences = audioPrefs,
                    reminderSettings = reminders,
                    scheduledReminders = ReminderScheduler.computeEnabledReminders(reminders),
                    downloadedNidraDurations = container.yogaNidraTrackRepository.downloadedTrackDurations(),
                    progress = progressSnap,
                )
            }
        }
    }

    // --- Today & Circuit Controls ---

    fun selectCircuitSlot(slot: CircuitSlot) {
        _uiState.update { it.copy(selectedCircuitSlot = slot) }
    }

    fun openCircuitEditor(slot: CircuitSlot = _uiState.value.selectedCircuitSlot) {
        val steps = if (slot == CircuitSlot.MORNING) {
            _uiState.value.morningCircuit
        } else {
            _uiState.value.nightCircuit
        }
        _uiState.update {
            it.copy(
                editor = CircuitEditorState(
                    slot = slot,
                    draftSteps = steps,
                ),
            )
        }
    }

    fun selectEditorSlot(slot: CircuitSlot) {
        val steps = if (slot == CircuitSlot.MORNING) {
            _uiState.value.morningCircuit
        } else {
            _uiState.value.nightCircuit
        }
        _uiState.update {
            it.copy(
                editor = CircuitEditorState(
                    slot = slot,
                    draftSteps = steps,
                ),
            )
        }
    }

    fun moveDraftStep(index: Int, delta: Int) {
        _uiState.update { state ->
            val list = state.editor.draftSteps.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@update state
            val moved = list.removeAt(index)
            list.add(target, moved)
            state.copy(editor = state.editor.copy(draftSteps = list))
        }
    }

    fun removeDraftStep(index: Int) {
        _uiState.update { state ->
            val list = state.editor.draftSteps.toMutableList()
            if (list.size <= 1 || index !in list.indices) return@update state
            list.removeAt(index)
            state.copy(editor = state.editor.copy(draftSteps = list))
        }
    }

    fun addExerciseToDraft(exerciseId: String) {
        val model = _uiState.value.exercises.firstOrNull { it.id == exerciseId } ?: return
        val newStep = model.toCycleStepItem()
        _uiState.update { state ->
            state.copy(editor = state.editor.copy(draftSteps = state.editor.draftSteps + newStep))
        }
    }

    fun openCircuitStepConfig(stepIndex: Int) {
        val state = _uiState.value
        val step = state.editor.draftSteps.getOrNull(stepIndex) ?: return
        val base = state.exercises.firstOrNull { it.id == step.id } ?: fallbackExerciseForStep(step, state.audioPreferences)
        val merged = mergeStepIntoExercise(base, step, state.audioPreferences)
        _uiState.update {
            it.copy(
                activeConfigTarget = ConfigTarget.CircuitStep(
                    slot = state.editor.slot,
                    stepIndex = stepIndex,
                    exercise = merged,
                ),
            )
        }
    }

    fun resetDraftCircuitToDefault() {
        val st = _uiState.value
        val defaults = if (st.editor.slot == CircuitSlot.MORNING) {
            buildDefaultMorningCircuit(st.config, st.audioPreferences)
        } else {
            buildDefaultNightCircuit(st.audioPreferences, st.selectedMantra.id)
        }
        _uiState.update {
            it.copy(
                editor = it.editor.copy(draftSteps = defaults),
                statusBanner = "Reset to default flow",
            )
        }
    }

    fun saveDraftCircuit() {
        val ed = _uiState.value.editor
        if (ed.draftSteps.isEmpty()) return
        viewModelScope.launch {
            if (ed.slot == CircuitSlot.MORNING) {
                container.mantraAndRoutineRepository.saveMorningCircuit(ed.draftSteps)
                _uiState.update {
                    it.copy(
                        selectedCircuitSlot = CircuitSlot.MORNING,
                        morningCircuit = ed.draftSteps,
                        statusBanner = "Morning circuit saved",
                    )
                }
            } else {
                container.mantraAndRoutineRepository.saveNightCircuit(ed.draftSteps)
                _uiState.update {
                    it.copy(
                        selectedCircuitSlot = CircuitSlot.NIGHT,
                        nightCircuit = ed.draftSteps,
                        statusBanner = "Night circuit saved",
                    )
                }
            }
        }
    }

    // --- Explore & Exercise Configuration ---

    fun selectExploreCategory(category: ExploreCategory) {
        _uiState.update { it.copy(exploreCategory = category) }
    }

    fun openExerciseConfig(exerciseId: String) {
        val exercise = _uiState.value.exercises.firstOrNull { it.id == exerciseId } ?: return
        _uiState.update {
            it.copy(activeConfigTarget = ConfigTarget.StandaloneExercise(exercise))
        }
    }

    fun clearActiveConfigTarget() {
        _uiState.update { it.copy(activeConfigTarget = null) }
    }

    fun saveAndStartExercise(configured: ExerciseConfigModel) {
        val safeModel = enforceRatioInvariants(configured)
        val step = safeModel.toCycleStepItem()
        viewModelScope.launch {
            container.mantraAndRoutineRepository.saveExerciseConfig(step)
            if (safeModel.id == "naam_jaap") {
                container.mantraAndRoutineRepository.setSelectedMantraId(safeModel.mantraId)
                setMalaTargetBeads(safeModel.malaTargetBeads)
            }
        }
        val chosenMantra = _uiState.value.mantras.firstOrNull { it.id == safeModel.mantraId }
            ?: _uiState.value.selectedMantra
        _uiState.update { state ->
            state.copy(
                exercises = state.exercises.map { if (it.id == safeModel.id) safeModel else it },
                selectedMantra = if (safeModel.id == "naam_jaap") chosenMantra else state.selectedMantra,
                activeConfigTarget = null,
            )
        }
        startStandaloneExercise(safeModel)
    }

    fun applyConfigToCircuitStep(configured: ExerciseConfigModel) {
        val target = _uiState.value.activeConfigTarget as? ConfigTarget.CircuitStep ?: return
        val safeModel = enforceRatioInvariants(configured)
        val updatedStep = safeModel.toCycleStepItem()
        _uiState.update { state ->
            val list = state.editor.draftSteps.toMutableList()
            if (target.stepIndex in list.indices) {
                list[target.stepIndex] = updatedStep
            }
            state.copy(
                editor = state.editor.copy(draftSteps = list),
                activeConfigTarget = null,
            )
        }
    }

    fun addCustomMantra(name: String, text: String) {
        if (name.isBlank() || text.isBlank()) return
        viewModelScope.launch {
            val id = "custom_${System.currentTimeMillis()}"
            val newMantra = CustomMantra(
                id = id,
                name = name.trim(),
                text = text.trim(),
                isCustom = true,
            )
            container.mantraAndRoutineRepository.saveCustomMantra(newMantra)
            container.mantraAndRoutineRepository.setSelectedMantraId(id)
            val all = container.mantraAndRoutineRepository.getAllMantras()
            _uiState.update {
                it.copy(
                    mantras = all,
                    selectedMantra = newMantra,
                )
            }
        }
    }

    // --- Progress Calendar Navigation ---

    fun shiftProgressMonth(deltaMonths: Long, today: LocalDate = LocalDate.now()) {
        val nextMonth = _uiState.value.progress.displayedMonth.plusMonths(deltaMonths)
        viewModelScope.launch {
            val sessions = container.sessionRepository.getSessions()
            val updated = computeProgressSnapshot(
                sessions = sessions,
                today = today,
                displayedMonth = nextMonth,
            )
            _uiState.update { it.copy(progress = updated) }
        }
    }

    // --- Active Player Lifecycle ---

    fun startCircuit(slot: CircuitSlot = _uiState.value.selectedCircuitSlot) {
        val steps = if (slot == CircuitSlot.MORNING) {
            _uiState.value.morningCircuit
        } else {
            _uiState.value.nightCircuit
        }
        val title = if (slot == CircuitSlot.MORNING) "Morning Circuit" else "Night Circuit"
        startCycleSession(title, steps)
    }

    fun startStandaloneExercise(exercise: ExerciseConfigModel) {
        val safe = enforceRatioInvariants(exercise)
        applyActiveAudioConfig(safe.guidanceMode, safe.soundPalette, safe.hapticsEnabled)

        when (safe.id) {
            "naam_jaap" -> startStandaloneJapa(
                durationMinutes = safe.durationMinutes,
                mantraId = safe.mantraId,
                targetBeads = safe.malaTargetBeads,
                chantMode = safe.japaChantMode,
                guidanceMode = safe.guidanceMode,
                palette = safe.soundPalette,
                haptics = safe.hapticsEnabled,
            )
            "breath_awareness" -> startStandaloneDharana(
                anchor = safe.breathAnchor,
                minutes = safe.durationMinutes,
                guidanceMode = safe.guidanceMode,
                palette = safe.soundPalette,
                haptics = safe.hapticsEnabled,
            )
            "yoga_nidra" -> startYogaNidra(
                minutes = safe.durationMinutes,
                guidanceMode = safe.guidanceMode,
                palette = safe.soundPalette,
                haptics = safe.hapticsEnabled,
            )
            else -> startCycleSession(
                sessionTitle = safe.title,
                steps = listOf(safe.toCycleStepItem()),
                overrideGuidance = safe.guidanceMode,
                overridePalette = safe.soundPalette,
                overrideHaptics = safe.hapticsEnabled,
            )
        }
    }

    fun startCycleSession(
        sessionTitle: String,
        steps: List<CycleStepItem>,
        overrideGuidance: GuidanceMode? = null,
        overridePalette: SoundPalette? = null,
        overrideHaptics: Boolean? = null,
    ) {
        val enabled = steps.filter { it.isEnabled }
        if (enabled.isEmpty()) return

        stopPlayerInternals()
        onStartForeground()
        onUpdateForeground(sessionTitle, false)

        val st = _uiState.value
        val firstStep = enabled.first()
        val activeGuidance = overrideGuidance ?: resolveStepGuidance(firstStep, st.audioPreferences)
        val activePalette = overridePalette ?: resolveStepPalette(firstStep, st.audioPreferences)
        val activeHaptics = overrideHaptics ?: st.audioPreferences.hapticsEnabled
        applyActiveAudioConfig(activeGuidance, activePalette, activeHaptics)

        val seq = CycleSequencer(steps = enabled, transitionDurationSeconds = 10, clock = clock)
        val pEngine = PlayerEngine(
            holdCapFractionOfCht = st.config.holdCapFractionOfCht,
            levelCapSeconds = 32,
            userChtSeconds = 60,
            bahyaCapSeconds = 24,
            clock = clock,
        )
        val gEngine = AudioGuidanceEngine(
            palette = activePalette,
            weaningStage = activeGuidance.toWeaningStage(),
        )

        cycleSequencer = seq
        playerEngine = pEngine
        guidanceEngine = gEngine
        japaEngine = null
        dharanaEngine = null
        yogaNidraPlayer = null
        lastPhaseKey = null
        lastActivatedStepIndex = 0
        activeCycleSessionTitle = sessionTitle
        lastTratakaStateKey = null
        antarMounaStageIndex = 0
        activeStepTanpuraStarted = false

        val initialFrame = computeStepFrame(pEngine, firstStep, 0)
        val firstMantra = firstStep.mantraId?.let { id -> st.mantras.firstOrNull { it.id == id } } ?: st.selectedMantra
        val useOpeningLeadIn = !isYogaNidraStep(firstStep) && !isJapaStep(firstStep)
        openingLeadInSeconds = if (useOpeningLeadIn) 5 else 0

        seq.start(
            onTransitionStart = { completed, next ->
                stopStrokePulseJob()
                yogaNidraPlayer?.stop()
                yogaNidraPlayer = null
                dharanaEngine = null
                japaEngine = null
                activeStepTanpuraStarted = false
                container.audioService.stopAll()
                val cue = gEngine.getCircuitTransitionCue()
                container.practiceAudioService.dispatchCue(cue, _uiState.value.player.guidanceMode.toWeaningStage())
                _uiState.update { cur ->
                    cur.copy(
                        player = cur.player.copy(
                            isTransitioning = true,
                            transitionSecondsLeft = seq.transitionRemainingSeconds,
                            transitionCompletedTitle = completed.title,
                            transitionNextTitle = next.title,
                            transitionMudraGuidance = CycleSequencer.getMudraAndPrepGuidance(next),
                            yogaNidraStage = "",
                        ),
                    )
                }
            },
            onCycleComplete = {
                val endCue = gEngine.startIntegrationBuffer()
                container.practiceAudioService.dispatchCue(endCue, _uiState.value.player.guidanceMode.toWeaningStage())
                finishPlayerIntoCheckin(
                    id = firstStep.id,
                    name = sessionTitle,
                    durationSeconds = seq.totalSecondsElapsed.coerceAtLeast(1),
                )
            },
        )
        pEngine.startTimer()

        var initialDharanaAnchor = BreathAnchor.NOSTRILS
        var initialDharanaPrompt = ""
        if (isJapaStep(firstStep)) {
            firstStep.malaTargetBeads?.let { setMalaTargetBeads(it) }
            japaEngine = ProgressiveJapaEngine(
                totalDurationSeconds = firstStep.durationSeconds,
                lockedStage = resolveLockedJapaStage(firstStep.japaChantMode),
            )
            val startCue = japaEngine!!.start()
            container.practiceAudioService.dispatchCue(startCue, activeGuidance.toWeaningStage())
            maybeStartAmbientTanpura(firstStep.id, activeGuidance)
            activeStepTanpuraStarted = true
        } else if (isYogaNidraStep(firstStep)) {
            startCycleStepYogaNidraTrack(firstStep, activeGuidance)
        } else if (isBreathAwarenessStep(firstStep)) {
            initialDharanaAnchor = parseBreathAnchor(firstStep.breathAnchor)
            val engine = PranaDharanaEngine(
                durationMinutes = ((firstStep.durationSeconds + 30) / 60).coerceAtLeast(1),
                anchor = initialDharanaAnchor,
            )
            dharanaEngine = engine
            val startCue = engine.start()
            initialDharanaPrompt = startCue.spokenText ?: "Observe natural breath effortlessly"
            val leadInCue = gEngine.getSessionStartLeadInCue()
            container.practiceAudioService.dispatchCue(leadInCue, activeGuidance.toWeaningStage())
            maybeStartAmbientTanpura(firstStep.id, activeGuidance)
            activeStepTanpuraStarted = true
        } else {
            val leadInCue = gEngine.getSessionStartLeadInCue()
            container.practiceAudioService.dispatchCue(leadInCue, activeGuidance.toWeaningStage())
            maybeStartAmbientTanpura(firstStep.id, activeGuidance)
            activeStepTanpuraStarted = true
        }

        val contextLabel = if (seq.steps.size > 1) {
            "Step 1 of ${seq.steps.size} · $sessionTitle"
        } else {
            ExerciseConfigModel.formatDurationCompact(firstStep.durationSeconds)
        }

        _uiState.update {
            it.copy(
                player = PlayerUiState(
                    isActive = true,
                    launchNonce = it.player.launchNonce + 1,
                    mode = PlayerMode.PRANAYAMA_OR_CYCLE,
                    sessionName = sessionTitle,
                    stepTitle = firstStep.title,
                    circuitContextLabel = contextLabel,
                    isRunning = true,
                    isPaused = false,
                    isTransitioning = useOpeningLeadIn,
                    transitionSecondsLeft = openingLeadInSeconds,
                    transitionNextTitle = if (useOpeningLeadIn) firstStep.title else "",
                    transitionMudraGuidance = if (useOpeningLeadIn) CycleSequencer.getMudraAndPrepGuidance(firstStep) else "",
                    currentStepIndex = 0,
                    totalSteps = seq.steps.size,
                    elapsedStepSeconds = 0,
                    stepDurationSeconds = firstStep.durationSeconds,
                    totalElapsedSeconds = 0,
                    totalCycleDurationSeconds = seq.totalCycleDurationSeconds,
                    phaseFrame = initialFrame,
                    japaStage = japaEngine?.currentStage ?: JapaStage.VAIKHARI,
                    japaInstruction = japaEngine?.stageInstruction ?: "",
                    dharanaAnchor = initialDharanaAnchor,
                    dharanaPrompt = initialDharanaPrompt,
                    yogaNidraStage = when {
                        isYogaNidraStep(firstStep) -> yogaNidraPlayer?.currentStageName().orEmpty()
                        firstStep.id == "trataka" -> {
                            val totalCyc = (firstStep.rounds ?: 3).coerceAtLeast(1)
                            "Cycle 1 of $totalCyc · Bahiranga · Soft open-eye flame focus"
                        }
                        firstStep.id == "antar_mouna" -> "Stage 1 · Listen to outer sounds without judging"
                        else -> ""
                    },
                    selectedMantra = firstMantra,
                    guidanceMode = activeGuidance,
                    soundPalette = activePalette,
                    hapticsEnabled = activeHaptics,
                    primaryPracticeId = firstStep.id,
                    isPranayamaStep = firstStep.isPranayamaWithPacer,
                ),
            )
        }

        launchCycleTicker(sessionTitle)
    }

    private fun startStandaloneJapa(
        durationMinutes: Int,
        mantraId: String,
        targetBeads: Int,
        chantMode: String = "progressive",
        guidanceMode: GuidanceMode,
        palette: SoundPalette,
        haptics: Boolean,
    ) {
        stopPlayerInternals()
        onStartForeground()
        onUpdateForeground("Naam Japa", false)
        setMalaTargetBeads(targetBeads)
        applyActiveAudioConfig(guidanceMode, palette, haptics)

        val st = _uiState.value
        val mantra = st.mantras.firstOrNull { it.id == mantraId } ?: st.selectedMantra
        val engine = ProgressiveJapaEngine(
            totalDurationSeconds = durationMinutes * 60,
            lockedStage = resolveLockedJapaStage(chantMode),
        )
        val gEngine = AudioGuidanceEngine(palette, guidanceMode.toWeaningStage())
        japaEngine = engine
        guidanceEngine = gEngine
        val startCue = engine.start()
        container.practiceAudioService.dispatchCue(startCue, guidanceMode.toWeaningStage())
        maybeStartAmbientTanpura("naam_jaap", guidanceMode)

        _uiState.update {
            it.copy(
                player = PlayerUiState(
                    isActive = true,
                    launchNonce = it.player.launchNonce + 1,
                    mode = PlayerMode.NAAM_JAPA,
                    sessionName = "Naam Japa",
                    stepTitle = "Naam Japa",
                    circuitContextLabel = "$durationMinutes min · ${mantra.name}",
                    isRunning = true,
                    stepDurationSeconds = durationMinutes * 60,
                    totalCycleDurationSeconds = durationMinutes * 60,
                    japaStage = engine.currentStage,
                    japaInstruction = engine.stageInstruction,
                    selectedMantra = mantra,
                    guidanceMode = guidanceMode,
                    soundPalette = palette,
                    hapticsEnabled = haptics,
                    primaryPracticeId = "naam_jaap",
                    isPranayamaStep = false,
                ),
            )
        }
        launchStandaloneMeditationTicker()
    }

    private fun startStandaloneDharana(
        anchor: BreathAnchor,
        minutes: Int,
        guidanceMode: GuidanceMode,
        palette: SoundPalette,
        haptics: Boolean,
    ) {
        stopPlayerInternals()
        onStartForeground()
        onUpdateForeground("Breath Awareness", false)
        applyActiveAudioConfig(guidanceMode, palette, haptics)

        val engine = PranaDharanaEngine(durationMinutes = minutes, anchor = anchor)
        val gEngine = AudioGuidanceEngine(palette, guidanceMode.toWeaningStage())
        dharanaEngine = engine
        guidanceEngine = gEngine
        val startCue = engine.start()
        container.practiceAudioService.dispatchCue(startCue, guidanceMode.toWeaningStage())
        maybeStartAmbientTanpura("breath_awareness", guidanceMode)

        _uiState.update {
            it.copy(
                player = PlayerUiState(
                    isActive = true,
                    launchNonce = it.player.launchNonce + 1,
                    mode = PlayerMode.PRANA_DHARANA,
                    sessionName = "Breath Awareness",
                    stepTitle = "Breath Awareness",
                    circuitContextLabel = "$minutes min · ${anchorLabel(anchor)}",
                    isRunning = true,
                    stepDurationSeconds = minutes * 60,
                    totalCycleDurationSeconds = minutes * 60,
                    dharanaAnchor = anchor,
                    dharanaPrompt = startCue.spokenText ?: "Observe natural breath effortlessly",
                    guidanceMode = guidanceMode,
                    soundPalette = palette,
                    hapticsEnabled = haptics,
                    primaryPracticeId = "breath_awareness",
                    isPranayamaStep = false,
                ),
            )
        }
        launchStandaloneMeditationTicker()
    }

    private fun startYogaNidra(
        minutes: Int,
        guidanceMode: GuidanceMode,
        palette: SoundPalette,
        haptics: Boolean,
    ) {
        stopPlayerInternals()
        onStartForeground()
        onUpdateForeground("Yoga Nidra", false)
        applyActiveAudioConfig(guidanceMode, palette, haptics)

        val player = YogaNidraPlayer(durationMinutes = minutes, clock = clock)
        yogaNidraPlayer = player
        val shouldPlayTrack = guidanceMode == GuidanceMode.VOICE_AND_SOUND
        val cachedFile = if (shouldPlayTrack) {
            container.yogaNidraTrackRepository.localFileIfReady(minutes)
        } else {
            null
        }
        val needsDownload = shouldPlayTrack && cachedFile == null

        if (!needsDownload) {
            player.start()
            cachedFile?.let { file ->
                container.audioService.playTrack(file.absolutePath, looping = false) {
                    finishPlayerIntoCheckin(
                        id = "yoga_nidra",
                        name = "Yoga Nidra",
                        durationSeconds = player.totalSeconds,
                    )
                }
            }
        }

        _uiState.update {
            it.copy(
                player = PlayerUiState(
                    isActive = true,
                    launchNonce = it.player.launchNonce + 1,
                    mode = PlayerMode.YOGA_NIDRA,
                    sessionName = "Yoga Nidra",
                    stepTitle = "Yoga Nidra",
                    circuitContextLabel = "$minutes min · Guided rest",
                    isRunning = true,
                    stepDurationSeconds = player.totalSeconds,
                    totalCycleDurationSeconds = player.totalSeconds,
                    yogaNidraStage = if (needsDownload) {
                        "Preparing ${player.resolveBucketMinutes()} min guided audio…"
                    } else {
                        player.currentStageName()
                    },
                    isDownloadingAudio = needsDownload,
                    audioDownloadProgress = if (needsDownload) null else null,
                    guidanceMode = guidanceMode,
                    soundPalette = palette,
                    hapticsEnabled = haptics,
                    primaryPracticeId = "yoga_nidra",
                    isPranayamaStep = false,
                ),
            )
        }

        if (!needsDownload) {
            launchYogaNidraTicker()
        } else {
            nidraDownloadJob = viewModelScope.launch {
                val outcome = container.yogaNidraTrackRepository.ensureTrack(minutes) { progress ->
                    _uiState.update { cur ->
                        if (!cur.player.isActive) cur else cur.copy(
                            player = cur.player.copy(audioDownloadProgress = progress),
                        )
                    }
                }
                if (!_uiState.value.player.isActive || yogaNidraPlayer !== player) return@launch

                player.start()
                val refreshedDurations = container.yogaNidraTrackRepository.downloadedTrackDurations()
                when (outcome) {
                    is YogaNidraTrackResolution.Ready -> {
                        container.audioService.playTrack(outcome.localFilePath, looping = false) {
                            finishPlayerIntoCheckin(
                                id = "yoga_nidra",
                                name = "Yoga Nidra",
                                durationSeconds = player.totalSeconds,
                            )
                        }
                        _uiState.update { cur ->
                            cur.copy(
                                downloadedNidraDurations = refreshedDurations,
                                player = cur.player.copy(
                                    yogaNidraStage = player.currentStageName(),
                                    isDownloadingAudio = false,
                                    audioDownloadProgress = null,
                                    audioDownloadNotice = null,
                                ),
                            )
                        }
                    }
                    is YogaNidraTrackResolution.FallbackAmbient -> {
                        container.audioService.playTrack(outcome.ambientAssetPath, looping = true)
                        _uiState.update { cur ->
                            cur.copy(
                                downloadedNidraDurations = refreshedDurations,
                                player = cur.player.copy(
                                    yogaNidraStage = player.currentStageName(),
                                    isDownloadingAudio = false,
                                    audioDownloadProgress = null,
                                    audioDownloadNotice = "Offline · playing calm ambient soundscape",
                                ),
                            )
                        }
                    }
                }
                launchYogaNidraTicker()
            }
        }
    }

    private fun launchCycleTicker(sessionTitle: String) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch(tickerDispatcher) {
            val seq = cycleSequencer ?: return@launch
            val pEngine = playerEngine ?: return@launch

            while (!seq.isCompleted) {
                delay(1_000L)
                if (seq.isPaused || !seq.isRunning) continue

                val activeGuidanceEarly = _uiState.value.player.guidanceMode
                val gEngineEarly = guidanceEngine ?: AudioGuidanceEngine(
                    _uiState.value.player.soundPalette,
                    activeGuidanceEarly.toWeaningStage(),
                )

                // 5-second opening "Let's begin" lead-in before Cycle 1 starts
                if (openingLeadInSeconds > 0) {
                    openingLeadInSeconds--
                    if (openingLeadInSeconds == 0) {
                        lastPhaseKey = null
                        val startStep = seq.currentStep
                        val frame0 = computeStepFrame(pEngine, startStep, 0)
                        if (frame0 != null) {
                            lastPhaseKey = "${seq.currentStepIndex}_${frame0.phase}_${frame0.phaseTitle}_${frame0.currentRound}"
                            dispatchPranayamaFrameAudio(frame0, gEngineEarly, activeGuidanceEarly, isPhaseTransition = true)
                        }
                        _uiState.update { cur ->
                            cur.copy(
                                player = cur.player.copy(
                                    isTransitioning = false,
                                    transitionSecondsLeft = 0,
                                    phaseFrame = frame0,
                                ),
                            )
                        }
                    } else {
                        _uiState.update { cur ->
                            cur.copy(
                                player = cur.player.copy(
                                    isTransitioning = true,
                                    transitionSecondsLeft = openingLeadInSeconds,
                                ),
                            )
                        }
                    }
                    continue
                }

                seq.tickSecond()
                if (seq.isCompleted) break

                val curStep = seq.currentStep
                if (!seq.isTransitioning && seq.currentStepIndex != lastActivatedStepIndex) {
                    activateCurrentCycleStep(seq, sessionTitle, dispatchInitialPranayamaCue = false)
                }

                val activeGuidance = _uiState.value.player.guidanceMode
                val gEngine = guidanceEngine ?: AudioGuidanceEngine(
                    _uiState.value.player.soundPalette,
                    activeGuidance.toWeaningStage(),
                )

                if (seq.isTransitioning) {
                    // Calm silent transition gap between exercises (no disturbing countdown ticks)
                    val left = seq.transitionRemainingSeconds
                    _uiState.update { cur ->
                        cur.copy(
                            player = cur.player.copy(
                                isTransitioning = true,
                                transitionSecondsLeft = left,
                            ),
                        )
                    }
                } else {
                    if (!activeStepTanpuraStarted && !isYogaNidraStep(curStep)) {
                        maybeStartAmbientTanpura(curStep.id, activeGuidance)
                        activeStepTanpuraStarted = true
                    }

                    val activeJapa = japaEngine
                    var stage = _uiState.value.player.japaStage
                    var japaNote = _uiState.value.player.japaInstruction
                    if (activeJapa != null && isJapaStep(curStep)) {
                        val cue = activeJapa.tickSecond(seq.secondsInCurrentStep)
                        if (cue != null) {
                            container.practiceAudioService.dispatchCue(cue, activeGuidance.toWeaningStage())
                        }
                        stage = activeJapa.currentStage
                        japaNote = activeJapa.stageInstruction
                    }

                    val activeDharana = dharanaEngine
                    var dharanaPrompt = _uiState.value.player.dharanaPrompt
                    if (activeDharana != null && isBreathAwarenessStep(curStep)) {
                        val cue = activeDharana.tickSecond(seq.secondsInCurrentStep)
                        if (cue != null) {
                            container.practiceAudioService.dispatchCue(cue, activeGuidance.toWeaningStage())
                            dharanaPrompt = cue.spokenText ?: dharanaPrompt
                        }
                    }

                    if (isYogaNidraStep(curStep) && yogaNidraPlayer == null) {
                        startCycleStepYogaNidraTrack(curStep, activeGuidance)
                    }
                    val stageGuidanceLine = when {
                        isYogaNidraStep(curStep) -> {
                            val activeNidra = yogaNidraPlayer
                            if (_uiState.value.player.isDownloadingAudio) {
                                _uiState.value.player.yogaNidraStage
                            } else {
                                activeNidra?.currentStageName().orEmpty()
                            }
                        }
                        curStep.id == "trataka" -> {
                            val openSec = (curStep.tratakaOpenSeconds ?: 60).coerceAtLeast(15)
                            val closedSec = (curStep.tratakaClosedSeconds ?: 60).coerceAtLeast(15)
                            val cycleSec = openSec + closedSec
                            val totalCycles = (curStep.rounds ?: 3).coerceAtLeast(1)
                            val cycleIndex = ((seq.secondsInCurrentStep / cycleSec) + 1).coerceAtMost(totalCycles)
                            val secInCycle = seq.secondsInCurrentStep % cycleSec
                            val isClosed = secInCycle >= openSec
                            val stateKey = "${cycleIndex}_$isClosed"
                            if (stateKey != lastTratakaStateKey) {
                                val prevKey = lastTratakaStateKey
                                lastTratakaStateKey = stateKey
                                if (prevKey != null) {
                                    if (isClosed) {
                                        container.practiceAudioService.dispatchCue(
                                            gEngine.getTratakaCloseEyesCue(),
                                            activeGuidance.toWeaningStage(),
                                        )
                                    } else if (activeGuidance != GuidanceMode.SILENT) {
                                        container.audioService.playPhaseCue(PracticePhase.PURAKA)
                                    }
                                }
                            }
                            if (isClosed) {
                                "Cycle $cycleIndex of $totalCycles · Antaranga · Eyes closed · Observe inner glow"
                            } else {
                                "Cycle $cycleIndex of $totalCycles · Bahiranga · Soft open-eye flame focus"
                            }
                        }
                        curStep.id == "antar_mouna" -> {
                            val stageCount = (curStep.antarMounaStages ?: 3).coerceIn(2, 4)
                            val ratioDone = if (curStep.durationSeconds > 0) {
                                seq.secondsInCurrentStep.toDouble() / curStep.durationSeconds.toDouble()
                            } else 0.0
                            val targetStage = (ratioDone * stageCount).toInt().coerceIn(0, stageCount - 1)
                            if (targetStage > antarMounaStageIndex) {
                                antarMounaStageIndex = targetStage
                                if (activeGuidance != GuidanceMode.SILENT) {
                                    container.audioService.playPhaseCue(PracticePhase.RECHAKA)
                                }
                            }
                            when (targetStage) {
                                0 -> "Stage 1 of $stageCount · Listen to outer sounds without judging"
                                1 -> "Stage 2 of $stageCount · Watch thoughts pass like clouds"
                                2 -> "Stage 3 of $stageCount · Gently release thoughts as they arise"
                                else -> "Stage 4 of $stageCount · Rest in open, unforced inner stillness"
                            }
                        }
                        else -> ""
                    }

                    val frame = computeStepFrame(pEngine, curStep, seq.secondsInCurrentStep)
                    val phaseKey = "${seq.currentStepIndex}_${frame?.phase}_${frame?.phaseTitle}_${frame?.currentRound}"
                    if (frame != null) {
                        val isNewPhase = phaseKey != lastPhaseKey
                        if (isNewPhase) lastPhaseKey = phaseKey
                        dispatchPranayamaFrameAudio(frame, gEngine, activeGuidance, isPhaseTransition = isNewPhase)
                    }

                    val contextLabel = if (seq.steps.size > 1) {
                        "Step ${seq.currentStepIndex + 1} of ${seq.steps.size} · $sessionTitle"
                    } else {
                        ExerciseConfigModel.formatDurationCompact(curStep.durationSeconds)
                    }

                    _uiState.update { cur ->
                        cur.copy(
                            player = cur.player.copy(
                                isTransitioning = false,
                                stepTitle = curStep.title,
                                circuitContextLabel = contextLabel,
                                currentStepIndex = seq.currentStepIndex,
                                elapsedStepSeconds = seq.secondsInCurrentStep,
                                stepDurationSeconds = curStep.durationSeconds,
                                totalElapsedSeconds = seq.totalSecondsElapsed,
                                phaseFrame = frame,
                                japaStage = stage,
                                japaInstruction = japaNote,
                                dharanaPrompt = dharanaPrompt,
                                yogaNidraStage = stageGuidanceLine,
                                primaryPracticeId = curStep.id,
                                isPranayamaStep = curStep.isPranayamaWithPacer,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun launchStandaloneMeditationTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch(tickerDispatcher) {
            var elapsed = 0
            while (true) {
                delay(1_000L)
                val p = _uiState.value.player
                if (!p.isActive || !p.isRunning || p.isPaused || p.isCompleted) continue
                elapsed++
                val stageNum = p.guidanceMode.toWeaningStage()
                val japa = japaEngine
                val dharana = dharanaEngine
                if (japa != null) {
                    val cue = japa.tickSecond(elapsed)
                    if (cue != null) {
                        container.practiceAudioService.dispatchCue(cue, stageNum)
                    }
                    _uiState.update {
                        it.copy(
                            player = it.player.copy(
                                elapsedStepSeconds = elapsed,
                                totalElapsedSeconds = elapsed,
                                japaStage = japa.currentStage,
                                japaInstruction = japa.stageInstruction,
                            ),
                        )
                    }
                    if (japa.currentStage == JapaStage.COMPLETE) {
                        finishPlayerIntoCheckin(p.primaryPracticeId, p.sessionName, elapsed)
                        break
                    }
                } else if (dharana != null) {
                    val cue = dharana.tickSecond(elapsed)
                    if (cue != null) {
                        container.practiceAudioService.dispatchCue(cue, stageNum)
                    }
                    _uiState.update {
                        it.copy(
                            player = it.player.copy(
                                elapsedStepSeconds = elapsed,
                                totalElapsedSeconds = elapsed,
                                dharanaPrompt = cue?.spokenText ?: it.player.dharanaPrompt,
                            ),
                        )
                    }
                    if (dharana.isComplete) {
                        finishPlayerIntoCheckin(p.primaryPracticeId, p.sessionName, elapsed)
                        break
                    }
                }
            }
        }
    }

    private fun launchYogaNidraTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch(tickerDispatcher) {
            while (true) {
                delay(1_000L)
                val nidra = yogaNidraPlayer ?: break
                val p = _uiState.value.player
                if (!p.isActive || p.isCompleted) break
                val secs = nidra.elapsedSeconds()
                _uiState.update {
                    it.copy(
                        player = it.player.copy(
                            elapsedStepSeconds = secs,
                            totalElapsedSeconds = secs,
                            yogaNidraStage = nidra.currentStageName(),
                        ),
                    )
                }
                if (nidra.isCompleted) {
                    finishPlayerIntoCheckin(p.primaryPracticeId, p.sessionName, secs)
                    break
                }
            }
        }
    }

    private fun computeStepFrame(
        pEngine: PlayerEngine,
        step: CycleStepItem,
        stepElapsedSeconds: Int,
    ): PracticePhaseFrame? {
        if (!step.isPranayamaWithPacer) return null
        val requested = step.ratio ?: listOf(4, 0, 8, 0)
        val defaultPace = if (step.id.contains("bhastrika", ignoreCase = true)) 40 else 60
        return pEngine.evaluateFrame(
            practiceId = step.id,
            stepElapsedSeconds = stepElapsedSeconds,
            requestedRatio = requested,
            strokesPerRound = step.strokes ?: 30,
            totalRounds = step.rounds ?: 3,
            strokePaceBpm = step.strokePaceBpm ?: defaultPace,
            mudra = step.mudra,
            styleOption = step.styleOption,
        )
    }

    fun togglePlayerPause() {
        val cur = _uiState.value.player
        if (!cur.isActive) return
        val nowPaused = !cur.isPaused
        if (nowPaused) {
            stopStrokePulseJob()
            cycleSequencer?.pause()
            playerEngine?.pauseTimer()
            yogaNidraPlayer?.pause()
            container.audioService.pauseTrack()
            container.audioService.stopCues()
        } else {
            cycleSequencer?.resume()
            playerEngine?.resumeTimer()
            yogaNidraPlayer?.resume()
            val shouldResumeTrack = when {
                isActiveYogaNidra() -> cur.guidanceMode == GuidanceMode.VOICE_AND_SOUND
                else -> cur.guidanceMode != GuidanceMode.SILENT
            }
            if (shouldResumeTrack) {
                container.audioService.resumeTrack()
            }
        }
        onUpdateForeground(cur.stepTitle.ifBlank { cur.sessionName }, nowPaused)
        _uiState.update {
            it.copy(
                player = it.player.copy(
                    isPaused = nowPaused,
                    isRunning = !nowPaused,
                ),
            )
        }
    }

    fun pauseForAudioInterruption() {
        val cur = _uiState.value.player
        if (cur.isActive && !cur.isPaused) {
            togglePlayerPause()
        }
    }

    private fun activateCurrentCycleStep(
        seq: CycleSequencer,
        sessionTitle: String,
        dispatchInitialPranayamaCue: Boolean,
    ) {
        val curStep = seq.currentStep
        lastActivatedStepIndex = seq.currentStepIndex
        stopStrokePulseJob()
        nidraDownloadJob?.cancel()
        nidraDownloadJob = null
        yogaNidraPlayer?.stop()
        yogaNidraPlayer = null
        japaEngine = null
        dharanaEngine = null
        lastPhaseKey = null
        lastTratakaStateKey = null
        antarMounaStageIndex = 0
        activeStepTanpuraStarted = false
        container.audioService.stopAll()

        val st = _uiState.value
        val stepGuidance = resolveStepGuidance(curStep, st.audioPreferences)
        val stepPalette = resolveStepPalette(curStep, st.audioPreferences)
        applyActiveAudioConfig(stepGuidance, stepPalette, st.player.hapticsEnabled)
        val gEngine = AudioGuidanceEngine(stepPalette, stepGuidance.toWeaningStage())
        guidanceEngine = gEngine

        val pEngine = playerEngine
        val frame0 = if (pEngine != null) computeStepFrame(pEngine, curStep, 0) else null
        var dharanaAnchor = st.player.dharanaAnchor
        var dharanaPrompt = ""
        val stepMantra = curStep.mantraId?.let { id -> st.mantras.firstOrNull { it.id == id } } ?: st.selectedMantra

        if (isJapaStep(curStep)) {
            curStep.malaTargetBeads?.let { setMalaTargetBeads(it) }
            japaEngine = ProgressiveJapaEngine(
                totalDurationSeconds = curStep.durationSeconds,
                lockedStage = resolveLockedJapaStage(curStep.japaChantMode),
            )
            val cue = japaEngine!!.start()
            container.practiceAudioService.dispatchCue(cue, stepGuidance.toWeaningStage())
            maybeStartAmbientTanpura(curStep.id, stepGuidance)
            activeStepTanpuraStarted = true
        } else if (isYogaNidraStep(curStep)) {
            startCycleStepYogaNidraTrack(curStep, stepGuidance)
        } else if (isBreathAwarenessStep(curStep)) {
            dharanaAnchor = parseBreathAnchor(curStep.breathAnchor)
            val engine = PranaDharanaEngine(
                durationMinutes = ((curStep.durationSeconds + 30) / 60).coerceAtLeast(1),
                anchor = dharanaAnchor,
            )
            dharanaEngine = engine
            val startCue = engine.start()
            dharanaPrompt = startCue.spokenText ?: "Observe natural breath effortlessly"
            container.practiceAudioService.dispatchCue(startCue, stepGuidance.toWeaningStage())
            maybeStartAmbientTanpura(curStep.id, stepGuidance)
            activeStepTanpuraStarted = true
        } else {
            maybeStartAmbientTanpura(curStep.id, stepGuidance)
            activeStepTanpuraStarted = true
            if (dispatchInitialPranayamaCue && frame0 != null) {
                lastPhaseKey = "${seq.currentStepIndex}_${frame0.phase}_${frame0.phaseTitle}_${frame0.currentRound}"
                dispatchPranayamaFrameAudio(frame0, gEngine, stepGuidance, isPhaseTransition = true)
            }
        }

        val stageGuidanceLine = when {
            isYogaNidraStep(curStep) -> {
                if (_uiState.value.player.isDownloadingAudio) {
                    _uiState.value.player.yogaNidraStage
                } else {
                    yogaNidraPlayer?.currentStageName().orEmpty()
                }
            }
            curStep.id == "trataka" -> {
                val totalCyc = (curStep.rounds ?: 3).coerceAtLeast(1)
                "Cycle 1 of $totalCyc · Bahiranga · Soft open-eye flame focus"
            }
            curStep.id == "antar_mouna" -> "Stage 1 · Listen to outer sounds without judging"
            else -> ""
        }

        val contextLabel = if (seq.steps.size > 1) {
            "Step ${seq.currentStepIndex + 1} of ${seq.steps.size} · $sessionTitle"
        } else {
            ExerciseConfigModel.formatDurationCompact(curStep.durationSeconds)
        }

        onUpdateForeground(curStep.title, _uiState.value.player.isPaused)
        _uiState.update { cur ->
            cur.copy(
                player = cur.player.copy(
                    isTransitioning = false,
                    transitionSecondsLeft = 0,
                    stepTitle = curStep.title,
                    circuitContextLabel = contextLabel,
                    currentStepIndex = seq.currentStepIndex,
                    elapsedStepSeconds = seq.secondsInCurrentStep,
                    stepDurationSeconds = curStep.durationSeconds,
                    phaseFrame = frame0,
                    japaStage = japaEngine?.currentStage ?: JapaStage.VAIKHARI,
                    japaInstruction = japaEngine?.stageInstruction ?: "",
                    selectedMantra = stepMantra,
                    dharanaAnchor = dharanaAnchor,
                    dharanaPrompt = dharanaPrompt,
                    yogaNidraStage = stageGuidanceLine,
                    guidanceMode = stepGuidance,
                    soundPalette = stepPalette,
                    primaryPracticeId = curStep.id,
                    isPranayamaStep = curStep.isPranayamaWithPacer,
                ),
            )
        }
    }

    fun skipPlayerTransition() {
        val seq = cycleSequencer ?: return
        val sessionTitle = activeCycleSessionTitle.ifBlank { _uiState.value.player.sessionName }
        if (openingLeadInSeconds > 0) {
            openingLeadInSeconds = 0
            val curStep = seq.currentStep
            val pEngine = playerEngine
            val activeGuidance = _uiState.value.player.guidanceMode
            val gEngine = guidanceEngine ?: AudioGuidanceEngine(
                _uiState.value.player.soundPalette,
                activeGuidance.toWeaningStage(),
            )
            val frame0 = if (pEngine != null) computeStepFrame(pEngine, curStep, 0) else null
            if (frame0 != null) {
                lastPhaseKey = "${seq.currentStepIndex}_${frame0.phase}_${frame0.phaseTitle}_${frame0.currentRound}"
                dispatchPranayamaFrameAudio(frame0, gEngine, activeGuidance, isPhaseTransition = true)
            }
            _uiState.update {
                it.copy(
                    player = it.player.copy(
                        isTransitioning = false,
                        transitionSecondsLeft = 0,
                        phaseFrame = frame0,
                    ),
                )
            }
            return
        }
        seq.skipTransition()
        if (!seq.isCompleted) {
            activateCurrentCycleStep(seq, sessionTitle, dispatchInitialPranayamaCue = true)
        }
    }

    fun skipCurrentStep() {
        val seq = cycleSequencer ?: return
        val sessionTitle = activeCycleSessionTitle.ifBlank { _uiState.value.player.sessionName }
        openingLeadInSeconds = 0
        seq.skipStep()
        if (!seq.isCompleted) {
            activateCurrentCycleStep(seq, sessionTitle, dispatchInitialPranayamaCue = !_uiState.value.player.isPaused)
        }
    }

    private fun isActiveYogaNidra(): Boolean {
        val p = _uiState.value.player
        return p.mode == PlayerMode.YOGA_NIDRA || p.primaryPracticeId == "yoga_nidra"
    }

    fun cyclePlayerGuidanceMode() {
        val p = _uiState.value.player
        val next = when (p.guidanceMode) {
            GuidanceMode.VOICE_AND_SOUND -> GuidanceMode.SOUND_ONLY
            GuidanceMode.SOUND_ONLY -> GuidanceMode.SILENT
            GuidanceMode.SILENT -> GuidanceMode.VOICE_AND_SOUND
        }
        applyActiveAudioConfig(next, p.soundPalette, p.hapticsEnabled)
        guidanceEngine = AudioGuidanceEngine(p.soundPalette, next.toWeaningStage())

        // Keep ambient tanpura and Yoga Nidra tracks synchronized without destroying them on mute
        if (isActiveYogaNidra()) {
            when (next) {
                GuidanceMode.VOICE_AND_SOUND -> {
                    if (!p.isPaused) {
                        if (container.audioService.currentTrackPath != null) {
                            container.audioService.resumeTrack()
                        } else {
                            // Track wasn't loaded because session started muted; start it now
                            val mins = ((p.stepDurationSeconds + 30) / 60).coerceAtLeast(1)
                            val cached = container.yogaNidraTrackRepository.localFileIfReady(mins)
                            if (cached != null) {
                                container.audioService.playTrack(cached.absolutePath, looping = false)
                            } else {
                                container.audioService.playTrack(YogaNidraTrackResolution.AMBIENT_ASSET_PATH, looping = true)
                            }
                        }
                    }
                }
                GuidanceMode.SOUND_ONLY, GuidanceMode.SILENT -> {
                    container.audioService.pauseTrack()
                    container.audioService.stopCues()
                }
            }
        } else {
            when (next) {
                GuidanceMode.SILENT -> {
                    container.audioService.pauseTrack()
                    container.audioService.stopCues()
                }
                GuidanceMode.SOUND_ONLY -> {
                    container.audioService.stopCues()
                    if (!p.isPaused) {
                        if (container.audioService.currentTrackPath != null) {
                            container.audioService.resumeTrack()
                        } else {
                            maybeStartAmbientTanpura(p.primaryPracticeId, next)
                        }
                    }
                }
                GuidanceMode.VOICE_AND_SOUND -> {
                    if (!p.isPaused) {
                        if (container.audioService.currentTrackPath != null) {
                            container.audioService.resumeTrack()
                        } else {
                            maybeStartAmbientTanpura(p.primaryPracticeId, next)
                        }
                    }
                }
            }
        }

        _uiState.update { it.copy(player = it.player.copy(guidanceMode = next)) }
    }

    fun cyclePlayerSoundPalette() {
        val p = _uiState.value.player
        val palettes = listOf(
            SoundPalette.SINGING_BOWL,
            SoundPalette.TEMPLE_BELL,
            SoundPalette.FLUTE_HARMONIC,
            SoundPalette.WOODBLOCK,
        )
        val next = palettes[(palettes.indexOf(p.soundPalette) + 1) % palettes.size]
        applyActiveAudioConfig(p.guidanceMode, next, p.hapticsEnabled)
        guidanceEngine = AudioGuidanceEngine(next, p.guidanceMode.toWeaningStage())
        _uiState.update { it.copy(player = it.player.copy(soundPalette = next)) }
    }

    fun togglePlayerHaptics() {
        val p = _uiState.value.player
        val next = !p.hapticsEnabled
        container.practiceAudioService.isHapticsEnabled = next
        _uiState.update { it.copy(player = it.player.copy(hapticsEnabled = next)) }
    }

    fun selectPlayerJapaStage(stage: JapaStage) {
        japaEngine?.selectStage(stage)
        _uiState.update {
            it.copy(
                player = it.player.copy(
                    japaStage = stage,
                    japaInstruction = japaEngine?.stageInstruction ?: it.player.japaInstruction,
                ),
            )
        }
    }

    fun setMalaTargetBeads(target: Int) {
        malaEngine = DigitalMalaEngine(
            initialBeadCount = malaEngine.currentBead,
            initialRoundsCompleted = malaEngine.roundsCompleted,
            targetBeads = target,
        )
        _uiState.update { it.copy(malaTargetBeads = target) }
    }

    fun tapMalaBead() {
        val result = malaEngine.advanceBead()
        if (_uiState.value.player.hapticsEnabled) {
            if (result.meruReached) {
                container.hapticService.meruReachedPulse()
            } else {
                container.hapticService.malaBeadPulse()
            }
        }
        if (result.meruReached && _uiState.value.player.guidanceMode != GuidanceMode.SILENT) {
            container.audioService.playBell(BellType.END)
        }
        _uiState.update {
            it.copy(
                malaCurrentBead = result.currentBead,
                malaRoundsCompleted = result.roundsCompleted,
            )
        }
        viewModelScope.launch {
            container.mantraAndRoutineRepository.saveMalaBeadCount(result.currentBead)
            container.mantraAndRoutineRepository.saveMalaRoundsCompleted(result.roundsCompleted)
        }
    }

    fun returnToNaturalBreathAndStop() {
        val naturalPhase = playerEngine?.returnToNaturalBreath() ?: PracticePhase.NATURAL_BREATH
        val groundingCue = guidanceEngine?.getEmergencyGroundingCue()
        if (groundingCue != null) {
            container.practiceAudioService.dispatchCue(groundingCue, 1)
        }
        val p = _uiState.value.player
        stopPlayerInternals()
        onStopForeground()
        _uiState.update {
            it.copy(
                player = p.copy(
                    isActive = false,
                    isRunning = false,
                    isCompleted = true,
                    isNaturalBreathReturn = true,
                    phaseFrame = p.phaseFrame?.copy(
                        phase = naturalPhase,
                        phaseTitle = "NATURAL BREATH",
                        cueText = "Relax shoulders · Breathe naturally",
                    ),
                ),
                pendingCheckin = PendingCheckinSession(
                    practiceId = p.primaryPracticeId,
                    practiceName = p.sessionName.ifBlank { p.stepTitle },
                    durationSeconds = p.totalElapsedSeconds.coerceAtLeast(60),
                ),
            )
        }
    }

    fun closePlayerWithoutCheckin() {
        val p = _uiState.value.player
        stopPlayerInternals()
        onStopForeground()
        if (p.totalElapsedSeconds >= 30) {
            _uiState.update {
                it.copy(
                    player = p.copy(isActive = false, isRunning = false, isCompleted = true),
                    pendingCheckin = PendingCheckinSession(
                        practiceId = p.primaryPracticeId,
                        practiceName = p.sessionName.ifBlank { p.stepTitle },
                        durationSeconds = p.totalElapsedSeconds,
                    ),
                )
            }
        } else {
            _uiState.update {
                it.copy(player = p.copy(isActive = false, isRunning = false))
            }
        }
    }

    private fun finishPlayerIntoCheckin(id: String, name: String, durationSeconds: Int) {
        val p = _uiState.value.player
        if (!p.isActive) return
        stopPlayerInternals()
        onStopForeground()
        _uiState.update {
            it.copy(
                player = p.copy(
                    isActive = false,
                    isRunning = false,
                    isCompleted = true,
                ),
                pendingCheckin = PendingCheckinSession(
                    practiceId = id,
                    practiceName = name,
                    durationSeconds = durationSeconds,
                ),
            )
        }
    }

    fun submitPostSessionCheckin(feeling: String, note: String = "", today: LocalDate = LocalDate.now()) {
        val pending = _uiState.value.pendingCheckin ?: return
        viewModelScope.launch {
            val epochDay = today.toEpochDay()
            container.sessionRepository.logSession(
                session = SessionRecord(
                    practiceId = pending.practiceId,
                    practiceName = pending.practiceName,
                    level = 1,
                    durationSeconds = pending.durationSeconds,
                    timestampIso = Instant.now().toString(),
                    epochDay = epochDay,
                    checkinRating = feeling,
                    dizziness = false,
                    note = note.trim(),
                ),
                todayEpochDay = epochDay,
            )
            _uiState.update {
                it.copy(
                    pendingCheckin = null,
                    statusBanner = "Session saved",
                )
            }
            refreshAll(today)
        }
    }

    fun dismissCheckin() {
        _uiState.update { it.copy(pendingCheckin = null) }
    }

    // --- Minimal Global Preferences ---

    fun updateDefaultGuidanceMode(mode: GuidanceMode) {
        val cur = _uiState.value.audioPreferences
        val updated = when (mode) {
            GuidanceMode.VOICE_AND_SOUND -> cur.copy(voiceEnabled = true, audioTonesEnabled = true)
            GuidanceMode.SOUND_ONLY -> cur.copy(voiceEnabled = false, audioTonesEnabled = true)
            GuidanceMode.SILENT -> cur.copy(voiceEnabled = false, audioTonesEnabled = false)
        }
        saveAudioPrefs(updated)
    }

    fun toggleVoiceEnabled() {
        val cur = _uiState.value.audioPreferences
        saveAudioPrefs(cur.copy(voiceEnabled = !cur.voiceEnabled))
    }

    fun toggleBellsEnabled() {
        val cur = _uiState.value.audioPreferences
        saveAudioPrefs(cur.copy(audioTonesEnabled = !cur.audioTonesEnabled))
    }

    fun adjustDraftStepDuration(index: Int, deltaMinutes: Int) {
        val steps = _uiState.value.editor.draftSteps.toMutableList()
        if (index !in steps.indices) return
        val current = steps[index]
        if (current.id in ExerciseConfigModel.CYCLE_DRIVEN_IDS) {
            val base = _uiState.value.exercises.firstOrNull { it.id == current.id }
                ?: fallbackExerciseForStep(current, _uiState.value.audioPreferences)
            val merged = mergeStepIntoExercise(base, current, _uiState.value.audioPreferences)
            val (minRounds, maxRounds) = when (current.id) {
                "kapalbhati", "trataka" -> 1 to 6
                "bhastrika" -> 2 to 6
                "bhramari" -> 3 to 15
                "sheetali" -> 6 to 24
                "ujjayi" -> 5 to 20
                else -> 4 to 20
            }
            val nextRounds = (merged.rounds + deltaMinutes).coerceIn(minRounds, maxRounds)
            val updated = enforceRatioInvariants(merged.copy(rounds = nextRounds))
            steps[index] = updated.toCycleStepItem()
        } else {
            val nextMins = ((current.durationSeconds / 60) + deltaMinutes).coerceIn(1, 60)
            steps[index] = current.copy(durationSeconds = nextMins * 60)
        }
        _uiState.update { it.copy(editor = it.editor.copy(draftSteps = steps)) }
    }

    fun updateSoundPalette(palette: SoundPalette) {
        saveAudioPrefs(_uiState.value.audioPreferences.copy(soundPalette = palette))
    }

    fun toggleHaptics() {
        val cur = _uiState.value.audioPreferences
        saveAudioPrefs(cur.copy(hapticsEnabled = !cur.hapticsEnabled))
    }

    fun toggleTanpuraDrone() {
        val cur = _uiState.value.audioPreferences
        saveAudioPrefs(cur.copy(tanpuraDroneEnabled = !cur.tanpuraDroneEnabled))
    }

    fun saveReminderSettings(settings: ReminderSettings) {
        onSyncReminders(settings)
        viewModelScope.launch {
            container.userRepository.saveReminderSettings(settings)
            _uiState.update {
                it.copy(
                    reminderSettings = settings,
                    scheduledReminders = ReminderScheduler.computeEnabledReminders(settings),
                )
            }
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun defaultGuidanceFromPrefs(prefs: AudioPreferences): GuidanceMode = when {
        prefs.voiceEnabled && prefs.audioTonesEnabled -> GuidanceMode.VOICE_AND_SOUND
        prefs.audioTonesEnabled -> GuidanceMode.SOUND_ONLY
        else -> GuidanceMode.SILENT
    }

    private fun saveAudioPrefs(prefs: AudioPreferences) {
        syncAudioPreferencesToDrivers(prefs)
        val derivedMode = defaultGuidanceFromPrefs(prefs)
        _uiState.update { state ->
            val updatedExercises = state.exercises.map { ex ->
                ex.copy(
                    guidanceMode = derivedMode,
                    soundPalette = prefs.soundPalette,
                    hapticsEnabled = prefs.hapticsEnabled,
                )
            }
            val updatedPlayer = if (state.player.isActive) {
                state.player.copy(hapticsEnabled = prefs.hapticsEnabled)
            } else {
                state.player
            }
            state.copy(
                audioPreferences = prefs,
                exercises = updatedExercises,
                player = updatedPlayer,
            )
        }
        viewModelScope.launch {
            container.userRepository.saveAudioPreferences(prefs)
        }
    }

    private fun syncAudioPreferencesToDrivers(prefs: AudioPreferences) {
        container.practiceAudioService.isVoiceEnabled = prefs.voiceEnabled
        container.practiceAudioService.isAudioTonesEnabled = prefs.audioTonesEnabled
        container.practiceAudioService.isHapticsEnabled = prefs.hapticsEnabled
        container.practiceAudioService.volume = prefs.masterVolume
        container.audioService.setVolume(prefs.masterVolume)
    }

    private fun applyActiveAudioConfig(mode: GuidanceMode, palette: SoundPalette, haptics: Boolean) {
        container.practiceAudioService.isVoiceEnabled = mode == GuidanceMode.VOICE_AND_SOUND
        container.practiceAudioService.isAudioTonesEnabled = mode != GuidanceMode.SILENT
        container.practiceAudioService.isHapticsEnabled = haptics
        container.practiceAudioService.volume = _uiState.value.audioPreferences.masterVolume
        container.audioService.setVolume(_uiState.value.audioPreferences.masterVolume)
        if (mode == GuidanceMode.SILENT) {
            container.audioService.stopCues()
        }
    }

    private fun stopPlayerInternals() {
        stopStrokePulseJob()
        nidraDownloadJob?.cancel()
        nidraDownloadJob = null
        tickerJob?.cancel()
        tickerJob = null
        openingLeadInSeconds = 0
        lastActivatedStepIndex = -1
        activeCycleSessionTitle = ""
        lastTratakaStateKey = null
        antarMounaStageIndex = 0
        activeStepTanpuraStarted = false
        cycleSequencer?.stop()
        cycleSequencer = null
        playerEngine?.stopTimer()
        playerEngine = null
        yogaNidraPlayer?.stop()
        yogaNidraPlayer = null
        japaEngine = null
        dharanaEngine = null
        container.practiceAudioService.stopAll()
        container.audioService.stopAll()
    }

    override fun onCleared() {
        stopPlayerInternals()
        onStopForeground()
        super.onCleared()
    }

    // --- Helpers & Builders ---

    private fun enforceRatioInvariants(model: ExerciseConfigModel): ExerciseConfigModel {
        val normalized = when (model.id) {
            "kapalbhati" -> {
                val bahirHold = model.ratio.getOrElse(3) { 0 }.coerceIn(0, 20)
                model.copy(
                    ratio = listOf(0, 0, 0, bahirHold),
                    strokesPerRound = model.strokesPerRound.coerceIn(10, 120),
                    rounds = model.rounds.coerceIn(1, 6),
                    strokePaceBpm = model.strokePaceBpm.coerceIn(30, 90),
                )
            }
            "bhastrika" -> {
                val antarHold = model.ratio.getOrElse(1) { 0 }.coerceIn(0, 20)
                model.copy(
                    ratio = listOf(0, antarHold, 0, 0),
                    strokesPerRound = model.strokesPerRound.coerceIn(10, 40),
                    rounds = model.rounds.coerceIn(2, 6),
                    strokePaceBpm = model.strokePaceBpm.coerceIn(20, 75),
                )
            }
            "trataka" -> model.copy(
                tratakaOpenSeconds = model.tratakaOpenSeconds.coerceIn(30, 180),
                tratakaClosedSeconds = model.tratakaClosedSeconds.coerceIn(30, 180),
                rounds = model.rounds.coerceIn(1, 6),
            )
            "antar_mouna" -> model.copy(
                antarMounaStages = model.antarMounaStages.coerceIn(2, 4),
            )
            else -> if (model.isPranayamaWithPacer) {
                val p = model.ratio.getOrElse(0) { 4 }.coerceIn(2, 16)
                val a = model.ratio.getOrElse(1) { 0 }.coerceIn(0, 32)
                val r = model.ratio.getOrElse(2) { 4 }.coerceIn(2, 32)
                val b = model.ratio.getOrElse(3) { 0 }.coerceIn(0, a) // invariant: bahya <= antar
                model.copy(ratio = listOf(p, a, r, b), rounds = model.rounds.coerceIn(1, 30))
            } else {
                model
            }
        }
        return if (normalized.isCycleDriven) {
            val exactSec = normalized.resolvedDurationSeconds()
            normalized.copy(durationMinutes = ((exactSec + 30) / 60).coerceAtLeast(1))
        } else {
            normalized
        }
    }

    private fun buildDefaultMorningCircuit(
        config: PracticeConfig,
        audioPrefs: AudioPreferences,
    ): List<CycleStepItem> {
        val kapalCfg = config.getLevel(2)?.kapalbhati
        val strokes = kapalCfg?.strokesPerRoundLadder?.firstOrNull() ?: 30
        val rounds = kapalCfg?.rounds ?: 3
        val palette = audioPrefs.soundPalette.name
        val kapalSec = PlayerEngine.recommendedKapalbhatiDurationSeconds(strokes, rounds, bahirHoldSeconds = 0, strokePaceBpm = 60)
        val nadiSec = PlayerEngine.recommendedDurationSeconds("nadi_shodhana", ratio = listOf(4, 0, 8, 0), totalRounds = 8)
        val bhramariSec = PlayerEngine.recommendedDurationSeconds("bhramari", ratio = listOf(4, 0, 8, 0), totalRounds = 7)
        return listOf(
            CycleStepItem(
                id = "kapalbhati",
                title = "Kapalbhati",
                subtitle = "$strokes strokes × $rounds @ 60 bpm",
                durationSeconds = kapalSec,
                ratio = listOf(0, 0, 0, 0),
                strokes = strokes,
                rounds = rounds,
                strokePaceBpm = 60,
                mudra = "Chin Mudra",
                guidanceMode = GuidanceMode.SOUND_ONLY.key,
                soundPalette = palette,
                isPranayamaWithPacer = true,
            ),
            CycleStepItem(
                id = "nadi_shodhana",
                title = "Nadi Shodhana",
                subtitle = "4:0:8 · 8 full rounds",
                durationSeconds = nadiSec,
                ratio = listOf(4, 0, 8, 0),
                rounds = 8,
                mudra = "Vishnu Mudra",
                guidanceMode = GuidanceMode.VOICE_AND_SOUND.key,
                soundPalette = palette,
                isPranayamaWithPacer = true,
            ),
            CycleStepItem(
                id = "bhramari",
                title = "Bhramari",
                subtitle = "Ear Tragus · 7 cycles",
                durationSeconds = bhramariSec,
                ratio = listOf(4, 0, 8, 0),
                rounds = 7,
                mudra = "Ear Tragus",
                guidanceMode = GuidanceMode.SOUND_ONLY.key,
                soundPalette = palette,
                isPranayamaWithPacer = true,
            ),
            CycleStepItem(
                id = "breath_awareness",
                title = "Breath Dhyan",
                subtitle = "Nostril awareness",
                durationSeconds = 5 * 60,
                breathAnchor = BreathAnchor.NOSTRILS.name,
                guidanceMode = GuidanceMode.SILENT.key,
                soundPalette = palette,
                isPranayamaWithPacer = false,
            ),
        )
    }

    private fun buildDefaultNightCircuit(
        audioPrefs: AudioPreferences,
        mantraId: String,
    ): List<CycleStepItem> {
        val palette = audioPrefs.soundPalette.name
        val bhramariSec = PlayerEngine.recommendedDurationSeconds("bhramari", ratio = listOf(4, 0, 8, 0), totalRounds = 7)
        return listOf(
            CycleStepItem(
                id = "naam_jaap",
                title = "Naam Japa",
                subtitle = "108-bead mantra flow",
                durationSeconds = 6 * 60,
                mantraId = mantraId,
                japaChantMode = "progressive",
                malaTargetBeads = 108,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND.key,
                soundPalette = palette,
                isPranayamaWithPacer = false,
            ),
            CycleStepItem(
                id = "bhramari",
                title = "Bhramari",
                subtitle = "Ear Tragus · 7 cycles",
                durationSeconds = bhramariSec,
                ratio = listOf(4, 0, 8, 0),
                rounds = 7,
                mudra = "Ear Tragus",
                guidanceMode = GuidanceMode.SOUND_ONLY.key,
                soundPalette = palette,
                isPranayamaWithPacer = true,
            ),
            CycleStepItem(
                id = "yoga_nidra",
                title = "Yoga Nidra",
                subtitle = "Guided deep rest",
                durationSeconds = 10 * 60,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND.key,
                soundPalette = palette,
                isPranayamaWithPacer = false,
            ),
        )
    }

    private fun buildExerciseCatalog(
        config: PracticeConfig,
        defaultAudio: AudioPreferences,
        defaultMantraId: String,
        overrides: Map<String, CycleStepItem>,
    ): List<ExerciseConfigModel> {
        val defaultMode = when {
            defaultAudio.voiceEnabled && defaultAudio.audioTonesEnabled -> GuidanceMode.VOICE_AND_SOUND
            defaultAudio.audioTonesEnabled -> GuidanceMode.SOUND_ONLY
            else -> GuidanceMode.SILENT
        }
        val kapalCfg = config.getLevel(2)?.kapalbhati
        val baseList = listOf(
            // Pranayama (6) — beginner-safe defaults; duration auto-synced from rounds & rhythm
            ExerciseConfigModel(
                id = "nadi_shodhana",
                title = "Nadi Shodhana",
                essence = "Alternate nostril balance",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 3,
                isPranayamaWithPacer = true,
                ratio = listOf(4, 0, 8, 0),
                rounds = 8,
                mudra = "Vishnu Mudra",
                guidanceMode = defaultMode,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Sit upright with a relaxed spine. Close the right nostril gently with your thumb to inhale left, then alternate smoothly without strain.",
            ),
            ExerciseConfigModel(
                id = "kapalbhati",
                title = "Kapalbhati",
                essence = "Cleansing rhythmic exhale",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 2,
                isPranayamaWithPacer = true,
                ratio = listOf(0, 0, 0, 0),
                strokesPerRound = kapalCfg?.strokesPerRoundLadder?.firstOrNull() ?: 30,
                rounds = kapalCfg?.rounds ?: 3,
                strokePaceBpm = 60,
                mudra = "Chin Mudra",
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Keep shoulders still. Exhale briskly by drawing the lower abdomen inward; let each inhalation happen passively.",
            ),
            ExerciseConfigModel(
                id = "ujjayi",
                title = "Ujjayi",
                essence = "Deep ocean breath",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 2,
                isPranayamaWithPacer = true,
                ratio = listOf(4, 0, 6, 0),
                rounds = 12,
                mudra = "Jnana Mudra",
                guidanceMode = defaultMode,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Softly narrow the back of the throat to create a whisper-quiet ocean wave sound on both inhale and exhale.",
            ),
            ExerciseConfigModel(
                id = "bhramari",
                title = "Bhramari",
                essence = "Calming humming bee",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 2,
                isPranayamaWithPacer = true,
                ratio = listOf(4, 0, 8, 0),
                rounds = 7,
                mudra = "Ear Tragus",
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Gently press the ear tragi or rest fingers lightly in Shanmukhi Mudra. Exhale with a smooth, resonant hum.",
            ),
            ExerciseConfigModel(
                id = "sheetali",
                title = "Sheetali",
                essence = "Cooling soothing breath",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 2,
                isPranayamaWithPacer = true,
                ratio = listOf(4, 0, 8, 0),
                rounds = 12,
                styleOption = "Sheetali",
                guidanceMode = defaultMode,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Curl the tongue lengthwise (or lightly touch teeth for Sheetkari), inhale cool air gently, and exhale slowly through the nose.",
            ),
            ExerciseConfigModel(
                id = "bhastrika",
                title = "Bhastrika",
                essence = "Vitalizing bellows breath",
                category = ExploreCategory.PRANAYAMA,
                durationMinutes = 2,
                isPranayamaWithPacer = true,
                ratio = listOf(0, 0, 0, 0),
                strokesPerRound = 15,
                rounds = 3,
                strokePaceBpm = 40,
                mudra = "Chin Mudra",
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = defaultAudio.soundPalette,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Equal, rhythmic active inhales and exhales like a bellows. Rest in effortless stillness between rounds.",
            ),
            // Dhyan (5)
            ExerciseConfigModel(
                id = "breath_awareness",
                title = "Breath Awareness",
                essence = "Natural nostril stillness",
                category = ExploreCategory.DHYAN,
                durationMinutes = 10,
                isPranayamaWithPacer = false,
                breathAnchor = BreathAnchor.NOSTRILS,
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = SoundPalette.TEMPLE_BELL,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Release all control of the breath. Gently notice the cool incoming air and warm outgoing flow at your chosen anchor.",
            ),
            ExerciseConfigModel(
                id = "naam_jaap",
                title = "Naam Japa",
                essence = "108-bead mantra flow",
                category = ExploreCategory.DHYAN,
                durationMinutes = 10,
                isPranayamaWithPacer = false,
                mantraId = defaultMantraId,
                japaChantMode = "progressive",
                malaTargetBeads = 108,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
                soundPalette = SoundPalette.SINGING_BOWL,
                hapticsEnabled = true,
                techniqueTip = "Move gently from spoken chanting (Aloud) to Whisper to Silent inner repetition, or pick your preferred mode directly. Tap anywhere on the mala ring to count beads.",
            ),
            ExerciseConfigModel(
                id = "yoga_nidra",
                title = "Yoga Nidra",
                essence = "Guided deep rest",
                category = ExploreCategory.DHYAN,
                durationMinutes = 20,
                isPranayamaWithPacer = false,
                guidanceMode = GuidanceMode.VOICE_AND_SOUND,
                soundPalette = SoundPalette.SINGING_BOWL,
                hapticsEnabled = false,
                techniqueTip = "Lie comfortably flat on your back in Savasana with palms facing up. Follow the voice effortlessly while remaining awake inside.",
            ),
            ExerciseConfigModel(
                id = "trataka",
                title = "Trataka",
                essence = "Steady flame focus",
                category = ExploreCategory.DHYAN,
                durationMinutes = 6,
                isPranayamaWithPacer = false,
                rounds = 3,
                tratakaOpenSeconds = 60,
                tratakaClosedSeconds = 60,
                guidanceMode = GuidanceMode.SOUND_ONLY,
                soundPalette = SoundPalette.SINGING_BOWL,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Gaze softly at a steady flame or single point without straining; when eyes close, rest awareness on the quiet afterimage.",
            ),
            ExerciseConfigModel(
                id = "antar_mouna",
                title = "Antar Mouna",
                essence = "Silent inner witness",
                category = ExploreCategory.DHYAN,
                durationMinutes = 15,
                isPranayamaWithPacer = false,
                antarMounaStages = 3,
                guidanceMode = GuidanceMode.SILENT,
                soundPalette = SoundPalette.SINGING_BOWL,
                hapticsEnabled = defaultAudio.hapticsEnabled,
                techniqueTip = "Sit as a quiet witness. Observe sounds, sensations, and thoughts passing like clouds without holding or pushing them away.",
            ),
        )

        return baseList.map { base ->
            val saved = overrides[base.id]
            enforceRatioInvariants(if (saved != null) mergeStepIntoExercise(base, saved, defaultAudio) else base)
        }
    }

    private fun mergeStepIntoExercise(
        base: ExerciseConfigModel,
        step: CycleStepItem,
        defaultAudio: AudioPreferences,
    ): ExerciseConfigModel {
        val anchor = step.breathAnchor?.let { raw ->
            BreathAnchor.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: base.breathAnchor
        val palette = step.soundPalette?.let { raw ->
            SoundPalette.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: base.soundPalette
        val mode = step.guidanceMode?.let { GuidanceMode.fromKey(it) } ?: base.guidanceMode
        return base.copy(
            durationMinutes = ((step.durationSeconds + 30) / 60).coerceAtLeast(1),
            ratio = step.ratio ?: base.ratio,
            strokesPerRound = step.strokes ?: base.strokesPerRound,
            rounds = step.rounds ?: base.rounds,
            strokePaceBpm = step.strokePaceBpm ?: base.strokePaceBpm,
            mudra = step.mudra ?: base.mudra,
            styleOption = step.styleOption ?: base.styleOption,
            breathAnchor = anchor,
            mantraId = step.mantraId ?: base.mantraId,
            japaChantMode = step.japaChantMode ?: base.japaChantMode,
            malaTargetBeads = step.malaTargetBeads ?: base.malaTargetBeads,
            tratakaOpenSeconds = step.tratakaOpenSeconds ?: base.tratakaOpenSeconds,
            tratakaClosedSeconds = step.tratakaClosedSeconds ?: base.tratakaClosedSeconds,
            antarMounaStages = step.antarMounaStages ?: base.antarMounaStages,
            guidanceMode = mode,
            soundPalette = palette,
            hapticsEnabled = defaultAudio.hapticsEnabled,
        )
    }

    private fun fallbackExerciseForStep(step: CycleStepItem, audio: AudioPreferences): ExerciseConfigModel =
        ExerciseConfigModel(
            id = step.id,
            title = step.title,
            essence = step.subtitle,
            category = if (step.isPranayamaWithPacer) ExploreCategory.PRANAYAMA else ExploreCategory.DHYAN,
            durationMinutes = (step.durationSeconds / 60).coerceAtLeast(1),
            isPranayamaWithPacer = step.isPranayamaWithPacer,
            ratio = step.ratio ?: listOf(4, 0, 4, 0),
            guidanceMode = resolveStepGuidance(step, audio),
            soundPalette = resolveStepPalette(step, audio),
            hapticsEnabled = audio.hapticsEnabled,
        )

    private fun resolveStepGuidance(step: CycleStepItem, prefs: AudioPreferences): GuidanceMode {
        // Respect global user mutes in Preferences while preserving quieter step defaults (e.g. silent Dhyan)
        if (!prefs.voiceEnabled && !prefs.audioTonesEnabled) return GuidanceMode.SILENT
        val stepMode = step.guidanceMode?.let { GuidanceMode.fromKey(it) } ?: defaultGuidanceFromPrefs(prefs)
        return when {
            stepMode == GuidanceMode.SILENT -> GuidanceMode.SILENT
            !prefs.audioTonesEnabled && !prefs.voiceEnabled -> GuidanceMode.SILENT
            !prefs.voiceEnabled -> GuidanceMode.SOUND_ONLY
            else -> stepMode
        }
    }

    private fun resolveStepPalette(step: CycleStepItem, prefs: AudioPreferences): SoundPalette =
        step.soundPalette?.let { raw ->
            SoundPalette.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: prefs.soundPalette

    private fun isJapaStep(step: CycleStepItem): Boolean =
        step.id.contains("naam", ignoreCase = true) || step.id.contains("japa", ignoreCase = true)

    private fun isBreathAwarenessStep(step: CycleStepItem): Boolean =
        step.id == "breath_awareness"

    private fun parseBreathAnchor(raw: String?): BreathAnchor =
        raw?.let { value -> BreathAnchor.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
            ?: BreathAnchor.NOSTRILS

    private fun resolveLockedJapaStage(mode: String?): JapaStage? = when (mode?.lowercase()) {
        "vaikhari" -> JapaStage.VAIKHARI
        "upamshu" -> JapaStage.UPAMSHU
        "manasika" -> JapaStage.MANASIKA
        else -> null
    }

    private fun stopStrokePulseJob() {
        strokePulseJob?.cancel()
        strokePulseJob = null
        activeStrokeIntervalMs = 0L
    }

    private fun dispatchPranayamaFrameAudio(
        frame: PracticePhaseFrame,
        gEngine: AudioGuidanceEngine,
        activeGuidance: GuidanceMode,
        isPhaseTransition: Boolean,
    ) {
        if (frame.emitBeatPulse) {
            val interval = frame.strokeIntervalMs.takeIf { it > 0L } ?: 1_000L
            if (interval == 1_000L) {
                stopStrokePulseJob()
                // 60 bpm exact 1-second sync with main ticker — silent on holds/rests
                if (activeGuidance != GuidanceMode.SILENT) {
                    container.audioService.playTick()
                }
            } else if (strokePulseJob?.isActive != true || activeStrokeIntervalMs != interval) {
                stopStrokePulseJob()
                activeStrokeIntervalMs = interval
                strokePulseJob = viewModelScope.launch(tickerDispatcher) {
                    while (true) {
                        val p = _uiState.value.player
                        if (!p.isActive || p.isPaused || p.isTransitioning) break
                        if (p.guidanceMode != GuidanceMode.SILENT) {
                            container.audioService.playTick()
                        }
                        delay(interval)
                    }
                }
            }
        } else {
            stopStrokePulseJob()
            if (isPhaseTransition) {
                val cue = gEngine.getCueForPhaseTransition(
                    phase = frame.phase,
                    cycleNumber = frame.currentRound,
                    voiceCueOverride = frame.voiceCueOverride,
                )
                container.practiceAudioService.dispatchCue(cue, activeGuidance.toWeaningStage())
            }
        }
    }

    private fun maybeStartAmbientTanpura(practiceId: String, guidanceMode: GuidanceMode) {
        if (!_uiState.value.audioPreferences.tanpuraDroneEnabled) return
        if (guidanceMode == GuidanceMode.SILENT) return
        if (practiceId == "bhramari" || practiceId == "yoga_nidra" || practiceId == "antar_mouna") return
        container.audioService.playTrack(AudioGuidanceEngine.AMBIENT_TANPURA, looping = true)
    }

    private fun isYogaNidraStep(step: CycleStepItem): Boolean =
        step.id == "yoga_nidra"

    private fun startCycleStepYogaNidraTrack(
        step: CycleStepItem,
        guidanceMode: GuidanceMode,
    ) {
        nidraDownloadJob?.cancel()
        val mins = (step.durationSeconds / 60).coerceAtLeast(1)
        val nidra = YogaNidraPlayer(durationMinutes = mins, clock = clock)
        yogaNidraPlayer = nidra
        if (guidanceMode != GuidanceMode.VOICE_AND_SOUND) {
            nidra.start()
            return
        }

        val cached = container.yogaNidraTrackRepository.localFileIfReady(mins)
        if (cached != null) {
            nidra.start()
            container.audioService.playTrack(cached.absolutePath, looping = false)
            return
        }

        cycleSequencer?.pause()
        _uiState.update { cur ->
            cur.copy(
                player = cur.player.copy(
                    isDownloadingAudio = true,
                    audioDownloadProgress = null,
                    audioDownloadNotice = null,
                    yogaNidraStage = "Preparing ${nidra.resolveBucketMinutes()} min guided audio…",
                ),
            )
        }
        nidraDownloadJob = viewModelScope.launch {
            val outcome = container.yogaNidraTrackRepository.ensureTrack(mins) { progress ->
                _uiState.update { cur ->
                    if (!cur.player.isActive) cur else cur.copy(
                        player = cur.player.copy(audioDownloadProgress = progress),
                    )
                }
            }
            if (!_uiState.value.player.isActive || yogaNidraPlayer !== nidra) return@launch

            val refreshedDurations = container.yogaNidraTrackRepository.downloadedTrackDurations()
            nidra.start()
            if (!_uiState.value.player.isPaused) {
                cycleSequencer?.resume()
            }
            when (outcome) {
                is YogaNidraTrackResolution.Ready -> {
                    container.audioService.playTrack(outcome.localFilePath, looping = false)
                    _uiState.update { cur ->
                        cur.copy(
                            downloadedNidraDurations = refreshedDurations,
                            player = cur.player.copy(
                                isDownloadingAudio = false,
                                audioDownloadProgress = null,
                                audioDownloadNotice = null,
                                yogaNidraStage = nidra.currentStageName(),
                            ),
                        )
                    }
                }
                is YogaNidraTrackResolution.FallbackAmbient -> {
                    container.audioService.playTrack(outcome.ambientAssetPath, looping = true)
                    _uiState.update { cur ->
                        cur.copy(
                            downloadedNidraDurations = refreshedDurations,
                            player = cur.player.copy(
                                isDownloadingAudio = false,
                                audioDownloadProgress = null,
                                audioDownloadNotice = "Offline · playing calm ambient soundscape",
                                yogaNidraStage = nidra.currentStageName(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun anchorLabel(anchor: BreathAnchor): String = when (anchor) {
        BreathAnchor.NOSTRILS -> "Nostril Rim"
        BreathAnchor.NAVEL -> "Navel Center"
        BreathAnchor.CHEST -> "Heart Space"
        BreathAnchor.SPONTANEOUS_PAUSE -> "Natural Pause"
    }

    private fun computeProgressSnapshot(
        sessions: List<SessionRecord>,
        today: LocalDate,
        displayedMonth: YearMonth,
    ): ProgressSnapshot {
        val realSessions = sessions.filter { !it.isVishrama }
        val totalSeconds = realSessions.sumOf { it.durationSeconds }
        val totalMinutes = if (totalSeconds > 0) ((totalSeconds + 30) / 60).coerceAtLeast(1) else 0
        val practicedDays = realSessions.map { it.epochDay }.toSet()

        // Calm rhythm days (consecutive days practiced ending today or yesterday)
        val todayEpoch = today.toEpochDay()
        var cursor = if (todayEpoch in practicedDays) todayEpoch else todayEpoch - 1
        var rhythm = 0
        while (cursor in practicedDays) {
            rhythm++
            cursor--
        }

        // Current week Monday..Sunday bars
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val dayInitials = listOf("M", "T", "W", "T", "F", "S", "S")
        val minutesByDay = realSessions.groupBy { it.epochDay }
            .mapValues { (_, list) -> (list.sumOf { it.durationSeconds } / 60).coerceAtLeast(1) }

        val bars = (0..6).map { offset ->
            val date = monday.plusDays(offset.toLong())
            val ep = date.toEpochDay()
            DayMinutesBar(
                dayInitial = dayInitials[offset],
                epochDay = ep,
                minutes = minutesByDay[ep] ?: 0,
                isToday = date == today,
            )
        }
        val weeklyTotal = bars.sumOf { it.minutes }
        val activeDaysInWeek = bars.count { it.minutes > 0 }.coerceAtLeast(1)
        val weeklyAvg = (weeklyTotal.toDouble() / activeDaysInWeek).roundToInt()

        return ProgressSnapshot(
            totalMinutes = totalMinutes,
            totalSessions = realSessions.size,
            rhythmDays = rhythm,
            practicedEpochDays = practicedDays,
            displayedMonth = displayedMonth,
            weeklyBars = bars,
            weeklyTotalMinutes = weeklyTotal,
            weeklyAverageMinutes = if (weeklyTotal == 0) 0 else weeklyAvg,
            recentSessions = realSessions.takeLast(12).reversed(),
        )
    }

    class Factory(
        private val context: Context,
        private val container: AbhyasContainer = AbhyasContainer(context.applicationContext),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return AbhyasViewModel(
                container = container,
                onUpdateForeground = { title, paused ->
                    runCatching { PracticePlaybackService.start(appCtx, sessionTitle = title, isPaused = paused) }
                },
                onStopForeground = { runCatching { PracticePlaybackService.stop(appCtx) } },
                onSyncReminders = { settings ->
                    runCatching { ReminderScheduler.syncAlarms(appCtx, settings) }
                },
            ) as T
        }
    }
}
