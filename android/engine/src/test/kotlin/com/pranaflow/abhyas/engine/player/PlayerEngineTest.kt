package com.pranaflow.abhyas.engine.player

import com.pranaflow.abhyas.engine.clock.FakeMonotonicClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineTest {

    @Test
    fun `AC-2 engine caps hold time at min of level cap and CHT fraction`() {
        val engine = PlayerEngine(
            holdCapFractionOfCht = 0.6,
            levelCapSeconds = 30,
            userChtSeconds = 20,
        )
        assertEquals(12, engine.calculateMaxHoldSeconds())
        assertEquals(12, engine.scheduleHold(16))
        assertEquals(8, engine.scheduleHold(8))
    }

    @Test
    fun `SR-05 scheduleBahyaHold never exceeds antar hold or caps`() {
        val engine = PlayerEngine(
            holdCapFractionOfCht = 0.6,
            levelCapSeconds = 24,
            userChtSeconds = 30, // 18s user cap
            bahyaCapSeconds = 10,
        )
        assertEquals(8, engine.scheduleBahyaHold(ratioRequiredBahyaSeconds = 12, scheduledAntarSeconds = 8))
        assertEquals(10, engine.scheduleBahyaHold(ratioRequiredBahyaSeconds = 16, scheduledAntarSeconds = 16))
    }

    @Test
    fun `property test - for any valid parameters player never schedules hold above cap`() {
        for (cht in 0..90 step 5) {
            for (levelCap in listOf(4, 8, 16, 24, 32)) {
                for (fraction in listOf(0.4, 0.5, 0.6, 0.8)) {
                    val engine = PlayerEngine(
                        holdCapFractionOfCht = fraction,
                        levelCapSeconds = levelCap,
                        userChtSeconds = cht,
                    )
                    val theoreticalMax = minOf(levelCap, (cht * fraction).toInt())
                    assertEquals(theoreticalMax, engine.calculateMaxHoldSeconds())

                    for (reqAntar in 0..60 step 4) {
                        for (reqBahya in 0..60 step 4) {
                            val safeRatio = engine.resolveSafeRatio(listOf(4, reqAntar, 8, reqBahya))
                            assertTrue(safeRatio[1] <= theoreticalMax)
                            assertTrue(safeRatio[3] <= safeRatio[1])
                            assertTrue(safeRatio[3] <= theoreticalMax)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `AC-9 returnToNaturalBreath stops timer and sets phase immediately`() {
        val clock = FakeMonotonicClock()
        val engine = PlayerEngine(
            holdCapFractionOfCht = 0.6,
            levelCapSeconds = 30,
            userChtSeconds = 20,
            clock = clock,
        )
        engine.startTimer()
        clock.advanceBySeconds(5)
        assertEquals(5, engine.elapsedSeconds())

        val phase = engine.returnToNaturalBreath()
        assertEquals(PracticePhase.NATURAL_BREATH, phase)
        assertFalse(engine.isRunning)
        assertEquals(0L, engine.elapsedMillis())
    }

    @Test
    fun `monotonic fake clock maintains zero drift across 45 minute session with pauses`() {
        val clock = FakeMonotonicClock(1_000L)
        val engine = PlayerEngine(0.6, 24, 40, clock = clock)

        engine.startTimer()
        clock.advanceByMillis(600_000L) // 10 min
        engine.pauseTimer()
        clock.advanceByMillis(120_000L) // 2 min paused (must not count)
        engine.resumeTimer()
        clock.advanceByMillis(2_100_000L) // 35 min

        // Total active = 45 min = 2,700,000 ms exactly (0 ms drift)
        assertEquals(2_700_000L, engine.elapsedMillis())
        assertEquals(2_700, engine.elapsedSeconds())
    }

    @Test
    fun `state machine cycles and skips zero-duration retentions`() {
        val engine = PlayerEngine(0.6, 30, 20)
        var phase = PracticePhase.PURAKA
        phase = engine.getNextPhase(phase)
        assertEquals(PracticePhase.ANTAR_KUMBHAKA, phase)
        phase = engine.getNextPhase(phase)
        assertEquals(PracticePhase.RECHAKA, phase)
        phase = engine.getNextPhase(phase)
        assertEquals(PracticePhase.BAHYA_KUMBHAKA, phase)
        phase = engine.getNextPhase(phase)
        assertEquals(PracticePhase.PURAKA, phase)
        assertEquals(2, engine.currentCycle)

        // When ratio is 4:0:8:0, holds are skipped
        val noHoldRatio = listOf(4, 0, 8, 0)
        var p2 = PracticePhase.PURAKA
        p2 = engine.getNextPhase(p2, noHoldRatio)
        assertEquals(PracticePhase.RECHAKA, p2)
        p2 = engine.getNextPhase(p2, noHoldRatio)
        assertEquals(PracticePhase.PURAKA, p2)
    }

    @Test
    fun `evaluateFrame maps Kapalbhati and Nadi Shodhana boundaries accurately`() {
        val engine = PlayerEngine(holdCapFractionOfCht = 0.6, levelCapSeconds = 30, userChtSeconds = 30)

        // Kapalbhati: 35 strokes + 10s bahir + 4s puraka + 8s calm rest + 4s next-round prep = 61s round
        val fStroke = engine.evaluateFrame("kapalbhati", 0, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(PracticePhase.RECHAKA, fStroke.phase)
        assertEquals(1, fStroke.secondsInPhase)
        assertTrue(fStroke.emitBeatPulse)

        val fBahir = engine.evaluateFrame("kapalbhati", 35, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(PracticePhase.BAHYA_KUMBHAKA, fBahir.phase)
        assertEquals(1, fBahir.secondsInPhase)
        assertFalse(fBahir.emitBeatPulse)
        assertEquals("voice_exhale_empty.wav", fBahir.voiceCueOverride)

        val fPuraka = engine.evaluateFrame("kapalbhati", 45, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(PracticePhase.PURAKA, fPuraka.phase)
        assertFalse(fPuraka.emitBeatPulse)

        val fRest = engine.evaluateFrame("kapalbhati", 49, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(PracticePhase.NATURAL_BREATH, fRest.phase)
        assertFalse(fRest.emitBeatPulse)
        assertEquals("voice_round_rest.wav", fRest.voiceCueOverride)

        val fPrepNext = engine.evaluateFrame("kapalbhati", 57, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(PracticePhase.NATURAL_BREATH, fPrepNext.phase)
        assertEquals("PREPARE NEXT ROUND", fPrepNext.phaseTitle)
        assertFalse(fPrepNext.emitBeatPulse)
        assertEquals("voice_next_round.wav", fPrepNext.voiceCueOverride)

        // Round 2 starts cleanly at second 61
        val fRound2 = engine.evaluateFrame("kapalbhati", 61, listOf(0, 0, 0, 10), strokesPerRound = 35)
        assertEquals(2, fRound2.currentRound)
        assertEquals(PracticePhase.RECHAKA, fRound2.phase)
        assertTrue(fRound2.emitBeatPulse)

        // Bhastrika: dedicated bellows strokes -> silent antar hold -> slow exhale -> rest
        val bStroke = engine.evaluateFrame("bhastrika", 0, listOf(2, 8, 2, 0), strokesPerRound = 20)
        assertEquals(PracticePhase.PURAKA, bStroke.phase)
        assertTrue(bStroke.emitBeatPulse)

        val bHold = engine.evaluateFrame("bhastrika", 20, listOf(2, 8, 2, 0), strokesPerRound = 20)
        assertEquals(PracticePhase.ANTAR_KUMBHAKA, bHold.phase)
        assertFalse(bHold.emitBeatPulse)
        assertEquals("voice_kumbhaka.wav", bHold.voiceCueOverride)

        // Nadi Shodhana: directional cues and classical full-round counting (Left->Right + Right->Left = 1 round)
        val nPurakaOdd = engine.evaluateFrame("nadi_shodhana", 0, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(1, nPurakaOdd.currentRound)
        assertEquals(PracticePhase.PURAKA, nPurakaOdd.phase)
        assertTrue(nPurakaOdd.cueText.contains("Left"))
        assertEquals("voice_inhale_left.wav", nPurakaOdd.voiceCueOverride)
        assertFalse(nPurakaOdd.emitBeatPulse)

        val nAntar = engine.evaluateFrame("nadi_shodhana", 4, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(PracticePhase.ANTAR_KUMBHAKA, nAntar.phase)
        assertFalse(nAntar.emitBeatPulse)

        val nRechakaOdd = engine.evaluateFrame("nadi_shodhana", 12, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(PracticePhase.RECHAKA, nRechakaOdd.phase)
        assertEquals("voice_exhale_right.wav", nRechakaOdd.voiceCueOverride)

        val nBahya = engine.evaluateFrame("nadi_shodhana", 20, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(PracticePhase.BAHYA_KUMBHAKA, nBahya.phase)

        // Second half (Right -> Left) is still full Round 1
        val nPurakaEven = engine.evaluateFrame("nadi_shodhana", 24, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(1, nPurakaEven.currentRound)
        assertEquals("voice_inhale_right.wav", nPurakaEven.voiceCueOverride)

        val nRechakaEven = engine.evaluateFrame("nadi_shodhana", 36, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals("voice_exhale_left.wav", nRechakaEven.voiceCueOverride)

        // Full Round 2 starts at second 48
        val nRound2 = engine.evaluateFrame("nadi_shodhana", 48, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals(2, nRound2.currentRound)
        assertEquals("voice_inhale_left.wav", nRound2.voiceCueOverride)

        // After 4 full rounds (4 * 48 = 192s), Nadi Shodhana completes cleanly
        val nDone = engine.evaluateFrame("nadi_shodhana", 192, listOf(4, 8, 8, 4), totalRounds = 4)
        assertEquals("NADI SHODHANA COMPLETE", nDone.phaseTitle)

        // Bhramari: voice_hum on rounds 1-2, fades voice back on round 3+
        val bhr1 = engine.evaluateFrame("bhramari", 4, listOf(4, 0, 8, 0), totalRounds = 7)
        assertEquals("voice_hum.wav", bhr1.voiceCueOverride)
        val bhr3 = engine.evaluateFrame("bhramari", 28, listOf(4, 0, 8, 0), totalRounds = 7)
        assertEquals(3, bhr3.currentRound)
        assertEquals("", bhr3.voiceCueOverride)
    }

    @Test
    fun `evaluateFrame wires Bhramari mudra, Sheetali style, Ujjayi completion, and custom stroke paces`() {
        val engine = PlayerEngine(holdCapFractionOfCht = 0.6, levelCapSeconds = 30, userChtSeconds = 30)

        // Bhramari mudra cues
        val tragus = engine.evaluateFrame("bhramari", 0, listOf(4, 0, 8, 0), totalRounds = 5, mudra = "Ear Tragus")
        assertTrue(tragus.cueText.contains("Ear Tragus"))
        val jnana = engine.evaluateFrame("bhramari", 0, listOf(4, 0, 8, 0), totalRounds = 5, mudra = "Jnana Mudra")
        assertTrue(jnana.cueText.contains("Jnana Mudra"))

        // Sheetkari teeth technique cue + completion at totalRounds
        val sheetkari = engine.evaluateFrame("sheetali", 0, listOf(4, 0, 8, 0), totalRounds = 3, styleOption = "Sheetkari")
        assertTrue(sheetkari.phaseTitle.contains("SHEETKARI"))
        assertTrue(sheetkari.cueText.contains("teeth"))
        val sheetkariDone = engine.evaluateFrame("sheetali", 36, listOf(4, 0, 8, 0), totalRounds = 3, styleOption = "Sheetkari")
        assertEquals("SHEETKARI COMPLETE", sheetkariDone.phaseTitle)

        // Ujjayi enforces totalRounds completion
        val ujjayiDone = engine.evaluateFrame("ujjayi", 100, listOf(4, 0, 6, 0), totalRounds = 10)
        assertEquals("UJJAYI COMPLETE", ujjayiDone.phaseTitle)

        // Kapalbhati 45 bpm pace -> 30 strokes = 40s, interval = 1333ms
        val kSlow = engine.evaluateFrame("kapalbhati", 0, listOf(0, 0, 0, 0), strokesPerRound = 30, totalRounds = 3, strokePaceBpm = 45)
        assertEquals(40, kSlow.phaseTargetSeconds)
        assertEquals(1_333L, kSlow.strokeIntervalMs)
        assertTrue(kSlow.emitBeatPulse)

        // Bhastrika 30 bpm (2s/stroke) -> 15 strokes = 30s, interval = 2000ms
        val bGentle = engine.evaluateFrame("bhastrika", 0, listOf(0, 0, 0, 0), strokesPerRound = 15, totalRounds = 2, strokePaceBpm = 30)
        assertEquals(30, bGentle.phaseTargetSeconds)
        assertEquals(2_000L, bGentle.strokeIntervalMs)
        assertTrue(bGentle.emitBeatPulse)

        // Exact duration calculator matches rounds without mismatch
        assertEquals(192, PlayerEngine.recommendedDurationSeconds("nadi_shodhana", ratio = listOf(4, 0, 8, 0), totalRounds = 8))
        assertEquals(120, PlayerEngine.recommendedDurationSeconds("ujjayi", ratio = listOf(4, 0, 6, 0), totalRounds = 12))
        assertEquals(84, PlayerEngine.recommendedDurationSeconds("bhramari", ratio = listOf(4, 0, 8, 0), totalRounds = 7))
        assertEquals(138, PlayerEngine.recommendedDurationSeconds("kapalbhati", ratio = listOf(0, 0, 0, 0), strokesPerRound = 30, totalRounds = 3, strokePaceBpm = 60))
        assertEquals(360, PlayerEngine.recommendedDurationSeconds("trataka", totalRounds = 3, tratakaOpenSeconds = 60, tratakaClosedSeconds = 60))
    }
}
