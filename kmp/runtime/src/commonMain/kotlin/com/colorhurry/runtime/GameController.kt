package com.colorhurry.runtime

import com.colorhurry.core.BleOp
import com.colorhurry.core.Event
import com.colorhurry.core.Protocol
import com.colorhurry.core.ReceivedColor
import com.colorhurry.core.ToneSequence
import com.colorhurry.core.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Plays tone sequences one after the other. */
public interface TonePlayer {
    public fun play(sequence: ToneSequence)

    /** Stops the tone that plays and drops the queued ones. */
    public fun stop()
}

/** The radio of a platform: BLE, Web Bluetooth or the UDP of the simulator. */
public interface Radio {
    /** The platform can send a color, so it can be Picker. */
    public val canBroadcast: Boolean

    /**
     * Send `CallerOnly` before `Boot`. The Apple apps do; the web shell cannot
     * broadcast either, but keeps the full mode select, as the spec says.
     */
    public val limitToCaller: Boolean get() = !canBroadcast

    /** Perform what the core wants on air. */
    public fun apply(op: BleOp)

    /** Switch everything off for good. */
    public fun close() {}
}

/** Lets a radio report what it received and how it is doing. */
public interface RadioListener {
    /** A manufacturer payload after the company ID. The core owns the wire format. */
    public fun onPayload(payload: ByteArray)

    public fun onColor(color: ReceivedColor)

    public fun onStatus(status: String)
}

/**
 * One controller for every KMP shell: Android, iOS, macOS, watchOS, desktop and
 * the browser. It holds the [ColorHurryStore], forwards input as domain events
 * and performs the side effects with the platform's [TonePlayer] and [Radio].
 *
 * The Rust apps have one controller per shell language (Swift and Kotlin);
 * here it exists once. No game rule lives here.
 */
public class GameController(
    tones: (GameController) -> TonePlayer,
    radio: (RadioListener) -> Radio,
    public val platformName: String,
    capabilities: Capabilities = DefaultCapabilities,
    effectDispatcher: CoroutineDispatcher = Dispatchers.Main,
    storeDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : RadioListener {
    private val scope = CoroutineScope(SupervisorJob() + effectDispatcher)
    public val store: ColorHurryStore = ColorHurryStore(scope, capabilities, storeDispatcher)
    private val tonePlayer = tones(this)
    private val radio = radio(this)
    private val _status = MutableStateFlow("BLE idle")
    private var booted = false

    public val view: StateFlow<ViewModel> get() = store.view
    public val bleStatus: StateFlow<String> = _status.asStateFlow()
    public val canBroadcast: Boolean get() = radio.canBroadcast

    init {
        scope.launch {
            store.shellEffects.collect { effect ->
                when (effect) {
                    is ShellEffect.PlayTone -> tonePlayer.play(effect.sequence)
                    is ShellEffect.Ble -> this@GameController.radio.apply(effect.op)
                }
            }
        }
    }

    /** Starts the core. A shell that cannot broadcast first limits mode select to Caller. */
    public fun boot() {
        if (booted) return
        booted = true
        if (radio.limitToCaller) store.dispatch(Event.CallerOnly)
        store.dispatch(Event.Boot)
    }

    public fun skip() {
        store.dispatch(Event.Skip)
    }

    public fun activate() {
        store.dispatch(Event.ActivateColor)
    }

    /** Stops the tones, then pauses the core. The core stops its timers and the radio. */
    public fun pause() {
        tonePlayer.stop()
        store.dispatch(Event.Pause)
    }

    /** Lets the core continue where it stopped. */
    public fun resume() {
        store.dispatch(Event.Resume)
    }

    /** Stops the tones, then goes back to mode select. */
    public fun reset() {
        tonePlayer.stop()
        store.dispatch(Event.Reset)
    }

    override fun onPayload(payload: ByteArray) {
        Protocol.decodeColor(payload)?.let(::onColor)
    }

    override fun onColor(color: ReceivedColor) {
        store.dispatch(Event.ColorReceived(color.channel, color.color))
    }

    override fun onStatus(status: String) {
        _status.value = status
    }

    public fun modeHint(view: ViewModel): String = Hints.mode(view, radio.canBroadcast, platformName)

    public fun watchHint(view: ViewModel): String = Hints.watch(view)

    public fun title(view: ViewModel): String = Hints.title(view)

    /** Stops tones, radio and timers. */
    public fun close() {
        tonePlayer.stop()
        radio.close()
        scope.cancel()
    }
}
