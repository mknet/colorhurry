package com.colorhurry.core

import kotlin.jvm.JvmInline

public const val NUM_LEDS: Int = 10
public const val BLINK_TICKS: Int = 6

/** UI blink period of one tick. */
public const val BLINK_PERIOD_MS: Int = 50

/** Countdown beat period. */
public const val BEAT_PERIOD_MS: Int = 1000

/** Countdown steps (= LEDs). */
public const val COUNTDOWN_STEPS: Int = NUM_LEDS

public sealed interface Role {
    public val channel: Int

    public data class Picker(override val channel: Int) : Role

    public data class Caller(override val channel: Int) : Role
}

public enum class Screen { ModeSelect, Picker, Caller }

public enum class PickerPhase { Selecting, Applied }

public sealed interface Round {
    public data object Waiting : Round

    public data class Running(val target: Color, val step: Int) : Round
}

/** The id of a timer the core asked for. The core hands out the ids itself. */
@JvmInline
public value class TimerId(public val value: Long)

/**
 * The game state.
 *
 * Unlike the Rust model it is an immutable value: it holds the ids of its
 * pending timers and the next id, so [ColorHurry.update] stays a pure function
 * and any model can be copied, compared and replayed.
 */
public data class Model(
    val screen: Screen = Screen.ModeSelect,
    val role: Role? = null,
    val modeStep: Int = 0,
    val blinkOn: Boolean = true,
    val blinkCounter: Int = 0,
    /** The pending blink tick, which the core clears when the blink stops. */
    val blinkTimer: TimerId? = null,
    val pickerSelected: Int = 0,
    val pickerPhase: PickerPhase = PickerPhase.Selecting,
    val pickerApplied: Color = Color.White,
    val round: Round = Round.Waiting,
    /** The pending countdown beat or explosion wait. Never both at once. */
    val roundTimer: TimerId? = null,
    /** True between `Pause` and `Resume`. */
    val paused: Boolean = false,
    /** True after `CallerOnly`. Mode select then offers only Caller choices. */
    val callerOnly: Boolean = false,
    val nextTimerId: Long = 1,
) {
    val channel: Int get() = role?.channel ?: 0
}
