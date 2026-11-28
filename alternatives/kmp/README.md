# Color Hurry on Kotlin Multiplatform

The same game as the Rust workspace, ported to Kotlin Multiplatform (KMP) with Orbit MVI: one core, the same spec scenarios, the same apps, the same browser integration and the same radio protocol. The comparison with Rust and Crux is in [../../docs/KMP-VS-RUST.md](../../docs/KMP-VS-RUST.md).

```text
core          Event / Model / Effect / update / view in common Kotlin, no dependency   (crates/core)
runtime       Orbit MVI store, coroutine timer handler, GameController, ToneSynth, hints (crates/ffi + shell glue)
conformance   openspec/specs scenarios as tests: pure core and Orbit store, every target (crates/core/tests)
ui            one Compose Multiplatform screen: Android, iOS, desktop, browser
androidApp    Android app: BLE scan + advertise (Picker and Caller), AudioTrack          (apps/android)
apple         ColorHurryKit.xcframework: CoreBluetooth + AVAudioEngine + haptics in Kotlin (apps/apple/Shared);
              libcolorhurryble.dylib: the same CoreBluetooth scanner for macApp
appleApps     iOS (Compose UI), macOS and watchOS (SwiftUI) apps on ColorHurryKit       (apps/apple)
desktopSim    desktop simulator: Compose Desktop, UDP radio + scripts of crates/sim      (crates/sim)
macApp        the game as a Compose Desktop app on the Mac, BLE via the apple dylib + JNA
webShell      Web Audio, Web Bluetooth, visibility, Web Crypto for Kotlin/Wasm           (crates/web)
webApp        browser Caller: Kotlin/Wasm + Compose
webDom        browser Caller: Kotlin/Wasm + DOM, like crates/web
```

## Prerequisites

- JDK 17 or 21 (the `justfile` picks one), Gradle comes with the wrapper
- Xcode and `xcodegen` for the Apple apps, the Android SDK (compileSdk 37) for the Android app
- [just](https://github.com/casey/just)

## Run

```bash
cd alternatives/kmp
just test          # core, runtime, spec scenarios: JVM, macOS, iOS simulator, JS, Wasm (+ desktop tests)
just spec          # only the spec scenarios on the JVM: "[core] 125 scenarios: 85 passed, 40 manual, 0 failed"
just watch-sim     # once: create a watchOS test simulator
just test-watch    # the same tests on the watchOS simulator

just android-run   # Android app on an emulator or phone
just mac           # the game as a Compose app on the Mac (Caller over BLE); mac-dmg for a disk image
just sim           # desktop simulator window (A/← Skip, B/→/Return Apply, Esc Mode); --lan, --script FILE
just sim2          # two desktop simulators that play together
just sim-interop   # headless: KMP Caller vs Rust Picker and back (needs the Rust simulator of the `ese` branch)
just web           # browser Caller, Compose UI (Kotlin/Wasm)
just web-dom       # browser Caller, DOM only (Kotlin/Wasm)
just web-dist      # production bundles and their sizes
just apple         # build ColorHurryKit.xcframework, generate and open the Xcode project
just apple-build   # build the iOS, macOS and watchOS (simulator and arm64_32) apps without signing
```

For a device or Bluetooth on the Mac, put `DEVELOPMENT_TEAM = <team ID>` into `appleApps/Local.xcconfig`.

## How the core maps onto Crux

| Crux (Rust) | KMP (Kotlin) |
|---|---|
| `App::update(event, &mut model) -> Command` | `ColorHurry.update(event, model): Update(model, effects)`, a pure function |
| `Command` with `then_send` continuations | `Effect.Request<Output>.resolve(output): Event`; every effect is a data class |
| `TimerHandle` in the model (model not `Clone`) | `TimerId` values in an immutable `data class Model` |
| `crux_time` `NotifyAfter` / `ClearTimer` | `Effect.NotifyAfter(id, millis, timer)` / `Effect.ClearTimer(id)` |
| `Core<App>` + bridge + generated types | `ColorHurryStore`: Orbit container, internal state `Model`, external state `ViewModel` |
| `Render` effect | not needed by the store: the view model is a `StateFlow` (the effect stays in the core for parity) |
| `TaskTimeHandler` (Swift), `CoroutineTimeHandler` (Kotlin) | one `CoroutineTimeHandler` in common Kotlin for every target |

The shells keep the rules of `openspec/specs/shell-integration`: `Pause`/`Resume` from the lifecycle (Android `onStop`/`onStart`, Apple scene phase, page visibility in the browser), the Mode button and Escape send `Reset` after stopping the tones, the Apple apps send `CallerOnly` because CoreBluetooth cannot advertise manufacturer data, and payloads are decoded only by the core.
