//! Coolant temperature and cold-start fast idle.
//!
//! G-lane realism item 1 and 5 from `docs/RUST_MIGRATION.md`: a real cluster
//! does not sit at 88 °C from the first second, and a cold engine idles high.
//! Both models are standalone and side-effect free so they can be enabled per
//! build without moving the ported C++ behaviour or the golden replay.

/// Celsius. A real coolant gauge has no useful resolution below ambient.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ThermalModel {
    pub ambient_c: f64,
    pub coolant_c: f64,
    pub fan_on: bool,
    /// Equilibrium coolant temperature at full load in still air.
    pub operating_c: f64,
    /// Time constant warming up, seconds.
    pub tau_heat_sec: f64,
    /// Time constant cooling down, seconds.
    pub tau_cool_sec: f64,
    pub fan_on_c: f64,
    pub fan_off_c: f64,
    pub warn_c: f64,
}

impl Default for ThermalModel {
    fn default() -> Self {
        Self {
            ambient_c: 22.0,
            coolant_c: 22.0,
            fan_on: false,
            operating_c: 88.0,
            tau_heat_sec: 90.0,
            tau_cool_sec: 240.0,
            fan_on_c: 100.0,
            fan_off_c: 95.0,
            warn_c: 105.0,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TempZone {
    /// Below 50 °C: the gauge has barely moved off its rest position.
    Cold,
    Normal,
    /// 100-105 °C: fan running, gauge near the top of its arc.
    Warm,
    /// At or above the warning threshold.
    Hot,
}

impl ThermalModel {
    pub fn new(ambient_c: f64) -> Self {
        let ambient = if ambient_c.is_finite() {
            ambient_c.clamp(-30.0, 50.0)
        } else {
            22.0
        };
        Self {
            ambient_c: ambient,
            coolant_c: ambient,
            ..Default::default()
        }
    }

    pub fn zone(&self) -> TempZone {
        if self.coolant_c >= self.warn_c {
            TempZone::Hot
        } else if self.coolant_c >= self.fan_on_c {
            TempZone::Warm
        } else if self.coolant_c < 50.0 {
            TempZone::Cold
        } else {
            TempZone::Normal
        }
    }

    /// 0 = stone cold, 1 = at the warning threshold. The renderer maps this to
    /// the dial sweep, so the needle never jumps.
    pub fn normalized(&self) -> f64 {
        ((self.coolant_c - self.ambient_c) / (self.warn_c - self.ambient_c).max(1.0))
            .clamp(0.0, 1.0)
    }

    /// `load` is 0..1 (idle..full throttle); `speed_ms` gives airflow.
    pub fn step(&mut self, dt_sec: f64, load: f64, speed_ms: f64) {
        let dt = if dt_sec.is_finite() {
            dt_sec.clamp(0.001, 1.0)
        } else {
            0.001
        };
        let load = if load.is_finite() {
            load.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let speed = if speed_ms.is_finite() {
            speed_ms.max(0.0)
        } else {
            0.0
        };

        let equilibrium =
            self.ambient_c + (self.operating_c - self.ambient_c) * (0.78 + 0.22 * load);
        let tau = if load > 0.15 {
            self.tau_heat_sec
        } else {
            self.tau_cool_sec
        };
        // Airflow: a moving bike sheds heat faster than a parked one.
        let airflow = 1.0 + speed / 40.0;
        let alpha = (dt * airflow / tau.max(1.0)).clamp(0.0, 1.0);
        self.coolant_c += (equilibrium - self.coolant_c) * alpha;

        if self.fan_on {
            if self.coolant_c <= self.fan_off_c {
                self.fan_on = false;
            }
        } else if self.coolant_c >= self.fan_on_c {
            self.fan_on = true;
        }
        if self.fan_on {
            // The fan can pull the coolant a few degrees below the trip point.
            self.coolant_c -= 0.35 * dt;
        }

        self.coolant_c = self.coolant_c.clamp(self.ambient_c, 130.0);
    }
}

/// Cold-start fast idle. A fuel-injected bike flares to ~2 000 rpm for half a
/// second, then holds a fast idle while it warms.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ColdStart {
    pub elapsed_sec: f64,
    pub warmup_sec: f64,
    /// Extra rpm held while cold, tapering to zero at `warmup_sec`.
    pub fast_idle_rpm: f64,
    /// Extra rpm of the initial flare.
    pub flare_rpm: f64,
    pub flare_sec: f64,
}

impl Default for ColdStart {
    fn default() -> Self {
        Self {
            elapsed_sec: f64::INFINITY,
            warmup_sec: 20.0,
            fast_idle_rpm: 420.0,
            flare_rpm: 650.0,
            flare_sec: 0.6,
        }
    }
}

impl ColdStart {
    pub fn start(&mut self) {
        self.elapsed_sec = 0.0;
    }

    pub fn running(&self) -> bool {
        self.elapsed_sec < self.warmup_sec
    }

    pub fn step(&mut self, dt_sec: f64) {
        if self.elapsed_sec.is_finite() {
            let dt = if dt_sec.is_finite() {
                dt_sec.clamp(0.0, 1.0)
            } else {
                0.0
            };
            self.elapsed_sec += dt;
        }
    }

    /// Added to `idle_rpm` before the needle filter. Monotonically decreasing,
    /// exactly zero once warm.
    pub fn rpm_offset(&self) -> f64 {
        if !self.running() {
            return 0.0;
        }
        let progress = (self.elapsed_sec / self.warmup_sec).clamp(0.0, 1.0);
        let taper = self.fast_idle_rpm * (1.0 - progress).powf(1.5);
        let flare = self.flare_rpm * (-self.elapsed_sec / self.flare_sec).exp();
        taper + flare
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn coolant_warms_towards_the_operating_point_and_never_overshoots_it() {
        let mut thermal = ThermalModel::new(20.0);
        // Ten minutes at a steady part load: a real engine is fully warm by then.
        for _ in 0..6_000 {
            thermal.step(0.1, 0.6, 0.0);
        }
        assert!(thermal.coolant_c > 80.0);
        assert!(thermal.coolant_c <= thermal.operating_c + 1.0);
        assert!(!thermal.fan_on);
    }

    #[test]
    fn a_parked_hot_engine_cools_slower_than_a_moving_one() {
        let mut parked = ThermalModel {
            coolant_c: 100.0,
            fan_on: true,
            ..ThermalModel::new(20.0)
        };
        let mut moving = parked;
        for _ in 0..100 {
            parked.step(0.1, 0.0, 0.0);
            moving.step(0.1, 0.0, 30.0);
        }
        assert!(moving.coolant_c < parked.coolant_c);
    }

    #[test]
    fn the_fan_has_hysteresis_and_a_zone() {
        let mut thermal = ThermalModel {
            coolant_c: 100.5,
            ..ThermalModel::new(25.0)
        };
        thermal.step(1.0, 1.0, 0.0);
        assert!(thermal.fan_on, "fan must switch on at 100 C");
        assert_eq!(thermal.zone(), TempZone::Warm);
        for _ in 0..200 {
            thermal.step(0.1, 0.0, 0.0);
        }
        assert!(!thermal.fan_on, "fan must not chatter; it releases at 95 C");
    }

    #[test]
    fn a_runaway_engine_clamps_at_130_and_reports_hot() {
        let mut thermal = ThermalModel {
            coolant_c: 129.0,
            ..ThermalModel::new(30.0)
        };
        for _ in 0..100 {
            thermal.step(0.1, 1.0, 0.0);
        }
        assert!(thermal.coolant_c <= 130.0);
        assert_eq!(thermal.zone(), TempZone::Hot);
    }

    #[test]
    fn the_dial_fraction_is_bounded() {
        let mut thermal = ThermalModel::new(22.0);
        assert!((0.0..=1.0).contains(&thermal.normalized()));
        thermal.coolant_c = 200.0;
        assert_eq!(thermal.normalized(), 1.0);
    }

    #[test]
    fn cold_start_flares_then_tapers_to_nothing() {
        let mut cold = ColdStart::default();
        assert_eq!(cold.rpm_offset(), 0.0, "a warm engine has no fast idle");

        cold.start();
        let at_start = cold.rpm_offset();
        assert!(
            at_start > 900.0,
            "flare + fast idle should exceed 900 rpm, got {at_start}"
        );

        let mut previous = at_start;
        for _ in 0..2000 {
            cold.step(0.01);
            let offset = cold.rpm_offset();
            assert!(offset <= previous + 1e-9, "offset must never rise");
            previous = offset;
        }
        assert_eq!(cold.rpm_offset(), 0.0);
        assert!(!cold.running());
    }
}
