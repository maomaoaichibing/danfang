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

data class ContentPack(
    val schemaVersion: Int,
    val contentVersion: String,
    val typeWeights: TypeWeights,
    val items: List<ContentItem>,
)

data class Source(
    val title: String,
    val originalText: String,
    val citation: String,
    val rights: String,
)

sealed interface ContentItem {
    val id: String
    val type: String
    val enabled: Boolean
    val validFrom: Instant
    val validUntil: Instant?
    val tags: List<String>
    val paletteId: String?
}

data class BreathingItem(
    override val id: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
    override val paletteId: String,
    val inhaleSeconds: Int,
    val exhaleSeconds: Int,
    val inhaleText: String,
    val exhaleText: String,
    val supportText: String,
) : ContentItem {
    override val type: String = "breathing"
}

data class ReflectionItem(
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
) : ContentItem {
    override val type: String = "reflection"
}

data class UnsupportedItem(
    override val id: String,
    val remoteType: String,
    override val enabled: Boolean,
    override val validFrom: Instant,
    override val validUntil: Instant?,
    override val tags: List<String>,
) : ContentItem {
    override val type: String = remoteType
    override val paletteId: String? = null
}
