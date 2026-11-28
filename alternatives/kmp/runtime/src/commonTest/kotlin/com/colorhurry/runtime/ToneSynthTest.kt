package com.colorhurry.runtime

import com.colorhurry.core.Tones
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneSynthTest {
    @Test
    fun explosionLastsOneSecond() {
        val samples = ToneSynth.render(Tones.explosion().steps)
        assertEquals(ToneSynth.SAMPLE_RATE, samples.size)
        assertTrue(samples.all { it in -0.23f..0.23f })
        assertEquals(0f, samples.first())
    }
}
