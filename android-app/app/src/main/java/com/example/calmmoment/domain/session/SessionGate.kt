package com.example.calmmoment.domain.session

import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.UnsupportedItem
import java.time.Duration
import java.time.Instant

data class SessionSnapshot(
    val itemId: String,
    val packVersion: String,
    val selectedAt: Instant,
    val backgroundedAt: Instant?,
)

sealed interface SessionDecision {
    data class Restore(val itemId: String) : SessionDecision
    data class SelectNew(val previousItemId: String?) : SessionDecision
}

object SessionGate {
    private val sessionThreshold: Duration = Duration.ofMinutes(10)
    private val futureTolerance: Duration = Duration.ofMinutes(5)

    fun decide(
        snapshot: SessionSnapshot?,
        activePack: ContentPack,
        now: Instant,
    ): SessionDecision {
        if (snapshot == null) return SessionDecision.SelectNew(null)
        val restored = activePack.items.firstOrNull { item ->
            item.id == snapshot.itemId
        } ?: return SessionDecision.SelectNew(snapshot.itemId)
        return if (canRestore(snapshot, restored, activePack.contentVersion, now)) {
            SessionDecision.Restore(restored.id)
        } else {
            SessionDecision.SelectNew(snapshot.itemId)
        }
    }

    fun canRestore(
        snapshot: SessionSnapshot?,
        item: ContentItem,
        packVersion: String,
        now: Instant,
    ): Boolean {
        if (snapshot == null || !timestampsArePlausible(snapshot, now)) return false
        if (snapshot.itemId != item.id || snapshot.packVersion != packVersion) return false
        if (item is UnsupportedItem || !item.enabled || item.validFrom.isAfter(now)) return false
        if (item.validUntil != null && !item.validUntil!!.isAfter(now)) return false
        val backgroundedAt = snapshot.backgroundedAt ?: return true
        return Duration.between(backgroundedAt, now) < sessionThreshold
    }

    private fun timestampsArePlausible(snapshot: SessionSnapshot, now: Instant): Boolean {
        val futureLimit = now.plus(futureTolerance)
        if (snapshot.selectedAt.toEpochMilli() < 0 || snapshot.selectedAt.isAfter(futureLimit)) return false
        val backgroundedAt = snapshot.backgroundedAt ?: return true
        if (backgroundedAt.toEpochMilli() < 0 || backgroundedAt.isAfter(futureLimit)) return false
        return !backgroundedAt.isBefore(snapshot.selectedAt)
    }
}
