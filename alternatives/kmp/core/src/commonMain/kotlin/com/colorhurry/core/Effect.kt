package com.colorhurry.core

/** What the radio should do. */
public sealed interface BleOp {
    public data object Off : BleOp

    public data class Picker(val channel: Int) : BleOp

    public data class Caller(val channel: Int, val color: Color) : BleOp

    public data class Broadcast(val color: Color?) : BleOp
}

/** The three timers of the game. Each turns its outcome into its own event. */
public enum class Timer {
    Blink,
    Beat,
    Explosion,
    ;

    internal fun event(outcome: TimerOutcome): Event = when (this) {
        Blink -> Event.BlinkDone(outcome)
        Beat -> Event.BeatDone(outcome)
        Explosion -> Event.ExplosionDone(outcome)
    }
}

/**
 * What the core asks the shell to do. Every effect is a plain value, so a test
 * compares the effects of an update with `assertEquals`.
 */
public sealed interface Effect {
    /** Fire and forget. */
    public sealed interface Notification : Effect

    /** The shell answers with an [Output]; [resolve] turns the answer into the next event. */
    public sealed interface Request<in Output> : Effect {
        public fun resolve(output: Output): Event
    }

    /** The view changed. */
    public data object Render : Notification

    public data class PlayTone(val sequence: ToneSequence) : Notification

    public data class Ble(val op: BleOp) : Notification

    /** Free the timer [id]. The shell answers its pending [NotifyAfter] with [TimerOutcome.Cleared]. */
    public data class ClearTimer(val id: TimerId) : Notification

    /** One random byte (0..255). */
    public data object Random : Request<Int> {
        override fun resolve(output: Int): Event = Event.RandomByte(output and 0xFF)
    }

    /** Answer with [TimerOutcome.Completed] after [millis], or with [TimerOutcome.Cleared]. */
    public data class NotifyAfter(val id: TimerId, val millis: Int, val timer: Timer) : Request<TimerOutcome> {
        override fun resolve(output: TimerOutcome): Event {
            require(output.id == id) { "outcome of timer ${output.id} for timer $id" }
            return timer.event(output)
        }

        public fun completed(): Event = resolve(TimerOutcome.Completed(id))

        public fun cleared(): Event = resolve(TimerOutcome.Cleared(id))
    }
}
