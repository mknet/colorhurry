# Spec Delta

## ADDED Requirements

### Requirement: Node.js server shell on the shared core
The Node.js server shell SHALL run the unchanged shared core through a Node-API (napi-rs) binding that only translates: events in, typed effects out, request effects answered by ID. The TypeScript shell SHALL perform every effect itself (timers, random, BLE, tones) and draw the view in a browser UI. Game rules, tone tables and the BLE payload format SHALL come only from the core.

#### Scenario: Core over Node-API
Manual: needs the Node.js server build.
- **WHEN** `just node` builds the addon and starts the server
- **THEN** the browser UI shows mode select from the shared core and Skip / Apply / Mode send domain events through the binding

#### Scenario: Shell answers timer and random requests
Manual: needs the Node.js server build.
- **WHEN** the core asks for a timer or a random byte
- **THEN** the shell starts a `setTimeout` or draws a byte from `crypto` and answers with the request ID, and no timer or random source runs inside the binding

#### Scenario: Caller scans manufacturer data
Manual: needs a board Picker and a machine with BLE scan.
- **WHEN** the server is in Caller on a channel and a Picker on that channel applies the target color
- **THEN** the shell feeds every valid Color Hurry manufacturer advertisement into the core as ColorReceived and the round continues with the same tones as the other shells
