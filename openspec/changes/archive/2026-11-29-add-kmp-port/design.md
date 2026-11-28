# Design

## Core: effects as data, pure update

Crux gives the core a `Command` of effects with continuations. The KMP core keeps the idea but makes every effect a plain value:

- `Effect.Render`, `Effect.PlayTone(sequence)` and `Effect.Ble(op)` are notifications.
- `Effect.Random` and `Effect.NotifyAfter(id, millis, timer)` are requests. Each request knows the event its answer becomes (`resolve`), so the shell needs no game knowledge.
- `Effect.ClearTimer(id)` asks the shell to free a timer. The shell then answers the pending `NotifyAfter` with `TimerOutcome.Cleared`, as `crux_time` does.

`ColorHurry.update(event, model)` returns the next model and the effects. The model is an immutable data class that holds its next timer id, so `update` is a pure function and every effect is comparable in a test. The core also ignores a timer answer whose id is no longer pending, so a late answer cannot change the game even without a runtime that drops it.

## Runtime: Orbit MVI

`ColorHurryStore` is an `OrbitContainerHost<Model, ViewModel, ShellEffect>`:

- internal state = `Model`, external state = `view(model)` (Orbit's `transformState`, the Crux `view`)
- one intent per event; the update runs inside `reduce`, so events are applied one after another
- notifications become Orbit side effects (`ShellEffect.PlayTone`, `ShellEffect.Ble`); `Render` needs no effect because the view is a `StateFlow`
- requests go to `Capabilities` (`random()`) and to a `TimeHandler`; `CoroutineTimeHandler` is written once in common Kotlin and runs on every target

## Conformance

The Gradle build embeds `openspec/specs/*/spec.md` into the test sources. A small parser reads them exactly like the Rust `SpecParser` (Requirement → rule, Scenario → scenario, `Manual:` → skipped), and step definitions with the same wording drive two harnesses: the pure core with virtual time, and the Orbit store on `kotlinx-coroutines-test` virtual time with the shipped `CoroutineTimeHandler`. A step without a match fails the run.

## Apple

One Kotlin framework `ColorHurryKit` for iOS, macOS and watchOS holds the runtime, a CoreBluetooth scanner and an AVAudioEngine tone player, both written in Kotlin against the Apple platform libraries. iOS shows the Compose UI; macOS and watchOS show SwiftUI, because Compose Multiplatform has no macOS native or watchOS target.

## Web

The browser Caller is Kotlin/Wasm with the Compose UI, Web Audio and Web Bluetooth through JS interop, and the page visibility for `Pause` and `Resume`.

## Desktop simulator

The desktop app runs the same board loop as `crates/shell` (10 ms slices, button edges, LCG entropy with the same seed) and the UDP radio of `crates/sim` (ports 47470 to 47485 on localhost, packet = BLE advertising data), so a Rust simulator and a KMP simulator play one round together. It also runs the `crates/sim` scripts.
