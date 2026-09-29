package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.TypeWeights
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.ContentUpdateGateway
import com.example.calmmoment.data.content.LoadedPack
import com.example.calmmoment.data.content.PackOrigin
import com.example.calmmoment.data.content.PackRepository
import com.example.calmmoment.data.content.UpdateResult
import com.example.calmmoment.data.session.SessionStore
import com.example.calmmoment.data.daily.DailyPoolStore
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionSnapshot
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import java.time.Instant
import java.time.ZoneId
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MomentViewModelTest {
    private val now = Instant.parse("2026-09-27T04:00:00Z")

    @Test
    fun `background event waits for first open and keeps callback timestamp`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val store = BlockingSessionStore()
            val viewModel = viewModel(store, CountingUpdater(), dispatcher, nowProvider = {
                if (store.timeReads++ == 0) now else now.plusSeconds(30)
            })
            runCurrent()

            viewModel.onBackgrounded()
            runCurrent()
            store.allowLoad.complete(Unit)
            advanceUntilIdle()

            assertEquals(now.plusSeconds(30), store.snapshot?.backgroundedAt)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `concurrent refresh requests share one in flight update`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val updater = CountingUpdater()
            val viewModel = viewModel(MemoryStore(), updater, dispatcher, nowProvider = { now })
            advanceUntilIdle()
            updater.calls = 0

            viewModel.refreshInBackground()
            viewModel.refreshInBackground()
            advanceUntilIdle()

            assertEquals(1, updater.calls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `app background pauses shared media without advancing content`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val media = RecordingMediaController()
            val viewModel = viewModel(MemoryStore(), CountingUpdater(), dispatcher, { now }, media)
            advanceUntilIdle()
            val before = viewModel.uiState.value

            viewModel.onAppBackgrounded()
            advanceUntilIdle()

            assertEquals(1, media.detachCalls)
            assertEquals(before, viewModel.uiState.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `activated daily pack immediately removes a withdrawn visible item`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val observedAt = Instant.parse("2026-09-29T04:00:00Z")
        Dispatchers.setMain(dispatcher)
        try {
            val original = ContentDecoder.decodePack(
                generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
                    .map { File(it, "contracts/fixtures/pack.v3.json") }
                    .first { it.isFile }
                    .readBytes(),
            )
            val repository = object : PackRepository {
                var pack = original
                override fun loadBestAvailable(now: Instant) = LoadedPack(pack, PackOrigin.ACTIVE, emptyList())
            }
            val updater = object : ContentUpdateGateway {
                var replacement: ContentPack? = null
                override fun refresh(activeVersion: String, now: Instant): UpdateResult {
                    replacement?.let { repository.pack = it } ?: return UpdateResult.NoChange
                    return UpdateResult.Activated(requireNotNull(replacement).contentVersion)
                }
            }
            val dailyStore = object : DailyPoolStore {
                var value: DailyPoolSnapshot? = null
                override suspend fun installId() = "view-model-install"
                override suspend fun load() = value
                override suspend fun save(snapshot: DailyPoolSnapshot) { value = snapshot }
            }
            val coordinator = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = BundledContentSource { error("not needed") },
                sessionStore = MemoryStore(),
                selector = object : ContentSelector {
                    override fun select(pack: ContentPack, supportedTemplates: Set<MomentTemplate>, previousItemId: String?) = pack.items.first()
                },
                updater = updater,
                dailyPoolStore = dailyStore,
            )
            val viewModel = MomentViewModel(coordinator, { observedAt }, dispatcher, { ZoneId.of("UTC") })
            advanceUntilIdle()
            val withdrawnId = (viewModel.uiState.value as MomentUiState.Ready).deck.items.first().id
            updater.replacement = original.copy(
                contentVersion = "2026.09.29.2",
                packId = "replacement-pack",
                items = original.items.filterNot { it.id == withdrawnId },
            )

            viewModel.refreshInBackground()
            advanceUntilIdle()

            val refreshed = (viewModel.uiState.value as MomentUiState.Ready).deck
            assertEquals(false, refreshed.items.any { it.id == withdrawnId })
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun viewModel(
        store: SessionStore,
        updater: CountingUpdater,
        dispatcher: CoroutineDispatcher,
        nowProvider: () -> Instant,
        mediaController: MediaPlaybackController? = null,
    ): MomentViewModel {
        val pack = ContentPack(
            schemaVersion = 1,
            contentVersion = "2026.09.27.1",
            typeWeights = TypeWeights(0.0, 1.0),
            items = listOf(reflection()),
        )
        val coordinator = MomentCoordinator(
            repository = object : PackRepository {
                override fun loadBestAvailable(now: Instant) =
                    LoadedPack(pack, PackOrigin.BUNDLED, emptyList())
            },
            emergencyBundledSource = BundledContentSource { error("not needed") },
            sessionStore = store,
            selector = object : ContentSelector {
                override fun select(
                    pack: ContentPack,
                    supportedTemplates: Set<MomentTemplate>,
                    previousItemId: String?,
                ): ContentItem = pack.items.first()
            },
            updater = updater,
        )
        return MomentViewModel(coordinator, nowProvider, dispatcher, mediaController = mediaController)
    }

    private fun reflection() = ReflectionItem(
        id = "r1",
        enabled = true,
        validFrom = now.minusSeconds(60),
        validUntil = null,
        tags = emptyList(),
        paletteId = "warm-paper-ink",
        conceptMark = null,
        mainText = "只看这一刻。",
        groundingText = "感受双脚。",
        source = null,
    )
}

private class RecordingMediaController : MediaPlaybackController {
    override val state: StateFlow<MediaPlaybackState> = MutableStateFlow(MediaPlaybackState())
    var detachCalls = 0
    override fun prepare(item: com.example.calmmoment.core.model.MediaItem) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun retry() = Unit
    override fun detach() { detachCalls += 1 }
    override fun release() = Unit
}

private class BlockingSessionStore : SessionStore {
    val allowLoad = CompletableDeferred<Unit>()
    var snapshot: SessionSnapshot? = null
    var timeReads = 0

    override suspend fun load(): SessionSnapshot? {
        allowLoad.await()
        return snapshot
    }

    override suspend fun save(snapshot: SessionSnapshot) {
        this.snapshot = snapshot
    }

    override suspend fun markBackgrounded(at: Instant) {
        snapshot = snapshot?.copy(backgroundedAt = at)
    }
}

private class MemoryStore : SessionStore {
    private var snapshot: SessionSnapshot? = null
    override suspend fun load(): SessionSnapshot? = snapshot
    override suspend fun save(snapshot: SessionSnapshot) {
        this.snapshot = snapshot
    }
    override suspend fun markBackgrounded(at: Instant) {
        snapshot = snapshot?.copy(backgroundedAt = at)
    }
}

private class CountingUpdater : ContentUpdateGateway {
    var calls = 0
    override fun refresh(activeVersion: String, now: Instant): UpdateResult {
        calls += 1
        return UpdateResult.NoChange
    }
}
