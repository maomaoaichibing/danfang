import Foundation

public struct ValidationError: Equatable, Sendable {
    public var code: String
    public var path: String
    public var message: String

    public init(code: String, path: String, message: String) {
        self.code = code
        self.path = path
        self.message = message
    }
}

public enum ValidationResult: Equatable, Sendable {
    case valid
    case invalid([ValidationError])

    public var primaryCode: String? {
        if case .invalid(let errors) = self { return errors.first?.code }
        return nil
    }
}

public enum ContentValidator {
    private static let versionPattern = #"^[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+$"#
    private static let sha256Pattern = #"^[0-9a-f]{64}$"#
    private static let allowedPalettes: Set<String> = [
        "warm-paper-sage", "warm-paper-ink", "warm-paper-stone", "warm-paper-mist",
    ]
    private static let allowedRights: Set<String> = ["public_domain", "licensed", "original", "owned"]
    private static let allowedStates: Set<String> = [
        "tension", "rumination", "loss_of_control", "uncertainty", "self_criticism", "fatigue", "loneliness",
    ]
    private static let allowedVisualAnchors: Set<String> = [
        "breath-orb", "three-soft-dots", "soft-jaw-line", "soft-cloud", "split-lines", "warm-glow",
        "small-clear-space", "soft-ripple", "quiet-line", "video-frame", "brand-breath-ring",
    ]
    private static let allowedQuietFieldPresets: Set<String> = ["single-ripple", "slow-light-field"]

    public static func validatePack(
        _ pack: ContentPack,
        expectedVersion: String?,
        appVersion: Int,
        now: Date,
        allowedCleartextMediaHosts: Set<String> = [],
        allowedMediaHosts: Set<String> = []
    ) -> ValidationResult {
        var errors: [ValidationError] = []
        func add(_ code: String, _ path: String, _ message: String) {
            errors.append(ValidationError(code: code, path: path, message: message))
        }
        if ![1, 2, 3, 4].contains(pack.schemaVersion) {
            add("unsupported_schema", "$pack.schemaVersion", "must be 1, 2, 3, or 4")
        }
        if pack.contentVersion.range(of: versionPattern, options: .regularExpression) == nil {
            add("invalid_content_version", "$pack.contentVersion", "invalid version")
        }
        if let expectedVersion, pack.contentVersion != expectedVersion {
            add("content_version_mismatch", "$pack.contentVersion", "does not match manifest")
        }
        if appVersion < 1 { add("invalid_app_version", "$appVersion", "must be positive") }
        if pack.schemaVersion == 2 && appVersion < 2 { add("incompatible_app_version", "$appVersion", "schema 2 requires app version 2") }
        if pack.schemaVersion == 3 && appVersion < 3 { add("incompatible_app_version", "$appVersion", "schema 3 requires app version 3") }
        if pack.schemaVersion == 4 && appVersion < 4 { add("incompatible_app_version", "$appVersion", "schema 4 requires app version 4") }

        switch pack.schemaVersion {
        case 4:
            validateV4(pack, now, allowedCleartextMediaHosts, allowedMediaHosts, add)
        case 3:
            validateV3(pack, now, allowedCleartextMediaHosts, allowedMediaHosts, add)
        case 2:
            validateV2(pack, now, add)
        case 1:
            validateV1(pack, now, add)
        default:
            break
        }
        return errors.isEmpty ? .valid : .invalid(errors)
    }

    private static func validateV1(_ pack: ContentPack, _ now: Date, _ add: (String, String, String) -> Void) {
        let weights = [pack.typeWeights.breathing, pack.typeWeights.reflection]
        if weights.contains(where: { !$0.isFinite || !(0...1).contains($0) }) || abs(weights.reduce(0, +) - 1) > 1e-9 {
            add("invalid_type_weights", "$pack.selectionPolicy.typeWeights", "must sum to 1")
        }
        if pack.items.isEmpty { add("empty_pack", "$pack.items", "must contain items") }
        var seen: Set<String> = []
        for (index, item) in pack.items.enumerated() {
            let path = "$pack.items[\(index)]"
            if !seen.insert(item.id).inserted { add("duplicate_item_id", "\(path).id", item.id) }
            if item.id.isBlank { add("invalid_item_id", "\(path).id", "must not be empty") }
            if let until = item.validUntil, item.validFrom >= until {
                add("invalid_validity_window", path, "validFrom must precede validUntil")
            }
            switch item.payload {
            case .breathing(let body):
                validateBreathing(body, item, path, add)
            case .guided(let body):
                validateReflection(body, item, path, add)
            default:
                break
            }
        }
        let hasEligible = pack.items.contains { item in
            !item.isUnsupported && item.enabled && item.validFrom <= now && (item.validUntil == nil || (item.validUntil ?? now) > now)
        }
        if !hasEligible { add("no_supported_eligible_items", "$pack.items", "no supported item is currently eligible") }
    }

    private static func validateV2(_ pack: ContentPack, _ now: Date, _ add: (String, String, String) -> Void) {
        let weights = pack.methodWeights
        let values = ContentMethod.allCases.map { weights[$0] ?? .nan }
        if Set(weights.keys) != Set(ContentMethod.allCases) || values.contains(where: { !$0.isFinite || !(0...1).contains($0) }) || abs(values.reduce(0, +) - 1) > 1e-9 {
            add("invalid_method_weights", "$pack.selectionPolicy.methodWeights", "must contain eight weights summing to 1")
        }
        if pack.items.isEmpty { add("empty_pack", "$pack.items", "must contain items") }
        var seen: Set<String> = []
        var eligibleMethods: Set<ContentMethod> = []
        for (index, item) in pack.items.enumerated() {
            let path = "$pack.items[\(index)]"
            if !seen.insert(item.id).inserted { add("duplicate_item_id", "\(path).id", item.id) }
            if item.id.isBlank { add("invalid_item_id", "\(path).id", "must not be empty") }
            if item.isUnsupported {
                let remote = if case .unsupported(let remoteType) = item.payload { remoteType } else { "" }
                add("unsupported_template", "\(path).template", remote)
            } else {
                validateV2Item(item, path, now, add)
                if item.enabled && item.randomSafe && item.validFrom <= now && (item.validUntil.map { $0 > now } ?? true) {
                    eligibleMethods.insert(item.method)
                }
            }
        }
        if eligibleMethods.isEmpty {
            add("no_random_safe_items", "$pack.items", "no eligible random-safe items")
        } else {
            for method in ContentMethod.allCases where (weights[method] ?? 0) > 0 && !eligibleMethods.contains(method) {
                add("missing_weighted_method", "$pack.items", "\(method.wireName) has positive weight")
            }
        }
    }

    private static func validateV3(
        _ pack: ContentPack,
        _ now: Date,
        _ cleartext: Set<String>,
        _ mediaHosts: Set<String>,
        _ add: (String, String, String) -> Void
    ) {
        if pack.packId?.isBlank != false { add("invalid_pack_id", "$pack.packId", "must not be empty") }
        if pack.generatedAt == nil { add("invalid_generated_at", "$pack.generatedAt", "is required") }
        if let policy = pack.dailyPool {
            validateDailyPoolPolicy(policy, ContentFormat.v3, add)
        } else {
            add("missing_daily_pool", "$pack.dailyPool", "is required")
        }
        validateItems(pack, now, cleartext, mediaHosts, false, add)
    }

    private static func validateV4(
        _ pack: ContentPack,
        _ now: Date,
        _ cleartext: Set<String>,
        _ mediaHosts: Set<String>,
        _ add: (String, String, String) -> Void
    ) {
        if pack.packId?.isBlank != false { add("invalid_pack_id", "$pack.packId", "must not be empty") }
        if pack.generatedAt == nil { add("invalid_generated_at", "$pack.generatedAt", "is required") }
        if let policy = pack.dailyPool {
            validateDailyPoolPolicy(policy, ContentFormat.v4, add)
        } else {
            add("missing_daily_pool", "$pack.dailyPool", "is required")
        }
        validateItems(pack, now, cleartext, mediaHosts, true, add)
    }

    private static func validateItems(
        _ pack: ContentPack,
        _ now: Date,
        _ cleartext: Set<String>,
        _ mediaHosts: Set<String>,
        _ allowExperience: Bool,
        _ add: (String, String, String) -> Void
    ) {
        if pack.items.isEmpty { add("empty_pack", "$pack.items", "must contain items") }
        var seen: Set<String> = []
        var eligible = 0
        for (index, item) in pack.items.enumerated() {
            let path = "$pack.items[\(index)]"
            if !seen.insert(item.id).inserted { add("duplicate_item_id", "\(path).id", item.id) }
            if item.id.isBlank { add("invalid_item_id", "\(path).id", "must not be empty") }
            switch item.payload {
            case .unsupported(let remote):
                add("unsupported_template", "\(path).template", remote)
            case .experience(let payload):
                if allowExperience {
                    if let until = item.validUntil, until <= now { add("item_expired", "\(path).validUntil", "item expired") }
                    validateExperience(item, payload, path, add)
                } else {
                    add("unsupported_template", "\(path).template", item.template?.wireName ?? "guided_experience")
                }
            case .media:
                validateV3Media(item, path, now, cleartext, mediaHosts, add)
            default:
                validateV2Item(item, path, now, add)
            }
            if !item.isUnsupported && item.enabled && item.randomSafe && item.validFrom <= now && (item.validUntil.map { $0 > now } ?? true) {
                eligible += 1
            }
        }
        if eligible == 0 { add("no_random_safe_items", "$pack.items", "no eligible random-safe items") }
    }

    private static func validateDailyPoolPolicy(_ policy: DailyPoolPolicy, _ expected: Set<ContentFormat>, _ add: (String, String, String) -> Void) {
        if !(3...7).contains(policy.minItems) || !(3...7).contains(policy.maxItems) || policy.minItems > policy.maxItems {
            add("invalid_daily_pool_range", "$pack.dailyPool", "must satisfy 3 <= min <= max <= 7")
        }
        if policy.policyVersion < 1 { add("invalid_policy_version", "$pack.dailyPool.policyVersion", "must be positive") }
        let weights = policy.formatWeights
        if Set(weights.keys) != expected || weights.values.contains(where: { !$0.isFinite || $0 < 0 }) || !weights.values.contains(where: { $0 > 0 }) {
            add("invalid_format_weights", "$pack.dailyPool.formatWeights", "invalid weights")
        }
        if policy.maxPerFormat.values.contains(where: { !(1...policy.maxItems).contains($0) }) {
            add("invalid_format_cap", "$pack.dailyPool.maxPerFormat", "invalid caps")
        }
    }

    private static func validateV3Media(
        _ item: ContentItem,
        _ path: String,
        _ now: Date,
        _ cleartext: Set<String>,
        _ mediaHosts: Set<String>,
        _ add: (String, String, String) -> Void
    ) {
        guard case .media(let body) = item.payload else { return }
        if item.revision < 1 { add("invalid_revision", "\(path).revision", "must be positive") }
        if !(1...3).contains(item.states.count) || item.states.contains(where: { !allowedStates.contains($0) }) {
            add("invalid_states", "\(path).states", "invalid states")
        }
        if item.intensity != "gentle" { add("invalid_intensity", "\(path).intensity", "must be gentle") }
        if item.durationSeconds <= 0 { add("invalid_duration", "\(path).durationSeconds", "must be positive") }
        if let until = item.validUntil, item.validFrom >= until { add("invalid_validity_window", path, "invalid window") }
        if let until = item.validUntil, until <= now { add("item_expired", "\(path).validUntil", "item expired") }
        validatePalette(item, path, add)
        if let anchor = item.visualAnchorId, !allowedVisualAnchors.contains(anchor) {
            add("unknown_visual_anchor", "\(path).presentation.visualAnchorId", anchor)
        } else if item.visualAnchorId == nil {
            add("unknown_visual_anchor", "\(path).presentation.visualAnchorId", "")
        }
        if body.title.isBlank { add("empty_media_title", "\(path).content.title", "must not be empty") }
        if let lead = body.lead, lead.isBlank { add("empty_media_lead", "\(path).content.lead", "must be null or non-empty") }
        if !allowedRights.contains(body.rights) { add("invalid_media_rights", "\(path).content.rights", body.rights) }
        if let source = body.source, source.title.isBlank || !isHTTPS(source.url) {
            add("incomplete_media_source", "\(path).content.source", "title and https url required")
        }
        let media = body.media
        if let code = mediaURLError(media.mediaURL, cleartext, mediaHosts) {
            add(code, "\(path).content.media.mediaUrl", "must use an approved media host")
        }
        if media.durationSeconds <= 0 { add("invalid_media_duration", "\(path).content.media.durationSeconds", "must be positive") }
        if media.byteSize <= 0 { add("invalid_media_size", "\(path).content.media.byteSize", "must be positive") }
        if media.sha256.range(of: sha256Pattern, options: .regularExpression) == nil {
            add("invalid_media_sha256", "\(path).content.media.sha256", "invalid sha")
        }
        let clipStart = media.clipStartMs
        let clipEnd = media.clipEndMs
        let clipIsComplete = clipStart != nil && clipEnd != nil
        let clipIsValid = clipIsComplete && (clipStart ?? -1) >= 0 && (clipEnd ?? 0) > (clipStart ?? 0) && (clipEnd ?? 0) <= Int64(media.durationSeconds) * 1000
        if (clipStart == nil) != (clipEnd == nil) || (clipIsComplete && !clipIsValid) {
            add("invalid_media_clip", "\(path).content.media", "clip must be complete, ordered, and inside the asset")
        } else if clipIsValid, let clipStart, let clipEnd {
            let clipDuration = Int((clipEnd - clipStart + 999) / 1000)
            if item.durationSeconds != clipDuration {
                add("media_duration_mismatch", "\(path).durationSeconds", "must match the rounded-up clip duration")
            }
        } else if item.durationSeconds != media.durationSeconds {
            add("media_duration_mismatch", "\(path).content.media.durationSeconds", "must match")
        }
        for url in [media.posterURL, media.artworkURL, media.subtitleURL].compactMap({ $0 }) {
            if let code = mediaURLError(url, cleartext, mediaHosts) {
                add(code, "\(path).content.media", "must use an approved media host")
            }
        }
        if item.format == .video {
            if item.template != .videoPlayer { add("template_format_mismatch", "\(path).template", "video") }
            if media.mimeType != "video/mp4" { add("unsupported_media_mime", "\(path).content.media.mimeType", media.mimeType) }
            if media.posterURL == nil { add("missing_video_poster", "\(path).content.media.posterUrl", "required") }
            if media.width == nil || media.height == nil {
                add("missing_video_dimensions", "\(path).content.media", "required")
            } else if (media.width ?? 0) <= 0 || (media.height ?? 0) <= 0 {
                add("invalid_video_dimensions", "\(path).content.media", "must be positive")
            }
        } else if item.format == .audio {
            if item.template != .audioPlayer { add("template_format_mismatch", "\(path).template", "audio") }
            if !["audio/mp4", "audio/mpeg"].contains(media.mimeType) {
                add("unsupported_media_mime", "\(path).content.media.mimeType", media.mimeType)
            }
        }
    }

    private static func validateV2Item(_ item: ContentItem, _ path: String, _ now: Date, _ add: (String, String, String) -> Void) {
        if item.revision < 1 { add("invalid_revision", "\(path).revision", "must be positive") }
        if !(1...3).contains(item.states.count) || item.states.contains(where: { !allowedStates.contains($0) }) {
            add("invalid_states", "\(path).states", "must contain one to three supported states")
        }
        if item.intensity != "gentle" { add("invalid_intensity", "\(path).intensity", "must be gentle") }
        if !(10...300).contains(item.durationSeconds) { add("invalid_duration", "\(path).durationSeconds", "must be 10..300") }
        if let until = item.validUntil, item.validFrom >= until { add("invalid_validity_window", path, "validFrom must precede validUntil") }
        if let until = item.validUntil, until <= now { add("item_expired", "\(path).validUntil", "item has expired") }
        validatePalette(item, path, add)
        if item.visualAnchorId == nil || !allowedVisualAnchors.contains(item.visualAnchorId ?? "") {
            add("unknown_visual_anchor", "\(path).presentation.visualAnchorId", item.visualAnchorId ?? "")
        }
        switch item.payload {
        case .breathing(let body):
            validateV2Breathing(body, item, path, add)
        case .guided(let body):
            validateV2Guided(body, item, path, add)
        default:
            break
        }
    }

    private static func validateV2Copy(_ main: String, _ instruction: String, _ support: String?, _ path: String, _ add: (String, String, String) -> Void) {
        if main.isBlank { add("empty_main_text", "\(path).content.mainText", "must not be empty") }
        if main.count > 48 { add("main_text_too_long", "\(path).content.mainText", "maximum is 48") }
        if instruction.isBlank { add("empty_instruction_text", "\(path).content.instructionText", "must not be empty") }
        if let support, support.isBlank { add("empty_support_text", "\(path).content.supportText", "must be null or non-empty") }
    }

    private static func validateV2Breathing(_ body: BreathingBody, _ item: ContentItem, _ path: String, _ add: (String, String, String) -> Void) {
        validateV2Copy(body.mainText, body.instructionText, body.supportText, path, add)
        if item.template != .breathOrb { add("template_payload_mismatch", "\(path).template", item.template?.wireName ?? "") }
        if !(3...6).contains(body.inhaleSeconds) { add("invalid_breathing_duration", "\(path).content.inhaleSeconds", "out of range") }
        if !(4...8).contains(body.exhaleSeconds) || body.exhaleSeconds < body.inhaleSeconds {
            add("invalid_breathing_duration", "\(path).content.exhaleSeconds", "out of range")
        }
        if !(0...2).contains(body.holdSeconds) { add("invalid_breathing_hold", "\(path).content.holdSeconds", "must be 0..2") }
        if !(1...12).contains(body.cycles) { add("invalid_cycles", "\(path).content.cycles", "must be 1..12") }
        if body.inhaleText.isBlank || body.exhaleText.isBlank { add("empty_breathing_text", "\(path).content", "phase text is required") }
    }

    private static func validateV2Guided(_ body: GuidedBody, _ item: ContentItem, _ path: String, _ add: (String, String, String) -> Void) {
        validateV2Copy(body.mainText, body.instructionText, body.supportText, path, add)
        if item.template == .breathOrb { add("template_payload_mismatch", "\(path).template", item.template?.wireName ?? "") }
        if let source = body.source {
            if [source.title, source.originalText, source.citation, source.rights].contains(where: \.isBlank) {
                add("incomplete_source", "\(path).source", "all source fields are required")
            }
            if !allowedRights.contains(source.rights) { add("invalid_source_rights", "\(path).source.rights", source.rights) }
        }
    }

    private static func validateBreathing(_ body: BreathingBody, _ item: ContentItem, _ path: String, _ add: (String, String, String) -> Void) {
        validatePalette(item, path, add)
        if !(3...6).contains(body.inhaleSeconds) { add("invalid_breathing_duration", "\(path).payload.inhaleSeconds", "out of range") }
        if !(4...8).contains(body.exhaleSeconds) || body.exhaleSeconds < body.inhaleSeconds {
            add("invalid_breathing_duration", "\(path).payload.exhaleSeconds", "out of range")
        }
        if body.holdSeconds != 0 { add("invalid_breathing_hold", "\(path).payload.holdSeconds", "v1 does not support holds") }
        for (field, value) in [("inhaleText", body.inhaleText), ("exhaleText", body.exhaleText), ("supportText", body.supportText)] where value.isBlank {
            add("empty_breathing_text", "\(path).payload.\(field)", "must not be empty")
        }
    }

    private static func validateReflection(_ body: GuidedBody, _ item: ContentItem, _ path: String, _ add: (String, String, String) -> Void) {
        validatePalette(item, path, add)
        if body.mainText.isBlank { add("empty_main_text", "\(path).payload.mainText", "must not be empty") }
        if body.mainText.count > 48 { add("main_text_too_long", "\(path).payload.mainText", "maximum is 48") }
        if body.groundingText.isBlank { add("empty_grounding_text", "\(path).payload.groundingText", "must not be empty") }
        if body.groundingText.count > 28 { add("grounding_text_too_long", "\(path).payload.groundingText", "maximum is 28") }
        if let mark = body.conceptMark, mark.trimmingCharacters(in: .whitespacesAndNewlines).count > 2 {
            add("concept_mark_too_long", "\(path).payload.conceptMark", "maximum is 2")
        }
        if let source = body.source {
            if [source.title, source.originalText, source.citation, source.rights].contains(where: \.isBlank) {
                add("incomplete_source", "\(path).payload.source", "all source fields are required")
            }
            if !allowedRights.contains(source.rights) { add("invalid_source_rights", "\(path).payload.source.rights", source.rights) }
        }
    }

    private static func validateExperience(_ item: ContentItem, _ experience: ExperiencePayload, _ path: String, _ add: (String, String, String) -> Void) {
        if item.revision < 1 { add("invalid_revision", "\(path).revision", "must be positive") }
        if !(1...3).contains(item.states.count) || item.states.contains(where: { !allowedStates.contains($0) }) {
            add("invalid_states", "\(path).states", "must contain one to three supported states")
        }
        if item.intensity != "gentle" { add("invalid_intensity", "\(path).intensity", "must be gentle") }
        if !(20...120).contains(item.durationSeconds) { add("invalid_experience_duration", "\(path).durationSeconds", "must be 20..120") }
        if let until = item.validUntil, item.validFrom >= until { add("invalid_validity_window", path, "validFrom must precede validUntil") }
        validatePalette(item, path, add)
        if item.visualAnchorId == nil || !allowedVisualAnchors.contains(item.visualAnchorId ?? "") {
            add("unknown_visual_anchor", "\(path).presentation.visualAnchorId", item.visualAnchorId ?? "")
        }
        if experience.durationSeconds != item.durationSeconds {
            add("invalid_experience_duration", "\(path).experience.durationSeconds", "must match item durationSeconds")
        }
        switch experience {
        case .progressiveText(_, let beats), .phenomenologyProbe(_, let beats):
            let times = beats.map(\.atSeconds)
            if !(2...3).contains(beats.count) || times != times.sorted() || Set(times).count != times.count || times.contains(where: { !(0..<experience.durationSeconds).contains($0) }) || beats.contains(where: { $0.text.isBlank }) {
                add("invalid_experience_timeline", "\(path).experience.beats", "requires two or three ordered beats inside the duration")
            }
        case .causalLoop(_, let nodes, let edges, let fade):
            let ids = nodes.map(\.id)
            let validNodes = (3...5).contains(nodes.count) && Set(ids).count == ids.count && nodes.allSatisfy { !$0.id.isBlank && !$0.label.isBlank }
            let validEdges = !edges.isEmpty && edges.allSatisfy { ids.contains($0.from) && ids.contains($0.to) } && edges.indices.contains(fade)
            if !validNodes || !validEdges { add("invalid_experience_timeline", "\(path).experience", "invalid causal loop") }
        case .hapticGround(_, let pattern, let fallback):
            if pattern != "ground-pulse-01" || fallback != "soft-ground-dot" {
                add("unsupported_experience_asset", "\(path).experience", "must use built-in assets")
            }
        case .quietField(_, let preset):
            if !allowedQuietFieldPresets.contains(preset) {
                add("unsupported_experience_asset", "\(path).experience.visualPresetId", preset)
            }
        }
    }

    private static func validatePalette(_ item: ContentItem, _ path: String, _ add: (String, String, String) -> Void) {
        if !allowedPalettes.contains(item.paletteId ?? "") {
            add("unknown_palette", "\(path).presentation.paletteId", item.paletteId ?? "")
        }
    }

    private static func isHTTPS(_ value: String?) -> Bool {
        guard let value, let parts = urlParts(value) else { return false }
        return parts.scheme == "https"
    }

    private static func mediaURLError(_ value: String?, _ cleartext: Set<String>, _ mediaHosts: Set<String>) -> String? {
        guard let value, let parts = urlParts(value) else { return "invalid_media_url" }
        let schemeAllowed = parts.scheme == "https" || (parts.scheme == "http" && cleartext.contains(parts.host))
        if !schemeAllowed { return "invalid_media_url" }
        if !mediaHosts.isEmpty && !mediaHosts.contains(parts.host) { return "unapproved_media_host" }
        return nil
    }

    private static func urlParts(_ value: String) -> (scheme: String, host: String)? {
        guard let components = URLComponents(string: value),
              let scheme = components.scheme?.lowercased(),
              let host = components.url?.host?.lowercased(),
              !host.isEmpty
        else { return nil }
        return (scheme, host)
    }
}

extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
}
