import ColorHurryKit
import SwiftUI

/// SwiftUI on the Kotlin framework (Compose has no watchOS target). Page 1 is
/// the ring with the hint in its centre, page 2 the Bluetooth status and the
/// Change mode button, as in the Rust watch app.
@main
struct ColorHurryKMPWatchApp: App {
    @State private var game = GameModel(platform: "watchOS")

    var body: some Scene {
        WindowGroup {
            WatchContentView(game: game).pausesInBackground(game)
        }
    }
}

struct WatchContentView: View {
    let game: GameModel
    @State private var page = 0

    var body: some View {
        NavigationStack {
            TabView(selection: $page) {
                LedRingView(leds: game.view.leds) {
                    Text(game.watchHint)
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(AppTheme.text)
                        .lineLimit(2)
                        .minimumScaleFactor(0.5)
                        .multilineTextAlignment(.center)
                }
                .toolbar {
                    ToolbarItemGroup(placement: .bottomBar) {
                        Button(action: game.skip) { Image(systemName: "forward.fill") }.accessibilityLabel("Skip")
                        Spacer()
                        Button(action: game.activate) { Image(systemName: "checkmark") }.accessibilityLabel("Apply")
                    }
                }
                .tag(0)
                VStack(alignment: .leading, spacing: 6) {
                    Text("Bluetooth").font(.headline)
                    Text(game.status).font(.system(size: 13)).foregroundStyle(AppTheme.muted)
                    Button("Change mode") {
                        game.reset()
                        withAnimation { page = 0 }
                    }
                }
                .tag(1)
            }
            .tabViewStyle(.verticalPage)
        }
        .onAppear(perform: game.boot)
    }
}
