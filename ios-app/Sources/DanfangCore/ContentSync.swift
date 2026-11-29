import Foundation

public enum PackOrigin: String, Equatable, Sendable {
    case active
    case previous
    case bundled
}

public struct LoadedPack: Equatable, Sendable {
    public var pack: ContentPack
    public var origin: PackOrigin
    public var diagnostics: [String]

    public init(pack: ContentPack, origin: PackOrigin, diagnostics: [String]) {
        self.pack = pack
        self.origin = origin
        self.diagnostics = diagnostics
    }
}

public struct ContentRepositoryError: Error, Equatable {
    public var diagnostics: [String]
    public init(diagnostics: [String]) { self.diagnostics = diagnostics }
}

public protocol PackCache: Sendable {
    func loadActive() throws -> Data?
    func loadPrevious() throws -> Data?
    func promote(_ bytes: Data) throws
}

public struct ContentRepository: Sendable {
    public var store: any PackCache
    public var bundled: Data
    public var appVersion: Int
    public var allowedCleartextMediaHosts: Set<String>
    public var allowedMediaHosts: Set<String>

    public init(store: any PackCache, bundled: Data, appVersion: Int, allowedCleartextMediaHosts: Set<String> = [], allowedMediaHosts: Set<String> = []) {
        self.store = store
        self.bundled = bundled
        self.appVersion = appVersion
        self.allowedCleartextMediaHosts = allowedCleartextMediaHosts
        self.allowedMediaHosts = allowedMediaHosts
    }

    public func loadBestAvailable(now: Date) throws -> LoadedPack {
        var diagnostics: [String] = []
        let candidates: [(PackOrigin, () throws -> Data?)] = [
            (.active, { try store.loadActive() }),
            (.previous, { try store.loadPrevious() }),
        ]
        for (origin, load) in candidates {
            let bytes: Data?
            do {
                bytes = try load()
            } catch {
                diagnostics.append("\(origin.rawValue):\(diagnosticCode(error))")
                continue
            }
            guard let bytes else { continue }
            do {
                let pack = try ContentDecoder.decodePack(bytes)
                try requireValid(pack, now)
                return LoadedPack(pack: pack, origin: origin, diagnostics: diagnostics)
            } catch {
                diagnostics.append("\(origin.rawValue):\(diagnosticCode(error))")
            }
        }
        do {
            let pack = try ContentDecoder.decodePack(bundled)
            try requireValid(pack, now)
            return LoadedPack(pack: pack, origin: .bundled, diagnostics: diagnostics)
        } catch {
            diagnostics.append("bundled:\(diagnosticCode(error))")
            throw ContentRepositoryError(diagnostics: diagnostics)
        }
    }

    private func requireValid(_ pack: ContentPack, _ now: Date) throws {
        let result = ContentValidator.validatePack(
            pack,
            expectedVersion: pack.contentVersion,
            appVersion: appVersion,
            now: now,
            allowedCleartextMediaHosts: allowedCleartextMediaHosts,
            allowedMediaHosts: allowedMediaHosts
        )
        if case .invalid(let errors) = result {
            throw InvalidPack(code: errors.first?.code ?? "invalid_pack")
        }
    }
}

public enum UpdateResult: Equatable, Sendable {
    case noChange
    case activated(version: String)
    case incompatible(minAppVersion: Int)
    case rejected(code: String)
}

public struct RemoteContentError: Error, Equatable {
    public var code: String
    public init(code: String) { self.code = code }
}

public protocol ContentFetching: Sendable {
    func fetch(_ url: URL) throws -> Data
}

public struct ManifestClient {
    public var manifestURL: URL
    public var allowedHosts: Set<String>
    public var allowCleartextForTests: Bool
    public var maximumResponseBytes: Int
    public var fetcher: any ContentFetching

    public init(manifestURL: URL, allowedHosts: Set<String>, fetcher: any ContentFetching, allowCleartextForTests: Bool = false, maximumResponseBytes: Int = 512 * 1024) {
        self.manifestURL = manifestURL
        self.allowedHosts = allowedHosts
        self.fetcher = fetcher
        self.allowCleartextForTests = allowCleartextForTests
        self.maximumResponseBytes = maximumResponseBytes
    }

    public func fetchManifest() throws -> Manifest {
        let raw = try fetchBytes(manifestURL.absoluteString, "manifest")
        let manifest: Manifest
        do {
            manifest = try ContentDecoder.decodeManifest(raw)
        } catch let error as ContentDecodingError {
            throw RemoteContentError(code: error.code)
        }
        try validateManifest(manifest)
        _ = try validateEndpoint(manifest.packURL)
        return manifest
    }

    public func fetchPack(_ url: String) throws -> Data {
        try fetchBytes(url, "pack")
    }

    private func fetchBytes(_ rawURL: String, _ label: String) throws -> Data {
        let endpoint = try validateEndpoint(rawURL)
        let data: Data
        do {
            data = try fetcher.fetch(endpoint)
        } catch let error as RemoteContentError {
            throw error
        } catch {
            throw RemoteContentError(code: "network_error")
        }
        if data.count > maximumResponseBytes { throw RemoteContentError(code: "response_too_large") }
        if data.isEmpty { throw RemoteContentError(code: "\(label)_empty_body") }
        return data
    }

    private func validateEndpoint(_ rawURL: String) throws -> URL {
        guard let components = URLComponents(string: rawURL), let scheme = components.scheme?.lowercased(), let host = components.url?.host?.lowercased(), !host.isEmpty, let url = components.url else {
            throw RemoteContentError(code: "invalid_url")
        }
        let https = scheme == "https"
        let cleartext = allowCleartextForTests && scheme == "http"
        if !https && !cleartext { throw RemoteContentError(code: "https_required") }
        if !allowedHosts.contains(host) { throw RemoteContentError(code: "unapproved_host") }
        return url
    }

    private func validateManifest(_ manifest: Manifest) throws {
        if manifest.schemaVersion != 1 { throw RemoteContentError(code: "unsupported_schema") }
        if manifest.contentVersion.range(of: #"^[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+$"#, options: .regularExpression) == nil {
            throw RemoteContentError(code: "invalid_content_version")
        }
        if manifest.minAppVersion < 1 { throw RemoteContentError(code: "invalid_min_app_version") }
        if manifest.sha256.range(of: #"^[0-9a-f]{64}$"#, options: .regularExpression) == nil {
            throw RemoteContentError(code: "invalid_sha256")
        }
    }
}

public struct ContentUpdater {
    public var client: ManifestClient
    public var store: any PackCache
    public var appVersion: Int
    public var allowedCleartextMediaHosts: Set<String>
    public var allowedMediaHosts: Set<String>

    public init(client: ManifestClient, store: any PackCache, appVersion: Int, allowedCleartextMediaHosts: Set<String> = [], allowedMediaHosts: Set<String> = []) {
        self.client = client
        self.store = store
        self.appVersion = appVersion
        self.allowedCleartextMediaHosts = allowedCleartextMediaHosts
        self.allowedMediaHosts = allowedMediaHosts
    }

    public func refresh(activeVersion: String, now: Date) -> UpdateResult {
        do {
            return try refreshValidated(activeVersion, now)
        } catch let error as RemoteContentError {
            return .rejected(code: error.code)
        } catch let error as ContentDecodingError {
            return .rejected(code: error.code)
        } catch {
            return .rejected(code: "update_failed")
        }
    }

    private func refreshValidated(_ activeVersion: String, _ now: Date) throws -> UpdateResult {
        let manifest: Manifest
        do {
            manifest = try client.fetchManifest()
        } catch let error as RemoteContentError {
            return .rejected(code: error.code)
        } catch let error as ContentDecodingError {
            return .rejected(code: error.code)
        }
        if manifest.contentVersion == activeVersion { return .noChange }
        if manifest.minAppVersion > appVersion { return .incompatible(minAppVersion: manifest.minAppVersion) }
        let packBytes: Data
        do {
            packBytes = try client.fetchPack(manifest.packURL)
        } catch let error as RemoteContentError {
            return .rejected(code: error.code)
        }
        if SHA256.hex(packBytes) != manifest.sha256 { return .rejected(code: "digest_mismatch") }
        let pack: ContentPack
        do {
            pack = try ContentDecoder.decodePack(packBytes)
        } catch let error as ContentDecodingError {
            return .rejected(code: error.code)
        }
        let validation = ContentValidator.validatePack(
            pack,
            expectedVersion: manifest.contentVersion,
            appVersion: appVersion,
            now: now,
            allowedCleartextMediaHosts: allowedCleartextMediaHosts,
            allowedMediaHosts: allowedMediaHosts
        )
        if case .invalid(let errors) = validation {
            return .rejected(code: errors.first?.code ?? "invalid_pack")
        }
        do {
            try store.promote(packBytes)
        } catch {
            return .rejected(code: "activation_failed")
        }
        return .activated(version: pack.contentVersion)
    }
}

private struct InvalidPack: Error {
    var code: String
}

private func diagnosticCode(_ error: Error) -> String {
    if let invalid = error as? InvalidPack { return invalid.code }
    if let decoding = error as? ContentDecodingError { return decoding.code }
    return String(describing: type(of: error))
}

public enum ProductionContent {
    public static let manifestURL = URL(string: "https://content.danfang.bsl.xn--fiqs8s/v1/manifest.json")!
    public static let contentHosts: Set<String> = ["content.danfang.bsl.xn--fiqs8s"]
    /// Production media is served from COS. Remote activation accepts only this host.
    public static let remoteMediaHosts: Set<String> = ["danfang-media-1392341443.cos.ap-beijing.myqcloud.com"]
    /// The shipped offline pack still references the current audio host and one weight-zero placeholder video.
    public static let bundledMediaHosts: Set<String> = remoteMediaHosts.union(["bsl.xn--fiqs8s", "cdn.example.com"])
    public static let appVersion = 4
    public static let versionName = "0.4.0"
    public static let bundleIdentifier = "com.danfang.app"
    public static let displayName = "蛋房"

    public static func parse(manifestURL: String, contentHosts: Set<String>, mediaHosts: Set<String>) throws -> (manifest: URL, contentHosts: Set<String>, mediaHosts: Set<String>) {
        let normalizedContent = try normalize(contentHosts, "content hosts")
        let normalizedMedia = try normalize(mediaHosts, "media hosts")
        guard let components = URLComponents(string: manifestURL.trimmingCharacters(in: .whitespacesAndNewlines)),
              components.scheme == "https",
              let host = components.url?.host?.lowercased(),
              !host.isEmpty,
              let url = components.url
        else {
            throw ConfigurationError("manifest URL must use HTTPS")
        }
        guard normalizedContent.contains(host) else { throw ConfigurationError("manifest host must be approved") }
        return (url, normalizedContent, normalizedMedia)
    }

    private static func normalize(_ hosts: Set<String>, _ label: String) throws -> Set<String> {
        if hosts.isEmpty { throw ConfigurationError("\(label) must not be empty") }
        var normalized: Set<String> = []
        for raw in hosts {
            let host = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            guard !host.isEmpty, URL(string: "https://\(host)")?.host == host else {
                throw ConfigurationError("\(label) contains an invalid host")
            }
            normalized.insert(host)
        }
        return normalized
    }

    public struct ConfigurationError: Error, Equatable, CustomStringConvertible {
        public var description: String
        public init(_ description: String) { self.description = description }
    }
}

public enum BundledContent {
    public static func data() -> Data {
        if let url = Bundle.module.url(forResource: "initial-pack.v3", withExtension: "json"),
           let data = try? Data(contentsOf: url) {
            return data
        }
        return Data()
    }
}
