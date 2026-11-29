import Foundation

public enum DailyPoolGenerator {
    public static func generate(pack: ContentPack, installId: String, localDate: LocalDate, seedSalt: String? = nil) -> DailyPoolSnapshot {
        guard let policy = pack.dailyPool, let packId = pack.packId else {
            preconditionFailure("schema v3 or v4 dailyPool and packId are required")
        }
        var parts = [installId, localDate.description, packId, String(policy.policyVersion)]
        if let seedSalt { parts.append(seedSalt) }
        var random = JavaRandom.seeded(by: parts)
        let candidates = eligible(pack, localDate, policy)
        let requested = policy.minItems == policy.maxItems ? policy.minItems : policy.minItems + random.nextInt(bound: policy.maxItems - policy.minItems + 1)
        let target = min(requested, selectableCapacity(candidates, policy))
        var sampled = weightedSample(candidates, target, policy, &random)
        ensureDiversity(&sampled, candidates, policy, &random)
        let itemIds = sampled.map(\.id)
        let order = shuffled(itemIds, &random)
        return DailyPoolSnapshot(
            localDate: localDate,
            contentVersion: pack.contentVersion,
            packId: packId,
            policyVersion: policy.policyVersion,
            targetSize: itemIds.count,
            itemIds: itemIds,
            displayOrder: order,
            cursor: 0,
            round: 0
        )
    }

    public static func reconcile(existing: DailyPoolSnapshot, pack: ContentPack, installId: String) -> DailyPoolSnapshot {
        guard let policy = pack.dailyPool, let packId = pack.packId else {
            preconditionFailure("schema v3 or v4 dailyPool and packId are required")
        }
        if !(policy.minItems...policy.maxItems).contains(existing.targetSize) || existing.policyVersion != policy.policyVersion {
            return generate(pack: pack, installId: installId, localDate: existing.localDate)
        }
        let candidates = eligible(pack, existing.localDate, policy)
        let byId = Dictionary(uniqueKeysWithValues: candidates.map { ($0.id, $0) })
        let survivorOrder = applyCaps(existing.displayOrder.filter { byId[$0] != nil }, byId, policy)
        let desiredSize = min(existing.targetSize, selectableCapacity(candidates, policy))
        let generated = generate(pack: pack, installId: installId, localDate: existing.localDate)
        var counts: [ContentFormat: Int] = [:]
        for id in survivorOrder {
            guard let item = byId[id] else { continue }
            counts[item.format, default: 0] += 1
        }
        var fill: [String] = []
        let fillSource = distinctPreservingOrder(generated.displayOrder + candidates.map(\.id).sorted())
        for id in fillSource {
            if fill.count >= max(0, desiredSize - survivorOrder.count) { break }
            if survivorOrder.contains(id) { continue }
            guard let item = byId[id], canAdd(item.format, counts, policy) else { continue }
            fill.append(id)
            counts[item.format, default: 0] += 1
        }
        let order = Array((survivorOrder + fill).prefix(desiredSize))
        let priorCurrent = existing.displayOrder.indices.contains(existing.cursor) ? existing.displayOrder[existing.cursor] : nil
        let cursor: Int
        if let priorCurrent, let index = order.firstIndex(of: priorCurrent) {
            cursor = index
        } else {
            cursor = min(max(existing.cursor, 0), max(order.count - 1, 0))
        }
        let itemIds = Array(distinctPreservingOrder(existing.itemIds.filter { byId[$0] != nil } + fill).prefix(desiredSize))
        return DailyPoolSnapshot(
            localDate: existing.localDate,
            contentVersion: pack.contentVersion,
            packId: packId,
            policyVersion: policy.policyVersion,
            targetSize: order.count,
            itemIds: Array(itemIds),
            displayOrder: order,
            cursor: cursor,
            round: existing.round
        )
    }

    public static func advance(_ pool: DailyPoolSnapshot) -> DailyPoolSnapshot {
        guard !pool.displayOrder.isEmpty else { return pool }
        if pool.cursor < pool.displayOrder.count - 1 {
            var next = pool
            next.cursor += 1
            return next
        }
        let nextRound = pool.round + 1
        var random = JavaRandom.seeded(by: [pool.packId, pool.localDate.description, String(pool.policyVersion), String(nextRound), "round"])
        var order = shuffled(pool.itemIds, &random)
        if order.count > 1, order.first == pool.displayOrder.last {
            let swapIndex = 1 + random.nextInt(bound: order.count - 1)
            order.swapAt(0, swapIndex)
        }
        var next = pool
        next.displayOrder = order
        next.cursor = 0
        next.round = nextRound
        return next
    }

    private static func eligible(_ pack: ContentPack, _ date: LocalDate, _ policy: DailyPoolPolicy) -> [ContentItem] {
        let instant = date.eligibilityInstant
        return pack.items.filter { item in
            !item.isUnsupported && item.enabled && item.randomSafe && item.validFrom <= instant && (item.validUntil.map { $0 > instant } ?? true) && (policy.formatWeights[item.format] ?? 0) > 0
        }
    }

    private static func weightedSample(_ candidates: [ContentItem], _ count: Int, _ policy: DailyPoolPolicy, _ random: inout JavaRandom) -> [ContentItem] {
        var remaining = candidates.sorted { $0.id < $1.id }
        var result: [ContentItem] = []
        for _ in 0..<count {
            let selectedCounts = Dictionary(grouping: result, by: \.format).mapValues(\.count)
            let selectable = remaining.filter { canAdd($0.format, selectedCounts, policy) }
            let remainingPerFormat = Dictionary(grouping: selectable, by: \.format).mapValues(\.count)
            func itemWeight(_ item: ContentItem) -> Double {
                (policy.formatWeights[item.format] ?? 0) / Double(remainingPerFormat[item.format] ?? 1)
            }
            let total = selectable.reduce(0.0) { $0 + itemWeight($1) }
            if selectable.isEmpty || total <= 0 { continue }
            var point = random.nextDouble() * total
            var selected = selectable[selectable.count - 1]
            for item in selectable {
                point -= itemWeight(item)
                if point < 0 {
                    selected = item
                    break
                }
            }
            result.append(selected)
            remaining.removeAll { $0.id == selected.id }
        }
        return result
    }

    private static func ensureDiversity(_ selected: inout [ContentItem], _ candidates: [ContentItem], _ policy: DailyPoolPolicy, _ random: inout JavaRandom) {
        guard policy.avoidSingleFormat, selected.count >= 2, Set(selected.map(\.format)).count == 1 else { return }
        let firstFormat = selected[0].format
        let counts = Dictionary(grouping: selected.dropLast(), by: \.format).mapValues(\.count)
        let selectedIds = Set(selected.map(\.id))
        let alternatives = candidates.filter { item in
            item.format != firstFormat && !selectedIds.contains(item.id) && (policy.formatWeights[item.format] ?? 0) > 0 && canAdd(item.format, counts, policy)
        }.sorted { $0.id < $1.id }
        if !alternatives.isEmpty {
            selected[selected.count - 1] = alternatives[random.nextInt(bound: alternatives.count)]
        }
    }

    private static func selectableCapacity(_ candidates: [ContentItem], _ policy: DailyPoolPolicy) -> Int {
        Dictionary(grouping: candidates, by: \.format).reduce(0) { partial, entry in
            partial + min(entry.value.count, policy.maxPerFormat[entry.key] ?? entry.value.count)
        }
    }

    private static func applyCaps(_ ids: [String], _ byId: [String: ContentItem], _ policy: DailyPoolPolicy) -> [String] {
        var counts: [ContentFormat: Int] = [:]
        var result: [String] = []
        var seen: Set<String> = []
        for id in ids where seen.insert(id).inserted {
            guard let item = byId[id], canAdd(item.format, counts, policy) else { continue }
            counts[item.format, default: 0] += 1
            result.append(id)
        }
        return result
    }

    private static func canAdd(_ format: ContentFormat, _ counts: [ContentFormat: Int], _ policy: DailyPoolPolicy) -> Bool {
        (counts[format] ?? 0) < (policy.maxPerFormat[format] ?? Int.max)
    }

    private static func shuffled(_ values: [String], _ random: inout JavaRandom) -> [String] {
        var result = values
        guard result.count > 1 else { return result }
        for index in stride(from: result.count - 1, through: 1, by: -1) {
            let other = random.nextInt(bound: index + 1)
            result.swapAt(index, other)
        }
        return result
    }
}

private func distinctPreservingOrder(_ values: [String]) -> [String] {
    var seen: Set<String> = []
    return values.filter { seen.insert($0).inserted }
}


extension DailyDeck {
    /// Items of the next daily round, in display order, without committing the advance.
    /// Used so the last item can be followed by the next round's first item instead of a status page.
    public var followingRoundItems: [ContentItem] {
        guard items.count > 1 else { return [] }
        var peek = snapshot
        peek.cursor = max(peek.displayOrder.count - 1, 0)
        let next = DailyPoolGenerator.advance(peek)
        guard next.round == snapshot.round + 1 else { return [] }
        let byId = Dictionary(uniqueKeysWithValues: items.map { ($0.id, $0) })
        return next.displayOrder.compactMap { byId[$0] }
    }
}
