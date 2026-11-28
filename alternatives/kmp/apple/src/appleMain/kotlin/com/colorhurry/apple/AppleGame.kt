package com.colorhurry.apple

import com.colorhurry.core.ViewModel
import com.colorhurry.runtime.CallerOnlyRadio
import com.colorhurry.runtime.GameController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Stops an observation. */
public fun interface Cancellable {
    public fun cancel()
}

/**
 * The entry point for the SwiftUI apps: the shared [GameController] with the
 * Apple radio and tone player, and callbacks instead of flows for Swift.
 */
public class AppleGame(platformName: String) {
    public val controller: GameController = GameController(
        tones = { AppleTonePlayer() },
        radio = { CallerOnlyRadio(it, platformName) { listener -> CoreBluetoothScanner(listener) } },
        platformName = platformName,
    )

    /** Calls the callbacks on the main thread with the current and every new value. */
    public fun observe(onView: (ViewModel) -> Unit, onStatus: (String) -> Unit): Cancellable {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope.launch { controller.view.collect(onView) }
        scope.launch { controller.bleStatus.collect(onStatus) }
        return Cancellable { scope.cancel() }
    }

    public fun boot(): Unit = controller.boot()
    public fun skip(): Unit = controller.skip()
    public fun activate(): Unit = controller.activate()
    public fun reset(): Unit = controller.reset()
    public fun pause(): Unit = controller.pause()
    public fun resume(): Unit = controller.resume()

    public fun title(view: ViewModel): String = controller.title(view)
    public fun modeHint(view: ViewModel): String = controller.modeHint(view)
    public fun watchHint(view: ViewModel): String = controller.watchHint(view)
}
