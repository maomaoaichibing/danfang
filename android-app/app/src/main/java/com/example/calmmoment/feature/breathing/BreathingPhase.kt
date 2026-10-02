package com.example.calmmoment.feature.breathing

enum class BreathingPhase {
    INHALE,
    HOLD,
    EXHALE,
}

object BreathingPhaseController {
    fun renderScaleAt(
        elapsedMillis: Long,
        inhaleSeconds: Int,
        exhaleSeconds: Int,
        holdSeconds: Int = 0,
        @Suppress("UNUSED_PARAMETER") isActive: Boolean,
    ): Float {
        val phase = phaseAt(elapsedMillis, inhaleSeconds, exhaleSeconds, holdSeconds)
        val progress = phaseProgressAt(elapsedMillis, inhaleSeconds, exhaleSeconds, holdSeconds)
        return when (phase) {
            BreathingPhase.INHALE -> 0.68f + (0.32f * progress)
            BreathingPhase.HOLD -> 1f
            BreathingPhase.EXHALE -> 1f - (0.32f * progress)
        }
    }

    fun phaseAt(
        elapsedMillis: Long,
        inhaleSeconds: Int,
        exhaleSeconds: Int,
        holdSeconds: Int = 0,
    ): BreathingPhase {
        val cycleMillis = cycleMillis(inhaleSeconds, holdSeconds, exhaleSeconds)
        val position = Math.floorMod(elapsedMillis, cycleMillis)
        val inhaleEnd = inhaleSeconds * 1_000L
        val holdEnd = inhaleEnd + holdSeconds * 1_000L
        return when {
            position < inhaleEnd -> BreathingPhase.INHALE
            position < holdEnd -> BreathingPhase.HOLD
            else -> BreathingPhase.EXHALE
        }
    }

    fun phaseProgressAt(
        elapsedMillis: Long,
        inhaleSeconds: Int,
        exhaleSeconds: Int,
        holdSeconds: Int = 0,
    ): Float {
        val cycleMillis = cycleMillis(inhaleSeconds, holdSeconds, exhaleSeconds)
        val position = Math.floorMod(elapsedMillis, cycleMillis)
        val inhaleMillis = inhaleSeconds * 1_000L
        val holdEnd = inhaleMillis + holdSeconds * 1_000L
        return when {
            position < inhaleMillis -> position.toFloat() / inhaleMillis
            position < holdEnd -> 1f
            else -> (position - holdEnd).toFloat() / (exhaleSeconds * 1_000L)
        }.coerceIn(0f, 1f)
    }

    private fun cycleMillis(inhaleSeconds: Int, holdSeconds: Int, exhaleSeconds: Int): Long {
        require(inhaleSeconds > 0) { "inhaleSeconds must be positive" }
        require(holdSeconds >= 0) { "holdSeconds must not be negative" }
        require(exhaleSeconds > 0) { "exhaleSeconds must be positive" }
        return (inhaleSeconds + holdSeconds + exhaleSeconds) * 1_000L
    }
}
