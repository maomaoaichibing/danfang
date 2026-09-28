package com.example.calmmoment.core

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentDecodingException
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.UnsupportedItem
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentContractTest {
    private val now = Instant.parse("2026-09-27T04:00:00Z")

    @Test
    fun `decodes and validates the canonical launch pack`() {
        val pack = ContentDecoder.decodePack(contractFile("bundled/initial-pack.v1.json").readBytes())
        val result = ContentValidator.validatePack(pack, pack.contentVersion, 1, now)

        assertTrue(result is ValidationResult.Valid)
        assertEquals(4, pack.items.count { it is BreathingItem && it.enabled })
        assertEquals(20, pack.items.count { it is ReflectionItem && it.enabled })
        assertTrue(
            pack.items.filterIsInstance<ReflectionItem>().any { item ->
                item.source?.let { source ->
                    source.title.isNotBlank() && source.originalText.isNotBlank() &&
                        source.citation.isNotBlank() && source.rights.isNotBlank()
                } == true
            },
        )
    }

    @Test
    fun `unknown fields are ignored`() {
        val raw = contractFile("fixtures/pack.v1.json").readText()
            .replaceFirst("{", "{\"futureEnvelope\":{\"value\":1},")

        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())

        assertTrue(ContentValidator.validatePack(pack, null, 1, now) is ValidationResult.Valid)
    }

    @Test
    fun `unknown item remains inert while supported content stays valid`() {
        val raw = contractFile("fixtures/pack.v1.json").readText().replaceFirst(
            "\"items\": [",
            "\"items\": [{\"id\":\"future-1\",\"type\":\"future-widget\"," +
                "\"enabled\":true,\"validFrom\":\"2026-09-01T00:00:00Z\"," +
                "\"validUntil\":null,\"tags\":[],\"payload\":{\"script\":\"ignored\"}},",
        )

        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())

        assertTrue(pack.items.first() is UnsupportedItem)
        assertEquals("future-widget", (pack.items.first() as UnsupportedItem).remoteType)
        assertTrue(ContentValidator.validatePack(pack, null, 1, now) is ValidationResult.Valid)
    }

    @Test
    fun `rejects duplicate ids`() {
        val pack = fixturePack()
        val duplicate = pack.copy(items = pack.items + pack.items.first())

        assertInvalidCode(duplicate, "duplicate_item_id")
    }

    @Test
    fun `rejects reflection text beyond limits`() {
        val pack = fixturePack()
        val reflection = pack.items.filterIsInstance<ReflectionItem>().first()
        val changed = pack.copy(
            items = pack.items.map {
                if (it.id == reflection.id) reflection.copy(mainText = "长".repeat(49)) else it
            },
        )

        assertInvalidCode(changed, "main_text_too_long")
    }

    @Test
    fun `rejects breathing durations beyond limits`() {
        val pack = fixturePack()
        val breathing = pack.items.filterIsInstance<BreathingItem>().first()
        val changed = pack.copy(
            items = pack.items.map {
                if (it.id == breathing.id) breathing.copy(exhaleSeconds = 3) else it
            },
        )

        assertInvalidCode(changed, "invalid_breathing_duration")
    }

    @Test
    fun `rejects incomplete source`() {
        val pack = fixturePack()
        val reflection = pack.items.filterIsInstance<ReflectionItem>().first()
        assertNotNull(reflection.source)
        val changed = pack.copy(
            items = pack.items.map {
                if (it.id == reflection.id) {
                    reflection.copy(source = reflection.source!!.copy(citation = ""))
                } else {
                    it
                }
            },
        )

        assertInvalidCode(changed, "incomplete_source")
    }

    @Test
    fun `rejects pack without supported eligible content`() {
        val pack = fixturePack().copy(
            items = listOf(
                UnsupportedItem(
                    id = "future-only",
                    remoteType = "future-widget",
                    enabled = true,
                    validFrom = now.minusSeconds(60),
                    validUntil = null,
                    tags = emptyList(),
                ),
            ),
        )

        assertInvalidCode(pack, "no_supported_eligible_items")
    }

    @Test
    fun `object where manifest scalar is required is normalized to contract error`() {
        val error = assertThrows(ContentDecodingException::class.java) {
            ContentDecoder.decodeManifest(
                "{\"schemaVersion\":{},\"contentVersion\":\"2026.09.27.1\"}".encodeToByteArray(),
            )
        }

        assertEquals("invalid_type", error.code)
        assertEquals("\$manifest.schemaVersion", error.path)
    }

    @Test
    fun `non string scalar is rejected for string contract field`() {
        val raw = contractFile("fixtures/pack.v1.json").readText()
            .replaceFirst("\"id\": \"breathing-circle-001\"", "\"id\": 7")

        val error = assertThrows(ContentDecodingException::class.java) {
            ContentDecoder.decodePack(raw.encodeToByteArray())
        }

        assertEquals("invalid_type", error.code)
        assertEquals("\$pack.items[0].id", error.path)
    }

    @Test
    fun `v1 plus zero zero timestamp still decodes after v2 migration`() {
        val raw = contractFile("fixtures/pack.v1.json").readText()
            .replace("Z\"", "+00:00\"")

        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())

        assertEquals(1, pack.schemaVersion)
        assertTrue(pack.items.isNotEmpty())
    }

    private fun fixturePack() =
        ContentDecoder.decodePack(contractFile("fixtures/pack.v1.json").readBytes())

    private fun assertInvalidCode(
        pack: com.example.calmmoment.core.model.ContentPack,
        code: String,
    ) {
        val result = ContentValidator.validatePack(pack, null, 1, now)
        assertTrue(result is ValidationResult.Invalid)
        assertTrue((result as ValidationResult.Invalid).errors.any { it.code == code })
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
