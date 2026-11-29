import Foundation

public enum OpenReason: Sendable {
    /// A meaningful open. Under ten minutes the current item stays; after that, the next item in today's pool is selected.
    case foreground
    /// A verified pack just replaced the cache. Keep the item on screen when it still exists.
    case contentActivated
}

public protocol SessionStoring: Sendable {
    func load() throws -> SessionSnapshot?
    func save(_ snapshot: SessionSnapshot) throws
}

public protocol DailyPoolStoring: Sendable {
    func installId() throws -> String
    func load() throws -> DailyPoolSnapshot?
    func save(_ snapshot: DailyPoolSnapshot) throws
}

public final class MomentEngine: @unchecked Sendable {
    private let repository: ContentRepository
    private let emergencyBundled: Data
    private let sessions: any SessionStoring
    private var selector: RandomSelector
    private let updater: ContentUpdater
    private let dailyPool: any DailyPoolStoring
    private let lock = NSLock()
    private var currentItem: ContentItem?
    private var currentPackVersion: String?
    private var inMemorySession: SessionSnapshot?
    private var currentDeck: DailyDeck?
    private var inMemoryDaily: DailyPoolSnapshot?

    public init(
        repository: ContentRepository,
        emergencyBundled: Data,
        sessions: any SessionStoring,
        selector: RandomSelector = RandomSelector(),
        updater: ContentUpdater,
        dailyPool: any DailyPoolStoring
    ) {
        self.repository = repository
        self.emergencyBundled = emergencyBundled
        self.sessions = sessions
        self.selector = selector
        self.updater = updater
        self.dailyPool = dailyPool
    }

    public func open(now: Date, timeZone: TimeZone, reason: OpenReason) throws -> DailyDeck {
        try lock.locked {
            let loaded = loadBest(now)
            let date = LocalDate(date: now, timeZone: timeZone)
            guard loaded.pack.dailyPool != nil, loaded.pack.packId != nil else {
                let item = try openLegacy(now, loaded: loaded)
                return legacyDeck(item, loaded.pack.contentVersion, date)
            }
            let installId = (try? dailyPool.installId()) ?? "memory-install"
            let existing = loadDaily()
            let rebuilt = existing == nil || existing?.localDate != date
            var snapshot = rebuilt
                ? DailyPoolGenerator.generate(pack: loaded.pack, installId: installId, localDate: date)
                : DailyPoolGenerator.reconcile(existing: existing!, pack: loaded.pack, installId: installId)
            snapshot.contentVersion = loaded.pack.contentVersion
            var resolved = resolvedItems(snapshot, loaded.pack)
            if resolved.count != snapshot.displayOrder.count {
                snapshot = DailyPoolGenerator.generate(pack: loaded.pack, installId: installId, localDate: date)
                resolved = resolvedItems(snapshot, loaded.pack)
            }
            let session = loadSession()
            if reason == .foreground, !rebuilt {
                if let session, snapshot.displayOrder.contains(session.itemId), SessionGate.canKeepDailyItem(snapshot: session, itemId: session.itemId, now: now) {
                    snapshot.cursor = snapshot.displayOrder.firstIndex(of: session.itemId) ?? snapshot.cursor
                } else if session != nil {
                    snapshot = DailyPoolGenerator.advance(snapshot)
                    resolved = resolvedItems(snapshot, loaded.pack)
                }
            }
            let index = min(max(snapshot.cursor, 0), max(resolved.count - 1, 0))
            snapshot.cursor = index
            let deck = DailyDeck(items: resolved, currentIndex: index, snapshot: snapshot)
            currentDeck = deck
            currentItem = resolved.indices.contains(index) ? resolved[index] : nil
            currentPackVersion = loaded.pack.contentVersion
            saveDaily(snapshot)
            if let item = currentItem {
                saveSession(SessionSnapshot(itemId: item.id, packVersion: loaded.pack.contentVersion, selectedAt: session?.itemId == item.id ? (session?.selectedAt ?? now) : now, backgroundedAt: nil))
            }
            return deck
        }
    }

    public func onPageChanged(_ index: Int, now: Date) {
        lock.locked {
            guard var deck = currentDeck, deck.items.indices.contains(index), let version = currentPackVersion else { return }
            var snapshot = deck.snapshot
            snapshot.cursor = index
            deck.currentIndex = index
            deck.snapshot = snapshot
            currentDeck = deck
            currentItem = deck.items[index]
            saveDaily(snapshot)
            saveSession(SessionSnapshot(itemId: deck.items[index].id, packVersion: version, selectedAt: now, backgroundedAt: nil))
        }
    }

    public func onRoundExhausted(now: Date) -> DailyDeck? {
        lock.locked {
            guard let deck = currentDeck, let version = currentPackVersion else { return nil }
            var exhausted = deck.snapshot
            exhausted.cursor = max(exhausted.displayOrder.count - 1, 0)
            let next = DailyPoolGenerator.advance(exhausted)
            guard next != deck.snapshot else { return deck }
            let byId = Dictionary(uniqueKeysWithValues: deck.items.map { ($0.id, $0) })
            let items = next.displayOrder.compactMap { byId[$0] }
            guard !items.isEmpty else { return deck }
            let index = min(max(next.cursor, 0), items.count - 1)
            var snapshot = next
            snapshot.cursor = index
            let updated = DailyDeck(items: items, currentIndex: index, snapshot: snapshot)
            currentDeck = updated
            currentItem = items[index]
            saveDaily(snapshot)
            saveSession(SessionSnapshot(itemId: items[index].id, packVersion: version, selectedAt: now, backgroundedAt: nil))
            return updated
        }
    }

    public func onBackgrounded(at date: Date) {
        lock.locked {
            guard var snapshot = loadSession() else { return }
            snapshot.backgroundedAt = date
            saveSession(snapshot)
        }
    }

    public func refresh(now: Date) -> UpdateResult {
        lock.locked {
            guard let activeVersion = currentPackVersion else { return .rejected(code: "not_opened") }
            let result = updater.refresh(activeVersion: activeVersion, now: now)
            guard case .activated = result else { return result }
            let loaded = loadBest(now)
            guard let existing = loadDaily(), loaded.pack.dailyPool != nil, loaded.pack.packId != nil else { return result }
            let installId = (try? dailyPool.installId()) ?? "memory-install"
            let reconciled = DailyPoolGenerator.reconcile(existing: existing, pack: loaded.pack, installId: installId)
            let byId = Dictionary(uniqueKeysWithValues: loaded.pack.items.map { ($0.id, $0) })
            let items = reconciled.displayOrder.compactMap { byId[$0] }
            guard !items.isEmpty else { return result }
            let index = min(max(reconciled.cursor, 0), items.count - 1)
            var snapshot = reconciled
            snapshot.cursor = index
            snapshot.contentVersion = loaded.pack.contentVersion
            currentDeck = DailyDeck(items: items, currentIndex: index, snapshot: snapshot)
            currentItem = items[index]
            currentPackVersion = loaded.pack.contentVersion
            saveDaily(snapshot)
            if var session = loadSession() {
                session.packVersion = loaded.pack.contentVersion
                session.itemId = items[index].id
                saveSession(session)
            }
            return result
        }
    }

    public var visibleItem: ContentItem? {
        lock.locked { currentItem }
    }

    private func openLegacy(_ now: Date, loaded firstLoaded: LoadedPack) throws -> ContentItem {
        let snapshot = loadSession()
        if let existingItem = currentItem, let existingVersion = currentPackVersion, SessionGate.canRestore(snapshot: snapshot, item: existingItem, packVersion: existingVersion, now: now) {
            var restored = snapshot!
            restored.backgroundedAt = nil
            saveSession(restored)
            return existingItem
        }
        let loaded = firstLoaded
        let decision = SessionGate.decide(snapshot: snapshot, activePack: loaded.pack, now: now)
        let item: ContentItem
        switch decision {
        case .restore(let itemId):
            item = loaded.pack.items.first { $0.id == itemId } ?? loaded.pack.items[0]
        case .selectNew(let previous):
            item = try selector.select(pack: loaded.pack, supportedTemplates: Set(MomentTemplate.allCases), previousItemId: previous, now: now)
        }
        let selectedAt = if case .restore = decision { snapshot?.selectedAt ?? now } else { now }
        currentItem = item
        currentPackVersion = loaded.pack.contentVersion
        saveSession(SessionSnapshot(itemId: item.id, packVersion: loaded.pack.contentVersion, selectedAt: selectedAt, backgroundedAt: nil))
        return item
    }

    private func loadBest(_ now: Date) -> LoadedPack {
        do {
            return try repository.loadBestAvailable(now: now)
        } catch {
            if let pack = try? ContentDecoder.decodePack(emergencyBundled) {
                return LoadedPack(pack: pack, origin: .bundled, diagnostics: ["emergency_bundled"])
            }
            return LoadedPack(pack: ContentPack(schemaVersion: 3, contentVersion: "1970.01.01.1", typeWeights: TypeWeights(breathing: 0, reflection: 1), items: [], methodWeights: [:]), origin: .bundled, diagnostics: ["emergency_failed"])
        }
    }

    private func resolvedItems(_ snapshot: DailyPoolSnapshot, _ pack: ContentPack) -> [ContentItem] {
        let byId = Dictionary(uniqueKeysWithValues: pack.items.map { ($0.id, $0) })
        return snapshot.displayOrder.compactMap { byId[$0] }
    }

    private func legacyDeck(_ item: ContentItem, _ packVersion: String, _ date: LocalDate) -> DailyDeck {
        let snapshot = DailyPoolSnapshot(localDate: date, contentVersion: packVersion, packId: packVersion, policyVersion: 0, targetSize: 1, itemIds: [item.id], displayOrder: [item.id], cursor: 0, round: 0)
        let deck = DailyDeck(items: [item], currentIndex: 0, snapshot: snapshot)
        currentDeck = deck
        return deck
    }

    private func loadSession() -> SessionSnapshot? {
        (try? sessions.load()) ?? inMemorySession
    }

    private func saveSession(_ snapshot: SessionSnapshot) {
        inMemorySession = snapshot
        try? sessions.save(snapshot)
    }

    private func loadDaily() -> DailyPoolSnapshot? {
        (try? dailyPool.load()) ?? inMemoryDaily
    }

    private func saveDaily(_ snapshot: DailyPoolSnapshot) {
        inMemoryDaily = snapshot
        try? dailyPool.save(snapshot)
    }
}

private extension NSLock {
    func locked<T>(_ body: () throws -> T) rethrows -> T {
        lock()
        defer { unlock() }
        return try body()
    }
}
