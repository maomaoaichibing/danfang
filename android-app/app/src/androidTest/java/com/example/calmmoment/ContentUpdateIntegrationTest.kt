package com.example.calmmoment

import androidx.test.platform.app.InstrumentationRegistry
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.CachedPackStore
import com.example.calmmoment.data.content.ContentRepository
import com.example.calmmoment.data.content.ContentUpdater
import com.example.calmmoment.data.content.ManifestClient
import com.example.calmmoment.data.content.UpdateResult
import com.example.calmmoment.data.session.SessionStore
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionSnapshot
import com.example.calmmoment.feature.moment.MomentCoordinator
import java.security.MessageDigest
import java.time.Instant
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentUpdateIntegrationTest {
    @Test
    fun localServiceActivatesVerifiedPackOnlyForNextMeaningfulOpen() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val baseUrl = InstrumentationRegistry.getArguments().getString("localContentBaseUrl")
            ?: "http://10.0.2.2:18088"
        val context = instrumentation.targetContext
        val cacheDirectory = context.cacheDir.resolve("content-integration-${System.nanoTime()}")
        try {
            val store = CachedPackStore(cacheDirectory.toPath())
            val oldBundled = BundledContentSource { oldPackBytes() }
            val allowedDebugMediaHosts = setOf(baseUrl.toHttpUrl().host)
            val repository = ContentRepository(
                store,
                oldBundled,
                appVersion = 3,
                allowedCleartextMediaHosts = allowedDebugMediaHosts,
            )
            val manifestClient = ManifestClient(
                client = OkHttpClient(),
                manifestUrl = "$baseUrl/v1/manifest.json",
                allowedHosts = setOf(baseUrl.toHttpUrl().host),
                allowCleartextForTests = true,
            )
            val updater = ContentUpdater(
                manifestClient,
                store,
                appVersion = 3,
                allowedCleartextMediaHosts = allowedDebugMediaHosts,
            )
            val sessions = MemorySessionStore()
            val coordinator = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = oldBundled,
                sessionStore = sessions,
                selector = FirstEligibleSelector,
                updater = updater,
            )
            val now = Instant.parse("2026-09-29T08:00:00Z")
            val original = coordinator.open(now)
            assertEquals("old-reflection", original.id)

            val manifest = manifestClient.fetch().manifest
            val downloaded = manifestClient.fetchPack(manifest.packUrl)
            val decoded = ContentDecoder.decodePack(downloaded)
            assertEquals("2026.09.29.1", manifest.contentVersion)
            assertEquals(3, manifest.minAppVersion)
            assertEquals(4, decoded.items.size)
            assertEquals(manifest.sha256, sha256(downloaded))

            assertEquals(
                UpdateResult.Activated("2026.09.29.1"),
                coordinator.refreshInBackground(now.plusSeconds(1)),
            )
            assertEquals(original, coordinator.currentItem)
            assertEquals(4, ContentDecoder.decodePack(store.loadActive()!!).items.size)

            coordinator.onBackgrounded(now.plusSeconds(2))
            val shortReturn = coordinator.open(now.plusSeconds(3))
            assertEquals(original, shortReturn)

            coordinator.onBackgrounded(now.plusSeconds(4))
            val next = coordinator.open(now.plusSeconds(604))

            assertNotEquals(original.id, next.id)
            assertTrue(decoded.items.any { it.id == next.id })
        } finally {
            cacheDirectory.deleteRecursively()
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun oldPackBytes() = """
        {
          "schemaVersion": 1,
          "contentVersion": "2026.09.26.0",
          "selectionPolicy": {"typeWeights": {"breathing": 0.0, "reflection": 1.0}},
          "items": [{
            "id": "old-reflection",
            "type": "reflection",
            "enabled": true,
            "validFrom": "2026-09-01T00:00:00Z",
            "validUntil": null,
            "tags": [],
            "presentation": {"paletteId": "warm-paper-ink"},
            "payload": {
              "conceptMark": null,
              "mainText": "先停在这里。",
              "groundingText": "感受双脚。"
            }
          }]
        }
    """.trimIndent().encodeToByteArray()
}

private object FirstEligibleSelector : ContentSelector {
    override fun select(
        pack: ContentPack,
        supportedTemplates: Set<MomentTemplate>,
        previousItemId: String?,
    ): ContentItem = pack.items.first { it.template in supportedTemplates && it.enabled }
}

private class MemorySessionStore : SessionStore {
    private var snapshot: SessionSnapshot? = null

    override suspend fun load(): SessionSnapshot? = snapshot

    override suspend fun save(snapshot: SessionSnapshot) {
        this.snapshot = snapshot
    }

    override suspend fun markBackgrounded(at: Instant) {
        snapshot = snapshot?.copy(backgroundedAt = at)
    }
}
