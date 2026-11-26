package com.colorhurry.ui

import androidx.compose.ui.window.ComposeUIViewController
import com.colorhurry.runtime.GameController
import platform.UIKit.UIViewController

/** The shared Compose screen as a UIKit view controller, for the SwiftUI iOS app. */
fun gameViewController(game: GameController): UIViewController = ComposeUIViewController {
    GameScreen(game)
}
