//! `motocross-core` — the deterministic half of MotoCross, in Rust.
//!
//! This crate is the first lane of the Kotlin/C++ -> Rust migration described
//! in `docs/RUST_MIGRATION.md`. It owns the real-time math and *no* Android,
//! Compose or JNI types, so it runs at 400 Hz in a unit test on a laptop, in a
//! `cdylib` on the phone and in the differential harness against the old C++
//! engine without a single change.
//!
//! Porting rules:
//! - every constant comes from the C++ source and says so in a comment;
//! - every public behaviour has a contract test;
//! - nothing here may allocate, block, or read the clock: `step()` is a pure
//!   function of its inputs plus the struct's state.

#![forbid(unsafe_code)]
#![deny(clippy::float_cmp)]

pub mod autoalign;
pub mod autolearn;
pub mod backlight;
pub mod blackbox;
pub mod bike;
pub mod cluster_packet;
pub mod crash;
pub mod drive;
pub mod drivetrain;
pub mod dyno;
pub mod ekf;
pub mod fuel;
pub mod gearbox;
pub mod gpx;
pub mod lean;
pub mod math3;
pub mod mount;
pub mod needle;
pub mod notch;
pub mod odometer;
pub mod savgol;
pub mod shift_light;
pub mod systems;
pub mod telemetry;
pub mod telemetry_source;
pub mod telltale;
pub mod thermal;
pub mod tire;
pub mod wheelie;

pub use autoalign::{AlignState, AutoAlignCalibrator, AutoAlignConfig};
pub use autolearn::{
    GearAutoLearn, GearLearnConfig, GearLearnFrame, GearLearnInput, GearLearnPhase,
};
pub use backlight::{BacklightFrame, BacklightModel};
pub use blackbox::{BlackBox, BlackBoxFrame, FRAME_CAPACITY};
pub use bike::{BikeConfig, TransmissionType};
pub use cluster_packet::{
    telltale_mask, telltale_status_from_flags, CLUSTER_SCHEMA_VERSION, CLUSTER_SLOTS,
};
pub use crash::{CrashConfig, CrashDetector, CrashFrame, CrashInput, CrashPhase};
pub use drive::{CeilingMode, DriveWindow};
pub use drivetrain::{
    compute_drivetrain_what_if, DrivetrainGeometry, DrivetrainWhatIf, Sprockets, WHATIF_SLOTS,
};
pub use dyno::{
    BrakeTest, DynoConfig, DynoInput, DynoPoint, DynoPull, PerformanceRun, RunConfig, RunSplits,
    Split, MAX_DYNO_BINS, SPLIT_0_100, SPLIT_0_400M, SPLIT_0_60, SPLIT_100_200, SPLIT_100_KMH_MS,
    SPLIT_200_KMH_MS, SPLIT_60_KMH_MS, SPLIT_COUNT, WATTS_PER_HP,
};
pub use ekf::{EkfOutput, StrapdownEkf, GRAVITY_MPS2, SPEED_HARD_LIMIT_MS};
pub use fuel::{FuelFrame, FuelModel};
pub use gearbox::{GearSolution, Gearbox, ManualOverride, TransmissionState};
pub use gpx::{
    CornerRadar, CurvatureConfig, CurvatureSample, EastNorth, EnuProjection, LapConfig, LapFrame,
    LapTimer, Maneuver, TurnDirection, DEFAULT_MU_SAFE, SECTOR_COUNT, WGS84_A_M, WGS84_F,
};
pub use lean::{LeanConfig, LeanFrame, LeanGForce};
pub use math3::{Mat3d, Vec3d};
pub use mount::MountCalibrator;
pub use needle::Needle;
pub use notch::{NotchConfig, RpmAdaptiveNotch};
pub use odometer::{Odometer, OdometerFrame};
pub use savgol::{SavgolConfig, SavitzkyGolay, MAX_TAPS};
pub use shift_light::{ShiftLightConfig, ShiftState};
pub use systems::{ClusterFrame, ClusterInputs, ClusterSystems};
pub use telemetry::{JniInputs, TelemetryFrame, TELEMETRY_SLOTS};
pub use telemetry_source::{DirectSource, GnssSample, ImuSample, SourceStatus, TelemetrySource};
pub use telltale::{TellTaleController, TellTaleFrame, TellTaleStatus};
pub use thermal::{ColdStart, TempZone, ThermalModel};
pub use wheelie::{WheelieAnalyzer, WheelieSettings};

use gearbox::GearInput;

/// The virtual ECU: tire model, gearbox, needle, lamps and wheelie analyzer wired
/// in the same order as `VirtualEcuPhysicsEngine::stepPhysics120Hz`.
#[derive(Debug, Clone)]
pub struct Ecu {
    pub bike: BikeConfig,
    pub drive: DriveWindow,
    pub shift_light: ShiftLightConfig,
    pub gearbox: Gearbox,
    pub needle: Needle,
    pub wheelie: WheelieAnalyzer,
    pub night_target: f32,
    pub night_current: f32,
    pub ignition_phase: i32,
    ignition_start_nanos: i64,
    manual: Option<ManualOverride>,
}

impl Ecu {
    pub fn new(bike: BikeConfig) -> Self {
        let bike = bike.sanitized();
        let idle = bike.idle_rpm;
        let mut gearbox = Gearbox::default();
        gearbox.gear = 0;
        Self {
            bike,
            drive: DriveWindow::default(),
            shift_light: ShiftLightConfig::default(),
            gearbox,
            needle: Needle::new(idle),
            wheelie: WheelieAnalyzer::default(),
            night_target: 1.0,
            night_current: 1.0,
            ignition_phase: 4,
            ignition_start_nanos: 0,
            manual: None,
        }
    }

    pub fn set_bike_config(&mut self, bike: BikeConfig) {
        self.bike = bike.sanitized();
        self.bike.recompute_optimal_shift_rpms();
        if self.needle.rpm < self.bike.idle_rpm {
            self.needle.rpm = self.bike.idle_rpm;
        }
        if self.gearbox.gear as usize > self.bike.max_gears() {
            self.gearbox.gear = self.bike.max_gears() as u8;
        }
    }

    pub fn set_drive_mode(&mut self, drive: DriveWindow) {
        self.drive = drive.sanitized();
        // The C++ clears a pending shift when the window changes.
        self.gearbox.drop_pending_decision();
    }

    pub fn set_shift_light(&mut self, config: ShiftLightConfig) {
        self.shift_light = config.sanitized();
    }

    pub fn set_ride_analyzer(&mut self, settings: WheelieSettings) {
        self.wheelie.set_settings(settings);
    }

    /// `-1` in `gear` means "release the override".
    pub fn force_manual_gear_or_clutch(
        &mut self,
        gear: i32,
        clutch_pulled: bool,
        throttle_rpm: f64,
    ) {
        if gear < 0 {
            self.manual = None;
        } else {
            self.manual = Some(ManualOverride {
                gear,
                clutch_pulled,
                throttle_rpm,
            });
        }
    }

    pub fn trigger_ignition_sweep(&mut self, timestamp_nanos: i64) {
        self.ignition_phase = 1;
        self.ignition_start_nanos = timestamp_nanos;
    }

    /// `0` = automatic light sensor (< 45 lux is night), `1` = always day,
    /// `2` = always night. The 500 ms cross-fade happens in `step`.
    pub fn update_ambient_light(&mut self, ambient_lux: f32, theme_override: i32) {
        self.night_target = match theme_override {
            1 => 0.0,
            2 => 1.0,
            _ => {
                if ambient_lux < 45.0 {
                    1.0
                } else {
                    0.0
                }
            }
        };
    }

    /// One 400 Hz tick. The signature intentionally mirrors the JNI call the
    /// Kotlin bridge already makes, so the port is a drop-in replacement.
    #[allow(clippy::too_many_arguments)]
    pub fn step(
        &mut self,
        timestamp_nanos: i64,
        dt_sec: f64,
        true_speed_ms: f64,
        longitudinal_accel_ms2: f64,
        lean_angle_rad: f64,
        pitch_angle_rad: f64,
        acoustic_rpm: f64,
        acoustic_confidence: f64,
    ) -> TelemetryFrame {
        let dt = if dt_sec.is_finite() {
            dt_sec.clamp(0.001, 0.050)
        } else {
            0.001
        };
        let speed = if true_speed_ms.is_finite() {
            true_speed_ms.max(0.0)
        } else {
            0.0
        };
        let accel = if longitudinal_accel_ms2.is_finite() {
            longitudinal_accel_ms2
        } else {
            0.0
        };
        let lean = if lean_angle_rad.is_finite() {
            lean_angle_rad
        } else {
            0.0
        };
        let pitch = if pitch_angle_rad.is_finite() {
            pitch_angle_rad
        } else {
            0.0
        };
        let acoustic = if acoustic_rpm.is_finite() {
            acoustic_rpm
        } else {
            0.0
        };
        let acoustic_conf = if acoustic_confidence.is_finite() {
            acoustic_confidence.clamp(0.0, 1.0)
        } else {
            0.0
        };

        let mut frame = TelemetryFrame::default();

        // Day/night: 500 ms soft transition (section 4.7).
        let night_step = (dt / 0.500) as f32;
        if self.night_current < self.night_target {
            self.night_current = (self.night_current + night_step).min(self.night_target);
        } else if self.night_current > self.night_target {
            self.night_current = (self.night_current - night_step).max(self.night_target);
        }
        frame.night_mode_factor = self.night_current;

        // Ignition self-test: 0-0.55 s logo, 0.55-1.35 s sweep up,
        // 1.35-2.10 s sweep down, then live (section 4.1).
        if self.ignition_phase != 4 {
            let elapsed = (timestamp_nanos - self.ignition_start_nanos) as f64 * 1e-9;
            if elapsed < 0.55 {
                self.ignition_phase = 1;
                frame.ignition_boot_phase_code = 1;
                frame.ignition_sweep_progress = 0.0;
                frame.actual_engine_rpm = 0.0;
                frame.normalized_rpm_ratio = 0.0;
                return frame;
            } else if elapsed < 1.35 {
                self.ignition_phase = 2;
                let sweep = ((elapsed - 0.55) / 0.80) as f32;
                frame.ignition_boot_phase_code = 2;
                frame.ignition_sweep_progress = sweep.clamp(0.0, 1.0);
                frame.actual_engine_rpm =
                    self.bike.rev_limiter_rpm * frame.ignition_sweep_progress as f64;
                frame.normalized_rpm_ratio =
                    frame.actual_engine_rpm / self.bike.redline_rpm.max(1000.0);
                frame.shift_light_state_code = if frame.ignition_sweep_progress > 0.85 {
                    3
                } else {
                    1
                };
                frame.shift_flash_phase_on = true;
                return frame;
            } else if elapsed < 2.10 {
                self.ignition_phase = 3;
                let sweep = 1.0 - ((elapsed - 1.35) / 0.75) as f32;
                frame.ignition_boot_phase_code = 3;
                frame.ignition_sweep_progress = sweep.clamp(0.0, 1.0);
                frame.actual_engine_rpm = self.bike.idle_rpm
                    + (self.bike.rev_limiter_rpm - self.bike.idle_rpm)
                        * frame.ignition_sweep_progress as f64;
                frame.normalized_rpm_ratio =
                    frame.actual_engine_rpm / self.bike.redline_rpm.max(1000.0);
                return frame;
            } else {
                self.ignition_phase = 4;
            }
        }

        // Section 3.1/3.2: tire radius, slip and the kinematic ladder.
        let tire_out = tire::solve(&self.bike, speed, accel, lean);
        frame.effective_tire_radius_mm = tire_out.effective_radius_mm;
        frame.slip_ratio_lambda = tire_out.slip_ratio_lambda;
        frame.traction_control_active = tire_out.traction_control_active;
        frame.kinematic_rpm_per_gear = tire_out.kinematic_rpm_per_gear;

        // Section 3.3: gearbox, clutch and gear indicator.
        let solution = self.gearbox.step(GearInput {
            bike: &self.bike,
            drive: &self.drive,
            shift: &self.shift_light,
            tire: &tire_out,
            dt,
            speed_ms: speed,
            long_accel_ms2: accel,
            acoustic_rpm: acoustic,
            acoustic_confidence: acoustic_conf,
            manual: self.manual,
        });
        if solution.gear_changed {
            self.needle.restart_shift_animation();
        }
        if solution.upshifted {
            // C++ `registerGearChange` re-arms the peak hold with the rpm that
            // was on the dial when the shift was decided, i.e. the needle state
            // from the frame before this one: this call must stay before
            // `needle.update`.
            let displayed = self.needle.rpm;
            self.needle.refresh_peak_hold(displayed);
        }
        frame.current_gear = solution.gear;
        frame.is_neutral = solution.gear == 0;
        frame.is_clutch_pulled = self.gearbox.clutch_pulled;
        frame.transmission_state_code = solution.state.code();

        // Section 4.5: rev limiter, then the needle.
        let mut target_rpm = solution.target_rpm;
        let hitting_limiter = target_rpm >= self.bike.rev_limiter_rpm;
        if hitting_limiter {
            target_rpm = self.bike.rev_limiter_rpm;
        }
        let needle_frame = self.needle.update(
            dt,
            target_rpm,
            hitting_limiter,
            self.bike.rev_limiter_rpm,
            timestamp_nanos,
        );

        // Section 3.4 + 4.3/4.4: one target, two consumers.
        let throttle_for_light = ((accel - 0.15) / 3.10).clamp(0.0, 1.0);
        let targets = shift_light::targets(
            &self.shift_light,
            &self.bike,
            &self.drive,
            solution.gear,
            throttle_for_light,
            self.gearbox.cruise_timer_sec(),
            needle_frame.rpm_derivative_per_sec,
        );
        let lamp = shift_light::lamp(
            &targets,
            needle_frame.displayed_rpm,
            self.bike.rev_limiter_rpm,
            needle_frame.limiter_bounce_active,
            timestamp_nanos as f64 * 1e-9,
        );

        // Virtual dyno: wheel torque and horsepower at the contact patch.
        let engine_torque = self.bike.torque_at(needle_frame.displayed_rpm);
        let gear_ratio = self.bike.gear_ratio(solution.gear);
        let efficiency = self.bike.drivetrain_efficiency.clamp(0.75, 0.98);
        let wheel_torque = if !self.gearbox.clutch_pulled && solution.gear > 0 {
            engine_torque
                * self.bike.primary_reduction_ratio
                * self.bike.final_drive_ratio()
                * gear_ratio
                * efficiency
        } else {
            0.0
        };
        let engine_power_kw =
            (engine_torque * needle_frame.displayed_rpm * 2.0 * std::f64::consts::PI)
                / (60.0 * 1000.0);
        let wheel_hp = if !self.gearbox.clutch_pulled && solution.gear > 0 {
            engine_power_kw * 1.341_022_09 * efficiency
        } else {
            0.0
        };

        let wheelie = self.wheelie.update(dt, speed, pitch);

        frame.actual_engine_rpm = needle_frame.output_rpm;
        frame.normalized_rpm_ratio = needle_frame.displayed_rpm / self.bike.redline_rpm.max(1000.0);
        frame.peak_hold_rpm = needle_frame.peak_hold_rpm;
        frame.rpm_derivative_per_sec = needle_frame.rpm_derivative_per_sec;
        frame.stage1_shift_rpm = targets.stage1_rpm;
        frame.stage2_shift_rpm = targets.stage2_rpm;
        frame.shift_light_state_code = lamp.state.code();
        frame.shift_flash_phase_on = lamp.flash_phase_on;
        frame.full_color_inversion_active = lamp.full_color_inversion;
        frame.gear_shift_anim_progress = needle_frame.shift_anim_progress as f32;
        frame.estimated_wheel_hp = wheel_hp;
        frame.estimated_wheel_torque_nm = wheel_torque;
        frame.gear_confidence = solution.confidence;
        frame.is_wheelie_active = wheelie.active;
        frame.is_wheelie_summary_visible = wheelie.summary_visible;
        frame.wheelie_angle_deg = wheelie.angle_deg;
        frame.current_wheelie_duration_sec = wheelie.duration_sec;
        frame.current_wheelie_distance_meters = wheelie.distance_m;
        frame.max_wheelie_angle_deg = wheelie.max_angle_deg;
        frame.longest_wheelie_duration_sec = wheelie.longest_duration_sec;
        frame.longest_wheelie_distance_meters = wheelie.longest_distance_m;
        frame
    }
}

impl Default for Ecu {
    fn default() -> Self {
        let mut bike = BikeConfig::default();
        bike.recompute_optimal_shift_rpms();
        Self::new(bike)
    }
}
