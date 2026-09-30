package com.example.calmmoment.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProductionContentConfigTest {
    @Test
    fun `production config rejects cleartext manifest`() {
        assertThrows(IllegalArgumentException::class.java) {
            ProductionContentConfig.parse(
                "http://content.example.cn/v1/manifest.json",
                setOf("content.example.cn"),
                setOf("media.example.cn"),
            )
        }
    }

    @Test
    fun `production config requires separate nonempty normalized host sets`() {
        assertThrows(IllegalArgumentException::class.java) {
            ProductionContentConfig.parse(
                "https://content.example.cn/v1/manifest.json",
                emptySet(),
                setOf("media.example.cn"),
            )
        }
        val config = ProductionContentConfig.parse(
            "https://content.example.cn/v1/manifest.json",
            setOf("CONTENT.EXAMPLE.CN"),
            setOf("MEDIA.EXAMPLE.CN"),
        )

        assertEquals(setOf("content.example.cn"), config.contentHosts)
        assertEquals(setOf("media.example.cn"), config.mediaHosts)
    }

    @Test
    fun `manifest host must be present in content host allowlist`() {
        assertThrows(IllegalArgumentException::class.java) {
            ProductionContentConfig.parse(
                "https://content.example.cn/v1/manifest.json",
                setOf("other.example.cn"),
                setOf("media.example.cn"),
            )
        }
    }
}
