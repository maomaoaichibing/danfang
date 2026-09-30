package com.example.calmmoment.domain.daily

import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.DailyPoolPolicy
import com.example.calmmoment.core.model.UnsupportedItem
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Random

object DailyPoolGenerator {
    fun generate(
        pack: ContentPack,
        installId: String,
        localDate: LocalDate,
        seedSalt: String? = null,
    ): DailyPoolSnapshot {
        val policy = requireNotNull(pack.dailyPool) { "schema v3 dailyPool is required" }
        val packId = requireNotNull(pack.packId) { "schema v3 packId is required" }
        val seedParts = mutableListOf<Any>(installId, localDate, packId, policy.policyVersion)
        seedSalt?.let(seedParts::add)
        val random = randomFor(*seedParts.toTypedArray())
        val candidates = eligible(pack, localDate, policy)
        val requested = if (policy.minItems == policy.maxItems) {
            policy.minItems
        } else {
            policy.minItems + random.nextInt(policy.maxItems - policy.minItems + 1)
        }
        val target = requested.coerceAtMost(candidates.size)
        val sampled = weightedSample(candidates, target, policy, random).toMutableList()
        ensureDiversity(sampled, candidates, policy, random)
        val itemIds = sampled.map(ContentItem::id)
        val order = shuffled(itemIds, random)
        return DailyPoolSnapshot(
            localDate = localDate,
            packId = packId,
            policyVersion = policy.policyVersion,
            targetSize = itemIds.size,
            itemIds = itemIds,
            displayOrder = order,
            cursor = 0,
            round = 0,
        )
    }

    fun reconcile(existing: DailyPoolSnapshot, pack: ContentPack, installId: String): DailyPoolSnapshot {
        val policy = requireNotNull(pack.dailyPool) { "schema v3 dailyPool is required" }
        val packId = requireNotNull(pack.packId) { "schema v3 packId is required" }
        val candidates = eligible(pack, existing.localDate, policy)
        val byId = candidates.associateBy(ContentItem::id)
        val survivorOrder = existing.displayOrder.filter(byId::containsKey)
        val desiredSize = existing.targetSize.coerceAtMost(candidates.size)
        val generated = generate(pack, installId, existing.localDate)
        val fill = (generated.displayOrder + candidates.map(ContentItem::id).sorted())
            .asSequence()
            .filterNot { it in survivorOrder }
            .distinct()
            .take((desiredSize - survivorOrder.size).coerceAtLeast(0))
            .toList()
        val order = (survivorOrder + fill).take(desiredSize)
        val priorCurrent = existing.displayOrder.getOrNull(existing.cursor)
        val cursor = priorCurrent?.let(order::indexOf)?.takeIf { it >= 0 }
            ?: existing.cursor.coerceIn(0, (order.size - 1).coerceAtLeast(0))
        val itemIds = (existing.itemIds.filter(byId::containsKey) + fill).distinct().take(desiredSize)
        return existing.copy(
            packId = packId,
            policyVersion = policy.policyVersion,
            targetSize = order.size,
            itemIds = itemIds,
            displayOrder = order,
            cursor = cursor,
        )
    }

    fun advance(pool: DailyPoolSnapshot): DailyPoolSnapshot {
        if (pool.displayOrder.isEmpty()) return pool
        if (pool.cursor < pool.displayOrder.lastIndex) return pool.copy(cursor = pool.cursor + 1)
        val nextRound = pool.round + 1
        val random = randomFor(
            pool.packId,
            pool.localDate,
            pool.policyVersion.toString(),
            nextRound,
            "round",
        )
        val order = shuffled(pool.itemIds, random).toMutableList()
        if (order.size > 1 && order.first() == pool.displayOrder.last()) {
            val swapIndex = 1 + random.nextInt(order.lastIndex)
            val first = order[0]
            order[0] = order[swapIndex]
            order[swapIndex] = first
        }
        return pool.copy(displayOrder = order, cursor = 0, round = nextRound)
    }

    private fun eligible(pack: ContentPack, date: LocalDate, policy: DailyPoolPolicy): List<ContentItem> {
        val instant = date.atTime(12, 0).toInstant(ZoneOffset.UTC)
        return pack.items.filter { item ->
            item !is UnsupportedItem &&
                item.enabled && item.randomSafe &&
                !item.validFrom.isAfter(instant) &&
                (item.validUntil == null || item.validUntil!!.isAfter(instant)) &&
                (policy.formatWeights[item.format] ?: 0.0) > 0.0
        }
    }

    private fun weightedSample(
        candidates: List<ContentItem>,
        count: Int,
        policy: DailyPoolPolicy,
        random: Random,
    ): List<ContentItem> {
        val remaining = candidates.sortedBy(ContentItem::id).toMutableList()
        val result = mutableListOf<ContentItem>()
        repeat(count) {
            val remainingPerFormat = remaining.groupingBy(ContentItem::format).eachCount()
            fun itemWeight(item: ContentItem): Double =
                (policy.formatWeights[item.format] ?: 0.0) / (remainingPerFormat[item.format] ?: 1)
            val total = remaining.sumOf(::itemWeight)
            if (total <= 0.0) return@repeat
            var point = random.nextDouble() * total
            var selectedIndex = remaining.lastIndex
            for ((index, item) in remaining.withIndex()) {
                point -= itemWeight(item)
                if (point < 0.0) {
                    selectedIndex = index
                    break
                }
            }
            result += remaining.removeAt(selectedIndex)
        }
        return result
    }

    private fun ensureDiversity(
        selected: MutableList<ContentItem>,
        candidates: List<ContentItem>,
        policy: DailyPoolPolicy,
        random: Random,
    ) {
        if (!policy.avoidSingleFormat || selected.size < 2 || selected.map { it.format }.distinct().size > 1) return
        val firstFormat = selected.first().format
        val alternatives = candidates.filter {
            it.format != firstFormat && it !in selected && (policy.formatWeights[it.format] ?: 0.0) > 0.0
        }.sortedBy(ContentItem::id)
        if (alternatives.isNotEmpty()) selected[selected.lastIndex] = alternatives[random.nextInt(alternatives.size)]
    }

    private fun shuffled(values: List<String>, random: Random): List<String> {
        val result = values.toMutableList()
        for (index in result.lastIndex downTo 1) {
            val other = random.nextInt(index + 1)
            val value = result[index]
            result[index] = result[other]
            result[other] = value
        }
        return result
    }

    private fun randomFor(vararg parts: Any): Random {
        val seedText = parts.joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(seedText.toByteArray(StandardCharsets.UTF_8))
        return Random(ByteBuffer.wrap(digest, 0, Long.SIZE_BYTES).long)
    }
}
