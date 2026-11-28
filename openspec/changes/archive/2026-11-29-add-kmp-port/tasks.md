# Tasks

## 1. Build

- [x] 1.1 Add the Gradle build in `alternatives/kmp/` (wrapper, version catalog, modules) and `alternatives/kmp/justfile`

## 2. Core

- [x] 2.1 Port color, palette, protocol, advertising data, tones, model and view to common Kotlin
- [x] 2.2 Port `update` with effects as data and timer ids in the model
- [x] 2.3 Port the unit tests of `crates/core` and the protocol tests

## 3. Runtime

- [x] 3.1 Add the Orbit store, the capabilities, the coroutine timer handler, the game controller, the tone synthesizer and the hints
- [x] 3.2 Add Orbit tests (`orbit-test`, virtual time)

## 4. Conformance

- [x] 4.1 Embed the specs, parse them like the Rust spec parser, add the steps
- [x] 4.2 Run the scenarios against the core and against the store on the JVM, macOS, iOS and watchOS simulators, JS and Wasm
- [x] 4.3 Hold 0 ms timers in the store harness until the clock advances, as the Rust harness does

## 5. Shells

- [x] 5.1 Shared Compose UI
- [x] 5.2 Android app (BLE scan and advertise, tones), run on an emulator
- [x] 5.3 Kotlin framework for Apple with CoreBluetooth, audio and haptics in Kotlin; iOS (Compose), macOS and watchOS (SwiftUI) apps, iOS and watchOS run on simulators
- [x] 5.4 Desktop simulator with the UDP radio and the scripts of `crates/sim`; headless interop with the Rust simulator in both roles
- [x] 5.5 Browser Caller in Kotlin/Wasm with Compose and as a lean DOM shell (Web Audio, Web Bluetooth, visibility); a game log on the page, and a watchdog that restarts `watchAdvertisements` after 3 s of silence, because Chrome on macOS stops delivering advertisements after 30 to 40 s
- [x] 5.6 Play a round against a board over real BLE (Android, iPhone, Mac, Compose Mac app, watch, browser). Done on 2026-11-28: Android (Huawei Mate 20 lite, Picker and Caller), iPhone 12 mini, Compose Mac app, browser in Chrome on macOS (DOM and Compose, with the watch restart). Not tested: the watch (no device at hand; the simulator has no Bluetooth). The SwiftUI Mac app is accepted without its own round: it runs the same ColorHurryKit radio as the iPhone app, which played against the board
- [x] 5.7 Compose Desktop game app for the Mac: shared Caller-only radio, CoreBluetooth scanner of `:apple` as a dylib over JNA, Bluetooth usage text in the app bundle

## 6. Docs

- [x] 6.1 `alternatives/kmp/README.md` and `docs/KMP-VS-RUST.md` with measured numbers
- [x] 6.2 Move the port to `alternatives/kmp/` and add `alternatives/README.md` with placeholders for further alternatives (Flutter, C++ with immer and lager)
