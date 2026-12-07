package com.pranaflow.abhyas.engine.player

import com.pranaflow.abhyas.engine.clock.MonotonicClock
import com.pranaflow.abhyas.engine.clock.SystemMonotonicClock
import com.pranaflow.abhyas.engine.safety.SafetyRulesEngine
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToLong

enum class PracticePhase {
    PURAKA,
    ANTAR_KUMBHAKA,
    RECHAKA,
    BAHYA_KUMBHAKA,
    NATURAL_BREATH,
}

data class PracticePhaseFrame(
    val phase: PracticePhase,
    val phaseTitle: String,
    val secondsInPhase: Int,
    val phaseTargetSeconds: Int,
    val currentRound: Int,
    val totalRounds: Int,
    val cueText: String,
    val maxAllowedHoldSeconds: Int,
    val holdCapReached: Boolean = false,
    val emitBeatPulse: Boolean = false,
    val strokeIntervalMs: Long = 0L,
    val voiceCueOverride: String? = null, // null = default phase voice, "" = chime-only (voice fade-back), non-blank = explicit file name
)

/**
 * Pure Kotlin breathwork player state machine with monotonic clock timing and strict safety hold caps (SR-05, SR-07, AC-2, AC-9).
 */
class PlayerEngine(
    val holdCapFractionOfCht: Double,
    val levelCapSeconds: Int,
    val userChtSeconds: Int,
    val bahyaCapSeconds: Int = levelCapSeconds,
    val targetCycles: Int? = null,
    private val clock: MonotonicClock = SystemMonotonicClock,
) {
    private var accumulatedMillis: Long = 0L
    private var activeStartMillis: Long? = null
    private var isPausedState: Boolean = false

    var currentCycle: Int = 1
        private set

    var currentPhase: PracticePhase = PracticePhase.PURAKA
        private set

    val isRunning: Boolean
        get() = activeStartMillis != null && !isPausedState

    val isPaused: Boolean
        get() = isPausedState

    val isTargetCyclesReached: Boolean
        get() = targetCycles != null && currentCycle > targetCycles

    fun startTimer() {
        accumulatedMillis = 0L
        activeStartMillis = clock.elapsedMillis()
        isPausedState = false
    }

    fun pauseTimer() {
        val start = activeStartMillis ?: return
        accumulatedMillis += (clock.elapsedMillis() - start).coerceAtLeast(0L)
        activeStartMillis = null
        isPausedState = true
    }

    fun resumeTimer() {
        if (activeStartMillis == null) {
            activeStartMillis = clock.elapsedMillis()
            isPausedState = false
        }
    }

    fun stopTimer() {
        accumulatedMillis = 0L
        activeStartMillis = null
        isPausedState = false
    }

    fun elapsedMillis(): Long {
        val runningDelta = activeStartMillis?.let { (clock.elapsedMillis() - it).coerceAtLeast(0L) } ?: 0L
        return accumulatedMillis + runningDelta
    }

    fun elapsedSeconds(): Int = (elapsedMillis() / 1_000L).toInt()

    fun incrementCycle() {
        currentCycle++
    }

    fun resetCycles() {
        currentCycle = 1
        currentPhase = PracticePhase.PURAKA
    }

    /**
     * AC-2 / SR-07: Hold capped strictly by min(levelCap, floor(userCht * holdCapFractionOfCht)).
     */
    fun calculateMaxHoldSeconds(): Int {
        val fraction = holdCapFractionOfCht.coerceIn(0.0, 1.0)
        val userCap = userChtSeconds.coerceAtLeast(0) * fraction
        return min(levelCapSeconds.coerceAtLeast(0).toDouble(), userCap).toInt().coerceAtLeast(0)
    }

    /**
     * Schedules an internal retention hold firmly capped by [calculateMaxHoldSeconds].
     */
    fun scheduleHold(ratioRequiredSeconds: Int): Int {
        val requested = ratioRequiredSeconds.coerceAtLeast(0)
        return min(requested, calculateMaxHoldSeconds())
    }

    /**
     * SR-05 & SR-07: Schedules external retention (Bahya Kumbhaka) so it NEVER exceeds
     * scheduled Antar Kumbhaka, level bahya cap, or CHT cap.
     */
    fun scheduleBahyaHold(ratioRequiredBahyaSeconds: Int, scheduledAntarSeconds: Int): Int {
        val requested = ratioRequiredBahyaSeconds.coerceAtLeast(0)
        val maxAllowed = minOf(
            scheduledAntarSeconds.coerceAtLeast(0),
            bahyaCapSeconds.coerceAtLeast(0),
            calculateMaxHoldSeconds(),
        )
        return min(requested, maxAllowed)
    }

    /**
     * Clamps any requested 4-part ratio [puraka, antar, rechaka, bahya] to safe engine caps.
     */
    fun resolveSafeRatio(requestedRatio: List<Int>): List<Int> {
        return SafetyRulesEngine.clampRatioToSafeCaps(
            ratioSeconds = requestedRatio,
            userChtSeconds = userChtSeconds,
            holdCapFractionOfCht = holdCapFractionOfCht,
            levelAntarCapSeconds = levelCapSeconds,
            levelBahyaCapSeconds = bahyaCapSeconds,
        )
    }

    /**
     * Classical state transitions; skips 0-second kumbhaka phases when ratio specifies 0.
     */
    fun getNextPhase(current: PracticePhase, activeRatio: List<Int>? = null): PracticePhase {
        val antar = activeRatio?.getOrNull(1) ?: 1
        val bahya = activeRatio?.getOrNull(3) ?: 1

        val next = when (current) {
            PracticePhase.PURAKA -> if (antar > 0) PracticePhase.ANTAR_KUMBHAKA else PracticePhase.RECHAKA
            PracticePhase.ANTAR_KUMBHAKA -> PracticePhase.RECHAKA
            PracticePhase.RECHAKA -> if (bahya > 0) {
                PracticePhase.BAHYA_KUMBHAKA
            } else {
                currentCycle++
                PracticePhase.PURAKA
            }
            PracticePhase.BAHYA_KUMBHAKA -> {
                currentCycle++
                PracticePhase.PURAKA
            }
            PracticePhase.NATURAL_BREATH -> PracticePhase.PURAKA
        }
        currentPhase = next
        return next
    }

    /**
     * AC-9: Immediately ends retention and transitions to natural breath.
     */
    fun returnToNaturalBreath(): PracticePhase {
        stopTimer()
        currentPhase = PracticePhase.NATURAL_BREATH
        return currentPhase
    }

    /**
     * Deterministic frame evaluation for a given step elapsed second across any Pranayama technique.
     * Guarantees zero UI-layer calculation of holds, caps, or phase boundaries.
     */
    fun evaluateFrame(
        practiceId: String,
        stepElapsedSeconds: Int,
        requestedRatio: List<Int>,
        strokesPerRound: Int = 30,
        totalRounds: Int = 3,
        strokePaceBpm: Int = 60,
        mudra: String? = null,
        styleOption: String? = null,
    ): PracticePhaseFrame {
        val normalizedId = practiceId.lowercase()
        val maxHold = calculateMaxHoldSeconds()
        val safeRatio = resolveSafeRatio(requestedRatio)
        val elapsed = stepElapsedSeconds.coerceAtLeast(0)
        val clampedRounds = totalRounds.coerceAtLeast(1)

        if (normalizedId.contains("kapal")) {
            val strokes = strokesPerRound.coerceIn(10, 120)
            val pace = strokePaceBpm.coerceIn(30, 90)
            val strokeSeconds = ceil(strokes * 60.0 / pace).toInt().coerceAtLeast(1)
            val intervalMs = (60_000.0 / pace).roundToLong().coerceIn(600L, 3_000L)
            val bahirHold = scheduleHold(requestedRatio.getOrNull(3) ?: 0)
            val purakaRelease = 4
            val restCalm = 8
            val restPrepNext = 4
            val restTotal = restCalm + restPrepNext // 12s clear gap between rounds
            val roundDuration = strokeSeconds + bahirHold + purakaRelease + restTotal
            val round = (elapsed / roundDuration) + 1
            val secInRound = elapsed % roundDuration

            return when {
                round > clampedRounds -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "KAPALBHATI COMPLETE",
                    secondsInPhase = 0,
                    phaseTargetSeconds = 0,
                    currentRound = clampedRounds,
                    totalRounds = clampedRounds,
                    cueText = "Rest in natural breath · Observe stillness",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "",
                )
                secInRound < strokeSeconds -> PracticePhaseFrame(
                    phase = PracticePhase.RECHAKA,
                    phaseTitle = "ACTIVE EXHALATIONS",
                    secondsInPhase = secInRound + 1,
                    phaseTargetSeconds = strokeSeconds,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Rhythmic abdominal exhales · Passive inhale · Chin Mudra",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = true,
                    strokeIntervalMs = intervalMs,
                    voiceCueOverride = "",
                )
                bahirHold > 0 && secInRound < strokeSeconds + bahirHold -> {
                    val holdSec = (secInRound - strokeSeconds) + 1
                    PracticePhaseFrame(
                        phase = PracticePhase.BAHYA_KUMBHAKA,
                        phaseTitle = "BAHIR KUMBHAKA (HOLD EMPTY)",
                        secondsInPhase = holdSec,
                        phaseTargetSeconds = bahirHold,
                        currentRound = round,
                        totalRounds = clampedRounds,
                        cueText = "Exhale completely · Hold outside gently · Silence",
                        maxAllowedHoldSeconds = maxHold,
                        holdCapReached = holdSec >= bahirHold,
                        emitBeatPulse = false,
                        voiceCueOverride = "voice_exhale_empty.wav",
                    )
                }
                secInRound < strokeSeconds + bahirHold + purakaRelease -> PracticePhaseFrame(
                    phase = PracticePhase.PURAKA,
                    phaseTitle = "SLOW INHALE RELEASE",
                    secondsInPhase = (secInRound - strokeSeconds - bahirHold) + 1,
                    phaseTargetSeconds = purakaRelease,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Release locks gently · Slow diaphragmatic inhalation",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_puraka.wav",
                )
                round < clampedRounds && secInRound >= strokeSeconds + bahirHold + purakaRelease + restCalm -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "PREPARE NEXT ROUND",
                    secondsInPhase = (secInRound - strokeSeconds - bahirHold - purakaRelease - restCalm) + 1,
                    phaseTargetSeconds = restPrepNext,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Round ${round + 1} · Take a gentle breath to begin",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_next_round.wav",
                )
                else -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "NATURAL REST",
                    secondsInPhase = (secInRound - strokeSeconds - bahirHold - purakaRelease) + 1,
                    phaseTargetSeconds = if (round < clampedRounds) restCalm else restTotal,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Round complete · Breathe naturally and rest",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_round_rest.wav",
                )
            }
        }

        if (normalizedId.contains("bhastrika")) {
            val strokes = strokesPerRound.coerceIn(10, 40)
            val pace = strokePaceBpm.coerceIn(20, 75)
            val strokeSeconds = ceil(strokes * 60.0 / pace).toInt().coerceAtLeast(1)
            val intervalMs = (60_000.0 / pace).roundToLong().coerceIn(800L, 3_000L)
            val antarHold = scheduleHold(requestedRatio.getOrNull(1) ?: 0)
            val exhaleRelease = 6
            val restCalm = 11
            val restPrepNext = 4
            val restTotal = restCalm + restPrepNext // 15s recovery gap between bellows rounds
            val roundDuration = strokeSeconds + antarHold + exhaleRelease + restTotal
            val round = (elapsed / roundDuration) + 1
            val secInRound = elapsed % roundDuration

            return when {
                round > clampedRounds -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "BHASTRIKA COMPLETE",
                    secondsInPhase = 0,
                    phaseTargetSeconds = 0,
                    currentRound = clampedRounds,
                    totalRounds = clampedRounds,
                    cueText = "Rest quietly · Observe vital stillness",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "",
                )
                secInRound < strokeSeconds -> PracticePhaseFrame(
                    phase = PracticePhase.PURAKA,
                    phaseTitle = "ACTIVE BELLOWS",
                    secondsInPhase = secInRound + 1,
                    phaseTargetSeconds = strokeSeconds,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Equal rhythmic inhale & exhale · Shoulders relaxed",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = true,
                    strokeIntervalMs = intervalMs,
                    voiceCueOverride = "",
                )
                antarHold > 0 && secInRound < strokeSeconds + antarHold -> {
                    val holdSec = (secInRound - strokeSeconds) + 1
                    PracticePhaseFrame(
                        phase = PracticePhase.ANTAR_KUMBHAKA,
                        phaseTitle = "ANTAR KUMBHAKA (HOLD IN)",
                        secondsInPhase = holdSec,
                        phaseTargetSeconds = antarHold,
                        currentRound = round,
                        totalRounds = clampedRounds,
                        cueText = "Deep breath in · Hold softly in silence",
                        maxAllowedHoldSeconds = maxHold,
                        holdCapReached = holdSec >= maxHold,
                        emitBeatPulse = false,
                        voiceCueOverride = "voice_kumbhaka.wav",
                    )
                }
                secInRound < strokeSeconds + antarHold + exhaleRelease -> PracticePhaseFrame(
                    phase = PracticePhase.RECHAKA,
                    phaseTitle = "SLOW EXHALE",
                    secondsInPhase = (secInRound - strokeSeconds - antarHold) + 1,
                    phaseTargetSeconds = exhaleRelease,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Unhurried, smooth exhalation",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_rechaka.wav",
                )
                round < clampedRounds && secInRound >= strokeSeconds + antarHold + exhaleRelease + restCalm -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "PREPARE NEXT ROUND",
                    secondsInPhase = (secInRound - strokeSeconds - antarHold - exhaleRelease - restCalm) + 1,
                    phaseTargetSeconds = restPrepNext,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Round ${round + 1} · Take a gentle breath to begin",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_next_round.wav",
                )
                else -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "NATURAL REST",
                    secondsInPhase = (secInRound - strokeSeconds - antarHold - exhaleRelease) + 1,
                    phaseTargetSeconds = if (round < clampedRounds) restCalm else restTotal,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Round complete · Breathe naturally and rest",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "voice_round_rest.wav",
                )
            }
        }

        if (normalizedId.contains("bhramari")) {
            val puraka = safeRatio[0]
            val antarHold = safeRatio[1]
            val humming = safeRatio[2].coerceAtLeast(6)
            val cycleTotal = puraka + antarHold + humming
            val round = (elapsed / cycleTotal) + 1
            val secInCycle = elapsed % cycleTotal
            val speakCycle = round <= 2
            val (inhaleCue, humCue) = when {
                mudra?.contains("Tragus", ignoreCase = true) == true ->
                    "Ear Tragus · Deep smooth inhalation" to "Gently press ear tragi · Steady humming resonance"
                mudra?.contains("Jnana", ignoreCase = true) == true ->
                    "Jnana Mudra · Deep smooth inhalation" to "Eyes closed softly · Steady humming resonance"
                else ->
                    "Shanmukhi Mudra · Deep smooth inhalation" to "Softly seal ears & eyes · Steady humming resonance"
            }

            return when {
                round > clampedRounds -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "RESONANCE STILLNESS",
                    secondsInPhase = 0,
                    phaseTargetSeconds = 0,
                    currentRound = clampedRounds,
                    totalRounds = clampedRounds,
                    cueText = "Rest quietly in the lingering humming stillness",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "",
                )
                secInCycle < puraka -> PracticePhaseFrame(
                    phase = PracticePhase.PURAKA,
                    phaseTitle = "PURAKA (SMOOTH INHALE)",
                    secondsInPhase = secInCycle + 1,
                    phaseTargetSeconds = puraka,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = inhaleCue,
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (speakCycle) "voice_puraka.wav" else "",
                )
                antarHold > 0 && secInCycle < puraka + antarHold -> {
                    val holdSec = (secInCycle - puraka) + 1
                    PracticePhaseFrame(
                        phase = PracticePhase.ANTAR_KUMBHAKA,
                        phaseTitle = "ANTAR KUMBHAKA (INTERNAL HOLD)",
                        secondsInPhase = holdSec,
                        phaseTargetSeconds = antarHold,
                        currentRound = round,
                        totalRounds = clampedRounds,
                        cueText = "Soft internal retention · Stillness at brow center",
                        maxAllowedHoldSeconds = maxHold,
                        holdCapReached = holdSec >= maxHold,
                        emitBeatPulse = false,
                        voiceCueOverride = if (speakCycle) "voice_kumbhaka.wav" else "",
                    )
                }
                else -> PracticePhaseFrame(
                    phase = PracticePhase.RECHAKA,
                    phaseTitle = "BHRAMARI RECHAKA (HUMMING)",
                    secondsInPhase = (secInCycle - puraka - antarHold) + 1,
                    phaseTargetSeconds = humming,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = humCue,
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (speakCycle) "voice_hum.wav" else "",
                )
            }
        }

        if (normalizedId.contains("ujjayi")) {
            val puraka = safeRatio[0]
            val antarHold = safeRatio[1]
            val rechaka = safeRatio[2]
            val cycleTotal = puraka + antarHold + rechaka
            val round = (elapsed / cycleTotal) + 1
            val secInCycle = elapsed % cycleTotal
            val speakCycle = round <= 2

            return when {
                round > clampedRounds -> PracticePhaseFrame(
                    phase = PracticePhase.NATURAL_BREATH,
                    phaseTitle = "UJJAYI COMPLETE",
                    secondsInPhase = 0,
                    phaseTargetSeconds = 0,
                    currentRound = clampedRounds,
                    totalRounds = clampedRounds,
                    cueText = "Release throat tone · Rest in quiet natural breath",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = "",
                )
                secInCycle < puraka -> PracticePhaseFrame(
                    phase = PracticePhase.PURAKA,
                    phaseTitle = "UJJAYI PURAKA (OCEAN INHALE)",
                    secondsInPhase = secInCycle + 1,
                    phaseTargetSeconds = puraka,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Gently tone throat · Soft ocean wave inhale",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (speakCycle) null else "",
                )
                antarHold > 0 && secInCycle < puraka + antarHold -> {
                    val holdSec = (secInCycle - puraka) + 1
                    PracticePhaseFrame(
                        phase = PracticePhase.ANTAR_KUMBHAKA,
                        phaseTitle = "ANTAR KUMBHAKA (INTERNAL HOLD)",
                        secondsInPhase = holdSec,
                        phaseTargetSeconds = antarHold,
                        currentRound = round,
                        totalRounds = clampedRounds,
                        cueText = "Gentle chin lock · Soft stillness",
                        maxAllowedHoldSeconds = maxHold,
                        holdCapReached = holdSec >= maxHold,
                        emitBeatPulse = false,
                        voiceCueOverride = if (speakCycle) null else "",
                    )
                }
                else -> PracticePhaseFrame(
                    phase = PracticePhase.RECHAKA,
                    phaseTitle = "UJJAYI RECHAKA (OCEAN EXHALE)",
                    secondsInPhase = (secInCycle - puraka - antarHold) + 1,
                    phaseTargetSeconds = rechaka,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Smooth continuous exhalation like ocean surf",
                    maxAllowedHoldSeconds = maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (speakCycle) null else "",
                )
            }
        }

        // Standard 4-phase Pranayama (Nadi Shodhana, Surya Bhedana, Sheetali / Sheetkari)
        val puraka = safeRatio[0]
        val antar = safeRatio[1]
        val rechaka = safeRatio[2]
        val bahya = safeRatio[3]
        val cycleTotal = (puraka + antar + rechaka + bahya).coerceAtLeast(1)
        val isNadi = normalizedId.contains("nadi")
        val isSheetali = normalizedId.contains("sheetal")
        val isSheetkari = isSheetali && styleOption.equals("Sheetkari", ignoreCase = true)

        // Nadi Shodhana counts 1 classical full round = Left->Right + Right->Left (2 half-cycles)
        val halfCycleIndex = elapsed / cycleTotal
        val round = if (isNadi) (halfCycleIndex / 2) + 1 else halfCycleIndex + 1
        val isFirstHalf = (halfCycleIndex % 2) == 0
        val secInCycle = elapsed % cycleTotal
        val fadeNonDirectionalVoice = !isNadi && round > 2

        if (round > clampedRounds) {
            return PracticePhaseFrame(
                phase = PracticePhase.NATURAL_BREATH,
                phaseTitle = when {
                    isNadi -> "NADI SHODHANA COMPLETE"
                    isSheetkari -> "SHEETKARI COMPLETE"
                    isSheetali -> "SHEETALI COMPLETE"
                    else -> "PRACTICE COMPLETE"
                },
                secondsInPhase = 0,
                phaseTargetSeconds = 0,
                currentRound = clampedRounds,
                totalRounds = clampedRounds,
                cueText = "Rest quietly · Observe balanced natural breath",
                maxAllowedHoldSeconds = maxHold,
                emitBeatPulse = false,
                voiceCueOverride = "",
            )
        }

        return when {
            secInCycle < puraka -> PracticePhaseFrame(
                phase = PracticePhase.PURAKA,
                phaseTitle = if (isSheetkari) "SHEETKARI PURAKA (TEETH INHALE)" else "PURAKA (INHALE)",
                secondsInPhase = secInCycle + 1,
                phaseTargetSeconds = puraka,
                currentRound = round,
                totalRounds = clampedRounds,
                cueText = when {
                    isNadi && isFirstHalf -> "Inhale Left (Ida) · Thumb closes right nostril"
                    isNadi -> "Inhale Right (Pingala) · Ring finger closes left"
                    isSheetkari -> "Touch teeth lightly · Sip cool air softly between teeth"
                    isSheetali -> "Curl tongue lengthwise · Sip cool air slowly"
                    else -> "Smooth steady inhalation"
                },
                maxAllowedHoldSeconds = maxHold,
                emitBeatPulse = false,
                voiceCueOverride = when {
                    isNadi && isFirstHalf -> "voice_inhale_left.wav"
                    isNadi -> "voice_inhale_right.wav"
                    fadeNonDirectionalVoice -> ""
                    else -> null
                },
            )
            secInCycle < puraka + antar -> {
                val holdSec = (secInCycle - puraka) + 1
                PracticePhaseFrame(
                    phase = PracticePhase.ANTAR_KUMBHAKA,
                    phaseTitle = "ANTAR KUMBHAKA (HOLD IN)",
                    secondsInPhase = holdSec,
                    phaseTargetSeconds = antar,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = if (isNadi) "Both nostrils closed · Calm retention" else "Gentle internal retention",
                    maxAllowedHoldSeconds = maxHold,
                    holdCapReached = holdSec >= maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (fadeNonDirectionalVoice) "" else null,
                )
            }
            secInCycle < puraka + antar + rechaka -> PracticePhaseFrame(
                phase = PracticePhase.RECHAKA,
                phaseTitle = "RECHAKA (EXHALE)",
                secondsInPhase = (secInCycle - puraka - antar) + 1,
                phaseTargetSeconds = rechaka,
                currentRound = round,
                totalRounds = clampedRounds,
                cueText = when {
                    isNadi && isFirstHalf -> "Exhale Right (Pingala) · Release right thumb"
                    isNadi -> "Exhale Left (Ida) · Release left ring finger"
                    isSheetali -> "Close mouth softly · Slow warm nasal exhalation"
                    else -> "Smooth unforced exhalation"
                },
                maxAllowedHoldSeconds = maxHold,
                emitBeatPulse = false,
                voiceCueOverride = when {
                    isNadi && isFirstHalf -> "voice_exhale_right.wav"
                    isNadi -> "voice_exhale_left.wav"
                    fadeNonDirectionalVoice -> ""
                    else -> null
                },
            )
            else -> {
                val holdSec = (secInCycle - puraka - antar - rechaka) + 1
                PracticePhaseFrame(
                    phase = PracticePhase.BAHYA_KUMBHAKA,
                    phaseTitle = "BAHYA KUMBHAKA (HOLD OUT)",
                    secondsInPhase = holdSec,
                    phaseTargetSeconds = bahya,
                    currentRound = round,
                    totalRounds = clampedRounds,
                    cueText = "Hold empty gently · Stillness",
                    maxAllowedHoldSeconds = maxHold,
                    holdCapReached = holdSec >= maxHold,
                    emitBeatPulse = false,
                    voiceCueOverride = if (fadeNonDirectionalVoice) "" else null,
                )
            }
        }
    }

    companion object {
        fun recommendedKapalbhatiDurationSeconds(
            strokesPerRound: Int,
            totalRounds: Int,
            bahirHoldSeconds: Int,
            strokePaceBpm: Int = 60,
        ): Int {
            val strokes = strokesPerRound.coerceIn(10, 120)
            val pace = strokePaceBpm.coerceIn(30, 90)
            val strokeSeconds = ceil(strokes * 60.0 / pace).toInt().coerceAtLeast(1)
            val hold = bahirHoldSeconds.coerceAtLeast(0)
            val roundSeconds = strokeSeconds + hold + 4 + 12
            return (roundSeconds * totalRounds.coerceAtLeast(1)).coerceAtLeast(30)
        }

        fun recommendedBhastrikaDurationSeconds(
            strokesPerRound: Int,
            totalRounds: Int,
            antarHoldSeconds: Int,
            strokePaceBpm: Int = 40,
        ): Int {
            val strokes = strokesPerRound.coerceIn(10, 40)
            val pace = strokePaceBpm.coerceIn(20, 75)
            val strokeSeconds = ceil(strokes * 60.0 / pace).toInt().coerceAtLeast(1)
            val hold = antarHoldSeconds.coerceAtLeast(0)
            val roundSeconds = strokeSeconds + hold + 6 + 15
            return (roundSeconds * totalRounds.coerceAtLeast(1)).coerceAtLeast(30)
        }

        /**
         * Single source of truth for exact duration (in seconds) of any cycle/round-based exercise,
         * eliminating duration-vs-rounds conflicts between config UI and PlayerEngine.
         */
        fun recommendedDurationSeconds(
            practiceId: String,
            ratio: List<Int> = listOf(4, 0, 8, 0),
            strokesPerRound: Int = 30,
            totalRounds: Int = 3,
            strokePaceBpm: Int = 60,
            tratakaOpenSeconds: Int = 60,
            tratakaClosedSeconds: Int = 60,
        ): Int {
            val id = practiceId.lowercase()
            val rounds = totalRounds.coerceAtLeast(1)
            val p = ratio.getOrElse(0) { 4 }.coerceAtLeast(1)
            val a = ratio.getOrElse(1) { 0 }.coerceAtLeast(0)
            val r = ratio.getOrElse(2) { 4 }.coerceAtLeast(1)
            val b = ratio.getOrElse(3) { 0 }.coerceIn(0, a)
            return when {
                id.contains("kapal") -> recommendedKapalbhatiDurationSeconds(
                    strokesPerRound = strokesPerRound,
                    totalRounds = rounds,
                    bahirHoldSeconds = ratio.getOrElse(3) { 0 }.coerceAtLeast(0),
                    strokePaceBpm = strokePaceBpm,
                )
                id.contains("bhastrika") -> recommendedBhastrikaDurationSeconds(
                    strokesPerRound = strokesPerRound,
                    totalRounds = rounds,
                    antarHoldSeconds = a,
                    strokePaceBpm = strokePaceBpm,
                )
                id.contains("nadi") -> (rounds * 2 * (p + a + r + b)).coerceAtLeast(30)
                id.contains("bhramari") -> (rounds * (p + a + r.coerceAtLeast(6))).coerceAtLeast(30)
                id.contains("ujjayi") -> (rounds * (p + a + r)).coerceAtLeast(30)
                id.contains("sheetal") -> (rounds * (p + a + r + b)).coerceAtLeast(30)
                id.contains("trataka") -> (rounds * (tratakaOpenSeconds.coerceAtLeast(15) + tratakaClosedSeconds.coerceAtLeast(15))).coerceAtLeast(30)
                else -> (rounds * (p + a + r + b)).coerceAtLeast(60)
            }
        }
    }
}
