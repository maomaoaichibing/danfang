package com.example.calmmoment.domain.selection

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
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
        supportedTypes: Set<String>,
        previousItemId: String?,
    ): ContentItem {
        val now = nowProvider()
        val eligible = pack.items.filter { item ->
            item !is UnsupportedItem && item.type in supportedTypes && item.enabled &&
                !item.validFrom.isAfter(now) &&
                (item.validUntil == null || item.validUntil!!.isAfter(now))
        }
        val breathing = eligible.filter { it.type == "breathing" }
        val reflection = eligible.filter { it.type == "reflection" }
        if (breathing.isEmpty() && reflection.isEmpty()) throw NoEligibleContentException()

        val breathingWeight = if (breathing.isEmpty()) 0.0 else pack.typeWeights.breathing
        val reflectionWeight = if (reflection.isEmpty()) 0.0 else pack.typeWeights.reflection
        val totalWeight = breathingWeight + reflectionWeight
        val bucket = when {
            breathing.isEmpty() -> reflection
            reflection.isEmpty() -> breathing
            totalWeight <= 0.0 -> if (random.nextDouble() < 0.5) breathing else reflection
            random.nextDouble() * totalWeight < breathingWeight -> breathing
            else -> reflection
        }
        val withoutImmediateRepeat =
            if (bucket.size > 1) bucket.filterNot { it.id == previousItemId } else bucket
        return withoutImmediateRepeat[random.nextInt(withoutImmediateRepeat.size)]
    }
}

private object SystemRandomSource : RandomSource {
    override fun nextDouble(): Double = Random.nextDouble()
    override fun nextInt(bound: Int): Int = Random.nextInt(bound)
}
