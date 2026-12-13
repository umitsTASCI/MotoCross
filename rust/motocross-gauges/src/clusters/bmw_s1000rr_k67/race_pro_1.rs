//! BMW S1000RR K67 RACE PRO 1 round-analogue cluster.
//!
//! Geometry is measured from the OEM 1600x900 cockpit photo
//! `bmw-s1000rr-race-pro-one.jpg` (SHA-256 `dab504ef...2871`).
//!
//! The photo is angled, so the plane is rectified with the homography that maps
//! the printed BRAKE box (a true axis-aligned UI rectangle) to `275x120`:
//! photo `(1077,319) (1288,262) (1311,353) (1099,411)` -> `(0,0) (275,0)
//! (275,120) (0,120)`. In that frame the tach ring is circular (white-rail
//! circle fit `R = 336 px`, horizontal vs vertical radius within 2 %), so the
//! frame is metric and every position below is a measured H coordinate.
//!
//! The scene is the H rectangle `x = -1010..330`, `y = -220..500` at
//! [`REFERENCE_WIDTH`] x [`REFERENCE_HEIGHT`]; the mapping is
//! `scene = H + (1010, 220)`. The same rectangle's four corners are the
//! `reference.json` quad, so the fidelity harness compares the identical
//! content region. The scene is authored here at native size and resampled
//! once, with a Lanczos-3 kernel, to the 2400x1080 delivery frame. Nothing is
//! cropped.

use motocross_render::draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Rect, Stroke, TextAlign, TextStyle,
};
use motocross_render::Srgba8;
use serde::{Deserialize, Serialize};

/// Rectified reference width in pixels.
pub const REFERENCE_WIDTH: u32 = 1340;
/// Rectified reference height in pixels.
pub const REFERENCE_HEIGHT: u32 = 720;
/// Catalog id this cluster belongs to.
pub const CLUSTER_ID: &str = "bmw_s1000rr_k67";
/// Sub-mode this builder renders.
pub const SUBMODE: &str = "race_pro_1";

/// Dial centre in the rectified reference frame.
const DIAL_X: f32 = 664.0;
/// Dial centre in the rectified reference frame.
const DIAL_Y: f32 = 562.0;
/// White tach rail radius (circle fit through the measured rail).
const RAIL_R: f32 = 336.0;
/// Red band inner radius (measured 341..347 deg-dependent; mean 345).
const BAND_INNER: f32 = 345.0;
/// Red band outer radius.
const BAND_OUTER: f32 = 384.0;
/// Tick ring inner radius for a normal tick.
const TICK_INNER: f32 = 305.0;
/// Tick ring inner radius for a major tick.
const TICK_MAJOR_INNER: f32 = 294.0;

const WHITE: Srgba8 = Srgba8::rgb(242, 247, 250);
const WHITE_SOFT: Srgba8 = Srgba8::rgb(200, 218, 228);
const CYAN: Srgba8 = Srgba8::rgb(64, 198, 228);
const CYAN_SOFT: Srgba8 = Srgba8::rgb(114, 186, 214);
const CYAN_DIM: Srgba8 = Srgba8::rgb(40, 118, 146);
const RED: Srgba8 = Srgba8::rgb(232, 64, 70);
const GREEN: Srgba8 = Srgba8::rgb(74, 224, 108);
const GREY: Srgba8 = Srgba8::rgb(112, 128, 138);
const BG_DARK: Srgba8 = Srgba8::rgb(7, 16, 26);
const BG_HOLE: Srgba8 = Srgba8::rgb(7, 20, 32);
const PANEL_FILL: Srgba8 = Srgba8::new(20, 34, 52, 232);

const fn rgb(r: u8, g: u8, b: u8) -> Srgba8 {
    Srgba8::rgb(r, g, b)
}

const fn rgba(r: u8, g: u8, b: u8, a: u8) -> Srgba8 {
    Srgba8::new(r, g, b, a)
}

/// The frame the OEM photo shows: stationary, neutral, engine off.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RaceProTelemetry {
    /// Road speed in km/h.
    pub speed_kmh: u16,
    /// Selected gear, `N` when neutral.
    pub gear: String,
    /// Engine speed in rpm; drives the analogue needle.
    pub rpm: u16,
    /// Trip distance in km.
    pub trip_km: f32,
    /// Trip label, `TRIP`, `LAP` or `RANGE`.
    pub trip_label: String,
    /// Wall clock, `HH:MM`.
    pub clock: String,
    /// Dynamic traction control level, `-2` in the OEM frame.
    pub dtc_level: String,
    /// Brake pressure scale, 0..=3 lit segments.
    pub brake_level: u8,
    /// Lap counter.
    pub lap: u8,
    /// Current lean angle in degrees.
    pub lean_deg: i16,
    /// Maximum lean angle in degrees.
    pub lean_max_deg: i16,
}

impl Default for RaceProTelemetry {
    fn default() -> Self {
        Self {
            speed_kmh: 0,
            gear: "N".to_owned(),
            rpm: 0,
            trip_km: 5.5,
            trip_label: "TRIP".to_owned(),
            clock: "10:30".to_owned(),
            dtc_level: "-2".to_owned(),
            brake_level: 2,
            lap: 1,
            lean_deg: 0,
            lean_max_deg: 0,
        }
    }
}

/// Flat fixture document, validated by [`load_fixture`].
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RaceProFixture {
    /// Catalog id.
    #[serde(default = "default_cluster_id")]
    pub id: String,
    /// Sub-mode name.
    #[serde(default = "default_submode")]
    pub submode: String,
    /// Telemetry for the frame.
    #[serde(flatten)]
    pub telemetry: RaceProTelemetry,
}

fn default_cluster_id() -> String {
    CLUSTER_ID.to_owned()
}

fn default_submode() -> String {
    SUBMODE.to_owned()
}

impl Default for RaceProFixture {
    fn default() -> Self {
        Self {
            id: CLUSTER_ID.to_owned(),
            submode: SUBMODE.to_owned(),
            telemetry: RaceProTelemetry::default(),
        }
    }
}

/// Loads and validates a RACE PRO 1 fixture.
pub fn load_fixture(path: &std::path::Path) -> Result<RaceProFixture, String> {
    let text = std::fs::read_to_string(path)
        .map_err(|error| format!("read {}: {error}", path.display()))?;
    let fixture: RaceProFixture = serde_json::from_str(&text)
        .map_err(|error| format!("parse {}: {error}", path.display()))?;
    if fixture.id != CLUSTER_ID {
        return Err(format!(
            "fixture id {:?} does not match {CLUSTER_ID}",
            fixture.id
        ));
    }
    if fixture.submode != SUBMODE {
        return Err(format!(
            "fixture submode {:?} does not match {SUBMODE}",
            fixture.submode
        ));
    }
    Ok(fixture)
}

/// Measured tach scale: `(rpm, angle_deg)` tick label centres.
///
/// The low end is compressed (0 -> 4 k spans 22 deg) and the 8..15 k sweep is
/// close to linear at 24.5 deg per 1 k. Angles are measured from the H-warp
/// connected components.
const TACH_SCALE: [(f32, f32); 9] = [
    (0.0, 169.7),
    (4_000.0, 191.9),
    (8_000.0, 216.7),
    (9_000.0, 240.7),
    (10_000.0, 268.1),
    (11_000.0, 294.7),
    (12_000.0, 318.3),
    (13_000.0, 343.9),
    (15_000.0, 368.2),
];

/// Label glyphs drawn on the ring: `(angle_deg, radius, text, red, size)`.
///
/// Every stop below 0/4 is a measured glyph centre in the rectified scene; the
/// low-end radii vary because the photographed screen is slightly curved.
const TACH_LABELS: [(f32, f32, &str, bool, f32); 8] = [
    (191.8, 268.7, "4", false, 54.0),
    (216.6, 265.2, "8", false, 49.0),
    (240.7, 265.5, "9", false, 49.0),
    (266.8, 265.4, "10", false, 49.0),
    (294.8, 262.2, "11", false, 49.0),
    (318.3, 257.1, "12", false, 49.0),
    (343.9, 263.8, "13", false, 52.0),
    (368.3, 265.3, "15", true, 52.0),
];

/// The angle of the analogue needle for `rpm`, interpolated through the
/// measured scale stops.
pub fn needle_angle(rpm: u16) -> f32 {
    let rpm = rpm as f32;
    if rpm <= TACH_SCALE[0].0 {
        return TACH_SCALE[0].1;
    }
    for pair in TACH_SCALE.windows(2) {
        let (r0, a0) = pair[0];
        let (r1, a1) = pair[1];
        if rpm <= r1 {
            let t = (rpm - r0) / (r1 - r0);
            return a0 + (a1 - a0) * t;
        }
    }
    TACH_SCALE[TACH_SCALE.len() - 1].1
}

/// Builds the RACE PRO 1 scene at [`REFERENCE_WIDTH`] x [`REFERENCE_HEIGHT`].
pub fn build_race_pro_1(telemetry: &RaceProTelemetry) -> DrawList {
    let mut list = DrawList::new();
    background(&mut list);
    tachometer(&mut list, telemetry);
    top_bar(&mut list, telemetry);
    lean_panel(&mut list, telemetry);
    dtc_column(&mut list, telemetry);
    brake_panel(&mut list, telemetry);
    clock(&mut list, telemetry);
    list
}

// ---------------------------------------------------------------------------
// Background
// ---------------------------------------------------------------------------

fn background(list: &mut DrawList) {
    list.rect(
        Rect::new(0.0, 0.0, REFERENCE_WIDTH as f32, REFERENCE_HEIGHT as f32),
        BG_DARK,
    );

    // The OEM screen is a blue pool centred on the tach, going almost black at
    // the top-left shoulder and the bottom corners.
    list.radial_gradient(
        (DIAL_X, DIAL_Y - 182.0),
        580.0,
        vec![
            GradientStop::new(0.00, rgba(26, 58, 96, 255)),
            GradientStop::new(0.30, rgba(18, 40, 68, 245)),
            GradientStop::new(0.55, rgba(12, 32, 50, 210)),
            GradientStop::new(0.78, rgba(6, 16, 28, 140)),
            GradientStop::new(1.00, rgba(3, 8, 14, 0)),
        ],
    );

    // Brighter high-centre wash behind the 9/10/11 labels.
    list.radial_gradient(
        (DIAL_X, DIAL_Y - 220.0),
        330.0,
        vec![
            GradientStop::new(0.00, rgba(50, 120, 170, 30)),
            GradientStop::new(0.60, rgba(26, 74, 106, 15)),
            GradientStop::new(1.00, rgba(10, 26, 40, 0)),
        ],
    );

    // Top bar and left DTC shoulder are darker than the dial.
    list.linear_gradient(
        Rect::new(0.0, 0.0, REFERENCE_WIDTH as f32, 220.0),
        (0.0, 0.0),
        (0.0, 220.0),
        vec![
            GradientStop::new(0.0, rgba(2, 7, 12, 160)),
            GradientStop::new(1.0, rgba(2, 7, 12, 0)),
        ],
    );
    list.linear_gradient(
        Rect::new(0.0, 0.0, 430.0, REFERENCE_HEIGHT as f32),
        (0.0, 0.0),
        (430.0, 0.0),
        vec![
            GradientStop::new(0.0, rgba(2, 7, 12, 130)),
            GradientStop::new(1.0, rgba(2, 7, 12, 0)),
        ],
    );

    // Corner vignette.
    list.radial_gradient(
        (DIAL_X, DIAL_Y - 120.0),
        1080.0,
        vec![
            GradientStop::new(0.00, rgba(0, 0, 0, 0)),
            GradientStop::new(0.62, rgba(0, 0, 0, 0)),
            GradientStop::new(1.00, rgba(0, 0, 0, 120)),
        ],
    );
}

// ---------------------------------------------------------------------------
// Top bar
// ---------------------------------------------------------------------------

fn top_bar(list: &mut DrawList, t: &RaceProTelemetry) {
    // Cyan divider under the speed row.
    list.rect(Rect::new(0.0, 164.0, REFERENCE_WIDTH as f32, 1.8), CYAN_DIM);
    list.rect(
        Rect::new(0.0, 165.8, REFERENCE_WIDTH as f32, 0.7),
        rgba(120, 210, 240, 80),
    );

    // Speed: the OEM zero is a rounded-rect ring, not an oval glyph.
    if t.speed_kmh == 0 {
        list.rounded_rect(
            Rect::new(272.0, 48.0, 109.0, 114.0),
            24.0,
            Some(WHITE),
            None,
            WHITE,
        );
        list.rounded_rect(
            Rect::new(299.0, 74.0, 55.0, 62.0),
            14.0,
            Some(BG_HOLE),
            None,
            BG_HOLE,
        );
    } else {
        label(
            list,
            262.0,
            44.0,
            130.0,
            &t.speed_kmh.to_string(),
            FontFamily::BarlowCondensedBold,
            112.0,
            WHITE,
            TextAlign::Center,
            true,
        );
    }
    label(
        list,
        395.0,
        128.0,
        100.0,
        "km/h",
        FontFamily::BarlowMedium,
        40.0,
        WHITE_SOFT,
        TextAlign::Left,
        false,
    );

    // DTC level badge.
    list.rounded_rect(
        Rect::new(490.0, 43.0, 129.0, 112.0),
        7.0,
        Some(PANEL_FILL),
        Some(Stroke::new(2.4)),
        CYAN,
    );
    label(
        list,
        508.0,
        46.0,
        60.0,
        "DTC",
        FontFamily::BarlowSemiBold,
        30.0,
        WHITE,
        TextAlign::Left,
        false,
    );
    label(
        list,
        495.0,
        50.0,
        130.0,
        &t.dtc_level,
        FontFamily::BarlowBold,
        120.0,
        CYAN,
        TextAlign::Left,
        false,
    );

    // Trip and mode.
    label(
        list,
        705.0,
        58.0,
        100.0,
        &t.trip_label,
        FontFamily::BarlowBold,
        48.0,
        WHITE,
        TextAlign::Left,
        false,
    );
    list.rounded_rect(
        Rect::new(801.0, 40.0, 29.0, 30.0),
        5.0,
        Some(WHITE),
        None,
        WHITE,
    );
    label(
        list,
        801.0,
        44.0,
        29.0,
        "1",
        FontFamily::BarlowMedium,
        26.0,
        rgb(16, 36, 56),
        TextAlign::Center,
        false,
    );
    label(
        list,
        770.0,
        98.0,
        400.0,
        "RACE PRO 1",
        FontFamily::BarlowSemiBold,
        58.0,
        CYAN,
        TextAlign::Left,
        true,
    );

    // Trip distance and gear.
    label(
        list,
        983.0,
        42.0,
        90.0,
        &format!("{:.1}", t.trip_km),
        FontFamily::BarlowBold,
        54.0,
        WHITE,
        TextAlign::Left,
        false,
    );
    label(
        list,
        1068.0,
        51.0,
        70.0,
        "km",
        FontFamily::BarlowMedium,
        42.0,
        WHITE_SOFT,
        TextAlign::Left,
        false,
    );
    label(
        list,
        1183.0,
        28.0,
        90.0,
        &t.gear,
        FontFamily::BarlowBold,
        120.0,
        GREEN,
        TextAlign::Center,
        true,
    );
}

// ---------------------------------------------------------------------------
// Left DTC column
// ---------------------------------------------------------------------------

fn dtc_column(list: &mut DrawList, _t: &RaceProTelemetry) {
    list.rounded_rect(
        Rect::new(23.0, 245.0, 282.0, 90.0),
        8.0,
        Some(PANEL_FILL),
        Some(Stroke::new(2.2)),
        CYAN,
    );
    label(
        list,
        103.0,
        264.0,
        120.0,
        "DTC",
        FontFamily::BarlowBold,
        62.0,
        WHITE,
        TextAlign::Center,
        false,
    );

    // Segmented DTC bar; the OEM frame shows the 10-40 % scale. Rows are
    // measured at top 352, period 19.2, height 15.5, two columns with a gap.
    for i in 0..10 {
        let y = 352.0 + i as f32 * 19.2;
        let color = rgb(52, 66, 76);
        list.rect(Rect::new(120.0, y, 56.0, 15.5), color);
        list.rect(Rect::new(184.0, y, 96.0, 15.5), color);
    }
    for (i, value) in ["10", "20", "30", "40", "%"].iter().enumerate() {
        label(
            list,
            66.0,
            359.0 + i as f32 * 38.0,
            44.0,
            value,
            FontFamily::BarlowMedium,
            33.0,
            WHITE_SOFT,
            TextAlign::Right,
            false,
        );
    }
}

// ---------------------------------------------------------------------------
// Tachometer
// ---------------------------------------------------------------------------

fn tachometer(list: &mut DrawList, t: &RaceProTelemetry) {
    let center = (DIAL_X, DIAL_Y);

    // Red band: measured sweep 197..346 deg, inner/outer rails 350/384.
    let band_width = BAND_OUTER - BAND_INNER;
    let band_radius = (BAND_INNER + BAND_OUTER) * 0.5;
    list.arc(
        center,
        band_radius,
        197.0,
        149.0,
        band_width,
        rgb(190, 48, 58),
        Cap::Butt,
    );
    let mut hatch: f32 = 199.0;
    while hatch <= 344.0 {
        let rad = hatch.to_radians();
        list.line(
            (
                DIAL_X + (BAND_INNER + 1.0) * rad.cos(),
                DIAL_Y + (BAND_INNER + 1.0) * rad.sin(),
            ),
            (
                DIAL_X + (BAND_OUTER - 1.0) * rad.cos(),
                DIAL_Y + (BAND_OUTER - 1.0) * rad.sin(),
            ),
            1.3,
            rgba(112, 16, 26, 110),
            Cap::Butt,
        );
        hatch += 2.5;
    }
    list.arc(
        center,
        BAND_OUTER - 1.2,
        197.0,
        149.0,
        1.8,
        rgba(255, 128, 136, 130),
        Cap::Butt,
    );

    // White rail, an arc because the dial is open below the 0..15 stops.
    list.arc(center, RAIL_R, 169.7, 198.5, 4.0, WHITE, Cap::Butt);

    // Fine ticks every 5 deg, longer at the labelled stops.
    let mut tick: f32 = 170.0;
    while tick < 368.5 {
        let rad = tick.to_radians();
        let major = TACH_LABELS
            .iter()
            .any(|(angle, ..)| (tick - angle).abs() < 2.5 || (tick - (angle - 360.0)).abs() < 2.5);
        let inner = if major { TICK_MAJOR_INNER } else { TICK_INNER };
        list.line(
            (DIAL_X + inner * rad.cos(), DIAL_Y + inner * rad.sin()),
            (
                DIAL_X + (RAIL_R - 3.0) * rad.cos(),
                DIAL_Y + (RAIL_R - 3.0) * rad.sin(),
            ),
            if major { 3.4 } else { 2.0 },
            if major { WHITE } else { WHITE_SOFT },
            Cap::Butt,
        );
        tick += 5.0;
    }

    // The OEM photo shows no needle at 0 rpm; the black zero-stop flag covers
    // the rest position. Draw the needle and hub only while the engine turns.
    if t.rpm > 0 {
        let needle = needle_angle(t.rpm);
        let rad = needle.to_radians();
        let tip = (DIAL_X + 250.0 * rad.cos(), DIAL_Y + 250.0 * rad.sin());
        let left = (needle + 90.0).to_radians();
        let right = (needle - 90.0).to_radians();
        let base = 10.0;
        list.polygon(
            vec![
                (DIAL_X + base * left.cos(), DIAL_Y + base * left.sin()),
                tip,
                (DIAL_X + base * right.cos(), DIAL_Y + base * right.sin()),
            ],
            Some(rgb(236, 246, 250)),
            None,
            rgb(236, 246, 250),
        );

        // Hub, mostly hidden by the lean panel like the OEM.
        list.circle(
            center,
            7.0,
            Some(rgb(10, 24, 38)),
            Some(Stroke::new(1.2)),
            rgba(150, 180, 195, 90),
        );
    }

    // Measured tach numbers on the glyph ring.
    for (angle, radius, text, red, size) in TACH_LABELS {
        let rad = angle.to_radians();
        let cx = DIAL_X + radius * rad.cos();
        let cy = DIAL_Y + radius * rad.sin();
        label(
            list,
            cx - 70.0,
            cy - size * 0.42,
            140.0,
            text,
            FontFamily::BarlowBold,
            size,
            if red { RED } else { WHITE },
            TextAlign::Center,
            true,
        );
    }

    // The OEM zero stop is a large rounded-rect ring with a tall, narrow hole.
    list.rounded_rect(
        Rect::new(387.0, 581.0, 58.0, 54.0),
        13.0,
        Some(WHITE),
        None,
        WHITE,
    );
    list.rounded_rect(
        Rect::new(406.0, 593.0, 22.0, 29.0),
        7.0,
        Some(rgb(10, 25, 40)),
        None,
        rgb(10, 25, 40),
    );

    // Zero-stop flag: a horizontal white bar over a cyan hatch ladder.
    list.rounded_rect(
        Rect::new(284.0, 575.0, 84.0, 15.0),
        5.0,
        Some(WHITE),
        None,
        WHITE,
    );
    for i in 0..9 {
        let y = 591.0 + i as f32 * 6.3;
        list.rect(Rect::new(290.0 + i as f32 * 0.6, y, 50.0, 4.0), CYAN);
    }
}

// ---------------------------------------------------------------------------
// Lean panel
// ---------------------------------------------------------------------------

fn lean_panel(list: &mut DrawList, t: &RaceProTelemetry) {
    let center = (DIAL_X, DIAL_Y);

    list.arc(center, 100.0, 190.0, 160.0, 10.0, GREY, Cap::Butt);
    list.arc(
        center,
        100.0,
        190.0,
        160.0,
        2.2,
        rgba(206, 224, 234, 70),
        Cap::Butt,
    );

    label(
        list,
        614.0,
        499.0,
        120.0,
        &format!("{:02}°", t.lean_deg.unsigned_abs()),
        FontFamily::BarlowSemiBold,
        60.0,
        WHITE,
        TextAlign::Center,
        false,
    );
    label(
        list,
        525.0,
        549.0,
        300.0,
        &format!(
            "{:02}° MAX {:02}°",
            t.lean_deg.unsigned_abs(),
            t.lean_max_deg.unsigned_abs()
        ),
        FontFamily::BarlowMedium,
        48.0,
        CYAN_SOFT,
        TextAlign::Center,
        false,
    );
    list.line((546.0, 601.0), (805.0, 601.0), 3.4, CYAN, Cap::Round);
    label(
        list,
        578.5,
        610.0,
        180.0,
        "RPM x 1000",
        FontFamily::BarlowMedium,
        30.0,
        rgb(150, 164, 172),
        TextAlign::Center,
        false,
    );
}

// ---------------------------------------------------------------------------
// Brake panel
// ---------------------------------------------------------------------------

fn brake_panel(list: &mut DrawList, t: &RaceProTelemetry) {
    list.rounded_rect(
        Rect::new(1005.0, 212.0, 275.0, 91.0),
        8.0,
        Some(PANEL_FILL),
        Some(Stroke::new(2.4)),
        CYAN,
    );
    label(
        list,
        1043.0,
        228.0,
        200.0,
        "BRAKE",
        FontFamily::BarlowSemiBold,
        60.0,
        WHITE,
        TextAlign::Center,
        true,
    );

    // Brake deceleration scale: a segmented ladder left of the m/s2 numbers.
    // Measured rows: top 315, period 15.5, height 12; the lit rows are a
    // subdued blue, matching the photographed panel.
    let level = t.brake_level.min(3) as i32;
    let rows = 14;
    for i in 0..rows {
        let y = 315.0 + i as f32 * 15.5;
        let lit = i >= rows - level * 2 - 1;
        let color = if lit {
            rgb(56, 94, 132)
        } else {
            rgb(56, 74, 90)
        };
        list.rect(Rect::new(1035.0, y, 128.0, 12.0), color);
        list.rect(Rect::new(1167.0, y, 18.0, 12.0), color);
    }
    for (i, value) in ["12", "8", "4"].iter().enumerate() {
        label(
            list,
            1193.0,
            320.0 + i as f32 * 63.0,
            40.0,
            value,
            FontFamily::BarlowMedium,
            26.0,
            WHITE_SOFT,
            TextAlign::Left,
            false,
        );
    }
    label(
        list,
        1192.0,
        484.0,
        70.0,
        "m/s²",
        FontFamily::Barlow,
        24.0,
        WHITE_SOFT,
        TextAlign::Left,
        false,
    );

    // Deceleration chevron: measured between the 8 and 12 marks at idle.
    let chevron_y = 520.0 - level as f32 * 67.0;
    list.line(
        (1256.0, chevron_y - 25.0),
        (1281.0, chevron_y),
        7.0,
        CYAN,
        Cap::Round,
    );
    list.line(
        (1281.0, chevron_y),
        (1256.0, chevron_y + 25.0),
        7.0,
        CYAN,
        Cap::Round,
    );
}

// ---------------------------------------------------------------------------
// Clock
// ---------------------------------------------------------------------------

fn clock(list: &mut DrawList, t: &RaceProTelemetry) {
    label(
        list,
        1121.0,
        643.0,
        170.0,
        &t.clock,
        FontFamily::BarlowBold,
        62.0,
        WHITE,
        TextAlign::Center,
        true,
    );
}

// ---------------------------------------------------------------------------
// Text helper
// ---------------------------------------------------------------------------

#[allow(clippy::too_many_arguments)]
fn label(
    list: &mut DrawList,
    x: f32,
    top: f32,
    max_width: f32,
    value: &str,
    family: FontFamily,
    size: f32,
    color: Srgba8,
    align: TextAlign,
    shadow: bool,
) {
    let style = TextStyle::new(family, size, color)
        .with_line_height(size * 1.12)
        .with_align(align);
    let origin_y = top - size * 0.17;
    if shadow {
        let mut shadow_style = style.clone();
        shadow_style.color = rgba(0, 0, 0, 140);
        list.text((x + 3.0, origin_y + 4.0), max_width, value, shadow_style);
    }
    list.text((x, origin_y), max_width, value, style);
}
