import Foundation

/// Resolves a content media URL to a host that AVPlayer can actually stream.
///
/// Official audio files live on Tencent COS and advertise `Accept-Ranges: bytes`.
/// The bundled pack historically pointed at `bsl.xn--fiqs8s`, whose nginx ignores
/// Range requests and returns the entire object as HTTP 200. AVPlayer then fails
/// with CoreMediaErrorDomain -12939 ("byte range length mismatch") wrapped in
/// AVFoundationErrorDomain -11850 ("The server is not correctly configured.").
public enum MediaURL {
    public static let productionAudioPrefix = "https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production/audio/"
    public static let legacyAudioPrefix = "https://bsl.xn--fiqs8s/gongzhen-content/audio/"

    public static func resolved(_ raw: String) -> String {
        if raw.hasPrefix(legacyAudioPrefix) {
            return productionAudioPrefix + raw.dropFirst(legacyAudioPrefix.count)
        }
        return raw
    }
}
