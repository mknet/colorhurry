import ColorHurryKit
import SwiftUI
import UIKit

/// The iOS app shows the shared Compose screen (the same as Android, desktop
/// and the browser). SwiftUI only hosts it and reports the scene phase.
@main
struct ColorHurryKMPApp: App {
    @State private var game = GameModel(platform: "iOS")

    var body: some Scene {
        WindowGroup {
            ComposeScreen(game: game.game)
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
                .pausesInBackground(game)
        }
    }
}

struct ComposeScreen: UIViewControllerRepresentable {
    let game: AppleGame

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.gameViewController(game: game.controller)
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
