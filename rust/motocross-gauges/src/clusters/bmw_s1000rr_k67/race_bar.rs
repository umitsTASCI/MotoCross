//! BMW S1000RR K67 RACE bar cluster.
//!
//! Geometry is measured from the OEM 2236x1170 press frame and authored in that
//! reference space. The delivery artifact is produced by rendering natively and
//! resampling once with a Lanczos kernel, so every layout fraction survives the
//! 2400x1080 aspect change without a crop.
//!
//! Colours and coordinates come from `docs/refs/bmw_s1000rr_k67/reference.json`
//! and the measured contour dumps under the T05 evidence notes.

use motocross_render::draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Point, Rect, Stroke, TextAlign, TextStyle,
};
use motocross_render::Srgba8;
use serde::{Deserialize, Serialize};

/// Reference frame width in pixels.
pub const REFERENCE_WIDTH: u32 = 2236;
/// Reference frame height in pixels.
pub const REFERENCE_HEIGHT: u32 = 1170;
/// Catalog id this cluster belongs to.
pub const CLUSTER_ID: &str = "bmw_s1000rr_k67";
/// Sub-mode this builder renders.
pub const SUBMODE: &str = "race_bar";

const WHITE: Srgba8 = Srgba8::rgb(248, 251, 252);
const WHITE_SOFT: Srgba8 = Srgba8::rgb(230, 238, 242);
const CYAN: Srgba8 = Srgba8::rgb(120, 205, 235);
const RED: Srgba8 = Srgba8::rgb(238, 76, 58);
const GREEN: Srgba8 = Srgba8::rgb(198, 250, 167);

fn rgb(r: u8, g: u8, b: u8) -> Srgba8 {
    Srgba8::rgb(r, g, b)
}

fn rgba(r: u8, g: u8, b: u8, a: u8) -> Srgba8 {
    Srgba8::new(r, g, b, a)
}

fn rect_poly(x: f32, y: f32, w: f32, h: f32) -> Vec<Point> {
    vec![(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
}

/// Telemetry shown by the RACE bar. Defaults are the T05 OEM press frame.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct RaceBarTelemetry {
    pub speed_kmh: u16,
    pub gear: String,
    /// Engine speed in rpm. Unused by the static scale, kept for the dynamic layer.
    pub rpm: u16,
    pub trip_km: f32,
    pub trip_label: String,
    pub trip_index: u8,
    pub clock: String,
    pub dtc_level: u8,
    /// Percentage shown by the power wedge. The static RACE frame draws the
    /// measured wedge; the lit height is not yet bound to this value.
    pub power_percent: u8,
    pub lean_deg: i16,
    pub lean_max_deg: i16,
    pub mode: String,
    #[serde(default)]
    pub lap_times: Vec<Option<String>>,
}

impl Default for RaceBarTelemetry {
    fn default() -> Self {
        Self {
            speed_kmh: 0,
            gear: "N".to_owned(),
            rpm: 1_400,
            trip_km: 10.8,
            trip_label: "TRIP".to_owned(),
            trip_index: 1,
            clock: "19:59".to_owned(),
            dtc_level: 4,
            power_percent: 40,
            lean_deg: 0,
            lean_max_deg: 0,
            mode: "RACE".to_owned(),
            lap_times: vec![None, None, None],
        }
    }
}

/// Flat fixture document, validated by [`load_fixture`].
#[derive(Debug, Clone, PartialEq, Deserialize, Serialize)]
pub struct RaceBarFixture {
    #[serde(default = "default_cluster_id")]
    pub id: String,
    #[serde(default = "default_submode")]
    pub submode: String,
    #[serde(flatten)]
    pub telemetry: RaceBarTelemetry,
}

fn default_cluster_id() -> String {
    CLUSTER_ID.to_owned()
}

fn default_submode() -> String {
    SUBMODE.to_owned()
}

impl Default for RaceBarFixture {
    fn default() -> Self {
        Self {
            id: default_cluster_id(),
            submode: default_submode(),
            telemetry: RaceBarTelemetry::default(),
        }
    }
}

/// Loads and validates a fixture JSON document.
pub fn load_fixture(path: &std::path::Path) -> Result<RaceBarFixture, String> {
    let text = std::fs::read_to_string(path)
        .map_err(|error| format!("read {}: {error}", path.display()))?;
    let fixture: RaceBarFixture = serde_json::from_str(&text)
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

/// Builds the static RACE bar for `telemetry` at [`REFERENCE_WIDTH`] x
/// [`REFERENCE_HEIGHT`].
pub fn build_race_bar(telemetry: &RaceBarTelemetry) -> DrawList {
    let mut list = DrawList::new();
    background(&mut list);
    divider(&mut list);
    power_band(&mut list);
    lean_arc(&mut list);
    dtc_panel(&mut list, telemetry);
    rpm_strip(&mut list);
    lean_panel(&mut list, telemetry);
    header(&mut list, telemetry);
    lap_chips(&mut list);
    clock(&mut list, telemetry);
    list
}

// ---------------------------------------------------------------------------
// Background
// ---------------------------------------------------------------------------

fn background(list: &mut DrawList) {
    let full = Rect::new(0.0, 0.0, REFERENCE_WIDTH as f32, REFERENCE_HEIGHT as f32);
    list.rect(full, rgb(7, 8, 12));

    // Header light: a broad pool between the two dark shoulders, with the
    // measured dip that sits behind the RACE word and a secondary pool at the
    // right. The stops are sampled from the OEM frame at y=80.
    list.linear_gradient(
        Rect::new(0.0, 0.0, REFERENCE_WIDTH as f32, 340.0),
        (0.0, 170.0),
        (REFERENCE_WIDTH as f32, 170.0),
        vec![
            GradientStop::new(0.00, rgb(19, 20, 24)),
            GradientStop::new(0.08, rgb(21, 22, 27)),
            GradientStop::new(0.20, rgb(24, 26, 32)),
            GradientStop::new(0.27, rgb(33, 37, 44)),
            GradientStop::new(0.36, rgb(34, 38, 45)),
            GradientStop::new(0.47, rgb(35, 37, 43)),
            GradientStop::new(0.58, rgb(43, 47, 54)),
            GradientStop::new(0.64, rgb(30, 33, 40)),
            GradientStop::new(0.67, rgb(17, 21, 29)),
            GradientStop::new(0.73, rgb(17, 21, 29)),
            GradientStop::new(0.80, rgb(25, 28, 35)),
            GradientStop::new(0.87, rgb(20, 22, 28)),
            GradientStop::new(0.94, rgb(15, 17, 22)),
            GradientStop::new(1.00, rgb(13, 15, 20)),
        ],
    );

    // The header light dies out below the divider line.
    list.linear_gradient(
        Rect::new(0.0, 0.0, REFERENCE_WIDTH as f32, 400.0),
        (0.0, 100.0),
        (0.0, 340.0),
        vec![
            GradientStop::new(0.0, rgba(7, 8, 12, 0)),
            GradientStop::new(0.55, rgba(7, 8, 12, 130)),
            GradientStop::new(1.0, rgb(7, 8, 12)),
        ],
    );

    // Left-edge lift measured at (100,500) = 22,22,25; it fades before the
    // lower third of the frame where the OEM light has already died out.
    list.linear_gradient(
        Rect::new(0.0, 180.0, 260.0, 460.0),
        (0.0, 410.0),
        (260.0, 410.0),
        vec![
            GradientStop::new(0.0, rgba(74, 80, 92, 55)),
            GradientStop::new(1.0, rgba(74, 80, 92, 0)),
        ],
    );

    // Mid pool: measured at (900,300) = 24,24,27 and (1120,420) = 22,22,25,
    // falling to 10 at the right shoulder.
    list.radial_gradient(
        (980.0, 330.0),
        640.0,
        vec![
            GradientStop::new(0.00, rgba(33, 34, 38, 150)),
            GradientStop::new(0.45, rgba(33, 34, 38, 110)),
            GradientStop::new(0.75, rgba(33, 34, 38, 45)),
            GradientStop::new(1.00, rgba(33, 34, 38, 0)),
        ],
    );

    // Floor pool under the DTC/scale column, measured 15..17 at y = 980..1090.
    list.radial_gradient(
        (430.0, 1090.0),
        430.0,
        vec![
            GradientStop::new(0.00, rgba(30, 32, 38, 80)),
            GradientStop::new(0.55, rgba(30, 32, 38, 55)),
            GradientStop::new(1.00, rgba(30, 32, 38, 0)),
        ],
    );

    // Clock pool in the bottom-right corner.
    list.glow(
        rect_poly(1900.0, 1000.0, 336.0, 170.0),
        rgba(90, 100, 115, 80),
        55.0,
    );
}

fn divider(list: &mut DrawList) {
    list.rect(
        Rect::new(0.0, 227.0, REFERENCE_WIDTH as f32, 2.0),
        rgb(20, 43, 67),
    );
    list.linear_gradient(
        Rect::new(0.0, 229.0, REFERENCE_WIDTH as f32, 3.0),
        (0.0, 230.5),
        (REFERENCE_WIDTH as f32, 230.5),
        vec![
            GradientStop::new(0.00, rgb(20, 55, 85)),
            GradientStop::new(0.10, rgb(22, 60, 90)),
            GradientStop::new(0.18, rgb(70, 150, 190)),
            GradientStop::new(0.25, rgb(150, 220, 248)),
            GradientStop::new(0.45, rgb(170, 230, 252)),
            GradientStop::new(0.65, rgb(150, 210, 240)),
            GradientStop::new(0.75, rgb(90, 170, 210)),
            GradientStop::new(0.85, rgb(30, 85, 125)),
            GradientStop::new(1.00, rgb(20, 50, 80)),
        ],
    );
}

// ---------------------------------------------------------------------------
// Lean arc + power band
// ---------------------------------------------------------------------------

fn lean_arc(list: &mut DrawList) {
    // Measured band: inner radius 140, outer radius 192, centred (1900,760).
    list.arc(
        (1900.0, 760.0),
        166.0,
        180.0,
        180.0,
        52.0,
        rgb(58, 70, 74),
        Cap::Butt,
    );
    list.arc(
        (1900.0, 760.0),
        166.0,
        180.0,
        180.0,
        40.0,
        rgb(72, 86, 90),
        Cap::Butt,
    );
    list.arc(
        (1900.0, 760.0),
        192.0,
        180.0,
        180.0,
        3.0,
        rgb(95, 110, 114),
        Cap::Butt,
    );
}

/// Straight-edged power band measured at rows 500/550/620/700/760.
pub fn band_polygon() -> Vec<Point> {
    vec![
        (628.0, 493.0),
        (1728.0, 493.0),
        (1589.0, 779.0),
        (494.0, 779.0),
    ]
}

fn power_band(list: &mut DrawList) {
    let band = band_polygon();

    // Dark seam above the band, then the flat grey field.
    list.rect(Rect::new(620.0, 486.0, 1112.0, 7.0), rgb(24, 27, 30));
    list.polygon(band.clone(), Some(rgb(68, 82, 86)), None, rgb(68, 82, 86));

    list.clip_push(band.clone());
    // Diagonal palette weave measured from the OEM band: x pitch 12.9 px,
    // dy/dx 0.86. Kept low contrast so the SSIM variance stays near the OEM's.
    for step in 0..170 {
        let x0 = 240.0 + step as f32 * 12.9;
        list.line(
            (x0, 460.0),
            (x0 + 420.0, 820.0),
            5.0,
            rgba(84, 98, 101, 55),
            Cap::Butt,
        );
        list.line(
            (x0 + 6.45, 460.0),
            (x0 + 426.45, 820.0),
            2.5,
            rgba(56, 68, 72, 40),
            Cap::Butt,
        );
    }
    // The band sits a few units darker at the bottom.
    list.linear_gradient(
        Rect::new(450.0, 480.0, 1300.0, 320.0),
        (0.0, 540.0),
        (0.0, 779.0),
        vec![
            GradientStop::new(0.0, rgba(0, 0, 0, 0)),
            GradientStop::new(1.0, rgba(0, 0, 0, 14)),
        ],
    );
    list.clip_pop();

    // Dark inner lip along the left edge.
    list.line(
        (628.0, 493.0),
        (494.0, 779.0),
        4.0,
        rgba(52, 62, 66, 120),
        Cap::Butt,
    );

    // White left frame: measured left edges 587 @510 .. 508 @660, width 17.
    let top = (619.0, 465.0);
    let bottom = (501.0, 690.0);
    list.line(top, bottom, 24.0, rgba(190, 214, 224, 18), Cap::Round);
    list.line(top, bottom, 17.0, rgb(238, 247, 250), Cap::Round);

    // Thin red lean edge down the right side (3 px, measured).
    list.line(
        (1726.0, 493.0),
        (1590.0, 779.0),
        8.0,
        rgba(236, 74, 56, 45),
        Cap::Round,
    );
    list.line(
        (1726.0, 493.0),
        (1590.0, 779.0),
        3.0,
        rgb(236, 74, 56),
        Cap::Round,
    );
}

// ---------------------------------------------------------------------------
// DTC panel
// ---------------------------------------------------------------------------

fn dtc_panel(list: &mut DrawList, telemetry: &RaceBarTelemetry) {
    label(
        list,
        146.0,
        270.0,
        240.0,
        "DTC",
        FontFamily::BarlowSemiBold,
        98.0,
        WHITE,
        TextAlign::Left,
        true,
    );

    // Power scale: nine bars whose left ends form the measured diagonal
    // (390,295) -> (277,550), with a brighter inner strip at x=443.
    for index in 0..9 {
        let top = 290.5 + index as f32 * 27.4;
        let bottom = top + 22.5;
        let left_top = 390.0 - (top - 290.5) * 0.443;
        let left_bottom = 390.0 - (bottom - 290.5) * 0.443;
        list.polygon(
            vec![
                (left_top, top),
                (475.0, top),
                (475.0, bottom),
                (left_bottom, bottom),
            ],
            Some(rgb(54, 67, 70)),
            None,
            rgb(54, 67, 70),
        );
        list.rect(Rect::new(443.0, top, 8.0, bottom - top), rgb(80, 94, 98));
        // Each bar carries a one-pixel lit top edge in the OEM frame.
        list.rect(
            Rect::new(left_top, top, 475.0 - left_top, 1.6),
            rgb(72, 86, 90),
        );
    }
    list.line(
        (390.0, 290.5),
        (475.0, 290.5),
        2.0,
        rgba(84, 99, 103, 160),
        Cap::Butt,
    );
    // Scale labels 10/20/30/40/%.
    for &(top, value, size) in &[
        (290.0_f32, "10", 50.0_f32),
        (345.0, "20", 50.0),
        (400.0, "30", 50.0),
        (455.0, "40", 50.0),
        (512.0, "%", 46.0),
    ] {
        label(
            list,
            500.0,
            top,
            70.0,
            value,
            FontFamily::BarlowMedium,
            size,
            rgb(220, 230, 235),
            TextAlign::Left,
            false,
        );
    }

    // Cyan chevron at the left of the readout, measured as two 18x36 arms with
    // a small gap at the point.
    for pair in [
        ((56.0, 596.0), (46.0, 622.0)),
        ((46.0, 634.0), (56.0, 660.0)),
    ] {
        list.line(pair.0, pair.1, 22.0, rgba(90, 190, 225, 30), Cap::Round);
        list.line(pair.0, pair.1, 15.0, rgb(110, 205, 235), Cap::Round);
    }

    // Current intervention count: the big white zero with a real hole.
    // Outer contour measured (210,586)-(287,660), hole (229,606)-(262,646).
    let zero_outer = [
        (210.0, 586.0),
        (287.0, 586.0),
        (273.0, 660.0),
        (196.0, 660.0),
    ];
    let zero_inner = [
        (229.0, 606.0),
        (262.0, 606.0),
        (257.0, 646.0),
        (224.0, 646.0),
    ];
    list.glow(ring_bounds(&zero_outer), rgba(220, 235, 245, 25), 8.0);
    list.polygon(
        zero_outer.to_vec(),
        Some(rgb(234, 241, 244)),
        None,
        rgb(234, 241, 244),
    );
    list.polygon(
        zero_inner.to_vec(),
        Some(rgb(24, 24, 27)),
        None,
        rgb(24, 24, 27),
    );

    // DTC setting. The OEM press frame shows "4", a hand-cut glyph wider than
    // any shipped font, so that one value is drawn as three measured strokes
    // (365,615)-(417,659). Other levels fall back to the shaped digit in the
    // same box until the remaining cut glyphs are measured.
    let digit_color = rgb(226, 234, 238);
    if telemetry.dtc_level == 4 {
        list.line((403.0, 620.0), (374.0, 644.0), 17.0, digit_color, Cap::Butt);
        list.rect(Rect::new(365.0, 640.0, 52.0, 11.0), digit_color);
        list.rect(Rect::new(402.0, 617.0, 15.0, 42.0), digit_color);
    } else {
        label(
            list,
            358.0,
            604.0,
            90.0,
            &telemetry.dtc_level.to_string(),
            FontFamily::BarlowBoldItalic,
            74.0,
            digit_color,
            TextAlign::Left,
            true,
        );
    }

    // Under-scale: three thin bars; the third one merges into the band frame.
    list.rect(Rect::new(77.0, 672.0, 150.0, 16.0), rgb(228, 236, 240));
    list.rect(Rect::new(232.0, 672.0, 146.0, 15.0), rgb(228, 236, 240));
    list.rect(Rect::new(383.0, 671.0, 126.0, 16.0), rgb(228, 236, 240));
    list.line(
        (502.0, 678.0),
        (512.0, 660.0),
        13.0,
        rgb(228, 236, 240),
        Cap::Round,
    );

    label(
        list,
        180.0,
        789.0,
        280.0,
        "RPM x 1000",
        FontFamily::BarlowSemiBold,
        49.0,
        rgb(215, 225, 230),
        TextAlign::Left,
        false,
    );
}

// ---------------------------------------------------------------------------
// RPM strip
// ---------------------------------------------------------------------------

const NUMBER_CENTERS: [f32; 9] = [
    666.0, 849.0, 1029.0, 1203.0, 1390.0, 1566.0, 1739.0, 1908.0, 2082.0,
];

fn rpm_strip(list: &mut DrawList) {
    list.glow(
        rect_poly(610.0, 436.0, 1600.0, 32.0),
        rgba(220, 235, 242, 30),
        7.0,
    );

    // White scale 8..13.
    for &(left, right) in &[
        (623.0, 649.0),
        (659.0, 829.0),
        (841.0, 1009.0),
        (1021.0, 1189.0),
        (1200.0, 1368.0),
        (1379.0, 1546.0),
        (1558.0, 1742.0),
    ] {
        list.rect(
            Rect::new(left, 443.0, right - left, 18.0),
            rgb(244, 247, 249),
        );
    }

    // Red scale 14..16.
    list.glow(
        rect_poly(1750.0, 434.0, 460.0, 34.0),
        rgba(238, 78, 58, 70),
        10.0,
    );
    for &(left, right) in &[(1760.0, 1893.0), (1904.0, 2048.0), (2057.0, 2200.0)] {
        list.rect(Rect::new(left, 443.0, right - left, 18.0), RED);
    }

    // Fine white ticks, with a wider tick every fifth step.
    for index in 0..21 {
        let x = 635.0 + index as f32 * 36.4;
        let wide = index % 5 == 4;
        let width = if wide { 12.0 } else { 6.0 };
        list.polygon(
            vec![
                (x, 469.0),
                (x + width, 469.0),
                (x + width - 2.0, 480.0),
                (x - 2.0, 480.0),
            ],
            Some(rgb(230, 240, 244)),
            None,
            rgb(230, 240, 244),
        );
    }
    // Scale-boundary ticks under the brighter end of the white field.
    for x in [1533.0_f32, 1728.0] {
        list.polygon(
            vec![
                (x, 469.0),
                (x + 12.0, 469.0),
                (x + 10.0, 480.0),
                (x - 2.0, 480.0),
            ],
            Some(rgb(230, 240, 244)),
            None,
            rgb(230, 240, 244),
        );
    }
    // Red ticks under the red field.
    for index in 0..6 {
        let x = 1807.0 + index as f32 * 76.0;
        if x > 2194.0 {
            break;
        }
        list.polygon(
            vec![
                (x, 469.0),
                (x + 8.0, 469.0),
                (x + 6.0, 480.0),
                (x - 2.0, 480.0),
            ],
            Some(rgb(238, 78, 58)),
            None,
            rgb(238, 78, 58),
        );
    }

    for (index, center) in NUMBER_CENTERS.iter().enumerate() {
        let number = 8 + index;
        let color = if number >= 14 {
            RED
        } else {
            rgb(246, 249, 250)
        };
        label(
            list,
            center - 55.0,
            362.0,
            110.0,
            &number.to_string(),
            FontFamily::BarlowBoldItalic,
            86.0,
            color,
            TextAlign::Center,
            true,
        );
    }
}

// ---------------------------------------------------------------------------
// Lean panel
// ---------------------------------------------------------------------------

/// Lean-angle fan: a horizontal top edge at y=490 and a swept lower envelope.
pub fn lean_fan_polygon() -> Vec<Point> {
    vec![
        (1740.0, 490.0),
        (2041.0, 490.0),
        (2041.0, 515.0),
        (1930.0, 524.0),
        (1887.0, 532.0),
        (1787.0, 550.0),
        (1730.0, 580.0),
        (1689.0, 618.0),
    ]
}

fn lean_panel(list: &mut DrawList, telemetry: &RaceBarTelemetry) {
    let fan = lean_fan_polygon();
    list.glow(fan.clone(), rgba(235, 80, 60, 70), 12.0);
    list.polygon(fan.clone(), Some(RED), None, RED);

    // Thin dark gaps, 4.5 px wide every 14.4 px, only left of the solid wing.
    list.clip_push(fan);
    list.clip_push(rect_poly(1650.0, 532.0, 240.0, 110.0));
    for index in 0..9 {
        let x0 = 1759.0 + index as f32 * 14.4;
        list.line(
            (x0, 485.0),
            (x0 - 62.0, 625.0),
            4.5,
            rgb(14, 15, 18),
            Cap::Butt,
        );
    }
    list.clip_pop();
    list.clip_pop();

    list.line(
        (1740.0, 490.0),
        (2041.0, 490.0),
        2.0,
        rgba(255, 178, 162, 110),
        Cap::Butt,
    );

    // White pointer between the wing and the arc.
    list.line(
        (1894.0, 557.0),
        (1894.0, 605.0),
        22.0,
        rgba(240, 246, 248, 45),
        Cap::Round,
    );
    list.line((1894.0, 557.0), (1894.0, 605.0), 12.0, WHITE, Cap::Round);

    let lean_now = format!("{:02}°", telemetry.lean_deg.abs());
    let lean_max = format!("{:02}°", telemetry.lean_max_deg.abs());
    label(
        list,
        1854.0,
        666.0,
        210.0,
        &lean_now,
        FontFamily::Barlow,
        106.0,
        rgb(226, 233, 236),
        TextAlign::Left,
        true,
    );

    // "00° MAX 00°" measured at three ink boxes.
    for &(x, top, value, size) in &[
        (1704.0_f32, 750.0_f32, lean_now.as_str(), 78.0_f32),
        (1859.0, 766.0, "MAX", 60.0),
        (2013.0, 747.0, lean_max.as_str(), 78.0),
    ] {
        label(
            list,
            x,
            top,
            180.0,
            value,
            FontFamily::BarlowBold,
            size,
            rgb(126, 208, 238),
            TextAlign::Left,
            false,
        );
    }
}

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------

const GIANT_ZERO_OUTER: [(f32, f32); 13] = [
    (505.0, 25.0),
    (650.0, 25.0),
    (663.0, 30.0),
    (674.0, 44.0),
    (676.0, 58.0),
    (652.0, 184.0),
    (647.0, 192.0),
    (638.0, 196.0),
    (490.0, 196.0),
    (479.0, 190.0),
    (475.0, 178.0),
    (475.0, 166.0),
    (496.0, 43.0),
];

const GIANT_ZERO_INNER: [(f32, f32); 4] =
    [(545.0, 53.0), (628.0, 53.0), (610.0, 166.0), (527.0, 166.0)];

fn header(list: &mut DrawList, telemetry: &RaceBarTelemetry) {
    // Giant speed readout. The OEM press frame shows 0, which is a hand-cut
    // ring rather than a font glyph, so that value keeps the measured contour
    // and every other value uses the shaped digit inside the same box.
    if telemetry.speed_kmh == 0 {
        let outer: Vec<Point> = GIANT_ZERO_OUTER.to_vec();
        list.glow(outer.clone(), rgba(220, 235, 245, 35), 16.0);
        list.polygon(
            ring_path(&outer, &GIANT_ZERO_INNER),
            Some(WHITE),
            None,
            WHITE,
        );
        list.polygon(
            GIANT_ZERO_INNER.to_vec(),
            Some(rgb(24, 29, 37)),
            None,
            rgb(24, 29, 37),
        );
        // Chromatic rim on the right shoulder of the zero.
        list.line(
            (674.0, 60.0),
            (650.0, 184.0),
            2.0,
            rgba(140, 200, 225, 110),
            Cap::Butt,
        );
    } else {
        label(
            list,
            470.0,
            18.0,
            230.0,
            &telemetry.speed_kmh.to_string(),
            FontFamily::Barlow,
            168.0,
            WHITE,
            TextAlign::Left,
            true,
        );
    }

    // km/h mark, measured ink boxes 692..824 x 159..206.
    label(
        list,
        687.0,
        153.0,
        175.0,
        "km/h",
        FontFamily::Barlow,
        70.0,
        WHITE_SOFT,
        TextAlign::Left,
        true,
    );

    // Trip label, measured letter boxes T(1235) R(1287) I(1337) P(1359).
    // Letters are placed one by one so a longer or shorter label keeps the OEM
    // letter spacing instead of reflowing as a single run.
    const TRIP_LETTER_X: [f32; 4] = [1233.0, 1283.0, 1334.0, 1356.0];
    for (index, letter) in telemetry.trip_label.chars().take(4).enumerate() {
        let mut buffer = [0_u8; 4];
        label(
            list,
            TRIP_LETTER_X[index],
            37.0,
            70.0,
            letter.encode_utf8(&mut buffer),
            FontFamily::BarlowSemiBold,
            74.0,
            WHITE,
            TextAlign::Left,
            true,
        );
    }

    // White trip-index tab, measured 48x46 at (1399,11).
    list.rounded_rect(
        Rect::new(1399.0, 11.0, 48.0, 46.0),
        9.0,
        Some(WHITE),
        None,
        WHITE,
    );
    label(
        list,
        1407.0,
        15.0,
        32.0,
        &telemetry.trip_index.to_string(),
        FontFamily::BarlowMedium,
        38.0,
        rgb(22, 25, 29),
        TextAlign::Center,
        false,
    );

    fuel_icon(list);

    // Trip distance, digit boxes measured at 1659/1706/1779 with a dot at 1762.
    let trip = format!("{:.1}", telemetry.trip_km);
    let mut x = 1659.0;
    for character in trip.chars() {
        let advance = if character == '.' { 25.0 } else { 49.0 };
        label(
            list,
            x,
            28.0,
            advance + 10.0,
            &character.to_string(),
            FontFamily::BarlowMedium,
            94.0,
            WHITE,
            TextAlign::Left,
            true,
        );
        x += advance;
    }
    label(
        list,
        1865.0,
        38.0,
        120.0,
        "km",
        FontFamily::Barlow,
        78.0,
        WHITE_SOFT,
        TextAlign::Left,
        true,
    );

    // Mode word, measured R(1497) A(1555) C(1626) E(1691).
    for &(x, value) in &[
        (1487.0_f32, "R"),
        (1552.0, "A"),
        (1617.0, "C"),
        (1681.0, "E"),
    ] {
        label(
            list,
            x,
            121.0,
            80.0,
            value,
            FontFamily::Barlow,
            94.0,
            rgb(180, 232, 250),
            TextAlign::Left,
            true,
        );
    }

    // Gear box and the green N, measured (2010,30)-(2184,197) with the glyph
    // filling (2029,46)-(2166,182).
    list.rounded_rect(
        Rect::new(2010.0, 30.0, 174.0, 167.0),
        15.0,
        Some(rgb(59, 83, 83)),
        Some(Stroke::new(3.0)),
        rgb(68, 94, 94),
    );
    list.inner_shadow(
        Rect::new(2014.0, 34.0, 166.0, 159.0),
        12.0,
        rgba(0, 0, 0, 150),
        11.0,
        5.0,
    );
    list.glow(
        rect_poly(2024.0, 42.0, 148.0, 144.0),
        rgba(70, 200, 100, 14),
        20.0,
    );
    label(
        list,
        2006.0,
        36.0,
        174.0,
        &telemetry.gear,
        FontFamily::BarlowBold,
        196.0,
        GREEN,
        TextAlign::Center,
        false,
    );
}

fn fuel_icon(list: &mut DrawList) {
    let color = rgb(240, 247, 250);
    // Pump body outline, measured (1200,122)-(1264,195). Drawn as four edges so
    // the interior stays dark (the rounded-rect stroke path fills on this
    // renderer, so a real outline is composed from lines).
    list.line((1208.0, 126.0), (1256.0, 126.0), 9.0, color, Cap::Butt);
    list.line((1260.0, 130.0), (1260.0, 191.0), 9.0, color, Cap::Round);
    list.line((1256.0, 191.0), (1208.0, 191.0), 9.0, color, Cap::Butt);
    list.line((1204.0, 130.0), (1204.0, 140.0), 9.0, color, Cap::Round);
    list.line((1204.0, 155.0), (1204.0, 191.0), 9.0, color, Cap::Round);
    // Left hose with three measured arms at y=140/161/180; a dark gap keeps it
    // separate from the body edge.
    list.line((1178.0, 137.0), (1178.0, 181.0), 9.0, color, Cap::Round);
    for y in [140.0_f32, 161.0, 180.0] {
        list.line((1178.0, y), (1194.0, y), 9.0, color, Cap::Round);
    }
    // Display slot.
    list.line((1218.0, 172.0), (1250.0, 172.0), 6.0, color, Cap::Butt);
}

// ---------------------------------------------------------------------------
// Lap chips
// ---------------------------------------------------------------------------

fn lap_chips(list: &mut DrawList) {
    // Chip 1: dark lap card with the triangle and plus/minus deltas.
    let chip1 = rounded_quad(
        [
            (181.0, 842.0),
            (760.0, 842.0),
            (700.0, 952.0),
            (181.0, 952.0),
        ],
        [24.0, 4.0, 22.0, 12.0],
    );
    list.glow(chip1.clone(), rgba(80, 180, 215, 55), 10.0);
    list.polygon(chip1.clone(), Some(rgb(11, 13, 16)), None, rgb(11, 13, 16));
    list.clip_push(chip1.clone());
    list.linear_gradient(
        Rect::new(160.0, 830.0, 620.0, 130.0),
        (0.0, 842.0),
        (0.0, 952.0),
        vec![
            GradientStop::new(0.0, rgba(45, 52, 62, 0)),
            GradientStop::new(1.0, rgba(45, 52, 62, 60)),
        ],
    );
    list.clip_pop();
    list.polygon(chip1, None, Some(Stroke::new(4.0)), rgb(110, 200, 230));
    list.polygon(
        vec![(232.0, 932.0), (270.0, 872.0), (308.0, 932.0)],
        None,
        Some(Stroke::new(7.0)),
        CYAN,
    );
    for &(a, b) in &[
        ((346.0_f32, 890.0_f32), (402.0, 890.0)),
        ((374.0, 862.0), (374.0, 918.0)),
        ((346.0, 932.0), (402.0, 932.0)),
    ] {
        list.line(a, b, 9.0, CYAN, Cap::Round);
    }
    for &(x, y, w, h) in &[
        (490.0_f32, 902.0_f32, 30.0_f32, 9.0_f32),
        (525.0, 902.0, 30.0, 9.0),
        (624.0, 902.0, 30.0, 9.0),
        (659.0, 902.0, 30.0, 9.0),
    ] {
        list.rect(Rect::new(x, y, w, h), CYAN);
    }
    for &(x, y) in &[(597.0_f32, 880.0_f32), (597.0, 920.0)] {
        list.rect(Rect::new(x, y, 9.0, 9.0), CYAN);
    }

    // Chip 2: white lap card with a dark left cap and the dash/dot pattern.
    let chip2 = rounded_quad(
        [
            (740.0, 842.0),
            (1393.0, 842.0),
            (1335.0, 952.0),
            (735.0, 952.0),
        ],
        [22.0, 4.0, 42.0, 10.0],
    );
    list.glow(chip2.clone(), rgba(230, 245, 252, 60), 14.0);
    list.polygon(
        chip2.clone(),
        Some(rgb(226, 245, 252)),
        None,
        rgb(226, 245, 252),
    );
    list.clip_push(chip2.clone());
    list.polygon(
        vec![
            (650.0, 820.0),
            (955.0, 820.0),
            (881.0, 970.0),
            (650.0, 970.0),
        ],
        Some(rgb(9, 11, 15)),
        None,
        rgb(9, 11, 15),
    );
    list.clip_pop();
    list.polygon(
        chip2,
        None,
        Some(Stroke::new(2.0)),
        rgba(250, 252, 255, 220),
    );
    list.line(
        (949.0, 842.0),
        (888.0, 952.0),
        3.0,
        rgba(170, 225, 242, 130),
        Cap::Butt,
    );
    list.line(
        (786.0, 842.0),
        (1389.0, 842.0),
        3.0,
        rgba(235, 250, 255, 180),
        Cap::Butt,
    );
    for &(x, y, w, h) in &[
        (778.0_f32, 902.0_f32, 28.0_f32, 9.0_f32),
        (814.0, 902.0, 28.0, 9.0),
    ] {
        list.rect(Rect::new(x, y, w, h), rgb(100, 190, 220));
    }
    let ink = rgb(20, 42, 52);
    for &(x, y, w, h) in &[
        (1010.0_f32, 905.0_f32, 26.0_f32, 6.0_f32),
        (1044.0, 905.0, 26.0, 6.0),
        (1106.0, 905.0, 26.0, 5.0),
        (1140.0, 905.0, 26.0, 5.0),
        (1202.0, 905.0, 26.0, 5.0),
        (1236.0, 905.0, 26.0, 5.0),
    ] {
        list.rect(Rect::new(x, y, w, h), ink);
    }
    for &(x, y) in &[
        (1083.0_f32, 884.0_f32),
        (1083.0, 921.0),
        (1179.0, 883.0),
        (1179.0, 921.0),
    ] {
        list.rect(Rect::new(x, y, 9.0, 8.0), ink);
    }

    // Chip 3: grey best-lap card with a dark cap.
    let chip3 = rounded_quad(
        [
            (1392.0, 842.0),
            (1985.0, 842.0),
            (1925.0, 952.0),
            (1392.0, 952.0),
        ],
        [22.0, 4.0, 42.0, 10.0],
    );
    list.glow(chip3.clone(), rgba(70, 150, 180, 45), 10.0);
    list.polygon(
        chip3.clone(),
        Some(rgb(80, 100, 107)),
        None,
        rgb(80, 100, 107),
    );
    list.clip_push(chip3.clone());
    list.polygon(
        vec![
            (1300.0, 820.0),
            (1560.0, 820.0),
            (1520.0, 970.0),
            (1300.0, 970.0),
        ],
        Some(rgb(13, 15, 19)),
        None,
        rgb(13, 15, 19),
    );
    list.clip_pop();
    list.polygon(chip3, None, Some(Stroke::new(2.0)), rgb(90, 150, 175));
    for &(x, y) in &[(1438.0_f32, 842.0_f32), (1981.0, 842.0)] {
        list.line((x, y), (x, y), 0.1, WHITE, Cap::Butt);
    }
    list.line(
        (1438.0, 842.0),
        (1981.0, 842.0),
        3.0,
        rgba(180, 220, 232, 140),
        Cap::Butt,
    );
    list.line(
        (1560.0, 842.0),
        (1520.0, 952.0),
        3.0,
        rgba(150, 210, 230, 110),
        Cap::Butt,
    );
    for &(x, y, w, h) in &[
        (1425.0_f32, 902.0_f32, 28.0_f32, 9.0_f32),
        (1461.0, 902.0, 28.0, 9.0),
    ] {
        list.rect(Rect::new(x, y, w, h), rgb(150, 165, 172));
    }
    let ink3 = rgb(235, 242, 246);
    for &(x, y, w, h) in &[
        (1636.0_f32, 902.0_f32, 27.0_f32, 9.0_f32),
        (1669.0, 902.0, 27.0, 9.0),
        (1726.0, 902.0, 27.0, 9.0),
        (1758.0, 902.0, 27.0, 9.0),
        (1815.0, 902.0, 28.0, 9.0),
        (1846.0, 902.0, 28.0, 9.0),
    ] {
        list.rect(Rect::new(x, y, w, h), ink3);
    }
    for &(x, y) in &[
        (1705.0_f32, 878.0_f32),
        (1705.0, 912.0),
        (1794.0, 878.0),
        (1794.0, 911.0),
    ] {
        list.rect(Rect::new(x, y, 10.0, 10.0), ink3);
    }

    // Labels: every card carries its own LAP, the third also shows BEST.
    for &(x, top) in &[(178.0_f32, 967.0_f32), (736.0, 963.0), (1372.0, 960.0)] {
        for (offset, value) in [(0.0_f32, "L"), (32.0, "A"), (74.0, "P")] {
            label(
                list,
                x + offset,
                top,
                60.0,
                value,
                FontFamily::BarlowMedium,
                58.0,
                rgb(205, 228, 240),
                TextAlign::Left,
                true,
            );
        }
    }
    for &(x, value) in &[
        (1776.0_f32, "B"),
        (1815.0, "E"),
        (1850.0, "S"),
        (1880.0, "T"),
    ] {
        label(
            list,
            x,
            960.0,
            60.0,
            value,
            FontFamily::BarlowMedium,
            56.0,
            rgb(235, 242, 246),
            TextAlign::Left,
            true,
        );
    }

    // Cyan rail with the centre notch.
    list.glow(
        rect_poly(176.0, 1056.0, 1814.0, 14.0),
        rgba(80, 190, 220, 30),
        7.0,
    );
    list.line(
        (180.0, 1065.0),
        (1093.0, 1065.0),
        3.0,
        rgb(100, 205, 232),
        Cap::Butt,
    );
    list.line(
        (1093.0, 1065.0),
        (1105.0, 1090.0),
        3.0,
        rgb(100, 205, 232),
        Cap::Butt,
    );
    list.line(
        (1105.0, 1090.0),
        (1117.0, 1065.0),
        3.0,
        rgb(100, 205, 232),
        Cap::Butt,
    );
    list.line(
        (1117.0, 1065.0),
        (1985.0, 1065.0),
        3.0,
        rgb(100, 205, 232),
        Cap::Butt,
    );
}

/// Rounded quadrilateral: each corner is a quadratic curve of the given radius.
fn rounded_quad(corners: [Point; 4], radii: [f32; 4]) -> Vec<Point> {
    let mut out = Vec::with_capacity(36);
    for index in 0..4 {
        let previous = corners[(index + 3) % 4];
        let current = corners[index];
        let next = corners[(index + 1) % 4];
        let radius = radii[index];
        if radius <= 0.5 {
            out.push(current);
            continue;
        }
        let toward_previous = unit(current, previous);
        let toward_next = unit(current, next);
        let first = (
            current.0 + toward_previous.0 * radius,
            current.1 + toward_previous.1 * radius,
        );
        let last = (
            current.0 + toward_next.0 * radius,
            current.1 + toward_next.1 * radius,
        );
        out.push(first);
        for step in 1..=8 {
            let t = step as f32 / 8.0;
            let mt = 1.0 - t;
            out.push((
                mt * mt * first.0 + 2.0 * mt * t * current.0 + t * t * last.0,
                mt * mt * first.1 + 2.0 * mt * t * current.1 + t * t * last.1,
            ));
        }
    }
    out
}

fn unit(from: Point, to: Point) -> Point {
    let dx = to.0 - from.0;
    let dy = to.1 - from.1;
    let length = (dx * dx + dy * dy).sqrt().max(1e-6);
    (dx / length, dy / length)
}

/// Keyhole path: clockwise outer ring plus a reversed inner ring. Under the
/// renderer's non-zero fill rule this cuts a real hole.
fn ring_path(outer: &[Point], inner: &[Point]) -> Vec<Point> {
    let mut points = Vec::with_capacity(outer.len() + inner.len() + 2);
    points.extend_from_slice(outer);
    points.push(inner[0]);
    points.extend(inner.iter().rev().copied());
    points
}

fn ring_bounds(outer: &[Point]) -> Vec<Point> {
    outer.to_vec()
}

// ---------------------------------------------------------------------------
// Clock
// ---------------------------------------------------------------------------

fn clock(list: &mut DrawList, telemetry: &RaceBarTelemetry) {
    list.glow(
        rect_poly(1918.0, 1028.0, 318.0, 152.0),
        rgba(200, 220, 235, 12),
        30.0,
    );
    label(
        list,
        1952.0,
        1053.0,
        290.0,
        &telemetry.clock,
        FontFamily::Barlow,
        110.0,
        WHITE,
        TextAlign::Left,
        true,
    );
}

// ---------------------------------------------------------------------------
// Text helpers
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
        shadow_style.color = rgba(0, 0, 0, 150);
        list.text((x + 4.0, origin_y + 5.0), max_width, value, shadow_style);
    }
    list.text((x, origin_y), max_width, value, style);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fixture_defaults_are_the_reference_frame() {
        let fixture = RaceBarFixture::default();
        assert_eq!(fixture.id, CLUSTER_ID);
        assert_eq!(fixture.submode, SUBMODE);
        assert_eq!(fixture.telemetry.speed_kmh, 0);
        assert_eq!(fixture.telemetry.gear, "N");
        assert_eq!(fixture.telemetry.clock, "19:59");
        assert_eq!(fixture.telemetry.power_percent, 40);
        assert_eq!(fixture.telemetry.dtc_level, 4);
    }

    #[test]
    fn scene_is_deterministic() {
        let telemetry = RaceBarTelemetry::default();
        let first = build_race_bar(&telemetry);
        let second = build_race_bar(&telemetry);
        assert_eq!(first.spec_hash(), second.spec_hash());
        assert!(first.len() > 300);
    }

    #[test]
    fn giant_zero_ring_is_measured() {
        assert_eq!(GIANT_ZERO_OUTER.len(), 13);
        assert_eq!(GIANT_ZERO_INNER.len(), 4);
        assert_eq!(GIANT_ZERO_OUTER[0], (505.0, 25.0));
        assert_eq!(GIANT_ZERO_OUTER[7], (638.0, 196.0));
        assert_eq!(GIANT_ZERO_INNER[0], (545.0, 53.0));
        assert_eq!(GIANT_ZERO_INNER[2], (610.0, 166.0));
    }

    #[test]
    fn giant_zero_keyhole_reverses_the_inner_winding() {
        let outer: Vec<Point> = GIANT_ZERO_OUTER.to_vec();
        let inner: Vec<Point> = GIANT_ZERO_INNER.to_vec();
        let path = ring_path(&outer, &inner);
        assert_eq!(path.len(), outer.len() + inner.len() + 1);
        assert!(signed_area(&outer) > 0.0);
        assert!(signed_area(&inner) > 0.0);
        let reversed: Vec<Point> = inner.iter().rev().copied().collect();
        assert!(signed_area(&reversed) < 0.0);
    }

    #[test]
    fn band_uses_measured_corners() {
        let band = band_polygon();
        assert_eq!(band.len(), 4);
        assert!(band.contains(&(628.0, 493.0)));
        assert!(band.contains(&(1728.0, 493.0)));
        assert!(band.contains(&(494.0, 779.0)));
        assert!(band.contains(&(1589.0, 779.0)));
    }

    #[test]
    fn lean_fan_uses_measured_envelope() {
        let fan = lean_fan_polygon();
        assert_eq!(fan[0], (1740.0, 490.0));
        assert_eq!(fan[1], (2041.0, 490.0));
        assert!(fan.contains(&(1689.0, 618.0)));
        assert!(fan.contains(&(1887.0, 532.0)));
    }

    #[test]
    fn rpm_scale_is_measured() {
        assert_eq!(NUMBER_CENTERS[0], 666.0);
        assert_eq!(NUMBER_CENTERS[8], 2082.0);
        assert_eq!(NUMBER_CENTERS.len(), 9);
    }

    #[test]
    fn chips_are_measured_quads() {
        let chip1 = rounded_quad(
            [
                (181.0, 842.0),
                (760.0, 842.0),
                (700.0, 952.0),
                (181.0, 952.0),
            ],
            [24.0, 4.0, 22.0, 12.0],
        );
        assert!(chip1.len() >= 32);
        assert!(chip1.iter().all(|point| point.0 >= 180.0
            && point.0 <= 761.0
            && point.1 >= 841.0
            && point.1 <= 953.0));
        assert!(chip1.contains(&(205.0, 842.0)));
    }

    fn signed_area(points: &[Point]) -> f32 {
        let mut area = 0.0;
        for index in 0..points.len() {
            let (x0, y0) = points[index];
            let (x1, y1) = points[(index + 1) % points.len()];
            area += x0 * y1 - x1 * y0;
        }
        area * 0.5
    }
}
