package com.colorhurry.conformance

import com.colorhurry.core.BLINK_PERIOD_MS
import com.colorhurry.core.BLINK_TICKS
import com.colorhurry.core.BleOp
import com.colorhurry.core.Color
import com.colorhurry.core.Event
import com.colorhurry.core.ReceivedColor
import com.colorhurry.core.Screen
import com.colorhurry.core.ViewModel
import kotlin.test.assertEquals
import kotlin.test.fail

internal fun parseColor(name: String): Color = when (name.trim().lowercase()) {
    "white" -> Color.White
    "red" -> Color.Red
    "orange" -> Color.Orange
    "yellow" -> Color.Yellow
    "lightgreen", "light_green", "light green" -> Color.LightGreen
    "green" -> Color.Green
    "lightblue", "light_blue", "light blue" -> Color.LightBlue
    "blue" -> Color.Blue
    "purple" -> Color.Purple
    "pink" -> Color.Pink
    else -> fail("unknown color '$name'")
}

internal fun parseScreen(name: String): Screen = when (name.trim().lowercase().replace(" ", "")) {
    "modeselect", "mode" -> Screen.ModeSelect
    "picker" -> Screen.Picker
    "caller" -> Screen.Caller
    else -> fail("unknown screen '$name'")
}

private val NUMBER_WORDS = listOf("zero", "once", "twice", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

internal fun parseNumber(word: String): Int = word.toIntOrNull() ?: when (word) {
    "one" -> 1
    "two" -> 2
    else -> NUMBER_WORDS.indexOf(word).takeIf { it >= 0 } ?: fail("unknown number '$word'")
}

/** The state of one scenario. The port of `ColorHurryWorld`. */
internal class World(val harness: Harness) {
    /** The view when the Given part ended, for "nothing changes". */
    var snapshot: ViewModel? = null
    var encoded: ByteArray? = null
    var decoded: ReceivedColor? = null
    var decodedSet = false

    val view: ViewModel get() = harness.view

    fun boot() = harness.send(Event.Boot)

    fun skip(times: Int) = repeat(times) { harness.send(Event.Skip) }

    fun activate() = harness.send(Event.ActivateColor)

    /** Mode select: steps 0 to 4 are Picker on channel `step`, 5 to 9 Caller on `9 - step`. */
    fun enter(screen: Screen, channel: Int) {
        check(channel < 5) { "channel must be 0 to 4" }
        skip(if (screen == Screen.Picker) channel else 9 - channel)
        activate()
        assertEquals(screen, view.screen)
        assertEquals(channel, view.channel)
    }

    /** Picker: Skip until [color] is selected. Entering on channel `n` selects color `n`. */
    fun select(color: Color) = skip((color.index + 10 - view.channel) % 10)

    fun countdownTones(): List<ObservedTone> = harness.toneLog.filter { it.isCountdownStep }

    /** Advance virtual time until [n] more countdown beats have played. */
    fun beats(n: Int) {
        val target = countdownTones().size + n
        while (countdownTones().size < target) harness.advanceToNextTimer()
    }

    /** End of the Given part: forget the setup effects, remember the view. */
    fun settle() {
        harness.clearLogs()
        snapshot = view
    }

    fun lastBroadcast(): Color? {
        val op = harness.bleLog.lastOrNull { it is BleOp.Broadcast } as BleOp.Broadcast?
        return op?.color ?: if (op == null) fail("no broadcast in ${harness.bleLog}") else null
    }

    /** The LED toggles within one blink phase while all others stay as they are. */
    fun assertBlinks(led: Int) {
        val before = view.leds
        harness.advanceMs((BLINK_TICKS * BLINK_PERIOD_MS).toLong())
        val after = view.leds
        before.indices.forEach { i ->
            assertEquals(i == led, before[i] != after[i], "LED $i: $before then $after")
        }
    }

    /** Boot, as a caller-only game if asked, and Skip to the chosen step. */
    fun modeSelect(game: String, role: String?, channel: Int) {
        val callerOnly = game == "a caller-only game"
        if (callerOnly) harness.send(Event.CallerOnly)
        boot()
        if (role != null) {
            // Caller-only mode select starts at Caller on channel 0 and walks 4, 3, 2, 1.
            skip(
                when {
                    callerOnly -> (5 - channel) % 5
                    role == "Picker" -> channel
                    else -> 9 - channel
                },
            )
        }
        settle()
    }
}
