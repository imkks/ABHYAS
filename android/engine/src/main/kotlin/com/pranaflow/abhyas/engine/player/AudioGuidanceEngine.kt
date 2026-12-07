package com.pranaflow.abhyas.engine.player

enum class AudioGuidanceLevel {
    STAGE_1_GUIDED,      // Pre-flight instruction + 1-word cues + earcons + pulse
    STAGE_2_CUED,        // Phase name cue + earcons (no verbal counting)
    STAGE_3_SONIC_TIMER, // Harmonic earcons only, zero spoken voice
    STAGE_4_SELF_LED,    // Start, halfway, and end bells only; silence during cycles
    STAGE_5_INDEPENDENT, // Silent self-assessment mode
}

enum class SoundPalette(val prefix: String) {
    SINGING_BOWL("singingBowl"),
    TEMPLE_BELL("templeBell"),
    WOODBLOCK("woodblock"),
    FLUTE_HARMONIC("fluteHarmonic"),
}

enum class AudioCueType {
    SETTLING_START,
    SETTLING_TICK,
    PRACTICE_START,
    PHASE_TRANSITION,
    PACING_PULSE,
    HALFWAY_POINT,
    CYCLE_COMPLETE,
    SESSION_ENDING,
    INTEGRATION_START,
    INTEGRATION_COMPLETE,
    EMERGENCY_GROUNDING,
}

enum class HandsFreeAction {
    TOGGLE_PLAY_PAUSE,
    NEXT_PHASE_OR_CYCLE,
    EMERGENCY_STOP,
    REPEAT_CUE,
}

data class AudioCueEvent(
    val type: AudioCueType,
    val phase: PracticePhase? = null,
    val spokenText: String? = null,
    val voiceAssetIdentifier: String? = null,
    val soundIdentifier: String,
    val soundPitch: Float = 1.0f,
    val triggerHaptic: Boolean = true,
)

/**
 * Pure Kotlin audio guidance planner and state coordinator.
 * Separates language-neutral acoustic cues (`audio/cues/`) from language-specific dry voice packs
 * (`audio/voice/<lang>/`) so users can toggle voice, bells, and haptics independently.
 */
class AudioGuidanceEngine(
    val palette: SoundPalette = SoundPalette.SINGING_BOWL,
    val weaningStage: Int = 1,
    val settlingDurationSeconds: Int = 10,
    val integrationDurationSeconds: Int = 60,
    val voiceLanguage: String = "en",
) {
    var settlingSecondsLeft: Int = settlingDurationSeconds
        private set
    var integrationSecondsLeft: Int = integrationDurationSeconds
        private set
    var isSettling: Boolean = false
        private set
    var isIntegrating: Boolean = false
        private set

    val guidanceLevel: AudioGuidanceLevel
        get() = when (weaningStage) {
            1 -> AudioGuidanceLevel.STAGE_1_GUIDED
            2 -> AudioGuidanceLevel.STAGE_2_CUED
            3 -> AudioGuidanceLevel.STAGE_3_SONIC_TIMER
            4 -> AudioGuidanceLevel.STAGE_4_SELF_LED
            else -> AudioGuidanceLevel.STAGE_5_INDEPENDENT
        }

    private fun voiceKey(fileName: String): String = "audio/voice/$voiceLanguage/$fileName"

    fun startSettlingBuffer(): AudioCueEvent {
        isSettling = true
        settlingSecondsLeft = settlingDurationSeconds
        isIntegrating = false

        val spokenText = if (weaningStage <= 2) {
            "Take your seat, close your eyes, and settle into posture."
        } else {
            null
        }
        val voiceAsset = if (weaningStage <= 2) voiceKey("voice_settle.wav") else null

        return AudioCueEvent(
            type = AudioCueType.SETTLING_START,
            spokenText = spokenText,
            voiceAssetIdentifier = voiceAsset,
            soundIdentifier = CUE_BELL_DEEP,
            soundPitch = 1.0f,
            triggerHaptic = weaningStage < 5,
        )
    }

    fun tickSettlingBuffer(): AudioCueEvent? {
        if (!isSettling) return null
        if (settlingSecondsLeft > 0) {
            settlingSecondsLeft--
        }

        if (settlingSecondsLeft == 0) {
            isSettling = false
            return AudioCueEvent(
                type = AudioCueType.PRACTICE_START,
                spokenText = if (weaningStage <= 2) "Begin." else null,
                voiceAssetIdentifier = if (weaningStage <= 2) voiceKey("voice_begin.wav") else null,
                soundIdentifier = CUE_BELL_DEEP,
                soundPitch = 1.0f,
                triggerHaptic = weaningStage < 5,
            )
        }

        if (settlingSecondsLeft in 1..3) {
            return AudioCueEvent(
                type = AudioCueType.SETTLING_TICK,
                spokenText = if (weaningStage == 1) "$settlingSecondsLeft" else null,
                voiceAssetIdentifier = if (weaningStage == 1) voiceKey("voice_count_$settlingSecondsLeft.wav") else null,
                soundIdentifier = CUE_PULSE_SOFT,
                soundPitch = 1.0f,
                triggerHaptic = weaningStage < 5,
            )
        }

        return null
    }

    fun getSessionStartLeadInCue(): AudioCueEvent {
        val voice = if (weaningStage <= 2) voiceKey("voice_lets_begin.wav") else null
        return AudioCueEvent(
            type = AudioCueType.SETTLING_START,
            spokenText = if (weaningStage <= 2) "Sit comfortably, soften your shoulders… let's begin." else null,
            voiceAssetIdentifier = voice,
            soundIdentifier = if (weaningStage <= 3) CUE_BELL_DEEP else "silence",
            soundPitch = 1.0f,
            triggerHaptic = weaningStage < 5,
        )
    }

    fun getCircuitTransitionCue(): AudioCueEvent {
        val voice = if (weaningStage <= 2) voiceKey("voice_next_practice.wav") else null
        return AudioCueEvent(
            type = AudioCueType.PHASE_TRANSITION,
            phase = PracticePhase.NATURAL_BREATH,
            spokenText = if (weaningStage <= 2) "Practice complete. Rest a moment as we move on." else null,
            voiceAssetIdentifier = voice,
            soundIdentifier = if (weaningStage <= 3) CUE_BELL_DEEP else "silence",
            soundPitch = 0.96f,
            triggerHaptic = weaningStage < 5,
        )
    }

    fun getTratakaCloseEyesCue(): AudioCueEvent {
        val voice = if (weaningStage <= 2) voiceKey("voice_trataka_close.wav") else null
        return AudioCueEvent(
            type = AudioCueType.PHASE_TRANSITION,
            spokenText = if (weaningStage <= 2) "Gently close your eyes, and observe the quiet light within." else null,
            voiceAssetIdentifier = voice,
            soundIdentifier = if (weaningStage <= 3) CUE_CHIME_SOFT else "silence",
            soundPitch = 0.94f,
            triggerHaptic = weaningStage < 5,
        )
    }

    fun getCueForPhaseTransition(
        phase: PracticePhase,
        cycleNumber: Int,
        voiceCueOverride: String? = null,
    ): AudioCueEvent {
        val level = guidanceLevel
        var soundKey: String
        var pitch = 1.0f
        var spokenText: String? = null
        var voiceAsset: String? = null

        when (phase) {
            PracticePhase.PURAKA -> {
                soundKey = CUE_CHIME_SOFT
                pitch = 1.06f
                if (level == AudioGuidanceLevel.STAGE_1_GUIDED || level == AudioGuidanceLevel.STAGE_2_CUED) {
                    spokenText = "Inhale"
                    voiceAsset = voiceKey("voice_puraka.wav")
                }
            }
            PracticePhase.ANTAR_KUMBHAKA -> {
                soundKey = CUE_CHIME_SOFT
                pitch = 1.00f
                if (level == AudioGuidanceLevel.STAGE_1_GUIDED || level == AudioGuidanceLevel.STAGE_2_CUED) {
                    spokenText = "Hold"
                    voiceAsset = voiceKey("voice_kumbhaka.wav")
                }
            }
            PracticePhase.RECHAKA -> {
                soundKey = CUE_CHIME_SOFT
                pitch = 0.90f
                if (level == AudioGuidanceLevel.STAGE_1_GUIDED || level == AudioGuidanceLevel.STAGE_2_CUED) {
                    spokenText = "Exhale"
                    voiceAsset = voiceKey("voice_rechaka.wav")
                }
            }
            PracticePhase.BAHYA_KUMBHAKA -> {
                soundKey = CUE_CHIME_SOFT
                pitch = 0.86f
                if (level == AudioGuidanceLevel.STAGE_1_GUIDED || level == AudioGuidanceLevel.STAGE_2_CUED) {
                    spokenText = "Suspend"
                    voiceAsset = voiceKey("voice_bahya.wav")
                }
            }
            PracticePhase.NATURAL_BREATH -> {
                soundKey = CUE_BELL_DEEP
                pitch = 0.96f
                spokenText = "Ease your breath. Rest naturally."
                voiceAsset = voiceKey("voice_rest.wav")
            }
        }

        if (voiceCueOverride != null) {
            if (voiceCueOverride.isBlank()) {
                voiceAsset = null
                spokenText = null
            } else if (level == AudioGuidanceLevel.STAGE_1_GUIDED || level == AudioGuidanceLevel.STAGE_2_CUED) {
                voiceAsset = voiceKey(voiceCueOverride)
            }
        }

        if (level == AudioGuidanceLevel.STAGE_3_SONIC_TIMER) {
            spokenText = null
            voiceAsset = null
        } else if (level == AudioGuidanceLevel.STAGE_4_SELF_LED || level == AudioGuidanceLevel.STAGE_5_INDEPENDENT) {
            spokenText = null
            voiceAsset = null
            soundKey = "silence"
        }

        return AudioCueEvent(
            type = AudioCueType.PHASE_TRANSITION,
            phase = phase,
            spokenText = spokenText,
            voiceAssetIdentifier = voiceAsset,
            soundIdentifier = soundKey,
            soundPitch = pitch,
            triggerHaptic = level != AudioGuidanceLevel.STAGE_5_INDEPENDENT,
        )
    }

    /**
     * AC-9: Emergency exit audio cue returning immediately to natural breath.
     */
    fun getEmergencyGroundingCue(): AudioCueEvent {
        isSettling = false
        isIntegrating = false
        return AudioCueEvent(
            type = AudioCueType.EMERGENCY_GROUNDING,
            phase = PracticePhase.NATURAL_BREATH,
            spokenText = "Ease your breath. Rest naturally.",
            voiceAssetIdentifier = voiceKey("voice_rest.wav"),
            soundIdentifier = CUE_BELL_DEEP,
            soundPitch = 0.96f,
            triggerHaptic = true,
        )
    }

    fun startIntegrationBuffer(): AudioCueEvent {
        isIntegrating = true
        isSettling = false
        integrationSecondsLeft = integrationDurationSeconds

        return AudioCueEvent(
            type = AudioCueType.INTEGRATION_START,
            spokenText = if (weaningStage <= 2) "Practice complete. Remain still and observe the breath." else null,
            voiceAssetIdentifier = if (weaningStage <= 2) voiceKey("voice_complete.wav") else null,
            soundIdentifier = CUE_BELL_DEEP,
            soundPitch = 1.0f,
            triggerHaptic = weaningStage < 5,
        )
    }

    fun tickIntegrationBuffer(): AudioCueEvent? {
        if (!isIntegrating) return null
        if (integrationSecondsLeft > 0) {
            integrationSecondsLeft--
        }
        if (integrationSecondsLeft == 0) {
            isIntegrating = false
            return AudioCueEvent(
                type = AudioCueType.INTEGRATION_COMPLETE,
                spokenText = "When you are ready, gently open your eyes.",
                voiceAssetIdentifier = voiceKey("voice_open_eyes.wav"),
                soundIdentifier = CUE_BELL_DEEP,
                soundPitch = 1.0f,
                triggerHaptic = weaningStage < 5,
            )
        }
        return null
    }

    companion object {
        const val CUE_BELL_DEEP = "audio/cues/bell_deep.wav"
        const val CUE_CHIME_SOFT = "audio/cues/chime_soft.wav"
        const val CUE_PULSE_SOFT = "audio/cues/pulse_soft.wav"
        const val AMBIENT_TANPURA = "audio/ambient/tanpura_drone.mp3"
        const val AMBIENT_DRONE = "audio/ambient/ambient_drone.mp3"
    }
}
