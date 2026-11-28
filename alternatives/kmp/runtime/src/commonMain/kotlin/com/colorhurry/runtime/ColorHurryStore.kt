package com.colorhurry.runtime

import com.colorhurry.core.BleOp
import com.colorhurry.core.ColorHurry
import com.colorhurry.core.Effect
import com.colorhurry.core.Event
import com.colorhurry.core.Model
import com.colorhurry.core.ToneSequence
import com.colorhurry.core.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.orbitmvi.orbit.OrbitContainer
import org.orbitmvi.orbit.OrbitContainerHost
import org.orbitmvi.orbit.orbitContainer

/** The notifications of the core that a shell performs. `Render` needs none: the view is a [StateFlow]. */
public sealed interface ShellEffect {
    public data class PlayTone(val sequence: ToneSequence) : ShellEffect

    public data class Ble(val op: BleOp) : ShellEffect
}

/** The requests of the core that a shell answers, besides the timers. */
public fun interface Capabilities {
    /** One random byte, 0..255. */
    public suspend fun random(): Int
}

/** Random bytes from the platform's default random source. */
public val DefaultCapabilities: Capabilities = Capabilities { kotlin.random.Random.nextInt(256) }

/**
 * The Color Hurry core in an Orbit MVI container.
 *
 * - internal state: the core [Model]; external state: [ColorHurry.view] of it
 * - one intent per [Event]; [ColorHurry.update] runs inside `reduce`
 * - notifications become Orbit side effects ([ShellEffect])
 * - requests are answered by [Capabilities] and the [TimeHandler], and their
 *   answers come back as intents
 *
 * Intents, timers and requests run on [dispatcher], which must run one
 * coroutine at a time, so the core sees one event after the other.
 */
public class ColorHurryStore(
    scope: CoroutineScope,
    private val capabilities: Capabilities = DefaultCapabilities,
    dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
    initialModel: Model = Model(),
    time: ((CoroutineScope) -> TimeHandler) = ::CoroutineTimeHandler,
) : OrbitContainerHost<Model, ViewModel, ShellEffect> {
    private val effectScope = CoroutineScope(scope.coroutineContext + dispatcher)
    private val time: TimeHandler = time(effectScope)

    override val container: OrbitContainer<Model, ViewModel, ShellEffect> =
        scope.orbitContainer(initialModel, transformState = ColorHurry::view, buildSettings = {
            eventLoopDispatcher = { dispatcher }
        })

    /** The view model, the external state of the container. */
    public val view: StateFlow<ViewModel> get() = container.externalStateFlow

    /** Tones and radio ops, in the order the core asked for them. */
    public val shellEffects: Flow<ShellEffect> get() = container.sideEffectFlow

    /** Send one domain event to the core. */
    public fun dispatch(event: Event): Job = intent {
        var effects: List<Effect> = emptyList()
        reduce {
            val update = ColorHurry.update(event, state)
            effects = update.effects
            update.model
        }
        for (effect in effects) {
            when (effect) {
                Effect.Render -> Unit
                is Effect.PlayTone -> postSideEffect(ShellEffect.PlayTone(effect.sequence))
                is Effect.Ble -> postSideEffect(ShellEffect.Ble(effect.op))
                is Effect.ClearTimer -> time.clear(effect.id)
                is Effect.NotifyAfter -> time.notifyAfter(effect) { dispatch(effect.resolve(it)) }
                Effect.Random -> effectScope.launch { dispatch(Effect.Random.resolve(capabilities.random())) }
            }
        }
    }
}
