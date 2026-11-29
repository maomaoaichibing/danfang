import Foundation

public enum JSONValue: Equatable, Sendable {
    case object([String: JSONValue])
    case array([JSONValue])
    case string(String)
    case number(String)
    case bool(Bool)
    case null
}

public struct JSONParseError: Error, Equatable, CustomStringConvertible {
    public var message: String
    public var description: String { message }
}

public enum JSONParser {
    public static func parse(_ data: Data) throws -> JSONValue {
        guard var text = String(data: data, encoding: .utf8) else {
            throw JSONParseError(message: "invalid utf-8")
        }
        if text.hasPrefix("\u{feff}") {
            text.removeFirst()
        }
        var parser = Parser(scalars: Array(text.unicodeScalars))
        let value = try parser.parseValue()
        try parser.skipWhitespace()
        guard parser.isAtEnd else {
            throw JSONParseError(message: "trailing data")
        }
        return value
    }
}

private struct Parser {
    var scalars: [Unicode.Scalar]
    var index = 0

    var isAtEnd: Bool { index >= scalars.count }

    mutating func parseValue() throws -> JSONValue {
        try skipWhitespace()
        guard let scalar = peek() else {
            throw JSONParseError(message: "unexpected end")
        }
        switch scalar {
        case "{":
            return .object(try parseObject())
        case "[":
            return .array(try parseArray())
        case "\"":
            return .string(try parseString())
        case "t":
            try consumeLiteral("true")
            return .bool(true)
        case "f":
            try consumeLiteral("false")
            return .bool(false)
        case "n":
            try consumeLiteral("null")
            return .null
        default:
            if scalar == "-" || (scalar >= "0" && scalar <= "9") {
                return .number(try parseNumber())
            }
            throw JSONParseError(message: "unexpected character")
        }
    }

    mutating func parseObject() throws -> [String: JSONValue] {
        try consume("{")
        var object: [String: JSONValue] = [:]
        try skipWhitespace()
        if peek() == "}" {
            index += 1
            return object
        }
        while true {
            try skipWhitespace()
            guard peek() == "\"" else { throw JSONParseError(message: "object key must be a string") }
            let key = try parseString()
            try skipWhitespace()
            try consume(":")
            let value = try parseValue()
            if object.keys.contains(key) {
                throw JSONParseError(message: "duplicate object key")
            }
            object[key] = value
            try skipWhitespace()
            if peek() == "," {
                index += 1
                continue
            }
            try consume("}")
            return object
        }
    }

    mutating func parseArray() throws -> [JSONValue] {
        try consume("[")
        var array: [JSONValue] = []
        try skipWhitespace()
        if peek() == "]" {
            index += 1
            return array
        }
        while true {
            array.append(try parseValue())
            try skipWhitespace()
            if peek() == "," {
                index += 1
                continue
            }
            try consume("]")
            return array
        }
    }

    mutating func parseString() throws -> String {
        try consume("\"")
        var units: [UInt16] = []
        while let scalar = peek() {
            index += 1
            if scalar == "\"" {
                if units.isEmpty { return "" }
                return units.withUnsafeBufferPointer { buffer in
                    String(utf16CodeUnits: buffer.baseAddress!, count: buffer.count)
                }
            }
            if scalar == "\\" {
                guard let escaped = peek() else { throw JSONParseError(message: "bad escape") }
                index += 1
                switch escaped {
                case "\"": units.append(UInt16(Unicode.Scalar("\"").value))
                case "\\": units.append(UInt16(Unicode.Scalar("\\").value))
                case "/": units.append(UInt16(Unicode.Scalar("/").value))
                case "b": units.append(0x08)
                case "f": units.append(0x0C)
                case "n": units.append(0x0A)
                case "r": units.append(0x0D)
                case "t": units.append(0x09)
                case "u":
                    let value = try parseHex4()
                    units.append(value)
                default:
                    throw JSONParseError(message: "bad escape")
                }
            } else if scalar.value < 0x20 {
                throw JSONParseError(message: "unescaped control character")
            } else if scalar.value <= 0xFFFF {
                units.append(UInt16(scalar.value))
            } else {
                let adjusted = scalar.value - 0x10000
                units.append(UInt16(0xD800 + (adjusted >> 10)))
                units.append(UInt16(0xDC00 + (adjusted & 0x3FF)))
            }
        }
        throw JSONParseError(message: "unterminated string")
    }

    mutating func parseHex4() throws -> UInt16 {
        var value: UInt16 = 0
        for _ in 0..<4 {
            guard let scalar = peek() else { throw JSONParseError(message: "bad unicode escape") }
            index += 1
            let digit: UInt16
            if scalar >= "0" && scalar <= "9" {
                digit = UInt16(scalar.value - Unicode.Scalar("0").value)
            } else if scalar >= "a" && scalar <= "f" {
                digit = UInt16(scalar.value - Unicode.Scalar("a").value) + 10
            } else if scalar >= "A" && scalar <= "F" {
                digit = UInt16(scalar.value - Unicode.Scalar("A").value) + 10
            } else {
                throw JSONParseError(message: "bad unicode escape")
            }
            value = (value << 4) | digit
        }
        return value
    }

    mutating func parseNumber() throws -> String {
        let start = index
        if peek() == "-" { index += 1 }
        guard let first = peek(), first >= "0" && first <= "9" else {
            throw JSONParseError(message: "invalid number")
        }
        if first == "0" {
            index += 1
        } else {
            while let scalar = peek(), scalar >= "0" && scalar <= "9" { index += 1 }
        }
        if peek() == "." {
            index += 1
            guard let fraction = peek(), fraction >= "0" && fraction <= "9" else {
                throw JSONParseError(message: "invalid number")
            }
            while let scalar = peek(), scalar >= "0" && scalar <= "9" { index += 1 }
        }
        if peek() == "e" || peek() == "E" {
            index += 1
            if peek() == "+" || peek() == "-" { index += 1 }
            guard let exponent = peek(), exponent >= "0" && exponent <= "9" else {
                throw JSONParseError(message: "invalid number")
            }
            while let scalar = peek(), scalar >= "0" && scalar <= "9" { index += 1 }
        }
        return String(String.UnicodeScalarView(scalars[start..<index]))
    }

    mutating func skipWhitespace() throws {
        while let scalar = peek(), scalar == " " || scalar == "\n" || scalar == "\r" || scalar == "\t" {
            index += 1
        }
    }

    mutating func consume(_ expected: Unicode.Scalar) throws {
        guard peek() == expected else { throw JSONParseError(message: "expected \(expected)") }
        index += 1
    }

    mutating func consumeLiteral(_ literal: String) throws {
        for scalar in literal.unicodeScalars {
            try consume(scalar)
        }
    }

    func peek() -> Unicode.Scalar? {
        index < scalars.count ? scalars[index] : nil
    }
}

extension JSONValue {
    func requiredObject(_ key: String, _ path: String) throws -> [String: JSONValue] {
        guard let value = self[key] else { throw invalid(path, key, "must be an object") }
        guard case .object(let object) = value else { throw invalid(path, key, "must be an object") }
        return object
    }

    func optionalObject(_ key: String, _ path: String) throws -> [String: JSONValue]? {
        guard let value = self[key] else { return nil }
        if case .null = value { return nil }
        guard case .object(let object) = value else { throw invalid(path, key, "must be an object") }
        return object
    }

    func requiredArray(_ key: String, _ path: String) throws -> [JSONValue] {
        guard let value = self[key] else { throw invalid(path, key, "must be an array") }
        guard case .array(let array) = value else { throw invalid(path, key, "must be an array") }
        return array
    }

    func requiredString(_ key: String, _ path: String, allowEmpty: Bool = false) throws -> String {
        guard let value = self[key] else { throw invalid(path, key, "must be a string") }
        guard case .string(let string) = value else { throw invalid(path, key, "must be a string") }
        if !allowEmpty && string.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            throw invalid(path, key, "must be non-empty")
        }
        return string
    }

    func optionalString(_ key: String, _ path: String) throws -> String? {
        guard let value = self[key] else { return nil }
        if case .null = value { return nil }
        guard case .string(let string) = value else { throw invalid(path, key, "must be a string") }
        return string
    }

    func requiredInt(_ key: String, _ path: String) throws -> Int {
        guard let value = self[key] else { throw invalid(path, key, "must be an integer") }
        guard case .number(let raw) = value, !raw.contains("."), !raw.contains("e"), !raw.contains("E"), let int = Int(raw) else {
            throw invalid(path, key, "must be an integer")
        }
        return int
    }

    func optionalInt(_ key: String, _ path: String) throws -> Int? {
        guard let value = self[key] else { return nil }
        if case .null = value { return nil }
        return try requiredInt(key, path)
    }

    func requiredLong(_ key: String, _ path: String) throws -> Int64 {
        guard let value = self[key] else { throw invalid(path, key, "must be an integer") }
        guard case .number(let raw) = value, !raw.contains("."), !raw.contains("e"), !raw.contains("E"), let int = Int64(raw) else {
            throw invalid(path, key, "must be an integer")
        }
        return int
    }

    func optionalLong(_ key: String, _ path: String) throws -> Int64? {
        guard let value = self[key] else { return nil }
        if case .null = value { return nil }
        guard case .number(let raw) = value, !raw.contains("."), !raw.contains("e"), !raw.contains("E"), let int = Int64(raw) else {
            throw invalid(path, key, "must be an integer")
        }
        return int
    }

    func requiredDouble(_ key: String, _ path: String) throws -> Double {
        guard let value = self[key] else { throw invalid(path, key, "must be a number") }
        guard case .number(let raw) = value, let number = Double(raw), number.isFinite else {
            throw invalid(path, key, "must be a number")
        }
        return number
    }

    func requiredBool(_ key: String, _ path: String) throws -> Bool {
        guard let value = self[key] else { throw invalid(path, key, "must be a boolean") }
        guard case .bool(let flag) = value else { throw invalid(path, key, "must be a boolean") }
        return flag
    }

    func requiredStringList(_ key: String, _ path: String) throws -> [String] {
        let values = try requiredArray(key, path)
        return try values.enumerated().map { index, value in
            guard case .string(let string) = value else {
                throw ContentDecodingError(code: "invalid_type", path: "\(path).\(key)[\(index)]", detail: "must be a string")
            }
            return string
        }
    }

    func requiredInstant(_ key: String, _ path: String) throws -> Date {
        let raw = try requiredString(key, path)
        guard let date = InstantParser.parse(raw) else {
            throw ContentDecodingError(code: "invalid_datetime", path: "\(path).\(key)", detail: "invalid time")
        }
        return date
    }

    func optionalInstant(_ key: String, _ path: String) throws -> Date? {
        guard let value = self[key] else { return nil }
        if case .null = value { return nil }
        return try requiredInstant(key, path)
    }

    subscript(key: String) -> JSONValue? {
        guard case .object(let object) = self else { return nil }
        return object[key]
    }

    var objectKeys: Set<String> {
        guard case .object(let object) = self else { return [] }
        return Set(object.keys)
    }

    private func invalid(_ path: String, _ key: String, _ detail: String) -> ContentDecodingError {
        ContentDecodingError(code: "invalid_type", path: "\(path).\(key)", detail: detail)
    }
}

enum InstantParser {
    static func parse(_ raw: String) -> Date? {
        guard let tIndex = raw.firstIndex(of: "T"), tIndex > raw.startIndex else { return nil }
        let datePart = raw[..<tIndex]
        let timeAndZone = raw[raw.index(after: tIndex)...]
        let zone: Substring
        let time: Substring
        if timeAndZone.hasSuffix("Z") {
            zone = "Z"
            time = timeAndZone.dropLast()
        } else if let sign = timeAndZone.lastIndex(where: { $0 == "+" || $0 == "-" }), sign > timeAndZone.startIndex {
            zone = timeAndZone[sign...]
            time = timeAndZone[..<sign]
        } else {
            return nil
        }
        let datePieces = datePart.split(separator: "-", omittingEmptySubsequences: false)
        guard datePieces.count == 3, let year = Int(datePieces[0]), let month = Int(datePieces[1]), let day = Int(datePieces[2]) else {
            return nil
        }
        let timePieces = time.split(separator: ":", omittingEmptySubsequences: false)
        guard timePieces.count == 3, let hour = Int(timePieces[0]), let minute = Int(timePieces[1]) else { return nil }
        let secondPieces = timePieces[2].split(separator: ".", omittingEmptySubsequences: false)
        guard let second = Int(secondPieces[0]), secondPieces.count <= 2 else { return nil }
        var nanosecond = 0
        if secondPieces.count == 2 {
            var fraction = String(secondPieces[1])
            guard !fraction.isEmpty, fraction.allSatisfy(\.isNumber) else { return nil }
            if fraction.count > 9 { fraction = String(fraction.prefix(9)) }
            while fraction.count < 9 { fraction.append("0") }
            nanosecond = Int(fraction) ?? 0
        }
        guard let offset = offsetSeconds(String(zone)) else { return nil }
        var calendar = Calendar(identifier: .gregorian)
        guard let timeZone = TimeZone(secondsFromGMT: offset) else { return nil }
        calendar.timeZone = timeZone
        var components = DateComponents()
        components.calendar = calendar
        components.timeZone = timeZone
        components.year = year
        components.month = month
        components.day = day
        components.hour = hour
        components.minute = minute
        components.second = second
        components.nanosecond = nanosecond
        return calendar.date(from: components)
    }

    private static func offsetSeconds(_ zone: String) -> Int? {
        if zone == "Z" { return 0 }
        let sign: Int
        if zone.hasPrefix("+") { sign = 1 } else if zone.hasPrefix("-") { sign = -1 } else { return nil }
        let body = zone.dropFirst()
        let pieces = body.split(separator: ":", omittingEmptySubsequences: false)
        let hourText: Substring
        let minuteText: Substring
        if pieces.count == 2 {
            hourText = pieces[0]
            minuteText = pieces[1]
        } else if pieces.count == 1, body.count == 4 {
            hourText = body.prefix(2)
            minuteText = body.suffix(2)
        } else {
            return nil
        }
        guard let hours = Int(hourText), let minutes = Int(minuteText), (0...23).contains(hours), (0...59).contains(minutes) else {
            return nil
        }
        return sign * (hours * 3600 + minutes * 60)
    }
}
