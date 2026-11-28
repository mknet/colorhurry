# Alternatives

The reference implementation of Color Hurry is the Rust workspace in the repository root: one Crux core (`crates/core`, `no_std`) for the boards, the browser and the native apps. This directory holds other ways to build the same game. Each one implements the specs in `openspec/specs` and answers one question: what does the "events in, effects out" core look like in this stack, and what does it cost?

| Directory | Stack | Status |
|---|---|---|
| [`kmp/`](kmp/README.md) | Kotlin Multiplatform, Orbit MVI, Compose Multiplatform | Done, compared in [`docs/KMP-VS-RUST.md`](../docs/KMP-VS-RUST.md) |
| [`flutter/`](flutter/README.md) | Flutter and Dart | Idea |
| [`cpp-lager/`](cpp-lager/README.md) | C++ with immer and lager | Idea |

Rules for every alternative:

- The core is pure: it never reads a clock, a random source or the radio. It asks the shell through effects.
- The scenarios in `openspec/specs` run as tests against it.
- It speaks the BLE payload v4, so it plays against the boards and the Rust apps.
- Measured numbers (lines, build time, binary size) go into a comparison next to `docs/KMP-VS-RUST.md`.

## More ideas

- A plain C core (`update(event, model) -> effects` with structs and a fixed effect buffer), the classic embedded baseline.
- Swift on the board (Embedded Swift on the nRF52840) next to the SwiftUI apps.
- Zig, for a second systems language without a garbage collector.
