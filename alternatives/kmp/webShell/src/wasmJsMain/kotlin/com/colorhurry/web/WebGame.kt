package com.colorhurry.web

import com.colorhurry.core.BleOp
import com.colorhurry.core.Protocol
import com.colorhurry.core.ReceivedColor
import com.colorhurry.core.ToneSequence
import com.colorhurry.core.Tones
import com.colorhurry.runtime.GameController
import com.colorhurry.runtime.Radio
import com.colorhurry.runtime.RadioListener
import com.colorhurry.runtime.TonePlayer

/** Web Audio: the browser schedules the steps back to back. */
public object WebTonePlayer : TonePlayer {
    override fun play(sequence: ToneSequence) {
        if (sequence == Tones.explosion()) RoundLog.explosion()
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
        RoundLog.radio(op)
        when (op) {
            is BleOp.Caller -> listener.onStatus("Caller ch${op.channel}: waiting for ${op.color} from the linked board")
            is BleOp.Broadcast -> if (op.color != null) listener.onStatus("A browser tab cannot advertise ${op.color}; use a board or Android as Picker")
            else -> Unit
        }
    }

    /** Let the user choose a board and feed its color advertisements to the core. */
    public fun connect(): Unit = watchBoard(
        Protocol.COMPANY_ID,
        onPayload = { csv ->
            val payload = csv.split(',').map { it.toInt().toByte() }.toByteArray()
            RoundLog.received(Protocol.decodeColor(payload))
            listener.onPayload(payload)
        },
        onStatus = listener::onStatus,
        onLog = ::gameLog,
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

/**
 * The browser console log of what the shell sees during a Caller round: the
 * target, what arrives over the air, and how the round ends. Diagnostics
 * only; the core alone decides a hit.
 */
private object RoundLog {
    private var target: ReceivedColor? = null
    private var last: ReceivedColor? = null
    private var packets = 0
    private var matched = false
    private var exploded = false

    fun radio(op: BleOp) {
        when (op) {
            is BleOp.Caller -> {
                target = ReceivedColor(op.channel, op.color)
                matched = false
                exploded = false
                gameLog("round: target ${op.color} on ch${op.channel}")
            }
            BleOp.Off -> {
                val t = target ?: return
                val how = when {
                    exploded -> "explosion, round lost"
                    matched -> "hit, countdown stopped"
                    else -> "ended without a match (Skip, Mode or pause)"
                }
                gameLog("round over: $how (target ${t.color} on ch${t.channel}, $packets packets so far)")
                target = null
            }
            else -> Unit
        }
    }

    fun received(color: ReceivedColor?) {
        packets++
        if (color != last) {
            last = color
            gameLog("received: " + (color?.let { "${it.color} on ch${it.channel}" } ?: "a payload that is not a v4 color") + " (packet $packets)")
        }
        val t = target ?: return
        if (!matched && color == t) {
            matched = true
            gameLog("received matches the target ${t.color} on ch${t.channel}")
        }
    }

    fun explosion() {
        exploded = true
    }
}
