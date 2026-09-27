package com.example.calmmoment.core.validation

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.UnsupportedItem
import java.time.Instant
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
    private val allowedRights = setOf("public_domain", "licensed", "original")

    fun validatePack(
        pack: ContentPack,
        expectedVersion: String?,
        appVersion: Int,
        now: Instant,
    ): ValidationResult {
        val errors = mutableListOf<ValidationError>()
        fun add(code: String, path: String, message: String) {
            errors += ValidationError(code, path, message)
        }

        if (pack.schemaVersion != 1) add("unsupported_schema", "\$pack.schemaVersion", "must be 1")
        if (!versionPattern.matches(pack.contentVersion)) {
            add("invalid_content_version", "\$pack.contentVersion", "invalid version")
        }
        if (expectedVersion != null && pack.contentVersion != expectedVersion) {
            add("content_version_mismatch", "\$pack.contentVersion", "does not match manifest")
        }
        if (appVersion < 1) add("invalid_app_version", "\$appVersion", "must be positive")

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
                is BreathingItem -> validateBreathing(item, path, ::add)
                is ReflectionItem -> validateReflection(item, path, ::add)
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
        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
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
