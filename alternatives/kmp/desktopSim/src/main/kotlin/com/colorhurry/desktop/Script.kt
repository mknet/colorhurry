package com.colorhurry.desktop

import com.colorhurry.core.Rgb
import com.colorhurry.core.Screen
import com.colorhurry.core.ViewModel
import com.colorhurry.runtime.displayName

/**
 * The script format of `crates/sim/src/script.rs`, so both simulators run the
 * same files:
 *
 * ```text
 * press a            # short click on A (also: b)
 * hold b 300         # hold B for 300 ms
 * wait 500           # wait 500 ms
 * expect screen caller          # modeselect | picker | caller
 * expect channel 4
 * expect led 3 off              # off | lit | #rrggbb
 * expect picker orange          # the selected Picker color
 * quit
 * ```
 *
 * An `expect` retries for up to one second.
 */
sealed interface Command {
    data class Press(val button: Char) : Command

    data class Hold(val button: Char, val ms: Long) : Command

    data class Wait(val ms: Long) : Command

    data class Expect(val check: Check) : Command

    data object Quit : Command
}

sealed interface Check {
    data class ScreenIs(val screen: Screen) : Check

    data class ChannelIs(val channel: Int) : Check

    data class Led(val index: Int, val state: String) : Check

    data class Picker(val color: String) : Check
}

/** Cut a `#` comment. A `#` right before a hex digit is a color (`#ff7800`), not a comment. */
private fun stripComment(line: String): String {
    for (i in line.indices) {
        if (line[i] == '#' && line.getOrNull(i + 1)?.let { it.isDigit() || it.lowercaseChar() in 'a'..'f' } != true) {
            return line.substring(0, i)
        }
    }
    return line
}

fun parseScript(text: String): List<Pair<Int, Command>> = text.lines().mapIndexedNotNull { i, raw ->
    val words = stripComment(raw).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return@mapIndexedNotNull null
    fun bad(): Nothing = throw IllegalArgumentException("line ${i + 1}: cannot read `${raw.trim()}`")
    fun button(w: String) = w.singleOrNull()?.takeIf { it == 'a' || it == 'b' } ?: bad()
    val command = when (words[0]) {
        "press" -> Command.Press(button(words.getOrNull(1) ?: bad()))
        "hold" -> Command.Hold(button(words.getOrNull(1) ?: bad()), words.getOrNull(2)?.toLongOrNull() ?: bad())
        "wait" -> Command.Wait(words.getOrNull(1)?.toLongOrNull() ?: bad())
        "quit" -> Command.Quit
        "expect" -> Command.Expect(
            when (words.getOrNull(1)) {
                "screen" -> Check.ScreenIs(
                    when (words.getOrNull(2)) {
                        "modeselect" -> Screen.ModeSelect
                        "picker" -> Screen.Picker
                        "caller" -> Screen.Caller
                        else -> bad()
                    },
                )
                "channel" -> Check.ChannelIs(words.getOrNull(2)?.toIntOrNull() ?: bad())
                "led" -> Check.Led(words.getOrNull(2)?.toIntOrNull() ?: bad(), words.getOrNull(3) ?: bad())
                "picker" -> Check.Picker(words.getOrNull(2) ?: bad())
                else -> bad()
            },
        )
        else -> bad()
    }
    (i + 1) to command
}

private fun hex(rgb: Rgb) = "#%02x%02x%02x".format(rgb.r, rgb.g, rgb.b)

/** Null if the check holds, else what the board shows instead. */
fun Check.failure(view: ViewModel): String? = when (this) {
    is Check.ScreenIs -> if (view.screen == screen) null else "screen is ${view.screen}"
    is Check.ChannelIs -> if (view.channel == channel) null else "channel is ${view.channel}"
    is Check.Led -> {
        val led = view.leds[index]
        val ok = when (state) {
            "off" -> led == Rgb.OFF
            "lit" -> led != Rgb.OFF
            else -> hex(led) == state.lowercase()
        }
        if (ok) null else "LED $index is ${hex(led)}"
    }
    is Check.Picker -> {
        val name = view.pickerColor?.displayName?.replace(" ", "")?.lowercase()
        if (name == color.lowercase()) null else "picker color is ${view.pickerColor}"
    }
}

class ScriptOutcome(val failures: Int, val quit: Boolean)

/** Runs [lines] against the controller's view. Blocks the calling thread. */
fun runScript(lines: List<Pair<Int, Command>>, press: (Char) -> Unit, view: () -> ViewModel): ScriptOutcome {
    var failures = 0
    for ((n, command) in lines) {
        when (command) {
            is Command.Press -> {
                press(command.button)
                Thread.sleep(PRESS_MS)
            }
            is Command.Hold -> {
                press(command.button)
                Thread.sleep(command.ms)
            }
            is Command.Wait -> Thread.sleep(command.ms)
            Command.Quit -> return ScriptOutcome(failures, true)
            is Command.Expect -> {
                val deadline = System.currentTimeMillis() + EXPECT_TIMEOUT_MS
                var failure = command.check.failure(view())
                while (failure != null && System.currentTimeMillis() < deadline) {
                    Thread.sleep(10)
                    failure = command.check.failure(view())
                }
                if (failure == null) {
                    println("line $n: ok   $command")
                } else {
                    failures++
                    println("line $n: FAIL $command: $failure")
                }
            }
        }
    }
    return ScriptOutcome(failures, false)
}

private const val PRESS_MS = 60L
private const val EXPECT_TIMEOUT_MS = 1000L
