# kmp-port Specification

## Purpose

The Kotlin Multiplatform port of Color Hurry in `alternatives/kmp/`: a second, independent implementation of the same game in common Kotlin, with its own core, an Orbit MVI runtime, the spec scenarios as tests and shells for Android, the Apple platforms, the desktop and the browser. It shows what the "events in, effects out" core looks like without Rust and Crux, and where Kotlin cannot follow (the board firmware).

## Requirements

### Requirement: Kotlin Multiplatform core
The `alternatives/kmp/core` module SHALL port the game core to common Kotlin without dependencies: the same events, model, effects, view model, palette, tones and BLE payload v4 as `crates/core`. Its `update` SHALL be a pure function of an event and an immutable model that returns the next model and the effects as values.

#### Scenario: Core compiles for every target
Manual: this run of Gradle is the check.
- **WHEN** `./gradlew :core:assemble` runs in `kmp`
- **THEN** the core builds for the JVM, Android, iOS, macOS, watchOS, Linux, Windows, Kotlin/Wasm and Kotlin/JS

### Requirement: KMP passes the spec scenarios
The scenarios in `openspec/specs` SHALL run as tests against the KMP core and against its Orbit store, with the same wording as the Rust acceptance tests. A step without a match SHALL fail the run unless the scenario is marked `Manual:`.

#### Scenario: Spec scenarios on every test target
Manual: this run of Gradle is the check.
- **WHEN** `./gradlew :conformance:allTests` runs in `kmp`
- **THEN** every automated scenario passes on the JVM, on Kotlin/Native, on Kotlin/Wasm and on Kotlin/JS

### Requirement: Orbit MVI runtime
The `alternatives/kmp/runtime` module SHALL run the core in an Orbit MVI container: the model is the internal state, the view model is the external state, tones and radio ops are side effects, and the random byte and the timers are answered by capabilities. The module SHALL ship one coroutine timer handler for all targets.

#### Scenario: Store plays a round
Manual: this run of Gradle is the check.
- **WHEN** `./gradlew :runtime:allTests` runs in `kmp`
- **THEN** the Orbit tests enter Caller, run a countdown on virtual time and see the tones and radio ops as side effects

### Requirement: KMP shells
The KMP port SHALL offer an Android app, an iOS app, a macOS app, a watchOS app, a Compose Desktop game app for the Mac, a desktop simulator and a browser Caller on the KMP runtime. They SHALL contain no game rules, tone tables or payload format of their own, and they SHALL follow the shell rules of `shell-integration` (Pause and Resume, Reset, CallerOnly on Apple).

#### Scenario: KMP Caller with a board Picker
Manual: needs a board and a KMP app.
- **WHEN** a KMP app is in Caller on channel N and a board Picker on channel N applies the target color
- **THEN** the app completes the task and starts the next round

#### Scenario: Compose Mac app scans with the Apple radio code
Manual: needs a Mac with Bluetooth and a board.
- **WHEN** the Compose Mac app is Caller on channel N and a board Picker on channel N applies the target color
- **THEN** the Kotlin/Native CoreBluetooth scanner, loaded by the JVM app, delivers the color and the app completes the task

#### Scenario: Rust and KMP simulators play together
Manual: needs the Rust simulator from the `ese` branch.
- **WHEN** a Rust simulator is Picker on channel 4 and the KMP desktop simulator is Caller on channel 4
- **THEN** the KMP Caller completes the task when the Rust Picker applies its target color
