package com.example.calmmoment.core.model

import java.time.Instant
import java.time.OffsetDateTime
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
import kotlinx.serialization.json.longOrNull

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
        return when (val schemaVersion = root.requiredInt("schemaVersion", "\$pack")) {
            1 -> decodeV1Pack(root)
            2 -> decodeV2Pack(root)
            3 -> decodeV3Pack(root)
            4 -> decodeV4Pack(root)
            else -> throw ContentDecodingException(
                "unsupported_schema",
                "\$pack.schemaVersion",
                "must be 1, 2, 3, or 4, received $schemaVersion",
            )
        }
    }

    private fun decodeV1Pack(root: JsonObject): ContentPack {
        val policy = root.requiredObject("selectionPolicy", "\$pack")
        val weights = policy.requiredObject("typeWeights", "\$pack.selectionPolicy")
        val typeWeights = TypeWeights(
            breathing = weights.requiredDouble("breathing", "\$pack.selectionPolicy.typeWeights"),
            reflection = weights.requiredDouble("reflection", "\$pack.selectionPolicy.typeWeights"),
        )
        return ContentPack(
            schemaVersion = 1,
            contentVersion = root.requiredString("contentVersion", "\$pack"),
            typeWeights = typeWeights,
            items = root.requiredArray("items", "\$pack").mapIndexed(::decodeV1Item),
            methodWeights = MethodWeights(
                mapOf(
                    ContentMethod.BREATHING to typeWeights.breathing,
                    ContentMethod.COGNITIVE_CALIBRATION to typeWeights.reflection,
                ),
            ),
        )
    }

    private fun decodeV1Item(index: Int, element: JsonElement): ContentItem {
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
            "breathing" -> {
                val supportText = payload.requiredString("supportText", "$path.payload")
                BreathingItem(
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
                    supportText = supportText,
                    mainText = supportText,
                    instructionText = supportText,
                )
            }
            else -> GuidedItem(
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
                    decodeSource(source, "$path.payload.source")
                },
            )
        }
    }

    private fun decodeV2Pack(root: JsonObject): ContentPack {
        val policy = root.requiredObject("selectionPolicy", "\$pack")
        val rawWeights = policy.requiredObject("methodWeights", "\$pack.selectionPolicy")
        val methodWeights = MethodWeights(
            ContentMethod.entries.associateWith { method ->
                rawWeights.requiredDouble(method.wireName, "\$pack.selectionPolicy.methodWeights")
            },
        )
        return ContentPack(
            schemaVersion = 2,
            contentVersion = root.requiredString("contentVersion", "\$pack"),
            typeWeights = TypeWeights(
                breathing = methodWeights[ContentMethod.BREATHING],
                reflection = 1.0 - methodWeights[ContentMethod.BREATHING],
            ),
            items = root.requiredArray("items", "\$pack").mapIndexed(::decodeV2Item),
            methodWeights = methodWeights,
        )
    }

    private fun decodeV2Item(index: Int, element: JsonElement): ContentItem {
        val path = "\$pack.items[$index]"
        val item = element as? JsonObject ?: invalidType(path, "must be an object")
        val id = item.requiredString("id", path)
        val revision = item.requiredInt("revision", path)
        val methodText = item.requiredString("method", path)
        val method = ContentMethod.fromWireName(methodText)
            ?: throw ContentDecodingException("unsupported_method", "$path.method", methodText)
        val templateText = item.requiredString("template", path)
        val template = MomentTemplate.fromWireName(templateText)
        val states = item.requiredStringList("states", path)
        val intensity = item.requiredString("intensity", path)
        val durationSeconds = item.requiredInt("durationSeconds", path)
        val randomSafe = item.requiredBoolean("randomSafe", path)
        val enabled = item.requiredBoolean("enabled", path)
        val validFrom = item.requiredInstant("validFrom", path)
        val validUntil = item.optionalInstant("validUntil", path)
        val presentation = item.requiredObject("presentation", path)
        val paletteId = presentation.requiredString("paletteId", "$path.presentation")
        val visualAnchorId = presentation.requiredString("visualAnchorId", "$path.presentation")
        if (template == null) {
            return UnsupportedItem(
                id = id,
                remoteType = templateText,
                enabled = enabled,
                validFrom = validFrom,
                validUntil = validUntil,
                tags = states,
                paletteId = paletteId,
                revision = revision,
                method = method,
                intensity = intensity,
                durationSeconds = durationSeconds,
                randomSafe = randomSafe,
                visualAnchorId = visualAnchorId,
            )
        }

        val content = item.requiredObject("content", path)
        val mainText = content.requiredString("mainText", "$path.content")
        val instructionText = content.requiredString("instructionText", "$path.content")
        val supportText = content.optionalString("supportText", "$path.content")
        return if (template == MomentTemplate.BREATH_ORB) {
            BreathingItem(
                id = id,
                enabled = enabled,
                validFrom = validFrom,
                validUntil = validUntil,
                tags = states,
                paletteId = paletteId,
                inhaleSeconds = content.requiredInt("inhaleSeconds", "$path.content"),
                holdSeconds = content.optionalInt("holdSeconds", "$path.content") ?: 0,
                exhaleSeconds = content.requiredInt("exhaleSeconds", "$path.content"),
                inhaleText = content.requiredString("inhaleText", "$path.content"),
                exhaleText = content.requiredString("exhaleText", "$path.content"),
                supportText = supportText.orEmpty(),
                revision = revision,
                template = template,
                method = method,
                intensity = intensity,
                durationSeconds = durationSeconds,
                randomSafe = randomSafe,
                visualAnchorId = visualAnchorId,
                mainText = mainText,
                instructionText = instructionText,
                cycles = content.requiredInt("cycles", "$path.content"),
            )
        } else {
            GuidedItem(
                id = id,
                enabled = enabled,
                validFrom = validFrom,
                validUntil = validUntil,
                tags = states,
                paletteId = paletteId,
                conceptMark = null,
                mainText = mainText,
                groundingText = instructionText,
                source = item.optionalObject("source", path)?.let { source ->
                    decodeSource(source, "$path.source")
                },
                revision = revision,
                template = template,
                method = method,
                intensity = intensity,
                durationSeconds = durationSeconds,
                randomSafe = randomSafe,
                visualAnchorId = visualAnchorId,
                instructionText = instructionText,
                supportText = supportText,
            )
        }
    }

    private fun decodeV3Pack(root: JsonObject): ContentPack {
        val policy = root.requiredObject("dailyPool", "\$pack")
        return ContentPack(
            schemaVersion = 3,
            contentVersion = root.requiredString("contentVersion", "\$pack"),
            typeWeights = TypeWeights(0.0, 1.0),
            items = root.requiredArray("items", "\$pack").mapIndexed(::decodeV3Item),
            methodWeights = MethodWeights(emptyMap()),
            packId = root.requiredString("packId", "\$pack"),
            generatedAt = root.requiredInstant("generatedAt", "\$pack"),
            dailyPool = decodeDailyPool(policy, V3_FORMATS),
        )
    }

    private fun decodeV4Pack(root: JsonObject): ContentPack {
        val policy = root.requiredObject("dailyPool", "\$pack")
        val items = root.requiredArray("items", "\$pack").mapIndexed { index, element ->
            val path = "\$pack.items[$index]"
            val item = element as? JsonObject ?: invalidType(path, "must be an object")
            if (item.requiredString("format", path) == ContentFormat.EXPERIENCE.wireName) {
                ExperienceDecoder.decode(item, path)
            } else {
                decodeV3Item(index, element)
            }
        }
        return ContentPack(
            schemaVersion = 4,
            contentVersion = root.requiredString("contentVersion", "\$pack"),
            typeWeights = TypeWeights(0.0, 1.0),
            items = items,
            methodWeights = MethodWeights(emptyMap()),
            packId = root.requiredString("packId", "\$pack"),
            generatedAt = root.requiredInstant("generatedAt", "\$pack"),
            dailyPool = decodeDailyPool(policy, V4_FORMATS),
        )
    }

    private fun decodeDailyPool(
        policy: JsonObject,
        formats: Set<ContentFormat>,
    ): DailyPoolPolicy {
        val rawWeights = policy.requiredObject("formatWeights", "\$pack.dailyPool")
        if (rawWeights.keys != formats.map(ContentFormat::wireName).toSet()) {
            throw ContentDecodingException(
                "invalid_format_weights",
                "\$pack.dailyPool.formatWeights",
                "must contain exactly the formats supported by this schema",
            )
        }
        return DailyPoolPolicy(
            minItems = policy.requiredInt("minItems", "\$pack.dailyPool"),
            maxItems = policy.requiredInt("maxItems", "\$pack.dailyPool"),
            formatWeights = formats.associateWith { format ->
                rawWeights.requiredDouble(format.wireName, "\$pack.dailyPool.formatWeights")
            },
            avoidSingleFormat = policy.requiredBoolean("avoidSingleFormat", "\$pack.dailyPool"),
            policyVersion = policy.requiredInt("policyVersion", "\$pack.dailyPool"),
            maxPerFormat = policy.optionalObject("maxPerFormat", "\$pack.dailyPool")
                ?.map { (wireName, rawCap) ->
                    val format = ContentFormat.fromWireName(wireName)
                        ?.takeIf(formats::contains)
                        ?: throw ContentDecodingException(
                            "invalid_format_cap",
                            "\$pack.dailyPool.maxPerFormat.$wireName",
                            "unsupported format",
                        )
                    val cap = (rawCap as? JsonPrimitive)?.intOrNull
                        ?: throw ContentDecodingException(
                            "invalid_format_cap",
                            "\$pack.dailyPool.maxPerFormat.$wireName",
                            "must be an integer",
                        )
                    format to cap
                }
                ?.toMap()
                .orEmpty(),
        )
    }

    private fun decodeV3Item(index: Int, element: JsonElement): ContentItem {
        val path = "\$pack.items[$index]"
        val item = element as? JsonObject ?: invalidType(path, "must be an object")
        val formatText = item.requiredString("format", path)
        val format = ContentFormat.fromWireName(formatText)
            ?: throw ContentDecodingException("unsupported_format", "$path.format", formatText)
        if (format == ContentFormat.EXPERIENCE) {
            throw ContentDecodingException("unsupported_format", "$path.format", formatText)
        }
        if (format == ContentFormat.BREATHING || format == ContentFormat.TEXT) {
            val decoded = decodeV2Item(index, element)
            if (decoded.format != format) {
                throw ContentDecodingException(
                    "template_format_mismatch",
                    "$path.format",
                    "$formatText does not match ${decoded.template}",
                )
            }
            return decoded
        }

        val methodText = item.requiredString("method", path)
        val method = ContentMethod.fromWireName(methodText)
            ?: throw ContentDecodingException("unsupported_method", "$path.method", methodText)
        val expectedTemplate = if (format == ContentFormat.VIDEO) {
            MomentTemplate.VIDEO_PLAYER
        } else {
            MomentTemplate.AUDIO_PLAYER
        }
        val templateText = item.requiredString("template", path)
        if (templateText != expectedTemplate.wireName) {
            throw ContentDecodingException(
                "template_format_mismatch",
                "$path.template",
                "$templateText does not match $formatText",
            )
        }
        val presentation = item.requiredObject("presentation", path)
        val content = item.requiredObject("content", path)
        val media = content.requiredObject("media", "$path.content")
        val rights = content.requiredString("rights", "$path.content", allowEmpty = true)
        return MediaItem(
            id = item.requiredString("id", path),
            enabled = item.requiredBoolean("enabled", path),
            validFrom = item.requiredInstant("validFrom", path),
            validUntil = item.optionalInstant("validUntil", path),
            tags = item.requiredStringList("states", path),
            paletteId = presentation.requiredString("paletteId", "$path.presentation"),
            revision = item.requiredInt("revision", path),
            template = expectedTemplate,
            method = method,
            format = format,
            intensity = item.requiredString("intensity", path),
            durationSeconds = item.requiredInt("durationSeconds", path),
            randomSafe = item.requiredBoolean("randomSafe", path),
            visualAnchorId = presentation.requiredString("visualAnchorId", "$path.presentation"),
            title = content.requiredString("title", "$path.content"),
            lead = content.optionalString("lead", "$path.content"),
            media = MediaAsset(
                mediaUrl = media.requiredString("mediaUrl", "$path.content.media"),
                mimeType = media.requiredString("mimeType", "$path.content.media"),
                durationSeconds = media.requiredInt("durationSeconds", "$path.content.media"),
                byteSize = media.requiredLong("byteSize", "$path.content.media"),
                sha256 = media.requiredString("sha256", "$path.content.media", allowEmpty = true),
                posterUrl = media.optionalString("posterUrl", "$path.content.media"),
                artworkUrl = media.optionalString("artworkUrl", "$path.content.media"),
                width = media.optionalInt("width", "$path.content.media"),
                height = media.optionalInt("height", "$path.content.media"),
                subtitleUrl = media.optionalString("subtitleUrl", "$path.content.media"),
                transcript = media.optionalString("transcript", "$path.content.media"),
                clipStartMs = media.optionalLong("clipStartMs", "$path.content.media"),
                clipEndMs = media.optionalLong("clipEndMs", "$path.content.media"),
            ),
            source = content.optionalObject("source", "$path.content")?.let { source ->
                Source(
                    title = source.requiredString("title", "$path.content.source"),
                    originalText = "",
                    citation = "",
                    rights = rights,
                    url = source.requiredString("url", "$path.content.source"),
                )
            },
            rights = rights,
            modernNote = content.optionalString("modernNote", "$path.content"),
        )
    }

    private fun decodeSource(source: JsonObject, path: String) = Source(
        title = source.requiredString("title", path, allowEmpty = true),
        originalText = source.requiredString("originalText", path, allowEmpty = true),
        citation = source.requiredString("citation", path, allowEmpty = true),
        rights = source.requiredString("rights", path, allowEmpty = true),
        modernNote = source.optionalString("modernNote", path),
        url = source.optionalString("url", path),
    )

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

private fun JsonObject.requiredArray(key: String, path: String): JsonArray =
    this[key] as? JsonArray ?: invalidType("$path.$key", "must be an array")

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

private fun JsonObject.optionalInt(key: String, path: String): Int? = when (this[key]) {
    null, JsonNull -> null
    else -> requiredInt(key, path)
}

private fun JsonObject.requiredLong(key: String, path: String): Long {
    val primitive = requiredPrimitive(key, path)
    if (primitive.isString) invalidType("$path.$key", "must be an integer")
    return primitive.longOrNull ?: invalidType("$path.$key", "must be an integer")
}

private fun JsonObject.optionalLong(key: String, path: String): Long? = when (this[key]) {
    null, JsonNull -> null
    else -> {
        val primitive = this[key] as? JsonPrimitive ?: invalidType("$path.$key", "must be an integer")
        primitive.longOrNull ?: invalidType("$path.$key", "must be an integer")
    }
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
        OffsetDateTime.parse(raw).toInstant()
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
