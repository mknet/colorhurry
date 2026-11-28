package com.colorhurry.kmp.android

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.colorhurry.core.ToneSequence
import com.colorhurry.runtime.TonePlayer
import com.colorhurry.runtime.ToneSynth
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/**
 * Plays the samples of [ToneSynth] one sequence after the other on a worker
 * thread, so the explosion follows the last beat. [stop] cuts the tone that
 * plays and drops the queue.
 */
class AndroidTonePlayer : TonePlayer {
    private class Job(val samples: ShortArray, val generation: Long)

    private val queue = LinkedBlockingQueue<Job>()
    private val lock = Any()
    private var generation = 0L
    private var current: AudioTrack? = null

    init {
        thread(name = "tones", isDaemon = true) {
            while (true) render(queue.take())
        }
    }

    override fun play(sequence: ToneSequence) {
        if (sequence.steps.isEmpty()) return
        val gen = synchronized(lock) { generation }
        queue.put(Job(ToneSynth.render16(sequence.steps), gen))
    }

    override fun stop() {
        synchronized(lock) {
            generation++
            queue.clear()
            current?.let { runCatching { it.stop() } }
        }
    }

    private fun render(job: Job) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(ToneSynth.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(job.samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(job.samples, 0, job.samples.size)
        val started = synchronized(lock) {
            (job.generation == generation).also { if (it) { current = track; track.play() } }
        }
        if (started) {
            Thread.sleep(job.samples.size * 1000L / ToneSynth.SAMPLE_RATE + 20)
            synchronized(lock) {
                if (current === track) current = null
                runCatching { track.stop() }
            }
        }
        track.release()
    }
}
