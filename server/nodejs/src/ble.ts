import { createRequire } from "node:module";
import { decodeManufacturerData, encodeAdvertisement } from "color-hurry-nodejs";

const require = createRequire(import.meta.url);

type OnColor = (channel: number, color: number) => void;

// noble and bleno ship without types; the shell only needs this much of them.
interface Noble {
  state: string;
  on(event: "stateChange", listener: (state: string) => void): void;
  on(
    event: "discover",
    listener: (peripheral: { advertisement?: { manufacturerData?: Buffer } }) => void,
  ): void;
  startScanning(serviceUuids: string[], allowDuplicates: boolean): void;
  stopScanning(): void;
}

interface Bleno {
  state: string;
  once(event: "stateChange", listener: (state: string) => void): void;
  startAdvertisingWithEIRData(data: Buffer, callback: (err?: Error) => void): void;
  stopAdvertising(callback?: () => void): void;
}

/**
 * Host BLE: noble scans for Color Hurry adverts (Caller), bleno sends them
 * (Picker, Linux only). The payload format comes from the Rust core.
 */
export class Ble {
  readonly noble: Noble | null;
  readonly #bleno: Bleno | null;
  #onColor: OnColor | null = null;
  #scanning = false;
  #advertising = false;

  private constructor(noble: Noble | null, bleno: Bleno | null) {
    this.noble = noble;
    this.#bleno = bleno;
    noble?.on("stateChange", (state) => {
      if (state === "poweredOn" && this.#scanning) noble.startScanning([], true);
    });
    noble?.on("discover", (peripheral) => {
      const data = peripheral.advertisement?.manufacturerData;
      if (!data || !this.#onColor) return;
      const decoded = decodeManufacturerData(Buffer.from(data));
      if (decoded) this.#onColor(decoded.channel, decoded.color);
    });
  }

  static async create(): Promise<Ble> {
    // Linux: noble and bleno share one HCI socket; this stops noble from
    // answering GATT requests meant for bleno.
    if (process.platform === "linux") process.env.NOBLE_MULTI_ROLE ??= "1";
    let noble: Noble | null = null;
    try {
      noble = (await import("@abandonware/noble" as string)).default as Noble;
    } catch (err) {
      console.warn("noble not available:", (err as Error).message);
    }
    let bleno: Bleno | null = null;
    if (process.platform === "linux") {
      try {
        // Optional dependency; only Linux can send manufacturer data with it.
        bleno = require("@abandonware/bleno") as Bleno;
      } catch (err) {
        console.warn("bleno not available, Picker cannot advertise:", (err as Error).message);
      }
    }
    return new Ble(noble, bleno);
  }

  get canAdvertise(): boolean {
    return this.#bleno != null;
  }

  startScan(onColor: OnColor): void {
    this.#onColor = onColor;
    this.#scanning = true;
    if (this.noble?.state === "poweredOn") this.noble.startScanning([], true);
  }

  stopScan(): void {
    this.#onColor = null;
    this.#scanning = false;
    try {
      this.noble?.stopScanning();
    } catch {
      /* not scanning */
    }
  }

  advertise(channel: number, color: number): void {
    const bleno = this.#bleno;
    if (!bleno) return;
    const data = encodeAdvertisement(channel, color);
    const start = () =>
      bleno.startAdvertisingWithEIRData(data, (err) => {
        if (err) console.warn("advertise failed:", err);
        else this.#advertising = true;
      });
    if (bleno.state !== "poweredOn") {
      bleno.once("stateChange", (state) => state === "poweredOn" && start());
    } else if (this.#advertising) {
      bleno.stopAdvertising(start);
    } else {
      start();
    }
  }

  stopAdvertise(): void {
    this.#advertising = false;
    try {
      this.#bleno?.stopAdvertising();
    } catch {
      /* not advertising */
    }
  }

  stopAll(): void {
    this.stopScan();
    this.stopAdvertise();
  }
}
