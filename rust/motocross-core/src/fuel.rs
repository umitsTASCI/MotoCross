//! Fuel level: consumption, damping, reserve and cornering slosh.
//!
//! G-lane realism item 6. A real fuel gauge is heavily damped (otherwise every
//! brake application swings it), drops to RES at roughly 12 % of the tank and
//! is famously non-linear at the bottom. This model is deliberately separate
//! from the ported physics so it cannot move the parity golden.

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct FuelModel {
    pub capacity_l: f64,
    pub level_l: f64,
    /// Damped value the gauge shows, percent.
    pub displayed_percent: f64,
    pub reserve_fraction: f64,
    /// Low-pass time constant for the gauge, seconds.
    pub damping_tau_sec: f64,
    /// Idle consumption, litres per hour.
    pub idle_l_per_hour: f64,
    /// Litres per 100 km at 50 % load.
    pub consumption_l_per_100km: f64,
}

impl Default for FuelModel {
    fn default() -> Self {
        Self {
            capacity_l: 14.0,
            level_l: 14.0,
            displayed_percent: 100.0,
            reserve_fraction: 0.12,
            damping_tau_sec: 3.0,
            idle_l_per_hour: 0.55,
            consumption_l_per_100km: 4.5,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct FuelFrame {
    pub percent: f64,
    pub displayed_percent: f64,
    pub litres: f64,
    pub reserve: bool,
    /// The slosh the gauge is hiding right now, percent.
    pub slosh_percent: f64,
    pub empty: bool,
}

impl FuelModel {
    pub fn new(capacity_l: f64, level_l: f64) -> Self {
        let capacity = if capacity_l.is_finite() {
            capacity_l.clamp(1.0, 40.0)
        } else {
            14.0
        };
        let level = if level_l.is_finite() {
            level_l.clamp(0.0, capacity)
        } else {
            capacity
        };
        Self {
            capacity_l: capacity,
            level_l: level,
            displayed_percent: level / capacity * 100.0,
            ..Default::default()
        }
    }

    pub fn percent(&self) -> f64 {
        (self.level_l / self.capacity_l.max(1.0) * 100.0).clamp(0.0, 100.0)
    }

    pub fn refuel(&mut self, litres: f64) {
        if litres.is_finite() && litres > 0.0 {
            self.level_l = (self.level_l + litres).min(self.capacity_l);
        }
    }

    /// `load` 0..1, `lean_rad` the live lean angle (positive = right).
    pub fn step(
        &mut self,
        dt_sec: f64,
        speed_ms: f64,
        load: f64,
        lean_rad: f64,
        lights_on: bool,
    ) -> FuelFrame {
        let dt = if dt_sec.is_finite() {
            dt_sec.clamp(0.001, 1.0)
        } else {
            0.001
        };
        let speed = if speed_ms.is_finite() {
            speed_ms.max(0.0)
        } else {
            0.0
        };
        let load = if load.is_finite() {
            load.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let lean = if lean_rad.is_finite() {
            lean_rad.clamp(-1.2, 1.2)
        } else {
            0.0
        };

        let speed_kmh = speed * 3.6;
        let per_hour =
            self.idle_l_per_hour + speed_kmh * self.consumption_l_per_100km / 100.0 * (0.5 + load);
        let lights_penalty = if lights_on { 0.04 } else { 0.0 };
        self.level_l = (self.level_l - (per_hour + lights_penalty) / 3600.0 * dt).max(0.0);

        // Cornering slosh: the float swings, the gauge lags. Bounded so the
        // reading can never invert the reserve warning.
        let slosh = (lean * 6.0).clamp(-3.0, 3.0);
        let target = (self.percent() + slosh).clamp(0.0, 100.0);
        let alpha = (dt / self.damping_tau_sec.max(0.1)).clamp(0.0, 1.0);
        self.displayed_percent += (target - self.displayed_percent) * alpha;

        let percent = self.percent();
        FuelFrame {
            percent,
            displayed_percent: self.displayed_percent,
            litres: self.level_l,
            reserve: percent <= self.reserve_fraction * 100.0,
            slosh_percent: slosh,
            empty: percent <= 0.01,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_full_tank_reads_one_hundred_percent() {
        let mut fuel = FuelModel::new(14.0, 14.0);
        assert!((fuel.percent() - 100.0).abs() < 1e-9);
        let frame = fuel.step(0.0, 0.0, 0.0, 0.0, false);
        assert!(!frame.reserve);
        assert!(!frame.empty);
    }

    #[test]
    fn an_hour_at_108_kmh_burns_a_realistic_amount() {
        let mut fuel = FuelModel::default();
        let mut frame = fuel.step(0.0, 0.0, 0.0, 0.0, false);
        for _ in 0..3600 {
            frame = fuel.step(1.0, 30.0, 0.5, 0.0, false);
        }
        let burned = 14.0 - frame.litres;
        assert!(
            (4.0..7.5).contains(&burned),
            "burned {burned:.2} L in an hour"
        );
    }

    #[test]
    fn reserve_warns_below_twelve_percent() {
        let mut fuel = FuelModel::new(14.0, 1.6);
        let frame = fuel.step(1.0, 20.0, 0.3, 0.0, false);
        assert!(frame.reserve);
        assert!((frame.percent - 11.43).abs() < 0.2);
    }

    #[test]
    fn the_gauge_is_damped_not_instantaneous() {
        let mut fuel = FuelModel::new(14.0, 7.0);
        fuel.displayed_percent = 100.0;
        let frame = fuel.step(1.0, 20.0, 0.0, 0.0, false);
        // A full 50-point step must not arrive in one second.
        assert!(frame.displayed_percent > 60.0);
        assert!(frame.displayed_percent < 90.0);
    }

    #[test]
    fn slosh_is_bounded_and_symmetric() {
        let mut fuel = FuelModel::new(14.0, 7.0);
        let right = fuel.step(0.1, 20.0, 0.2, 1.2, false);
        let left = fuel.step(0.1, 20.0, 0.2, -1.2, false);
        assert!((right.slosh_percent - 3.0).abs() < 1e-9);
        assert!((left.slosh_percent + 3.0).abs() < 1e-9);
    }

    #[test]
    fn the_tank_never_goes_negative_or_overfills() {
        let mut fuel = FuelModel::new(14.0, 0.01);
        for _ in 0..10_000 {
            fuel.step(1.0, 60.0, 1.0, 0.4, true);
        }
        assert_eq!(fuel.level_l, 0.0);
        assert!(fuel.percent() >= 0.0);

        fuel.refuel(99.0);
        assert!((fuel.level_l - 14.0).abs() < 1e-9);
    }
}
