//! Node-API binding for [`color_hurry_core::ColorHurry`].
//!
//! This crate is not the shell. It only translates between the core and
//! JavaScript: events go in, effects come out as plain JS objects, and the
//! Node.js shell (`server/nodejs`) performs every one of them — timers with
//! `setTimeout`, random with `crypto`, BLE with noble/bleno, tones in the
//! browser — and answers requests through the `resolve*` methods.
//!
//! Crux `Request` handles cannot cross into JavaScript, so the binding keeps
//! them in tables and hands out numeric IDs instead.

use std::collections::HashMap;

use color_hurry_core::{
    time::operation::{ClearTimer, NotifyAfter},
    BleOp, Color, ColorHurry, Effect, Event, ModeRole, Random, Screen, COMPANY_ID, NUM_LEDS,
};
use color_hurry_shell::radio::{build_adv, parse_color_from_adv};
use crux_core::{Core, Request};
use napi::bindgen_prelude::*;
use napi_derive::napi;

/// Domain events the shell may send. Radio input goes through
/// [`Shell::color_received`] instead.
#[napi(string_enum = "camelCase")]
pub enum ShellEvent {
    Boot,
    Skip,
    ActivateColor,
    Reset,
    Pause,
    Resume,
    CallerOnly,
}

impl From<ShellEvent> for Event {
    fn from(event: ShellEvent) -> Self {
        match event {
            ShellEvent::Boot => Event::Boot,
            ShellEvent::Skip => Event::Skip,
            ShellEvent::ActivateColor => Event::ActivateColor,
            ShellEvent::Reset => Event::Reset,
            ShellEvent::Pause => Event::Pause,
            ShellEvent::Resume => Event::Resume,
            ShellEvent::CallerOnly => Event::CallerOnly,
        }
    }
}

#[napi(object)]
pub struct ToneStep {
    pub hz: u32,
    pub ms: u32,
}

#[napi(string_enum = "camelCase")]
pub enum BleKind {
    Off,
    Picker,
    Caller,
    Broadcast,
}

#[napi(object)]
pub struct BleCommand {
    pub kind: BleKind,
    pub channel: Option<u8>,
    /// Color index, when the op carries a color.
    pub color: Option<u8>,
}

/// One effect requested by the core. `request` effects carry an `id` the shell
/// answers with the matching `resolve*` method; the others are notifications.
#[napi(discriminant = "type")]
pub enum ShellEffect {
    /// The view changed: read it with [`Shell::view`] and draw it.
    Render,
    /// Call `resolveTimer(id)` once `ms` milliseconds have passed.
    Timer { id: u32, ms: u32 },
    /// Cancel timer `id` (it must not fire any more), then `resolveClearTimer(id)`.
    ClearTimer { id: u32 },
    /// Answer with `resolveRandom(id, byte)`.
    Random { id: u32 },
    /// Play the steps one after the other.
    Tone { steps: Vec<ToneStep> },
    /// Switch the radio.
    Ble { command: BleCommand },
}

#[napi(object)]
pub struct Rgb {
    pub r: u8,
    pub g: u8,
    pub b: u8,
}

#[napi(string_enum = "camelCase")]
pub enum ScreenKind {
    ModeSelect,
    Picker,
    Caller,
}

#[napi(string_enum = "camelCase")]
pub enum Role {
    Picker,
    Caller,
}

#[napi(object)]
pub struct ModeChoice {
    pub role: Role,
    pub channel: u8,
}

#[napi(object)]
pub struct ViewModel {
    pub screen: ScreenKind,
    pub leds: Vec<Rgb>,
    pub channel: u8,
    pub countdown_step: u8,
    pub countdown_active: bool,
    pub mode_choice: Option<ModeChoice>,
    pub picker_color: Option<u8>,
    pub picker_applied: bool,
}

#[napi(object)]
pub struct DecodedColor {
    pub channel: u8,
    pub color: u8,
}

/// The core plus the requests that wait for an answer from JavaScript.
#[napi]
pub struct Shell {
    core: Core<ColorHurry>,
    timers: HashMap<u32, Request<NotifyAfter>>,
    clears: HashMap<u32, Request<ClearTimer>>,
    randoms: HashMap<u32, Request<Random>>,
    next_random: u32,
}

#[napi]
impl Shell {
    #[napi(constructor)]
    pub fn new() -> Self {
        Self {
            core: Core::new(),
            timers: HashMap::new(),
            clears: HashMap::new(),
            randoms: HashMap::new(),
            next_random: 0,
        }
    }

    #[napi]
    pub fn dispatch(&mut self, event: ShellEvent) -> Vec<ShellEffect> {
        self.process(event.into())
    }

    /// Feed a decoded color advertisement into the core.
    #[napi]
    pub fn color_received(&mut self, channel: u8, color: u8) -> Result<Vec<ShellEffect>> {
        let color = color_from_index(color)?;
        Ok(self.process(Event::ColorReceived { channel, color }))
    }

    #[napi]
    pub fn resolve_timer(&mut self, id: u32) -> Result<Vec<ShellEffect>> {
        let mut request = self
            .timers
            .remove(&id)
            .ok_or_else(|| unknown("timer", id))?;
        let output = request.operation.id;
        Ok(self.resolve(&mut request, output))
    }

    #[napi]
    pub fn resolve_clear_timer(&mut self, id: u32) -> Result<Vec<ShellEffect>> {
        let mut request = self
            .clears
            .remove(&id)
            .ok_or_else(|| unknown("clear", id))?;
        // The shell has cancelled the timer, so its request is never answered.
        self.timers.remove(&id);
        let output = request.operation.id;
        Ok(self.resolve(&mut request, output))
    }

    #[napi]
    pub fn resolve_random(&mut self, id: u32, byte: u8) -> Result<Vec<ShellEffect>> {
        let mut request = self
            .randoms
            .remove(&id)
            .ok_or_else(|| unknown("random", id))?;
        Ok(self.resolve(&mut request, byte))
    }

    #[napi]
    pub fn view(&self) -> ViewModel {
        to_js_view(&self.core.view())
    }
}

impl Default for Shell {
    fn default() -> Self {
        Self::new()
    }
}

impl Shell {
    fn process(&mut self, event: Event) -> Vec<ShellEffect> {
        let effects = self.core.process_event(event);
        self.translate(effects)
    }

    fn resolve<Op: crux_core::capability::Operation>(
        &mut self,
        request: &mut Request<Op>,
        output: Op::Output,
    ) -> Vec<ShellEffect> {
        let effects = self.core.resolve(request, output).unwrap_or_default();
        self.translate(effects)
    }

    /// Park request handles and turn every effect into a JS object.
    fn translate(&mut self, effects: Vec<Effect>) -> Vec<ShellEffect> {
        effects
            .into_iter()
            .map(|effect| match effect {
                Effect::Render(_) => ShellEffect::Render,
                Effect::TimeNotifyAfter(request) => {
                    let id = timer_id(request.operation.id);
                    let duration = std::time::Duration::from(request.operation.duration);
                    let ms = u32::try_from(duration.as_millis()).unwrap_or(u32::MAX);
                    self.timers.insert(id, request);
                    ShellEffect::Timer { id, ms }
                }
                Effect::TimeClear(request) => {
                    let id = timer_id(request.operation.id);
                    self.clears.insert(id, request);
                    ShellEffect::ClearTimer { id }
                }
                Effect::Random(request) => {
                    let id = self.next_random;
                    self.next_random = self.next_random.wrapping_add(1);
                    self.randoms.insert(id, request);
                    ShellEffect::Random { id }
                }
                Effect::PlayTone(request) => ShellEffect::Tone {
                    steps: request
                        .operation
                        .sequence
                        .steps()
                        .iter()
                        .map(|s| ToneStep { hz: s.hz, ms: s.ms })
                        .collect(),
                },
                Effect::Ble(request) => ShellEffect::Ble {
                    command: to_js_ble(request.operation.op),
                },
            })
            .collect()
    }
}

fn timer_id(id: color_hurry_core::time::TimerId) -> u32 {
    // Crux counts timer IDs up from zero; a game never comes near u32::MAX.
    id.0 as u32
}

fn unknown(kind: &str, id: u32) -> Error {
    Error::from_reason(format!("no pending {kind} request with id {id}"))
}

fn color_from_index(index: u8) -> Result<Color> {
    Color::from_index(index)
        .ok_or_else(|| Error::from_reason(format!("invalid color index: {index}")))
}

fn to_js_view(vm: &color_hurry_core::ViewModel) -> ViewModel {
    let screen = match vm.screen {
        Screen::ModeSelect => ScreenKind::ModeSelect,
        Screen::Picker => ScreenKind::Picker,
        Screen::Caller => ScreenKind::Caller,
    };
    ViewModel {
        screen,
        leds: vm
            .leds
            .iter()
            .map(|c| Rgb {
                r: c.r,
                g: c.g,
                b: c.b,
            })
            .collect(),
        channel: vm.channel,
        countdown_step: vm.countdown_step,
        countdown_active: vm.countdown_active,
        mode_choice: vm.mode_choice.map(|c| ModeChoice {
            role: match c.role {
                ModeRole::Picker => Role::Picker,
                ModeRole::Caller => Role::Caller,
            },
            channel: c.channel,
        }),
        picker_color: vm.picker_color.map(|c| c.index()),
        picker_applied: vm.picker_applied,
    }
}

fn to_js_ble(op: BleOp) -> BleCommand {
    let (kind, channel, color) = match op {
        BleOp::Off => (BleKind::Off, None, None),
        BleOp::Picker { channel } => (BleKind::Picker, Some(channel), None),
        BleOp::Caller { channel, color } => (BleKind::Caller, Some(channel), Some(color.index())),
        BleOp::Broadcast { color } => (BleKind::Broadcast, None, color.map(|c| c.index())),
    };
    BleCommand {
        kind,
        channel,
        color,
    }
}

/// Decode Color Hurry manufacturer data: `[company_lo, company_hi, payload…]`.
#[napi]
pub fn decode_manufacturer_data(data: Buffer) -> Option<DecodedColor> {
    if data.len() < 2 || u16::from_le_bytes([data[0], data[1]]) != COMPANY_ID {
        return None;
    }
    let (channel, color) = color_hurry_core::decode_color(&data[2..])?;
    Some(DecodedColor {
        channel,
        color: color.index(),
    })
}

/// Parse a full advertising PDU (AD structures) for a Color Hurry color.
#[napi]
pub fn decode_advertisement(data: Buffer) -> Option<DecodedColor> {
    let (channel, color) = parse_color_from_adv(&data)?;
    Some(DecodedColor {
        channel,
        color: color.index(),
    })
}

/// Build legacy advertising bytes (flags, short name, manufacturer payload).
#[napi]
pub fn encode_advertisement(channel: u8, color: u8) -> Result<Buffer> {
    let color = color_from_index(color)?;
    let (buf, len) = build_adv(channel, color)
        .ok_or_else(|| Error::from_reason(format!("invalid channel: {channel}")))?;
    Ok(Buffer::from(&buf[..len]))
}

/// Adafruit company ID used in Color Hurry manufacturer data.
#[napi]
pub fn company_id() -> u16 {
    COMPANY_ID
}

/// Number of LEDs on the ring.
#[napi]
pub fn num_leds() -> u32 {
    NUM_LEDS as u32
}
