package com.colorhurry.conformance

import com.colorhurry.core.Effect
import com.colorhurry.core.Event
import com.colorhurry.core.TimerId
import com.colorhurry.core.TimerOutcome
import com.colorhurry.core.ViewModel
import com.colorhurry.runtime.ColorHurryStore
import com.colorhurry.runtime.CoroutineTimeHandler
import com.colorhurry.runtime.ShellEffect
import com.colorhurry.runtime.TimeHandler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/**
 * Drives the Orbit store with the shipped [CoroutineTimeHandler] on the virtual
 * time of `kotlinx-coroutines-test`. Nothing is faked but the clock and the
 * random source: the scenarios run through the same code as the apps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class StoreHarness : Harness() {
    private val test = TestScope()
    private val scheduler = test.testScheduler
    private val dues = mutableMapOf<TimerId, Long>()
    private val heldRandom = ArrayDeque<CompletableDeferred<Int>>()

    /**
     * 0 ms timers that wait for the next step of the clock. `delay(0)` does not
     * suspend, so the shipped handler fires them at once, as every real shell
     * does. The Rust harness fires a timer only when time advances, so that a
     * scenario sees the state right after an event; this keeps that rule.
     */
    private val zeroTimers = mutableListOf<Pair<TimerId, (TimerOutcome) -> Unit>>()

    /** Wraps the shipped handler only to log, like the Rust harness logs. */
    private inner class Recording(scope: CoroutineScope) : TimeHandler {
        private val real = CoroutineTimeHandler(scope)

        override fun notifyAfter(request: Effect.NotifyAfter, onOutcome: (TimerOutcome) -> Unit) {
            timerLog += request.millis.toLong()
            dues[request.id] = scheduler.currentTime + request.millis
            if (request.millis == 0) {
                zeroTimers += request.id to onOutcome
                return
            }
            real.notifyAfter(request) { dues.remove(it.id); onOutcome(it) }
        }

        override fun clear(id: TimerId) {
            clearLog += id
            val zero = zeroTimers.firstOrNull { it.first == id }
            if (zero != null) {
                zeroTimers.remove(zero)
                dues.remove(id)
                zero.second(TimerOutcome.Cleared(id))
            } else {
                real.clear(id)
            }
        }
    }

    private val store = ColorHurryStore(
        scope = test.backgroundScope,
        capabilities = {
            randomRequests++
            randomQueue.removeFirstOrNull() ?: CompletableDeferred<Int>().also { heldRandom.addLast(it) }.await()
        },
        dispatcher = StandardTestDispatcher(scheduler),
        time = { Recording(it) },
    )

    init {
        test.backgroundScope.launch(StandardTestDispatcher(scheduler)) {
            store.shellEffects.collect { effect ->
                when (effect) {
                    is ShellEffect.PlayTone -> toneLog += ObservedTone(scheduler.currentTime, effect.sequence)
                    is ShellEffect.Ble -> bleLog += effect.op
                }
            }
        }
        scheduler.runCurrent()
    }

    override val view: ViewModel get() = store.view.value

    override fun send(event: Event) {
        store.dispatch(event)
        scheduler.runCurrent()
    }

    override fun answerRandom(byte: Int) {
        val request = heldRandom.removeFirstOrNull() ?: error("the core has not requested a random byte")
        request.complete(byte)
        scheduler.runCurrent()
    }

    /** Fire the 0 ms timers that are due now, and the ones they start. */
    private fun fireZeroTimers() {
        while (zeroTimers.isNotEmpty()) {
            val (id, onOutcome) = zeroTimers.removeAt(0)
            dues.remove(id)
            onOutcome(TimerOutcome.Completed(id))
            scheduler.runCurrent()
        }
    }

    override fun advanceMs(ms: Long) {
        if (ms > 0) fireZeroTimers()
        scheduler.advanceTimeBy(ms)
        scheduler.runCurrent()
    }

    override fun advanceToNextTimer() {
        if (zeroTimers.isNotEmpty()) return fireZeroTimers()
        val due = dues.values.minOrNull() ?: error("no pending timer")
        val now = scheduler.currentTime
        if (due > now) scheduler.advanceTimeBy(due - now)
        scheduler.runCurrent()
    }
}
