package com.colorhurry.core

/** The result of one [ColorHurry.update]: the next model and what the shell must do. */
public data class Update(val model: Model, val effects: List<Effect>)

/**
 * The Color Hurry app: the port of the Crux `App` in `crates/core/src/lib.rs`.
 *
 * [update] is a pure function. It never reads a clock or a random source; it
 * asks the shell through [Effect]s and gets the answers back as [Event]s.
 */
public object ColorHurry {
    public fun update(event: Event, model: Model): Update {
        val ctx = UpdateContext(model)
        ctx.handle(event)
        return Update(ctx.model, ctx.effects.toList())
    }

    public fun view(model: Model): ViewModel = viewModel(model)
}

private enum class Slot { Blink, Round }

/** Collects the effects of one update while the model changes step by step. */
private class UpdateContext(var model: Model) {
    val effects = ArrayList<Effect>()

    fun render() {
        effects += Effect.Render
    }

    fun playTone(sequence: ToneSequence) {
        effects += Effect.PlayTone(sequence)
    }

    fun ble(op: BleOp) {
        effects += Effect.Ble(op)
    }

    fun requestRandom() {
        effects += Effect.Random
    }

    private fun slot(slot: Slot): TimerId? = when (slot) {
        Slot.Blink -> model.blinkTimer
        Slot.Round -> model.roundTimer
    }

    private fun setSlot(slot: Slot, id: TimerId?) {
        model = when (slot) {
            Slot.Blink -> model.copy(blinkTimer = id)
            Slot.Round -> model.copy(roundTimer = id)
        }
    }

    /** Starts a timer of [millis] in [slot], and clears the timer that was there. */
    fun startTimer(slot: Slot, millis: Int, timer: Timer) {
        clearTimer(slot)
        val id = TimerId(model.nextTimerId)
        model = model.copy(nextTimerId = model.nextTimerId + 1)
        setSlot(slot, id)
        effects += Effect.NotifyAfter(id, millis, timer)
    }

    /** Clears the timer in [slot], if there is one, and leaves the slot empty. */
    fun clearTimer(slot: Slot) {
        val id = slot(slot) ?: return
        setSlot(slot, null)
        effects += Effect.ClearTimer(id)
    }

    /** The timer in [slot] fired: forget it. Returns false for a timer the core no longer waits for. */
    fun fired(slot: Slot, outcome: TimerOutcome): Boolean {
        if (slot(slot) != outcome.id) return false
        setSlot(slot, null)
        return true
    }

    fun scheduleBlink() = startTimer(Slot.Blink, BLINK_PERIOD_MS, Timer.Blink)

    fun scheduleBeat(millis: Int) = startTimer(Slot.Round, millis, Timer.Beat)

    /** Wait for the queued tones to finish, then send `ExplosionDone`. */
    fun scheduleExplosionDone(millis: Int) = startTimer(Slot.Round, millis, Timer.Explosion)

    fun advanceBlink() {
        val counter = model.blinkCounter + 1
        model = if (counter >= BLINK_TICKS) {
            model.copy(blinkCounter = 0, blinkOn = !model.blinkOn)
        } else {
            model.copy(blinkCounter = counter)
        }
    }
}

private fun UpdateContext.handle(event: Event) {
    when (event) {
        Event.Pause -> return pause()
        Event.Resume -> return resume()
        // A shell capability, not a game action, so the core accepts it also while paused.
        Event.CallerOnly -> return callerOnly()
        // The core cleared this timer because it no longer wants it.
        is Event.BlinkDone -> if (event.outcome is TimerOutcome.Cleared) return
        is Event.BeatDone -> if (event.outcome is TimerOutcome.Cleared) return
        is Event.ExplosionDone -> if (event.outcome is TimerOutcome.Cleared) return
        else -> Unit
    }
    // While paused, the core ignores every event except `Resume` and `CallerOnly`.
    if (model.paused) return
    if (event == Event.Reset) return reset()
    when (model.screen) {
        Screen.ModeSelect -> updateModeSelect(event)
        Screen.Picker -> updatePicker(event)
        Screen.Caller -> updateCaller(event)
    }
}

/** Stops every timer and the radio, and remembers that the game is paused. */
private fun UpdateContext.pause() {
    if (model.paused) return
    model = model.copy(paused = true)
    clearTimer(Slot.Blink)
    clearTimer(Slot.Round)
    ble(BleOp.Off)
}

/**
 * Sends the radio op of the current screen again and restarts its timers. A
 * running countdown continues at the same step, one full beat after `Resume`.
 * A Caller with no running round requests a new random byte.
 */
private fun UpdateContext.resume() {
    if (!model.paused) return
    model = model.copy(paused = false)
    when (model.screen) {
        Screen.ModeSelect -> {
            render()
            scheduleBlink()
        }
        Screen.Picker -> {
            val color = when (model.pickerPhase) {
                PickerPhase.Selecting -> null
                PickerPhase.Applied -> model.pickerApplied
            }
            ble(BleOp.Picker(model.channel))
            ble(BleOp.Broadcast(color))
            render()
            if (model.pickerPhase == PickerPhase.Selecting) scheduleBlink()
        }
        Screen.Caller -> when (val round = model.round) {
            is Round.Running -> {
                ble(BleOp.Caller(model.channel, round.target))
                render()
                scheduleBeat(BEAT_PERIOD_MS)
            }
            Round.Waiting -> {
                render()
                requestRandom()
            }
        }
    }
}

/** Stops every timer, the round and the radio, and goes back to mode select. */
private fun UpdateContext.reset() {
    model = model.copy(
        screen = Screen.ModeSelect,
        role = null,
        pickerSelected = 0,
        pickerPhase = PickerPhase.Selecting,
        pickerApplied = Color.White,
        round = Round.Waiting,
        blinkOn = true,
        blinkCounter = 0,
    )
    clearTimer(Slot.Round)
    ble(BleOp.Off)
    render()
    scheduleBlink()
}

/** Limits mode select to the Caller choices. The current screen does not change. */
private fun UpdateContext.callerOnly() {
    model = model.copy(callerOnly = true)
    if (!Palette.ringStepIsPicker(model.modeStep)) return
    model = model.copy(modeStep = Palette.CALLER_ONLY_START_STEP)
    if (model.screen == Screen.ModeSelect && !model.paused) render()
}

private fun UpdateContext.updateModeSelect(event: Event) {
    when (event) {
        Event.Boot -> {
            render()
            scheduleBlink()
        }
        is Event.BlinkDone -> {
            if (!fired(Slot.Blink, event.outcome)) return
            advanceBlink()
            render()
            scheduleBlink()
        }
        Event.Skip -> {
            var next = (model.modeStep + 1) % NUM_LEDS
            if (model.callerOnly && Palette.ringStepIsPicker(next)) next = Palette.FIRST_CALLER_STEP
            model = model.copy(modeStep = next, blinkOn = false, blinkCounter = 0)
            playTone(Tones.skip())
            render()
            scheduleBlink()
        }
        Event.ActivateColor -> {
            val step = model.modeStep
            val channel = Palette.ringStepChannel(step)
            val role = if (Palette.ringStepIsPicker(step)) Role.Picker(channel) else Role.Caller(channel)
            model = model.copy(role = role, blinkOn = true, blinkCounter = 0)
            clearTimer(Slot.Blink)
            when (role) {
                is Role.Picker -> {
                    model = model.copy(
                        screen = Screen.Picker,
                        pickerSelected = channel.coerceAtMost(NUM_LEDS - 1),
                        pickerPhase = PickerPhase.Selecting,
                    )
                    playTone(Tones.apply())
                    ble(BleOp.Picker(channel))
                    ble(BleOp.Broadcast(null))
                    render()
                    scheduleBlink()
                }
                is Role.Caller -> {
                    model = model.copy(screen = Screen.Caller, round = Round.Waiting)
                    playTone(Tones.apply())
                    ble(BleOp.Off)
                    render()
                    requestRandom()
                }
            }
        }
        else -> Unit
    }
}

private fun UpdateContext.updatePicker(event: Event) {
    when (event) {
        is Event.BlinkDone -> {
            if (!fired(Slot.Blink, event.outcome)) return
            if (model.pickerPhase == PickerPhase.Selecting) {
                advanceBlink()
                render()
                scheduleBlink()
            }
        }
        Event.Skip -> when (model.pickerPhase) {
            PickerPhase.Selecting -> {
                model = model.copy(pickerSelected = (model.pickerSelected + 1) % NUM_LEDS, blinkOn = false, blinkCounter = 0)
                playTone(Tones.skip())
                render()
                scheduleBlink()
            }
            PickerPhase.Applied -> withdraw()
        }
        Event.ActivateColor -> when (model.pickerPhase) {
            PickerPhase.Selecting -> {
                model = model.copy(
                    pickerApplied = Palette.spectrumColorAt(model.pickerSelected),
                    pickerPhase = PickerPhase.Applied,
                )
                clearTimer(Slot.Blink)
                playTone(Tones.apply())
                ble(BleOp.Broadcast(model.pickerApplied))
                render()
            }
            PickerPhase.Applied -> withdraw()
        }
        else -> Unit
    }
}

/** Leave the applied color: stop the broadcast and blink the selection again. */
private fun UpdateContext.withdraw() {
    model = model.copy(pickerPhase = PickerPhase.Selecting)
    ble(BleOp.Broadcast(null))
    render()
    scheduleBlink()
}

private fun UpdateContext.updateCaller(event: Event) {
    when (event) {
        is Event.RandomByte -> {
            if (model.round != Round.Waiting) return
            startRound(Palette.colorFromEntropy(event.byte))
        }
        is Event.BeatDone -> {
            if (!fired(Slot.Round, event.outcome)) return
            countdownBeat()
        }
        // Only the countdown that expired can start the next round.
        is Event.ExplosionDone -> {
            if (!fired(Slot.Round, event.outcome)) return
            requestRandom()
        }
        Event.Skip -> {
            if (model.round !is Round.Running) return
            endRound()
        }
        is Event.ColorReceived -> {
            val round = model.round as? Round.Running ?: return
            if (event.channel != model.channel || event.color != round.target) return
            endRound()
        }
        else -> Unit
    }
}

/** The task is done or given up: no explosion, ask for the next target. */
private fun UpdateContext.endRound() {
    model = model.copy(round = Round.Waiting)
    clearTimer(Slot.Round)
    ble(BleOp.Off)
    render()
    requestRandom()
}

/** Show the full ring first; the first beat (0 ms) plays tone 0 and switches off LED 0. */
private fun UpdateContext.startRound(color: Color) {
    model = model.copy(round = Round.Running(color, 0))
    ble(BleOp.Caller(model.channel, color))
    render()
    scheduleBeat(0)
}

/** One countdown beat: play the tone for `step`, then switch off that LED. */
private fun UpdateContext.countdownBeat() {
    val round = model.round as? Round.Running ?: return
    val lastTone = Tones.countdownStep(round.step)
    val explosion = Tones.explosion()
    playTone(lastTone)
    val next = round.step + 1
    if (next >= COUNTDOWN_STEPS) {
        model = model.copy(round = Round.Waiting)
        // The shell queues tones, so the next round waits for the last beat tone and the explosion.
        playTone(explosion)
        ble(BleOp.Off)
        render()
        scheduleExplosionDone(lastTone.totalMs + explosion.totalMs)
    } else {
        model = model.copy(round = Round.Running(round.target, next))
        render()
        scheduleBeat(BEAT_PERIOD_MS)
    }
}
