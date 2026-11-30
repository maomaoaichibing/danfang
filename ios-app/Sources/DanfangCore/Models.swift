import Foundation

public struct ContentDecodingError: Error, Equatable, CustomStringConvertible {
    public var code: String
    public var path: String
    public var detail: String
    public var description: String { "\(code) at \(path): \(detail)" }

    public init(code: String, path: String, detail: String) {
        self.code = code
        self.path = path
        self.detail = detail
    }
}

public struct Manifest: Equatable, Sendable {
    public var schemaVersion: Int
    public var contentVersion: String
    public var minAppVersion: Int
    public var packURL: String
    public var sha256: String
    public var publishedAt: Date

    public init(schemaVersion: Int, contentVersion: String, minAppVersion: Int, packURL: String, sha256: String, publishedAt: Date) {
        self.schemaVersion = schemaVersion
        self.contentVersion = contentVersion
        self.minAppVersion = minAppVersion
        self.packURL = packURL
        self.sha256 = sha256
        self.publishedAt = publishedAt
    }
}

public enum ContentMethod: String, CaseIterable, Equatable, Hashable, Sendable {
    case breathing
    case sensoryGrounding = "sensory_grounding"
    case bodyRelease = "body_release"
    case emotionLabeling = "emotion_labeling"
    case cognitiveCalibration = "cognitive_calibration"
    case selfCompassion = "self_compassion"
    case microActionConnection = "micro_action_connection"
    case easternThought = "eastern_thought"

    public var wireName: String { rawValue }
}

public enum MomentTemplate: String, CaseIterable, Equatable, Hashable, Sendable {
    case breathOrb = "breath_orb"
    case sensoryFocus = "sensory_focus"
    case bodyRelease = "body_release"
    case reflection
    case wisdom
    case videoPlayer = "video_player"
    case audioPlayer = "audio_player"
    case guidedExperience = "guided_experience"

    public var wireName: String { rawValue }
}

public enum ContentFormat: String, CaseIterable, Equatable, Hashable, Sendable {
    case breathing
    case text
    case video
    case audio
    case experience

    public var wireName: String { rawValue }

    public static let v3: Set<ContentFormat> = [.breathing, .text, .video, .audio]
    public static let v4: Set<ContentFormat> = [.breathing, .text, .video, .audio, .experience]
}

public struct DailyPoolPolicy: Equatable, Sendable {
    public var minItems: Int
    public var maxItems: Int
    public var formatWeights: [ContentFormat: Double]
    public var avoidSingleFormat: Bool
    public var policyVersion: Int
    public var maxPerFormat: [ContentFormat: Int]

    public init(
        minItems: Int,
        maxItems: Int,
        formatWeights: [ContentFormat: Double],
        avoidSingleFormat: Bool,
        policyVersion: Int,
        maxPerFormat: [ContentFormat: Int] = [:]
    ) {
        self.minItems = minItems
        self.maxItems = maxItems
        self.formatWeights = formatWeights
        self.avoidSingleFormat = avoidSingleFormat
        self.policyVersion = policyVersion
        self.maxPerFormat = maxPerFormat
    }
}

public struct MediaAsset: Equatable, Sendable {
    public var mediaURL: String
    public var mimeType: String
    public var durationSeconds: Int
    public var byteSize: Int64
    public var sha256: String
    public var posterURL: String?
    public var artworkURL: String?
    public var width: Int?
    public var height: Int?
    public var subtitleURL: String?
    public var transcript: String?
    public var clipStartMs: Int64?
    public var clipEndMs: Int64?

    public init(
        mediaURL: String,
        mimeType: String,
        durationSeconds: Int,
        byteSize: Int64,
        sha256: String,
        posterURL: String? = nil,
        artworkURL: String? = nil,
        width: Int? = nil,
        height: Int? = nil,
        subtitleURL: String? = nil,
        transcript: String? = nil,
        clipStartMs: Int64? = nil,
        clipEndMs: Int64? = nil
    ) {
        self.mediaURL = mediaURL
        self.mimeType = mimeType
        self.durationSeconds = durationSeconds
        self.byteSize = byteSize
        self.sha256 = sha256
        self.posterURL = posterURL
        self.artworkURL = artworkURL
        self.width = width
        self.height = height
        self.subtitleURL = subtitleURL
        self.transcript = transcript
        self.clipStartMs = clipStartMs
        self.clipEndMs = clipEndMs
    }
}

public struct Source: Equatable, Sendable {
    public var title: String
    public var originalText: String
    public var citation: String
    public var rights: String
    public var modernNote: String?
    public var url: String?

    public init(title: String, originalText: String, citation: String, rights: String, modernNote: String? = nil, url: String? = nil) {
        self.title = title
        self.originalText = originalText
        self.citation = citation
        self.rights = rights
        self.modernNote = modernNote
        self.url = url
    }
}

public struct TypeWeights: Equatable, Sendable {
    public var breathing: Double
    public var reflection: Double

    public init(breathing: Double, reflection: Double) {
        self.breathing = breathing
        self.reflection = reflection
    }
}

public struct BreathingBody: Equatable, Sendable {
    public var inhaleSeconds: Int
    public var holdSeconds: Int
    public var exhaleSeconds: Int
    public var inhaleText: String
    public var exhaleText: String
    public var supportText: String
    public var mainText: String
    public var instructionText: String
    public var cycles: Int

    public init(
        inhaleSeconds: Int,
        holdSeconds: Int = 0,
        exhaleSeconds: Int,
        inhaleText: String,
        exhaleText: String,
        supportText: String,
        mainText: String,
        instructionText: String,
        cycles: Int = 4
    ) {
        self.inhaleSeconds = inhaleSeconds
        self.holdSeconds = holdSeconds
        self.exhaleSeconds = exhaleSeconds
        self.inhaleText = inhaleText
        self.exhaleText = exhaleText
        self.supportText = supportText
        self.mainText = mainText
        self.instructionText = instructionText
        self.cycles = cycles
    }
}

public struct GuidedBody: Equatable, Sendable {
    public var conceptMark: String?
    public var mainText: String
    public var groundingText: String
    public var source: Source?
    public var instructionText: String
    public var supportText: String?

    public init(conceptMark: String?, mainText: String, groundingText: String, source: Source?, instructionText: String, supportText: String?) {
        self.conceptMark = conceptMark
        self.mainText = mainText
        self.groundingText = groundingText
        self.source = source
        self.instructionText = instructionText
        self.supportText = supportText
    }
}

public struct MediaBody: Equatable, Sendable {
    public var title: String
    public var lead: String?
    public var media: MediaAsset
    public var source: Source?
    public var rights: String
    public var modernNote: String?

    public init(title: String, lead: String?, media: MediaAsset, source: Source?, rights: String, modernNote: String?) {
        self.title = title
        self.lead = lead
        self.media = media
        self.source = source
        self.rights = rights
        self.modernNote = modernNote
    }
}

public struct ExperienceBeat: Equatable, Sendable {
    public var atSeconds: Int
    public var text: String
}

public struct CausalNode: Equatable, Sendable {
    public var id: String
    public var label: String
}

public struct CausalEdge: Equatable, Sendable {
    public var from: String
    public var to: String
}

public enum ExperiencePayload: Equatable, Sendable {
    case progressiveText(durationSeconds: Int, beats: [ExperienceBeat])
    case causalLoop(durationSeconds: Int, nodes: [CausalNode], edges: [CausalEdge], fadeEdgeIndex: Int)
    case hapticGround(durationSeconds: Int, patternId: String, fallbackVisualId: String)
    case quietField(durationSeconds: Int, visualPresetId: String)
    case phenomenologyProbe(durationSeconds: Int, beats: [ExperienceBeat])

    public var durationSeconds: Int {
        switch self {
        case .progressiveText(let duration, _),
             .causalLoop(let duration, _, _, _),
             .hapticGround(let duration, _, _),
             .quietField(let duration, _),
             .phenomenologyProbe(let duration, _):
            return duration
        }
    }
}

public enum ItemPayload: Equatable, Sendable {
    case breathing(BreathingBody)
    case guided(GuidedBody)
    case media(MediaBody)
    case experience(ExperiencePayload)
    case unsupported(remoteType: String)
}

public struct ContentItem: Equatable, Sendable, Identifiable {
    public var id: String
    public var format: ContentFormat
    public var enabled: Bool
    public var validFrom: Date
    public var validUntil: Date?
    public var tags: [String]
    public var paletteId: String?
    public var revision: Int
    public var template: MomentTemplate?
    public var method: ContentMethod
    public var intensity: String
    public var durationSeconds: Int
    public var randomSafe: Bool
    public var visualAnchorId: String?
    public var payload: ItemPayload

    public init(
        id: String,
        format: ContentFormat,
        enabled: Bool,
        validFrom: Date,
        validUntil: Date?,
        tags: [String],
        paletteId: String?,
        revision: Int,
        template: MomentTemplate?,
        method: ContentMethod,
        intensity: String,
        durationSeconds: Int,
        randomSafe: Bool,
        visualAnchorId: String?,
        payload: ItemPayload
    ) {
        self.id = id
        self.format = format
        self.enabled = enabled
        self.validFrom = validFrom
        self.validUntil = validUntil
        self.tags = tags
        self.paletteId = paletteId
        self.revision = revision
        self.template = template
        self.method = method
        self.intensity = intensity
        self.durationSeconds = durationSeconds
        self.randomSafe = randomSafe
        self.visualAnchorId = visualAnchorId
        self.payload = payload
    }

    public var states: [String] { tags }

    public var isUnsupported: Bool {
        if case .unsupported = payload { return true }
        return false
    }
}

public struct ContentPack: Equatable, Sendable {
    public var schemaVersion: Int
    public var contentVersion: String
    public var typeWeights: TypeWeights
    public var items: [ContentItem]
    public var methodWeights: [ContentMethod: Double]
    public var packId: String?
    public var generatedAt: Date?
    public var dailyPool: DailyPoolPolicy?

    public init(
        schemaVersion: Int,
        contentVersion: String,
        typeWeights: TypeWeights,
        items: [ContentItem],
        methodWeights: [ContentMethod: Double],
        packId: String? = nil,
        generatedAt: Date? = nil,
        dailyPool: DailyPoolPolicy? = nil
    ) {
        self.schemaVersion = schemaVersion
        self.contentVersion = contentVersion
        self.typeWeights = typeWeights
        self.items = items
        self.methodWeights = methodWeights
        self.packId = packId
        self.generatedAt = generatedAt
        self.dailyPool = dailyPool
    }
}

public struct LocalDate: Hashable, Comparable, CustomStringConvertible, Sendable {
    public var year: Int
    public var month: Int
    public var day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public var description: String {
        String(format: "%04d-%02d-%02d", year, month, day)
    }

    public static func < (lhs: LocalDate, rhs: LocalDate) -> Bool {
        if lhs.year != rhs.year { return lhs.year < rhs.year }
        if lhs.month != rhs.month { return lhs.month < rhs.month }
        return lhs.day < rhs.day
    }

    public func addingDays(_ days: Int) -> LocalDate {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0) ?? .gmt
        var components = DateComponents()
        components.year = year
        components.month = month
        components.day = day
        components.hour = 12
        guard let date = calendar.date(from: components), let shifted = calendar.date(byAdding: .day, value: days, to: date) else {
            return self
        }
        return LocalDate(date: shifted, timeZone: calendar.timeZone)
    }

    public init(date: Date, timeZone: TimeZone) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        year = parts.year ?? 1970
        month = parts.month ?? 1
        day = parts.day ?? 1
    }

    /// Android eligibility uses 12:00 UTC of the local calendar date, not local noon.
    public var eligibilityInstant: Date {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0) ?? .gmt
        var components = DateComponents()
        components.calendar = calendar
        components.timeZone = calendar.timeZone
        components.year = year
        components.month = month
        components.day = day
        components.hour = 12
        return calendar.date(from: components) ?? Date(timeIntervalSince1970: 0)
    }
}

public struct DailyPoolSnapshot: Equatable, Sendable {
    public var localDate: LocalDate
    public var contentVersion: String
    public var packId: String
    public var policyVersion: Int
    public var targetSize: Int
    public var itemIds: [String]
    public var displayOrder: [String]
    public var cursor: Int
    public var round: Int

    public init(
        localDate: LocalDate,
        contentVersion: String,
        packId: String,
        policyVersion: Int,
        targetSize: Int,
        itemIds: [String],
        displayOrder: [String],
        cursor: Int,
        round: Int
    ) {
        self.localDate = localDate
        self.contentVersion = contentVersion
        self.packId = packId
        self.policyVersion = policyVersion
        self.targetSize = targetSize
        self.itemIds = itemIds
        self.displayOrder = displayOrder
        self.cursor = cursor
        self.round = round
    }
}

public struct DailyDeck: Equatable, Sendable {
    public var items: [ContentItem]
    public var currentIndex: Int
    public var snapshot: DailyPoolSnapshot

    public init(items: [ContentItem], currentIndex: Int, snapshot: DailyPoolSnapshot) {
        self.items = items
        self.currentIndex = currentIndex
        self.snapshot = snapshot
    }

    public var currentItem: ContentItem? {
        items.indices.contains(currentIndex) ? items[currentIndex] : nil
    }
}
