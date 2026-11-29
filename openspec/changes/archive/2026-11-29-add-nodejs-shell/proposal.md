# Proposal

## Why

Color Hurry already runs the same Rust core on the board, in the browser (WASM) and in the native apps (BoltFFI). There is no Node.js shell yet. A notebook server that drives the unchanged core over Node-API and speaks BLE shows that the core drops into the JavaScript ecosystem: a third binding technique next to wasm-bindgen and BoltFFI, with the shell written in the platform's own language, as on iOS and Android.

## What Changes

- `crates/nodejs`: a thin [napi-rs](https://napi.rs) binding that holds `Core<ColorHurry>` and only translates. Events go in as a string union, effects come out as a typed union (`Render`, `Timer`, `ClearTimer`, `Random`, `Tone`, `Ble`). Crux request handles stay in Rust tables; JavaScript gets an ID and answers with `resolveTimer` / `resolveClearTimer` / `resolveRandom`. napi-rs generates the TypeScript declarations. The core crate stays unchanged.
- `server/nodejs`: the shell in TypeScript (run directly by Node's type stripping). It performs every effect: `setTimeout` for timers, `crypto` for random, noble/bleno for BLE, and pushes view and tones over WebSocket to a static Web UI (LED ring, Skip/Apply/Mode, Web Audio tones). BLE scan via `@abandonware/noble` (Caller on macOS/Linux; Windows best-effort). Picker advertise via bleno EIR on Linux only (manufacturer data); on macOS the UI can still choose Picker and reports when advertise is unavailable.
- A short `shell-integration` delta for the Node.js server shell.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `shell-integration`: Node.js server shell on the shared core

## Impact

- New `crates/nodejs` workspace member and `server/nodejs` package; `just node` recipe.
- No changes to `crates/core` or existing shells.
