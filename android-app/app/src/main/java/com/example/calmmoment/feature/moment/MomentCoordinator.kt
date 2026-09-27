package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.ContentItem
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

    suspend fun open(now: Instant): ContentItem {
        val loaded = try {
            repository.loadBestAvailable(now)
        } catch (_: ContentRepositoryFatalException) {
            LoadedPack(emergencyBundledSource.load(), PackOrigin.BUNDLED, listOf("emergency_bundled"))
        }
        val snapshot = sessionStore.load()
        val decision = SessionGate.decide(snapshot, loaded.pack, now)
        val item = when (decision) {
            is SessionDecision.Restore ->
                loaded.pack.items.first { it.id == decision.itemId }
            is SessionDecision.SelectNew ->
                selector.select(
                    loaded.pack,
                    SUPPORTED_TYPES,
                    decision.previousItemId,
                )
        }
        val selectedAt = if (decision is SessionDecision.Restore) {
            snapshot?.selectedAt ?: now
        } else {
            now
        }
        sessionStore.save(
            SessionSnapshot(
                itemId = item.id,
                packVersion = loaded.pack.contentVersion,
                selectedAt = selectedAt,
                backgroundedAt = null,
            ),
        )
        currentItem = item
        currentPackVersion = loaded.pack.contentVersion
        return item
    }

    suspend fun onBackgrounded(at: Instant) {
        sessionStore.markBackgrounded(at)
    }

    fun refreshInBackground(now: Instant): UpdateResult {
        val activeVersion = currentPackVersion ?: return UpdateResult.Rejected("not_opened")
        return updater.refresh(activeVersion, now)
    }

    private companion object {
        val SUPPORTED_TYPES = setOf("breathing", "reflection")
    }
}
