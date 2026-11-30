import Foundation

public enum ContentDecoder {
    public static func decodeManifest(_ data: Data) throws -> Manifest {
        let root = try objectRoot(data, "$manifest")
        let value = JSONValue.object(root)
        return Manifest(
            schemaVersion: try value.requiredInt("schemaVersion", "$manifest"),
            contentVersion: try value.requiredString("contentVersion", "$manifest"),
            minAppVersion: try value.requiredInt("minAppVersion", "$manifest"),
            packURL: try value.requiredString("packUrl", "$manifest"),
            sha256: try value.requiredString("sha256", "$manifest"),
            publishedAt: try value.requiredInstant("publishedAt", "$manifest")
        )
    }

    public static func decodePack(_ data: Data) throws -> ContentPack {
        let root = try objectRoot(data, "$pack")
        let value = JSONValue.object(root)
        let schemaVersion = try value.requiredInt("schemaVersion", "$pack")
        switch schemaVersion {
        case 1:
            return try decodeV1(value)
        case 2:
            return try decodeV2(value)
        case 3:
            return try decodeV3(value)
        case 4:
            return try decodeV4(value)
        default:
            throw ContentDecodingError(code: "unsupported_schema", path: "$pack.schemaVersion", detail: "must be 1, 2, 3, or 4, received \(schemaVersion)")
        }
    }

    private static func objectRoot(_ data: Data, _ path: String) throws -> [String: JSONValue] {
        let parsed: JSONValue
        do {
            parsed = try JSONParser.parse(data)
        } catch {
            throw ContentDecodingError(code: "invalid_json", path: path, detail: "\(error)")
        }
        guard case .object(let object) = parsed else {
            throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
        }
        return object
    }

    private static func decodeV1(_ root: JSONValue) throws -> ContentPack {
        let policy = try root.requiredObject("selectionPolicy", "$pack")
        let policyValue = JSONValue.object(policy)
        let weights = try policyValue.requiredObject("typeWeights", "$pack.selectionPolicy")
        let weightsValue = JSONValue.object(weights)
        let typeWeights = TypeWeights(
            breathing: try weightsValue.requiredDouble("breathing", "$pack.selectionPolicy.typeWeights"),
            reflection: try weightsValue.requiredDouble("reflection", "$pack.selectionPolicy.typeWeights")
        )
        let items = try root.requiredArray("items", "$pack").enumerated().map { index, element in
            try decodeV1Item(index, element)
        }
        return ContentPack(
            schemaVersion: 1,
            contentVersion: try root.requiredString("contentVersion", "$pack"),
            typeWeights: typeWeights,
            items: items,
            methodWeights: [
                .breathing: typeWeights.breathing,
                .cognitiveCalibration: typeWeights.reflection,
            ]
        )
    }

    private static func decodeV1Item(_ index: Int, _ element: JSONValue) throws -> ContentItem {
        let path = "$pack.items[\(index)]"
        guard case .object = element else {
            throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
        }
        let id = try element.requiredString("id", path)
        let type = try element.requiredString("type", path)
        let enabled = try element.requiredBool("enabled", path)
        let validFrom = try element.requiredInstant("validFrom", path)
        let validUntil = try element.optionalInstant("validUntil", path)
        let tags = try element.requiredStringList("tags", path)
        guard type == "breathing" || type == "reflection" else {
            return unsupported(id: id, remoteType: type, enabled: enabled, validFrom: validFrom, validUntil: validUntil, tags: tags)
        }
        let presentation = try element.requiredObject("presentation", path)
        let paletteId = try JSONValue.object(presentation).requiredString("paletteId", "\(path).presentation")
        let payload = try element.requiredObject("payload", path)
        let payloadValue = JSONValue.object(payload)
        if type == "breathing" {
            let support = try payloadValue.requiredString("supportText", "\(path).payload")
            return ContentItem(
                id: id,
                format: .breathing,
                enabled: enabled,
                validFrom: validFrom,
                validUntil: validUntil,
                tags: tags,
                paletteId: paletteId,
                revision: 1,
                template: .breathOrb,
                method: .breathing,
                intensity: "gentle",
                durationSeconds: 20,
                randomSafe: true,
                visualAnchorId: "breath-orb",
                payload: .breathing(BreathingBody(
                    inhaleSeconds: try payloadValue.requiredInt("inhaleSeconds", "\(path).payload"),
                    exhaleSeconds: try payloadValue.requiredInt("exhaleSeconds", "\(path).payload"),
                    inhaleText: try payloadValue.requiredString("inhaleText", "\(path).payload"),
                    exhaleText: try payloadValue.requiredString("exhaleText", "\(path).payload"),
                    supportText: support,
                    mainText: support,
                    instructionText: support
                ))
            )
        }
        let source = try payloadValue.optionalObject("source", "\(path).payload").map { object in
            try decodeSource(JSONValue.object(object), "\(path).payload.source")
        }
        let grounding = try payloadValue.requiredString("groundingText", "\(path).payload")
        return ContentItem(
            id: id,
            format: .text,
            enabled: enabled,
            validFrom: validFrom,
            validUntil: validUntil,
            tags: tags,
            paletteId: paletteId,
            revision: 1,
            template: .reflection,
            method: .cognitiveCalibration,
            intensity: "gentle",
            durationSeconds: 20,
            randomSafe: true,
            visualAnchorId: "quiet-line",
            payload: .guided(GuidedBody(
                conceptMark: try payloadValue.optionalString("conceptMark", "\(path).payload"),
                mainText: try payloadValue.requiredString("mainText", "\(path).payload"),
                groundingText: grounding,
                source: source,
                instructionText: grounding,
                supportText: nil
            ))
        )
    }

    private static func decodeV2(_ root: JSONValue) throws -> ContentPack {
        let policy = try root.requiredObject("selectionPolicy", "$pack")
        let rawWeights = try JSONValue.object(policy).requiredObject("methodWeights", "$pack.selectionPolicy")
        let weightsValue = JSONValue.object(rawWeights)
        var methodWeights: [ContentMethod: Double] = [:]
        for method in ContentMethod.allCases {
            methodWeights[method] = try weightsValue.requiredDouble(method.wireName, "$pack.selectionPolicy.methodWeights")
        }
        let breathing = methodWeights[.breathing] ?? 0
        let items = try root.requiredArray("items", "$pack").enumerated().map { index, element in
            try decodeV2Item(index, element)
        }
        return ContentPack(
            schemaVersion: 2,
            contentVersion: try root.requiredString("contentVersion", "$pack"),
            typeWeights: TypeWeights(breathing: breathing, reflection: 1 - breathing),
            items: items,
            methodWeights: methodWeights
        )
    }

    private static func decodeV2Item(_ index: Int, _ element: JSONValue) throws -> ContentItem {
        let path = "$pack.items[\(index)]"
        guard case .object = element else {
            throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
        }
        let id = try element.requiredString("id", path)
        let revision = try element.requiredInt("revision", path)
        let methodText = try element.requiredString("method", path)
        guard let method = ContentMethod(rawValue: methodText) else {
            throw ContentDecodingError(code: "unsupported_method", path: "\(path).method", detail: methodText)
        }
        let templateText = try element.requiredString("template", path)
        let template = MomentTemplate(rawValue: templateText)
        let states = try element.requiredStringList("states", path)
        let intensity = try element.requiredString("intensity", path)
        let durationSeconds = try element.requiredInt("durationSeconds", path)
        let randomSafe = try element.requiredBool("randomSafe", path)
        let enabled = try element.requiredBool("enabled", path)
        let validFrom = try element.requiredInstant("validFrom", path)
        let validUntil = try element.optionalInstant("validUntil", path)
        let presentation = try element.requiredObject("presentation", path)
        let presentationValue = JSONValue.object(presentation)
        let paletteId = try presentationValue.requiredString("paletteId", "\(path).presentation")
        let visualAnchorId = try presentationValue.requiredString("visualAnchorId", "\(path).presentation")
        guard let template else {
            return ContentItem(
                id: id,
                format: .text,
                enabled: enabled,
                validFrom: validFrom,
                validUntil: validUntil,
                tags: states,
                paletteId: paletteId,
                revision: revision,
                template: nil,
                method: method,
                intensity: intensity,
                durationSeconds: durationSeconds,
                randomSafe: randomSafe,
                visualAnchorId: visualAnchorId,
                payload: .unsupported(remoteType: templateText)
            )
        }
        let content = try element.requiredObject("content", path)
        let contentValue = JSONValue.object(content)
        let mainText = try contentValue.requiredString("mainText", "\(path).content")
        let instructionText = try contentValue.requiredString("instructionText", "\(path).content")
        let supportText = try contentValue.optionalString("supportText", "\(path).content")
        if template == .breathOrb {
            return ContentItem(
                id: id,
                format: .breathing,
                enabled: enabled,
                validFrom: validFrom,
                validUntil: validUntil,
                tags: states,
                paletteId: paletteId,
                revision: revision,
                template: template,
                method: method,
                intensity: intensity,
                durationSeconds: durationSeconds,
                randomSafe: randomSafe,
                visualAnchorId: visualAnchorId,
                payload: .breathing(BreathingBody(
                    inhaleSeconds: try contentValue.requiredInt("inhaleSeconds", "\(path).content"),
                    holdSeconds: try contentValue.optionalInt("holdSeconds", "\(path).content") ?? 0,
                    exhaleSeconds: try contentValue.requiredInt("exhaleSeconds", "\(path).content"),
                    inhaleText: try contentValue.requiredString("inhaleText", "\(path).content"),
                    exhaleText: try contentValue.requiredString("exhaleText", "\(path).content"),
                    supportText: supportText ?? "",
                    mainText: mainText,
                    instructionText: instructionText,
                    cycles: try contentValue.requiredInt("cycles", "\(path).content")
                ))
            )
        }
        let source = try element.optionalObject("source", path).map { try decodeSource(JSONValue.object($0), "\(path).source") }
        return ContentItem(
            id: id,
            format: .text,
            enabled: enabled,
            validFrom: validFrom,
            validUntil: validUntil,
            tags: states,
            paletteId: paletteId,
            revision: revision,
            template: template,
            method: method,
            intensity: intensity,
            durationSeconds: durationSeconds,
            randomSafe: randomSafe,
            visualAnchorId: visualAnchorId,
            payload: .guided(GuidedBody(
                conceptMark: nil,
                mainText: mainText,
                groundingText: instructionText,
                source: source,
                instructionText: instructionText,
                supportText: supportText
            ))
        )
    }

    private static func decodeV3(_ root: JSONValue) throws -> ContentPack {
        let policy = try root.requiredObject("dailyPool", "$pack")
        return ContentPack(
            schemaVersion: 3,
            contentVersion: try root.requiredString("contentVersion", "$pack"),
            typeWeights: TypeWeights(breathing: 0, reflection: 1),
            items: try root.requiredArray("items", "$pack").enumerated().map { try decodeV3Item($0.offset, $0.element) },
            methodWeights: [:],
            packId: try root.requiredString("packId", "$pack"),
            generatedAt: try root.requiredInstant("generatedAt", "$pack"),
            dailyPool: try decodeDailyPool(JSONValue.object(policy), ContentFormat.v3)
        )
    }

    private static func decodeV4(_ root: JSONValue) throws -> ContentPack {
        let policy = try root.requiredObject("dailyPool", "$pack")
        let items = try root.requiredArray("items", "$pack").enumerated().map { index, element -> ContentItem in
            let path = "$pack.items[\(index)]"
            guard case .object = element else {
                throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
            }
            if try element.requiredString("format", path) == ContentFormat.experience.wireName {
                return try decodeExperience(element, path)
            }
            return try decodeV3Item(index, element)
        }
        return ContentPack(
            schemaVersion: 4,
            contentVersion: try root.requiredString("contentVersion", "$pack"),
            typeWeights: TypeWeights(breathing: 0, reflection: 1),
            items: items,
            methodWeights: [:],
            packId: try root.requiredString("packId", "$pack"),
            generatedAt: try root.requiredInstant("generatedAt", "$pack"),
            dailyPool: try decodeDailyPool(JSONValue.object(policy), ContentFormat.v4)
        )
    }

    private static func decodeDailyPool(_ policy: JSONValue, _ formats: Set<ContentFormat>) throws -> DailyPoolPolicy {
        let rawWeights = try policy.requiredObject("formatWeights", "$pack.dailyPool")
        let expected = Set(formats.map(\.wireName))
        guard Set(rawWeights.keys) == expected else {
            throw ContentDecodingError(
                code: "invalid_format_weights",
                path: "$pack.dailyPool.formatWeights",
                detail: "must contain exactly the formats supported by this schema"
            )
        }
        let weightsValue = JSONValue.object(rawWeights)
        var formatWeights: [ContentFormat: Double] = [:]
        for format in formats {
            formatWeights[format] = try weightsValue.requiredDouble(format.wireName, "$pack.dailyPool.formatWeights")
        }
        var maxPerFormat: [ContentFormat: Int] = [:]
        if let caps = try policy.optionalObject("maxPerFormat", "$pack.dailyPool") {
            for (wireName, rawCap) in caps {
                guard let format = ContentFormat(rawValue: wireName), formats.contains(format) else {
                    throw ContentDecodingError(code: "invalid_format_cap", path: "$pack.dailyPool.maxPerFormat.\(wireName)", detail: "unsupported format")
                }
                guard case .number(let raw) = rawCap, !raw.contains("."), !raw.contains("e"), !raw.contains("E"), let cap = Int(raw) else {
                    throw ContentDecodingError(code: "invalid_format_cap", path: "$pack.dailyPool.maxPerFormat.\(wireName)", detail: "must be an integer")
                }
                maxPerFormat[format] = cap
            }
        }
        return DailyPoolPolicy(
            minItems: try policy.requiredInt("minItems", "$pack.dailyPool"),
            maxItems: try policy.requiredInt("maxItems", "$pack.dailyPool"),
            formatWeights: formatWeights,
            avoidSingleFormat: try policy.requiredBool("avoidSingleFormat", "$pack.dailyPool"),
            policyVersion: try policy.requiredInt("policyVersion", "$pack.dailyPool"),
            maxPerFormat: maxPerFormat
        )
    }

    private static func decodeV3Item(_ index: Int, _ element: JSONValue) throws -> ContentItem {
        let path = "$pack.items[\(index)]"
        guard case .object = element else {
            throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
        }
        let formatText = try element.requiredString("format", path)
        guard let format = ContentFormat(rawValue: formatText) else {
            throw ContentDecodingError(code: "unsupported_format", path: "\(path).format", detail: formatText)
        }
        if format == .experience {
            throw ContentDecodingError(code: "unsupported_format", path: "\(path).format", detail: formatText)
        }
        if format == .breathing || format == .text {
            let decoded = try decodeV2Item(index, element)
            if decoded.format != format {
                throw ContentDecodingError(code: "template_format_mismatch", path: "\(path).format", detail: "\(formatText) does not match \(decoded.template?.wireName ?? "unsupported")")
            }
            return decoded
        }
        let methodText = try element.requiredString("method", path)
        guard let method = ContentMethod(rawValue: methodText) else {
            throw ContentDecodingError(code: "unsupported_method", path: "\(path).method", detail: methodText)
        }
        let expectedTemplate: MomentTemplate = format == .video ? .videoPlayer : .audioPlayer
        let templateText = try element.requiredString("template", path)
        guard templateText == expectedTemplate.wireName else {
            throw ContentDecodingError(code: "template_format_mismatch", path: "\(path).template", detail: "\(templateText) does not match \(formatText)")
        }
        let presentation = try element.requiredObject("presentation", path)
        let presentationValue = JSONValue.object(presentation)
        let content = try element.requiredObject("content", path)
        let contentValue = JSONValue.object(content)
        let media = try contentValue.requiredObject("media", "\(path).content")
        let mediaValue = JSONValue.object(media)
        let rights = try contentValue.requiredString("rights", "\(path).content", allowEmpty: true)
        let source = try contentValue.optionalObject("source", "\(path).content").map { object -> Source in
            let sourceValue = JSONValue.object(object)
            return Source(
                title: try sourceValue.requiredString("title", "\(path).content.source"),
                originalText: "",
                citation: "",
                rights: rights,
                url: try sourceValue.requiredString("url", "\(path).content.source")
            )
        }
        return ContentItem(
            id: try element.requiredString("id", path),
            format: format,
            enabled: try element.requiredBool("enabled", path),
            validFrom: try element.requiredInstant("validFrom", path),
            validUntil: try element.optionalInstant("validUntil", path),
            tags: try element.requiredStringList("states", path),
            paletteId: try presentationValue.requiredString("paletteId", "\(path).presentation"),
            revision: try element.requiredInt("revision", path),
            template: expectedTemplate,
            method: method,
            intensity: try element.requiredString("intensity", path),
            durationSeconds: try element.requiredInt("durationSeconds", path),
            randomSafe: try element.requiredBool("randomSafe", path),
            visualAnchorId: try presentationValue.requiredString("visualAnchorId", "\(path).presentation"),
            payload: .media(MediaBody(
                title: try contentValue.requiredString("title", "\(path).content"),
                lead: try contentValue.optionalString("lead", "\(path).content"),
                media: MediaAsset(
                    mediaURL: try mediaValue.requiredString("mediaUrl", "\(path).content.media"),
                    mimeType: try mediaValue.requiredString("mimeType", "\(path).content.media"),
                    durationSeconds: try mediaValue.requiredInt("durationSeconds", "\(path).content.media"),
                    byteSize: try mediaValue.requiredLong("byteSize", "\(path).content.media"),
                    sha256: try mediaValue.requiredString("sha256", "\(path).content.media", allowEmpty: true),
                    posterURL: try mediaValue.optionalString("posterUrl", "\(path).content.media"),
                    artworkURL: try mediaValue.optionalString("artworkUrl", "\(path).content.media"),
                    width: try mediaValue.optionalInt("width", "\(path).content.media"),
                    height: try mediaValue.optionalInt("height", "\(path).content.media"),
                    subtitleURL: try mediaValue.optionalString("subtitleUrl", "\(path).content.media"),
                    transcript: try mediaValue.optionalString("transcript", "\(path).content.media"),
                    clipStartMs: try mediaValue.optionalLong("clipStartMs", "\(path).content.media"),
                    clipEndMs: try mediaValue.optionalLong("clipEndMs", "\(path).content.media")
                ),
                source: source,
                rights: rights,
                modernNote: try contentValue.optionalString("modernNote", "\(path).content")
            ))
        )
    }

    private static func decodeExperience(_ item: JSONValue, _ path: String) throws -> ContentItem {
        let format = try item.requiredString("format", path)
        guard format == ContentFormat.experience.wireName else {
            throw ContentDecodingError(code: "unsupported_format", path: "\(path).format", detail: format)
        }
        let template = try item.requiredString("template", path)
        guard template == MomentTemplate.guidedExperience.wireName else {
            throw ContentDecodingError(code: "template_format_mismatch", path: "\(path).template", detail: "\(template) does not match \(format)")
        }
        let methodText = try item.requiredString("method", path)
        guard let method = ContentMethod(rawValue: methodText) else {
            throw ContentDecodingError(code: "unsupported_method", path: "\(path).method", detail: methodText)
        }
        let presentation = try item.requiredObject("presentation", path)
        let presentationValue = JSONValue.object(presentation)
        let experience = try item.requiredObject("experience", path)
        return ContentItem(
            id: try item.requiredString("id", path),
            format: .experience,
            enabled: try item.requiredBool("enabled", path),
            validFrom: try item.requiredInstant("validFrom", path),
            validUntil: try item.optionalInstant("validUntil", path),
            tags: try item.requiredStringList("states", path),
            paletteId: try presentationValue.requiredString("paletteId", "\(path).presentation"),
            revision: try item.requiredInt("revision", path),
            template: .guidedExperience,
            method: method,
            intensity: try item.requiredString("intensity", path),
            durationSeconds: try item.requiredInt("durationSeconds", path),
            randomSafe: try item.requiredBool("randomSafe", path),
            visualAnchorId: try presentationValue.requiredString("visualAnchorId", "\(path).presentation"),
            payload: .experience(try decodeExperiencePayload(JSONValue.object(experience), "\(path).experience"))
        )
    }

    private static func decodeExperiencePayload(_ value: JSONValue, _ path: String) throws -> ExperiencePayload {
        guard case .object(let object) = value else {
            throw ContentDecodingError(code: "invalid_type", path: path, detail: "must be an object")
        }
        let kind = try value.requiredString("kind", path)
        let duration = try value.requiredInt("durationSeconds", path)
        switch kind {
        case "progressive_text":
            try requireExactKeys(object, ["kind", "durationSeconds", "beats"], path)
            return .progressiveText(durationSeconds: duration, beats: try beats(value, path))
        case "phenomenology_probe":
            try requireExactKeys(object, ["kind", "durationSeconds", "beats"], path)
            return .phenomenologyProbe(durationSeconds: duration, beats: try beats(value, path))
        case "causal_loop":
            try requireExactKeys(object, ["kind", "durationSeconds", "nodes", "edges", "fadeEdgeIndex"], path)
            let nodes = try value.requiredArray("nodes", path).enumerated().map { index, raw -> CausalNode in
                let nodePath = "\(path).nodes[\(index)]"
                guard case .object(let node) = raw else {
                    throw ContentDecodingError(code: "invalid_type", path: nodePath, detail: "must be an object")
                }
                try requireExactKeys(node, ["id", "label"], nodePath)
                let nodeValue = JSONValue.object(node)
                return CausalNode(id: try nodeValue.requiredString("id", nodePath), label: try nodeValue.requiredString("label", nodePath))
            }
            let edges = try value.requiredArray("edges", path).enumerated().map { index, raw -> CausalEdge in
                let edgePath = "\(path).edges[\(index)]"
                guard case .object(let edge) = raw else {
                    throw ContentDecodingError(code: "invalid_type", path: edgePath, detail: "must be an object")
                }
                try requireExactKeys(edge, ["from", "to"], edgePath)
                let edgeValue = JSONValue.object(edge)
                return CausalEdge(from: try edgeValue.requiredString("from", edgePath), to: try edgeValue.requiredString("to", edgePath))
            }
            return .causalLoop(durationSeconds: duration, nodes: nodes, edges: edges, fadeEdgeIndex: try value.requiredInt("fadeEdgeIndex", path))
        case "haptic_ground":
            try requireExactKeys(object, ["kind", "durationSeconds", "patternId", "fallbackVisualId"], path)
            return .hapticGround(
                durationSeconds: duration,
                patternId: try value.requiredString("patternId", path),
                fallbackVisualId: try value.requiredString("fallbackVisualId", path)
            )
        case "quiet_field":
            try requireExactKeys(object, ["kind", "durationSeconds", "visualPresetId"], path)
            return .quietField(durationSeconds: duration, visualPresetId: try value.requiredString("visualPresetId", path))
        default:
            throw ContentDecodingError(code: "unsupported_experience_kind", path: "\(path).kind", detail: kind)
        }
    }

    private static func beats(_ value: JSONValue, _ path: String) throws -> [ExperienceBeat] {
        try value.requiredArray("beats", path).enumerated().map { index, raw in
            let beatPath = "\(path).beats[\(index)]"
            guard case .object(let beat) = raw else {
                throw ContentDecodingError(code: "invalid_type", path: beatPath, detail: "must be an object")
            }
            try requireExactKeys(beat, ["atSeconds", "text"], beatPath)
            let beatValue = JSONValue.object(beat)
            return ExperienceBeat(atSeconds: try beatValue.requiredInt("atSeconds", beatPath), text: try beatValue.requiredString("text", beatPath))
        }
    }

    private static func requireExactKeys(_ object: [String: JSONValue], _ allowed: Set<String>, _ path: String) throws {
        let extras = Set(object.keys).subtracting(allowed)
        if !extras.isEmpty {
            throw ContentDecodingError(code: "forbidden_experience_field", path: path, detail: "unsupported fields: \(extras.sorted().joined(separator: ", "))")
        }
    }

    private static func decodeSource(_ source: JSONValue, _ path: String) throws -> Source {
        Source(
            title: try source.requiredString("title", path, allowEmpty: true),
            originalText: try source.requiredString("originalText", path, allowEmpty: true),
            citation: try source.requiredString("citation", path, allowEmpty: true),
            rights: try source.requiredString("rights", path, allowEmpty: true),
            modernNote: try source.optionalString("modernNote", path),
            url: try source.optionalString("url", path)
        )
    }

    private static func unsupported(id: String, remoteType: String, enabled: Bool, validFrom: Date, validUntil: Date?, tags: [String]) -> ContentItem {
        ContentItem(
            id: id,
            format: .text,
            enabled: enabled,
            validFrom: validFrom,
            validUntil: validUntil,
            tags: tags,
            paletteId: nil,
            revision: 1,
            template: nil,
            method: .cognitiveCalibration,
            intensity: "gentle",
            durationSeconds: 20,
            randomSafe: false,
            visualAnchorId: nil,
            payload: .unsupported(remoteType: remoteType)
        )
    }
}
