//! Second-order spring-damper needle physics, peak hold and limiter shiver.
//!
//! Ported from the "İkinci Dereceden Yay-Damper İbre Fiziği" block of
//! `stepPhysics120Hz`:
//!
//! ```text
//! omega_n = 42 rad/s, zeta = 0.88, semi-implicit Euler in 2 ms substeps
//! bounce amp -> 150 rpm with tau 35 ms while on the limiter, tau 140 ms off
//! out rpm = clamp(displayed + amp*sin(2*pi*11*t), 0, rev_limiter + 250)
//! ```

use crate::bike::PI;

const OMEGA_N: f64 = 42.0;
const ZETA: f64 = 0.88;
const SUBSTEP_SEC: f64 = 0.002;
const LIMITER_BOUNCE_RPM: f64 = 150.0;
const BOUNCE_ATTACK_SEC: f64 = 0.035;
const BOUNCE_RELEASE_SEC: f64 = 0.140;
const SHIVER_HZ: f64 = 11.0;
const PEAK_HOLD_SEC: f64 = 1.8;
const PEAK_HOLD_DECAY_RPM_PER_SEC: f64 = 2800.0;
const SHIFT_ANIM_SEC: f64 = 0.160;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct NeedleFrame {
    pub displayed_rpm: f64,
    pub output_rpm: f64,
    pub rpm_derivative_per_sec: f64,
    pub peak_hold_rpm: f64,
    pub shift_anim_progress: f64,
    pub limiter_bounce_active: bool,
}

#[derive(Debug, Clone)]
pub struct Needle {
    pub rpm: f64,
    pub velocity: f64,
    pub bounce_amp_rpm: f64,
    pub filtered_derivative: f64,
    pub peak_hold_rpm: f64,
    peak_hold_timer_sec: f64,
    pub shift_anim_progress: f64,
}

impl Needle {
    pub fn new(idle_rpm: f64) -> Self {
        Self {
            rpm: idle_rpm,
            velocity: 0.0,
            bounce_amp_rpm: 0.0,
            filtered_derivative: 0.0,
            peak_hold_rpm: idle_rpm,
            peak_hold_timer_sec: 0.0,
            shift_anim_progress: 1.0,
        }
    }

    /// A gear change restarts the digit transition animation.
    pub fn restart_shift_animation(&mut self) {
        self.shift_anim_progress = 0.0;
    }

    /// An upshift hangs the last peak line for another 1.8 s so the needle's
    /// fall after the shift stays visible (C++ `registerGearChange`, section
    /// 4.6). `rpm` is the rpm that was displayed when the shift was decided.
    pub fn refresh_peak_hold(&mut self, rpm: f64) {
        self.peak_hold_rpm = self.peak_hold_rpm.max(rpm);
        self.peak_hold_timer_sec = PEAK_HOLD_SEC;
    }

    pub fn update(
        &mut self,
        dt: f64,
        target_rpm: f64,
        hitting_rev_limiter: bool,
        rev_limiter_rpm: f64,
        timestamp_nanos: i64,
    ) -> NeedleFrame {
        let dt = dt.clamp(0.001, 0.050);
        let prev_rpm = self.rpm;

        // Substepping keeps omega_n * h << 2 even during a 50 ms frame hitch.
        let substeps = ((dt / SUBSTEP_SEC).ceil() as i32).max(1);
        let h = dt / substeps as f64;
        for _ in 0..substeps {
            let error = target_rpm - self.rpm;
            let accel = (OMEGA_N * OMEGA_N * error) - (2.0 * ZETA * OMEGA_N * self.velocity);
            self.velocity += accel * h;
            self.rpm += self.velocity * h;
        }
        self.rpm = self.rpm.max(0.0);

        let limiter_bounce_active = hitting_rev_limiter || self.rpm >= rev_limiter_rpm - 80.0;
        let bounce_target = if limiter_bounce_active {
            LIMITER_BOUNCE_RPM
        } else {
            0.0
        };
        let tau = if limiter_bounce_active {
            BOUNCE_ATTACK_SEC
        } else {
            BOUNCE_RELEASE_SEC
        };
        let alpha = (dt / tau).clamp(0.0, 1.0);
        self.bounce_amp_rpm += (bounce_target - self.bounce_amp_rpm) * alpha;

        let instant_derivative = (self.rpm - prev_rpm) / dt;
        self.filtered_derivative = 0.82 * self.filtered_derivative + 0.18 * instant_derivative;

        if self.rpm >= self.peak_hold_rpm {
            self.peak_hold_rpm = self.rpm;
            self.peak_hold_timer_sec = PEAK_HOLD_SEC;
        } else if self.peak_hold_timer_sec > 0.0 {
            self.peak_hold_timer_sec -= dt;
        } else {
            self.peak_hold_rpm = self
                .rpm
                .max(self.peak_hold_rpm - PEAK_HOLD_DECAY_RPM_PER_SEC * dt);
        }

        if self.shift_anim_progress < 1.0 {
            self.shift_anim_progress = (self.shift_anim_progress + dt / SHIFT_ANIM_SEC).min(1.0);
        }

        let shiver = if limiter_bounce_active {
            self.bounce_amp_rpm * (timestamp_nanos as f64 * 1e-9 * 2.0 * PI * SHIVER_HZ).sin()
        } else {
            0.0
        };
        let output_rpm = (self.rpm + shiver).clamp(0.0, rev_limiter_rpm + 250.0);

        NeedleFrame {
            displayed_rpm: self.rpm,
            output_rpm,
            rpm_derivative_per_sec: self.filtered_derivative,
            peak_hold_rpm: self.peak_hold_rpm,
            shift_anim_progress: self.shift_anim_progress,
            limiter_bounce_active,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn converges_without_overshoot_beyond_two_percent() {
        let mut needle = Needle::new(1450.0);
        let mut peak = 0.0f64;
        let target = 9000.0;
        for step in 0..150 {
            let frame = needle.update(0.004, target, false, 10_500.0, step * 4_000_000);
            peak = peak.max(frame.displayed_rpm);
        }
        assert!((needle.rpm - target).abs() < 30.0);
        assert!(peak <= target * 1.02, "needle overshot to {peak}");
    }

    #[test]
    fn a_slow_target_step_does_not_go_negative() {
        let mut needle = Needle::new(9000.0);
        for step in 0..100 {
            needle.update(0.004, 0.0, false, 10_500.0, step * 4_000_000);
        }
        assert!(needle.rpm >= 0.0);
    }

    #[test]
    fn limiter_bounce_reaches_amplitude_then_decays() {
        let mut needle = Needle::new(10_400.0);
        for step in 0..100 {
            needle.update(0.002, 10_500.0, true, 10_500.0, step * 2_000_000);
        }
        assert!(needle.bounce_amp_rpm > 120.0);
        for step in 0..400 {
            needle.update(0.002, 7000.0, false, 10_500.0, step * 2_000_000);
        }
        assert!(needle.bounce_amp_rpm < 5.0);
    }

    #[test]
    fn output_is_clamped_above_the_limiter_only_by_250() {
        let mut needle = Needle::new(10_500.0);
        let frame = needle.update(0.004, 20_000.0, true, 10_500.0, 1);
        assert!(frame.output_rpm <= 10_750.0);
    }

    #[test]
    fn peak_hold_holds_then_decays() {
        let mut needle = Needle::new(1450.0);
        let mut frame = needle.update(0.004, 9000.0, false, 10_500.0, 0);
        for step in 0..200 {
            frame = needle.update(0.004, 9000.0, false, 10_500.0, step);
        }
        assert!(frame.peak_hold_rpm > 8800.0);

        let mut elapsed = 0.0;
        while elapsed < 1.7 {
            frame = needle.update(0.004, 4000.0, false, 10_500.0, 0);
            elapsed += 0.004;
        }
        assert!(
            frame.peak_hold_rpm > 7000.0,
            "peak decayed too early: {}",
            frame.peak_hold_rpm
        );

        for _ in 0..1000 {
            frame = needle.update(0.004, 4000.0, false, 10_500.0, 0);
        }
        assert!(frame.peak_hold_rpm <= 4000.5);
    }

    #[test]
    fn refresh_peak_hold_rearms_the_timer_and_lifts_the_peak() {
        let mut needle = Needle::new(9000.0);
        // Burn the timer out so the peak line is free to fall again.
        for step in 0..1000 {
            needle.update(0.004, 4000.0, false, 10_500.0, step);
        }
        assert!(needle.peak_hold_rpm <= 4000.5);

        // An upshift at 6000 rpm re-arms the hold for a full 1.8 s.
        needle.rpm = 6000.0;
        needle.refresh_peak_hold(needle.rpm);
        assert!((needle.peak_hold_rpm - 6000.0).abs() < 1e-9);
        assert!((needle.peak_hold_timer_sec - PEAK_HOLD_SEC).abs() < 1e-9);

        // The peak line does not decay while the needle falls after the shift.
        let mut frame = needle.update(0.004, 2000.0, false, 10_500.0, 0);
        let mut elapsed = 0.004;
        while elapsed < 1.7 {
            frame = needle.update(0.004, 2000.0, false, 10_500.0, 0);
            elapsed += 0.004;
        }
        assert!(
            (frame.peak_hold_rpm - 6000.0).abs() < 1e-9,
            "peak hold decayed before its 1.8 s: {}",
            frame.peak_hold_rpm
        );

        // Past 1.8 s it decays again.
        for _ in 0..100 {
            frame = needle.update(0.004, 2000.0, false, 10_500.0, 0);
        }
        assert!(frame.peak_hold_rpm < 6000.0);
    }

    #[test]
    fn substeps_stay_stable_on_a_long_frame() {
        let mut needle = Needle::new(1450.0);
        let frame = needle.update(0.050, 9000.0, false, 10_500.0, 0);
        assert!(frame.displayed_rpm.is_finite());
        assert!(frame.displayed_rpm < 9000.0);
    }
}
