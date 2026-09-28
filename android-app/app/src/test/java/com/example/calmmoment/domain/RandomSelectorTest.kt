package com.example.calmmoment.domain

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.MethodWeights
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.TypeWeights
import com.example.calmmoment.core.model.UnsupportedItem
import com.example.calmmoment.domain.selection.RandomSelector
import com.example.calmmoment.domain.selection.RandomSource
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class RandomSelectorTest {
    private val now = Instant.parse("2026-09-28T04:00:00Z")

    @Test
    fun `chooses method at exact cumulative weight boundaries`() {
        val pack = pack(
            listOf(breathing("b1"), guided("r1", ContentMethod.COGNITIVE_CALIBRATION)),
            weights(ContentMethod.BREATHING to 0.25, ContentMethod.COGNITIVE_CALIBRATION to 0.75),
        )

        assertEquals("b1", selector(doubles = listOf(0.249999)).select(pack, supported(), null).id)
        assertEquals("r1", selector(doubles = listOf(0.25)).select(pack, supported(), null).id)
    }

    @Test
    fun `uses uniform index inside the selected method`() {
        val pack = pack(
            listOf(
                guided("r1", ContentMethod.COGNITIVE_CALIBRATION),
                guided("r2", ContentMethod.COGNITIVE_CALIBRATION),
                breathing("b1"),
            ),
            weights(ContentMethod.BREATHING to 0.2, ContentMethod.COGNITIVE_CALIBRATION to 0.8),
        )

        val selected = selector(doubles = listOf(0.5), ints = listOf(1))
            .select(pack, supported(), null)

        assertEquals("r2", selected.id)
    }

    @Test
    fun `excludes previous item globally before grouping`() {
        val pack = pack(
            listOf(breathing("b1"), guided("r1", ContentMethod.COGNITIVE_CALIBRATION)),
            weights(ContentMethod.BREATHING to 0.9, ContentMethod.COGNITIVE_CALIBRATION to 0.1),
        )

        val selected = selector(doubles = listOf(0.0)).select(pack, supported(), "b1")

        assertEquals("r1", selected.id)
    }

    @Test
    fun `single global item can repeat`() {
        val pack = pack(
            listOf(breathing("b1")),
            weights(ContentMethod.BREATHING to 1.0),
        )

        val selected = selector(doubles = listOf(0.0)).select(pack, supported(), "b1")

        assertEquals("b1", selected.id)
    }

    @Test
    fun `renormalizes weights after empty buckets are removed`() {
        val pack = pack(
            listOf(
                breathing("disabled", enabled = false),
                guided("r1", ContentMethod.COGNITIVE_CALIBRATION),
            ),
            weights(ContentMethod.BREATHING to 0.9, ContentMethod.COGNITIVE_CALIBRATION to 0.1),
        )

        val selected = selector(doubles = listOf(0.99)).select(pack, supported(), null)

        assertEquals("r1", selected.id)
    }

    @Test
    fun `filters unsafe disabled future expired and unsupported template items`() {
        val items = listOf(
            breathing("unsafe", randomSafe = false),
            breathing("disabled", enabled = false),
            breathing("future", validFrom = now.plusSeconds(60)),
            breathing("expired", validUntil = now.minusSeconds(1)),
            UnsupportedItem("remote", "remote_script", true, now.minusSeconds(60), null, emptyList()),
            guided("wisdom", ContentMethod.EASTERN_THOUGHT, template = MomentTemplate.WISDOM),
            guided("r1", ContentMethod.COGNITIVE_CALIBRATION),
        )
        val pack = pack(
            items,
            weights(
                ContentMethod.BREATHING to 0.4,
                ContentMethod.COGNITIVE_CALIBRATION to 0.3,
                ContentMethod.EASTERN_THOUGHT to 0.3,
            ),
        )

        val selected = selector(doubles = listOf(0.0)).select(
            pack,
            setOf(MomentTemplate.BREATH_ORB, MomentTemplate.REFLECTION),
            null,
        )

        assertEquals("r1", selected.id)
    }

    private fun selector(
        doubles: List<Double> = emptyList(),
        ints: List<Int> = emptyList(),
    ) = RandomSelector(QueueRandomSource(doubles, ints)) { now }

    private fun pack(items: List<ContentItem>, methodWeights: MethodWeights) = ContentPack(
        schemaVersion = 2,
        contentVersion = "2026.09.28.1",
        typeWeights = TypeWeights(methodWeights[ContentMethod.BREATHING], 0.0),
        items = items,
        methodWeights = methodWeights,
    )

    private fun weights(vararg entries: Pair<ContentMethod, Double>) = MethodWeights(
        ContentMethod.entries.associateWith { 0.0 } + entries.toMap(),
    )

    private fun breathing(
        id: String,
        enabled: Boolean = true,
        randomSafe: Boolean = true,
        validFrom: Instant = now.minusSeconds(60),
        validUntil: Instant? = null,
    ) = BreathingItem(
        id = id,
        enabled = enabled,
        validFrom = validFrom,
        validUntil = validUntil,
        tags = listOf("tension"),
        paletteId = "warm-paper-sage",
        inhaleSeconds = 4,
        exhaleSeconds = 6,
        inhaleText = "吸气",
        exhaleText = "呼气",
        supportText = "不舒服时停下。",
        randomSafe = randomSafe,
    )

    private fun guided(
        id: String,
        method: ContentMethod,
        template: MomentTemplate = MomentTemplate.REFLECTION,
    ) = GuidedItem(
        id = id,
        enabled = true,
        validFrom = now.minusSeconds(60),
        validUntil = null,
        tags = listOf("rumination"),
        paletteId = "warm-paper-ink",
        conceptMark = null,
        mainText = "现在只做一件事。",
        groundingText = "感受双脚。",
        source = null,
        method = method,
        template = template,
    )

    private fun supported() = MomentTemplate.entries.toSet()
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
