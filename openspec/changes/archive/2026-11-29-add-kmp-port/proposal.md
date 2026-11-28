# Proposal

## Why

Color Hurry runs one shared Rust core (Crux, `no_std`) on the boards, in the browser (WebAssembly) and in the native apps (FFI through BoltFFI). We want to show, with the same game and the same specs, what Kotlin Multiplatform (KMP) can do today and where its limits are compared to Rust and Crux: one core, the same acceptance scenarios, the same apps, the same WebAssembly integration and the same radio protocol.

## What Changes

- A new directory `alternatives/` for other implementations of the same game, with an index and placeholders for ideas (Flutter, C++ with immer and lager).
- A new Gradle build in `alternatives/kmp/` that ports the game to Kotlin Multiplatform. It does not change the Rust code.
- `alternatives/kmp/core`: the game core in pure common Kotlin without any dependency: events, model, effects as data, a pure `update` and `view`, palette, tones and the BLE payload v4. It mirrors `crates/core` one to one.
- `alternatives/kmp/runtime`: the core on Orbit MVI. An Orbit container holds the model, derives the view model, posts the notifications (tones, radio) as side effects and answers the requests (random byte, timers) through capabilities. It ships one coroutine timer handler for every platform.
- `alternatives/kmp/conformance`: the scenarios in `openspec/specs` run as tests, against the pure core and against the Orbit store, on the JVM, Kotlin/Native (macOS, iOS and watchOS simulators), Kotlin/Wasm and Kotlin/JS.
- `alternatives/kmp/ui`: one Compose Multiplatform UI (LED ring, mode line, Skip, Apply, Mode) for Android, iOS, desktop and the browser.
- Shells: an Android app, an iOS app (Compose UI) and macOS and watchOS apps (SwiftUI) on a Kotlin framework whose CoreBluetooth and audio code is written in Kotlin, a desktop simulator (Compose Desktop) that speaks the UDP radio of `crates/sim`, and a browser Caller in Kotlin/Wasm with Web Audio and Web Bluetooth.
- `alternatives/kmp/README.md` and `docs/KMP-VS-RUST.md` compare both stacks with measured numbers.

## Capabilities

### New Capabilities
- `kmp-port`: the Kotlin Multiplatform port of the core, its runtime, its conformance tests and its shells

### Modified Capabilities
None. The game rules stay in the existing specs, and the KMP port must pass their scenarios.

## Impact

- New directory `alternatives/kmp/` with its own Gradle wrapper; new recipes in the `justfile`.
- Needs a JDK 17 or 21, Xcode for the Apple targets and the Android SDK for the Android app.
- The Rust crates, the Rust apps and the firmware do not change.
- Limits: Kotlin/Native has no bare-metal target for the nRF52840, so the board firmware stays Rust.
