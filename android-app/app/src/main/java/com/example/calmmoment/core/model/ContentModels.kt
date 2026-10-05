package com.example.calmmoment.core.model

import java.time.Instant

data class Manifest(
    val schemaVersion: Int,
    val contentVersion: String,
    val minAppVersion: Int,
    val packUrl: String,
    val sha256: String,
    val publishedAt: Instant,
)

data class TypeWeights(
    val breathing: Double,
    val reflection: Double,
)

enum class ContentMethod(val wireName: String) {
    BREATHING("breathing"),
    SENSORY_GROUNDING("sensory_grounding"),
    BODY_RELEASE("body_release"),
    EMOTION_LABELING("emotion_labeling"),
    COGNITIVE_CALIBRATION("cognitive_calibration"),
    SELF_COMPASSION("self_compassion"),
    MICRO_ACTION_CONNECTION("micro_action_connection"),
    EASTERN_THOUGHT("eastern_thought"),
    ;

    companion object {
        fun fromWireName(value: String): ContentMethod? = entries.firstOrNull { it.wireName == value }
    }
}

enum class MomentTemplate(val wireName: String) {
    BREATH_ORB("breath_orb"),
    SENSORY_FOCUS("sensory_focus"),
    BODY_RELEASE("body_release"),
    REFLECTION("reflection"),
    WISDOM("wisdom"),
    VIDEO_PLAYER("video_player"),
    AUDIO_PLAYER("audio_player"),
    GUIDED_EXPERIENCE("guided_experience"),
    ;

    companion object {
        fun fromWireName(value: String): MomentTemplate? = entries.firstOrNull { it.wireName == value }
    }
}

enum class ContentFormat(val wireName: String) {
    BREATHING("breathing"),
    TEXT("text"),
    VIDEO("video"),
    AUDIO("audio"),
    EXPERIENCE("experience"),
    ;

    companion object {
        fun fromWireName(value: String): ContentFormat? = entries.firstOrNull { it.wireName == value }
    }
}

val V3_FORMATS: Set<ContentFormat> = setOf(
    ContentFormat.BREATHING,
    ContentFormat.TEXT,
    ContentFormat.VIDEO,
    ContentFormat.AUDIO,
)
val V4_FORMATS: Set<ContentFormat> = V3_FORMATS + ContentFormat.EXPERIENCE

data class DailyPoolPolicy(
    val minItems: Int,
    val maxItems: Int,
    val formatWeights: Map<ContentFormat, Double>,
    val avoidSingleFormat: Boolean,
    val policyVersion: Int,
    val maxPerFormat: Map<ContentFormat, Int> = emptyMap(),
)

data class MediaAsset(
    val mediaUrl: String,
    val mimeType: String,
    val durationSeconds: Int,
    val byteSize: Long,
    val sha256: String,
    val posterUrl: String?,
    val artworkUrl: String?,
    val width: Int?,
    val height: Int?,
    val subtitleUrl: String?,
    val transcript: String?,
    val clipStartMs: Long? = null,
    val clipEndMs: Long? = null,
)

data class MethodWeights(val values: Map<ContentMethod, Double>) {
    operator fun get(method: ContentMethod): Double = values[method] ?: 0.0
}

data class ContentPack(
    val schemaVersion: Int,
    val contentVersion: String,
    val typeWeights: TypeWeights,
    val items: List<ContentItem>,
    val methodWeights: MethodWeights = MethodWeights(
        mapOf(
            ContentMethod.BREATHING to typeWeights.breathing,
            ContentMethod.COGNITIVE_CALIBRATION to typeWeights.reflection,
        ),
    ),
    val packId: String? = null,
    val generatedAt: Instant? = null,
    val dailyPool: DailyPoolPolicy? = null,
)

data class Source(
    val title: String,
    val originalText: String,
    val citation: String,
    val rights: String,
    val modernNote: String? = null,
    val url: String? = null,
)

sealed interface ContentItem {
    val id: String
    val type: String
    val format: ContentFormat
    val enabled: Boolean
    val validFrom: Instant
    val validUntil: Instant?
    val tags: List<String>
    val paletteId: String?
    val revision: Int
    val template: MomentTemplate?
    val method: ContentMethod
    val intensity: String
    val durationSeconds: Int
    val randomSafe: Boolean
    val visualAnchorId: String?
    val states: List<String>
        get() = tags
}

data class BreathingItem(
    override val id: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String,
    val inhaleSeconds: Int,
    val holdSeconds: Int = 0,
    val exhaleSeconds: Int,
    val inhaleText: String,
    val exhaleText: String,
    val supportText: String,
    override val revision: Int = 1,
    override val template: MomentTemplate = MomentTemplate.BREATH_ORB,
    override val method: ContentMethod = ContentMethod.BREATHING,
    override val intensity: String = "gentle",
    override val durationSeconds: Int = 20,
    override val randomSafe: Boolean = true,
    override val visualAnchorId: String = "breath-orb",
    val mainText: String = supportText,
    val instructionText: String = supportText,
    val cycles: Int = 4,
) : ContentItem {
    override val type: String = "breathing"
    override val format: ContentFormat = ContentFormat.BREATHING
}

data class GuidedItem(
    override val id: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String,
    val conceptMark: String?,
    val mainText: String,
    val groundingText: String,
    val source: Source?,
    override val revision: Int = 1,
    override val template: MomentTemplate = MomentTemplate.REFLECTION,
    override val method: ContentMethod = ContentMethod.COGNITIVE_CALIBRATION,
    override val intensity: String = "gentle",
    override val durationSeconds: Int = 20,
    override val randomSafe: Boolean = true,
    override val visualAnchorId: String = "quiet-line",
    val instructionText: String = groundingText,
    val supportText: String? = null,
) : ContentItem {
    override val type: String = "reflection"
    override val format: ContentFormat = ContentFormat.TEXT
}

typealias ReflectionItem = GuidedItem

data class MediaItem(
    override val id: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String,
    override val revision: Int,
    override val template: MomentTemplate,
    override val method: ContentMethod,
    override val format: ContentFormat,
    override val intensity: String,
    override val durationSeconds: Int,
    override val randomSafe: Boolean,
    override val visualAnchorId: String,
    val title: String,
    val lead: String?,
    val media: MediaAsset,
    val source: Source?,
    val rights: String,
    val modernNote: String?,
) : ContentItem {
    override val type: String = format.wireName
}

data class UnsupportedItem(
    override val id: String,
    val remoteType: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String? = null,
    override val revision: Int = 1,
    override val template: MomentTemplate? = null,
    override val method: ContentMethod = ContentMethod.COGNITIVE_CALIBRATION,
    override val intensity: String = "gentle",
    override val durationSeconds: Int = 20,
    override val randomSafe: Boolean = false,
    override val visualAnchorId: String? = null,
) : ContentItem {
    override val type: String = remoteType
    override val format: ContentFormat = ContentFormat.TEXT
}
