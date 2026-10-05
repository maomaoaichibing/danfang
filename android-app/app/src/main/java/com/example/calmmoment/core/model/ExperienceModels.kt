package com.example.calmmoment.core.model

import java.time.Instant

enum class ExperienceKind(val wireName: String) {
    PROGRESSIVE_TEXT("progressive_text"),
    CAUSAL_LOOP("causal_loop"),
    HAPTIC_GROUND("haptic_ground"),
    QUIET_FIELD("quiet_field"),
    PHENOMENOLOGY_PROBE("phenomenology_probe"),
    ;

    companion object {
        fun fromWireName(value: String): ExperienceKind? = entries.firstOrNull { it.wireName == value }
    }
}

data class ExperienceBeat(
    val atSeconds: Int,
    val text: String,
)

data class CausalNode(
    val id: String,
    val label: String,
)

data class CausalEdge(
    val from: String,
    val to: String,
)

sealed interface ExperiencePayload {
    val kind: ExperienceKind
    val durationSeconds: Int
}

data class ProgressiveTextExperience(
    override val durationSeconds: Int,
    val beats: List<ExperienceBeat>,
) : ExperiencePayload {
    override val kind: ExperienceKind = ExperienceKind.PROGRESSIVE_TEXT
}

data class CausalLoopExperience(
    override val durationSeconds: Int,
    val nodes: List<CausalNode>,
    val edges: List<CausalEdge>,
    val fadeEdgeIndex: Int,
) : ExperiencePayload {
    override val kind: ExperienceKind = ExperienceKind.CAUSAL_LOOP
}

data class HapticGroundExperience(
    override val durationSeconds: Int,
    val patternId: String,
    val fallbackVisualId: String,
) : ExperiencePayload {
    override val kind: ExperienceKind = ExperienceKind.HAPTIC_GROUND
}

data class QuietFieldExperience(
    override val durationSeconds: Int,
    val visualPresetId: String,
) : ExperiencePayload {
    override val kind: ExperienceKind = ExperienceKind.QUIET_FIELD
}

data class PhenomenologyProbeExperience(
    override val durationSeconds: Int,
    val beats: List<ExperienceBeat>,
) : ExperiencePayload {
    override val kind: ExperienceKind = ExperienceKind.PHENOMENOLOGY_PROBE
}

data class ExperienceItem(
    override val id: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String,
    override val revision: Int,
    override val method: ContentMethod,
    override val intensity: String,
    override val durationSeconds: Int,
    override val randomSafe: Boolean,
    override val visualAnchorId: String,
    val experience: ExperiencePayload,
) : ContentItem {
    override val type: String = ContentFormat.EXPERIENCE.wireName
    override val format: ContentFormat = ContentFormat.EXPERIENCE
    override val template: MomentTemplate = MomentTemplate.GUIDED_EXPERIENCE
}
