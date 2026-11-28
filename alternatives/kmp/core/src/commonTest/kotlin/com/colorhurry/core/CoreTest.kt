package com.colorhurry.core

import com.colorhurry.core.Effect.Ble
import com.colorhurry.core.Effect.NotifyAfter
import com.colorhurry.core.Effect.PlayTone
import com.colorhurry.core.Effect.Render
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The port of `crates/core/src/tests.rs`. Effects are values, so each test names the full list. */
class CoreTest {
    private var model = Model()

    private fun send(event: Event): List<Effect> {
        val update = ColorHurry.update(event, model)
        model = update.model
        return update.effects
    }

    private fun enterCaller() {
        repeat(5) { send(Event.Skip) }
        send(Event.ActivateColor)
        assertEquals(Screen.Caller, model.screen)
        assertEquals(Round.Waiting, model.round)
    }

    private fun List<Effect>.timer(): NotifyAfter = filterIsInstance<NotifyAfter>().single()

    /** Runs a round from [byte] to the end of its countdown and returns the effects of the last beat. */
    private fun runCountdown(byte: Int): List<Effect> {
        var effects = send(Event.RandomByte(byte))
        repeat(COUNTDOWN_STEPS) {
            effects = send(effects.timer().completed())
            if (model.round == Round.Waiting) return effects
        }
        error("the countdown did not end")
    }

    @Test
    fun modeSelectActivateEntersPicker() {
        assertEquals(
            listOf(PlayTone(Tones.apply()), Ble(BleOp.Picker(0)), Ble(BleOp.Broadcast(null)), Render, NotifyAfter(TimerId(1), 50, Timer.Blink)),
            send(Event.ActivateColor),
        )
        assertEquals(Screen.Picker, model.screen)
    }

    @Test
    fun modeSelectLeftThenActivateEntersCaller() {
        enterCaller()
        val effects = send(Event.RandomByte(3))
        assertIs<Round.Running>(model.round)
        assertEquals(
            listOf(Ble(BleOp.Caller(model.channel, Palette.colorFromEntropy(3))), Render, NotifyAfter(effects.timer().id, 0, Timer.Beat)),
            effects,
        )
    }

    @Test
    fun matchOnlyThroughCoreNoExplosion() {
        // Given a Caller on channel 4, three beats into the countdown, target Red
        model = Model(screen = Screen.Caller, role = Role.Caller(4), round = Round.Running(Color.Red, 3))
        // When the target arrives on the Caller's channel
        val effects = send(Event.ColorReceived(4, Color.Red))
        // Then the round ends, the radio goes off, and the core asks for the next target
        assertEquals(Round.Waiting, model.round)
        assertEquals(listOf(Ble(BleOp.Off), Render, Effect.Random), effects)
    }

    @Test
    fun wrongChannelIgnored() {
        enterCaller()
        send(Event.RandomByte(2))
        val target = (model.round as Round.Running).target
        assertEquals(emptyList(), send(Event.ColorReceived((model.channel + 1) % 5, target)))
        assertIs<Round.Running>(model.round)
    }

    @Test
    fun wrongColorIgnored() {
        enterCaller()
        send(Event.RandomByte(2))
        val target = (model.round as Round.Running).target
        val other = Color.fromIndex((target.index + 1) % NUM_LEDS)!!
        assertEquals(emptyList(), send(Event.ColorReceived(model.channel, other)))
        assertIs<Round.Running>(model.round)
    }

    @Test
    fun afterBeatsExplosionThenRandom() {
        enterCaller()
        val effects = runCountdown(0)
        val lastTone = Tones.countdownStep(COUNTDOWN_STEPS - 1)
        val explosion = Tones.explosion()
        val wait = effects.timer()
        assertEquals(
            listOf(PlayTone(lastTone), PlayTone(explosion), Ble(BleOp.Off), Render, NotifyAfter(wait.id, lastTone.totalMs + explosion.totalMs, Timer.Explosion)),
            effects,
        )
        assertEquals(listOf(Effect.Random), send(wait.completed()))
    }

    @Test
    fun resetDuringTheExplosionClearsItsTimer() {
        enterCaller()
        val wait = runCountdown(0).timer()
        val effects = send(Event.Reset)
        assertTrue(Effect.ClearTimer(wait.id) in effects, "$effects")
        // The cleared timer and a late answer do not change the game.
        assertEquals(emptyList(), send(wait.cleared()))
        assertEquals(emptyList(), send(wait.completed()))
        assertEquals(Screen.ModeSelect, model.screen)
    }

    @Test
    fun pickerApplyBroadcastsNamedColor() {
        send(Event.ActivateColor)
        val blink = model.blinkTimer!!
        assertEquals(
            listOf(Effect.ClearTimer(blink), PlayTone(Tones.apply()), Ble(BleOp.Broadcast(Color.White)), Render),
            send(Event.ActivateColor),
        )
    }

    @Test
    fun beatTimerPeriodIsCoreConstant() {
        enterCaller()
        val kick = send(Event.RandomByte(0)).timer()
        assertEquals(0, kick.millis)
        val effects = send(kick.completed())
        assertEquals(listOf(PlayTone(Tones.countdownStep(0)), Render, NotifyAfter(effects.timer().id, BEAT_PERIOD_MS, Timer.Beat)), effects)
    }

    @Test
    fun everyBlinkTickSchedulesTheNext() {
        var effects = send(Event.Boot)
        repeat(3) {
            assertEquals(Render, effects.first())
            effects = send(effects.timer().completed())
        }
        assertEquals(listOf(Render, NotifyAfter(model.blinkTimer!!, BLINK_PERIOD_MS, Timer.Blink)), effects)
    }

    @Test
    fun everyRingStepEntersItsRoleAndChannel() {
        for (step in 0 until NUM_LEDS) {
            model = Model()
            repeat(step) { send(Event.Skip) }
            send(Event.ActivateColor)
            val expected = if (step < 5) Screen.Picker to step else Screen.Caller to 9 - step
            assertEquals(expected, model.screen to model.channel, "step $step")
        }
    }

    @Test
    fun skipsWalkTheSpectrumInOrder() {
        Color.entries.forEachIndexed { skips, color ->
            model = Model()
            send(Event.ActivateColor)
            repeat(skips) { send(Event.Skip) }
            assertTrue(Ble(BleOp.Broadcast(color)) in send(Event.ActivateColor))
        }
    }

    @Test
    fun aStaleTimerAnswerIsIgnored() {
        val first = send(Event.Boot).timer()
        send(first.completed())
        // The same timer answers twice: the core does not count a second tick.
        val before = model
        assertEquals(emptyList(), send(first.completed()))
        assertEquals(before, model)
    }

    @Test
    fun updateIsPure() {
        val start = Model()
        assertEquals(ColorHurry.update(Event.Boot, start), ColorHurry.update(Event.Boot, start))
        assertEquals(Model(), start)
    }

    @Test
    fun paletteIdentityEntropyMatchesIndex() {
        for (i in 0 until NUM_LEDS) {
            val c = Palette.colorFromEntropy(i)
            assertEquals(i, c.index)
            assertEquals(c, Palette.colorFromEntropy(i + 10 * NUM_LEDS))
        }
    }
}
