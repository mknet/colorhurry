package com.colorhurry.conformance

import com.colorhurry.core.ColorHurry
import com.colorhurry.core.Effect
import com.colorhurry.core.Event
import com.colorhurry.core.Model
import com.colorhurry.core.ViewModel

/** Drives the pure core: `ColorHurry.update` and nothing else. */
internal class CoreHarness : Harness() {
    private class Pending(val dueMs: Long, val request: Effect.NotifyAfter)

    private var model = Model()
    private var nowMs = 0L
    private val timers = mutableListOf<Pending>()
    private val heldRandom = ArrayDeque<Effect.Random>()

    override val view: ViewModel get() = ColorHurry.view(model)

    override fun send(event: Event) {
        val update = ColorHurry.update(event, model)
        model = update.model
        handle(update.effects)
    }

    override fun answerRandom(byte: Int) {
        val request = heldRandom.removeFirstOrNull() ?: error("the core has not requested a random byte")
        send(request.resolve(byte))
    }

    override fun advanceMs(ms: Long) {
        val target = nowMs + ms
        while (true) {
            val due = timers.filter { it.dueMs <= target }.minOfOrNull { it.dueMs } ?: break
            nowMs = maxOf(nowMs, due)
            resolveDue()
        }
        nowMs = target
        resolveDue()
    }

    override fun advanceToNextTimer() {
        val due = timers.minOfOrNull { it.dueMs } ?: error("no pending timer")
        nowMs = maxOf(nowMs, due)
        resolveDue()
    }

    private fun handle(effects: List<Effect>) {
        for (effect in effects) {
            when (effect) {
                Effect.Render -> Unit
                is Effect.NotifyAfter -> {
                    timerLog += effect.millis.toLong()
                    timers += Pending(nowMs + effect.millis, effect)
                }
                is Effect.ClearTimer -> {
                    // A cleared timer never fires; its request gets `Cleared`.
                    clearLog += effect.id
                    val pending = timers.firstOrNull { it.request.id == effect.id }
                    if (pending != null) {
                        timers.remove(pending)
                        send(pending.request.cleared())
                    }
                }
                Effect.Random -> {
                    randomRequests++
                    val byte = randomQueue.removeFirstOrNull()
                    if (byte != null) send(Effect.Random.resolve(byte)) else heldRandom.addLast(Effect.Random)
                }
                is Effect.PlayTone -> toneLog += ObservedTone(nowMs, effect.sequence)
                is Effect.Ble -> bleLog += effect.op
            }
        }
    }

    private fun resolveDue() {
        while (true) {
            val pending = timers.firstOrNull { it.dueMs <= nowMs } ?: break
            timers.remove(pending)
            send(pending.request.completed())
        }
    }
}
