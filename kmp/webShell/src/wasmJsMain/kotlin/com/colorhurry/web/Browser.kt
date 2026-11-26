@file:OptIn(ExperimentalWasmJsInterop::class)

package com.colorhurry.web

import kotlin.js.ExperimentalWasmJsInterop

// The few browser APIs the shell needs, as small JS snippets. Kotlin/Wasm calls
// them directly; the payload format stays in the core.

/** One random byte from the Web Crypto API. */
public fun cryptoByte(): Int = js("crypto.getRandomValues(new Uint8Array(1))[0]")

/** Queue tone steps ("hz:ms,hz:ms") behind the ones that play, on one AudioContext. */
public fun audioPlay(steps: String): Unit = js(
    """{
    const w = window;
    if (!w.chAudio) { w.chAudio = new AudioContext(); w.chUntil = 0; }
    const ctx = w.chAudio;
    if (ctx.state === 'suspended') ctx.resume();
    let t = Math.max(ctx.currentTime, w.chUntil);
    for (const step of steps.split(',')) {
      const [hz, ms] = step.split(':').map(Number);
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.frequency.value = hz;
      gain.gain.value = 0.08;
      osc.connect(gain).connect(ctx.destination);
      osc.start(t);
      t += ms / 1000;
      osc.stop(t);
    }
    w.chUntil = t;
    }""",
)

/** Stop the tone that plays and drop the queued ones. */
public fun audioStop(): Unit = js("{ if (window.chAudio) { window.chAudio.close(); window.chAudio = null; } }")

/** Calls [onChange] with `true` when the tab is hidden and `false` when it is visible again. */
public fun onVisibilityChange(onChange: (Boolean) -> Unit): Unit =
    js("document.addEventListener('visibilitychange', () => onChange(document.hidden))")

public fun webBluetoothAvailable(): Boolean = js("!!(navigator.bluetooth)")

/**
 * Let the user choose a Color Hurry board, then watch its advertisements
 * (no GATT connection: the boards advertise non-connectable). Each
 * manufacturer payload for [companyId] goes to [onPayload] as "b0,b1,…".
 */
public fun watchBoard(companyId: Int, onPayload: (String) -> Unit, onStatus: (String) -> Unit): Unit = js(
    """{
    (async () => {
      if (!navigator.bluetooth) { onStatus('Web Bluetooth unavailable (Chrome/Edge + HTTPS/localhost)'); return; }
      try {
        onStatus('Choose ColorHurry-CPB in the Chrome dialog…');
        const device = await navigator.bluetooth.requestDevice({
          filters: [{ manufacturerData: [{ companyIdentifier: companyId }] }, { namePrefix: 'ColorHurry' }, { namePrefix: 'ColHurry' }],
          optionalManufacturerData: [companyId],
        });
        device.addEventListener('advertisementreceived', (ev) => {
          const view = ev.manufacturerData.get(companyId);
          if (!view) return;
          const bytes = [];
          for (let i = 0; i < view.byteLength; i++) bytes.push(view.getUint8(i));
          onPayload(bytes.join(','));
        });
        if (!device.watchAdvertisements) { onStatus('watchAdvertisements missing; enable chrome://flags/#enable-experimental-web-platform-features'); return; }
        await device.watchAdvertisements();
        onStatus('Linked to ' + (device.name || 'CPB') + ' (ads only, no GATT). Waiting for Picker color broadcasts…');
      } catch (e) {
        onStatus('Connect cancelled/failed: ' + e);
      }
    })();
    }""",
)
