package com.example.calmmoment.core.model

import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

class ContentDecodingException(
    val code: String,
    val path: String,
    detail: String,
) : IllegalArgumentException("$code at $path: $detail")

object ContentDecoder {
    private val json = Json { ignoreUnknownKeys = true }

    fun decodeManifest(bytes: ByteArray): Manifest {
        val root = parseObject(bytes, "\$manifest")
        return Manifest(
            schemaVersion = root.requiredInt("schemaVersion", "\$manifest"),
            contentVersion = root.requiredString("contentVersion", "\$manifest"),
            minAppVersion = root.requiredInt("minAppVersion", "\$manifest"),
            packUrl = root.requiredString("packUrl", "\$manifest"),
            sha256 = root.requiredString("sha256", "\$manifest"),
            publishedAt = root.requiredInstant("publishedAt", "\$manifest"),
        )
    }

    fun decodePack(bytes: ByteArray): ContentPack {
        val root = parseObject(bytes, "\$pack")
        val policy = root.requiredObject("selectionPolicy", "\$pack")
        val weights = policy.requiredObject("typeWeights", "\$pack.selectionPolicy")
        val rawItems = root["items"] as? JsonArray
            ?: invalidType("\$pack.items", "must be an array")
        return ContentPack(
            schemaVersion = root.requiredInt("schemaVersion", "\$pack"),
            contentVersion = root.requiredString("contentVersion", "\$pack"),
            typeWeights = TypeWeights(
                breathing = weights.requiredDouble("breathing", "\$pack.selectionPolicy.typeWeights"),
                reflection = weights.requiredDouble("reflection", "\$pack.selectionPolicy.typeWeights"),
            ),
            items = rawItems.mapIndexed(::decodeItem),
        )
    }

    private fun decodeItem(index: Int, element: JsonElement): ContentItem {
        val path = "\$pack.items[$index]"
        val item = element as? JsonObject ?: invalidType(path, "must be an object")
        val id = item.requiredString("id", path)
        val type = item.requiredString("type", path)
        val enabled = item.requiredBoolean("enabled", path)
        val validFrom = item.requiredInstant("validFrom", path)
        val validUntil = item.optionalInstant("validUntil", path)
        val tags = item.requiredStringList("tags", path)
        if (type !in setOf("breathing", "reflection")) {
            return UnsupportedItem(id, type, enabled, validFrom, validUntil, tags)
        }

        val presentation = item.requiredObject("presentation", path)
        val paletteId = presentation.requiredString("paletteId", "$path.presentation")
        val payload = item.requiredObject("payload", path)
        return when (type) {
            "breathing" -> BreathingItem(
                id = id,
                enabled = enabled,
                validFrom = validFrom,
                validUntil = validUntil,
                tags = tags,
                paletteId = paletteId,
                inhaleSeconds = payload.requiredInt("inhaleSeconds", "$path.payload"),
                exhaleSeconds = payload.requiredInt("exhaleSeconds", "$path.payload"),
                inhaleText = payload.requiredString("inhaleText", "$path.payload"),
                exhaleText = payload.requiredString("exhaleText", "$path.payload"),
                supportText = payload.requiredString("supportText", "$path.payload"),
            )
            else -> ReflectionItem(
                id = id,
                enabled = enabled,
                validFrom = validFrom,
                validUntil = validUntil,
                tags = tags,
                paletteId = paletteId,
                conceptMark = payload.optionalString("conceptMark", "$path.payload"),
                mainText = payload.requiredString("mainText", "$path.payload"),
                groundingText = payload.requiredString("groundingText", "$path.payload"),
                source = payload.optionalObject("source", "$path.payload")?.let { source ->
                    Source(
                        title = source.requiredString("title", "$path.payload.source", allowEmpty = true),
                        originalText = source.requiredString(
                            "originalText",
                            "$path.payload.source",
                            allowEmpty = true,
                        ),
                        citation = source.requiredString(
                            "citation",
                            "$path.payload.source",
                            allowEmpty = true,
                        ),
                        rights = source.requiredString("rights", "$path.payload.source", allowEmpty = true),
                    )
                },
            )
        }
    }

    private fun parseObject(bytes: ByteArray, path: String): JsonObject =
        try {
            json.parseToJsonElement(bytes.decodeToString()) as? JsonObject
                ?: invalidType(path, "must be an object")
        } catch (error: ContentDecodingException) {
            throw error
        } catch (error: Exception) {
            throw ContentDecodingException("invalid_json", path, error.message ?: "invalid JSON")
        }
}

private fun JsonObject.requiredObject(key: String, path: String): JsonObject =
    this[key] as? JsonObject ?: invalidType("$path.$key", "must be an object")

private fun JsonObject.optionalObject(key: String, path: String): JsonObject? = when (val value = this[key]) {
    null, JsonNull -> null
    is JsonObject -> value
    else -> invalidType("$path.$key", "must be an object")
}

private fun JsonObject.requiredString(
    key: String,
    path: String,
    allowEmpty: Boolean = false,
): String {
    val primitive = requiredPrimitive(key, path)
    if (!primitive.isString) invalidType("$path.$key", "must be a string")
    val value = primitive.contentOrNull ?: invalidType("$path.$key", "must be a string")
    if (!allowEmpty && value.isBlank()) invalidType("$path.$key", "must be non-empty")
    return value
}

private fun JsonObject.optionalString(key: String, path: String): String? = when (val value = this[key]) {
    null, JsonNull -> null
    is JsonPrimitive -> {
        if (!value.isString) invalidType("$path.$key", "must be a string")
        value.contentOrNull ?: invalidType("$path.$key", "must be a string")
    }
    else -> invalidType("$path.$key", "must be a string")
}

private fun JsonObject.requiredInt(key: String, path: String): Int {
    val primitive = requiredPrimitive(key, path)
    if (primitive.isString) invalidType("$path.$key", "must be an integer")
    return primitive.intOrNull ?: invalidType("$path.$key", "must be an integer")
}

private fun JsonObject.requiredDouble(key: String, path: String): Double {
    val primitive = requiredPrimitive(key, path)
    if (primitive.isString) invalidType("$path.$key", "must be a number")
    return primitive.doubleOrNull ?: invalidType("$path.$key", "must be a number")
}

private fun JsonObject.requiredBoolean(key: String, path: String): Boolean {
    val primitive = requiredPrimitive(key, path)
    if (primitive.isString) invalidType("$path.$key", "must be a boolean")
    return primitive.booleanOrNull ?: invalidType("$path.$key", "must be a boolean")
}

private fun JsonObject.requiredInstant(key: String, path: String): Instant =
    try {
        val raw = requiredString(key, path)
        val normalized = if (raw.endsWith("+00:00")) raw.dropLast(6) + "Z" else raw
        Instant.parse(normalized)
    } catch (error: ContentDecodingException) {
        throw error
    } catch (error: Exception) {
        throw ContentDecodingException("invalid_datetime", "$path.$key", error.message ?: "invalid time")
    }

private fun JsonObject.optionalInstant(key: String, path: String): Instant? = when (this[key]) {
    null, JsonNull -> null
    else -> requiredInstant(key, path)
}

private fun JsonObject.requiredStringList(key: String, path: String): List<String> {
    val values = this[key] as? JsonArray ?: invalidType("$path.$key", "must be an array")
    return values.mapIndexed { index, element ->
        val primitive = element as? JsonPrimitive
            ?: invalidType("$path.$key[$index]", "must be a string")
        if (!primitive.isString) invalidType("$path.$key[$index]", "must be a string")
        primitive.contentOrNull ?: invalidType("$path.$key[$index]", "must be a string")
    }
}

private fun JsonObject.requiredPrimitive(key: String, path: String): JsonPrimitive =
    this[key] as? JsonPrimitive ?: invalidType("$path.$key", "must be a scalar")

private fun invalidType(path: String, detail: String): Nothing =
    throw ContentDecodingException("invalid_type", path, detail)
