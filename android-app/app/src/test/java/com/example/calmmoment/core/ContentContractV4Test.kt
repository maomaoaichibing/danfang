package com.example.calmmoment.core

import com.example.calmmoment.core.model.CausalLoopExperience
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentDecodingException
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.core.model.PhenomenologyProbeExperience
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.core.model.QuietFieldExperience
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentContractV4Test {
    @Test
    fun `v4 decodes five exact weights and all five sealed experience payloads`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())

        assertEquals(4, pack.schemaVersion)
        assertEquals(
            mapOf(
                ContentFormat.BREATHING to 10.0,
                ContentFormat.TEXT to 60.0,
                ContentFormat.VIDEO to 5.0,
                ContentFormat.AUDIO to 10.0,
                ContentFormat.EXPERIENCE to 15.0,
            ),
            pack.dailyPool?.formatWeights,
        )
        val payloads = pack.items.filterIsInstance<ExperienceItem>().map(ExperienceItem::experience)
        assertEquals(5, payloads.size)
        assertTrue(payloads[0] is ProgressiveTextExperience)
        assertTrue(payloads[1] is CausalLoopExperience)
        assertTrue(payloads[2] is HapticGroundExperience)
        assertTrue(payloads[3] is QuietFieldExperience)
        assertTrue(payloads[4] is PhenomenologyProbeExperience)
    }

    @Test
    fun `v4 rejects unknown kinds and remote runtime controls with service error codes`() {
        mapOf(
            "fixtures/invalid/v4-unknown-kind.json" to "unsupported_experience_kind",
            "fixtures/invalid/v4-remote-waveform.json" to "forbidden_experience_field",
        ).forEach { (relativePath, expectedCode) ->
            val error = assertThrows(ContentDecodingException::class.java) {
                ContentDecoder.decodePack(contractFile(relativePath).readBytes())
            }
            assertEquals(expectedCode, error.code)
        }
    }

    @Test
    fun `v1 through v3 continue decoding with historical formats`() {
        val packs = (1..3).map { version ->
            ContentDecoder.decodePack(contractFile("fixtures/pack.v$version.json").readBytes())
        }

        assertEquals(listOf(1, 2, 3), packs.map { it.schemaVersion })
        assertEquals(
            setOf(ContentFormat.BREATHING, ContentFormat.TEXT, ContentFormat.VIDEO, ContentFormat.AUDIO),
            packs.last().dailyPool?.formatWeights?.keys,
        )
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
