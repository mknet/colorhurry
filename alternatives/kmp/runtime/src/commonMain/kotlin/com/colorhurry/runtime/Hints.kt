package com.colorhurry.runtime

import com.colorhurry.core.Color
import com.colorhurry.core.ModeRole
import com.colorhurry.core.Screen
import com.colorhurry.core.ViewModel

/** Reader-friendly name, for example "Light green". */
public val Color.displayName: String
    get() = when (this) {
        Color.White -> "White"
        Color.Red -> "Red"
        Color.Orange -> "Orange"
        Color.Yellow -> "Yellow"
        Color.LightGreen -> "Light green"
        Color.Green -> "Green"
        Color.LightBlue -> "Light blue"
        Color.Blue -> "Blue"
        Color.Purple -> "Purple"
        Color.Pink -> "Pink"
    }

/** Texts that every shell shows. They read the view model only, never the game state. */
public object Hints {
    public fun title(view: ViewModel): String = when (view.screen) {
        Screen.ModeSelect -> "Mode select"
        Screen.Picker -> "Picker"
        Screen.Caller -> "Caller"
    }

    public fun mode(view: ViewModel, canBroadcast: Boolean, platform: String): String = when (view.screen) {
        Screen.ModeSelect -> view.modeChoice?.let {
            "Apply enters ${role(it.role)} ch${it.channel} · Skip for next"
        } ?: "Mode select · Skip cycles role/channel · Apply enters"
        Screen.Picker -> {
            val color = view.pickerColor?.displayName ?: "?"
            when {
                !view.pickerApplied -> "Picker ch${view.channel} · $color · Skip for next · Apply broadcasts"
                canBroadcast -> "Picker ch${view.channel} · broadcasting $color · Skip or Apply stops"
                else -> "Picker ch${view.channel} · $platform cannot send $color · use a board as Picker"
            }
        }
        Screen.Caller -> if (view.countdownActive) {
            "Caller ch${view.channel} · countdown ${view.countdownStep}/10"
        } else {
            "Caller ch${view.channel} · waiting for match"
        }
    }

    /** The short two-line hint in the centre of the watch ring. */
    public fun watch(view: ViewModel): String = when (view.screen) {
        Screen.ModeSelect -> view.modeChoice?.let { "${role(it.role)}\n${it.channel}" } ?: "Mode\nselect"
        Screen.Picker -> {
            val color = view.pickerColor?.displayName ?: "?"
            if (view.pickerApplied) "Can't send\n$color" else "Ch ${view.channel}\n$color"
        }
        Screen.Caller -> if (view.countdownActive) "Ch ${view.channel}\n${view.countdownStep}/10" else "Ch ${view.channel}\nwaiting"
    }

    private fun role(role: ModeRole) = if (role == ModeRole.Picker) "Picker" else "Caller"
}
