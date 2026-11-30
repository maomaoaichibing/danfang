package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.TypeWeights
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.ContentRepositoryFatalException
import com.example.calmmoment.data.content.ContentUpdateGateway
import com.example.calmmoment.data.content.LoadedPack
import com.example.calmmoment.data.content.PackOrigin
import com.example.calmmoment.data.content.PackRepository
import com.example.calmmoment.data.content.UpdateResult
import com.example.calmmoment.data.session.SessionStore
import com.example.calmmoment.data.daily.DailyPoolStore
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import com.example.calmmoment.domain.daily.DailyPoolGenerator
import com.example.calmmoment.domain.daily.DailyPoolOpenPolicy
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MomentCoordinatorTest {
    private val now = Instant.parse("2026-09-27T04:00:00Z")
    private val pack = pack("2026.09.27.1", listOf(reflection("r1"), reflection("r2")))

    @Test
    fun `immediately returns bundled content and persists selection`() = runTest {
        val store = MemorySessionStore()
        val selector = RecordingSelector()
        val coordinator = coordinator(store = store, selector = selector)

        val item = coordinator.open(now)

        assertEquals("r1", item.id)
        assertEquals("r1", store.snapshot?.itemId)
        assertEquals(pack.contentVersion, store.snapshot?.packVersion)
        assertEquals(MomentTemplate.entries.toSet(), selector.supportedTemplates)
    }

    @Test
    fun `valid session restores exact item without selecting`() = runTest {
        val store = MemorySessionStore(snapshot(backgroundedAt = now.minusSeconds(599), itemId = "r2"))
        val selector = RecordingSelector()
        val coordinator = coordinator(store = store, selector = selector)

        val item = coordinator.open(now)

        assertEquals("r2", item.id)
        assertNull(selector.previousItemId)
    }

    @Test
    fun `ten minute return selects new and passes previous id`() = runTest {
        val store = MemorySessionStore(snapshot(backgroundedAt = now.minusSeconds(600), itemId = "r2"))
        val selector = RecordingSelector()
        val coordinator = coordinator(store = store, selector = selector)

        val item = coordinator.open(now)

        assertEquals("r1", item.id)
        assertEquals("r2", selector.previousItemId)
    }

    @Test
    fun `missing restored item after pack change selects safely`() = runTest {
        val store = MemorySessionStore(snapshot(itemId = "removed"))
        val coordinator = coordinator(store = store)

        val item = coordinator.open(now)

        assertEquals("r1", item.id)
        assertEquals("r1", store.snapshot?.itemId)
    }

    @Test
    fun `background timestamp is persisted for current session`() = runTest {
        val store = MemorySessionStore()
        val coordinator = coordinator(store = store)
        coordinator.open(now)

        coordinator.onBackgrounded(now.plusSeconds(30))

        assertEquals(now.plusSeconds(30), store.snapshot?.backgroundedAt)
    }

    @Test
    fun `successful update never replaces current item`() = runTest {
        val updater = FakeUpdater(UpdateResult.Activated("2026.09.27.2"))
        val coordinator = coordinator(updater = updater)
        val opened = coordinator.open(now)

        val result = coordinator.refreshInBackground(now.plusSeconds(1))

        assertEquals(UpdateResult.Activated("2026.09.27.2"), result)
        assertEquals(opened, coordinator.currentItem)
    }

    @Test
    fun `activated pack waits until ten minute boundary before replacing current item`() = runTest {
        val oldPack = pack("2026.09.27.1", listOf(reflection("old")))
        val newPack = pack("2026.09.27.2", listOf(reflection("new")))
        val repository = SwitchingRepository(LoadedPack(oldPack, PackOrigin.ACTIVE, emptyList()))
        val store = MemorySessionStore()
        val coordinator = MomentCoordinator(
            repository = repository,
            emergencyBundledSource = BundledContentSource { packBytes() },
            sessionStore = store,
            selector = RecordingSelector(),
            updater = FakeUpdater(UpdateResult.NoChange),
        )
        val original = coordinator.open(now)
        repository.loadedPack = LoadedPack(newPack, PackOrigin.ACTIVE, emptyList())

        coordinator.onBackgrounded(now.plusSeconds(2))
        val shortReturn = coordinator.open(now.plusSeconds(3))

        assertEquals(original, shortReturn)
        assertEquals(oldPack.contentVersion, store.snapshot?.packVersion)

        coordinator.onBackgrounded(now.plusSeconds(4))
        val meaningfulReturn = coordinator.open(now.plusSeconds(604))

        assertEquals("new", meaningfulReturn.id)
        assertEquals(newPack.contentVersion, store.snapshot?.packVersion)
    }

    @Test
    fun `session persistence failure degrades to in memory session`() = runTest {
        val coordinator = MomentCoordinator(
            repository = FixedRepository(LoadedPack(pack, PackOrigin.BUNDLED, emptyList())),
            emergencyBundledSource = BundledContentSource { packBytes() },
            sessionStore = FailingSessionStore(),
            selector = RecordingSelector(),
            updater = FakeUpdater(UpdateResult.NoChange),
        )

        val original = coordinator.open(now)
        coordinator.onBackgrounded(now.plusSeconds(30))
        val restored = coordinator.open(now.plusSeconds(31))

        assertEquals(original, restored)
    }

    @Test
    fun `failed update leaves current item unchanged`() = runTest {
        val updater = FakeUpdater(UpdateResult.Rejected("timeout"))
        val coordinator = coordinator(updater = updater)
        val opened = coordinator.open(now)

        val result = coordinator.refreshInBackground(now.plusSeconds(1))

        assertEquals(UpdateResult.Rejected("timeout"), result)
        assertEquals(opened, coordinator.currentItem)
    }

    @Test
    fun `repository fatal condition still uses emergency bundled pack`() = runTest {
        val repository = object : PackRepository {
            override fun loadBestAvailable(now: Instant): LoadedPack {
                throw ContentRepositoryFatalException(listOf("active:invalid", "bundled:invalid"))
            }
        }
        val coordinator = coordinator(repository = repository)

        val item = coordinator.open(now)

        assertNotNull(item)
        assertEquals("r1", item.id)
    }

    @Test
    fun `v3 same local day restores pool and page while next local day rebuilds`() = runTest {
        val daily = MemoryDailyPoolStore("install-stable")
        val v3 = v3Pack()
        val coordinator = dailyCoordinator(v3, daily)
        val openedAt = Instant.parse("2026-09-29T04:00:00Z")

        val first = coordinator.open(openedAt, ZoneId.of("Asia/Shanghai"))
        coordinator.onPageChanged(first.items.lastIndex)
        val restored = coordinator.open(openedAt.plusSeconds(60), ZoneId.of("Asia/Shanghai"))
        assertEquals(first.snapshot.itemIds, restored.snapshot.itemIds)
        assertEquals(first.items.lastIndex, restored.currentIndex)

        val next = coordinator.open(openedAt.plusSeconds(24 * 60 * 60), ZoneId.of("Asia/Shanghai"))
        assertEquals(LocalDate.of(2026, 9, 30), next.snapshot.localDate)
        assertEquals(0, next.currentIndex)
    }

    @Test
    fun `debug policy regenerates only first open in one coordinator process`() = runTest {
        val v3 = v3Pack()
        val openedAt = Instant.parse("2026-09-29T04:00:00Z")
        val zone = ZoneId.of("Asia/Shanghai")
        val date = openedAt.atZone(zone).toLocalDate()
        val stored = DailyPoolGenerator.generate(v3, "debug-install", date).copy(cursor = 2)
        val daily = MemoryDailyPoolStore("debug-install").also { it.value = stored }
        val coordinator = dailyCoordinator(
            v3,
            daily,
            DailyPoolOpenPolicy.debug("process-a"),
        )

        val first = coordinator.open(openedAt, zone)
        assertEquals(0, first.currentIndex)
        assertNotEquals(stored, first.snapshot)
        coordinator.onPageChanged(first.items.lastIndex)

        val resumed = coordinator.open(openedAt.plusSeconds(60), zone)

        assertEquals(first.snapshot.itemIds, resumed.snapshot.itemIds)
        assertEquals(first.items.lastIndex, resumed.currentIndex)
    }

    @Test
    fun `supplied timezone controls date without background advancing`() = runTest {
        val daily = MemoryDailyPoolStore("zone-install")
        val coordinator = dailyCoordinator(v3Pack(), daily)
        val edge = Instant.parse("2026-09-29T23:30:00Z")
        val utc = coordinator.open(edge, ZoneId.of("UTC"))
        coordinator.onBackgrounded(edge.plusSeconds(5))
        val shanghai = coordinator.open(edge.plusSeconds(10), ZoneId.of("Asia/Shanghai"))

        assertEquals(LocalDate.of(2026, 9, 29), utc.snapshot.localDate)
        assertEquals(LocalDate.of(2026, 9, 30), shanghai.snapshot.localDate)
        assertEquals(0, shanghai.currentIndex)
    }

    @Test
    fun `exhausting the visible deck advances to a persisted reshuffled round`() = runTest {
        val daily = MemoryDailyPoolStore("round-install")
        val coordinator = dailyCoordinator(v3Pack(), daily)
        val first = coordinator.open(Instant.parse("2026-09-29T04:00:00Z"), ZoneId.of("Asia/Shanghai"))
        coordinator.onPageChanged(first.items.lastIndex)

        val next = requireNotNull(coordinator.onRoundExhausted())

        assertEquals(first.snapshot.round + 1, next.snapshot.round)
        assertEquals(0, next.currentIndex)
        assertEquals(next.snapshot, daily.value)
        if (next.items.size > 1) assertEquals(false, first.items.last().id == next.items.first().id)
    }


    @Test
    fun `following round items preview the deterministic reshuffle without a status page`() = runTest {
        val daily = MemoryDailyPoolStore("preview-install")
        val coordinator = dailyCoordinator(v3Pack(), daily)
        val first = coordinator.open(Instant.parse("2026-09-29T04:00:00Z"), ZoneId.of("Asia/Shanghai"))
        assumeTrue(first.items.size > 1)
        val following = first.followingRoundItems()
        val expected = DailyPoolGenerator.advance(first.snapshot.copy(cursor = first.items.lastIndex))
        assertEquals(first.snapshot.round + 1, expected.round)
        assertEquals(expected.displayOrder, following.map { it.id })
        assertEquals(false, following.first().id == first.items.last().id)
        assertEquals(first.items.map { it.id }.toSet(), following.map { it.id }.toSet())
    }

    @Test
    fun `exhausting mid-deck still commits the next round`() = runTest {
        val daily = MemoryDailyPoolStore("mid-exhaust-install")
        val coordinator = dailyCoordinator(v3Pack(), daily)
        val first = coordinator.open(Instant.parse("2026-09-29T04:00:00Z"), ZoneId.of("Asia/Shanghai"))
        assumeTrue(first.items.size > 1)
        coordinator.onPageChanged(0)
        val next = requireNotNull(coordinator.onRoundExhausted())
        assertEquals(first.snapshot.round + 1, next.snapshot.round)
        assertEquals(0, next.currentIndex)
        if (next.items.size > 1) assertEquals(false, first.items.last().id == next.items.first().id)
    }

    private fun dailyCoordinator(
        pack: ContentPack,
        store: MemoryDailyPoolStore,
        openPolicy: DailyPoolOpenPolicy = DailyPoolOpenPolicy.Release,
    ) = MomentCoordinator(
        repository = FixedRepository(LoadedPack(pack, PackOrigin.ACTIVE, emptyList())),
        emergencyBundledSource = BundledContentSource { packBytes() },
        sessionStore = MemorySessionStore(),
        selector = RecordingSelector(),
        updater = FakeUpdater(UpdateResult.NoChange),
        dailyPoolStore = store,
        dailyPoolOpenPolicy = openPolicy,
    )

    private fun v3Pack(): ContentPack = com.example.calmmoment.core.model.ContentDecoder.decodePack(
        generateSequence(java.io.File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { java.io.File(it, "contracts/fixtures/pack.v3.json") }
            .first { it.isFile }
            .readBytes(),
    )

    private fun coordinator(
        store: MemorySessionStore = MemorySessionStore(),
        selector: RecordingSelector = RecordingSelector(),
        updater: FakeUpdater = FakeUpdater(UpdateResult.NoChange),
        repository: PackRepository = FixedRepository(LoadedPack(pack, PackOrigin.BUNDLED, emptyList())),
    ) = MomentCoordinator(
        repository = repository,
        emergencyBundledSource = BundledContentSource { packBytes() },
        sessionStore = store,
        selector = selector,
        updater = updater,
    )

    private fun snapshot(
        itemId: String = "r1",
        backgroundedAt: Instant? = now.minusSeconds(60),
    ) = SessionSnapshot(itemId, pack.contentVersion, now.minusSeconds(3_600), backgroundedAt)

    private fun pack(version: String, items: List<ContentItem>) =
        ContentPack(1, version, TypeWeights(0.0, 1.0), items)

    private fun reflection(id: String) = ReflectionItem(
        id,
        true,
        now.minusSeconds(7_200),
        null,
        emptyList(),
        "warm-paper-ink",
        null,
        "只看这一刻。",
        "感受双脚。",
        null,
    )

    private fun packBytes(): ByteArray = """
        {
          "schemaVersion":1,
          "contentVersion":"2026.09.27.1",
          "selectionPolicy":{"typeWeights":{"breathing":0.0,"reflection":1.0}},
          "items":[
            {
              "id":"r1","type":"reflection","enabled":true,
              "validFrom":"2026-09-01T00:00:00Z","validUntil":null,"tags":[],
              "presentation":{"paletteId":"warm-paper-ink"},
              "payload":{"conceptMark":null,"mainText":"只看这一刻。","groundingText":"感受双脚。"}
            }
          ]
        }
    """.trimIndent().encodeToByteArray()
}

private class MemoryDailyPoolStore(private val id: String) : DailyPoolStore {
    var value: DailyPoolSnapshot? = null
    override suspend fun installId(): String = id
    override suspend fun load(): DailyPoolSnapshot? = value
    override suspend fun save(snapshot: DailyPoolSnapshot) { value = snapshot }
}

private class FixedRepository(private val loadedPack: LoadedPack) : PackRepository {
    override fun loadBestAvailable(now: Instant): LoadedPack = loadedPack
}

private class SwitchingRepository(var loadedPack: LoadedPack) : PackRepository {
    override fun loadBestAvailable(now: Instant): LoadedPack = loadedPack
}

private class RecordingSelector : ContentSelector {
    var previousItemId: String? = null
    var supportedTemplates: Set<MomentTemplate>? = null

    override fun select(
        pack: ContentPack,
        supportedTemplates: Set<MomentTemplate>,
        previousItemId: String?,
    ): ContentItem {
        this.previousItemId = previousItemId
        this.supportedTemplates = supportedTemplates
        return pack.items.first { it.id != previousItemId }
    }
}

private class MemorySessionStore(
    var snapshot: SessionSnapshot? = null,
) : SessionStore {
    override suspend fun load(): SessionSnapshot? = snapshot
    override suspend fun save(snapshot: SessionSnapshot) {
        this.snapshot = snapshot
    }
    override suspend fun markBackgrounded(at: Instant) {
        snapshot = snapshot?.copy(backgroundedAt = at)
    }
}

private class FakeUpdater(
    private val result: UpdateResult,
) : ContentUpdateGateway {
    override fun refresh(activeVersion: String, now: Instant): UpdateResult = result
}

private class FailingSessionStore : SessionStore {
    override suspend fun load(): SessionSnapshot? = error("read failed")
    override suspend fun save(snapshot: SessionSnapshot) = error("write failed")
    override suspend fun markBackgrounded(at: Instant) = error("write failed")
}
