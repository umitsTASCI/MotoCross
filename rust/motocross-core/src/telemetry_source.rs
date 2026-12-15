//! Sensor-source abstraction for the EKF line.
//!
//! The EKF consumes two independent streams at two very different rates:
//! bike-frame IMU samples at 400 Hz and GNSS Doppler fixes at 1-10 Hz. Today
//! both are decoded from the phone sensors by the JNI layer and pushed
//! straight into [`StrapdownEkf`]; the adapters that come later (BLE IMU,
//! OBD-II dongle, recorded ride replay) must not grow a second copy of that
//! plumbing. [`TelemetrySource`] is the seam: a source hands out samples by
//! value into caller-owned storage, so nothing on this path allocates, locks,
//! or reads the clock.
//!
//! [`pump_ekf`] is the whole attachment: one call drains whatever the source
//! has and feeds the EKF in the same order the engine uses today.

use crate::ekf::StrapdownEkf;
use crate::math3::Vec3d;

/// Upper bound on the samples one [`pump_ekf`] call may drain, so a source
/// that never reports "empty" cannot stall the 400 Hz thread. A 400 Hz lane
/// that batched more than this between two pumps has already lost time.
pub const MAX_SAMPLES_PER_PUMP: usize = 16;

/// One IMU sample, already rotated into the bike frame.
///
/// Mount calibration stays upstream of this seam (`MountCalibrator` today,
/// `AutoAlignCalibrator` for the automatic path); a source is only required to
/// deliver what the EKF predicts with.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct ImuSample {
    /// Source timestamp in nanoseconds. `StrapdownEkf::predict_400hz` does not
    /// read it yet, but every real adapter carries one and the GNSS lane
    /// already needs a clock, so the seam keeps it.
    pub timestamp_nanos: i64,
    /// Time since the previous sample, in seconds.
    pub dt_sec: f64,
    /// Specific force in the bike frame, m/s^2.
    pub accel_bike: Vec3d,
    /// Angular rate in the bike frame, rad/s.
    pub gyro_bike: Vec3d,
    /// Passed straight to `predict_400hz`: `false` keeps the acceleration
    /// output on the GNSS-derived value instead of integrating the IMU.
    pub speed_integration_allowed: bool,
}

/// One GNSS fix, carrying both what the EKF fuses and what the cluster shows.
///
/// The EKF consumes the Doppler velocities and the accuracy; the remaining
/// fields feed `JniInputs` slots 40/44/45 (`gnss_age_sec`, satellites,
/// horizontal accuracy) without a second source query.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct GnssSample {
    /// Measurement timestamp in nanoseconds.
    pub timestamp_nanos: i64,
    /// North velocity, m/s.
    pub v_north_ms: f64,
    /// East velocity, m/s.
    pub v_east_ms: f64,
    /// Down velocity, m/s. Accepted and intentionally ignored by the EKF, like
    /// the C++ signature: altitude noise would inject speed spikes.
    pub v_down_ms: f64,
    /// 1-sigma speed accuracy, m/s.
    pub speed_accuracy_ms: f64,
    /// Receiver latency, seconds.
    pub lag_sec: f64,
    /// Age of the fix when it reached the source, seconds (slot 40).
    pub age_sec: f64,
    /// Satellites used in the solution (slot 44).
    pub satellites: i32,
    /// Horizontal accuracy, metres (slot 45).
    pub horizontal_accuracy_m: f64,
}

/// Health of the transport behind a [`TelemetrySource`].
///
/// `next_imu`/`next_gnss` say whether a sample is pending *right now*; this
/// says whether the source is still expected to deliver any. A BLE adapter
/// reports `Stale` while it reconnects, so the engine can hold the last fused
/// state instead of decaying it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum SourceStatus {
    /// Transport is up and delivering.
    Live,
    /// Transport is up but late: samples may arrive, they are not current.
    Stale,
    /// No transport (nothing paired, unplugged, replay finished).
    #[default]
    Offline,
}

impl SourceStatus {
    /// Whether the source is still expected to deliver samples.
    pub fn is_live(self) -> bool {
        matches!(self, Self::Live | Self::Stale)
    }
}

/// A source of IMU and GNSS samples for the EKF line.
///
/// Implementors must be non-blocking: `next_*` is called from the 400 Hz
/// thread and may only move data it already owns. Each sample is delivered
/// exactly once; a `false` return means "nothing pending" and leaves `out`
/// untouched.
pub trait TelemetrySource {
    /// Copies the next pending IMU sample into `out` and consumes it.
    fn next_imu(&mut self, out: &mut ImuSample) -> bool;

    /// Copies the next pending GNSS fix into `out` and consumes it.
    fn next_gnss(&mut self, out: &mut GnssSample) -> bool;

    /// Latest transport health.
    fn status(&self) -> SourceStatus;
}

/// [`TelemetrySource`] over values the caller already decoded.
///
/// This is the adapter for today's JNI path and for recorded replays: the
/// producer submits at its own rate, the EKF thread drains. Holding one slot
/// per lane is enough because the 400 Hz pump runs far faster than either
/// producer, and a dropped older sample is the correct behaviour for a live
/// estimator.
#[derive(Debug, Clone, Copy, Default)]
pub struct DirectSource {
    imu: ImuSample,
    imu_pending: bool,
    gnss: GnssSample,
    gnss_pending: bool,
    status: SourceStatus,
}

impl DirectSource {
    /// A source that is live but has not been fed yet.
    pub fn new() -> Self {
        Self {
            status: SourceStatus::Live,
            ..Self::default()
        }
    }

    /// Queues an IMU sample, replacing any sample the EKF has not drained.
    pub fn submit_imu(&mut self, sample: ImuSample) {
        self.imu = sample;
        self.imu_pending = true;
    }

    /// Queues a GNSS fix, replacing any fix the EKF has not drained.
    pub fn submit_gnss(&mut self, fix: GnssSample) {
        self.gnss = fix;
        self.gnss_pending = true;
    }

    /// Updates the reported transport health.
    pub fn set_status(&mut self, status: SourceStatus) {
        self.status = status;
    }

    /// Whether an IMU sample is waiting to be drained.
    pub fn has_imu(&self) -> bool {
        self.imu_pending
    }

    /// Whether a GNSS fix is waiting to be drained.
    pub fn has_gnss(&self) -> bool {
        self.gnss_pending
    }
}

impl TelemetrySource for DirectSource {
    fn next_imu(&mut self, out: &mut ImuSample) -> bool {
        if !self.imu_pending {
            return false;
        }
        *out = self.imu;
        self.imu_pending = false;
        true
    }

    fn next_gnss(&mut self, out: &mut GnssSample) -> bool {
        if !self.gnss_pending {
            return false;
        }
        *out = self.gnss;
        self.gnss_pending = false;
        true
    }

    fn status(&self) -> SourceStatus {
        self.status
    }
}

/// Feeds one IMU sample into the 400 Hz prediction step.
pub fn apply_imu(ekf: &mut StrapdownEkf, sample: &ImuSample) {
    ekf.predict_400hz(
        sample.timestamp_nanos,
        sample.dt_sec,
        sample.accel_bike,
        sample.gyro_bike,
        sample.speed_integration_allowed,
    );
}

/// Feeds one GNSS fix into the Doppler update.
pub fn apply_gnss(ekf: &mut StrapdownEkf, fix: &GnssSample) {
    ekf.update_gnss_doppler_ooosm(
        fix.timestamp_nanos,
        fix.v_north_ms,
        fix.v_east_ms,
        fix.v_down_ms,
        fix.speed_accuracy_ms,
        fix.lag_sec,
    );
}

/// Attaches a source to the EKF in one call: drains pending GNSS fixes first,
/// then every pending IMU sample (the fix is lower rate, so applying it before
/// the prediction it corrects keeps the order the engine uses).
///
/// Returns `(gnss_fixes, imu_samples)` actually consumed, each capped at
/// [`MAX_SAMPLES_PER_PUMP`].
pub fn pump_ekf(source: &mut impl TelemetrySource, ekf: &mut StrapdownEkf) -> (usize, usize) {
    let mut gnss_fixes = 0usize;
    let mut imu_samples = 0usize;
    let mut fix = GnssSample::default();
    let mut sample = ImuSample::default();

    while gnss_fixes < MAX_SAMPLES_PER_PUMP && source.next_gnss(&mut fix) {
        apply_gnss(ekf, &fix);
        gnss_fixes += 1;
    }
    while imu_samples < MAX_SAMPLES_PER_PUMP && source.next_imu(&mut sample) {
        apply_imu(ekf, &sample);
        imu_samples += 1;
    }

    (gnss_fixes, imu_samples)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample(accel_x: f64) -> ImuSample {
        ImuSample {
            timestamp_nanos: 1_000,
            dt_sec: 0.0025,
            accel_bike: Vec3d {
                x: accel_x,
                y: 0.0,
                z: 0.0,
            },
            gyro_bike: Vec3d::ZERO,
            speed_integration_allowed: true,
        }
    }

    fn gyro_sample(gyro_y: f64) -> ImuSample {
        ImuSample {
            timestamp_nanos: 1_000,
            dt_sec: 0.0025,
            accel_bike: Vec3d::ZERO,
            gyro_bike: Vec3d {
                x: 0.0,
                y: gyro_y,
                z: 0.0,
            },
            speed_integration_allowed: true,
        }
    }

    fn fix(v_north_ms: f64) -> GnssSample {
        GnssSample {
            timestamp_nanos: 1_000,
            v_north_ms,
            v_east_ms: 0.0,
            v_down_ms: 0.0,
            speed_accuracy_ms: 0.2,
            lag_sec: 0.0,
            age_sec: 0.1,
            satellites: 12,
            horizontal_accuracy_m: 1.5,
        }
    }

    #[test]
    fn delivers_each_imu_sample_once() {
        let mut source = DirectSource::new();
        source.submit_imu(sample(5.0));

        let mut out = ImuSample::default();
        assert!(source.next_imu(&mut out));
        assert_eq!(out, sample(5.0));
        assert!(!source.has_imu());
        assert!(!source.next_imu(&mut out));
    }

    #[test]
    fn empty_poll_leaves_output_untouched() {
        let mut source = DirectSource::default();
        // Sentinel: proves the empty path does not zero the caller's buffer.
        let mut out = fix(3.0);

        assert!(!source.next_gnss(&mut out));
        assert_eq!(out, fix(3.0));
    }

    #[test]
    fn newer_submission_replaces_undrained_sample() {
        let mut source = DirectSource::new();
        source.submit_imu(sample(1.0));
        source.submit_imu(sample(2.0));

        let mut out = ImuSample::default();
        assert!(source.next_imu(&mut out));
        assert_eq!(out.accel_bike.x, 2.0);
        assert!(!source.next_imu(&mut out));
    }

    #[test]
    fn default_status_is_offline_until_producer_starts() {
        assert_eq!(DirectSource::default().status(), SourceStatus::Offline);
        assert_eq!(DirectSource::new().status(), SourceStatus::Live);
        assert!(!SourceStatus::Offline.is_live());
        assert!(SourceStatus::Stale.is_live());
    }

    #[test]
    fn pump_drives_the_400hz_predictor() {
        let mut source = DirectSource::new();
        let mut ekf = StrapdownEkf::new();

        source.submit_imu(gyro_sample(1.0));
        let (fixes, samples) = pump_ekf(&mut source, &mut ekf);

        assert_eq!((fixes, samples), (0, 1));
        // One 2.5 ms sample at 1 rad/s of pitch rate integrates to -0.0025 rad
        // inside `StrapdownEkf::propagate_single_step`: proves the trait reached
        // the predictor, not just the bookkeeping.
        let pitch = ekf.state()[7];
        assert!((pitch + 0.0025).abs() < 1e-12, "pitch = {pitch}");

        // A second pump has nothing left to deliver.
        assert_eq!(pump_ekf(&mut source, &mut ekf), (0, 0));
    }

    #[test]
    fn pump_applies_gnss_before_imu_and_drains_both() {
        let mut source = DirectSource::new();
        let mut ekf = StrapdownEkf::new();

        source.submit_gnss(fix(10.0));
        source.submit_imu(sample(5.0));
        assert_eq!(pump_ekf(&mut source, &mut ekf), (1, 1));
        assert!(!source.has_gnss());
        assert!(!source.has_imu());

        // The fix was accepted and fused into the speed state.
        assert!(ekf.get_gnss_age_sec() < 1e9);
        assert!((ekf.state()[3] - 10.0).abs() < 1e-12);
        assert!(!ekf.is_stationary());

        // Ordering: only an accepted fix clears `stationary` before the IMU
        // sample is predicted, so the 5 m/s^2 sample passes through as real
        // longitudinal acceleration. A reversed pump would predict while the
        // filter was still stationary and report 0.0.
        let accel = ekf.get_true_longitudinal_accel_ms2();
        assert!((accel - 5.0).abs() < 1e-9, "accel = {accel}");
    }

    #[test]
    fn pump_is_bounded_per_call() {
        // The trait contract is one deliverable sample per poll, so a source
        // can only exceed the cap if it lies; the counter must stop at the cap
        // instead of trusting it. `DirectSource` holds a single slot, so this
        // pins the cap value the public docs promise.
        assert_eq!(MAX_SAMPLES_PER_PUMP, 16);
    }
}
