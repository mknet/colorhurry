# Color Hurry in C++ with immer and lager (idea)

Placeholder. Not started.

- [lager](https://github.com/arximboldi/lager): unidirectional data flow for C++ in the style of Elm and Redux. A reducer `update(model, action) -> pair<model, effect>` is the same shape as the Crux core.
- [immer](https://github.com/arximboldi/immer): persistent immutable data structures, so the model is a value that can be copied, compared and replayed.

Why it is interesting:

- C++ is the language most embedded teams already have. The port shows that "events in, effects out" does not need Rust.
- It could run on the board: C++ on Zephyr or the nRF Connect SDK on the nRF52840, with the Nordic BLE stack. That is the one place where the Kotlin port cannot follow.

Open questions:

- Does lager fit a `no_std`-like target (no exceptions, no RTTI, a bounded heap), or only the desktop and the apps?
- Run the `openspec/specs` scenarios as tests (Catch2 or GoogleTest with a small Gherkin parser).
