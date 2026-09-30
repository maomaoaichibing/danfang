package com.example.calmmoment.data.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import okhttp3.OkHttpClient
import org.junit.Test

class ManifestClientTest {
    @Test
    fun `pack endpoint must remain on approved content host`() {
        val client = ManifestClient(
            client = OkHttpClient(),
            manifestUrl = "https://content.example.cn/v1/manifest.json",
            allowedHosts = setOf("content.example.cn"),
        )

        val error = assertThrows(RemoteContentException::class.java) {
            client.fetchPack("https://media.example.cn/v1/packs/2026.09.29.1.json")
        }

        assertEquals("unapproved_host", error.code)
    }
}
