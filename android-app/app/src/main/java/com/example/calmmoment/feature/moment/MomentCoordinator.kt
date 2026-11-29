package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.ContentRepositoryFatalException
import com.example.calmmoment.data.content.ContentUpdateGateway
import com.example.calmmoment.data.content.LoadedPack
import com.example.calmmoment.data.content.PackOrigin
import com.example.calmmoment.data.content.PackRepository
import com.example.calmmoment.data.content.UpdateResult
import com.example.calmmoment.data.session.SessionStore
import com.example.calmmoment.data.daily.DailyPoolStore
import com.example.calmmoment.domain.daily.DailyPoolGenerator
import com.example.calmmoment.domain.daily.DailyPoolOpenPolicy
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionDecision
import com.example.calmmoment.domain.session.SessionGate
import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MomentCoordinator(
    private val repository: PackRepository,
    private val emergencyBundledSource: BundledContentSource,
    private val sessionStore: SessionStore,
    private val selector: ContentSelector,
    private val updater: ContentUpdateGateway,
    private val dailyPoolStore: DailyPoolStore? = null,
    private val dailyPoolOpenPolicy: DailyPoolOpenPolicy = DailyPoolOpenPolicy.Release,
) {
    var currentItem: ContentItem? = null
        private set
    private var currentPackVersion: String? = null
    private var inMemorySnapshot: SessionSnapshot? = null
    private val operationMutex = Mutex()
    private var currentDeck: DailyDeck? = null
    private var inMemoryDailySnapshot: DailyPoolSnapshot? = null
    private var currentZoneId: ZoneId = ZoneId.systemDefault()
    private var dailyPoolFirstOpenConsumed = false

    suspend fun open(now: Instant): ContentItem = operationMutex.withLock {
        openLegacyLocked(now)
    }

    suspend fun open(now: Instant, zoneId: ZoneId): DailyDeck = operationMutex.withLock {
        currentZoneId = zoneId
        val loaded = loadBestAvailable(now)
        val store = dailyPoolStore
        if (store == null || loaded.pack.dailyPool == null || loaded.pack.packId == null) {
            return@withLock legacyDeck(openLegacyLocked(now), loaded.pack.contentVersion, now, zoneId)
        }
        val installId = runCatching { store.installId() }.getOrElse { "memory-install" }
        val date = now.atZone(zoneId).toLocalDate()
        val regenerateForProcess = !dailyPoolFirstOpenConsumed &&
            dailyPoolOpenPolicy.regenerateOnFirstOpen
        dailyPoolFirstOpenConsumed = true
        val existing = if (regenerateForProcess) null else loadDailySnapshotSafely()
        val snapshot = if (existing == null || existing.localDate != date) {
            DailyPoolGenerator.generate(
                loaded.pack,
                installId,
                date,
                seedSalt = dailyPoolOpenPolicy.seedSalt,
            )
        } else {
            DailyPoolGenerator.reconcile(existing, loaded.pack, installId)
        }
        val byId = loaded.pack.items.associateBy(ContentItem::id)
        val items = snapshot.displayOrder.mapNotNull(byId::get)
        val safeSnapshot = if (items.size == snapshot.displayOrder.size) snapshot else {
            DailyPoolGenerator.generate(
                loaded.pack,
                installId,
                date,
                seedSalt = dailyPoolOpenPolicy.seedSalt,
            )
        }
        val finalItems = safeSnapshot.displayOrder.mapNotNull(byId::get)
        val deck = DailyDeck(finalItems, safeSnapshot.cursor.coerceIn(0, (finalItems.lastIndex).coerceAtLeast(0)), safeSnapshot)
        currentDeck = deck
        currentItem = finalItems.getOrNull(deck.currentIndex)
        currentPackVersion = loaded.pack.contentVersion
        saveDailySnapshotSafely(safeSnapshot)
        deck
    }

    suspend fun onPageChanged(index: Int) = operationMutex.withLock {
        val deck = currentDeck ?: return@withLock
        if (index !in deck.items.indices) return@withLock
        val snapshot = deck.snapshot.copy(cursor = index)
        currentDeck = deck.copy(currentIndex = index, snapshot = snapshot)
        currentItem = deck.items[index]
        saveDailySnapshotSafely(snapshot)
    }

    suspend fun onRoundExhausted(): DailyDeck? = operationMutex.withLock {
        val deck = currentDeck ?: return@withLock null
        val next = DailyPoolGenerator.advance(deck.snapshot.copy(cursor = deck.items.lastIndex.coerceAtLeast(0)))
        if (next == deck.snapshot) return@withLock deck
        val byId = deck.items.associateBy(ContentItem::id)
        val items = next.displayOrder.mapNotNull(byId::get)
        if (items.isEmpty()) return@withLock deck
        val updated = DailyDeck(items, next.cursor.coerceIn(items.indices), next)
        currentDeck = updated
        currentItem = items[updated.currentIndex]
        saveDailySnapshotSafely(next)
        updated
    }

    private suspend fun openLegacyLocked(now: Instant): ContentItem {
        val snapshot = loadSnapshotSafely()
        val existingItem = currentItem
        val existingVersion = currentPackVersion
        if (
            existingItem != null && existingVersion != null &&
            SessionGate.canRestore(snapshot, existingItem, existingVersion, now)
        ) {
            val restoredSnapshot = snapshot!!.copy(backgroundedAt = null)
            saveSnapshotSafely(restoredSnapshot)
            return existingItem
        }
        val loaded = loadBestAvailable(now)
        val decision = SessionGate.decide(snapshot, loaded.pack, now)
        val item = when (decision) {
            is SessionDecision.Restore ->
                loaded.pack.items.first { it.id == decision.itemId }
            is SessionDecision.SelectNew ->
                selector.select(
                    loaded.pack,
                    SUPPORTED_TEMPLATES,
                    decision.previousItemId,
                )
        }
        val selectedAt = if (decision is SessionDecision.Restore) {
            snapshot?.selectedAt ?: now
        } else {
            now
        }
        val updatedSnapshot = SessionSnapshot(
            itemId = item.id,
            packVersion = loaded.pack.contentVersion,
            selectedAt = selectedAt,
            backgroundedAt = null,
        )
        currentItem = item
        currentPackVersion = loaded.pack.contentVersion
        saveSnapshotSafely(updatedSnapshot)
        return item
    }

    suspend fun onBackgrounded(at: Instant) = operationMutex.withLock {
        val snapshot = loadSnapshotSafely() ?: return@withLock
        inMemorySnapshot = snapshot.copy(backgroundedAt = at)
        runCatching { sessionStore.markBackgrounded(at) }
    }

    suspend fun refreshInBackground(now: Instant): UpdateResult = operationMutex.withLock {
        val activeVersion = currentPackVersion ?: return UpdateResult.Rejected("not_opened")
        val result = updater.refresh(activeVersion, now)
        val store = dailyPoolStore
        if (result is UpdateResult.Activated && store != null) {
            val loaded = loadBestAvailable(now)
            val existing = loadDailySnapshotSafely()
            val policy = loaded.pack.dailyPool
            if (existing != null && policy != null && loaded.pack.packId != null) {
                val installId = runCatching { store.installId() }.getOrElse { "memory-install" }
                val reconciled = DailyPoolGenerator.reconcile(existing, loaded.pack, installId)
                val byId = loaded.pack.items.associateBy(ContentItem::id)
                val items = reconciled.displayOrder.mapNotNull(byId::get)
                if (items.isNotEmpty()) {
                    currentDeck = DailyDeck(items, reconciled.cursor.coerceIn(items.indices), reconciled)
                    currentItem = items[currentDeck!!.currentIndex]
                    currentPackVersion = loaded.pack.contentVersion
                    saveDailySnapshotSafely(reconciled)
                }
            }
        }
        result
    }

    private suspend fun loadSnapshotSafely(): SessionSnapshot? =
        runCatching { sessionStore.load() }.getOrNull() ?: inMemorySnapshot

    private suspend fun saveSnapshotSafely(snapshot: SessionSnapshot) {
        inMemorySnapshot = snapshot
        runCatching { sessionStore.save(snapshot) }
    }

    private fun loadBestAvailable(now: Instant): LoadedPack = try {
        repository.loadBestAvailable(now)
    } catch (_: ContentRepositoryFatalException) {
        LoadedPack(emergencyBundledSource.load(), PackOrigin.BUNDLED, listOf("emergency_bundled"))
    }

    private suspend fun loadDailySnapshotSafely(): DailyPoolSnapshot? =
        runCatching { dailyPoolStore?.load() }.getOrNull() ?: inMemoryDailySnapshot

    private suspend fun saveDailySnapshotSafely(snapshot: DailyPoolSnapshot) {
        inMemoryDailySnapshot = snapshot
        runCatching { dailyPoolStore?.save(snapshot) }
    }

    private fun legacyDeck(item: ContentItem, packVersion: String, now: Instant, zoneId: ZoneId): DailyDeck {
        val snapshot = DailyPoolSnapshot(
            localDate = now.atZone(zoneId).toLocalDate(),
            packId = packVersion,
            policyVersion = 0,
            targetSize = 1,
            itemIds = listOf(item.id),
            displayOrder = listOf(item.id),
            cursor = 0,
            round = 0,
        )
        return DailyDeck(listOf(item), 0, snapshot).also { currentDeck = it }
    }

    private companion object {
        val SUPPORTED_TEMPLATES = MomentTemplate.entries.toSet()
    }
}

data class DailyDeck(
    val items: List<ContentItem>,
    val currentIndex: Int,
    val snapshot: DailyPoolSnapshot,
) {
    /** Next-round items in display order, without committing the advance. */
    fun followingRoundItems(): List<ContentItem> {
        if (items.size <= 1) return emptyList()
        val next = DailyPoolGenerator.advance(snapshot.copy(cursor = items.lastIndex))
        if (next.round != snapshot.round + 1) return emptyList()
        val byId = items.associateBy(ContentItem::id)
        return next.displayOrder.mapNotNull(byId::get)
    }
}
