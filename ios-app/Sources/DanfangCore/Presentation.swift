import Foundation

public enum AttributionFilter {
    /// Audio may reuse outside source material, but that name and recommendation-style credit never appear in the UI.
    public static let blockedFragments = ["北小河", "解释推荐"]

    public static func allows(_ text: String) -> Bool {
        !blockedFragments.contains(where: text.contains)
    }

    public static func display(_ text: String?) -> String? {
        guard let text else { return nil }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, allows(trimmed) else { return nil }
        return trimmed
    }
}

public func isReliableSource(_ source: Source?) -> Bool {
    guard let source else { return false }
    let required = [source.title, source.originalText, source.citation, source.rights]
    guard required.allSatisfy({ !$0.isBlank }), required.allSatisfy(AttributionFilter.allows) else { return false }
    if let note = source.modernNote, !note.isBlank, !AttributionFilter.allows(note) { return false }
    return true
}

public enum VisibleBody: Equatable, Sendable {
    case breathing(inhaleSeconds: Int, holdSeconds: Int, exhaleSeconds: Int)
    case guided(template: MomentTemplate, mainText: String, instructionText: String, visualAnchorId: String?, source: Source?)
    case audio(title: String)
    case video(title: String)
    case experience(lines: [String])
    case unavailable
}

public struct VisibleMoment: Equatable, Sendable {
    public var itemId: String
    public var paletteId: String
    public var body: VisibleBody
    /// Strings that are allowed to be drawn. Breathing is intentionally empty.
    public var visibleText: [String]

    public init(itemId: String, paletteId: String, body: VisibleBody, visibleText: [String]) {
        self.itemId = itemId
        self.paletteId = paletteId
        self.body = body
        self.visibleText = visibleText
    }
}

public enum MomentPresentation {
    public static func make(_ item: ContentItem) -> VisibleMoment {
        let palette = item.paletteId ?? "warm-paper-sage"
        switch item.payload {
        case .breathing(let body):
            guard item.template == .breathOrb else { return unavailable(item, palette) }
            return VisibleMoment(
                itemId: item.id,
                paletteId: palette,
                body: .breathing(inhaleSeconds: body.inhaleSeconds, holdSeconds: body.holdSeconds, exhaleSeconds: body.exhaleSeconds),
                visibleText: []
            )
        case .guided(let body):
            guard let template = item.template, [.sensoryFocus, .bodyRelease, .reflection, .wisdom].contains(template) else {
                return unavailable(item, palette)
            }
            let main = AttributionFilter.display(body.mainText) ?? ""
            let instruction = AttributionFilter.display(body.instructionText) ?? ""
            let source = template == .wisdom && isReliableSource(body.source) ? body.source : nil
            var text = [main, instruction].filter { !$0.isEmpty }
            if source != nil { text.append("查看原文") }
            let anchor = template == .sensoryFocus || template == .bodyRelease ? item.visualAnchorId : nil
            return VisibleMoment(itemId: item.id, paletteId: palette, body: .guided(template: template, mainText: main, instructionText: instruction, visualAnchorId: anchor, source: source), visibleText: text)
        case .media(let body):
            let title = AttributionFilter.display(body.title) ?? (item.format == .audio ? "音频" : "视频")
            if item.template == .audioPlayer && item.format == .audio {
                return VisibleMoment(itemId: item.id, paletteId: palette, body: .audio(title: title), visibleText: [title])
            }
            if item.template == .videoPlayer && item.format == .video {
                return VisibleMoment(itemId: item.id, paletteId: palette, body: .video(title: title), visibleText: [title])
            }
            return unavailable(item, palette)
        case .experience(let payload):
            let lines = experienceLines(payload).compactMap(AttributionFilter.display)
            return VisibleMoment(itemId: item.id, paletteId: palette, body: .experience(lines: lines), visibleText: lines)
        case .unsupported:
            return unavailable(item, palette)
        }
    }

    private static func unavailable(_ item: ContentItem, _ palette: String) -> VisibleMoment {
        VisibleMoment(itemId: item.id, paletteId: palette, body: .unavailable, visibleText: ["这一刻，先停一下。我们正在准备内容。"])
    }

    private static func experienceLines(_ payload: ExperiencePayload) -> [String] {
        switch payload {
        case .progressiveText(_, let beats), .phenomenologyProbe(_, let beats):
            return beats.map(\.text)
        case .causalLoop(_, let nodes, _, _):
            return nodes.map(\.label)
        case .hapticGround, .quietField:
            return []
        }
    }
}

public enum BreathingPhase: Equatable, Sendable {
    case inhale
    case hold
    case exhale

    public var accessibilityName: String {
        switch self {
        case .inhale: return "吸气"
        case .hold: return "屏息"
        case .exhale: return "呼气"
        }
    }
}

public enum BreathingPhaseController {
    public static func renderScale(elapsedMillis: Int64, inhaleSeconds: Int, exhaleSeconds: Int, holdSeconds: Int = 0) -> Double {
        let phase = phaseAt(elapsedMillis: elapsedMillis, inhaleSeconds: inhaleSeconds, exhaleSeconds: exhaleSeconds, holdSeconds: holdSeconds)
        let progress = phaseProgress(elapsedMillis: elapsedMillis, inhaleSeconds: inhaleSeconds, exhaleSeconds: exhaleSeconds, holdSeconds: holdSeconds)
        switch phase {
        case .inhale: return 0.68 + (0.32 * progress)
        case .hold: return 1
        case .exhale: return 1 - (0.32 * progress)
        }
    }

    public static func phaseAt(elapsedMillis: Int64, inhaleSeconds: Int, exhaleSeconds: Int, holdSeconds: Int = 0) -> BreathingPhase {
        let cycle = cycleMillis(inhaleSeconds, holdSeconds, exhaleSeconds)
        let position = floorMod(elapsedMillis, cycle)
        let inhaleEnd = Int64(inhaleSeconds) * 1000
        let holdEnd = inhaleEnd + Int64(holdSeconds) * 1000
        if position < inhaleEnd { return .inhale }
        if position < holdEnd { return .hold }
        return .exhale
    }

    public static func phaseProgress(elapsedMillis: Int64, inhaleSeconds: Int, exhaleSeconds: Int, holdSeconds: Int = 0) -> Double {
        let cycle = cycleMillis(inhaleSeconds, holdSeconds, exhaleSeconds)
        let position = floorMod(elapsedMillis, cycle)
        let inhaleMillis = Int64(inhaleSeconds) * 1000
        let holdEnd = inhaleMillis + Int64(holdSeconds) * 1000
        let progress: Double
        if position < inhaleMillis {
            progress = Double(position) / Double(inhaleMillis)
        } else if position < holdEnd {
            progress = 1
        } else {
            progress = Double(position - holdEnd) / Double(Int64(exhaleSeconds) * 1000)
        }
        return min(1, max(0, progress))
    }

    private static func cycleMillis(_ inhale: Int, _ hold: Int, _ exhale: Int) -> Int64 {
        Int64(inhale + hold + exhale) * 1000
    }

    private static func floorMod(_ value: Int64, _ modulus: Int64) -> Int64 {
        guard modulus > 0 else { return 0 }
        let remainder = value % modulus
        return remainder >= 0 ? remainder : remainder + modulus
    }
}

public struct CalmPalette: Equatable, Sendable {
    public var background: UInt32
    public var primaryText: UInt32
    public var secondaryText: UInt32
    public var accent: UInt32
    public var circle: UInt32

    public static func require(_ paletteId: String) -> CalmPalette {
        switch paletteId {
        case "warm-paper-ink":
            return CalmPalette(background: 0xF2EDE3, primaryText: 0x2D302F, secondaryText: 0x696C69, accent: 0x525D59, circle: 0xAEB9B4)
        case "warm-paper-stone":
            return CalmPalette(background: 0xF3EEE6, primaryText: 0x34312F, secondaryText: 0x746E68, accent: 0x766B61, circle: 0xC8BBB0)
        case "warm-paper-mist":
            return CalmPalette(background: 0xF5F0E8, primaryText: 0x303232, secondaryText: 0x707373, accent: 0x637071, circle: 0xBAC7C7)
        default:
            return CalmPalette(background: 0xF4EFE5, primaryText: 0x2F342F, secondaryText: 0x6E746D, accent: 0x65766A, circle: 0xB8C6B8)
        }
    }
}
