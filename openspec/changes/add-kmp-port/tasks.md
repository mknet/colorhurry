# Tasks

## 1. Build

- [ ] 1.1 Add the Gradle build in `kmp/` (wrapper, version catalog, modules)

## 2. Core

- [ ] 2.1 Port color, palette, protocol, tones, model and view to common Kotlin
- [ ] 2.2 Port `update` with effects as data and timer ids in the model
- [ ] 2.3 Port the unit tests of `crates/core`

## 3. Runtime

- [ ] 3.1 Add the Orbit store, the capabilities and the coroutine timer handler
- [ ] 3.2 Add Orbit tests

## 4. Conformance

- [ ] 4.1 Embed the specs, parse them like the Rust spec parser, add the steps
- [ ] 4.2 Run the scenarios against the core and against the store on all test targets

## 5. Shells

- [ ] 5.1 Shared Compose UI
- [ ] 5.2 Android app (BLE scan and advertise, tones)
- [ ] 5.3 Kotlin framework for Apple with CoreBluetooth and audio in Kotlin; iOS, macOS and watchOS apps
- [ ] 5.4 Desktop simulator with the UDP radio and the scripts of `crates/sim`
- [ ] 5.5 Browser Caller in Kotlin/Wasm (Web Audio, Web Bluetooth, visibility)

## 6. Docs

- [ ] 6.1 `kmp/README.md`, `docs/KMP-VS-RUST.md`, justfile recipes
