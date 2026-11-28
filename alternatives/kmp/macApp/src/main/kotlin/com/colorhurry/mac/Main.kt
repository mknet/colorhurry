package com.colorhurry.mac

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.colorhurry.runtime.CallerOnlyRadio
import com.colorhurry.runtime.Capabilities
import com.colorhurry.runtime.GameController
import com.colorhurry.runtime.JvmTonePlayer
import com.colorhurry.ui.GameScreen
import kotlinx.coroutines.flow.drop
import java.security.SecureRandom

/** The random byte for the core, from the system's secure random source as on Android. */
private class SecureCapabilities : Capabilities {
    private val random = SecureRandom()

    override suspend fun random(): Int = random.nextInt(256)
}

/**
 * Color Hurry as a Compose Desktop app on the Mac: the shared controller and
 * screen, Java Sound for the tones and the Kotlin/Native CoreBluetooth scanner
 * of the Apple apps for the radio. Like the SwiftUI Mac app it is Caller only.
 */
fun main() {
    var bleError: String? = null
    val game = GameController(
        tones = { JvmTonePlayer() },
        radio = { listener ->
            CallerOnlyRadio(listener, "Mac") { scan ->
                MacBleScanner.open(scan).getOrElse {
                    bleError = it.message
                    NoBleScanner(scan)
                }
            }
        },
        platformName = "Mac",
        capabilities = SecureCapabilities(),
    )
    bleError?.let { game.onStatus("No Bluetooth: $it") }
    game.boot()

    application {
        val window = rememberWindowState(size = DpSize(440.dp, 640.dp))
        // Shell rule: a hidden app pauses the core, a visible one resumes it.
        LaunchedEffect(window) {
            snapshotFlow { window.isMinimized }.drop(1).collect { minimized ->
                if (minimized) game.pause() else game.resume()
            }
        }
        Window(
            onCloseRequest = { game.close(); exitApplication() },
            title = "Color Hurry",
            state = window,
        ) {
            GameScreen(game, subtitle = "Compose on the JVM · CoreBluetooth from Kotlin/Native · A/← Skip · B/→/Return Apply · Esc Mode")
        }
    }
}
