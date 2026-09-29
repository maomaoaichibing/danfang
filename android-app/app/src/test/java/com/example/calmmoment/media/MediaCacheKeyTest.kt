package com.example.calmmoment.media

import com.example.calmmoment.core.model.MediaAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCacheKeyTest {
    @Test
    fun `cache key is stable lowercase sha256 bound to digest and url`() {
        val first = MediaCacheKey.forAsset(asset())
        assertEquals(first, MediaCacheKey.forAsset(asset()))
        assertTrue(Regex("^[0-9a-f]{64}$").matches(first))
        assertNotEquals(first, MediaCacheKey.forAsset(asset().copy(mediaUrl = "https://cdn.example.com/v2.mp4")))
        assertNotEquals(first, MediaCacheKey.forAsset(asset().copy(sha256 = "b".repeat(64))))
    }

    private fun asset() = MediaAsset(
        "https://cdn.example.com/v1.mp4", "video/mp4", 4, 4,
        "a".repeat(64), null, null, 100, 100, null, null,
    )
}
