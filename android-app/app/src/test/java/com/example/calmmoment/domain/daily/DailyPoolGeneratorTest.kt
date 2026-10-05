package com.example.calmmoment.domain.daily

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.DailyPoolPolicy
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.ExperienceItem
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyPoolGeneratorTest {
    private val date = LocalDate.of(2026, 9, 29)
    private val base = ContentDecoder.decodePack(contractFile("fixtures/pack.v3.json").readBytes())
    private val v4 = ContentDecoder.decodePack(contractFile("fixtures/pack.v4.json").readBytes())

    @Test
    fun `v4 experience weight participates but cap keeps at most one experience`() {
        val text = base.items.single { it.format == ContentFormat.TEXT }
        val pack = v4.copy(items = v4.items + List(12) { clone(text, "v4-text-$it") })

        repeat(200) { seed ->
            val pool = DailyPoolGenerator.generate(pack, "v4-cap-$seed", date)
            val selected = pool.itemIds.map { id -> pack.items.single { it.id == id } }
            assertTrue(selected.count { it.format == ContentFormat.EXPERIENCE } <= 1)
        }
    }

    @Test
    fun `zero experience weight excludes experience and v3 keeps four historical keys`() {
        val text = base.items.single { it.format == ContentFormat.TEXT }
        val pack = v4.copy(
            items = v4.items + List(12) { clone(text, "zero-text-$it") },
            dailyPool = requireNotNull(v4.dailyPool).copy(
                formatWeights = requireNotNull(v4.dailyPool).formatWeights +
                    (ContentFormat.EXPERIENCE to 0.0),
            ),
        )
        val selected = DailyPoolGenerator.generate(pack, "zero-experience", date)
            .itemIds
            .map { id -> pack.items.single { it.id == id } }

        assertTrue(selected.none { it.format == ContentFormat.EXPERIENCE })
        assertEquals(
            setOf(ContentFormat.BREATHING, ContentFormat.TEXT, ContentFormat.VIDEO, ContentFormat.AUDIO),
            base.dailyPool?.formatWeights?.keys,
        )
    }

    @Test
    fun `same input is stable while install or date changes selection`() {
        val pack = expandedPack(20)
        val first = DailyPoolGenerator.generate(pack, "install-a", date)
        assertEquals(first, DailyPoolGenerator.generate(pack, "install-a", date))
        assertNotEquals(first.itemIds, DailyPoolGenerator.generate(pack, "install-b", date).itemIds)
        assertNotEquals(first.itemIds, DailyPoolGenerator.generate(pack, "install-a", date.plusDays(1)).itemIds)
    }

    @Test
    fun `release seed is stable while debug process nonce changes selection`() {
        val pack = expandedPack(20)
        val releaseA = DailyPoolGenerator.generate(pack, "install-a", date)
        val releaseB = DailyPoolGenerator.generate(pack, "install-a", date)
        val debugProcessA = DailyPoolGenerator.generate(pack, "install-a", date, seedSalt = "process-a")
        val debugProcessB = DailyPoolGenerator.generate(pack, "install-a", date, seedSalt = "process-b")

        assertEquals(releaseA, releaseB)
        assertNotEquals(debugProcessA.itemIds, debugProcessB.itemIds)
    }

    @Test
    fun `target is inclusive three to seven and shortage never duplicates`() {
        repeat(500) { seed ->
            val pool = DailyPoolGenerator.generate(expandedPack(16), "install-$seed", date.plusDays(seed.toLong()))
            assertTrue(pool.targetSize in 3..7)
            assertEquals(pool.itemIds.size, pool.itemIds.distinct().size)
            assertEquals(pool.itemIds.toSet(), pool.displayOrder.toSet())
        }
        val short = DailyPoolGenerator.generate(base.copy(items = base.items.take(2)), "short", date)
        assertEquals(2, short.targetSize)
        assertEquals(2, short.itemIds.distinct().size)
    }

    @Test
    fun `weights normalize exclude zero and preserve diversity when supply allows`() {
        val pack = expandedPack(20).copy(
            dailyPool = requireNotNull(base.dailyPool).copy(
                formatWeights = mapOf(
                    ContentFormat.BREATHING to 250.0,
                    ContentFormat.TEXT to 450.0,
                    ContentFormat.VIDEO to 0.0,
                    ContentFormat.AUDIO to 150.0,
                ),
            ),
        )
        repeat(100) { seed ->
            val pool = DailyPoolGenerator.generate(pack, "weighted-$seed", date)
            val selected = pool.itemIds.map { id -> pack.items.single { it.id == id } }
            assertTrue(selected.none { it.format == ContentFormat.VIDEO })
            assertTrue(selected.map { it.format }.distinct().size >= 2)
        }
    }

    @Test
    fun `per format cap limits breathing to one even under dominant breathing weight`() {
        val pack = expandedPack(24).copy(
            dailyPool = requireNotNull(base.dailyPool).copy(
                minItems = 7,
                maxItems = 7,
                formatWeights = mapOf(
                    ContentFormat.BREATHING to 1_000_000.0,
                    ContentFormat.TEXT to 1.0,
                    ContentFormat.VIDEO to 0.0,
                    ContentFormat.AUDIO to 1.0,
                ),
            ),
        )

        repeat(100) { seed ->
            val pool = DailyPoolGenerator.generate(pack, "breathing-cap-$seed", date)
            val selected = pool.itemIds.map { id -> pack.items.single { it.id == id } }
            assertTrue(selected.count { it.format == ContentFormat.BREATHING } <= 1)
            assertEquals(7, pool.targetSize)
        }
    }

    @Test
    fun `format weights are not multiplied by the number of items in a format`() {
        val text = base.items.single { it.format == ContentFormat.TEXT }
        val audio = base.items.single { it.format == ContentFormat.AUDIO }
        val pack = base.copy(
            items = List(100) { clone(text, "text-$it") } + clone(audio, "audio-only"),
            dailyPool = requireNotNull(base.dailyPool).copy(
                minItems = 1,
                maxItems = 1,
                avoidSingleFormat = false,
                formatWeights = ContentFormat.entries.associateWith { format ->
                    if (format == ContentFormat.TEXT || format == ContentFormat.AUDIO) 1.0 else 0.0
                },
            ),
        )
        val audioSelections = (0 until 1_000).count { seed ->
            DailyPoolGenerator.generate(pack, "balance-$seed", date).itemIds.single() == "audio-only"
        }

        assertTrue("expected format-level probability, got $audioSelections audio picks", audioSelections in 400..600)
    }

    @Test
    fun `single format supply is an allowed fallback`() {
        val onlyText = expandedPack(10).copy(items = expandedPack(10).items.filter { it.format == ContentFormat.TEXT })
        val pool = DailyPoolGenerator.generate(onlyText, "one-format", date)
        assertTrue(pool.itemIds.isNotEmpty())
        assertTrue(pool.itemIds.all { id -> onlyText.items.single { it.id == id }.format == ContentFormat.TEXT })
    }

    @Test
    fun `advance exhausts order before deterministic reshuffle without boundary repeat`() {
        val initial = DailyPoolGenerator.generate(expandedPack(16), "advance", date)
        var current = initial
        repeat(initial.displayOrder.lastIndex) {
            val before = current
            current = DailyPoolGenerator.advance(current)
            assertEquals(before.round, current.round)
            assertEquals(before.cursor + 1, current.cursor)
            assertEquals(before.displayOrder, current.displayOrder)
        }
        val previousLast = current.displayOrder[current.cursor]
        val next = DailyPoolGenerator.advance(current)
        assertEquals(initial.round + 1, next.round)
        assertEquals(0, next.cursor)
        if (next.displayOrder.size > 1) assertNotEquals(previousLast, next.displayOrder.first())
        assertEquals(initial.itemIds.toSet(), next.displayOrder.toSet())
    }

    @Test
    fun `same day reconcile preserves valid order removes disabled and fills only vacancies`() {
        val pack = expandedPack(16)
        val existing = DailyPoolGenerator.generate(pack, "reconcile", date)
        val removed = existing.displayOrder[existing.displayOrder.lastIndex / 2]
        val changed = pack.copy(
            packId = "replacement-pack",
            items = pack.items.map { item -> if (item.id == removed) disabled(item) else item } + clone(pack.items.first(), "new-item"),
        )
        val reconciled = DailyPoolGenerator.reconcile(existing, changed, "reconcile")
        val survivors = existing.displayOrder.filterNot { it == removed }

        assertEquals(existing.targetSize, reconciled.targetSize)
        assertTrue(removed !in reconciled.itemIds)
        assertEquals(survivors, reconciled.displayOrder.filter { it in survivors })
        assertEquals(reconciled.itemIds.size, reconciled.itemIds.distinct().size)

        val unchanged = DailyPoolGenerator.reconcile(existing, pack.copy(packId = "new-pack-id"), "reconcile")
        assertEquals(existing.itemIds, unchanged.itemIds)
        assertEquals(existing.displayOrder, unchanged.displayOrder)
    }

    @Test
    fun `reconcile replaces a legacy one item pool with the current three to seven range`() {
        val pack = expandedPack(20)
        val generated = DailyPoolGenerator.generate(pack, "legacy-pool", date)
        val legacy = generated.copy(
            policyVersion = 1,
            targetSize = 1,
            itemIds = listOf(generated.itemIds.first()),
            displayOrder = listOf(generated.displayOrder.first()),
            cursor = 0,
        )

        val reconciled = DailyPoolGenerator.reconcile(legacy, pack, "legacy-pool")

        assertTrue(reconciled.targetSize in 3..7)
        assertEquals(reconciled.targetSize, reconciled.itemIds.size)
        assertTrue(
            reconciled.itemIds
                .map { id -> pack.items.single { it.id == id } }
                .count { it.format == ContentFormat.BREATHING } <= 1,
        )
    }

    private fun expandedPack(count: Int): ContentPack {
        val items = List(count) { index -> clone(base.items[index % base.items.size], "item-${index.toString().padStart(2, '0')}") }
        return base.copy(items = items)
    }

    private fun clone(item: ContentItem, id: String): ContentItem = when (item) {
        is BreathingItem -> item.copy(id = id)
        is GuidedItem -> item.copy(id = id)
        is MediaItem -> item.copy(id = id)
        is ExperienceItem -> item.copy(id = id)
        else -> error("unsupported test item")
    }

    private fun disabled(item: ContentItem): ContentItem = when (item) {
        is BreathingItem -> item.copy(enabled = false)
        is GuidedItem -> item.copy(enabled = false)
        is MediaItem -> item.copy(enabled = false)
        is ExperienceItem -> item.copy(enabled = false)
        else -> error("unsupported test item")
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
