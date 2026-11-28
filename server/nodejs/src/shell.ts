import { randomInt } from "node:crypto";
import {
  Shell as Core,
  type BleCommand,
  type ShellEffect,
  type ShellEvent,
  type ToneStep,
  type ViewModel,
} from "color-hurry-nodejs";
import type { Ble } from "./ble.ts";

/** Where the shell shows things: the browsers connected to the server. */
export interface Display {
  view(view: ViewModel): void;
  tone(steps: ToneStep[]): void;
  status(text: string): void;
}

/**
 * The Node.js shell. It owns the core (through the napi binding) and performs
 * every effect the core asks for: timers with `setTimeout`, random bytes with
 * `crypto`, BLE with noble/bleno, view and tones on the display.
 */
export class NodeShell {
  readonly #core = new Core();
  readonly #timers = new Map<number, NodeJS.Timeout>();
  readonly #ble: Ble;
  readonly #display: Display;
  #pickerChannel = 0;

  constructor(ble: Ble, display: Display) {
    this.#ble = ble;
    this.#display = display;
  }

  dispatch(event: ShellEvent): void {
    this.#run(this.#core.dispatch(event));
  }

  view(): ViewModel {
    return this.#core.view();
  }

  #colorReceived(channel: number, color: number): void {
    this.#run(this.#core.colorReceived(channel, color));
  }

  #run(effects: ShellEffect[]): void {
    for (const effect of effects) {
      switch (effect.type) {
        case "Render":
          this.#display.view(this.#core.view());
          break;
        case "Timer": {
          const { id, ms } = effect;
          const handle = setTimeout(() => {
            this.#timers.delete(id);
            this.#run(this.#core.resolveTimer(id));
          }, ms);
          this.#timers.set(id, handle);
          break;
        }
        case "ClearTimer":
          clearTimeout(this.#timers.get(effect.id));
          this.#timers.delete(effect.id);
          this.#run(this.#core.resolveClearTimer(effect.id));
          break;
        case "Random":
          this.#run(this.#core.resolveRandom(effect.id, randomInt(256)));
          break;
        case "Tone":
          this.#display.tone(effect.steps);
          break;
        case "Ble":
          this.#applyBle(effect.command);
          break;
        default:
          effect satisfies never;
      }
    }
  }

  #applyBle(command: BleCommand): void {
    const ble = this.#ble;
    switch (command.kind) {
      case "off":
        ble.stopAll();
        this.#display.status("BLE off");
        break;
      case "picker":
        this.#pickerChannel = command.channel ?? 0;
        ble.stopScan();
        ble.stopAdvertise();
        this.#display.status(
          ble.canAdvertise
            ? `Picker ready on channel ${this.#pickerChannel}`
            : process.platform === "linux"
              ? "Picker selected, but bleno did not load: see the server log"
              : "Picker selected: advertising needs Linux (bleno). Use a board as Picker.",
        );
        break;
      case "caller":
        ble.stopAdvertise();
        ble.startScan((channel, color) => this.#colorReceived(channel, color));
        this.#display.status("Caller scanning (the core filters the channel)");
        break;
      case "broadcast":
        if (command.color == null) {
          ble.stopAdvertise();
          this.#display.status(`Picker channel ${this.#pickerChannel}, no color on air`);
        } else if (!ble.canAdvertise) {
          this.#display.status(`Would broadcast color ${command.color}, but cannot advertise here`);
        } else {
          ble.advertise(this.#pickerChannel, command.color);
          this.#display.status(
            `Broadcasting color ${command.color} on channel ${this.#pickerChannel}`,
          );
        }
        break;
      default:
        command.kind satisfies never;
    }
  }
}
