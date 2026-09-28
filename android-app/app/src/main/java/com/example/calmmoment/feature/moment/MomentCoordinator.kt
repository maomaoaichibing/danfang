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
import com.example.calmmoment.domain.selection.ContentSelector
import com.example.calmmoment.domain.session.SessionDecision
import com.example.calmmoment.domain.session.SessionGate
import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MomentCoordinator(
    private val repository: PackRepository,
    private val emergencyBundledSource: BundledContentSource,
    private val sessionStore: SessionStore,
    private val selector: ContentSelector,
    private val updater: ContentUpdateGateway,
) {
    var currentItem: ContentItem? = null
        private set
    private var currentPackVersion: String? = null
    private var inMemorySnapshot: SessionSnapshot? = null
    private val operationMutex = Mutex()

    suspend fun open(now: Instant): ContentItem = operationMutex.withLock {
        val snapshot = loadSnapshotSafely()
        val existingItem = currentItem
        val existingVersion = currentPackVersion
        if (
            existingItem != null && existingVersion != null &&
            SessionGate.canRestore(snapshot, existingItem, existingVersion, now)
        ) {
            val restoredSnapshot = snapshot!!.copy(backgroundedAt = null)
            saveSnapshotSafely(restoredSnapshot)
            return@withLock existingItem
        }
        val loaded = try {
            repository.loadBestAvailable(now)
        } catch (_: ContentRepositoryFatalException) {
            LoadedPack(emergencyBundledSource.load(), PackOrigin.BUNDLED, listOf("emergency_bundled"))
        }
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
        updater.refresh(activeVersion, now)
    }

    private suspend fun loadSnapshotSafely(): SessionSnapshot? =
        runCatching { sessionStore.load() }.getOrNull() ?: inMemorySnapshot

    private suspend fun saveSnapshotSafely(snapshot: SessionSnapshot) {
        inMemorySnapshot = snapshot
        runCatching { sessionStore.save(snapshot) }
    }

    private companion object {
        val SUPPORTED_TEMPLATES = MomentTemplate.entries.toSet()
    }
}
