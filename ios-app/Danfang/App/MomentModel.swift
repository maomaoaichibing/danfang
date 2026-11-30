import DanfangCore
import Foundation

@MainActor
final class MomentModel: ObservableObject {
    enum Phase: Equatable {
        case loading
        case ready(DailyDeck)
        case unavailable
    }

    @Published private(set) var phase: Phase = .loading
    private let engine: MomentEngine
    private let timeZone = TimeZone.current
    private var refreshTask: Task<UpdateResult, Never>?
    private var opening = false

    init(engine: MomentEngine? = nil) {
        self.engine = engine ?? MomentRuntime.makeEngine()
    }

    func foreground() {
        guard !opening else { return }
        opening = true
        let engine = engine
        let zone = timeZone
        Task.detached {
            let opened: DailyDeck?
            do {
                opened = try engine.open(now: Date(), timeZone: zone, reason: .foreground)
            } catch {
                opened = nil
            }
            await MainActor.run {
                self.opening = false
                if let opened, !opened.items.isEmpty {
                    self.phase = .ready(opened)
                } else if case .ready = self.phase {
                    return
                } else {
                    self.phase = .unavailable
                }
            }
            await self.refreshIfNeeded(engine)
        }
    }

    func background() {
        let engine = engine
        Task.detached {
            engine.onBackgrounded(at: Date())
        }
    }

    func selectPage(_ index: Int) {
        guard case .ready(var deck) = phase, deck.items.indices.contains(index), deck.currentIndex != index else { return }
        deck.currentIndex = index
        deck.snapshot.cursor = index
        phase = .ready(deck)
        let engine = engine
        Task.detached {
            engine.onPageChanged(index, now: Date())
        }
    }

    func exhaustRound() {
        let engine = engine
        Task.detached {
            let deck = engine.onRoundExhausted(now: Date())
            await MainActor.run {
                if let deck, !deck.items.isEmpty {
                    self.phase = .ready(deck)
                }
            }
        }
    }

    private func refreshIfNeeded(_ engine: MomentEngine) async {
        refreshTask?.cancel()
        let task = Task.detached {
            engine.refresh(now: Date())
        }
        refreshTask = task
        let result = await task.value
        guard case .activated = result else { return }
        let zone = timeZone
        let opened = try? engine.open(now: Date(), timeZone: zone, reason: .contentActivated)
        if let opened, !opened.items.isEmpty {
            phase = .ready(opened)
        }
    }
}

enum MomentRuntime {
    static func makeEngine() -> MomentEngine {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        let root = base.appendingPathComponent("Danfang", isDirectory: true)
        let content = root.appendingPathComponent("content", isDirectory: true)
        try? FileManager.default.createDirectory(at: content, withIntermediateDirectories: true)
        let cache = FilePackCache(directory: content)
        let sessions = FileSessionStore(file: root.appendingPathComponent("session.json"))
        let daily = FileDailyPoolStore(snapshotFile: root.appendingPathComponent("daily-pool.json"), installFile: root.appendingPathComponent("install-id"))
        let bundled = BundledContent.data()
        let repository = ContentRepository(
            store: cache,
            bundled: bundled,
            appVersion: ProductionContent.appVersion,
            allowedMediaHosts: ProductionContent.bundledMediaHosts
        )
        let client = ManifestClient(
            manifestURL: ProductionContent.manifestURL,
            allowedHosts: ProductionContent.contentHosts,
            fetcher: BlockingHTTPFetcher()
        )
        let updater = ContentUpdater(
            client: client,
            store: cache,
            appVersion: ProductionContent.appVersion,
            allowedMediaHosts: ProductionContent.remoteMediaHosts
        )
        return MomentEngine(
            repository: repository,
            emergencyBundled: bundled,
            sessions: sessions,
            updater: updater,
            dailyPool: daily
        )
    }
}
