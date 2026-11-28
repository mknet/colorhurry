package com.colorhurry.apple

import com.colorhurry.core.ToneStep
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.WatchKit.WKHapticType
import platform.WatchKit.WKInterfaceDevice
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

@OptIn(ExperimentalForeignApi::class)
internal actual fun prepareAudioSession() {
    val session = AVAudioSession.sharedInstance()
    session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionMixWithOthers, null)
    session.setActive(true, null)
}

/** One haptic click at the start of each tone step: the watch speaker is quiet. */
internal actual fun toneFeedback(steps: List<ToneStep>, delayMs: Long, isCancelled: () -> Boolean) {
    var offset = delayMs
    for (step in steps) {
        val at = dispatch_time(DISPATCH_TIME_NOW, offset * NSEC_PER_MSEC.toLong())
        dispatch_after(at, dispatch_get_main_queue()) {
            if (!isCancelled()) WKInterfaceDevice.currentDevice().playHaptic(WKHapticType.WKHapticTypeClick)
        }
        offset += step.ms
    }
}
