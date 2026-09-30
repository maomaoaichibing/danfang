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
import com.example.calmmoment.data.daily.DailyPoolStore
import com.example.calmmoment.data.session.SessionStore
import com.example.calmmoment.domain.daily.DailyPoolOpenPolicy
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionSnapshot
import com.example.calmmoment.feature.moment.MomentCoordinator
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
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
            val allowedDebugMediaHosts = setOf(baseUrl.toHttpUrl().host)
            val manifestClient = ManifestClient(
                client = OkHttpClient(),
                manifestUrl = "$baseUrl/v1/manifest.json",
                allowedHosts = setOf(baseUrl.toHttpUrl().host),
                allowCleartextForTests = true,
            )
            val manifest = manifestClient.fetch().manifest
            val downloaded = manifestClient.fetchPack(manifest.packUrl)
            val decoded = ContentDecoder.decodePack(downloaded)
            val oldVersion = "2026.09.28.98"
            val oldPackId = "${decoded.packId}-previous"
            val oldPackBytes = downloaded.decodeToString()
                .replaceFirst(manifest.contentVersion, oldVersion)
                .replaceFirst(requireNotNull(decoded.packId), oldPackId)
                .encodeToByteArray()
            val store = CachedPackStore(cacheDirectory.toPath())
            val oldBundled = BundledContentSource { oldPackBytes }
            val repository = ContentRepository(
                store,
                oldBundled,
                appVersion = 3,
                allowedCleartextMediaHosts = allowedDebugMediaHosts,
                allowedMediaHosts = allowedDebugMediaHosts,
            )
            val updater = ContentUpdater(
                manifestClient,
                store,
                appVersion = 3,
                allowedCleartextMediaHosts = allowedDebugMediaHosts,
                allowedMediaHosts = allowedDebugMediaHosts,
            )
            val sessions = MemorySessionStore()
            val daily = MemoryDailyPoolStore("integration-install")
            val coordinator = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = oldBundled,
                sessionStore = sessions,
                selector = FirstEligibleSelector,
                updater = updater,
                dailyPoolStore = daily,
                dailyPoolOpenPolicy = DailyPoolOpenPolicy.debug("integration-process-a"),
            )
            val now = Instant.parse("2026-09-29T08:00:00Z")
            val zone = ZoneId.of("Asia/Shanghai")
            val first = coordinator.open(now, zone)
            assertTrue(first.items.size in 3..7)
            val sameProcessRestart = coordinator.open(now.plusSeconds(1), zone)
            assertEquals(first.snapshot, sameProcessRestart.snapshot)

            assertEquals("2026.09.29.1", manifest.contentVersion)
            assertEquals(3, manifest.minAppVersion)
            assertTrue(decoded.items.size >= 7)
            assertEquals(4, decoded.items.map { it.format }.distinct().size)
            assertEquals(manifest.sha256, sha256(downloaded))

            assertEquals(
                UpdateResult.Activated("2026.09.29.1"),
                coordinator.refreshInBackground(now.plusSeconds(2)),
            )
            assertTrue(ContentDecoder.decodePack(store.loadActive()!!).items.size >= 7)
            val reconciled = requireNotNull(daily.value)
            assertEquals(first.snapshot.displayOrder, reconciled.displayOrder)

            val nextProcessStore = MemoryDailyPoolStore("integration-install").also {
                it.value = reconciled.copy(cursor = reconciled.displayOrder.lastIndex)
            }
            val nextProcess = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = oldBundled,
                sessionStore = MemorySessionStore(),
                selector = FirstEligibleSelector,
                updater = updater,
                dailyPoolStore = nextProcessStore,
                dailyPoolOpenPolicy = DailyPoolOpenPolicy.debug("integration-process-b"),
            )
            val regenerated = nextProcess.open(now.plusSeconds(3), zone)
            assertEquals(0, regenerated.currentIndex)
            assertNotEquals(reconciled.copy(cursor = reconciled.displayOrder.lastIndex), regenerated.snapshot)
        } finally {
            cacheDirectory.deleteRecursively()
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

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

private class MemoryDailyPoolStore(private val id: String) : DailyPoolStore {
    var value: DailyPoolSnapshot? = null

    override suspend fun installId(): String = id

    override suspend fun load(): DailyPoolSnapshot? = value

    override suspend fun save(snapshot: DailyPoolSnapshot) {
        value = snapshot
    }
}
