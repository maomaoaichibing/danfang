import DanfangCore
import SwiftUI

@main
struct DanfangApp: App {
    @StateObject private var model = MomentModel()
    @Environment(\.scenePhase) private var scenePhase

    init() {
        PlaybackAudioSession.activate()
    }

    var body: some Scene {
        WindowGroup {
            MomentScreen(model: model)
                .preferredColorScheme(.light)
                .onAppear { model.foreground() }
                .onChange(of: scenePhase) { _, phase in
                    switch phase {
                    case .active:
                        model.foreground()
                    case .inactive, .background:
                        model.background()
                    @unknown default:
                        model.background()
                    }
                }
        }
    }
}
