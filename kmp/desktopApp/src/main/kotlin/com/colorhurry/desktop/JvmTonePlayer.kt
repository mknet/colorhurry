package com.colorhurry.desktop

import com.colorhurry.core.ToneSequence
import com.colorhurry.runtime.TonePlayer
import com.colorhurry.runtime.ToneSynth
import java.util.concurrent.LinkedBlockingQueue
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/** Plays the samples of [ToneSynth] through Java Sound, one sequence after the other. */
class JvmTonePlayer : TonePlayer {
    private val queue = LinkedBlockingQueue<Pair<Long, ByteArray>>()
    @Volatile private var generation = 0L
    private val line: SourceDataLine? = runCatching {
        AudioSystem.getSourceDataLine(AudioFormat(ToneSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false)).apply {
            open(format, ToneSynth.SAMPLE_RATE / 5)
            start()
        }
    }.getOrNull()

    init {
        if (line != null) {
            thread(name = "tones", isDaemon = true) {
                while (true) {
                    val (gen, bytes) = queue.take()
                    var offset = 0
                    while (offset < bytes.size && gen == generation) {
                        val n = minOf(2048, bytes.size - offset)
                        line.write(bytes, offset, n)
                        offset += n
                    }
                }
            }
        }
    }

    override fun play(sequence: ToneSequence) {
        if (line == null || sequence.steps.isEmpty()) return
        val pcm = ToneSynth.render16(sequence.steps)
        val bytes = ByteArray(pcm.size * 2)
        pcm.forEachIndexed { i, s ->
            bytes[2 * i] = (s.toInt() and 0xFF).toByte()
            bytes[2 * i + 1] = (s.toInt() shr 8).toByte()
        }
        queue.put(generation to bytes)
    }

    override fun stop() {
        generation++
        queue.clear()
        line?.flush()
    }
}

/** No sound, for headless runs. */
object SilentTonePlayer : TonePlayer {
    override fun play(sequence: ToneSequence) = Unit

    override fun stop() = Unit
}
