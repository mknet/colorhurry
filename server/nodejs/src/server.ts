import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { WebSocketServer, type WebSocket } from "ws";
import type { ShellEvent, ToneStep, ViewModel } from "color-hurry-nodejs";
import { Ble } from "./ble.ts";
import { NodeShell, type Display } from "./shell.ts";

const PUBLIC = path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "public");
const PORT = Number(process.env.PORT || 4747);

const MIME: Record<string, string> = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
};

const EVENTS: readonly ShellEvent[] = ["boot", "skip", "activateColor", "reset", "pause", "resume", "callerOnly"];

type ToBrowser =
  | { type: "view"; view: ViewModel }
  | { type: "tone"; steps: ToneStep[] }
  | { type: "status"; text: string };

// The display is every connected browser; a new one gets the last view and status.
const clients = new Set<WebSocket>();
let lastStatus = "BLE idle";

function send(msg: ToBrowser, to: Iterable<WebSocket> = clients): void {
  const raw = JSON.stringify(msg);
  for (const ws of to) if (ws.readyState === ws.OPEN) ws.send(raw);
}

const display: Display = {
  view: (view) => send({ type: "view", view }),
  tone: (steps) => send({ type: "tone", steps }),
  status: (text) => {
    lastStatus = text;
    send({ type: "status", text });
  },
};

const ble = await Ble.create();
const shell = new NodeShell(ble, display);

const server = http.createServer((req, res) => {
  const url = new URL(req.url || "/", "http://localhost");
  const file = path.join(PUBLIC, path.normalize(url.pathname === "/" ? "/index.html" : url.pathname));
  if (!file.startsWith(PUBLIC + path.sep)) {
    res.writeHead(403).end("Forbidden");
    return;
  }
  fs.readFile(file, (err, data) => {
    if (err) {
      res.writeHead(404).end("Not found");
      return;
    }
    res.writeHead(200, { "Content-Type": MIME[path.extname(file)] ?? "application/octet-stream" });
    res.end(data);
  });
});

new WebSocketServer({ server }).on("connection", (ws) => {
  clients.add(ws);
  send({ type: "view", view: shell.view() }, [ws]);
  send({ type: "status", text: lastStatus }, [ws]);
  ws.on("message", (data) => {
    let msg: { type?: string; event?: string };
    try {
      msg = JSON.parse(String(data));
    } catch {
      return;
    }
    const event = EVENTS.find((e) => e === msg.event);
    if (msg.type === "event" && event) shell.dispatch(event);
  });
  ws.on("close", () => clients.delete(ws));
});

shell.dispatch("boot");
display.status(
  !ble.noble
    ? "BLE unavailable: the UI still drives the core"
    : ble.canAdvertise
      ? "BLE ready (scan + advertise)"
      : "BLE ready (scan only; Picker advertising needs Linux + bleno)",
);

server.listen(PORT, () => {
  console.log(`Color Hurry Node shell  http://127.0.0.1:${PORT}`);
});
