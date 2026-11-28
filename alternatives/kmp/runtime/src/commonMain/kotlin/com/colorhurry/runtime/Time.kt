package com.colorhurry.runtime

import com.colorhurry.core.Effect
import com.colorhurry.core.TimerId
import com.colorhurry.core.TimerOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Answers the timer effects of the core. */
public interface TimeHandler {
    /** Calls [onOutcome] with `Completed` after the duration, or with `Cleared` on [clear]. */
    public fun notifyAfter(request: Effect.NotifyAfter, onOutcome: (TimerOutcome) -> Unit)

    /** Frees the timer [id]. Its pending request gets `Cleared`, and never `Completed`. */
    public fun clear(id: TimerId)
}

/**
 * The timer handler for every platform: one coroutine per timer.
 *
 * Crux ships one handler per shell language (`TaskTimeHandler` for Swift,
 * `CoroutineTimeHandler` for Kotlin) and the web shell and the board write
 * their own. This one is common Kotlin and runs on the JVM, Android, Apple,
 * Wasm and JS alike. [scope] must run on one thread at a time.
 */
public class CoroutineTimeHandler(private val scope: CoroutineScope) : TimeHandler {
    private class Pending(val job: Job, val onOutcome: (TimerOutcome) -> Unit)

    private val pending = HashMap<TimerId, Pending>()

    override fun notifyAfter(request: Effect.NotifyAfter, onOutcome: (TimerOutcome) -> Unit) {
        val job = scope.launch {
            delay(request.millis.toLong())
            if (pending.remove(request.id) != null) onOutcome(TimerOutcome.Completed(request.id))
        }
        pending[request.id] = Pending(job, onOutcome)
    }

    override fun clear(id: TimerId) {
        val timer = pending.remove(id) ?: return
        timer.job.cancel()
        timer.onOutcome(TimerOutcome.Cleared(id))
    }

    /** Timers that are still pending, for tests and diagnostics. */
    public val pendingCount: Int get() = pending.size
}
