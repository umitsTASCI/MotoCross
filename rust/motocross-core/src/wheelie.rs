//! Road-slope compensated wheelie state machine.
//!
//! Ported from the "Teker Dereğe Ölçer" block of `stepPhysics120Hz`:
//! the road gradient is tracked while the front wheel is down and frozen the
//! instant lift-off is detected, so a steep uphill is never read as a wheelie.

/// Lift-off needs forward motion; below this the pitch is just the mount.
const MIN_SPEED_MS: f64 = 1.8;
/// A pitch rate above ~12 deg/s is a lift-off, not a slowly changing gradient.
const SLOPE_RATE_LIMIT_RAD_SEC: f64 = 0.21;
const SLOPE_TAU_SEC: f64 = 2.5;
const MAX_WHEELIE_DEG: f64 = 72.0;
/// The landing summary card stays 3.2 s on screen.
const SUMMARY_HOLD_SEC: f64 = 3.2;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct WheelieSettings {
    pub enabled: bool,
    pub enter_deg: f64,
    pub exit_deg: f64,
}

impl Default for WheelieSettings {
    fn default() -> Self {
        Self {
            enabled: true,
            enter_deg: 5.0,
            exit_deg: 3.8,
        }
    }
}

impl WheelieSettings {
    pub fn sanitized(mut self) -> Self {
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };
        self.enter_deg = finite(self.enter_deg, 5.0).clamp(2.0, 20.0);
        self.exit_deg = finite(self.exit_deg, 3.8).clamp(1.0, self.enter_deg - 0.2);
        self
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct WheelieFrame {
    pub active: bool,
    pub summary_visible: bool,
    pub angle_deg: f64,
    pub duration_sec: f64,
    pub distance_m: f64,
    pub max_angle_deg: f64,
    pub longest_duration_sec: f64,
    pub longest_distance_m: f64,
}

#[derive(Debug, Clone)]
pub struct WheelieAnalyzer {
    pub settings: WheelieSettings,
    road_slope_baseline_rad: f64,
    prev_pitch_rad: f64,
    active: bool,
    duration_sec: f64,
    distance_m: f64,
    peak_angle_deg: f64,
    max_angle_deg: f64,
    longest_duration_sec: f64,
    longest_distance_m: f64,
    summary_hold_sec: f64,
}

impl Default for WheelieAnalyzer {
    fn default() -> Self {
        Self::new(WheelieSettings::default())
    }
}

impl WheelieAnalyzer {
    pub fn new(settings: WheelieSettings) -> Self {
        Self {
            settings: settings.sanitized(),
            road_slope_baseline_rad: 0.0,
            prev_pitch_rad: 0.0,
            active: false,
            duration_sec: 0.0,
            distance_m: 0.0,
            peak_angle_deg: 0.0,
            max_angle_deg: 0.0,
            longest_duration_sec: 0.0,
            longest_distance_m: 0.0,
            summary_hold_sec: 0.0,
        }
    }

    /// Turning the analyzer off ends a running wheelie immediately; records stay.
    pub fn set_settings(&mut self, settings: WheelieSettings) {
        self.settings = settings.sanitized();
        if !self.settings.enabled {
            self.active = false;
            self.summary_hold_sec = 0.0;
            self.duration_sec = 0.0;
            self.distance_m = 0.0;
            self.peak_angle_deg = 0.0;
        }
    }

    pub fn frame(&self) -> WheelieFrame {
        WheelieFrame {
            active: self.active,
            summary_visible: self.active || self.summary_hold_sec > 0.0,
            angle_deg: if self.active || self.summary_hold_sec > 0.0 {
                self.peak_angle_deg
            } else {
                0.0
            },
            duration_sec: self.duration_sec,
            distance_m: self.distance_m,
            max_angle_deg: self.max_angle_deg,
            longest_duration_sec: self.longest_duration_sec,
            longest_distance_m: self.longest_distance_m,
        }
    }

    pub fn update(&mut self, dt: f64, speed_ms: f64, pitch_rad: f64) -> WheelieFrame {
        let dt = dt.clamp(0.001, 0.050);
        let speed = if speed_ms.is_finite() {
            speed_ms.max(0.0)
        } else {
            0.0
        };
        let pitch = if pitch_rad.is_finite() {
            pitch_rad
        } else {
            0.0
        };

        let pitch_rate = (pitch - self.prev_pitch_rad) / dt;
        self.prev_pitch_rad = pitch;

        if !self.active && pitch_rate.abs() < SLOPE_RATE_LIMIT_RAD_SEC {
            let alpha = (dt / SLOPE_TAU_SEC).clamp(0.0, 0.05);
            self.road_slope_baseline_rad =
                (1.0 - alpha) * self.road_slope_baseline_rad + alpha * pitch;
        }

        let raw_deg = (pitch - self.road_slope_baseline_rad) * (180.0 / std::f64::consts::PI);
        let clean_deg = raw_deg.clamp(0.0, MAX_WHEELIE_DEG);
        let can_wheelie = self.settings.enabled && speed >= MIN_SPEED_MS;

        if !self.active {
            if can_wheelie && clean_deg >= self.settings.enter_deg {
                self.active = true;
                self.duration_sec = dt;
                self.distance_m = speed * dt;
                self.peak_angle_deg = clean_deg;
                self.summary_hold_sec = SUMMARY_HOLD_SEC;
                self.max_angle_deg = self.max_angle_deg.max(clean_deg);
                self.longest_duration_sec = self.longest_duration_sec.max(self.duration_sec);
                self.longest_distance_m = self.longest_distance_m.max(self.distance_m);
            } else if self.summary_hold_sec > 0.0 {
                self.summary_hold_sec = (self.summary_hold_sec - dt).max(0.0);
            }
        } else if can_wheelie && clean_deg >= self.settings.exit_deg {
            self.duration_sec += dt;
            self.distance_m += speed * dt;
            self.peak_angle_deg = self.peak_angle_deg.max(clean_deg);
            self.max_angle_deg = self.max_angle_deg.max(clean_deg);
            self.longest_duration_sec = self.longest_duration_sec.max(self.duration_sec);
            self.longest_distance_m = self.longest_distance_m.max(self.distance_m);
            self.summary_hold_sec = SUMMARY_HOLD_SEC;
        } else {
            self.active = false;
        }

        self.frame()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_gentle_uphill_is_not_a_wheelie() {
        let mut analyzer = WheelieAnalyzer::default();
        let uphill = 0.12; // ~6.9 deg road gradient, entered over 2 s
        let mut frame = analyzer.frame();
        for step in 0..500 {
            let pitch = (step as f64 / 500.0) * uphill;
            frame = analyzer.update(0.004, 20.0, pitch);
        }
        for _ in 0..300 {
            frame = analyzer.update(0.004, 20.0, uphill);
        }
        assert!(!frame.active, "a steady gradient must become the baseline");
    }

    #[test]
    fn a_real_lift_off_starts_and_ends_with_hysteresis() {
        let mut analyzer = WheelieAnalyzer::default();
        let mut frame = analyzer.frame();
        for _ in 0..300 {
            frame = analyzer.update(0.004, 20.0, 0.0);
        }
        assert!(!frame.active);

        // Suddenly pitch up to ~14 deg: the baseline is frozen and the wheelie starts.
        for _ in 0..60 {
            frame = analyzer.update(0.004, 20.0, 0.25);
        }
        assert!(frame.active);
        assert!(frame.angle_deg > 8.0);
        assert!(frame.duration_sec > 0.2);
        assert!(frame.distance_m > 4.0);

        // Settle between exit (3.8) and enter (5.0): still active (hysteresis).
        for _ in 0..10 {
            frame = analyzer.update(0.004, 20.0, 0.075);
        }
        assert!(frame.active);

        for _ in 0..20 {
            frame = analyzer.update(0.004, 20.0, 0.0);
        }
        assert!(!frame.active);
        assert!(frame.summary_visible);
        assert!(frame.duration_sec > 0.2);
    }

    #[test]
    fn lift_off_needs_forward_motion() {
        let mut analyzer = WheelieAnalyzer::default();
        let mut frame = analyzer.frame();
        for _ in 0..100 {
            frame = analyzer.update(0.004, 0.5, 0.4);
        }
        assert!(!frame.active);
    }

    #[test]
    fn disabling_ends_a_running_wheelie_and_keeps_records() {
        let mut analyzer = WheelieAnalyzer::default();
        let mut frame = analyzer.frame();
        for _ in 0..100 {
            frame = analyzer.update(0.004, 20.0, 0.3);
        }
        assert!(frame.active);
        let longest = frame.longest_duration_sec;
        assert!(longest > 0.0);

        analyzer.set_settings(WheelieSettings {
            enabled: false,
            ..Default::default()
        });
        let frame = analyzer.frame();
        assert!(!frame.active);
        assert!(!frame.summary_visible);
        assert!((frame.longest_duration_sec - longest).abs() < 1e-9);
    }

    #[test]
    fn slope_is_frozen_while_the_front_wheel_is_up() {
        let mut analyzer = WheelieAnalyzer::default();
        // Accelerate up a ramp while the wheelie is active: the baseline must
        // not follow the pitch, otherwise the angle would read zero.
        let mut frame = analyzer.update(0.004, 20.0, 0.30);
        for step in 1..60 {
            let pitch = 0.30 + step as f64 * 0.004; // ~57 deg/s
            frame = analyzer.update(0.004, 20.0, pitch);
        }
        assert!(frame.active);
        assert!(frame.angle_deg > 10.0);
    }
}
