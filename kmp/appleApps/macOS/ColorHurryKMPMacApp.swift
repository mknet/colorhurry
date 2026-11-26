import ColorHurryKit
import SwiftUI

/// Compose Multiplatform has no macOS native target, so the Mac app is
/// SwiftUI on the Kotlin framework. The Compose Mac app (`:macApp`) shows the
/// Compose screen on the JVM instead.
@main
struct ColorHurryKMPMacApp: App {
    @State private var game = GameModel(platform: "macOS")

    var body: some Scene {
        WindowGroup {
            MacContentView(game: game)
                .frame(minWidth: 360, minHeight: 520)
                .preferredColorScheme(.dark)
                .pausesInBackground(game)
        }
        .defaultSize(width: 480, height: 640)
    }
}

struct MacContentView: View {
    let game: GameModel

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Color Hurry").font(.system(size: 22, weight: .semibold)).foregroundStyle(AppTheme.text)
                Text("KMP").font(.caption.bold()).padding(.horizontal, 6).padding(.vertical, 2)
                    .background(AppTheme.primary).clipShape(Capsule())
                Spacer()
                Button("Mode", action: game.reset).keyboardShortcut(.escape, modifiers: [])
            }
            Text(game.status).font(.system(size: 12)).foregroundStyle(AppTheme.muted)
            VStack(alignment: .leading, spacing: 8) {
                Text(game.title).font(.system(size: 17, weight: .semibold)).foregroundStyle(AppTheme.text)
                Text(game.modeHint).font(.system(size: 13)).foregroundStyle(AppTheme.muted)
                LedRingView(leds: game.view.leds) { EmptyView() }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                HStack(spacing: 10) {
                    Button(action: game.skip) { Text("Button A (skip)").frame(maxWidth: .infinity) }
                        .keyboardShortcut("a", modifiers: [])
                    Button(action: game.activate) { Text("Button B (apply)").frame(maxWidth: .infinity) }
                        .keyboardShortcut("b", modifiers: [])
                        .buttonStyle(.borderedProminent)
                }
                .controlSize(.large)
            }
            .padding(14)
            .background(AppTheme.panel)
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        }
        .padding(16)
        .background(AppTheme.bg)
        .onAppear(perform: game.boot)
    }
}
