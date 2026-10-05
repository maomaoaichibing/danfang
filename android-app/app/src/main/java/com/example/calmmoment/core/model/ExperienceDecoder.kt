package com.example.calmmoment.core.model

import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

object ExperienceDecoder {
    fun decode(item: JsonObject, path: String): ExperienceItem {
        val format = item.string("format", path)
        if (format != ContentFormat.EXPERIENCE.wireName) {
            throw ContentDecodingException("unsupported_format", "$path.format", format)
        }
        val template = item.string("template", path)
        if (template != MomentTemplate.GUIDED_EXPERIENCE.wireName) {
            throw ContentDecodingException(
                "template_format_mismatch",
                "$path.template",
                "$template does not match $format",
            )
        }
        val methodText = item.string("method", path)
        val method = ContentMethod.fromWireName(methodText)
            ?: throw ContentDecodingException("unsupported_method", "$path.method", methodText)
        val presentation = item.obj("presentation", path)
        return ExperienceItem(
            id = item.string("id", path),
            enabled = item.bool("enabled", path),
            validFrom = item.instant("validFrom", path),
            validUntil = item.optionalInstant("validUntil", path),
            tags = item.strings("states", path),
            paletteId = presentation.string("paletteId", "$path.presentation"),
            revision = item.int("revision", path),
            method = method,
            intensity = item.string("intensity", path),
            durationSeconds = item.int("durationSeconds", path),
            randomSafe = item.bool("randomSafe", path),
            visualAnchorId = presentation.string("visualAnchorId", "$path.presentation"),
            experience = decodePayload(item.obj("experience", path), "$path.experience"),
        )
    }

    private fun decodePayload(value: JsonObject, path: String): ExperiencePayload {
        val kindText = value.string("kind", path)
        val kind = ExperienceKind.fromWireName(kindText)
            ?: throw ContentDecodingException("unsupported_experience_kind", "$path.kind", kindText)
        val duration = value.int("durationSeconds", path)
        return when (kind) {
            ExperienceKind.PROGRESSIVE_TEXT -> {
                value.requireExactKeys(setOf("kind", "durationSeconds", "beats"), path)
                ProgressiveTextExperience(duration, value.beats(path))
            }
            ExperienceKind.CAUSAL_LOOP -> {
                value.requireExactKeys(
                    setOf("kind", "durationSeconds", "nodes", "edges", "fadeEdgeIndex"),
                    path,
                )
                CausalLoopExperience(
                    durationSeconds = duration,
                    nodes = value.array("nodes", path).mapIndexed { index, raw ->
                        val nodePath = "$path.nodes[$index]"
                        val node = raw as? JsonObject ?: invalidExperienceType(nodePath, "must be an object")
                        node.requireExactKeys(setOf("id", "label"), nodePath)
                        CausalNode(node.string("id", nodePath), node.string("label", nodePath))
                    },
                    edges = value.array("edges", path).mapIndexed { index, raw ->
                        val edgePath = "$path.edges[$index]"
                        val edge = raw as? JsonObject ?: invalidExperienceType(edgePath, "must be an object")
                        edge.requireExactKeys(setOf("from", "to"), edgePath)
                        CausalEdge(edge.string("from", edgePath), edge.string("to", edgePath))
                    },
                    fadeEdgeIndex = value.int("fadeEdgeIndex", path),
                )
            }
            ExperienceKind.HAPTIC_GROUND -> {
                value.requireExactKeys(
                    setOf("kind", "durationSeconds", "patternId", "fallbackVisualId"),
                    path,
                )
                HapticGroundExperience(
                    durationSeconds = duration,
                    patternId = value.string("patternId", path),
                    fallbackVisualId = value.string("fallbackVisualId", path),
                )
            }
            ExperienceKind.QUIET_FIELD -> {
                value.requireExactKeys(setOf("kind", "durationSeconds", "visualPresetId"), path)
                QuietFieldExperience(duration, value.string("visualPresetId", path))
            }
            ExperienceKind.PHENOMENOLOGY_PROBE -> {
                value.requireExactKeys(setOf("kind", "durationSeconds", "beats"), path)
                PhenomenologyProbeExperience(duration, value.beats(path))
            }
        }
    }

    private fun JsonObject.beats(path: String): List<ExperienceBeat> =
        array("beats", path).mapIndexed { index, raw ->
            val beatPath = "$path.beats[$index]"
            val beat = raw as? JsonObject ?: invalidExperienceType(beatPath, "must be an object")
            beat.requireExactKeys(setOf("atSeconds", "text"), beatPath)
            ExperienceBeat(beat.int("atSeconds", beatPath), beat.string("text", beatPath))
        }

    private fun JsonObject.requireExactKeys(allowed: Set<String>, path: String) {
        val extras = keys - allowed
        if (extras.isNotEmpty()) {
            throw ContentDecodingException(
                "forbidden_experience_field",
                path,
                "unsupported fields: ${extras.sorted().joinToString()}",
            )
        }
    }

    private fun JsonObject.obj(key: String, path: String): JsonObject =
        this[key] as? JsonObject ?: invalidExperienceType("$path.$key", "must be an object")

    private fun JsonObject.array(key: String, path: String): JsonArray =
        this[key] as? JsonArray ?: invalidExperienceType("$path.$key", "must be an array")

    private fun JsonObject.string(key: String, path: String): String {
        val primitive = this[key] as? JsonPrimitive
            ?: invalidExperienceType("$path.$key", "must be a string")
        if (!primitive.isString) invalidExperienceType("$path.$key", "must be a string")
        return primitive.contentOrNull?.takeIf(String::isNotBlank)
            ?: invalidExperienceType("$path.$key", "must be non-empty")
    }

    private fun JsonObject.int(key: String, path: String): Int {
        val primitive = this[key] as? JsonPrimitive
            ?: invalidExperienceType("$path.$key", "must be an integer")
        if (primitive.isString) invalidExperienceType("$path.$key", "must be an integer")
        return primitive.intOrNull ?: invalidExperienceType("$path.$key", "must be an integer")
    }

    private fun JsonObject.bool(key: String, path: String): Boolean {
        val primitive = this[key] as? JsonPrimitive
            ?: invalidExperienceType("$path.$key", "must be a boolean")
        if (primitive.isString) invalidExperienceType("$path.$key", "must be a boolean")
        return primitive.booleanOrNull ?: invalidExperienceType("$path.$key", "must be a boolean")
    }

    private fun JsonObject.strings(key: String, path: String): List<String> =
        array(key, path).mapIndexed { index, raw ->
            val primitive = raw as? JsonPrimitive
                ?: invalidExperienceType("$path.$key[$index]", "must be a string")
            if (!primitive.isString) invalidExperienceType("$path.$key[$index]", "must be a string")
            primitive.contentOrNull ?: invalidExperienceType("$path.$key[$index]", "must be a string")
        }

    private fun JsonObject.instant(key: String, path: String) = try {
        OffsetDateTime.parse(string(key, path)).toInstant()
    } catch (error: ContentDecodingException) {
        throw error
    } catch (error: Exception) {
        throw ContentDecodingException("invalid_datetime", "$path.$key", error.message ?: "invalid time")
    }

    private fun JsonObject.optionalInstant(key: String, path: String) = when (this[key]) {
        null, JsonNull -> null
        else -> instant(key, path)
    }
}

private fun invalidExperienceType(path: String, detail: String): Nothing =
    throw ContentDecodingException("invalid_type", path, detail)
