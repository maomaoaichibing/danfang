package com.example.calmmoment.core.validation

import com.example.calmmoment.core.model.CausalLoopExperience
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.core.model.PhenomenologyProbeExperience
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.core.model.QuietFieldExperience

object ExperienceValidator {
    private val allowedQuietFieldPresets = setOf("single-ripple", "slow-light-field")
    private val allowedPalettes = setOf(
        "warm-paper-sage",
        "warm-paper-ink",
        "warm-paper-stone",
        "warm-paper-mist",
    )
    private val allowedStates = setOf(
        "tension",
        "rumination",
        "loss_of_control",
        "uncertainty",
        "self_criticism",
        "fatigue",
        "loneliness",
    )
    private val allowedVisualAnchors = setOf(
        "breath-orb",
        "three-soft-dots",
        "soft-jaw-line",
        "soft-cloud",
        "split-lines",
        "warm-glow",
        "small-clear-space",
        "soft-ripple",
        "quiet-line",
        "video-frame",
        "brand-breath-ring",
    )

    fun validate(
        item: ExperienceItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        if (item.revision < 1) add("invalid_revision", "$path.revision", "must be positive")
        if (item.states.size !in 1..3 || item.states.any { it !in allowedStates }) {
            add("invalid_states", "$path.states", "must contain one to three supported states")
        }
        if (item.intensity != "gentle") add("invalid_intensity", "$path.intensity", "must be gentle")
        if (item.durationSeconds !in 20..120) {
            add("invalid_experience_duration", "$path.durationSeconds", "must be 20..120")
        }
        if (item.validUntil != null && !item.validFrom.isBefore(item.validUntil)) {
            add("invalid_validity_window", path, "validFrom must precede validUntil")
        }
        if (item.paletteId !in allowedPalettes) add("unknown_palette", "$path.presentation.paletteId", item.paletteId)
        if (item.visualAnchorId !in allowedVisualAnchors) {
            add("unknown_visual_anchor", "$path.presentation.visualAnchorId", item.visualAnchorId)
        }
        val experience = item.experience
        if (experience.durationSeconds != item.durationSeconds) {
            add(
                "invalid_experience_duration",
                "$path.experience.durationSeconds",
                "must match item durationSeconds",
            )
        }
        when (experience) {
            is ProgressiveTextExperience -> validateBeats(experience.beats, experience.durationSeconds, path, add)
            is PhenomenologyProbeExperience -> validateBeats(experience.beats, experience.durationSeconds, path, add)
            is CausalLoopExperience -> {
                val ids = experience.nodes.map { it.id }
                val validNodes = experience.nodes.size in 3..5 && ids.toSet().size == ids.size &&
                    experience.nodes.all { it.id.isNotBlank() && it.label.isNotBlank() }
                val validEdges = experience.edges.isNotEmpty() &&
                    experience.edges.all { it.from in ids && it.to in ids } &&
                    experience.fadeEdgeIndex in experience.edges.indices
                if (!validNodes || !validEdges) {
                    add("invalid_experience_timeline", "$path.experience", "invalid causal loop")
                }
            }
            is HapticGroundExperience -> if (
                experience.patternId != "ground-pulse-01" ||
                experience.fallbackVisualId != "soft-ground-dot"
            ) {
                add("unsupported_experience_asset", "$path.experience", "must use built-in assets")
            }
            is QuietFieldExperience -> if (experience.visualPresetId !in allowedQuietFieldPresets) {
                add(
                    "unsupported_experience_asset",
                    "$path.experience.visualPresetId",
                    experience.visualPresetId,
                )
            }
        }
    }

    private fun validateBeats(
        beats: List<com.example.calmmoment.core.model.ExperienceBeat>,
        durationSeconds: Int,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        val times = beats.map { it.atSeconds }
        if (
            beats.size !in 2..3 ||
            times != times.sorted() ||
            times.toSet().size != times.size ||
            times.any { it !in 0 until durationSeconds } ||
            beats.any { it.text.isBlank() }
        ) {
            add(
                "invalid_experience_timeline",
                "$path.experience.beats",
                "requires two or three ordered beats inside the duration",
            )
        }
    }
}
