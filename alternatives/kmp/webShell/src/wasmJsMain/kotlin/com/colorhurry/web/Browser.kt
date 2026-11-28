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
 *
 * Chrome on macOS stops delivering advertisements after 30 to 40 seconds of
 * `watchAdvertisements`, while the board keeps sending. So a watchdog restarts
 * the watch on the same device after 3 seconds without an advertisement (no
 * new dialog). A Picker that is choosing its next color sends nothing either;
 * a restart then costs nothing. Each restart goes to [onLog].
 */
public fun watchBoard(
    companyId: Int,
    onPayload: (String) -> Unit,
    onStatus: (String) -> Unit,
    onLog: (String) -> Unit,
): Unit = js(
    """{
    (async () => {
      const status = (text) => { console.log('[ble]', text); onStatus(text); };
      if (!navigator.bluetooth) { status('Web Bluetooth unavailable (Chrome/Edge + HTTPS/localhost)'); return; }
      try {
        status('Choose ColorHurry-CPB in the Chrome dialog…');
        const device = await navigator.bluetooth.requestDevice({
          filters: [{ manufacturerData: [{ companyIdentifier: companyId }] }, { namePrefix: 'ColorHurry' }, { namePrefix: 'ColHurry' }],
          optionalManufacturerData: [companyId],
        });
        console.log('[ble] chosen device', device.name, device.id);
        device.addEventListener('advertisementreceived', (ev) => {
          const view = ev.manufacturerData.get(companyId);
          if (!view) return;
          const bytes = [];
          for (let i = 0; i < view.byteLength; i++) bytes.push(view.getUint8(i));
          onPayload(bytes.join(','));
        });
        if (!device.watchAdvertisements) { status('watchAdvertisements missing; enable chrome://flags/#enable-experimental-web-platform-features'); return; }
        let lastAd = Date.now();
        device.addEventListener('advertisementreceived', () => { lastAd = Date.now(); });
        let abort = new AbortController();
        await device.watchAdvertisements({ signal: abort.signal });
        status('Linked to ' + (device.name || 'CPB') + ' (ads only, no GATT). Waiting for Picker color broadcasts…');
        let restarts = 0;
        let restarting = false;
        setInterval(async () => {
          if (restarting || Date.now() - lastAd < 3000) return;
          restarting = true;
          restarts++;
          try {
            abort.abort();
            abort = new AbortController();
            await device.watchAdvertisements({ signal: abort.signal });
            onLog('radio: no advertisement for 3 s, watch restarted (restart ' + restarts + ')');
          } catch (e) {
            onLog('radio: watch restart failed: ' + e);
          }
          lastAd = Date.now();
          restarting = false;
        }, 1000);
      } catch (e) {
        status('Connect cancelled/failed: ' + e);
      }
    })();
    }""",
)

/**
 * One line of the game log, with the time of day in milliseconds: on the page
 * (a box floating at the bottom right, above a Compose canvas too, newest line
 * first, hits green, explosions red) and in the browser console.
 */
public fun gameLog(line: String): Unit = js(
    """{
    const text = new Date().toISOString().slice(11, 23) + '  ' + line;
    console.log('[game] ' + text);
    let box = document.getElementById('game-log');
    if (!box) {
      box = document.createElement('div');
      box.id = 'game-log';
      box.style.cssText = 'font:12px/1.4 ui-monospace,monospace;position:fixed;right:12px;bottom:12px;width:min(560px,calc(100vw - 24px));max-height:35vh;overflow:auto;padding:8px 12px;border:1px solid #444;border-radius:8px;background:rgba(17,17,17,0.92);color:#ccc;z-index:1000';
      const title = document.createElement('div');
      title.textContent = 'Game log (newest first)';
      title.style.cssText = 'font-weight:bold;margin-bottom:4px;color:#fff';
      box.appendChild(title);
      document.body.appendChild(box);
    }
    const row = document.createElement('div');
    row.textContent = text;
    if (line.startsWith('round over: hit')) row.style.color = '#4ade80';
    else if (line.startsWith('round over: explosion')) row.style.color = '#f87171';
    else if (line.startsWith('round: ')) row.style.color = '#fff';
    box.insertBefore(row, box.children[1] || null);
    while (box.children.length > 201) box.removeChild(box.lastChild);
    }""",
)
