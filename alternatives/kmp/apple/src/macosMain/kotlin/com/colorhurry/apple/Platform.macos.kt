package com.colorhurry.apple

import com.colorhurry.core.ToneStep

/** macOS has no audio session. */
internal actual fun prepareAudioSession() = Unit

/** The Mac speaker plays the tones, so macOS gives no other feedback. */
internal actual fun toneFeedback(steps: List<ToneStep>, delayMs: Long, isCancelled: () -> Boolean) = Unit
