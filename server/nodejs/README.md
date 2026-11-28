# Color Hurry — Node.js server shell

Runs the **same** Rust core (`crates/core`) inside Node through a [napi-rs](https://napi.rs) binding, speaks BLE on the host, and serves a browser UI (LED ring + Web Audio tones).

The point: the core drops into the JavaScript ecosystem the same way it drops into Swift and Kotlin. The shell is TypeScript; Rust only binds.

## Architecture

```text
crates/core      Rust   decides: Event → Model → Effects            (unchanged)
crates/nodejs    Rust   binds:   events in, typed effects out, request IDs
server/nodejs    TS     performs every effect and draws the view
```

- **Binding** [`crates/nodejs`](../../crates/nodejs): holds `Core<ColorHurry>` and translates. `dispatch(event)` and `colorReceived(channel, color)` return a list of `ShellEffect`, a tagged union napi-rs also emits as TypeScript (`index.d.ts`). Crux request handles cannot leave Rust, so the binding parks them and hands out IDs.
- **Shell** [`src/shell.ts`](src/shell.ts): one `switch` over the effects, as in the Swift and Kotlin shells:

  | Effect | Shell does | Answers with |
  |---|---|---|
  | `Render` | reads `view()`, pushes it to the browsers | – |
  | `Timer {id, ms}` | `setTimeout` | `resolveTimer(id)` |
  | `ClearTimer {id}` | `clearTimeout` | `resolveClearTimer(id)` |
  | `Random {id}` | `crypto.randomInt(256)` | `resolveRandom(id, byte)` |
  | `Tone {steps}` | sends the steps to the browsers (Web Audio) | – |
  | `Ble {command}` | noble scan / bleno advertise ([`src/ble.ts`](src/ble.ts)) | – |

- **Server** [`src/server.ts`](src/server.ts): HTTP for `public/`, WebSocket for events from and view/tones/status to the browser.

Node runs the `.ts` files directly (type stripping), so there is no build step for the shell. `npm run check` type-checks it against the generated declarations.

## Requirements

- Node.js **22.18+** (runs TypeScript directly)
- Rust toolchain (to build the addon)
- Bluetooth adapter for live play

| Role | macOS | Linux | Windows |
|------|-------|-------|---------|
| Caller (scan) | yes | yes | best-effort |
| Picker (manufacturer advertise) | no (CoreBluetooth) | yes (bleno + EIR), BlueZ stopped | no |

Typical Mac demo: **this server = Caller**, **CPB = Picker** on the same channel.

### Linux

> **Status (2026-11-29):** tested on macOS with a board (Caller). On Linux only the build and the shell are verified, in an x86_64 Arch container without Bluetooth: the native modules compile and load, the server runs. Scan and advertise on real Linux hardware are untested, and the Picker path through bleno has never run.

noble (scan) and bleno (advertise) talk to the adapter over a raw HCI socket. Both are optional dependencies and build natively during `npm install`; `package.json` allows their install scripts (`allowScripts`), which npm 11 otherwise blocks.

Packages (Debian/Ubuntu, then Arch/Manjaro):

```bash
sudo apt-get install build-essential python3 bluetooth bluez libbluetooth-dev libudev-dev
sudo pacman -S --needed base-devel python bluez bluez-libs bluez-utils
```

Raw sockets without root, once per Node binary (again after a Node update):

```bash
just node-linux-caps
```

bleno needs the adapter for itself. Before playing Picker, stop BlueZ and power the adapter directly; afterwards start BlueZ again:

```bash
sudo systemctl stop bluetooth
sudo btmgmt power on
just node
# …
sudo systemctl start bluetooth
```

Caller (scan only) usually works with BlueZ running. If the status line stays on "Caller scanning" and no color arrives, try the same steps as for Picker.

### Testing on Linux

1. `just node`: the log must not say `noble not available` or `bleno not available`. The status line in the browser reads "BLE ready (scan + advertise)".
2. Caller: board as Picker on channel N, the server as Caller on N. Apply the color on the board; the round continues on the server.
3. Picker: the server as Picker on N, board as Caller on N. Apply in the browser; the board receives the color. `sudo btmon` shows the advertising data if the board does not.

## Run

From the repo root:

```bash
just node
```

Or:

```bash
cd server/nodejs
npm install
npm run build:native
npm start
```

Open **http://127.0.0.1:4747**. Skip / Apply cycle mode select (Picker or Caller + channel), Mode returns to mode select. Override port with `PORT=8080`.

Keys: `a` / ← Skip, `b` / Enter Apply, `Esc` / `m` Mode.

## Notes

- Game rules, tones and the BLE payload come only from the Rust core.
- On macOS, choosing Picker in the UI is allowed; the status line explains that manufacturer advertise needs Linux. Use a board or Android as Picker instead.
