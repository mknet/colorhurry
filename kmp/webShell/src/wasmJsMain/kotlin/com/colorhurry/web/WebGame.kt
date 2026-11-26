package com.colorhurry.web

import com.colorhurry.core.BleOp
import com.colorhurry.core.Protocol
import com.colorhurry.core.ToneSequence
import com.colorhurry.runtime.GameController
import com.colorhurry.runtime.Radio
import com.colorhurry.runtime.RadioListener
import com.colorhurry.runtime.TonePlayer

/** Web Audio: the browser schedules the steps back to back. */
public object WebTonePlayer : TonePlayer {
    override fun play(sequence: ToneSequence) {
        if (sequence.steps.isNotEmpty()) audioPlay(sequence.steps.joinToString(",") { "${it.hz}:${it.ms}" })
    }

    override fun stop(): Unit = audioStop()
}

/**
 * Web Bluetooth can watch advertisements but cannot send them, so the tab is a
 * Caller. It keeps the full mode select (no `CallerOnly`), as `crates/web` does.
 */
public class WebRadio(private val listener: RadioListener) : Radio {
    override val canBroadcast: Boolean = false
    override val limitToCaller: Boolean = false

    override fun apply(op: BleOp) {
        when (op) {
            is BleOp.Caller -> listener.onStatus("Caller ch${op.channel}: waiting for ${op.color} from the linked board")
            is BleOp.Broadcast -> if (op.color != null) listener.onStatus("A browser tab cannot advertise ${op.color}; use a board or Android as Picker")
            else -> Unit
        }
    }

    /** Let the user choose a board and feed its color advertisements to the core. */
    public fun connect(): Unit = watchBoard(
        Protocol.COMPANY_ID,
        onPayload = { csv -> listener.onPayload(csv.split(',').map { it.toInt().toByte() }.toByteArray()) },
        onStatus = listener::onStatus,
    )
}

/** The shared controller with the browser's tones, radio and randomness, paused while the tab is hidden. */
public class WebGame {
    private var radio: WebRadio? = null

    public val controller: GameController = GameController(
        tones = { WebTonePlayer },
        radio = { WebRadio(it).also { r -> radio = r } },
        platformName = "Browser",
        capabilities = { cryptoByte() },
    )

    init {
        controller.onStatus(
            if (webBluetoothAvailable()) "1) CPB: Picker + apply color  2) Connect board  3) This page: Caller, same channel"
            else "Web Bluetooth unavailable: the tab plays as Caller without a board",
        )
        onVisibilityChange { hidden -> if (hidden) controller.pause() else controller.resume() }
    }

    public fun connect() {
        radio?.connect()
    }
}
