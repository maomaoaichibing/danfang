package com.example.calmmoment.feature.breathing

enum class BreathingPhase {
    INHALE,
    EXHALE,
}

object BreathingPhaseController {
    fun phaseAt(
        elapsedMillis: Long,
        inhaleSeconds: Int,
        exhaleSeconds: Int,
    ): BreathingPhase {
        val cycleMillis = cycleMillis(inhaleSeconds, exhaleSeconds)
        val position = Math.floorMod(elapsedMillis, cycleMillis)
        return if (position < inhaleSeconds * 1_000L) {
            BreathingPhase.INHALE
        } else {
            BreathingPhase.EXHALE
        }
    }

    fun phaseProgressAt(
        elapsedMillis: Long,
        inhaleSeconds: Int,
        exhaleSeconds: Int,
    ): Float {
        val cycleMillis = cycleMillis(inhaleSeconds, exhaleSeconds)
        val position = Math.floorMod(elapsedMillis, cycleMillis)
        val inhaleMillis = inhaleSeconds * 1_000L
        return if (position < inhaleMillis) {
            position.toFloat() / inhaleMillis
        } else {
            (position - inhaleMillis).toFloat() / (exhaleSeconds * 1_000L)
        }.coerceIn(0f, 1f)
    }

    private fun cycleMillis(inhaleSeconds: Int, exhaleSeconds: Int): Long {
        require(inhaleSeconds > 0) { "inhaleSeconds must be positive" }
        require(exhaleSeconds > 0) { "exhaleSeconds must be positive" }
        return (inhaleSeconds + exhaleSeconds) * 1_000L
    }
}
