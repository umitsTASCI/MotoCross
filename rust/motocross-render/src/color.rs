//! Colour management for the renderer.
//!
//! Scenes are authored in sRGB 8-bit; rasterisation blends in premultiplied
//! alpha and the fidelity harness compares in CIE Lab. Keeping the conversion
//! helpers here means the renderer and the harness cannot drift apart.

/// An sRGB colour with 8 bits per channel.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default)]
pub struct Srgba8 {
    pub r: u8,
    pub g: u8,
    pub b: u8,
    pub a: u8,
}

impl Srgba8 {
    pub const TRANSPARENT: Self = Self::new(0, 0, 0, 0);
    pub const BLACK: Self = Self::new(0, 0, 0, 255);
    pub const WHITE: Self = Self::new(255, 255, 255, 255);

    pub const fn new(r: u8, g: u8, b: u8, a: u8) -> Self {
        Self { r, g, b, a }
    }

    pub const fn rgb(r: u8, g: u8, b: u8) -> Self {
        Self::new(r, g, b, 255)
    }

    /// Parses `#rrggbb` or `#rrggbbaa`. Returns `None` for malformed input.
    pub fn from_hex(value: &str) -> Option<Self> {
        let hex = value.strip_prefix('#').unwrap_or(value);
        let parse = |range: std::ops::Range<usize>| -> Option<u8> {
            u8::from_str_radix(hex.get(range)?, 16).ok()
        };
        match hex.len() {
            6 => Some(Self::rgb(parse(0..2)?, parse(2..4)?, parse(4..6)?)),
            8 => Some(Self::new(
                parse(0..2)?,
                parse(2..4)?,
                parse(4..6)?,
                parse(6..8)?,
            )),
            _ => None,
        }
    }

    pub const fn with_alpha(self, a: u8) -> Self {
        Self { a, ..self }
    }

    pub fn to_tiny_skia(self) -> tiny_skia::Color {
        tiny_skia::Color::from_rgba8(self.r, self.g, self.b, self.a)
    }

    pub const fn to_array(self) -> [u8; 4] {
        [self.r, self.g, self.b, self.a]
    }

    /// Linear-light red channel in `[0, 1]` (sRGB transfer function removed).
    pub fn linear_r(self) -> f32 {
        srgb_to_linear(self.r)
    }

    pub fn linear_g(self) -> f32 {
        srgb_to_linear(self.g)
    }

    pub fn linear_b(self) -> f32 {
        srgb_to_linear(self.b)
    }

    /// Straight-alpha linear interpolation. `t == 0` returns `self`.
    pub fn lerp(self, other: Self, t: f32) -> Self {
        let t = t.clamp(0.0, 1.0);
        let mix = |a: u8, b: u8| -> u8 {
            (f32::from(a) + (f32::from(b) - f32::from(a)) * t).round() as u8
        };
        Self::new(
            mix(self.r, other.r),
            mix(self.g, other.g),
            mix(self.b, other.b),
            mix(self.a, other.a),
        )
    }

    /// Multiplies alpha by `opacity` in `[0, 1]`.
    pub fn scale_alpha(self, opacity: f32) -> Self {
        let a = (f32::from(self.a) * opacity.clamp(0.0, 1.0)).round() as u8;
        self.with_alpha(a)
    }
}

/// Converts one sRGB channel to linear light.
pub fn srgb_to_linear(value: u8) -> f32 {
    let c = f32::from(value) / 255.0;
    if c <= 0.040_45 {
        c / 12.92
    } else {
        ((c + 0.055) / 1.055).powf(2.4)
    }
}

/// Converts one linear-light channel back to sRGB.
pub fn linear_to_srgb(value: f32) -> u8 {
    let c = value.clamp(0.0, 1.0);
    let encoded = if c <= 0.003_130_8 {
        12.92 * c
    } else {
        1.055 * c.powf(1.0 / 2.4) - 0.055
    };
    (encoded * 255.0).round().clamp(0.0, 255.0) as u8
}

/// A CIE L*a*b* colour under the D65 white point.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Lab {
    pub l: f32,
    pub a: f32,
    pub b: f32,
}

impl Lab {
    pub fn from_srgb(color: Srgba8) -> Self {
        let r = f64::from(color.linear_r());
        let g = f64::from(color.linear_g());
        let b = f64::from(color.linear_b());

        // sRGB D65 -> CIE XYZ (IEC 61966-2-1).
        let x = 0.412_456_4 * r + 0.357_576_1 * g + 0.180_437_5 * b;
        let y = 0.212_672_9 * r + 0.715_152_2 * g + 0.072_175_0 * b;
        let z = 0.019_333_9 * r + 0.119_192_0 * g + 0.950_304_1 * b;

        // D65 reference white.
        let xr = x / 0.950_47;
        let yr = y / 1.0;
        let zr = z / 1.088_83;

        let f = |t: f64| -> f64 {
            const EPSILON: f64 = 216.0 / 24_389.0;
            const KAPPA: f64 = 24_389.0 / 27.0;
            if t > EPSILON {
                t.cbrt()
            } else {
                (KAPPA * t + 16.0) / 116.0
            }
        };

        let fx = f(xr);
        let fy = f(yr);
        let fz = f(zr);

        Self {
            l: (116.0 * fy - 16.0) as f32,
            a: (500.0 * (fx - fy)) as f32,
            b: (200.0 * (fy - fz)) as f32,
        }
    }

    /// CIE76 colour difference; the same metric the T03 harness reports.
    pub fn delta_e76(self, other: Self) -> f32 {
        let dl = self.l - other.l;
        let da = self.a - other.a;
        let db = self.b - other.b;
        (dl * dl + da * da + db * db).sqrt()
    }
}

/// CIE76 difference between two sRGB colours.
pub fn delta_e76(a: Srgba8, b: Srgba8) -> f32 {
    Lab::from_srgb(a).delta_e76(Lab::from_srgb(b))
}

/// Relative luminance used by the contrast helper.
pub fn relative_luminance(color: Srgba8) -> f32 {
    0.212_6 * color.linear_r() + 0.715_2 * color.linear_g() + 0.072_2 * color.linear_b()
}

/// WCAG contrast ratio between two opaque colours.
pub fn contrast_ratio(a: Srgba8, b: Srgba8) -> f32 {
    let la = relative_luminance(a);
    let lb = relative_luminance(b);
    let (hi, lo) = if la >= lb { (la, lb) } else { (lb, la) };
    (hi + 0.05) / (lo + 0.05)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hex_round_trip() {
        assert_eq!(Srgba8::from_hex("#ff8800"), Some(Srgba8::rgb(255, 136, 0)));
        assert_eq!(
            Srgba8::from_hex("00ff0080"),
            Some(Srgba8::new(0, 255, 0, 128))
        );
        assert_eq!(Srgba8::from_hex("#12345"), None);
        assert_eq!(Srgba8::from_hex("#gg0000"), None);
    }

    #[test]
    fn white_and_black_lab() {
        let white = Lab::from_srgb(Srgba8::WHITE);
        assert!((white.l - 100.0).abs() < 0.05);
        assert!(white.a.abs() < 0.05);
        assert!(white.b.abs() < 0.05);

        let black = Lab::from_srgb(Srgba8::BLACK);
        assert!(black.l.abs() < 0.05);
    }

    #[test]
    fn delta_e_is_zero_for_identical_and_large_for_inverse() {
        assert_eq!(delta_e76(Srgba8::WHITE, Srgba8::WHITE), 0.0);
        assert!(delta_e76(Srgba8::WHITE, Srgba8::BLACK) > 90.0);
    }

    #[test]
    fn linear_round_trip_matches_table() {
        for value in [0, 1, 2, 10, 64, 128, 200, 254, 255] {
            let linear = srgb_to_linear(value);
            assert_eq!(linear_to_srgb(linear), value);
        }
    }

    #[test]
    fn contrast_white_black_is_21() {
        let ratio = contrast_ratio(Srgba8::WHITE, Srgba8::BLACK);
        assert!((ratio - 21.0).abs() < 0.05, "ratio = {ratio}");
    }
}
