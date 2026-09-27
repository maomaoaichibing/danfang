package com.example.calmmoment.domain

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.TypeWeights
import com.example.calmmoment.core.model.UnsupportedItem
import com.example.calmmoment.domain.selection.RandomSelector
import com.example.calmmoment.domain.selection.RandomSource
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class RandomSelectorTest {
    private val now = Instant.parse("2026-09-27T04:00:00Z")

    @Test
    fun `chooses type before item using fifty fifty weights`() {
        val pack = pack(listOf(breathing("b1"), reflection("r1")))

        assertEquals("b1", selector(doubles = listOf(0.49)).select(pack, supported(), null).id)
        assertEquals("r1", selector(doubles = listOf(0.50)).select(pack, supported(), null).id)
    }

    @Test
    fun `uses uniform index inside selected bucket`() {
        val pack = pack(listOf(breathing("b1"), breathing("b2"), reflection("r1")))

        val selected = selector(doubles = listOf(0.1), ints = listOf(1))
            .select(pack, supported(), null)

        assertEquals("b2", selected.id)
    }

    @Test
    fun `avoids only immediate repeat when bucket has another item`() {
        val pack = pack(listOf(breathing("b1"), breathing("b2"), reflection("r1")))

        val selected = selector(doubles = listOf(0.1), ints = listOf(0))
            .select(pack, supported(), "b1")

        assertEquals("b2", selected.id)
    }

    @Test
    fun `one item bucket can repeat`() {
        val pack = pack(listOf(breathing("b1"), reflection("r1")))

        val selected = selector(doubles = listOf(0.1)).select(pack, supported(), "b1")

        assertEquals("b1", selected.id)
    }

    @Test
    fun `filters disabled unsupported and out of window items`() {
        val items = listOf(
            breathing("disabled", enabled = false),
            breathing("future", validFrom = now.plusSeconds(60)),
            UnsupportedItem("future-type", "video", true, now.minusSeconds(60), null, emptyList()),
            reflection("r1"),
        )

        val selected = selector(doubles = listOf(0.1)).select(pack(items), supported(), null)

        assertEquals("r1", selected.id)
    }

    @Test
    fun `empty positively weighted bucket falls back to available type`() {
        val pack = pack(
            listOf(breathing("disabled", enabled = false), reflection("r1")),
            TypeWeights(0.5, 0.5),
        )

        val selected = selector(doubles = listOf(0.1)).select(pack, supported(), null)

        assertEquals("r1", selected.id)
    }

    private fun selector(
        doubles: List<Double> = emptyList(),
        ints: List<Int> = emptyList(),
    ) = RandomSelector(QueueRandomSource(doubles, ints)) { now }

    private fun pack(
        items: List<ContentItem>,
        weights: TypeWeights = TypeWeights(0.5, 0.5),
    ) = ContentPack(1, "2026.09.27.1", weights, items)

    private fun breathing(
        id: String,
        enabled: Boolean = true,
        validFrom: Instant = now.minusSeconds(60),
    ) = BreathingItem(
        id,
        enabled,
        validFrom,
        null,
        emptyList(),
        "warm-paper-sage",
        4,
        6,
        "吸气",
        "呼气",
        "跟随圆圈",
    )

    private fun reflection(id: String) = ReflectionItem(
        id,
        true,
        now.minusSeconds(60),
        null,
        emptyList(),
        "warm-paper-ink",
        null,
        "现在只做一件事。",
        "感受双脚。",
        null,
    )

    private fun supported() = setOf("breathing", "reflection")
}

private class QueueRandomSource(
    doubles: List<Double>,
    ints: List<Int>,
) : RandomSource {
    private val doubles = ArrayDeque(doubles)
    private val ints = ArrayDeque(ints)

    override fun nextDouble(): Double = doubles.removeFirstOrNull() ?: 0.0

    override fun nextInt(bound: Int): Int = (ints.removeFirstOrNull() ?: 0).coerceIn(0, bound - 1)
}
