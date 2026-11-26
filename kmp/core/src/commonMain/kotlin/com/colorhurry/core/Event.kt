package com.colorhurry.core

/** Domain events. Shells map hardware, taps and BLE onto these. */
public sealed interface Event {
    /** The shell finished constructing the core; start the blink and render. */
    public data object Boot : Event

    public data object Skip : Event

    public data object ActivateColor : Event

    public data class ColorReceived(val channel: Int, val color: Color) : Event

    public data class RandomByte(val byte: Int) : Event

    /** The app went to the background. The core stops its timers and the radio. */
    public data object Pause : Event

    /** The app came back from the background. The core continues where it stopped. */
    public data object Resume : Event

    /** The player goes back to mode select, which starts at the last entered choice. */
    public data object Reset : Event

    /**
     * The shell cannot broadcast a color, so it cannot be Picker. Sent once,
     * before `Boot`. After it, mode select offers only Caller choices.
     */
    public data object CallerOnly : Event

    // Only the core creates the timer events: a shell gets them from
    // `Effect.NotifyAfter.resolve`, so they are not part of the public API.

    /** The blink timer fired or was cleared. */
    @ConsistentCopyVisibility
    public data class BlinkDone internal constructor(val outcome: TimerOutcome) : Event

    /** The countdown beat timer fired or was cleared. */
    @ConsistentCopyVisibility
    public data class BeatDone internal constructor(val outcome: TimerOutcome) : Event

    /** The timer for the last beat tone and the explosion fired or was cleared. */
    @ConsistentCopyVisibility
    public data class ExplosionDone internal constructor(val outcome: TimerOutcome) : Event
}

public sealed interface TimerOutcome {
    public val id: TimerId

    public data class Completed(override val id: TimerId) : TimerOutcome

    public data class Cleared(override val id: TimerId) : TimerOutcome
}
