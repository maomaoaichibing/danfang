package com.example.calmmoment.core.validation

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.DailyPoolPolicy
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.UnsupportedItem
import com.example.calmmoment.core.model.V3_FORMATS
import com.example.calmmoment.core.model.V4_FORMATS
import java.time.Instant
import java.net.URI
import kotlin.math.abs

data class ValidationError(
    val code: String,
    val path: String,
    val message: String,
)

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val errors: List<ValidationError>) : ValidationResult
}

object ContentValidator {
    private val versionPattern = Regex("^[0-9]{4}\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]+$")
    private val allowedPalettes = setOf(
        "warm-paper-sage",
        "warm-paper-ink",
        "warm-paper-stone",
        "warm-paper-mist",
    )
    private val allowedRights = setOf("public_domain", "licensed", "original", "owned")
    private val sha256Pattern = Regex("^[0-9a-f]{64}$")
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

    fun validatePack(
        pack: ContentPack,
        expectedVersion: String?,
        appVersion: Int,
        now: Instant,
        allowedCleartextMediaHosts: Set<String> = emptySet(),
        allowedMediaHosts: Set<String> = emptySet(),
    ): ValidationResult {
        val errors = mutableListOf<ValidationError>()
        fun add(code: String, path: String, message: String) {
            errors += ValidationError(code, path, message)
        }

        if (pack.schemaVersion !in setOf(1, 2, 3, 4)) {
            add("unsupported_schema", "\$pack.schemaVersion", "must be 1, 2, 3, or 4")
        }
        if (!versionPattern.matches(pack.contentVersion)) {
            add("invalid_content_version", "\$pack.contentVersion", "invalid version")
        }
        if (expectedVersion != null && pack.contentVersion != expectedVersion) {
            add("content_version_mismatch", "\$pack.contentVersion", "does not match manifest")
        }
        if (appVersion < 1) add("invalid_app_version", "\$appVersion", "must be positive")

        if (pack.schemaVersion == 2 && appVersion < 2) {
            add("incompatible_app_version", "\$appVersion", "schema 2 requires app version 2")
        }
        if (pack.schemaVersion == 3 && appVersion < 3) {
            add("incompatible_app_version", "\$appVersion", "schema 3 requires app version 3")
        }
        if (pack.schemaVersion == 4 && appVersion < 4) {
            add("incompatible_app_version", "\$appVersion", "schema 4 requires app version 4")
        }
        if (pack.schemaVersion == 4) {
            validateV4Pack(pack, now, allowedCleartextMediaHosts, allowedMediaHosts, ::add)
        } else if (pack.schemaVersion == 3) {
            validateV3Pack(pack, now, allowedCleartextMediaHosts, allowedMediaHosts, ::add)
        } else if (pack.schemaVersion == 2) {
            validateV2Pack(pack, now, ::add)
        } else if (pack.schemaVersion == 1) {
            validateV1Pack(pack, now, ::add)
        }
        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }

    private fun validateV1Pack(
        pack: ContentPack,
        now: Instant,
        add: (String, String, String) -> Unit,
    ) {

        val weights = listOf(pack.typeWeights.breathing, pack.typeWeights.reflection)
        if (weights.any { !it.isFinite() || it !in 0.0..1.0 } || abs(weights.sum() - 1.0) > 1e-9) {
            add("invalid_type_weights", "\$pack.selectionPolicy.typeWeights", "must sum to 1")
        }
        if (pack.items.isEmpty()) add("empty_pack", "\$pack.items", "must contain items")

        val seen = mutableSetOf<String>()
        pack.items.forEachIndexed { index, item ->
            val path = "\$pack.items[$index]"
            if (!seen.add(item.id)) add("duplicate_item_id", "$path.id", item.id)
            if (item.id.isBlank()) add("invalid_item_id", "$path.id", "must not be empty")
            if (item.validUntil != null && !item.validFrom.isBefore(item.validUntil)) {
                add("invalid_validity_window", path, "validFrom must precede validUntil")
            }
            when (item) {
                is BreathingItem -> validateBreathing(item, path, add)
                is ReflectionItem -> validateReflection(item, path, add)
                is MediaItem -> Unit
                is ExperienceItem -> Unit
                is UnsupportedItem -> Unit
            }
        }

        val hasEligibleSupported = pack.items.any { item ->
            item !is UnsupportedItem && item.enabled && !item.validFrom.isAfter(now) &&
                (item.validUntil == null || item.validUntil!!.isAfter(now))
        }
        if (!hasEligibleSupported) {
            add("no_supported_eligible_items", "\$pack.items", "no supported item is currently eligible")
        }
    }

    private fun validateV2Pack(
        pack: ContentPack,
        now: Instant,
        add: (String, String, String) -> Unit,
    ) {
        val weights = pack.methodWeights.values
        if (
            weights.keys != ContentMethod.entries.toSet() ||
            weights.values.any { !it.isFinite() || it !in 0.0..1.0 } ||
            abs(weights.values.sum() - 1.0) > 1e-9
        ) {
            add(
                "invalid_method_weights",
                "\$pack.selectionPolicy.methodWeights",
                "must contain eight weights summing to 1",
            )
        }
        if (pack.items.isEmpty()) add("empty_pack", "\$pack.items", "must contain items")

        val seen = mutableSetOf<String>()
        val eligibleMethods = mutableSetOf<ContentMethod>()
        pack.items.forEachIndexed { index, item ->
            val path = "\$pack.items[$index]"
            if (!seen.add(item.id)) add("duplicate_item_id", "$path.id", item.id)
            if (item.id.isBlank()) add("invalid_item_id", "$path.id", "must not be empty")
            if (item is UnsupportedItem) {
                add("unsupported_template", "$path.template", item.remoteType)
            } else {
                validateV2Item(item, path, now, add)
                if (
                    item.enabled && item.randomSafe && !item.validFrom.isAfter(now) &&
                    (item.validUntil == null || item.validUntil!!.isAfter(now))
                ) {
                    eligibleMethods += item.method
                }
            }
        }

        if (eligibleMethods.isEmpty()) {
            add("no_random_safe_items", "\$pack.items", "no eligible random-safe items")
        } else {
            ContentMethod.entries.forEach { method ->
                if ((weights[method] ?: 0.0) > 0.0 && method !in eligibleMethods) {
                    add(
                        "missing_weighted_method",
                        "\$pack.items",
                        "${method.wireName} has positive weight",
                    )
                }
            }
        }
    }

    private fun validateV3Pack(
        pack: ContentPack,
        now: Instant,
        allowedCleartextMediaHosts: Set<String>,
        allowedMediaHosts: Set<String>,
        add: (String, String, String) -> Unit,
    ) {
        if (pack.packId.isNullOrBlank()) add("invalid_pack_id", "\$pack.packId", "must not be empty")
        if (pack.generatedAt == null) add("invalid_generated_at", "\$pack.generatedAt", "is required")
        val policy = pack.dailyPool
        if (policy == null) {
            add("missing_daily_pool", "\$pack.dailyPool", "is required")
        } else {
            validateDailyPoolPolicy(policy, V3_FORMATS, add)
        }
        if (pack.items.isEmpty()) add("empty_pack", "\$pack.items", "must contain items")
        val seen = mutableSetOf<String>()
        var eligible = 0
        pack.items.forEachIndexed { index, item ->
            val path = "\$pack.items[$index]"
            if (!seen.add(item.id)) add("duplicate_item_id", "$path.id", item.id)
            if (item.id.isBlank()) add("invalid_item_id", "$path.id", "must not be empty")
            when (item) {
                is UnsupportedItem -> add("unsupported_template", "$path.template", item.remoteType)
                is MediaItem -> validateV3Media(
                    item,
                    path,
                    now,
                    allowedCleartextMediaHosts,
                    allowedMediaHosts,
                    add,
                )
                is ExperienceItem -> add("unsupported_template", "$path.template", item.template.wireName)
                else -> validateV2Item(item, path, now, add)
            }
            if (item !is UnsupportedItem && item.enabled && item.randomSafe && !item.validFrom.isAfter(now) && (item.validUntil == null || item.validUntil!!.isAfter(now))) {
                eligible += 1
            }
        }
        if (eligible == 0) add("no_random_safe_items", "\$pack.items", "no eligible random-safe items")
    }

    private fun validateV4Pack(
        pack: ContentPack,
        now: Instant,
        allowedCleartextMediaHosts: Set<String>,
        allowedMediaHosts: Set<String>,
        add: (String, String, String) -> Unit,
    ) {
        if (pack.packId.isNullOrBlank()) add("invalid_pack_id", "\$pack.packId", "must not be empty")
        if (pack.generatedAt == null) add("invalid_generated_at", "\$pack.generatedAt", "is required")
        val policy = pack.dailyPool
        if (policy == null) {
            add("missing_daily_pool", "\$pack.dailyPool", "is required")
        } else {
            validateDailyPoolPolicy(policy, V4_FORMATS, add)
        }
        if (pack.items.isEmpty()) add("empty_pack", "\$pack.items", "must contain items")
        val seen = mutableSetOf<String>()
        var eligible = 0
        pack.items.forEachIndexed { index, item ->
            val path = "\$pack.items[$index]"
            if (!seen.add(item.id)) add("duplicate_item_id", "$path.id", item.id)
            if (item.id.isBlank()) add("invalid_item_id", "$path.id", "must not be empty")
            when (item) {
                is UnsupportedItem -> add("unsupported_template", "$path.template", item.remoteType)
                is ExperienceItem -> {
                    if (item.validUntil != null && !item.validUntil.isAfter(now)) {
                        add("item_expired", "$path.validUntil", "item expired")
                    }
                    ExperienceValidator.validate(item, path, add)
                }
                is MediaItem -> validateV3Media(
                    item,
                    path,
                    now,
                    allowedCleartextMediaHosts,
                    allowedMediaHosts,
                    add,
                )
                else -> validateV2Item(item, path, now, add)
            }
            if (
                item !is UnsupportedItem && item.enabled && item.randomSafe &&
                !item.validFrom.isAfter(now) &&
                (item.validUntil == null || item.validUntil!!.isAfter(now))
            ) {
                eligible += 1
            }
        }
        if (eligible == 0) add("no_random_safe_items", "\$pack.items", "no eligible random-safe items")
    }

    private fun validateDailyPoolPolicy(
        policy: DailyPoolPolicy,
        expectedFormats: Set<ContentFormat>,
        add: (String, String, String) -> Unit,
    ) {
        if (policy.minItems !in 3..7 || policy.maxItems !in 3..7 || policy.minItems > policy.maxItems) {
            add("invalid_daily_pool_range", "\$pack.dailyPool", "must satisfy 3 <= min <= max <= 7")
        }
        if (policy.policyVersion < 1) {
            add("invalid_policy_version", "\$pack.dailyPool.policyVersion", "must be positive")
        }
        if (
            policy.formatWeights.keys != expectedFormats ||
            policy.formatWeights.values.any { !it.isFinite() || it < 0.0 } ||
            policy.formatWeights.values.none { it > 0.0 }
        ) {
            add("invalid_format_weights", "\$pack.dailyPool.formatWeights", "invalid weights")
        }
        if (policy.maxPerFormat.values.any { it !in 1..policy.maxItems }) {
            add("invalid_format_cap", "\$pack.dailyPool.maxPerFormat", "invalid caps")
        }
    }

    private fun validateV3Media(
        item: MediaItem,
        path: String,
        now: Instant,
        allowedCleartextMediaHosts: Set<String>,
        allowedMediaHosts: Set<String>,
        add: (String, String, String) -> Unit,
    ) {
        if (item.revision < 1) add("invalid_revision", "$path.revision", "must be positive")
        if (item.states.size !in 1..3 || item.states.any { it !in allowedStates }) add("invalid_states", "$path.states", "invalid states")
        if (item.intensity != "gentle") add("invalid_intensity", "$path.intensity", "must be gentle")
        if (item.durationSeconds <= 0) add("invalid_duration", "$path.durationSeconds", "must be positive")
        if (item.validUntil != null && !item.validFrom.isBefore(item.validUntil)) add("invalid_validity_window", path, "invalid window")
        if (item.validUntil != null && !item.validUntil!!.isAfter(now)) add("item_expired", "$path.validUntil", "item expired")
        validatePalette(item, path, add)
        if (item.visualAnchorId !in allowedVisualAnchors) add("unknown_visual_anchor", "$path.presentation.visualAnchorId", item.visualAnchorId)
        if (item.title.isBlank()) add("empty_media_title", "$path.content.title", "must not be empty")
        if (item.lead != null && item.lead.isBlank()) add("empty_media_lead", "$path.content.lead", "must be null or non-empty")
        if (item.rights !in allowedRights) add("invalid_media_rights", "$path.content.rights", item.rights)
        item.source?.let { if (it.title.isBlank() || !isHttps(it.url)) add("incomplete_media_source", "$path.content.source", "title and https url required") }
        val media = item.media
        mediaUrlError(media.mediaUrl, allowedCleartextMediaHosts, allowedMediaHosts)?.let { code ->
            add(code, "$path.content.media.mediaUrl", "must use an approved media host")
        }
        if (media.durationSeconds <= 0) add("invalid_media_duration", "$path.content.media.durationSeconds", "must be positive")
        if (media.byteSize <= 0) add("invalid_media_size", "$path.content.media.byteSize", "must be positive")
        if (!sha256Pattern.matches(media.sha256)) add("invalid_media_sha256", "$path.content.media.sha256", "invalid sha")
        val clipStart = media.clipStartMs
        val clipEnd = media.clipEndMs
        val clipIsComplete = clipStart != null && clipEnd != null
        val clipIsValid = clipIsComplete &&
            clipStart >= 0L &&
            clipEnd > clipStart &&
            clipEnd <= media.durationSeconds * 1_000L
        if ((clipStart == null) != (clipEnd == null) || (clipIsComplete && !clipIsValid)) {
            add("invalid_media_clip", "$path.content.media", "clip must be complete, ordered, and inside the asset")
        } else if (clipIsValid) {
            val clipDurationSeconds = ((clipEnd - clipStart + 999L) / 1_000L).toInt()
            if (item.durationSeconds != clipDurationSeconds) {
                add("media_duration_mismatch", "$path.durationSeconds", "must match the rounded-up clip duration")
            }
        } else if (item.durationSeconds != media.durationSeconds) {
            add("media_duration_mismatch", "$path.content.media.durationSeconds", "must match")
        }
        listOf(media.posterUrl, media.artworkUrl, media.subtitleUrl).filterNotNull().forEach {
            mediaUrlError(it, allowedCleartextMediaHosts, allowedMediaHosts)?.let { code ->
                add(code, "$path.content.media", "must use an approved media host")
            }
        }
        if (item.format == ContentFormat.VIDEO) {
            if (item.template != MomentTemplate.VIDEO_PLAYER) add("template_format_mismatch", "$path.template", "video")
            if (media.mimeType != "video/mp4") add("unsupported_media_mime", "$path.content.media.mimeType", media.mimeType)
            if (media.posterUrl == null) add("missing_video_poster", "$path.content.media.posterUrl", "required")
            if (media.width == null || media.height == null) add("missing_video_dimensions", "$path.content.media", "required")
            else if (media.width <= 0 || media.height <= 0) add("invalid_video_dimensions", "$path.content.media", "must be positive")
        } else if (item.format == ContentFormat.AUDIO) {
            if (item.template != MomentTemplate.AUDIO_PLAYER) add("template_format_mismatch", "$path.template", "audio")
            if (media.mimeType !in setOf("audio/mp4", "audio/mpeg")) add("unsupported_media_mime", "$path.content.media.mimeType", media.mimeType)
        }
    }

    private fun isHttps(value: String?): Boolean = try {
        value != null && URI(value).scheme == "https" && !URI(value).host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }

    private fun mediaUrlError(
        value: String?,
        allowedCleartextHosts: Set<String>,
        allowedMediaHosts: Set<String>,
    ): String? = try {
        val uri = value?.let(::URI) ?: return "invalid_media_url"
        val host = uri.host?.lowercase() ?: return "invalid_media_url"
        val schemeAllowed = uri.scheme == "https" ||
            (uri.scheme == "http" && host in allowedCleartextHosts)
        if (!schemeAllowed) return "invalid_media_url"
        if (allowedMediaHosts.isNotEmpty() && host !in allowedMediaHosts) {
            "unapproved_media_host"
        } else {
            null
        }
    } catch (_: Exception) {
        "invalid_media_url"
    }

    private fun validateV2Item(
        item: ContentItem,
        path: String,
        now: Instant,
        add: (String, String, String) -> Unit,
    ) {
        if (item.revision < 1) add("invalid_revision", "$path.revision", "must be positive")
        if (item.states.size !in 1..3 || item.states.any { it !in allowedStates }) {
            add("invalid_states", "$path.states", "must contain one to three supported states")
        }
        if (item.intensity != "gentle") {
            add("invalid_intensity", "$path.intensity", "must be gentle")
        }
        if (item.durationSeconds !in 10..300) {
            add("invalid_duration", "$path.durationSeconds", "must be 10..300")
        }
        if (item.validUntil != null && !item.validFrom.isBefore(item.validUntil)) {
            add("invalid_validity_window", path, "validFrom must precede validUntil")
        }
        if (item.validUntil != null && !item.validUntil!!.isAfter(now)) {
            add("item_expired", "$path.validUntil", "item has expired")
        }
        validatePalette(item, path, add)
        if (item.visualAnchorId !in allowedVisualAnchors) {
            add("unknown_visual_anchor", "$path.presentation.visualAnchorId", item.visualAnchorId.orEmpty())
        }
        when (item) {
            is BreathingItem -> validateV2Breathing(item, path, add)
            is ReflectionItem -> validateV2Guided(item, path, add)
            is MediaItem -> Unit
            is ExperienceItem -> Unit
            is UnsupportedItem -> Unit
        }
    }

    private fun validateV2Copy(
        mainText: String,
        instructionText: String,
        supportText: String?,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        if (mainText.isBlank()) add("empty_main_text", "$path.content.mainText", "must not be empty")
        if (mainText.length > 48) add("main_text_too_long", "$path.content.mainText", "maximum is 48")
        if (instructionText.isBlank()) {
            add("empty_instruction_text", "$path.content.instructionText", "must not be empty")
        }
        if (supportText != null && supportText.isBlank()) {
            add("empty_support_text", "$path.content.supportText", "must be null or non-empty")
        }
    }

    private fun validateV2Breathing(
        item: BreathingItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        validateV2Copy(item.mainText, item.instructionText, item.supportText, path, add)
        if (item.template != MomentTemplate.BREATH_ORB) {
            add("template_payload_mismatch", "$path.template", item.template.wireName)
        }
        if (item.inhaleSeconds !in 3..6) {
            add("invalid_breathing_duration", "$path.content.inhaleSeconds", "out of range")
        }
        if (item.exhaleSeconds !in 4..8 || item.exhaleSeconds < item.inhaleSeconds) {
            add("invalid_breathing_duration", "$path.content.exhaleSeconds", "out of range")
        }
        if (item.holdSeconds !in 0..2) {
            add("invalid_breathing_hold", "$path.content.holdSeconds", "must be 0..2")
        }
        if (item.cycles !in 1..12) add("invalid_cycles", "$path.content.cycles", "must be 1..12")
        if (item.inhaleText.isBlank() || item.exhaleText.isBlank()) {
            add("empty_breathing_text", "$path.content", "phase text is required")
        }
    }

    private fun validateV2Guided(
        item: ReflectionItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        validateV2Copy(item.mainText, item.instructionText, item.supportText, path, add)
        if (item.template == MomentTemplate.BREATH_ORB) {
            add("template_payload_mismatch", "$path.template", item.template.wireName)
        }
        item.source?.let { source ->
            if (listOf(source.title, source.originalText, source.citation, source.rights).any(String::isBlank)) {
                add("incomplete_source", "$path.source", "all source fields are required")
            }
            if (source.rights !in allowedRights) {
                add("invalid_source_rights", "$path.source.rights", source.rights)
            }
        }
    }

    private fun validateBreathing(
        item: BreathingItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        validatePalette(item, path, add)
        if (item.inhaleSeconds !in 3..6) {
            add("invalid_breathing_duration", "$path.payload.inhaleSeconds", "out of range")
        }
        if (item.exhaleSeconds !in 4..8 || item.exhaleSeconds < item.inhaleSeconds) {
            add("invalid_breathing_duration", "$path.payload.exhaleSeconds", "out of range")
        }
        if (item.holdSeconds != 0) {
            add("invalid_breathing_hold", "$path.payload.holdSeconds", "v1 does not support holds")
        }
        listOf(
            "inhaleText" to item.inhaleText,
            "exhaleText" to item.exhaleText,
            "supportText" to item.supportText,
        ).forEach { (field, value) ->
            if (value.isBlank()) add("empty_breathing_text", "$path.payload.$field", "must not be empty")
        }
    }

    private fun validateReflection(
        item: ReflectionItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        validatePalette(item, path, add)
        if (item.mainText.isBlank()) add("empty_main_text", "$path.payload.mainText", "must not be empty")
        if (item.mainText.length > 48) add("main_text_too_long", "$path.payload.mainText", "maximum is 48")
        if (item.groundingText.isBlank()) {
            add("empty_grounding_text", "$path.payload.groundingText", "must not be empty")
        }
        if (item.groundingText.length > 28) {
            add("grounding_text_too_long", "$path.payload.groundingText", "maximum is 28")
        }
        if (item.conceptMark != null && item.conceptMark.trim().length > 2) {
            add("concept_mark_too_long", "$path.payload.conceptMark", "maximum is 2")
        }
        item.source?.let { source ->
            if (listOf(source.title, source.originalText, source.citation, source.rights).any(String::isBlank)) {
                add("incomplete_source", "$path.payload.source", "all source fields are required")
            }
            if (source.rights !in allowedRights) {
                add("invalid_source_rights", "$path.payload.source.rights", source.rights)
            }
        }
    }

    private fun validatePalette(
        item: ContentItem,
        path: String,
        add: (String, String, String) -> Unit,
    ) {
        if (item.paletteId !in allowedPalettes) {
            add("unknown_palette", "$path.presentation.paletteId", item.paletteId.orEmpty())
        }
    }
}
