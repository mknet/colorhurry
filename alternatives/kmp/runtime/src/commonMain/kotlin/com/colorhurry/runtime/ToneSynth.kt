package com.colorhurry.runtime

import com.colorhurry.core.ToneStep
import kotlin.math.PI
import kotlin.math.sin

/**
 * Turns tone steps into mono PCM samples: a sine with a short fade in and out.
 *
 * The Rust apps synthesize the same sound twice (Swift and Kotlin). Here every
 * platform player only sends these samples to its audio output.
 */
public object ToneSynth {
    public const val SAMPLE_RATE: Int = 22_050
    private const val FADE = 40
    private const val VOLUME = 0.22

    public fun render(steps: List<ToneStep>, sampleRate: Int = SAMPLE_RATE): FloatArray {
        val counts = steps.map { sampleRate * it.ms / 1000 }
        val out = FloatArray(counts.sum())
        var index = 0
        steps.zip(counts).forEach { (step, n) ->
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val env = when {
                    i < FADE -> i / FADE.toDouble()
                    i > n - FADE -> (n - i) / FADE.toDouble()
                    else -> 1.0
                }
                out[index++] = (sin(2 * PI * step.hz * t) * VOLUME * env).toFloat()
            }
        }
        return out
    }

    /** The same samples as signed 16-bit PCM. */
    public fun render16(steps: List<ToneStep>, sampleRate: Int = SAMPLE_RATE): ShortArray =
        render(steps, sampleRate).let { f -> ShortArray(f.size) { (f[it] * Short.MAX_VALUE).toInt().toShort() } }
}
