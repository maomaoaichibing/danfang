package com.example.calmmoment.core

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentValidatorV3Test {
    private val now = Instant.parse("2026-09-29T04:00:00Z")

    @Test
    fun `valid v3 fixture mirrors service acceptance`() {
        val pack = decode()
        assertEquals(ValidationResult.Valid, ContentValidator.validatePack(pack, pack.contentVersion, 3, now))
    }

    @Test
    fun `v3 invalid media fixture mirrors service error`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/invalid/v3-invalid-media.json").readBytes())
        assertEquals("invalid_media_url", primaryCode(pack))
    }

    @Test
    fun `video requires poster dimensions https digest and rights`() {
        mapOf(
            "\"posterUrl\": \"https://cdn.example.com/poster/impermanence-001-v1.webp\"," to "missing_video_poster",
            "\"width\": 1080," to "missing_video_dimensions",
            "\"sha256\": \"9c56cc51b374c3ba189210d5b6d4bf57790d351c96c47c02190ecf1e430635ab\"" to "invalid_media_sha256",
            "\"rights\": \"licensed\"" to "invalid_media_rights",
        ).forEach { (needle, expected) ->
            val replacement = when (expected) {
                "invalid_media_sha256" -> "\"sha256\": \"BAD\""
                "invalid_media_rights" -> "\"rights\": \"\""
                else -> ""
            }
            assertEquals(expected, primaryCode(decode(contractFile("fixtures/pack.v3.json").readText().replaceFirst(needle, replacement))))
        }
        val insecure = contractFile("fixtures/pack.v3.json").readText().replaceFirst("https://cdn.example.com/video", "http://cdn.example.com/video")
        assertEquals("invalid_media_url", primaryCode(decode(insecure)))
    }

    @Test
    fun `disabled and random unsafe media remain structurally valid`() {
        val raw = contractFile("fixtures/pack.v3.json").readText()
            .replaceFirst("\"id\": \"video-v3-001\"", "\"id\": \"video-v3-001\"")
            .replaceFirst(Regex("(\"id\": \"video-v3-001\"[\\s\\S]*?\"enabled\": )true"), "$1false")
            .replaceFirst(Regex("(\"id\": \"audio-v3-001\"[\\s\\S]*?\"randomSafe\": )true"), "$1false")
        val result = ContentValidator.validatePack(decode(raw), "2026.09.29.1", 3, now)
        assertEquals(ValidationResult.Valid, result)
    }

    @Test
    fun `cleartext media is accepted only for an explicitly approved debug host`() {
        val raw = contractFile("fixtures/pack.v3.json").readText()
            .replaceFirst("https://cdn.example.com/video", "http://10.0.2.2:18088/video")
        val pack = decode(raw)

        assertEquals("invalid_media_url", primaryCode(pack))
        assertEquals(
            ValidationResult.Valid,
            ContentValidator.validatePack(pack, pack.contentVersion, 3, now, setOf("10.0.2.2")),
        )
    }

    @Test
    fun `chapter clip requires a complete ordered range inside the full asset`() {
        assertEquals(ValidationResult.Valid, ContentValidator.validatePack(decode(clippedAudioRaw()), "2026.09.29.1", 3, now))
        assertEquals("invalid_media_clip", primaryCode(decode(clippedAudioRaw().replaceFirst("\"clipEndMs\": 49269", "\"clipEndMs\": 21000"))))
        assertEquals("invalid_media_clip", primaryCode(decode(clippedAudioRaw().replaceFirst("\"clipEndMs\": 49269", "\"clipEndMs\": 337000"))))
        assertEquals("invalid_media_clip", primaryCode(decode(clippedAudioRaw().replaceFirst("          \"clipEndMs\": 49269,\n", ""))))
    }

    private fun clippedAudioRaw(): String = contractFile("fixtures/pack.v3.json").readText()
        .replaceFirst("\"durationSeconds\": 121", "\"durationSeconds\": 28")
        .replaceFirst("\"durationSeconds\": 121", "\"durationSeconds\": 336")
        .replaceFirst(
            "\"sha256\": \"0199923e97e9f486aa51b57335fba203f711e86617c76384f93426f86fc3d9fb\"",
            "\"sha256\": \"0199923e97e9f486aa51b57335fba203f711e86617c76384f93426f86fc3d9fb\",\n" +
                "          \"clipStartMs\": 22010,\n" +
                "          \"clipEndMs\": 49269",
        )

    private fun decode(raw: String = contractFile("fixtures/pack.v3.json").readText()) =
        ContentDecoder.decodePack(raw.encodeToByteArray())

    private fun primaryCode(pack: com.example.calmmoment.core.model.ContentPack): String {
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 3, now)
        assertTrue(result is ValidationResult.Invalid)
        return (result as ValidationResult.Invalid).errors.first().code
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
