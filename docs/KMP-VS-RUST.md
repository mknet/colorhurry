# Rust + Crux vs. Kotlin Multiplatform: the same game twice

Color Hurry exists twice in this repository: the Rust workspace (Crux core, `no_std`, firmware, WebAssembly, FFI apps) and the Kotlin Multiplatform port in [`alternatives/kmp/`](../alternatives/kmp/README.md) (Orbit MVI, Compose Multiplatform). Both implement the same specs in `openspec/specs`, and both run the spec scenarios as tests. This page compares them with numbers measured on one MacBook (Apple Silicon, Xcode 26.3, Kotlin 2.4.21, Orbit 12.0.1, Compose Multiplatform 1.12.2, Rust stable, Crux `no_std` spike) in November 2026.

## Summary

| Question | Rust + Crux | KMP + Orbit |
|---|---|---|
| Shared core, platform-free | yes, `no_std` + `alloc` | yes, common Kotlin with **zero** dependencies |
| Same spec scenarios pass | 85 of 85 (40 manual) | 85 of 85 (40 manual), **against the core and against the real Orbit runtime** |
| Where the scenarios run | host (`cargo test`) | JVM, macOS, iOS simulator, watchOS simulator, Node (JS), Node (Wasm) |
| Board firmware (nRF52840) | **yes** | **no**: Kotlin/Native has no bare-metal target |
| Android | Kotlin shell + Rust `.so` over JNI (BoltFFI) | plain Kotlin dependency, no JNI, no `.so` |
| iOS / macOS / watchOS | Swift shells + Rust static lib (BoltFFI, generated Swift types, bincode) | one Kotlin framework; BLE, audio and haptics written in Kotlin; thin SwiftUI |
| watchOS `arm64_32` | nightly Rust + `rust-src` + custom XCFramework script | built-in target `watchosArm64` |
| Browser | Rust/Wasm, DOM, ~50 KB gzip | Kotlin/Wasm, DOM, ~80 KB gzip; or Compose, ~4 MB gzip |
| Desktop simulator | egui | Compose Desktop; **plays with the Rust simulator** over the same UDP radio |
| Desktop game app with BLE | – (the Mac app is SwiftUI) | Compose Desktop on the Mac; **the Kotlin/Native CoreBluetooth code of the Apple apps as a dylib over JNA** |
| Shared UI across platforms | no (SwiftUI, Compose, DOM, egui) | one Compose screen on Android, iOS, desktop and web |

The port shows that KMP covers every app target of the project with less platform code and runs the acceptance specs on more platforms. Rust stays ahead on the microcontroller (KMP cannot go there at all) and on web bundle size.

**Same pattern, two cores.** Both stacks follow "events in, effects out", but they are two independent implementations: the KMP port does not call the Rust core. What keeps them in step is outside both: the scenarios in `openspec/specs`, which run as tests on both sides, and the BLE payload v4, which lets a KMP app play against a Rust board. They differ in what they share and how far it reaches:

- **Rust shares further down.** The same core runs on the microcontroller, in the browser and in the apps. Around it, every platform writes its own loop that runs the effects, its own timers (Embassy on the board, `TaskTimeHandler` in Swift, `CoroutineTimeHandler` in Kotlin) and its own UI. To Swift and Kotlin the core crosses a serialized FFI boundary.
- **KMP shares further up.** Core, runtime (one Orbit store with one timer handler) and even the UI (one Compose screen) are shared, and the apps call Kotlin directly. It stops at the operating system: no board.
- **The core itself** differs in one design choice. Crux returns a `Command`, a small program of effects with continuations attached at the call site (`then_send`), and mutates the model in place. The KMP core is a pure function that returns a new immutable model and a flat list of effect values, and every request carries its own continuation (`resolve`).

## 1. The core

Both cores are pure, platform-free and implement the same state machine line by line (`crates/core/src/lib.rs` ↔ `alternatives/kmp/core/src/commonMain/.../ColorHurry.kt`).

| | Rust (`crates/core`) | KMP (`alternatives/kmp/core`) |
|---|---|---|
| Code lines (no comments, no tests) | 856 | 612 |
| Dependencies | `crux_core`, `crux_time`, `facet`, `serde` | none |
| Model | mutable `struct`, not `Clone` (it holds `TimerHandle`s) | immutable `data class` with `TimerId`s and the next id |
| Effects | `Command` of operations with async continuations | values: `Effect.PlayTone(seq)`, `Effect.NotifyAfter(id, ms, timer)`, … |
| Answers | `then_send(Event::RandomByte)` | `Effect.Random.resolve(byte)` returns `Event.RandomByte(byte)` |
| Late timer answers | dropped by the Crux request machinery | the core itself ignores an id it no longer waits for (unit-tested) |
| Targets compiled | `thumbv7em-none-eabihf`, host, `wasm32`, Apple, Android | JVM, Android, iOS, macOS, watchOS (incl. `arm64_32`), tvOS, Linux, Windows, Android Native, JS, Wasm (JS + WASI) |

Effects as values make the KMP unit tests read like the spec: a test compares the whole effect list with `assertEquals` (for example `listOf(PlayTone(apply), Ble(Picker(0)), Ble(Broadcast(null)), Render, NotifyAfter(TimerId(1), 50, Blink))`), where Rust uses the generated `expect_*` helpers. The immutable model gives snapshots, equality and replay for free.

What Crux has and the KMP core does not need here: async composition inside the core (`Command` can await several effects). Color Hurry only needs one request at a time, so `resolve` is enough; a larger app could model the same with a small state machine or with coroutines in the runtime.

## 2. Spec scenarios as tests

Both stacks read the same Markdown files in `openspec/specs` and use the same step wording:

```text
cargo test -p color-hurry-core            125 scenarios (85 passed, 40 skipped)
cd kmp && just spec                       [core]  125 scenarios: 85 passed, 40 manual, 0 failed
                                          [orbit] 125 scenarios: 85 passed, 40 manual, 0 failed
```

The KMP build embeds the specs into the test sources (`:conformance:generateSpecs`), so the scenarios also run where a test cannot read files. Each run executes them twice:

- **core harness**: the port of `harness.rs`, virtual time, scripted entropy
- **Orbit harness**: the real `ColorHurryStore` with the shipped `CoroutineTimeHandler` on the virtual time of `kotlinx-coroutines-test`; only the clock and the random source are fake

| Target | core harness | Orbit harness |
|---|---|---|
| JVM | 85/85 | 85/85 |
| Kotlin/Native macOS arm64 | 85/85 | 85/85 |
| Kotlin/Native iOS simulator arm64 | 85/85 | 85/85 |
| Kotlin/Native watchOS simulator arm64 | 85/85 | 85/85 |
| Kotlin/JS (Node) | 85/85 | 85/85 |
| Kotlin/Wasm (Node) | 85/85 | 85/85 |

The core unit tests (25) and the runtime tests (4, with `orbit-test`) also pass in Chrome (JS and Wasm), and the core tests under WASI.

Finding while porting: the Rust harness fires a timer only when virtual time advances, so "the countdown begins" can be checked right after the round starts, although the first beat is a 0 ms timer. A real timer handler fires a 0 ms timer at once (`delay(0)` does not suspend, and the Crux shells behave the same). The Orbit harness therefore holds 0 ms timers until the next step of the clock, exactly like the Rust harness. This is a property of the test harness, not of either core, and both scenario runs document it now.

Speed after an edit in the core (warm, rebuild + all core tests and scenarios): Rust 4.1 s, KMP 2.8 s (JVM; two harnesses).

## 3. Runtime and shells

Rust ships the core to the apps through `crates/ffi`: the Crux bridge serializes events, effects and view models with bincode, BoltFFI generates the Swift and Kotlin bindings, and `facet` generates the Swift and Kotlin types. Every app language then needs its own controller, its own tone synthesizer and its own BLE code.

In KMP, the apps call Kotlin directly. Everything that the Rust apps write once per language exists once:

| Shared once in KMP (`alternatives/kmp/runtime`, `alternatives/kmp/ui`, `alternatives/kmp/apple`) | Rust apps |
|---|---|
| `GameController` (events, side effects, hints) | `GameController.swift` + `GameController.kt` |
| `ToneSynth` (PCM samples) | in `TonePlayer.swift` and `TonePlayer.kt` |
| `CoroutineTimeHandler` | `TaskTimeHandler` (Swift) + `CoroutineTimeHandler` (Kotlin), own code in web and board |
| CoreBluetooth radio for iOS, macOS, watchOS (Kotlin) | `BleService.swift` |
| Compose screen for Android, iOS, desktop, web | SwiftUI, Compose, DOM and egui screens |

Hand-written shell code (lines without comments):

| Shell | Rust stack | KMP |
|---|---|---|
| FFI / runtime | 133 (`crates/ffi`) + generated bindings | 268 (`runtime`, incl. Orbit store, controller, synth, timer handler) |
| Android | 652 | 257 |
| Apple (iOS, macOS, watchOS) | 649 Swift | 232 Kotlin + 205 Swift |
| Browser | 505 (`crates/web`) | 166 (`webShell` + `webDom`), 24 more for the Compose variant |
| Shared UI | – | 215 |

Swift sees the Kotlin types through the Objective-C export: classes for sealed types, `[Rgb]` for `List<Rgb>`, but no Swift enums and no native async sequences. `AppleGame.observe` turns the `StateFlow`s into callbacks for SwiftUI. Swift Export or SKIE would make this nicer; the Rust stack gets idiomatic Swift enums from the type generator instead.

Orbit MVI in this port:

- internal state `Model`, external state `ColorHurry.view(model)` through `transformState`
- one intent per event; `ColorHurry.update` runs inside `reduce`, so events apply in order
- tones and radio ops are side effects (`ShellEffect`), collected by the platform shell
- the random byte and timers are answered by `Capabilities` and the `TimeHandler`, and come back as intents
- `orbit-test` tests the store (`testWithExternalState`, `expectSideEffect`)

Note: state and side effects are two flows. In an `orbit-test` test, a state can arrive before a side effect that the same intent posted earlier, so the test reads them in arrival order. The scenario runs check the exact effect order on the core.

## 4. Browser (WebAssembly)

| Bundle (production) | raw | gzip |
|---|---|---|
| Rust `crates/web` (`trunk --release`, `wasm-opt -Oz`): wasm + JS | 110 KB + 28 KB | 44 KB + 6 KB |
| KMP `webDom` (Kotlin/Wasm, DOM, incl. Orbit + coroutines): wasm + JS | 212 KB + 11 KB | 76 KB + 4 KB |
| KMP `webApp` (Kotlin/Wasm, Compose): app wasm + Skia wasm + JS | 1.9 MB + 8.6 MB + 0.3 MB | 0.6 MB + 3.3 MB + 0.06 MB |

The DOM variants are within a factor of 1.6. Compose on the web draws on a canvas with Skia, which costs about 4 MB gzip; in return the browser shows the same screen as the phones. Both stacks reach Web Bluetooth and Web Audio: Rust through `web-sys` bindings, Kotlin/Wasm through small `js("…")` snippets (`alternatives/kmp/webShell/.../Browser.kt`). Both web shells are Callers only, because a browser cannot advertise.

## 5. Desktop simulator and radio interoperability

`alternatives/kmp/desktopSim` speaks the UDP radio of `crates/sim` byte for byte (BLE advertising data, ports 47470–47485, optional multicast) and reads its scripts. It uses the board shell's LCG seed, so the targets match the Rust simulator. `just sim-interop` runs both scripts headless:

```text
== KMP Caller vs Rust Picker      KMP: 0 failed check(s)   Rust: 0 failed check(s)
== Rust Caller vs KMP Picker      Rust: 0 failed check(s)  KMP: 0 failed check(s)
```

Without a Picker, the Caller script fails at its last check (LED 9 stays Orange), so the round really ends through the radio.

## 6. Compose Mac app: JVM UI, Kotlin/Native Bluetooth

`alternatives/kmp/macApp` is the game (not the simulator) as a Compose Desktop app, next to the SwiftUI Mac app. The JVM has no Bluetooth API, and the Kotlin BLE libraries do not cover the desktop JVM. So the app borrows the radio of the Apple apps: `:apple` compiles the same `CoreBluetoothScanner` that the iOS, macOS and watchOS apps use into `libcolorhurryble.dylib` with four C functions (`MacBleBridge.kt`), and the JVM calls them through JNA. Both halves are Kotlin; the C interface is the only seam.

```text
Compose screen (ui) ─ GameController ─ CallerOnlyRadio (runtime, common Kotlin)
                                            │ BleScanner
         JVM: MacBleScanner (JNA) ── libcolorhurryble.dylib ── CoreBluetoothScanner (Kotlin/Native)
         Apple apps:                                           CoreBluetoothScanner directly
```

| | Compose Mac app (`macApp`) | SwiftUI Mac app (`appleApps`) |
|---|---|---|
| UI | shared Compose screen | SwiftUI |
| Radio | Kotlin/Native CoreBluetooth via JNA | the same Kotlin/Native CoreBluetooth, linked statically |
| Role | Caller only (CoreBluetooth cannot advertise manufacturer data) | Caller only |
| Own code | 146 lines Kotlin (+ 72 lines C bridge in `:apple`) | 205 lines Swift for three apps |
| App size | 134 MB app, 72 MB dmg (with its own JVM runtime), dylib 2.1 MB | a few MB |
| Bluetooth permission | Info.plist key from Gradle; started as an app bundle (`just mac`) | Info.plist key from xcodegen |

Rust + Crux would need the same kind of bridge for a desktop app with BLE in a UI toolkit of another language; with egui it could call a Rust BLE crate directly.

## 7. Apps verified

| App | Built | Run |
|---|---|---|
| Android (`androidApp`) | debug APK | emulator (API 36): mode select, Caller countdown, BLE scan on, pause in the background keeps the step |
| iOS (`appleApps`, Compose UI) | simulator | iOS simulator: Caller-only mode select |
| macOS (SwiftUI) | yes | – (Bluetooth needs a signing team) |
| watchOS (SwiftUI) | simulator arm64 and device `arm64_32` | watchOS simulator |
| Browser, Compose | production bundle | headless Chrome |
| Browser, DOM | production bundle | headless Chrome |
| Desktop simulator | app image | headless interop with the Rust simulator |
| Compose Mac app (`macApp`) | app image (dmg with `just mac-dmg`) | Mac: Caller-only mode select, dylib loaded |

Not verified here: real BLE between a phone and a board (needs hardware).

## 8. Limits

**Kotlin Multiplatform**

- No microcontroller: Kotlin/Native needs an operating system. The board firmware (`crates/cpb`, Embassy, SoftDevice Controller) has no KMP counterpart, so a mixed setup keeps Rust on the board and the shared radio protocol is the contract (the KMP port tests it against the Rust simulator).
- Compose Multiplatform has no watchOS and no macOS-native target: those apps use SwiftUI. On the Mac, Compose runs on the JVM and reaches CoreBluetooth only through a Kotlin/Native dylib; the app carries its own JVM (134 MB).
- Swift interop goes through Objective-C: no Swift enums, generics erased, flows need a bridge.
- A static debug framework links Kotlin/Native platform caches that reference symbols of newer SDKs; the apps link the release framework.
- Kotlin/Native builds are slow: the release XCFramework (six slices) takes about 3.5 minutes.
- watchOS simulator tests need a named simulator (`-Pcolorhurry.watchSimulator`); Xcode 26 builds a watch app for a destination only with the watchOS platform component, so `apple-build` uses `-sdk`.

**Rust + Crux**

- Every app language needs its own shell code (controller, tones, BLE) and generated types; the core crosses the boundary as bincode.
- The `no_std` core depends on a Crux spike branch.
- `arm64_32` for the watch needs nightly Rust and a custom script.
- No shared UI: each platform draws the ring itself.

## Verdict

For everything with an operating system, KMP is as good as Rust + Crux in this project: one dependency-free core with the same rules, the same 85 acceptance scenarios green on six platforms (twice, also through the real runtime), apps on Android, iOS, macOS, watchOS, desktop and the browser, and radio interoperability with the Rust simulator. It needs less code per platform because shell logic, timers, audio synthesis, Apple BLE and the UI are shared too. Rust remains the only choice for the board firmware and gives the smallest web bundle.
