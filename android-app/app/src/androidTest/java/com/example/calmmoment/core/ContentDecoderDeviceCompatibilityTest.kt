package com.example.calmmoment.core

import androidx.test.platform.app.InstrumentationRegistry
import com.example.calmmoment.core.model.ContentDecoder
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ContentDecoderDeviceCompatibilityTest {
    @Test
    fun bundledUtcOffsetsDecodeOnSupportedAndroidVersions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("initial-pack.v1.json").use { it.readBytes() }

        val pack = ContentDecoder.decodePack(bytes)

        assertEquals(24, pack.items.size)
        assertEquals(Instant.parse("2026-09-01T00:00:00Z"), pack.items.first().validFrom)
    }

    @Test
    fun bundledPositiveUtcOffsetsDecodeOnSupportedAndroidVersions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("initial-pack.v2.json").use { it.readBytes() }

        val pack = ContentDecoder.decodePack(bytes)

        assertEquals(60, pack.items.size)
        assertEquals(Instant.parse("2026-09-27T16:00:00Z"), pack.items.first().validFrom)
    }

    @Test
    fun bundledMultimediaPackDecodesOnSupportedAndroidVersions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("initial-pack.v3.json").use { it.readBytes() }

        val pack = ContentDecoder.decodePack(bytes)

        assertEquals(3, pack.schemaVersion)
        assertEquals(199, pack.items.size)
        assertEquals(Instant.parse("2026-09-29T11:30:00Z"), pack.generatedAt)
    }
}
