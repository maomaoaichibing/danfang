package com.example.calmmoment.feature.breathing

import org.junit.Assert.assertEquals
import org.junit.Test

class BreathingPhaseTest {
    @Test
    fun defaultFourSixCycleHasExactBoundaries() {
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(0, 4, 6))
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(3_999, 4, 6))
        assertEquals(BreathingPhase.EXHALE, BreathingPhaseController.phaseAt(4_000, 4, 6))
        assertEquals(BreathingPhase.EXHALE, BreathingPhaseController.phaseAt(9_999, 4, 6))
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(10_000, 4, 6))
    }

    @Test
    fun nonDefaultValidatedDurationsRepeatCleanly() {
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(0, 3, 5))
        assertEquals(BreathingPhase.EXHALE, BreathingPhaseController.phaseAt(3_000, 3, 5))
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(8_000, 3, 5))
        assertEquals(BreathingPhase.EXHALE, BreathingPhaseController.phaseAt(19_000, 3, 5))
    }
}
