package com.colorhurry.core

/** The role that `ActivateColor` enters from mode select. */
public enum class ModeRole { Picker, Caller }

/** The role and channel that `ActivateColor` enters from mode select. */
public data class ModeChoice(val role: ModeRole, val channel: Int)

public data class ViewModel(
    val screen: Screen,
    val leds: List<Rgb>,
    val channel: Int,
    val countdownStep: Int,
    val countdownActive: Boolean,
    /** Non-null only on mode select. */
    val modeChoice: ModeChoice?,
    /** The selected spectrum color. Non-null only in Picker. */
    val pickerColor: Color?,
    /** True when Apply has locked [pickerColor]. False outside Picker. */
    val pickerApplied: Boolean,
)

internal fun viewModel(model: Model): ViewModel {
    val leds = when (model.screen) {
        Screen.ModeSelect -> modeSelectLeds(model)
        Screen.Picker -> pickerLeds(model)
        Screen.Caller -> callerLeds(model)
    }
    val round = model.round
    return ViewModel(
        screen = model.screen,
        leds = leds,
        channel = model.channel,
        countdownStep = if (round is Round.Running) round.step else 0,
        countdownActive = round is Round.Running,
        modeChoice = modeChoice(model),
        pickerColor = pickerColor(model),
        pickerApplied = model.screen == Screen.Picker && model.pickerPhase == PickerPhase.Applied,
    )
}

private fun pickerColor(model: Model): Color? {
    if (model.screen != Screen.Picker) return null
    return when (model.pickerPhase) {
        PickerPhase.Selecting -> Palette.spectrumColorAt(model.pickerSelected)
        PickerPhase.Applied -> model.pickerApplied
    }
}

private fun modeChoice(model: Model): ModeChoice? {
    if (model.screen != Screen.ModeSelect) return null
    val step = model.modeStep
    val role = if (Palette.ringStepIsPicker(step)) ModeRole.Picker else ModeRole.Caller
    return ModeChoice(role, Palette.ringStepChannel(step))
}

private fun modeSelectLeds(model: Model): List<Rgb> {
    val colors = MutableList(NUM_LEDS) { Rgb.OFF }
    val step = model.modeStep
    val led = Palette.ringStepLed(step)
    for (i in 0 until CHANNELS) colors[i] = Palette.channelColor(i)
    if (Palette.ringStepIsPicker(step)) {
        if (!model.blinkOn) colors[led] = Rgb.OFF
    } else if (model.blinkOn) {
        colors[led] = Palette.channelColor(Palette.ringStepChannel(step))
    }
    return colors
}

private fun pickerLeds(model: Model): List<Rgb> = when (model.pickerPhase) {
    PickerPhase.Selecting -> Palette.spectrum().toMutableList().also {
        if (!model.blinkOn) it[model.pickerSelected % NUM_LEDS] = Rgb.OFF
    }
    PickerPhase.Applied -> List(NUM_LEDS) { Palette.spectrumRgb(model.pickerApplied) }
}

private fun callerLeds(model: Model): List<Rgb> = when (val round = model.round) {
    Round.Waiting -> List(NUM_LEDS) { Rgb.OFF }
    is Round.Running -> List(NUM_LEDS) { i -> if (i < round.step) Rgb.OFF else Palette.spectrumRgb(round.target) }
}
