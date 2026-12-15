//! Parameterized TFT bar family program (M2 baseline).
//!
//! One geometry program covers the three `tft_bar` subtypes
//! (boomerang / symmetric pincer / curved sweep) driven by catalog spec
//! fields plus, when available, the v6 `measurements.json` of the model.
//! Layout fractions are shared family defaults; BMW's bespoke measured
//! program (`race_bar`) remains the reference implementation and is not
//! replaced by this baseline path.

use motocross_render::draw_list::{Cap, DrawList, FontFamily, Rect, TextAlign, TextStyle};
use motocross_render::Srgba8;
use serde_json::Value;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BarKind {
    Boomerang,
    Pincer,
    Curved,
}

#[derive(Debug, Clone)]
pub struct BarParams {
    pub reference_width: u32,
    pub reference_height: u32,
    pub kind: BarKind,
    pub max_rpm: f32,
    pub redline_rpm: f32,
    pub label_step_rpm: f32,
    pub bg: Srgba8,
    pub band_dim: Srgba8,
    pub band_lit: Srgba8,
    pub band_red: Srgba8,
    pub text: Srgba8,
    pub accent: Srgba8,
    pub shift_leds: bool,
    pub mode_label: String,
}

#[derive(Debug, Clone)]
pub struct BarTelemetry {
    pub speed_kmh: u16,
    pub gear: String,
    /// RPM as a fraction of `max_rpm` (audit parity: 0.62 of redline).
    pub rpm_ratio: f32,
    pub trip_km: f32,
    pub clock: String,
    pub mode: String,
}

impl Default for BarTelemetry {
    fn default() -> Self {
        Self {
            speed_kmh: 87,
            gear: "3".to_owned(),
            rpm_ratio: 0.62,
            trip_km: 148.4,
            clock: "19:59".to_owned(),
            mode: "ROAD".to_owned(),
        }
    }
}

fn rgb(r: u8, g: u8, b: u8) -> Srgba8 {
    Srgba8::rgb(r, g, b)
}

fn parse_hex(value: Option<&Value>) -> Option<Srgba8> {
    let s = value?.as_str()?;
    let s = s.trim_start_matches('#');
    if s.len() == 6 {
        let r = u8::from_str_radix(&s[0..2], 16).ok()?;
        let g = u8::from_str_radix(&s[2..4], 16).ok()?;
        let b = u8::from_str_radix(&s[4..6], 16).ok()?;
        Some(rgb(r, g, b))
    } else {
        None
    }
}

fn argb_to_rgb(value: Option<&Value>) -> Option<Srgba8> {
    let n = value?.as_u64()?;
    Some(rgb(
        ((n >> 16) & 0xFF) as u8,
        ((n >> 8) & 0xFF) as u8,
        (n & 0xFF) as u8,
    ))
}

fn mix(a: Srgba8, b: Srgba8, t: f32) -> Srgba8 {
    let m = |x: u8, y: u8| -> u8 { ((1.0 - t) * f32::from(x) + t * f32::from(y)).round() as u8 };
    rgb(m(a.r, b.r), m(a.g, b.g), m(a.b, b.b))
}

/// Builds family parameters from a catalog entry (and optional v6
/// measurements document). Night palette is used so baseline renders
/// match the dark audit captures.
pub fn from_spec_json(entry: &Value, measurements: Option<&Value>) -> BarParams {
    let spec = entry.get("spec").cloned().unwrap_or(Value::Null);
    let get = |k: &str| spec.get(k);

    let kind = match get("geometryType").and_then(Value::as_str) {
        Some("SYMMETRIC_PINCER_BAR_TFT") => BarKind::Pincer,
        Some("CURVED_SWEEP_BAR_TFT") => BarKind::Curved,
        _ => BarKind::Boomerang,
    };
    let max_rpm = get("gaugeMaxRpm").and_then(Value::as_f64).unwrap_or(12_000.0) as f32;
    let redline_rpm = get("gaugeRedlineRpm")
        .and_then(Value::as_f64)
        .unwrap_or(f64::from(max_rpm) * 0.85) as f32;

    let measured_step = measurements
        .and_then(|m| m.pointer("/ticks/labelStepRpm"))
        .and_then(Value::as_f64);
    let label_step_rpm = measured_step.map_or_else(
        || {
            if max_rpm >= 14_000.0 {
                2_000.0
            } else {
                1_000.0
            }
        },
        |v| v as f32,
    );

    let (reference_width, reference_height) = measurements
        .and_then(|m| m.get("referenceResolution"))
        .and_then(Value::as_array)
        .and_then(|a| {
            Some((
                a.first()?.as_u64()? as u32,
                a.get(1)?.as_u64()? as u32,
            ))
        })
        .unwrap_or((800, 480));

    let bg = parse_hex(get("nightBgColorHex")).unwrap_or(rgb(10, 12, 16));
    let primary = parse_hex(get("nightPrimaryColorHex")).unwrap_or(rgb(230, 238, 244));
    let accent = parse_hex(get("accentBrandColorHex")).unwrap_or(primary);
    let band_lit = primary;
    let band_dim = mix(bg, primary, 0.16);
    let band_red = parse_hex(get("stage1ShiftColorHex"))
        .filter(|c| c.r > c.g + 40 && c.r > c.b + 40)
        .unwrap_or(rgb(238, 78, 58));
    let text = argb_to_rgb(measurements.and_then(|m| m.pointer("/ticks/labelColorNight")))
        .unwrap_or(primary);
    let shift_leds = get("shiftLedPattern")
        .and_then(Value::as_str)
        .map(|s| s != "NONE_INTERNAL_ONLY" && !s.is_empty())
        .unwrap_or(false);
    let mode_label = get("availableSubModes")
        .and_then(Value::as_array)
        .and_then(|a| a.first())
        .and_then(Value::as_str)
        .unwrap_or("ROAD")
        .to_owned();

    BarParams {
        reference_width,
        reference_height,
        kind,
        max_rpm,
        redline_rpm,
        label_step_rpm,
        bg,
        band_dim,
        band_lit,
        band_red,
        text,
        accent,
        shift_leds,
        mode_label,
    }
}

const SEGMENTS: usize = 24;

fn band_edges(kind: BarKind, t: f32, _w: f32, y0: f32, y1: f32) -> (f32, f32) {
    let mid = 0.5 * (y0 + y1);
    let half = 0.5 * (y1 - y0);
    match kind {
        BarKind::Boomerang => {
            let shear = (t - 0.5) * 0.05 * y1.max(1.0) * 0.12;
            (y0 + shear, y1 + shear)
        }
        BarKind::Pincer => {
            let s = 0.35 + 0.65 * (2.0 * t - 1.0).abs();
            (mid - half * s, mid + half * s)
        }
        BarKind::Curved => {
            let bow = (std::f32::consts::PI * t).sin() * 0.06 * (y1 - y0).abs();
            (y0 - bow, y1 - bow)
        }
    }
}

fn label_text(rpm: f32) -> String {
    let k = rpm / 1000.0;
    if (k - k.round()).abs() < 0.01 {
        format!("{}", k.round() as i64)
    } else {
        format!("{k:.1}")
    }
}

#[allow(clippy::too_many_arguments)]
fn label(
    list: &mut DrawList,
    x: f32,
    y_center: f32,
    max_width: f32,
    value: &str,
    family: FontFamily,
    size: f32,
    color: Srgba8,
    align: TextAlign,
) {
    let style = TextStyle::new(family, size, color)
        .with_line_height(size * 1.12)
        .with_align(align);
    list.text((x, y_center - size * 0.62), max_width, value, style);
}

/// Builds the TFT bar scene at the parameter reference resolution.
pub fn build_bar(params: &BarParams, telemetry: &BarTelemetry) -> DrawList {
    let mut list = DrawList::new();
    let w = params.reference_width as f32;
    let h = params.reference_height as f32;

    list.rect(Rect::new(0.0, 0.0, w, h), params.bg);

    // Mode (top-left), clock (top-right), trip under mode.
    label(
        &mut list,
        0.07 * w,
        0.10 * h,
        0.3 * w,
        &telemetry.mode,
        FontFamily::BarlowSemiBold,
        0.045 * h,
        params.accent,
        TextAlign::Left,
    );
    label(
        &mut list,
        0.93 * w,
        0.10 * h,
        0.2 * w,
        &telemetry.clock,
        FontFamily::BarlowSemiBold,
        0.04 * h,
        params.text,
        TextAlign::Right,
    );
    label(
        &mut list,
        0.07 * w,
        0.165 * h,
        0.3 * w,
        &format!("TRIP {:.1}", telemetry.trip_km),
        FontFamily::BarlowMedium,
        0.035 * h,
        params.text,
        TextAlign::Left,
    );

    // Shift LEDs (top-right row under the clock).
    if params.shift_leds {
        let led_w = 0.022 * w;
        let led_h = 0.028 * h;
        let gap = 0.008 * w;
        let lit = (telemetry.rpm_ratio * 5.0).round() as usize;
        let colors = [
            rgb(80, 220, 120),
            rgb(80, 220, 120),
            rgb(255, 180, 60),
            rgb(255, 180, 60),
            rgb(255, 60, 50),
        ];
        for (i, &led_color) in colors.iter().enumerate() {
            let x = 0.93 * w - (5 - i) as f32 * (led_w + gap);
            let color = if i < lit { led_color } else { params.band_dim };
            list.rect(Rect::new(x, 0.135 * h, led_w, led_h), color);
        }
    }

    // RPM band: segmented lit/dim track with redline zone.
    let bx0 = 0.07 * w;
    let bx1 = 0.93 * w;
    let by0 = 0.36 * h;
    let by1 = 0.44 * h;
    let redline_frac = (params.redline_rpm / params.max_rpm.max(1.0)).clamp(0.0, 1.0);
    for i in 0..SEGMENTS {
        let t0 = i as f32 / SEGMENTS as f32;
        let t1 = (i + 1) as f32 / SEGMENTS as f32;
        let (ty0, byy0) = band_edges(params.kind, t0, w, by0, by1);
        let (ty1, byy1) = band_edges(params.kind, t1, w, by0, by1);
        let x0 = bx0 + (bx1 - bx0) * t0;
        let x1 = bx0 + (bx1 - bx0) * t1;
        let tmid = 0.5 * (t0 + t1);
        let color = if tmid >= redline_frac {
            params.band_red
        } else if tmid < telemetry.rpm_ratio {
            params.band_lit
        } else {
            params.band_dim
        };
        list.polygon(
            vec![(x0, ty0), (x1, ty1), (x1, byy1), (x0, byy0)],
            Some(color),
            None,
            color,
        );
    }

    // Major ticks + scale numbers above the band.
    let mut rpm = params.label_step_rpm;
    while rpm < params.max_rpm {
        let frac = rpm / params.max_rpm;
        let x = bx0 + (bx1 - bx0) * frac;
        let (ty, _by) = band_edges(params.kind, frac, w, by0, by1);
        let tick_w = 0.006 * w;
        list.rect(
            Rect::new(x - tick_w * 0.5, ty + 0.01 * h, tick_w, 0.025 * h),
            params.text,
        );
        let color = if rpm >= params.redline_rpm {
            params.band_red
        } else {
            params.text
        };
        label(
            &mut list,
            x,
            0.30 * h,
            0.12 * w,
            &label_text(rpm),
            FontFamily::BarlowBoldItalic,
            0.075 * h,
            color,
            TextAlign::Center,
        );
        rpm += params.label_step_rpm;
    }

    // Speed digits (centre) + unit, gear (right).
    label(
        &mut list,
        0.5 * w,
        0.66 * h,
        0.4 * w,
        &telemetry.speed_kmh.to_string(),
        FontFamily::BarlowBoldItalic,
        0.20 * h,
        params.text,
        TextAlign::Center,
    );
    label(
        &mut list,
        0.66 * w,
        0.66 * h,
        0.12 * w,
        "km/h",
        FontFamily::BarlowMedium,
        0.045 * h,
        params.text,
        TextAlign::Left,
    );
    label(
        &mut list,
        0.88 * w,
        0.66 * h,
        0.16 * w,
        &telemetry.gear,
        FontFamily::BarlowBold,
        0.14 * h,
        params.accent,
        TextAlign::Center,
    );

    // Bottom hairline.
    list.line(
        (0.07 * w, 0.92 * h),
        (0.93 * w, 0.92 * h),
        2.0,
        params.band_dim,
        Cap::Butt,
    );

    list
}
