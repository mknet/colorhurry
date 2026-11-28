import ColorHurryKit
import Observation
import SwiftUI

/// The shared Kotlin game for SwiftUI: `AppleGame` holds the Kotlin
/// `GameController` (Orbit store, CoreBluetooth radio and tones, all in Kotlin).
/// This class only republishes its view model and status for SwiftUI.
@MainActor
@Observable
final class GameModel {
    let game: AppleGame
    private(set) var view: ViewModel
    private(set) var status = "BLE idle"
    @ObservationIgnored private var observation: Cancellable?

    init(platform: String) {
        game = AppleGame(platformName: platform)
        view = game.controller.view.value as! ViewModel
        observation = game.observe(
            onView: { [weak self] view in self?.view = view },
            onStatus: { [weak self] status in self?.status = status }
        )
    }

    var title: String { game.title(view: view) }
    var modeHint: String { game.modeHint(view: view) }
    var watchHint: String { game.watchHint(view: view) }

    func boot() { game.boot() }
    func skip() { game.skip() }
    func activate() { game.activate() }
    func reset() { game.reset() }
}

/// Pauses the game in the background and resumes it when the app is active
/// again. The inactive phase (lowered wrist, Control Center) keeps the game running.
struct PauseInBackground: ViewModifier {
    let game: GameModel
    @Environment(\.scenePhase) private var scenePhase

    func body(content: Content) -> some View {
        content.onChange(of: scenePhase) { _, phase in
            switch phase {
            case .background: game.game.pause()
            case .active: game.game.resume()
            default: break
            }
        }
    }
}

extension View {
    func pausesInBackground(_ game: GameModel) -> some View { modifier(PauseInBackground(game: game)) }
}

enum AppTheme {
    static let bg = SwiftUI.Color(red: 0.06, green: 0.08, blue: 0.10)
    static let panel = SwiftUI.Color(red: 0.10, green: 0.13, blue: 0.17)
    static let text = SwiftUI.Color(red: 0.91, green: 0.93, blue: 0.96)
    static let muted = SwiftUI.Color(red: 0.55, green: 0.60, blue: 0.67)
    static let border = SwiftUI.Color(red: 0.16, green: 0.21, blue: 0.26)
    static let primary = SwiftUI.Color(red: 0.24, green: 0.49, blue: 0.65)
    static let secondary = SwiftUI.Color(red: 0.27, green: 0.34, blue: 0.42)
}

/// The LED ring in SwiftUI, for macOS and watchOS (no Compose Multiplatform there).
struct LedRingView<Center: View>: View {
    let leds: [Rgb]
    let center: Center

    init(leds: [Rgb], @ViewBuilder center: () -> Center) {
        self.leds = leds
        self.center = center()
    }

    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            ZStack {
                Circle()
                    .fill(RadialGradient(
                        colors: [SwiftUI.Color(red: 0.16, green: 0.21, blue: 0.26), SwiftUI.Color(red: 0.05, green: 0.06, blue: 0.09)],
                        center: .center, startRadius: size * 0.08, endRadius: size * 0.5))
                    .overlay(Circle().stroke(SwiftUI.Color(red: 0.23, green: 0.29, blue: 0.36), lineWidth: 3))
                    .frame(width: size, height: size)
                center.frame(width: size * 0.48, height: size * 0.32)
                ForEach(0..<leds.count, id: \.self) { i in
                    let c = leds[i]
                    let lit = SwiftUI.Color(red: Double(c.r) / 255, green: Double(c.g) / 255, blue: Double(c.b) / 255)
                    let off = c.r == 0 && c.g == 0 && c.b == 0
                    Circle()
                        .fill(off ? SwiftUI.Color(white: 0.07) : lit)
                        .frame(width: size * 0.12, height: size * 0.12)
                        .shadow(color: off ? .clear : lit.opacity(0.55), radius: 6)
                        .offset(y: -size * 0.36)
                        .rotationEffect(.degrees(Double(i) * 360 / Double(leds.count)))
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }
}
