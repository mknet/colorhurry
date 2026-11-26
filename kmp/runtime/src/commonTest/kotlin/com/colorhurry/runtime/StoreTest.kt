package com.colorhurry.runtime

import com.colorhurry.core.BleOp
import com.colorhurry.core.Color
import com.colorhurry.core.Event
import com.colorhurry.core.Model
import com.colorhurry.core.Palette
import com.colorhurry.core.Rgb
import com.colorhurry.core.Screen
import com.colorhurry.core.Tones
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.orbitmvi.orbit.test.testWithExternalState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StoreTest {
    /** Mode select on ring step 9: Apply enters Caller on channel 0. */
    private val callerChoice = Model(modeStep = 9)

    private fun TestScope.store(byte: Int = 1, model: Model = Model()) = ColorHurryStore(
        scope = backgroundScope,
        capabilities = { byte },
        dispatcher = StandardTestDispatcher(testScheduler),
        initialModel = model,
    )

    @Test
    fun orbitTestSeesTheRoundStart() = runTest {
        store(byte = 1, model = callerChoice).testWithExternalState(this) {
            containerHost.dispatch(Event.ActivateColor)
            expectExternalState { copy(screen = Screen.Caller, modeChoice = null, leds = List(10) { Rgb.OFF }) }
            expectSideEffect(ShellEffect.PlayTone(Tones.apply()))
            expectSideEffect(ShellEffect.Ble(BleOp.Off))
            // The random byte 1 makes Red the target: the full ring is lit.
            val red = Palette.spectrumRgb(Color.Red)
            expectExternalState { copy(countdownActive = true, leds = List(10) { red }) }
            expectSideEffect(ShellEffect.Ble(BleOp.Caller(0, Color.Red)))
            // The first beat comes at once: tone 0, LED 0 goes off.
            // State and side effects are two flows, so the test reads them in the order they arrive.
            expectExternalState { copy(countdownStep = 1, leds = listOf(Rgb.OFF) + List(9) { red }) }
            expectSideEffect(ShellEffect.PlayTone(Tones.countdownStep(0)))
            cancelAndIgnoreRemainingItems()
        }
    }

    @Test
    fun countdownRunsOnVirtualTime() = runTest {
        val store = store(byte = 1, model = callerChoice)
        val effects = mutableListOf<ShellEffect>()
        backgroundScope.launch { store.shellEffects.collect { effects += it } }
        runCurrent()

        store.dispatch(Event.ActivateColor)
        runCurrent()
        assertEquals(1, store.view.value.countdownStep)

        advanceTimeBy(3_001)
        assertEquals(4, store.view.value.countdownStep)
        assertEquals(4, effects.count { it is ShellEffect.PlayTone && it.sequence.steps.single().ms == 200 })

        // The Picker sends the target: no explosion, the next round starts with the next byte.
        store.dispatch(Event.ColorReceived(0, Color.Red))
        runCurrent()
        assertTrue(ShellEffect.PlayTone(Tones.explosion()) !in effects)
        assertEquals(1, store.view.value.countdownStep)
    }

    @Test
    fun pauseClearsEveryTimer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var handler: CoroutineTimeHandler? = null
        val store = ColorHurryStore(backgroundScope, { 1 }, dispatcher, time = { CoroutineTimeHandler(it).also { h -> handler = h } })
        store.dispatch(Event.Boot)
        advanceTimeBy(120)
        assertEquals(1, handler?.pendingCount)

        store.dispatch(Event.Pause)
        runCurrent()
        assertEquals(0, handler?.pendingCount)
        val paused = store.view.value
        advanceTimeBy(5_000)
        assertEquals(paused, store.view.value)
    }
}
