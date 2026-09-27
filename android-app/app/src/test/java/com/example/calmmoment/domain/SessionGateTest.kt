package com.example.calmmoment.domain

import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.TypeWeights
import com.example.calmmoment.domain.session.SessionDecision
import com.example.calmmoment.domain.session.SessionGate
import com.example.calmmoment.domain.session.SessionSnapshot
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionGateTest {
    private val now = Instant.parse("2026-09-27T04:00:00Z")
    private val pack = ContentPack(
        1,
        "2026.09.27.1",
        TypeWeights(0.0, 1.0),
        listOf(
            ReflectionItem(
                "r1",
                true,
                now.minusSeconds(3_600),
                null,
                emptyList(),
                "warm-paper-ink",
                null,
                "只看这一刻。",
                "感受双脚。",
                null,
            ),
        ),
    )

    @Test
    fun `cold launch selects new`() {
        assertEquals(SessionDecision.SelectNew(null), SessionGate.decide(null, pack, now))
    }

    @Test
    fun `nine minutes fifty nine seconds restores`() {
        val snapshot = snapshot(backgroundedAt = now.minusSeconds(599))

        assertEquals(SessionDecision.Restore("r1"), SessionGate.decide(snapshot, pack, now))
    }

    @Test
    fun `ten minutes selects new`() {
        val snapshot = snapshot(backgroundedAt = now.minusSeconds(600))

        assertEquals(SessionDecision.SelectNew("r1"), SessionGate.decide(snapshot, pack, now))
    }

    @Test
    fun `process restoration without background timestamp restores`() {
        assertEquals(
            SessionDecision.Restore("r1"),
            SessionGate.decide(snapshot(backgroundedAt = null), pack, now),
        )
    }

    @Test
    fun `negative epoch timestamp selects safely`() {
        val snapshot = snapshot(selectedAt = Instant.ofEpochMilli(-1), backgroundedAt = null)

        assertEquals(SessionDecision.SelectNew("r1"), SessionGate.decide(snapshot, pack, now))
    }

    @Test
    fun `implausibly future timestamp selects safely`() {
        val snapshot = snapshot(backgroundedAt = now.plusSeconds(301))

        assertEquals(SessionDecision.SelectNew("r1"), SessionGate.decide(snapshot, pack, now))
    }

    @Test
    fun `missing item after pack change selects safely`() {
        val snapshot = snapshot(itemId = "removed")

        assertEquals(SessionDecision.SelectNew("removed"), SessionGate.decide(snapshot, pack, now))
    }

    @Test
    fun `pack version mismatch selects safely`() {
        val snapshot = snapshot(packVersion = "2026.09.27.0")

        assertEquals(SessionDecision.SelectNew("r1"), SessionGate.decide(snapshot, pack, now))
    }

    private fun snapshot(
        itemId: String = "r1",
        packVersion: String = pack.contentVersion,
        selectedAt: Instant = now.minusSeconds(3_600),
        backgroundedAt: Instant? = now.minusSeconds(60),
    ) = SessionSnapshot(itemId, packVersion, selectedAt, backgroundedAt)
}
