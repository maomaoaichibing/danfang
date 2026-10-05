package com.example.calmmoment.core

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.core.model.QuietFieldExperience
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentValidatorV4Test {
    private val now = Instant.parse("2026-10-05T04:00:00Z")

    @Test
    fun `valid v4 fixture mirrors service acceptance`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())

        assertEquals(ValidationResult.Valid, ContentValidator.validatePack(pack, pack.contentVersion, 4, now))
    }

    @Test
    fun `v4 rejects unordered beats and duration mismatch with service error codes`() {
        val invalidTimeline = ContentDecoder.decodePack(
            contractFile("fixtures/invalid/v4-invalid-beats.json").readBytes(),
        )
        assertEquals("invalid_experience_timeline", primaryCode(invalidTimeline))

        val valid = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())
        val first = valid.items.first() as ExperienceItem
        val payload = first.experience as ProgressiveTextExperience
        val mismatch = valid.copy(
            items = listOf(first.copy(experience = payload.copy(durationSeconds = 41))) + valid.items.drop(1),
        )
        assertEquals("invalid_experience_duration", primaryCode(mismatch))
    }

    @Test
    fun `v4 rejects non-whitelisted built-in identifiers`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())
        val item = pack.items[2] as ExperienceItem
        val payload = item.experience as HapticGroundExperience
        val hostile = pack.copy(
            items = pack.items.toMutableList().also {
                it[2] = item.copy(experience = payload.copy(patternId = "downloaded-waveform"))
            },
        )

        assertEquals("unsupported_experience_asset", primaryCode(hostile))
    }

    @Test
    fun `v4 accepts both documented quiet field presets`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())
        val item = pack.items[3] as ExperienceItem
        val payload = item.experience as QuietFieldExperience
        val slowLight = pack.copy(
            items = pack.items.toMutableList().also {
                it[3] = item.copy(experience = payload.copy(visualPresetId = "slow-light-field"))
            },
        )

        assertEquals(ValidationResult.Valid, ContentValidator.validatePack(slowLight, slowLight.contentVersion, 4, now))
    }

    @Test
    fun `v4 requires app version four`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 3, now)

        assertTrue(result is ValidationResult.Invalid)
        assertEquals("incompatible_app_version", (result as ValidationResult.Invalid).errors.first().code)
    }

    private fun primaryCode(pack: com.example.calmmoment.core.model.ContentPack): String {
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 4, now)
        assertTrue(result is ValidationResult.Invalid)
        return (result as ValidationResult.Invalid).errors.first().code
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
