import AVFoundation
import DanfangCore
import SwiftUI
import UIKit

struct BreathingMoment: View {
    let inhale: Int
    let hold: Int
    let exhale: Int
    let isActive: Bool
    let reduceMotion: Bool
    let circle: Color
    @State private var started = Date()

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: reduceMotion || !isActive)) { timeline in
            let elapsed = Int64(timeline.date.timeIntervalSince(started) * 1000)
            let phase = BreathingPhaseController.phaseAt(elapsedMillis: elapsed, inhaleSeconds: inhale, exhaleSeconds: exhale, holdSeconds: hold)
            let scale = reduceMotion ? 0.84 : BreathingPhaseController.renderScale(elapsedMillis: elapsed, inhaleSeconds: inhale, exhaleSeconds: exhale, holdSeconds: hold)
            Circle()
                .fill(circle)
                .frame(width: 190, height: 190)
                .scaleEffect(scale)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("呼吸练习")
                .accessibilityValue(reduceMotion ? "已减少动态效果，\(phase.accessibilityName)" : phase.accessibilityName)
                .accessibilityIdentifier(reduceMotion ? "breathing-circle-static" : "breathing-circle-animated")
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onAppear { started = Date() }
        .onChange(of: isActive) { _, active in
            if active { started = Date() }
        }
    }
}

struct GuidedMoment: View {
    let paletteId: String
    let template: MomentTemplate
    let main: String
    let instruction: String
    let anchor: String?
    let source: Source?
    let reduceMotion: Bool
    @Binding var showHelp: Bool
    @Environment(\.colorSchemeContrast) private var contrast
    @State private var showSource = false

    var body: some View {
        let colors = PaletteColors(palette: CalmPalette.require(paletteId), increasedContrast: contrast == .increased)
        GeometryReader { proxy in
            let compact = proxy.size.height < 540 || proxy.size.width < 360
            VStack(spacing: compact ? 18 : 28) {
                if let anchor {
                    VisualAnchor(anchorId: anchor, reduceMotion: reduceMotion, color: colors.accent)
                        .frame(width: compact ? 120 : 156, height: compact ? 120 : 156)
                        .accessibilityHidden(true)
                }
                VStack(spacing: compact ? 14 : 28) {
                    Text(main)
                        .font(DanfangFont.serif(compact ? 22 : 30, relativeTo: .title))
                        .foregroundStyle(colors.primary)
                        .multilineTextAlignment(.center)
                        .accessibilityIdentifier("main-text")
                    Text(instruction)
                        .font(DanfangFont.serif(compact ? 15 : 17, relativeTo: .body))
                        .foregroundStyle(colors.secondary)
                        .multilineTextAlignment(.center)
                        .accessibilityIdentifier("grounding-text")
                }
                if source != nil {
                    Button("查看原文") { showSource = true }
                        .font(DanfangFont.serif(14, relativeTo: .footnote))
                        .foregroundStyle(colors.source)
                        .frame(minWidth: 48, minHeight: 48)
                        .accessibilityIdentifier("source-action")
                }
            }
            .padding(.horizontal, compact ? 24 : 36)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .overlay(alignment: .bottom) {
                Button("需要更多帮助") { showHelp = true }
                    .font(DanfangFont.serif(13, relativeTo: .footnote))
                    .foregroundStyle(colors.secondary)
                    .frame(minWidth: 48, minHeight: 48)
                    .padding(.bottom, 8)
                    .accessibilityIdentifier("help-action")
            }
        }
        .sheet(isPresented: $showSource) {
            if let source {
                OriginalTextSheet(source: source)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("template-\(template.rawValue)")
    }
}

struct ExperienceMoment: View {
    let lines: [String]
    var body: some View {
        VStack(spacing: 22) {
            if lines.isEmpty {
                Circle().fill(Color(rgb: 0xB8C6B8)).frame(width: 120, height: 120).accessibilityHidden(true)
            } else {
                ForEach(lines, id: \.self) { line in
                    Text(line)
                        .font(DanfangFont.serif(24, relativeTo: .title2))
                        .foregroundStyle(Color(rgb: 0x2F342F))
                        .multilineTextAlignment(.center)
                }
            }
        }
        .padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(lines.joined(separator: "，"))
    }
}

struct AudioMoment: View {
    let title: String
    let media: MediaAsset
    let isActive: Bool
    @StateObject private var player = ClipPlayer()

    var body: some View {
        VStack(spacing: 28) {
            Button(action: player.toggle) {
                ZStack {
                    Circle()
                        .stroke(Color(rgb: 0x65766A).opacity(0.72), lineWidth: 2)
                        .frame(width: 112, height: 112)
                    PlayGlyph(playing: player.phase == .playing || player.phase == .preparing)
                        .frame(width: 28, height: 28)
                        .foregroundStyle(Color(rgb: 0x2F342F))
                }
                .frame(minWidth: 48, minHeight: 48)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(player.accessibilityLabel)
            .accessibilityIdentifier("audio-play")
            Text(title)
                .font(DanfangFont.serif(22, relativeTo: .title2))
                .foregroundStyle(Color(rgb: 0x2F342F))
                .multilineTextAlignment(.center)
                .accessibilityIdentifier("audio-title")
            if player.phase == .failed {
                Text("暂时无法播放")
                    .font(DanfangFont.serif(15, relativeTo: .body))
                    .foregroundStyle(Color(rgb: 0x6E746D))
            }
        }
        .padding(.horizontal, 32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onAppear { player.configure(media) }
        .onChange(of: media) { _, newMedia in
            player.configure(newMedia)
        }
        .onChange(of: isActive) { _, active in
            if !active { player.stop() }
        }
        .onChange(of: sceneIsActive) { _, active in
            if !active { player.stop() }
        }
    }

    @Environment(\.scenePhase) private var scenePhase
    private var sceneIsActive: Bool { scenePhase == .active }
}

struct VideoMoment: View {
    let title: String
    let media: MediaAsset
    let isActive: Bool
    @StateObject private var player = ClipPlayer()

    var body: some View {
        VStack(spacing: 24) {
            ZStack {
                if player.phase == .playing || player.phase == .paused {
                    PlayerLayer(player: player.player)
                } else if let poster = media.posterURL, let url = URL(string: poster) {
                    AsyncImage(url: url) { image in
                        image.resizable().scaledToFit()
                    } placeholder: {
                        Color.clear
                    }
                }
                if player.phase != .playing {
                    Button(action: player.toggle) {
                        PlayGlyph(playing: false)
                            .frame(width: 36, height: 36)
                            .foregroundStyle(Color(rgb: 0x2F342F))
                            .frame(width: 76, height: 76)
                            .background(Circle().fill(Color(rgb: 0xF4EFE5).opacity(0.92)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(player.accessibilityLabel)
                }
            }
            .frame(maxWidth: .infinity)
            .aspectRatio(9.0 / 16.0, contentMode: .fit)
            Text(title)
                .font(DanfangFont.serif(22, relativeTo: .title2))
                .foregroundStyle(Color(rgb: 0x2F342F))
                .multilineTextAlignment(.center)
            if player.phase == .failed {
                Text("暂时无法播放")
                    .font(DanfangFont.serif(15, relativeTo: .body))
                    .foregroundStyle(Color(rgb: 0x6E746D))
            }
        }
        .padding(.horizontal, 28)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onAppear { player.configure(media) }
        .onChange(of: media) { _, newMedia in
            player.configure(newMedia)
        }
        .onChange(of: isActive) { _, active in
            if !active { player.stop() }
        }
    }
}

private struct PlayGlyph: View {
    let playing: Bool
    var body: some View {
        Group {
            if playing {
                HStack(spacing: 6) {
                    Capsule().frame(width: 5, height: 22)
                    Capsule().frame(width: 5, height: 22)
                }
            } else {
                Triangle()
            }
        }
        .accessibilityHidden(true)
    }
}

private struct Triangle: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.minX + 2, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
        path.addLine(to: CGPoint(x: rect.minX + 2, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}

struct OriginalTextSheet: View {
    let source: Source
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                HStack(alignment: .firstTextBaseline) {
                    Text(AttributionFilter.display(source.title) ?? "")
                        .font(DanfangFont.serif(22, relativeTo: .title2))
                        .foregroundStyle(Color(rgb: 0x2F342F))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .accessibilityIdentifier("source-title")
                    Button("关闭") { dismiss() }
                        .font(DanfangFont.serif(16, relativeTo: .body))
                        .foregroundStyle(Color(rgb: 0x2F342F))
                        .frame(minWidth: 48, minHeight: 48)
                        .accessibilityLabel("关闭原文")
                }
                Text(source.originalText)
                    .font(DanfangFont.serif(17, relativeTo: .body))
                    .foregroundStyle(Color(rgb: 0x2F342F))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityIdentifier("source-original")
                Text(source.citation)
                    .font(DanfangFont.serif(15, relativeTo: .body))
                    .foregroundStyle(Color(rgb: 0x2F342F).opacity(0.62))
                    .accessibilityIdentifier("source-citation")
                if let note = AttributionFilter.display(source.modernNote) {
                    Text("现代解释")
                        .font(DanfangFont.serif(14, relativeTo: .footnote))
                        .foregroundStyle(Color(rgb: 0x2F342F).opacity(0.62))
                    Text(note)
                        .font(DanfangFont.serif(17, relativeTo: .body))
                        .foregroundStyle(Color(rgb: 0x2F342F))
                        .accessibilityIdentifier("source-modern-note")
                }
            }
            .padding(.horizontal, 28)
            .padding(.top, 24)
            .padding(.bottom, 40)
        }
        .background(Color(rgb: 0xF4EFE5))
        .presentationDragIndicator(.visible)
    }
}

struct HelpSheet: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text("需要更多帮助")
                        .font(DanfangFont.serif(22, relativeTo: .title2))
                        .foregroundStyle(Color(rgb: 0x2F342F))
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Button("关闭") { dismiss() }
                        .font(DanfangFont.serif(16, relativeTo: .body))
                        .frame(minWidth: 48, minHeight: 48)
                        .accessibilityLabel("关闭帮助")
                }
                help("蛋房不是医疗或紧急救援服务。")
                help("如果情绪困扰持续影响生活，建议寻求心理咨询或医疗机构帮助。")
                help("中国大陆可拨打全国统一心理援助热线 12356。")
                help("如果本人或他人正处于现实危险中，请立即联系当地急救、公安或身边可信任的人。")
            }
            .padding(.horizontal, 28)
            .padding(.top, 24)
            .padding(.bottom, 40)
        }
        .background(Color(rgb: 0xF4EFE5))
        .presentationDragIndicator(.visible)
    }

    private func help(_ text: String) -> some View {
        Text(text)
            .font(DanfangFont.serif(17, relativeTo: .body))
            .foregroundStyle(Color(rgb: 0x2F342F))
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct VisualAnchor: View {
    let anchorId: String
    let reduceMotion: Bool
    let color: Color

    var body: some View {
        let known = ["breath-orb", "three-soft-dots", "soft-jaw-line", "soft-cloud", "split-lines", "warm-glow", "small-clear-space", "soft-ripple", "quiet-line"].contains(anchorId)
        Canvas { context, size in
            let tint = color.opacity(reduceMotion ? 0.48 : 0.58)
            let minSide = min(size.width, size.height)
            switch anchorId {
            case "breath-orb":
                context.fill(Path(ellipseIn: CGRect(x: size.width * 0.04, y: size.height * 0.04, width: minSide * 0.92, height: minSide * 0.92)), with: .color(tint))
            case "warm-glow", "soft-cloud", "small-clear-space", "soft-ripple":
                context.fill(Path(ellipseIn: circle(size, 0.92)), with: .color(tint.opacity(0.18)))
                context.fill(Path(ellipseIn: circle(size, 0.56)), with: .color(tint.opacity(0.44)))
            case "soft-jaw-line", "split-lines", "quiet-line":
                var arc = Path()
                arc.addArc(center: CGPoint(x: size.width / 2, y: size.height * 0.58), radius: minSide * 0.34, startAngle: .degrees(18), endAngle: .degrees(162), clockwise: false)
                context.stroke(arc, with: .color(tint), style: StrokeStyle(lineWidth: minSide * 0.035, lineCap: .round))
                if anchorId == "split-lines" {
                    var line = Path()
                    line.move(to: CGPoint(x: size.width * 0.25, y: size.height * 0.72))
                    line.addLine(to: CGPoint(x: size.width * 0.75, y: size.height * 0.72))
                    context.stroke(line, with: .color(tint.opacity(0.42)), style: StrokeStyle(lineWidth: minSide * 0.025, lineCap: .round))
                }
            case "three-soft-dots":
                break
            default:
                context.stroke(Path(ellipseIn: circle(size, 0.44)), with: .color(tint.opacity(0.42)), lineWidth: minSide * 0.05)
            }
        }
        .overlay {
            if anchorId == "three-soft-dots" {
                HStack {
                    dot(16, 0.46)
                    dot(22, 0.74)
                    dot(16, 0.46)
                }
            }
        }
        .accessibilityHidden(true)
        .accessibilityIdentifier(known ? "visual-anchor-\(anchorId)" : "visual-anchor-fallback")
    }

    private func dot(_ side: CGFloat, _ opacity: Double) -> some View {
        Circle().fill(color.opacity(opacity)).frame(width: side, height: side)
    }

    private func circle(_ size: CGSize, _ scale: CGFloat) -> CGRect {
        let side = min(size.width, size.height) * scale
        return CGRect(x: (size.width - side) / 2, y: (size.height - side) / 2, width: side, height: side)
    }
}

final class ClipPlayer: ObservableObject {
    enum Phase {
        case idle
        case preparing
        case playing
        case paused
        case ended
        case failed
    }

    @Published var phase: Phase = .idle
    let player = AVPlayer()
    private var media: MediaAsset?
    private var endObserver: NSObjectProtocol?
    private var timeObserver: Any?
    private var statusObservation: NSKeyValueObservation?

    deinit {
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        if let timeObserver { player.removeTimeObserver(timeObserver) }
    }

    var accessibilityLabel: String {
        switch phase {
        case .playing, .preparing: return "暂停"
        case .ended: return "重新播放"
        case .failed: return "重试"
        case .idle, .paused: return "播放"
        }
    }

    func configure(_ media: MediaAsset) {
        guard self.media?.mediaURL != media.mediaURL || self.media?.clipStartMs != media.clipStartMs else { return }
        player.pause()
        self.media = media
        phase = .idle
    }

    func toggle() {
        switch phase {
        case .playing, .preparing:
            pause()
        case .paused:
            play()
        case .idle, .ended, .failed:
            prepareAndPlay()
        }
    }

    func stop() {
        player.pause()
        if phase == .playing || phase == .preparing { phase = .paused }
    }

    private func prepareAndPlay() {
        guard let media, let url = URL(string: MediaURL.resolved(media.mediaURL)) else {
            phase = .failed
            return
        }
        PlaybackAudioSession.activate()
        let item = AVPlayerItem(url: url)
        if let end = media.clipEndMs {
            item.forwardPlaybackEndTime = CMTime(value: end, timescale: 1000)
        }
        player.replaceCurrentItem(with: item)
        observe(item, media)
        phase = .preparing
    }

    private func seekAndPlay(_ media: MediaAsset) {
        let start = media.clipStartMs.map { CMTime(value: $0, timescale: 1000) } ?? .zero
        player.seek(to: start, toleranceBefore: .zero, toleranceAfter: .zero) { [weak self] finished in
            guard let self, finished, self.phase == .preparing else { return }
            DispatchQueue.main.async {
                guard self.phase == .preparing else { return }
                self.player.play()
                self.phase = .playing
            }
        }
    }

    private func play() {
        player.play()
        phase = .playing
    }

    private func pause() {
        player.pause()
        phase = .paused
    }

    private func observe(_ item: AVPlayerItem, _ media: MediaAsset) {
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemFailedToPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            self?.phase = .failed
        }
        statusObservation = item.observe(\.status, options: [.initial, .new]) { [weak self] item, _ in
            DispatchQueue.main.async {
                guard let self else { return }
                switch item.status {
                case .readyToPlay:
                    if self.phase == .preparing {
                        self.seekAndPlay(media)
                    }
                case .failed:
                    self.phase = .failed
                default:
                    break
                }
            }
        }
        timeObserver = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.2, preferredTimescale: 600), queue: .main) { [weak self] time in
            guard let self, let end = media.clipEndMs else { return }
            if CMTimeGetSeconds(time) * 1000 >= Double(end) - 80 {
                self.player.pause()
                self.phase = .ended
            }
        }
    }
}

private struct PlayerLayer: UIViewRepresentable {
    let player: AVPlayer

    func makeUIView(context: Context) -> PlayerView {
        let view = PlayerView()
        view.playerLayer.player = player
        view.playerLayer.videoGravity = .resizeAspect
        return view
    }

    func updateUIView(_ uiView: PlayerView, context: Context) {
        uiView.playerLayer.player = player
    }
}

private final class PlayerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}

enum PlaybackAudioSession {
    static func activate() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .spokenAudio, options: [])
            try session.setActive(true)
        } catch {
            try? session.setCategory(.playback, mode: .default)
            try? session.setActive(true)
        }
    }
}
