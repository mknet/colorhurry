package com.colorhurry.conformance

import com.colorhurry.core.BleOp
import com.colorhurry.core.Color
import com.colorhurry.core.Event
import com.colorhurry.core.NUM_LEDS
import com.colorhurry.core.Palette
import com.colorhurry.core.Rgb
import com.colorhurry.core.TimerId
import com.colorhurry.core.ToneSequence
import com.colorhurry.core.ViewModel

internal data class ObservedTone(val atMs: Long, val steps: List<Pair<Int, Int>>) {
    constructor(atMs: Long, sequence: ToneSequence) : this(atMs, sequence.steps.map { it.hz to it.ms })

    val isExplosion: Boolean get() = steps.size == 10 && steps.first().first == 180
    val isCountdownStep: Boolean get() = steps.size == 1 && steps[0].second == 200
}

/**
 * The effect runtime for the spec scenarios: virtual time, scripted entropy, logs.
 * The port of `crates/core/tests/cucumber/harness.rs`. Timers fire only when
 * virtual time advances, and a random request waits for an answer if no byte is queued.
 */
internal abstract class Harness {
    abstract val view: ViewModel

    abstract fun send(event: Event)

    abstract fun advanceMs(ms: Long)

    abstract fun advanceToNextTimer()

    abstract fun answerRandom(byte: Int)

    val randomQueue = ArrayDeque<Int>()
    val bleLog = mutableListOf<BleOp>()
    val toneLog = mutableListOf<ObservedTone>()
    val timerLog = mutableListOf<Long>()
    val clearLog = mutableListOf<TimerId>()
    var randomRequests = 0

    fun clearLogs() {
        randomRequests = 0
        bleLog.clear()
        toneLog.clear()
        timerLog.clear()
        clearLog.clear()
    }

    fun ledIsOff(index: Int): Boolean = view.leds[index % NUM_LEDS] == Rgb.OFF

    fun allLedsEqual(color: Color): Boolean = view.leds.all { it == Palette.spectrumRgb(color) }
}
