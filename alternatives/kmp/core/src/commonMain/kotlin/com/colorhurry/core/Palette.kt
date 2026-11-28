package com.colorhurry.core

public const val CHANNELS: Int = 5
public const val SPECTRUM_LEN: Int = NUM_LEDS

/** Channel colors, spectrum and the ten ring steps of mode select. */
public object Palette {
    private val CHANNEL_COLORS = listOf(
        Rgb(255, 0, 0),
        Rgb(255, 120, 0),
        Rgb(255, 220, 0),
        Rgb(0, 255, 255),
        Rgb(200, 0, 255),
    )

    private val SPECTRUM_RGB = listOf(
        Rgb(255, 255, 255),
        Rgb(255, 0, 0),
        Rgb(255, 120, 0),
        Rgb(255, 255, 0),
        Rgb(140, 255, 100),
        Rgb(0, 100, 0),
        Rgb(120, 200, 255),
        Rgb(0, 0, 160),
        Rgb(180, 0, 255),
        Rgb(255, 100, 180),
    )

    /** The first ring step that enters Caller (Caller on channel 4). */
    public const val FIRST_CALLER_STEP: Int = CHANNELS

    /** The step at which `CallerOnly` puts a Picker choice (Caller on channel 0). */
    public const val CALLER_ONLY_START_STEP: Int = NUM_LEDS - 1

    public fun channelColor(i: Int): Rgb = CHANNEL_COLORS[i.coerceIn(0, CHANNELS - 1)]

    public fun spectrumRgb(color: Color): Rgb = SPECTRUM_RGB[color.index % NUM_LEDS]

    public fun spectrumColorAt(index: Int): Color = Color.fromIndex(index.mod(NUM_LEDS)) ?: Color.White

    public fun spectrum(): List<Rgb> = SPECTRUM_RGB

    public fun ringStepLed(step: Int): Int = step.mod(NUM_LEDS)

    public fun ringStepChannel(step: Int): Int {
        val s = step.mod(NUM_LEDS)
        return if (s < CHANNELS) s else NUM_LEDS - 1 - s
    }

    public fun ringStepIsPicker(step: Int): Boolean = ringStepLed(step) < CHANNELS

    /** Map an entropy byte to a named spectrum color. */
    public fun colorFromEntropy(byte: Int): Color = spectrumColorAt(byte and 0xFF)
}
