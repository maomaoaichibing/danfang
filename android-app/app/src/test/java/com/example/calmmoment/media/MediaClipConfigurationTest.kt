package com.example.calmmoment.media

import com.example.calmmoment.core.model.MediaAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaClipConfigurationTest {
    @Test
    fun `chapter bounds become a Media3 clipping configuration`() {
        val clipping = asset(22_010, 49_269).toClippingConfiguration()

        requireNotNull(clipping)
        assertEquals(22_010L, clipping.startPositionMs)
        assertEquals(49_269L, clipping.endPositionMs)
    }

    @Test
    fun `whole asset has no clipping configuration`() {
        assertNull(asset(null, null).toClippingConfiguration())
    }

    private fun asset(start: Long?, end: Long?) = MediaAsset(
        "https://cdn.example.com/v1.m4a",
        "audio/mp4",
        336,
        4,
        "a".repeat(64),
        null,
        null,
        null,
        null,
        null,
        null,
        clipStartMs = start,
        clipEndMs = end,
    )
}
