//! Ambient-light backlight curve with hysteresis and a 500 ms cross-fade.
//!
//! G-lane realism item 9. The ported engine already decides day/night at 45 lux
//! (`update_ambient_light`), but a real cluster does not snap: the backlight
//! dims over half a second and the switch has hysteresis, otherwise a shadow
//! under a bridge flips the whole dashboard twice.

/// Below this, the night theme is requested (the C++ engine's threshold).
pub const NIGHT_LUX: f32 = 45.0;
/// The night theme only releases above this, giving 10 lux of hysteresis.
pub const DAY_LUX: f32 = 55.0;
/// Full cross-fade time for the theme and the backlight.
pub const FADE_SEC: f32 = 0.5;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct BacklightFrame {
    /// 0 = full day, 1 = full night. Same sign as `night_mode_factor` in
    /// `TelemetryFrame`; naming it `night_*` avoids the inversion bug that a
    /// `day_factor` invites when it reaches the renderer.
    pub night_factor: f32,
    /// Panel brightness, 0.25..1.0. Never fully dark: the rider must still read
    /// the cluster at night.
    pub brightness: f32,
    /// Smoothed ambient light, lux.
    pub lux: f32,
    pub is_night: bool,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct BacklightModel {
    /// Low-passed lux.
    pub lux: f32,
    pub night_factor: f32,
    pub is_night: bool,
    /// Time constant of the light sensor filter.
    pub sensor_tau_sec: f32,
}

impl Default for BacklightModel {
    fn default() -> Self {
        Self {
            lux: 500.0,
            night_factor: 0.0,
            is_night: false,
            sensor_tau_sec: 0.25,
        }
    }
}

impl BacklightModel {
    pub fn new(lux: f32) -> Self {
        let lux = sanitize_lux(lux);
        let night = lux < NIGHT_LUX;
        Self {
            lux,
            night_factor: if night { 1.0 } else { 0.0 },
            is_night: night,
            ..Default::default()
        }
    }

    /// Maps smoothed lux to panel brightness. Log-ish, because human vision and
    /// every ambient sensor in a phone are log-ish; clamped so the panel is
    /// never unreadable.
    pub fn brightness_for(lux: f32) -> f32 {
        let lux = sanitize_lux(lux);
        let decades = (lux.max(5.0).log10() - 1.0) / 2.4; // 10 lx -> 0, 2 500 lx -> 1
        (0.28 + 0.72 * decades.clamp(0.0, 1.0)).clamp(0.25, 1.0)
    }

    pub fn step(&mut self, dt_sec: f32, raw_lux: f32) -> BacklightFrame {
        let dt = if dt_sec.is_finite() {
            dt_sec.clamp(0.001, 0.25)
        } else {
            0.001
        };
        let raw = sanitize_lux(raw_lux);

        // Sensor low-pass: a tunnel entrance is a ramp, not a step.
        let alpha = (dt / self.sensor_tau_sec.max(0.01)).clamp(0.0, 1.0);
        self.lux += (raw - self.lux) * alpha;

        // Theme hysteresis on the raw reading, not the filtered one, so the
        // decision is not delayed by the filter.
        if self.is_night {
            if raw >= DAY_LUX {
                self.is_night = false;
            }
        } else if raw < NIGHT_LUX {
            self.is_night = true;
        }

        let target = if self.is_night { 1.0 } else { 0.0 };
        let fade_step = dt / FADE_SEC;
        if self.night_factor < target {
            self.night_factor = (self.night_factor + fade_step).min(target);
        } else if self.night_factor > target {
            self.night_factor = (self.night_factor - fade_step).max(target);
        }

        // Blend the panel brightness between its day and night curves by the
        // theme factor so the dimming and the colour change happen together.
        let day_brightness = Self::brightness_for(self.lux);
        let night_brightness =
            (0.28 + 0.22 * (self.lux / NIGHT_LUX).clamp(0.0, 1.0)).clamp(0.25, 0.5);
        let brightness = day_brightness + (night_brightness - day_brightness) * self.night_factor;

        BacklightFrame {
            night_factor: self.night_factor,
            brightness,
            lux: self.lux,
            is_night: self.is_night,
        }
    }
}

fn sanitize_lux(lux: f32) -> f32 {
    if lux.is_finite() {
        lux.clamp(0.0, 100_000.0)
    } else {
        500.0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn night_needs_darkness_and_day_needs_light() {
        let mut model = BacklightModel::new(500.0);
        let mut frame = model.step(0.05, 10.0);
        assert!(frame.is_night);
        for _ in 0..20 {
            frame = model.step(0.05, 10.0);
        }
        assert!((frame.night_factor - 1.0).abs() < 1e-6);
        assert!(frame.brightness >= 0.25 && frame.brightness <= 0.5);

        for _ in 0..20 {
            frame = model.step(0.05, 800.0);
        }
        assert!(!frame.is_night);
        assert!((frame.night_factor - 0.0).abs() < 1e-6);
        assert!(frame.brightness > 0.7);
    }

    #[test]
    fn a_value_between_the_thresholds_keeps_the_current_theme() {
        let mut model = BacklightModel::new(500.0);
        for _ in 0..5 {
            model.step(0.05, 50.0); // 45..55: no change from day
        }
        assert!(!model.is_night);

        let mut dark = BacklightModel::new(30.0);
        for _ in 0..5 {
            dark.step(0.05, 50.0);
        }
        assert!(dark.is_night);
    }

    #[test]
    fn the_cross_fade_takes_half_a_second() {
        let mut model = BacklightModel::new(500.0);
        let mut frame = model.step(0.05, 0.0); // start the fade
        assert!((frame.night_factor - 0.1).abs() < 0.11);
        for _ in 0..9 {
            frame = model.step(0.05, 0.0);
        }
        assert!((frame.night_factor - 1.0).abs() < 1e-6);
    }

    #[test]
    fn brightness_is_monotonic_and_bounded() {
        let mut previous = 0.0;
        for lux in [0.0, 5.0, 20.0, 45.0, 100.0, 500.0, 5_000.0, 90_000.0] {
            let b = BacklightModel::brightness_for(lux);
            assert!((0.25..=1.0).contains(&b));
            assert!(b >= previous - 1e-6, "brightness fell at {lux} lx");
            previous = b;
        }
    }

    #[test]
    fn hostile_light_reads_as_daylight() {
        let mut model = BacklightModel::new(f32::NAN);
        let frame = model.step(f32::INFINITY, f32::NEG_INFINITY);
        assert!(frame.brightness.is_finite());
        assert!(frame.night_factor.is_finite());
    }
}
