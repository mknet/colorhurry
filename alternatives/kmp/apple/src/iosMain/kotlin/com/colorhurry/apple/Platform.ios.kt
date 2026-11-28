package com.colorhurry.apple

import com.colorhurry.core.ToneStep
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive

/** Lets tones play with other audio and when the ring switch is on silent. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun prepareAudioSession() {
    val session = AVAudioSession.sharedInstance()
    session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionMixWithOthers, null)
    session.setActive(true, null)
}

/** The phone speaker plays the tones, so iOS gives no other feedback. */
internal actual fun toneFeedback(steps: List<ToneStep>, delayMs: Long, isCancelled: () -> Boolean) = Unit
