package com.colorhurry.apple

import com.colorhurry.core.ToneSequence
import com.colorhurry.core.ToneStep
import com.colorhurry.runtime.TonePlayer
import com.colorhurry.runtime.ToneSynth
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

/** iOS and watchOS need an audio session, macOS does not. */
internal expect fun prepareAudioSession()

/** Extra feedback at the start of each tone step, e.g. a haptic click on the watch. */
internal expect fun toneFeedback(steps: List<ToneStep>, delayMs: Long, isCancelled: () -> Boolean)

/**
 * Plays the samples of [ToneSynth] with one AVAudioEngine for the whole run.
 * The player node queues the buffers, so the explosion follows the last beat
 * without a gap. The port of `TonePlayer.swift`, in Kotlin.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AppleTonePlayer : TonePlayer {
    private val engine = AVAudioEngine()
    private val player = AVAudioPlayerNode()
    private val format = AVAudioFormat(standardFormatWithSampleRate = ToneSynth.SAMPLE_RATE.toDouble(), channels = 1u)
    private var generation = 0L
    private var queuedUntil = 0.0

    init {
        engine.attachNode(player)
        engine.connect(player, to = engine.mainMixerNode, format = format)
    }

    private fun ensureRunning(): Boolean {
        if (engine.isRunning()) return true
        prepareAudioSession()
        if (!engine.startAndReturnError(null)) return false
        player.play()
        return true
    }

    override fun play(sequence: ToneSequence) {
        if (sequence.steps.isEmpty()) return
        val samples = ToneSynth.render(sequence.steps)
        val now = NSDate().timeIntervalSince1970
        val start = maxOf(now, queuedUntil)
        queuedUntil = start + samples.size.toDouble() / ToneSynth.SAMPLE_RATE
        val current = generation
        toneFeedback(sequence.steps, ((start - now) * 1000).toLong()) { generation != current }

        if (!ensureRunning()) return
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = samples.size.toUInt())
        buffer.frameLength = samples.size.toUInt()
        val channel = buffer.floatChannelData?.get(0) ?: return
        samples.forEachIndexed { i, s -> channel[i] = s }
        player.scheduleBuffer(buffer, completionHandler = null)
    }

    override fun stop() {
        generation++
        queuedUntil = 0.0
        // `stop()` on the player node also drops the scheduled buffers.
        player.stop()
        engine.stop()
    }
}
