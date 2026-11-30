import DanfangCore
import Foundation

final class FilePackCache: PackCache, @unchecked Sendable {
    let directory: URL
    init(directory: URL) { self.directory = directory }

    func loadActive() throws -> Data? { try read("active-pack.json") }
    func loadPrevious() throws -> Data? { try read("previous-pack.json") }

    func promote(_ bytes: Data) throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let temporary = directory.appendingPathComponent(".candidate-\(UUID().uuidString).json")
        try bytes.write(to: temporary, options: .atomic)
        let active = directory.appendingPathComponent("active-pack.json")
        let previous = directory.appendingPathComponent("previous-pack.json")
        if FileManager.default.fileExists(atPath: active.path) {
            if FileManager.default.fileExists(atPath: previous.path) {
                try FileManager.default.removeItem(at: previous)
            }
            try FileManager.default.moveItem(at: active, to: previous)
        }
        try FileManager.default.moveItem(at: temporary, to: active)
    }

    private func read(_ name: String) throws -> Data? {
        let url = directory.appendingPathComponent(name)
        guard FileManager.default.fileExists(atPath: url.path) else { return nil }
        return try Data(contentsOf: url)
    }
}

final class FileSessionStore: SessionStoring, @unchecked Sendable {
    let file: URL
    init(file: URL) { self.file = file }

    func load() throws -> SessionSnapshot? {
        guard let data = try? Data(contentsOf: file),
              let object = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let itemId = object["itemId"] as? String,
              let packVersion = object["packVersion"] as? String,
              let selectedAt = object["selectedAt"] as? NSNumber
        else { return nil }
        let backgrounded = (object["backgroundedAt"] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue / 1000) }
        return SessionSnapshot(
            itemId: itemId,
            packVersion: packVersion,
            selectedAt: Date(timeIntervalSince1970: selectedAt.doubleValue / 1000),
            backgroundedAt: backgrounded
        )
    }

    func save(_ snapshot: SessionSnapshot) throws {
        var object: [String: Any] = [
            "itemId": snapshot.itemId,
            "packVersion": snapshot.packVersion,
            "selectedAt": Int64(snapshot.selectedAt.timeIntervalSince1970 * 1000),
        ]
        if let backgroundedAt = snapshot.backgroundedAt {
            object["backgroundedAt"] = Int64(backgroundedAt.timeIntervalSince1970 * 1000)
        }
        let data = try JSONSerialization.data(withJSONObject: object)
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try data.write(to: file, options: .atomic)
    }
}

final class FileDailyPoolStore: DailyPoolStoring, @unchecked Sendable {
    let snapshotFile: URL
    let installFile: URL
    init(snapshotFile: URL, installFile: URL) {
        self.snapshotFile = snapshotFile
        self.installFile = installFile
    }

    func installId() throws -> String {
        if let existing = try? String(contentsOf: installFile, encoding: .utf8) {
            let trimmed = existing.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty { return trimmed }
        }
        let created = UUID().uuidString
        try FileManager.default.createDirectory(at: installFile.deletingLastPathComponent(), withIntermediateDirectories: true)
        try created.write(to: installFile, atomically: true, encoding: .utf8)
        return created
    }

    func load() throws -> DailyPoolSnapshot? {
        guard let data = try? Data(contentsOf: snapshotFile),
              let object = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let date = object["localDate"] as? String,
              let contentVersion = object["contentVersion"] as? String,
              let packId = object["packId"] as? String,
              let policyVersion = object["policyVersion"] as? NSNumber,
              let targetSize = object["targetSize"] as? NSNumber,
              let itemIds = object["itemIds"] as? [String],
              let displayOrder = object["displayOrder"] as? [String],
              let cursor = object["cursor"] as? NSNumber,
              let round = object["round"] as? NSNumber,
              let localDate = Self.parseDate(date)
        else { return nil }
        return DailyPoolSnapshot(
            localDate: localDate,
            contentVersion: contentVersion,
            packId: packId,
            policyVersion: policyVersion.intValue,
            targetSize: targetSize.intValue,
            itemIds: itemIds,
            displayOrder: displayOrder,
            cursor: cursor.intValue,
            round: round.intValue
        )
    }

    func save(_ snapshot: DailyPoolSnapshot) throws {
        let object: [String: Any] = [
            "localDate": snapshot.localDate.description,
            "contentVersion": snapshot.contentVersion,
            "packId": snapshot.packId,
            "policyVersion": snapshot.policyVersion,
            "targetSize": snapshot.targetSize,
            "itemIds": snapshot.itemIds,
            "displayOrder": snapshot.displayOrder,
            "cursor": snapshot.cursor,
            "round": snapshot.round,
        ]
        let data = try JSONSerialization.data(withJSONObject: object)
        try FileManager.default.createDirectory(at: snapshotFile.deletingLastPathComponent(), withIntermediateDirectories: true)
        try data.write(to: snapshotFile, options: .atomic)
    }

    private static func parseDate(_ value: String) -> LocalDate? {
        let pieces = value.split(separator: "-")
        guard pieces.count == 3, let year = Int(pieces[0]), let month = Int(pieces[1]), let day = Int(pieces[2]) else { return nil }
        return LocalDate(year: year, month: month, day: day)
    }
}

final class BlockingHTTPFetcher: NSObject, URLSessionTaskDelegate, ContentFetching, @unchecked Sendable {
    private lazy var session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = 5
        configuration.timeoutIntervalForResource = 8
        configuration.waitsForConnectivity = false
        return URLSession(configuration: configuration, delegate: self, delegateQueue: nil)
    }()

    func fetch(_ url: URL) throws -> Data {
        var request = URLRequest(url: url)
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let semaphore = DispatchSemaphore(value: 0)
        var payload: Result<Data, Error> = .failure(RemoteContentError(code: "network_error"))
        let task = session.dataTask(with: request) { data, response, error in
            defer { semaphore.signal() }
            if let error {
                let code = (error as NSError).code == NSURLErrorTimedOut ? "timeout" : "network_error"
                payload = .failure(RemoteContentError(code: code))
                return
            }
            guard let http = response as? HTTPURLResponse else {
                payload = .failure(RemoteContentError(code: "network_error"))
                return
            }
            guard (200..<300).contains(http.statusCode) else {
                payload = .failure(RemoteContentError(code: "manifest_http_\(http.statusCode)"))
                return
            }
            guard let data, !data.isEmpty else {
                payload = .failure(RemoteContentError(code: "manifest_empty_body"))
                return
            }
            if data.count > 512 * 1024 {
                payload = .failure(RemoteContentError(code: "response_too_large"))
                return
            }
            payload = .success(data)
        }
        task.resume()
        semaphore.wait()
        return try payload.get()
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}
