package com.example.calmmoment.core

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentValidatorV2Test {
    private val now = Instant.parse("2026-09-28T04:00:00Z")

    @Test
    fun `invalid v2 fixtures match service primary error codes`() {
        mapOf(
            "invalid/invalid-method-weights.v2.json" to "invalid_method_weights",
            "invalid/random-unsafe-only.v2.json" to "no_random_safe_items",
            "invalid/unknown-template.v2.json" to "unsupported_template",
        ).forEach { (fixture, expectedCode) ->
            val pack = ContentDecoder.decodePack(contractFile("fixtures/$fixture").readBytes())

            assertEquals(expectedCode, primaryCode(pack))
        }
    }

    @Test
    fun `positive method with no eligible items is rejected`() {
        val raw = contractFile("fixtures/pack.v2.json").readText()
            .replaceFirst("\"sensory_grounding\": 0.2", "\"sensory_grounding\": 0.0")
            .replaceFirst("\"eastern_thought\": 0.1", "\"eastern_thought\": 0.3")
            .replaceFirst("\"method\": \"eastern_thought\"", "\"method\": \"sensory_grounding\"")
        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())

        assertEquals("missing_weighted_method", primaryCode(pack))
    }

    @Test
    fun `unsupported template never counts as random safe eligibility`() {
        val pack = ContentDecoder.decodePack(
            contractFile("fixtures/invalid/unknown-template.v2.json").readBytes(),
        )
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 2, now)

        assertTrue(result is ValidationResult.Invalid)
        val codes = (result as ValidationResult.Invalid).errors.map { it.code }
        assertTrue("unsupported_template" in codes)
        assertTrue("no_random_safe_items" in codes)
    }

    private fun primaryCode(pack: com.example.calmmoment.core.model.ContentPack): String {
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 2, now)
        assertTrue(result is ValidationResult.Invalid)
        return (result as ValidationResult.Invalid).errors.first().code
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
