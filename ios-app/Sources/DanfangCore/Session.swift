import Foundation

public struct SessionSnapshot: Equatable, Sendable {
    public var itemId: String
    public var packVersion: String
    public var selectedAt: Date
    public var backgroundedAt: Date?

    public init(itemId: String, packVersion: String, selectedAt: Date, backgroundedAt: Date?) {
        self.itemId = itemId
        self.packVersion = packVersion
        self.selectedAt = selectedAt
        self.backgroundedAt = backgroundedAt
    }
}

public enum SessionDecision: Equatable, Sendable {
    case restore(itemId: String)
    case selectNew(previousItemId: String?)
}

public enum SessionGate {
    public static let sessionThreshold: TimeInterval = 10 * 60
    public static let futureTolerance: TimeInterval = 5 * 60

    public static func decide(snapshot: SessionSnapshot?, activePack: ContentPack, now: Date) -> SessionDecision {
        guard let snapshot else { return .selectNew(previousItemId: nil) }
        guard let restored = activePack.items.first(where: { $0.id == snapshot.itemId }) else {
            return .selectNew(previousItemId: snapshot.itemId)
        }
        if canRestore(snapshot: snapshot, item: restored, packVersion: activePack.contentVersion, now: now) {
            return .restore(itemId: restored.id)
        }
        return .selectNew(previousItemId: snapshot.itemId)
    }

    public static func canRestore(snapshot: SessionSnapshot?, item: ContentItem, packVersion: String, now: Date) -> Bool {
        guard let snapshot, timestampsArePlausible(snapshot, now) else { return false }
        guard snapshot.itemId == item.id, snapshot.packVersion == packVersion else { return false }
        guard !item.isUnsupported, item.enabled, item.validFrom <= now else { return false }
        if let until = item.validUntil, until <= now { return false }
        guard let backgroundedAt = snapshot.backgroundedAt else { return true }
        return now.timeIntervalSince(backgroundedAt) < sessionThreshold
    }

    /// Daily-pool stickiness keeps the same item for ten minutes even when a content
    /// update has already been reconciled, as long as that item is still in today's deck.
    public static func canKeepDailyItem(snapshot: SessionSnapshot?, itemId: String, now: Date) -> Bool {
        guard let snapshot, snapshot.itemId == itemId, timestampsArePlausible(snapshot, now) else { return false }
        guard let backgroundedAt = snapshot.backgroundedAt else { return true }
        return now.timeIntervalSince(backgroundedAt) < sessionThreshold
    }

    private static func timestampsArePlausible(_ snapshot: SessionSnapshot, _ now: Date) -> Bool {
        let futureLimit = now.addingTimeInterval(futureTolerance)
        if snapshot.selectedAt.timeIntervalSince1970 < 0 || snapshot.selectedAt > futureLimit { return false }
        guard let backgroundedAt = snapshot.backgroundedAt else { return true }
        if backgroundedAt.timeIntervalSince1970 < 0 || backgroundedAt > futureLimit { return false }
        return backgroundedAt >= snapshot.selectedAt
    }
}

public struct NoEligibleContent: Error, Equatable {}

public struct RandomSelector {
    private var nextDoubleValue: () -> Double
    private var nextIntValue: (Int) -> Int

    public init(
        nextDouble: @escaping () -> Double = { Double.random(in: 0..<1) },
        nextInt: @escaping (Int) -> Int = { Int.random(in: 0..<$0) }
    ) {
        nextDoubleValue = nextDouble
        nextIntValue = nextInt
    }

    public func select(pack: ContentPack, supportedTemplates: Set<MomentTemplate>, previousItemId: String?, now: Date) throws -> ContentItem {
        let eligible = pack.items.filter { item in
            !item.isUnsupported && item.template.map(supportedTemplates.contains) == true && item.randomSafe && item.enabled && item.validFrom <= now && (item.validUntil.map { $0 > now } ?? true)
        }
        guard !eligible.isEmpty else { throw NoEligibleContent() }
        let withoutRepeat = eligible.count > 1 ? eligible.filter { $0.id != previousItemId } : eligible
        let grouped = Dictionary(grouping: withoutRepeat, by: \.method)
        let buckets: [(Double, [ContentItem])] = ContentMethod.allCases.compactMap { method in
            let weight = pack.methodWeights[method] ?? 0
            guard weight > 0, let items = grouped[method], !items.isEmpty else { return nil }
            return (weight, items)
        }
        let total = buckets.reduce(0.0) { $0 + $1.0 }
        guard total > 0 else { throw NoEligibleContent() }
        let target = nextDoubleValue() * total
        var cumulative = 0.0
        var selected = buckets.last?.1 ?? []
        for bucket in buckets {
            cumulative += bucket.0
            if target < cumulative {
                selected = bucket.1
                break
            }
        }
        return selected[nextIntValue(selected.count)]
    }
}
