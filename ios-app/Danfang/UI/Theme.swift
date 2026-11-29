import DanfangCore
import SwiftUI

extension Color {
    init(rgb: UInt32) {
        self.init(
            red: Double((rgb >> 16) & 0xFF) / 255,
            green: Double((rgb >> 8) & 0xFF) / 255,
            blue: Double(rgb & 0xFF) / 255
        )
    }
}

enum DanfangFont {
    static func serif(_ size: CGFloat, relativeTo style: Font.TextStyle) -> Font {
        .custom("SourceHanSerifSC-Regular", size: size, relativeTo: style)
    }
}

struct PaletteColors {
    var palette: CalmPalette
    var increasedContrast: Bool

    var background: Color { Color(rgb: palette.background) }
    var primary: Color { Color(rgb: palette.primaryText) }
    var secondary: Color { Color(rgb: increasedContrast ? palette.primaryText : palette.secondaryText) }
    var accent: Color { Color(rgb: palette.accent) }
    var circle: Color { Color(rgb: palette.circle) }
    var source: Color { primary.opacity(increasedContrast ? 1 : 0.8) }
}

struct MomentScreen: View {
    @ObservedObject var model: MomentModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var showHelp = false

    var body: some View {
        ZStack {
            Color(rgb: 0xF4EFE5).ignoresSafeArea()
            switch model.phase {
            case .loading:
                QuietMessage(text: "先停一下。")
                    .accessibilityIdentifier("moment-loading")
            case .unavailable:
                QuietMessage(text: "这一刻，先停一下。我们正在准备内容。")
                    .accessibilityIdentifier("moment-error")
            case .ready(let deck):
                if deck.items.isEmpty {
                    QuietMessage(text: "这一刻，先停一下。我们正在准备内容。")
                } else {
                    DailyDeckView(deck: deck, reduceMotion: reduceMotion, showHelp: $showHelp) { index in
                        model.selectPage(index)
                    } onExhausted: {
                        model.exhaustRound()
                    }
                }
            }
        }
        .sheet(isPresented: $showHelp) {
            HelpSheet()
        }
    }
}

private struct DailyDeckView: View {
    let deck: DailyDeck
    let reduceMotion: Bool
    @Binding var showHelp: Bool
    let onPage: (Int) -> Void
    let onExhausted: () -> Void
    @State private var position: Int?

    var body: some View {
        ScrollView(.vertical) {
            LazyVStack(spacing: 0) {
                ForEach(Array(deck.items.enumerated()), id: \.element.id) { index, item in
                    MomentPage(item: item, isActive: index == deck.currentIndex, reduceMotion: reduceMotion, showHelp: $showHelp)
                        .containerRelativeFrame(.vertical)
                        .id(index)
                }
                if deck.items.count > 1 {
                    QuietMessage(text: "稍候，正在重新排列今天的内容。")
                        .containerRelativeFrame(.vertical)
                        .id(deck.items.count)
                }
            }
            .scrollTargetLayout()
        }
        .scrollTargetBehavior(.paging)
        .scrollIndicators(.hidden)
        .scrollPosition(id: $position)
        .background(pageBackground)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("今天的内容")
        .accessibilityValue("第 \(min(deck.currentIndex, deck.items.count - 1) + 1) 则，共 \(deck.items.count) 则")
        .accessibilityAction(named: "需要更多帮助") { showHelp = true }
        .onAppear { position = deck.currentIndex }
        .onChange(of: deck.snapshot.round) { _, _ in position = deck.currentIndex }
        .onChange(of: position) { _, newValue in
            guard let newValue else { return }
            if newValue == deck.items.count {
                onExhausted()
            } else if newValue != deck.currentIndex {
                onPage(newValue)
            }
        }
    }

    private var pageBackground: Color {
        guard deck.items.indices.contains(deck.currentIndex) else { return Color(rgb: 0xF4EFE5) }
        return Color(rgb: CalmPalette.require(deck.items[deck.currentIndex].paletteId ?? "warm-paper-sage").background)
    }
}

struct MomentPage: View {
    let item: ContentItem
    let isActive: Bool
    let reduceMotion: Bool
    @Binding var showHelp: Bool

    var body: some View {
        let presentation = MomentPresentation.make(item)
        let colors = PaletteColors(palette: CalmPalette.require(presentation.paletteId), increasedContrast: false)
        ZStack {
            colors.background.ignoresSafeArea()
            switch presentation.body {
            case .breathing(let inhale, let hold, let exhale):
                BreathingMoment(inhale: inhale, hold: hold, exhale: exhale, isActive: isActive, reduceMotion: reduceMotion, circle: colors.circle)
            case .guided(let template, let main, let instruction, let anchor, let source):
                GuidedMoment(paletteId: presentation.paletteId, template: template, main: main, instruction: instruction, anchor: anchor, source: source, reduceMotion: reduceMotion, showHelp: $showHelp)
            case .audio(let title):
                if case .media(let body) = item.payload {
                    AudioMoment(title: title, media: body.media, isActive: isActive)
                }
            case .video(let title):
                if case .media(let body) = item.payload {
                    VideoMoment(title: title, media: body.media, isActive: isActive)
                }
            case .experience(let lines):
                ExperienceMoment(lines: lines)
            case .unavailable:
                QuietMessage(text: "这一刻，先停一下。我们正在准备内容。")
            }
        }
        .accessibilityIdentifier("moment-\(item.id)")
    }
}

struct QuietMessage: View {
    let text: String
    var body: some View {
        Text(text)
            .font(DanfangFont.serif(17, relativeTo: .body))
            .foregroundStyle(Color(rgb: 0x2F342F))
            .multilineTextAlignment(.center)
            .padding(36)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Color(rgb: 0xF4EFE5))
            .accessibilityLabel(text)
    }
}
