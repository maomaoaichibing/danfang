package com.example.calmmoment.core

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.UnsupportedItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentContractV2Test {
    @Test
    fun `decodes all canonical methods templates and runtime fields`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v2.json").readBytes())

        assertEquals(2, pack.schemaVersion)
        assertEquals(ContentMethod.entries.toSet(), pack.methodWeights.values.keys)
        assertEquals(ContentMethod.entries.toSet(), pack.items.map { it.method }.toSet())
        assertEquals(
            setOf(
                MomentTemplate.BREATH_ORB,
                MomentTemplate.SENSORY_FOCUS,
                MomentTemplate.BODY_RELEASE,
                MomentTemplate.REFLECTION,
                MomentTemplate.WISDOM,
            ),
            pack.items.map { it.template }.toSet(),
        )

        val breathing = pack.items.filterIsInstance<BreathingItem>().single()
        assertEquals(1, breathing.revision)
        assertEquals(listOf("tension"), breathing.states)
        assertEquals(40, breathing.durationSeconds)
        assertTrue(breathing.randomSafe)
        assertEquals("breath-orb", breathing.visualAnchorId)
        assertEquals(4, breathing.cycles)
        assertEquals(2, breathing.holdSeconds)

        val sourced = pack.items.filterIsInstance<GuidedItem>().single { it.source != null }
        assertEquals("不必被眼前的一个念头困住。", sourced.source?.modernNote)
    }

    @Test
    fun `unknown v2 template becomes inert without interpreting payload`() {
        val raw = contractFile("fixtures/pack.v2.json").readText()
            .replaceFirst("\"breath_orb\"", "\"future_orb\"")
            .replaceFirst(Regex("\"content\"\\s*:\\s*\\{[^}]+}"), "\"content\": 7")

        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())
        val item = pack.items.first()

        assertTrue(item is UnsupportedItem)
        assertEquals("future_orb", (item as UnsupportedItem).remoteType)
        assertNull(item.template)
        assertEquals(ContentMethod.BREATHING, item.method)
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
