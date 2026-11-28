package com.colorhurry.conformance

import com.colorhurry.core.BleOp
import com.colorhurry.core.Event
import com.colorhurry.core.ModeChoice
import com.colorhurry.core.ModeRole
import com.colorhurry.core.Palette
import com.colorhurry.core.Protocol
import com.colorhurry.core.Rgb
import com.colorhurry.core.Screen
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class StepDef(val keyword: Keyword, val pattern: Regex, val run: World.(List<String>) -> Unit)

private class StepBuilder {
    val defs = mutableListOf<StepDef>()

    private fun add(keyword: Keyword, pattern: String, run: World.(List<String>) -> Unit) {
        defs += StepDef(keyword, Regex(if (pattern.startsWith("^")) pattern else "^${Regex.escape(pattern)}$"), run)
    }

    fun given(pattern: String, run: World.(List<String>) -> Unit) = add(Keyword.Given, pattern, run)

    fun `when`(pattern: String, run: World.(List<String>) -> Unit) = add(Keyword.When, pattern, run)

    fun then(pattern: String, run: World.(List<String>) -> Unit) = add(Keyword.Then, pattern, run)
}

private fun hex(text: String): ByteArray = text.split(' ').map { it.toInt(16).toByte() }.toByteArray()

/** The step definitions, with the regular expressions of `crates/core/tests/cucumber/mod.rs`. */
internal val STEPS: List<StepDef> = StepBuilder().apply {
    // ----- Given -----
    given("^(a caller-only game|the board) in mode select$") { (game) -> modeSelect(game, null, 0) }
    given("^(a caller-only game|the board) in mode select with (Picker|Caller) on channel (\\d) chosen$") { (game, role, ch) ->
        modeSelect(game, role, ch.toInt())
    }
    given("the app is in the background") { harness.send(Event.Pause); settle() }
    given("^(\\w+) beats? (?:have|has) passed$") { (n) -> beats(parseNumber(n)); settle() }
    given("^the Picker on channel (\\d)$") { (ch) -> boot(); enter(Screen.Picker, ch.toInt()); settle() }
    given("^the Picker on channel (\\d) with (\\w+) (selected|applied)$") { (ch, chosen, state) ->
        boot()
        enter(Screen.Picker, ch.toInt())
        select(parseColor(chosen))
        if (state == "applied") activate()
        settle()
    }
    given("^the Caller on channel (\\d) with target (\\w+)$") { (ch, target) ->
        boot()
        harness.randomQueue.addLast(parseColor(target).index)
        enter(Screen.Caller, ch.toInt())
        settle()
    }
    given("^(\\d+) ms ha(?:ve|s) passed$") { (ms) -> harness.advanceMs(ms.toLong()); settle() }

    // ----- When -----
    `when`("the board boots") { boot() }
    `when`("the app goes to the background") { harness.send(Event.Pause) }
    `when`("the app comes back") { harness.send(Event.Resume) }
    `when`("the player sends Reset") { harness.send(Event.Reset) }
    `when`("the shell sends CallerOnly") { harness.send(Event.CallerOnly) }
    `when`("the explosion has played") { harness.advanceToNextTimer() }
    `when`("^the player presses (Skip|ActivateColor)$") { (button) -> if (button == "Skip") skip(1) else activate() }
    `when`("^the player presses Skip (\\w+)(?: times)?(?: without any time passing)?$") { (n) -> skip(parseNumber(n)) }
    `when`("^the player enters (Picker|Caller) on channel (\\d)$") { (screen, ch) -> enter(parseScreen(screen), ch.toInt()) }
    `when`("^the player applies (\\w+)$") { (name) -> select(parseColor(name)); activate() }
    `when`("^the shell answers the random request with (\\d+)$") { (byte) -> harness.answerRandom(byte.toInt()) }
    `when`("^(\\w+) arrives on channel (\\d)$") { (name, ch) -> harness.send(Event.ColorReceived(ch.toInt(), parseColor(name))) }
    `when`("^(\\w+) beats? (?:have|has) passed$") { (n) -> beats(parseNumber(n)) }
    `when`("^(\\d+) ms ha(?:ve|s) passed$") { (ms) -> harness.advanceMs(ms.toLong()) }
    `when`("^the (?:[\\w-]+ )*payload `([0-9A-F ]+)` arrives$") { (h) -> decoded = Protocol.decodeColor(hex(h)); decodedSet = true }
    `when`("^channel (\\d) and (\\w+) are encoded$") { (ch, name) -> encoded = Protocol.encodeColor(ch.toInt(), parseColor(name))!! }
    `when`("the result is decoded again") { decoded = Protocol.decodeColor(encoded!!); decodedSet = true }

    // ----- Then: screen and LEDs -----
    then("mode select is shown") { assertEquals(Screen.ModeSelect, view.screen) }
    then("^the board is the (Picker|Caller) on channel (\\d)$") { (screen, ch) ->
        assertEquals(parseScreen(screen), view.screen)
        assertEquals(ch.toInt(), view.channel)
    }
    then("^LED (\\d) blinks$") { (led) -> assertBlinks(led.toInt()) }
    then("^the (\\w+) LED blinks$") { (name) -> assertBlinks(parseColor(name).index) }
    then("^LED (\\d) is (on|off)$") { (led, state) -> assertEquals(state == "off", harness.ledIsOff(led.toInt()), "${view.leds}") }
    then("the ring shows the spectrum") {
        val leds = view.leds
        assertTrue(leds.count { it == Rgb.OFF } <= 1, "$leds")
        leds.forEachIndexed { i, rgb ->
            assertTrue(rgb == Palette.spectrum()[i] || rgb == Rgb.OFF, "$leds")
        }
    }
    then("^all LEDs show (\\w+)$") { (name) -> assertTrue(harness.allLedsEqual(parseColor(name)), "${view.leds}") }
    then("^(\\w+) LEDs are off$") { (n) -> assertEquals(parseNumber(n), view.leds.count { it == Rgb.OFF }) }
    then("nothing changes") {
        assertEquals(snapshot, view)
        noEffect()
    }
    then("no effect is requested") { noEffect() }

    // ----- Then: what the view names -----
    then("^the choice is (Picker|Caller) on channel (\\d)$") { (role, ch) ->
        assertEquals(ModeChoice(if (role == "Picker") ModeRole.Picker else ModeRole.Caller, ch.toInt()), view.modeChoice)
    }
    then("the view names no choice") { assertEquals(null, view.modeChoice) }
    then("the view names no Picker color") {
        assertEquals(null, view.pickerColor)
        assertTrue(!view.pickerApplied)
    }
    then("^the view names (\\w+) as (selected|applied)$") { (name, state) ->
        assertEquals(parseColor(name), view.pickerColor)
        assertEquals(state == "applied", view.pickerApplied)
    }

    // ----- Then: the Caller's round -----
    then("^the target is (\\w+)$") { (name) ->
        val rgb = Palette.spectrumRgb(parseColor(name))
        assertTrue(view.countdownActive)
        assertTrue(view.leds.all { it == rgb || it == Rgb.OFF } && rgb in view.leds, "${view.leds}")
    }
    then("the countdown begins") {
        assertTrue(view.countdownActive)
        assertEquals(0, view.countdownStep)
    }
    then("the countdown stops") { assertTrue(!view.countdownActive) }
    then("the countdown keeps running") {
        assertTrue(view.countdownActive)
        assertEquals(snapshot, view)
        assertEquals(0, harness.randomRequests)
        assertTrue(harness.bleLog.isEmpty(), "${harness.bleLog}")
    }
    then("a new random byte is requested") { assertEquals(1, harness.randomRequests) }
    then("no random byte is requested") { assertEquals(0, harness.randomRequests) }

    // ----- Then: tones and delays -----
    then("^(no explosion|the explosion) plays$") { (which) ->
        assertEquals(which == "the explosion", harness.toneLog.any { it.isExplosion }, "${harness.toneLog}")
    }
    then("^the explosion sweeps in (\\w+) (\\d+) ms steps from (\\d+) Hz down to (\\d+) Hz$") { (n, ms, from, to) ->
        val tone = harness.toneLog.first { it.isExplosion }
        assertEquals(parseNumber(n), tone.steps.size)
        assertTrue(tone.steps.all { it.second == ms.toInt() }, "$tone")
        assertTrue(tone.steps.zipWithNext().all { (a, b) -> b.first < a.first }, "$tone")
        assertEquals(from.toInt() to to.toInt(), tone.steps.first().first to tone.steps.last().first)
    }
    then("^(\\w+) descending tones have played$") { (n) ->
        val hz = countdownTones().map { it.steps[0].first }
        assertEquals(parseNumber(n), hz.size)
        assertTrue(hz.zipWithNext().all { (a, b) -> b < a }, "$hz")
    }
    then("^(\\d+) ms tones of (.+) Hz have played one second apart$") { (ms, table) ->
        val expected = table.split(',', ' ').filter { it.isNotEmpty() && it != "and" }.map { it.toInt() to ms.toInt() }
        val beats = countdownTones()
        assertEquals(expected, beats.map { it.steps[0] })
        assertTrue(beats.zipWithNext().all { (a, b) -> b.atMs - a.atMs == 1000L }, "$beats")
    }
    then("^a (\\d+) Hz tone plays for (\\d+) ms$") { (hz, ms) ->
        assertEquals(listOf(hz.toInt() to ms.toInt()), harness.toneLog.lastOrNull()?.steps, "${harness.toneLog}")
    }
    then("^(\\w+) Skip tones have played$") { (n) ->
        assertEquals(parseNumber(n), harness.toneLog.count { it.steps == listOf(380 to 55) })
    }
    then("no tone plays") { assertTrue(harness.toneLog.isEmpty(), "${harness.toneLog}") }
    then("^a (\\d+) ms timer is requested$") { (ms) -> assertTrue(ms.toLong() in harness.timerLog, "${harness.timerLog}") }
    then("no timer is requested") { assertTrue(harness.timerLog.isEmpty(), "${harness.timerLog}") }
    then("^the core clears the pending (?:blink|beat) timer$") { assertTrue(harness.clearLog.isNotEmpty(), "no timer was cleared") }

    // ----- Then: radio and payload -----
    then("the radio is off") { assertEquals(BleOp.Off, harness.bleLog.lastOrNull(), "${harness.bleLog}") }
    then("no Color Hurry advertisement is sent") { assertTrue(harness.bleLog.all { it == BleOp.Off }, "${harness.bleLog}") }
    then("^the board advertises on channel (\\d) without a color$") { (ch) ->
        assertTrue(BleOp.Picker(ch.toInt()) in harness.bleLog, "${harness.bleLog}")
        assertEquals(null, lastBroadcast())
    }
    then("^the board scans channel (\\d) for (\\w+)$") { (ch, name) ->
        assertTrue(BleOp.Caller(ch.toInt(), parseColor(name)) in harness.bleLog, "${harness.bleLog}")
    }
    then("^the payload is `([0-9A-F ]+)`$") { (h) ->
        val color = lastBroadcast() ?: error("no color is broadcast")
        val wire = Protocol.encodeColor(view.channel, color)!!.joinToString(" ") { (it.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0') }
        assertEquals(h, wire)
    }
    then("^a scanner sees the (\\w+) payload for channel (\\d)$") { (name, ch) ->
        val color = lastBroadcast() ?: error("no color is broadcast")
        val decoded = Protocol.decodeColor(Protocol.encodeColor(view.channel, color)!!)
        assertEquals(ch.toInt() to parseColor(name), decoded?.let { it.channel to it.color })
    }
    then("no color payload is advertised any more") { assertEquals(null, lastBroadcast()) }
    then("it is not turned into a ColorReceived") { assertTrue(decodedSet && decoded == null) }
    then("^the decoder returns channel (\\d) and (\\w+)$") { (ch, name) ->
        assertTrue(decodedSet)
        assertEquals(ch.toInt() to parseColor(name), decoded?.let { it.channel to it.color })
    }
}.defs

private fun World.noEffect() {
    val h = harness
    assertTrue(h.bleLog.isEmpty(), "${h.bleLog}")
    assertTrue(h.toneLog.isEmpty(), "${h.toneLog}")
    assertTrue(h.timerLog.isEmpty(), "${h.timerLog}")
    assertTrue(h.clearLog.isEmpty(), "${h.clearLog}")
    assertEquals(0, h.randomRequests)
}
