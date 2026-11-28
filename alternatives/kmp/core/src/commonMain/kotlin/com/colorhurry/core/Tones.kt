package com.colorhurry.core

/** One frequency and duration step for the shell's audio output. */
public data class ToneStep(val hz: Int, val ms: Int)

public const val MAX_TONE_STEPS: Int = 12

/** A tone sequence carried in [Effect.PlayTone]. At most [MAX_TONE_STEPS] steps, like the Rust core. */
public data class ToneSequence(val steps: List<ToneStep>) {
    init {
        require(steps.size <= MAX_TONE_STEPS) { "at most $MAX_TONE_STEPS tone steps" }
    }

    /** Total play time of all steps, in milliseconds. */
    val totalMs: Int get() = steps.sumOf { it.ms }

    public companion object {
        public fun single(hz: Int, ms: Int): ToneSequence = ToneSequence(listOf(ToneStep(hz, ms)))
    }
}

/** Tone meaning and parameters: the same everywhere, the shell only plays. */
public object Tones {
    private val COUNTDOWN_HZ = intArrayOf(680, 620, 560, 500, 450, 400, 350, 300, 250, 200)

    public fun skip(): ToneSequence = ToneSequence.single(380, 55)

    public fun apply(): ToneSequence = ToneSequence.single(784, 130)

    public fun countdownStep(step: Int): ToneSequence =
        ToneSequence.single(COUNTDOWN_HZ[step.coerceIn(0, COUNTDOWN_HZ.size - 1)], 200)

    /** The CPB sweep (~1 s): 180 Hz down to 45 Hz in ten 100 ms steps. */
    public fun explosion(): ToneSequence {
        val start = 180
        val end = 45
        val steps = 10
        return ToneSequence(List(steps) { i -> ToneStep(start - (start - end) * i / (steps - 1), 100) })
    }
}
