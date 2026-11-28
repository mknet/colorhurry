package com.colorhurry.kmp.android

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.colorhurry.runtime.GameController
import java.security.SecureRandom

/** Keeps the shared controller across configuration changes. */
class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val rng = SecureRandom()

    val controller = GameController(
        tones = { AndroidTonePlayer() },
        radio = { AndroidRadio(app, it) },
        platformName = "Android",
        capabilities = { rng.nextInt(256) },
    )

    override fun onCleared() {
        controller.close()
        super.onCleared()
    }
}
