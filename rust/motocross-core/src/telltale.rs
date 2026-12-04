//! Tell-tale prove-out and lamp state.
//!
//! G-lane realism item 8. Every cluster in the 307-model catalogue lights all of
//! its tell-tales for about 1.5 s at ignition, then keeps only the ones that are
//! actually reporting a condition. Doing this in the engine (rather than in each
//! renderer) means the behaviour is identical on every dashboard and testable
//! without a device.

/// How long every lamp stays lit after the key turns.
pub const PROVE_OUT_SEC: f64 = 1.5;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct TellTaleStatus {
    pub oil_pressure_ok: bool,
    pub battery_ok: bool,
    pub coolant_hot: bool,
    pub fuel_reserve: bool,
    pub abs_fault: bool,
    pub tc_active: bool,
    pub neutral: bool,
    pub high_beam: bool,
    pub low_beam: bool,
    pub turn_left: bool,
    pub turn_right: bool,
    pub hazard: bool,
    pub shift_now: bool,
    pub check_engine: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TellTaleFrame {
    pub prove_out_active: bool,
    pub oil_pressure: bool,
    pub battery: bool,
    pub coolant: bool,
    pub fuel: bool,
    pub abs: bool,
    pub tc: bool,
    pub neutral: bool,
    pub high_beam: bool,
    pub low_beam: bool,
    pub turn_left: bool,
    pub turn_right: bool,
    pub check_engine: bool,
    /// Any red tell-tale lit: the cluster may dim the theme or chime.
    pub master_warning: bool,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TellTaleController {
    /// Remaining prove-out time; <= 0 means the lamps reflect reality.
    pub prove_out_remaining: f64,
    pub ignition_on: bool,
    /// A manual "lamp test" button (some bikes have one) runs the same prove-out.
    pub requested_test: bool,
}

impl Default for TellTaleController {
    fn default() -> Self {
        Self {
            prove_out_remaining: 0.0,
            ignition_on: false,
            requested_test: false,
        }
    }
}

impl TellTaleController {
    /// Key-on: start the prove-out. Called on the rising edge of ignition.
    pub fn ignition_on(&mut self) {
        if !self.ignition_on {
            self.ignition_on = true;
            self.prove_out_remaining = PROVE_OUT_SEC;
        }
    }

    pub fn ignition_off(&mut self) {
        self.ignition_on = false;
        self.prove_out_remaining = 0.0;
        self.requested_test = false;
    }

    pub fn run_lamp_test(&mut self) {
        if self.ignition_on {
            self.prove_out_remaining = PROVE_OUT_SEC;
        }
    }

    pub fn step(&mut self, dt_sec: f64, status: &TellTaleStatus) -> TellTaleFrame {
        let dt = if dt_sec.is_finite() {
            dt_sec.clamp(0.001, 1.0)
        } else {
            0.001
        };
        if self.requested_test && self.ignition_on {
            self.requested_test = false;
            self.prove_out_remaining = PROVE_OUT_SEC;
        }
        self.prove_out_remaining = (self.prove_out_remaining - dt).max(0.0);
        let prove_out = self.prove_out_remaining > 0.0;

        let all = prove_out;
        let frame = TellTaleFrame {
            prove_out_active: prove_out,
            oil_pressure: all || !status.oil_pressure_ok,
            battery: all || !status.battery_ok,
            coolant: all || status.coolant_hot,
            fuel: all || status.fuel_reserve,
            abs: all || status.abs_fault,
            tc: all || status.tc_active,
            neutral: all || status.neutral,
            high_beam: all || status.high_beam,
            low_beam: all || status.low_beam,
            turn_left: all || status.turn_left,
            turn_right: all || status.turn_right,
            check_engine: all || status.check_engine,
            master_warning: false,
        };
        TellTaleFrame {
            master_warning: frame.oil_pressure
                || frame.battery
                || frame.coolant
                || frame.abs
                || frame.check_engine,
            ..frame
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn healthy() -> TellTaleStatus {
        TellTaleStatus {
            oil_pressure_ok: true,
            battery_ok: true,
            neutral: true,
            low_beam: true,
            ..Default::default()
        }
    }

    #[test]
    fn every_lamp_lights_at_key_on_then_returns_to_reality() {
        let mut controller = TellTaleController::default();
        controller.ignition_on();
        let mut frame = controller.step(0.1, &healthy());
        assert!(frame.prove_out_active);
        assert!(frame.oil_pressure && frame.battery && frame.abs && frame.fuel);
        assert!(frame.master_warning);

        for _ in 0..20 {
            frame = controller.step(0.1, &healthy());
        }
        assert!(!frame.prove_out_active);
        assert!(
            !frame.oil_pressure,
            "a healthy engine must clear the oil lamp"
        );
        assert!(frame.neutral);
        assert!(frame.low_beam);
        assert!(!frame.master_warning);
    }

    #[test]
    fn a_real_fault_survives_the_prove_out() {
        let mut controller = TellTaleController::default();
        controller.ignition_on();
        let status = TellTaleStatus {
            abs_fault: true,
            coolant_hot: true,
            ..healthy()
        };
        let mut frame = controller.step(0.1, &status);
        for _ in 0..20 {
            frame = controller.step(0.1, &status);
        }
        assert!(!frame.prove_out_active);
        assert!(frame.abs);
        assert!(frame.coolant);
        assert!(frame.master_warning);
    }

    #[test]
    fn the_lamp_test_button_restarts_the_prove_out() {
        let mut controller = TellTaleController::default();
        controller.ignition_on();
        for _ in 0..20 {
            controller.step(0.1, &healthy());
        }
        controller.run_lamp_test();
        let frame = controller.step(0.1, &healthy());
        assert!(frame.prove_out_active);
    }

    #[test]
    fn key_off_clears_everything_immediately() {
        let mut controller = TellTaleController::default();
        controller.ignition_on();
        controller.step(0.1, &healthy());
        controller.ignition_off();
        let frame = controller.step(0.1, &healthy());
        assert!(!frame.prove_out_active);
        assert!(!frame.oil_pressure);
        assert!(!frame.battery);
        assert!(!frame.abs);
    }

    #[test]
    fn hostile_dt_does_not_stick_the_prove_out() {
        let mut controller = TellTaleController::default();
        controller.ignition_on();
        controller.step(f64::NAN, &healthy());
        assert!(controller.prove_out_remaining < PROVE_OUT_SEC);
        controller.step(f64::INFINITY, &healthy());
        assert!(controller.prove_out_remaining >= 0.0);
    }
}
