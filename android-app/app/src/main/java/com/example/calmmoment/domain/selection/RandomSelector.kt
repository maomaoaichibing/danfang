package com.example.calmmoment.domain.selection

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.UnsupportedItem
import java.time.Instant
import kotlin.random.Random

class NoEligibleContentException : IllegalStateException("No eligible supported content")

class RandomSelector(
    private val random: RandomSource = SystemRandomSource,
    private val nowProvider: () -> Instant = Instant::now,
) : ContentSelector {
    override fun select(
        pack: ContentPack,
        supportedTemplates: Set<MomentTemplate>,
        previousItemId: String?,
    ): ContentItem {
        val now = nowProvider()
        val eligible = pack.items.filter { item ->
            item !is UnsupportedItem && item.template in supportedTemplates && item.randomSafe && item.enabled &&
                !item.validFrom.isAfter(now) &&
                (item.validUntil == null || item.validUntil!!.isAfter(now))
        }
        if (eligible.isEmpty()) throw NoEligibleContentException()
        val withoutImmediateRepeat = if (eligible.size > 1) {
            eligible.filterNot { it.id == previousItemId }
        } else {
            eligible
        }
        val grouped = withoutImmediateRepeat.groupBy(ContentItem::method)
        val weightedBuckets = pack.methodWeights.values.entries.mapNotNull { (method, weight) ->
            grouped[method]?.takeIf { bucket -> bucket.isNotEmpty() && weight > 0.0 }
                ?.let { bucket -> WeightedBucket(weight, bucket) }
        }
        val totalWeight = weightedBuckets.sumOf(WeightedBucket::weight)
        if (totalWeight <= 0.0) throw NoEligibleContentException()

        val target = random.nextDouble() * totalWeight
        var cumulative = 0.0
        val selectedBucket = weightedBuckets.firstOrNull { bucket ->
            cumulative += bucket.weight
            target < cumulative
        }?.items ?: weightedBuckets.last().items
        return selectedBucket[random.nextInt(selectedBucket.size)]
    }

    private data class WeightedBucket(
        val weight: Double,
        val items: List<ContentItem>,
    )
}

private object SystemRandomSource : RandomSource {
    override fun nextDouble(): Double = Random.nextDouble()
    override fun nextInt(bound: Int): Int = Random.nextInt(bound)
}
