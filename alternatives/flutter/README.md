# Color Hurry on Flutter (idea)

Placeholder. Not started.

Two variants are worth comparing:

1. **Pure Dart core.** Port `crates/core` to Dart: sealed classes for events and effects, an immutable model, a pure `update`. The runtime could be a plain stream or Bloc. One Flutter UI for Android, iOS, desktop and the browser.
2. **Flutter UI on the Rust core.** Keep `crates/core` and bind it through `flutter_rust_bridge`, like the native apps do through `crates/ffi`. This shows Flutter as one more shell of the same core.

Open questions:

- BLE: which plugin can advertise manufacturer data on Android and scan on iOS, macOS and the desktop?
- Web: Flutter web bundle size against the Rust WebAssembly and the Kotlin/Wasm Caller.
- Run the `openspec/specs` scenarios as Dart tests.
