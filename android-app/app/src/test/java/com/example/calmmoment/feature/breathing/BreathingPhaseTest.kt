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

    @Test
    fun shortHoldKeepsTheCircleFullBeforeExhale() {
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(3_999, 4, 6, 2))
        assertEquals(BreathingPhase.HOLD, BreathingPhaseController.phaseAt(4_000, 4, 6, 2))
        assertEquals(BreathingPhase.HOLD, BreathingPhaseController.phaseAt(5_999, 4, 6, 2))
        assertEquals(BreathingPhase.EXHALE, BreathingPhaseController.phaseAt(6_000, 4, 6, 2))
        assertEquals(BreathingPhase.INHALE, BreathingPhaseController.phaseAt(12_000, 4, 6, 2))
        assertEquals(1f, BreathingPhaseController.phaseProgressAt(4_500, 4, 6, 2), 0f)
    }

    @Test
    fun inactivePreloadedPageKeepsTheSameInitialVisualScale() {
        val activeScale = BreathingPhaseController.renderScaleAt(
            elapsedMillis = 0,
            inhaleSeconds = 4,
            exhaleSeconds = 6,
            holdSeconds = 0,
            isActive = true,
        )
        val preloadedScale = BreathingPhaseController.renderScaleAt(
            elapsedMillis = 0,
            inhaleSeconds = 4,
            exhaleSeconds = 6,
            holdSeconds = 0,
            isActive = false,
        )

        assertEquals(0.68f, activeScale, 0f)
        assertEquals(activeScale, preloadedScale, 0f)
    }
}
