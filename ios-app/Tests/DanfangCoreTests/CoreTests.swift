import XCTest
@testable import DanfangCore

final class CoreTests: XCTestCase {
    func testSHA256MatchesKnownVectors() {
        XCTAssertEqual(SHA256.hex(Data("abc".utf8)), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        XCTAssertEqual(SHA256.hex(Data()), "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
    }

    func testJavaRandomMatchesAndroidSeed() {
        var seeded = JavaRandom.seeded(by: ["install-a", "2026-09-29", "pack-1", "2"])
        XCTAssertEqual(seeded.nextInt(bound: 7), 3)
        XCTAssertEqual(seeded.nextDouble(), 0.8003763892151858, accuracy: 1e-15)
        XCTAssertEqual(seeded.nextInt(bound: 3), 0)

        var sequence = JavaRandom(seed: 0x1234567890ABCDEF)
        XCTAssertEqual((0..<8).map { _ in sequence.nextInt(bound: 10) }, [8, 6, 1, 1, 6, 4, 0, 3])
        var powers = JavaRandom(seed: 0x1234567890ABCDEF)
        XCTAssertEqual(powers.nextInt(bound: 8), 1)
        XCTAssertEqual(powers.nextInt(bound: 8), 1)
        var doubled = JavaRandom(seed: 0x1234567890ABCDEF)
        XCTAssertEqual(doubled.nextDouble(), 0.13499623782904258, accuracy: 1e-15)
    }

    func testV3FixtureValidatesAndClips() throws {
        let now = try date("2026-09-29T04:00:00Z")
        let pack = try ContentDecoder.decodePack(contract("fixtures/pack.v3.json"))
        XCTAssertEqual(ContentValidator.validatePack(pack, expectedVersion: pack.contentVersion, appVersion: 3, now: now), .valid)
        let invalidMedia = try ContentDecoder.decodePack(contract("fixtures/invalid/v3-invalid-media.json"))
        XCTAssertEqual(
            ContentValidator.validatePack(invalidMedia, expectedVersion: invalidMedia.contentVersion, appVersion: 3, now: now).primaryCode,
            "invalid_media_url"
        )
        let invalidPool = try ContentDecoder.decodePack(contract("fixtures/invalid/v3-invalid-daily-pool.json"))
        XCTAssertEqual(
            ContentValidator.validatePack(invalidPool, expectedVersion: invalidPool.contentVersion, appVersion: 3, now: now).primaryCode,
            "invalid_daily_pool_range"
        )
        let unapproved = ContentValidator.validatePack(pack, expectedVersion: pack.contentVersion, appVersion: 3, now: now, allowedMediaHosts: ["media.example.cn"])
        XCTAssertEqual(unapproved.primaryCode, "unapproved_media_host")
    }

    func testV4FixtureDecodesExperience() throws {
        let pack = try ContentDecoder.decodePack(contract("fixtures/pack.v4.json"))
        XCTAssertEqual(pack.schemaVersion, 4)
        XCTAssertTrue(pack.items.contains { $0.format == .experience })
        let now = try date("2026-10-05T04:00:00Z")
        XCTAssertEqual(ContentValidator.validatePack(pack, expectedVersion: pack.contentVersion, appVersion: 4, now: now), .valid)
    }

    func testBundledPackHidesSourceCreditAndKeepsDailyRules() throws {
        let bytes = try Data(contentsOf: bundledPackURL())
        let pack = try ContentDecoder.decodePack(bytes)
        XCTAssertEqual(pack.contentVersion, "2026.10.03.1")
        XCTAssertEqual(pack.packId, "danfang-cn-2026-10-03-01")
        XCTAssertEqual(SHA256.hex(bytes), "6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe")
        XCTAssertEqual(pack.items.count, 256)
        XCTAssertEqual(pack.items.filter { $0.format == .breathing }.count, 10)
        XCTAssertEqual(pack.items.filter { $0.format == .text }.count, 50)
        XCTAssertEqual(pack.items.filter { $0.format == .audio }.count, 196)
        XCTAssertEqual(pack.items.filter { $0.format == .video }.count, 0)
        let now = try date("2026-10-06T04:00:00Z")
        XCTAssertEqual(
            ContentValidator.validatePack(pack, expectedVersion: pack.contentVersion, appVersion: 4, now: now, allowedMediaHosts: ProductionContent.bundledMediaHosts),
            .valid
        )
        XCTAssertEqual(ProductionContent.bundledMediaHosts, ProductionContent.remoteMediaHosts)
        XCTAssertEqual(pack.dailyPool?.maxPerFormat[.breathing], 1)
        XCTAssertEqual(pack.dailyPool?.formatWeights[.video], 0)
        for item in pack.items {
            let visible = MomentPresentation.make(item)
            let joined = visible.visibleText.joined(separator: "\n")
            XCTAssertFalse(joined.contains("北小河"), item.id)
            XCTAssertFalse(joined.contains("解释推荐"), item.id)
            if case .breathing = visible.body {
                XCTAssertTrue(visible.visibleText.isEmpty)
            }
            if case .audio(let title) = visible.body {
                XCTAssertEqual(visible.visibleText, [title])
                if case .media(let body) = item.payload, let lead = body.lead {
                    XCTAssertFalse(visible.visibleText.contains(lead))
                }
            }
            if case .guided(_, _, _, _, let source) = visible.body, item.template != .wisdom {
                XCTAssertNil(source)
            }
        }
        let day = LocalDate(year: 2026, month: 10, day: 6)
        let first = DailyPoolGenerator.generate(pack: pack, installId: "install-stable", localDate: day)
        XCTAssertEqual(first, DailyPoolGenerator.generate(pack: pack, installId: "install-stable", localDate: day))
        XCTAssertNotEqual(first.itemIds, DailyPoolGenerator.generate(pack: pack, installId: "install-other", localDate: day).itemIds)
        for seed in 0..<40 {
            let pool = DailyPoolGenerator.generate(pack: pack, installId: "install-\(seed)", localDate: day.addingDays(seed))
            XCTAssertTrue((3...7).contains(pool.targetSize))
            let selected = pool.itemIds.map { id in pack.items.first { $0.id == id }! }
            XCTAssertLessThanOrEqual(selected.filter { $0.format == .breathing }.count, 1)
            XCTAssertTrue(selected.allSatisfy { $0.format != .video })
        }
    }

    func testSessionGateUsesTenMinutes() throws {
        let now = try date("2026-09-29T04:00:00Z")
        let pack = try ContentDecoder.decodePack(contract("fixtures/pack.v3.json"))
        let item = pack.items[0]
        let kept = SessionSnapshot(itemId: item.id, packVersion: pack.contentVersion, selectedAt: now.addingTimeInterval(-3600), backgroundedAt: now.addingTimeInterval(-599))
        XCTAssertEqual(SessionGate.decide(snapshot: kept, activePack: pack, now: now), .restore(itemId: item.id))
        let expired = SessionSnapshot(itemId: item.id, packVersion: pack.contentVersion, selectedAt: now.addingTimeInterval(-3600), backgroundedAt: now.addingTimeInterval(-600))
        XCTAssertEqual(SessionGate.decide(snapshot: expired, activePack: pack, now: now), .selectNew(previousItemId: item.id))
    }

    func testDailyOpenKeepsItemUnderTenMinutesThenReselects() throws {
        let data = try contract("fixtures/pack.v3.json")
        let cache = MemoryCache()
        let sessions = MemorySessionStore()
        let daily = MemoryDailyStore(installId: "install-a")
        let repository = ContentRepository(store: cache, bundled: data, appVersion: 4)
        let client = ManifestClient(manifestURL: ProductionContent.manifestURL, allowedHosts: ProductionContent.contentHosts, fetcher: StaticFetcher(payloads: [:]))
        let engine = MomentEngine(
            repository: repository,
            emergencyBundled: data,
            sessions: sessions,
            updater: ContentUpdater(client: client, store: cache, appVersion: 4),
            dailyPool: daily
        )
        let zone = TimeZone(identifier: "Asia/Shanghai")!
        let openedAt = try date("2026-09-29T04:00:00Z")
        let first = try engine.open(now: openedAt, timeZone: zone, reason: .foreground)
        engine.onBackgrounded(at: openedAt.addingTimeInterval(30))
        let restored = try engine.open(now: openedAt.addingTimeInterval(60), timeZone: zone, reason: .foreground)
        XCTAssertEqual(restored.snapshot.itemIds, first.snapshot.itemIds)
        XCTAssertEqual(restored.currentItem?.id, first.currentItem?.id)

        engine.onBackgrounded(at: openedAt.addingTimeInterval(120))
        let reselected = try engine.open(now: openedAt.addingTimeInterval(120 + 600), timeZone: zone, reason: .foreground)
        XCTAssertEqual(reselected.snapshot.itemIds, first.snapshot.itemIds)
        if first.snapshot.displayOrder.count > 1 {
            XCTAssertNotEqual(reselected.currentItem?.id, first.currentItem?.id)
        }

        let nextDay = try engine.open(now: openedAt.addingTimeInterval(24 * 60 * 60), timeZone: zone, reason: .foreground)
        XCTAssertEqual(nextDay.snapshot.localDate, LocalDate(year: 2026, month: 9, day: 30))
        XCTAssertEqual(nextDay.currentIndex, 0)
    }

    func testUpdaterRejectsDigestMismatchAndActivatesMatch() throws {
        let fixture = try contract("fixtures/pack.v3.json")
        let pack = try ContentDecoder.decodePack(fixture)
        let digest = SHA256.hex(fixture)
        let manifest = """
        {"schemaVersion":1,"contentVersion":"\(pack.contentVersion)","minAppVersion":3,"packUrl":"https://content.danfang.bsl.xn--fiqs8s/v1/pack.json","sha256":"\(digest)","publishedAt":"2026-09-29T12:00:00Z"}
        """
        let cache = MemoryCache()
        let fetcher = StaticFetcher(payloads: [
            ProductionContent.manifestURL.absoluteString: Data(manifest.utf8),
            "https://content.danfang.bsl.xn--fiqs8s/v1/pack.json": fixture,
        ])
        let client = ManifestClient(manifestURL: ProductionContent.manifestURL, allowedHosts: ProductionContent.contentHosts, fetcher: fetcher)
        let updater = ContentUpdater(client: client, store: cache, appVersion: 4, allowedMediaHosts: [])
        let now = try date("2026-09-29T04:00:00Z")
        XCTAssertEqual(updater.refresh(activeVersion: "2026.09.29.0", now: now), .activated(version: pack.contentVersion))
        XCTAssertEqual(cache.active, fixture)

        fetcher.payloads["https://content.danfang.bsl.xn--fiqs8s/v1/pack.json"] = Data("not-the-pack".utf8)
        XCTAssertEqual(updater.refresh(activeVersion: "2026.09.29.0", now: now), .rejected(code: "digest_mismatch"))
    }

    func testRepositoryFallsBackActivePreviousBundled() throws {
        let valid = try contract("fixtures/pack.v3.json")
        let cache = MemoryCache()
        cache.active = Data("not json".utf8)
        cache.previous = valid
        let repository = ContentRepository(store: cache, bundled: Data("{}".utf8), appVersion: 4)
        let loaded = try repository.loadBestAvailable(now: date("2026-09-29T04:00:00Z"))
        XCTAssertEqual(loaded.origin, .previous)
        XCTAssertEqual(loaded.diagnostics.first, "active:invalid_json")
    }

    func testMediaURLRewritesLegacyHostThatRejectsRangeRequests() {
        let hash = "33340b4206ff4afd2eaa86f9cc5552b9e84715fb246b67f6e108524e3c96bf85.m4a"
        let legacy = MediaURL.legacyAudioPrefix + hash
        let production = MediaURL.productionAudioPrefix + hash
        XCTAssertEqual(MediaURL.resolved(legacy), production)
        XCTAssertEqual(MediaURL.resolved(production), production)
        XCTAssertEqual(MediaURL.resolved("https://cdn.example.com/video/impermanence-001-v1.mp4"), "https://cdn.example.com/video/impermanence-001-v1.mp4")
    }

    func testBundledPackAudioIsOnRangeCapableHost() throws {
        let pack = try ContentDecoder.decodePack(BundledContent.data())
        XCTAssertFalse(pack.items.isEmpty)
        var audio = 0
        for item in pack.items {
            guard case .media(let body) = item.payload, item.format == .audio else { continue }
            audio += 1
            XCTAssertFalse(body.media.mediaURL.hasPrefix(MediaURL.legacyAudioPrefix), item.id)
            XCTAssertTrue(MediaURL.resolved(body.media.mediaURL).hasPrefix(MediaURL.productionAudioPrefix), item.id)
        }
        XCTAssertEqual(audio, 196)
    }


    func testFollowingRoundItemsPreviewReshuffleWithoutStatusCopy() throws {
        let pack = try ContentDecoder.decodePack(Data(contentsOf: bundledPackURL()))
        let day = LocalDate(year: 2026, month: 10, day: 6)
        let snapshot = DailyPoolGenerator.generate(pack: pack, installId: "silent-reshuffle", localDate: day)
        XCTAssertGreaterThan(snapshot.displayOrder.count, 1)
        let byId = Dictionary(uniqueKeysWithValues: pack.items.map { ($0.id, $0) })
        let items = snapshot.displayOrder.compactMap { byId[$0] }
        let mid = DailyDeck(items: items, currentIndex: 0, snapshot: snapshot)
        let following = mid.followingRoundItems
        XCTAssertEqual(following.map(\.id), {
            var peek = snapshot
            peek.cursor = snapshot.displayOrder.count - 1
            return DailyPoolGenerator.advance(peek).displayOrder
        }())
        XCTAssertNotEqual(following.first?.id, items.last?.id)
        XCTAssertEqual(Set(following.map(\.id)), Set(items.map(\.id)))

        var lastSnapshot = snapshot
        lastSnapshot.cursor = snapshot.displayOrder.count - 1
        let last = DailyDeck(items: items, currentIndex: items.count - 1, snapshot: lastSnapshot)
        XCTAssertEqual(last.followingRoundItems.map(\.id), following.map(\.id))
    }

}

private func contract(_ relative: String) throws -> Data {
    try Data(contentsOf: repoFile("contracts/\(relative)"))
}

private func bundledPackURL() -> URL {
    repoFile("contracts/bundled/initial-pack.v3.json")
}

private func repoFile(_ relative: String) -> URL {
    var url = URL(fileURLWithPath: #filePath)
    while url.path != "/" {
        let candidate = url.appendingPathComponent(relative)
        if FileManager.default.fileExists(atPath: candidate.path) { return candidate }
        url.deleteLastPathComponent()
    }
    preconditionFailure("missing \(relative)")
}

private func date(_ raw: String) throws -> Date {
    guard let date = InstantParser.parse(raw) else {
        throw NSError(domain: "date", code: 1)
    }
    return date
}

private final class MemoryCache: PackCache, @unchecked Sendable {
    var active: Data?
    var previous: Data?
    func loadActive() throws -> Data? { active }
    func loadPrevious() throws -> Data? { previous }
    func promote(_ bytes: Data) throws {
        previous = active
        active = bytes
    }
}

private final class MemorySessionStore: SessionStoring, @unchecked Sendable {
    var snapshot: SessionSnapshot?
    func load() throws -> SessionSnapshot? { snapshot }
    func save(_ snapshot: SessionSnapshot) throws { self.snapshot = snapshot }
}

private final class MemoryDailyStore: DailyPoolStoring, @unchecked Sendable {
    var install: String
    var snapshot: DailyPoolSnapshot?
    init(installId: String) { install = installId }
    func installId() throws -> String { install }
    func load() throws -> DailyPoolSnapshot? { snapshot }
    func save(_ snapshot: DailyPoolSnapshot) throws { self.snapshot = snapshot }
}

private final class StaticFetcher: ContentFetching, @unchecked Sendable {
    var payloads: [String: Data]
    init(payloads: [String: Data]) { self.payloads = payloads }
    func fetch(_ url: URL) throws -> Data {
        guard let data = payloads[url.absoluteString] else { throw RemoteContentError(code: "network_error") }
        return data
    }
}
