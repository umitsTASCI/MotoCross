//! Android JNI bridge for the MotoCross Rust core.
//!
//! Symbol names and parameter order are the Kotlin contract in
//! `NativeTelemetryEngineBridge.kt`. The first 46 telemetry slots are frozen;
//! v6 appends new fields, so the bridge stays backward compatible.

use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Mutex, MutexGuard, OnceLock};

use jni::objects::{JDoubleArray, JFloatArray, JObject, JString};
use jni::sys::{jboolean, jdouble, jfloat, jint, jlong, jstring};
use jni::JNIEnv;
use motocross_core::config::{BikeConfig, CoolingType, Environment, TransmissionType};
use motocross_core::engine::TelemetryEngine;
use motocross_core::telemetry::TELEMETRY_PACK_SIZE;
use motocross_core::CORE_VERSION;

static ENGINE: OnceLock<Mutex<TelemetryEngine>> = OnceLock::new();

fn engine() -> MutexGuard<'static, TelemetryEngine> {
    let mutex = ENGINE.get_or_init(|| Mutex::new(TelemetryEngine::default()));
    mutex
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn guarded<F: FnOnce()>(f: F) {
    let _ = catch_unwind(AssertUnwindSafe(f));
}

fn read_doubles(env: &JNIEnv, array: &JDoubleArray, max: usize) -> Vec<f64> {
    let len = env.get_array_length(array).unwrap_or(0).max(0) as usize;
    let len = len.min(max);
    let mut out = vec![0.0; len];
    if len > 0 && env.get_double_array_region(array, 0, &mut out).is_err() {
        return Vec::new();
    }
    out
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetEngine(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_engine());
}

#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureBikeProfile(
    env: JNIEnv,
    _this: JObject,
    cylinder_count: jint,
    gear_count: jint,
    transmission_type_code: jint,
    drivetrain_efficiency: jdouble,
    front_sprocket_teeth: jint,
    rear_sprocket_teeth: jint,
    primary_reduction_ratio: jdouble,
    gear_ratios_array: JDoubleArray,
    rear_tire_width_mm: jdouble,
    rear_tire_aspect_percent: jdouble,
    rear_tire_rim_inch: jdouble,
    rear_tire_crown_radius_mm: jdouble,
    rear_tire_squish_factor: jdouble,
    idle_rpm: jdouble,
    max_torque_rpm: jdouble,
    max_torque_nm: jdouble,
    max_power_rpm: jdouble,
    redline_rpm: jdouble,
    rev_limiter_rpm: jdouble,
    total_mass_kg: jdouble,
    drag_cda: jdouble,
    torque_rpm_points_array: JDoubleArray,
    torque_nm_points_array: JDoubleArray,
) {
    guarded(|| {
        let mut bike = BikeConfig {
            cylinder_count,
            gear_count,
            transmission_type: TransmissionType::from_code(transmission_type_code),
            drivetrain_efficiency,
            front_sprocket_teeth,
            rear_sprocket_teeth,
            primary_reduction_ratio,
            rear_tire_width_mm,
            rear_tire_aspect_percent,
            rear_tire_rim_inch,
            rear_tire_crown_radius_mm,
            rear_tire_squish_factor,
            idle_rpm,
            max_torque_rpm,
            max_torque_nm,
            max_power_rpm,
            redline_rpm,
            rev_limiter_rpm,
            total_mass_kg,
            drag_cda,
            ..BikeConfig::default()
        };
        let ratios = read_doubles(&env, &gear_ratios_array, 8);
        for (i, value) in ratios.iter().enumerate() {
            bike.gear_ratios[i] = *value;
        }

        let rpms = read_doubles(&env, &torque_rpm_points_array, 16);
        let torques = read_doubles(&env, &torque_nm_points_array, 16);
        let count = rpms.len().min(torques.len());
        bike.torque_curve_count = count;
        bike.torque_rpm_points[..count].copy_from_slice(&rpms[..count]);
        bike.torque_nm_points[..count].copy_from_slice(&torques[..count]);

        // v6 mechanical extensions are supplied by the Kotlin profile when it
        // has them; defaults keep the old API fully functional.
        bike.cooling_type = CoolingType::Liquid;
        bike.displacement_cc = match cylinder_count {
            1 => 400.0,
            2 => 700.0,
            3 => 900.0,
            _ => 1000.0,
        };
        engine().configure_bike(bike);
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureCalibrationAndShiftLight(
    _env: JNIEnv,
    _this: JObject,
    use_oem_speed_bias_mode: jboolean,
    oem_speed_bias_ratio: jdouble,
    enable_japan299_lock: jboolean,
    auto_optimal_shift_mode: jboolean,
    manual_stage1_rpm: jdouble,
    manual_stage2_rpm: jdouble,
    human_reaction_time_sec: jdouble,
) {
    guarded(|| {
        engine().configure_calibration_and_shift_light(
            use_oem_speed_bias_mode != 0,
            oem_speed_bias_ratio,
            enable_japan299_lock != 0,
            auto_optimal_shift_mode != 0,
            manual_stage1_rpm,
            manual_stage2_rpm,
            human_reaction_time_sec,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureDriveMode(
    _env: JNIEnv,
    _this: JObject,
    ceiling_mode: jint,
    upshift_light_fraction: jdouble,
    upshift_full_fraction: jdouble,
    downshift_fraction: jdouble,
    aggression: jdouble,
) {
    guarded(|| {
        engine().configure_drive_mode(
            ceiling_mode,
            upshift_light_fraction,
            upshift_full_fraction,
            downshift_fraction,
            aggression,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureRideAnalyzers(
    _env: JNIEnv,
    _this: JObject,
    wheelie_enabled: jboolean,
    wheelie_enter_deg: jdouble,
    wheelie_exit_deg: jdouble,
) {
    guarded(|| {
        engine().configure_ride_analyzers(
            wheelie_enabled != 0,
            wheelie_enter_deg,
            wheelie_exit_deg,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTriggerZeroLeanCalibrationNow(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().trigger_zero_lean_calibration_now());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTriggerIgnitionSweep(
    _env: JNIEnv,
    _this: JObject,
    timestamp_nanos: jlong,
) {
    guarded(|| engine().trigger_ignition_sweep(timestamp_nanos));
}

#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestImu400Hz(
    _env: JNIEnv,
    _this: JObject,
    timestamp_nanos: jlong,
    ax_phone: jdouble,
    ay_phone: jdouble,
    az_phone: jdouble,
    gx_phone: jdouble,
    gy_phone: jdouble,
    gz_phone: jdouble,
) {
    guarded(|| {
        engine().ingest_imu_400hz(
            timestamp_nanos,
            ax_phone,
            ay_phone,
            az_phone,
            gx_phone,
            gy_phone,
            gz_phone,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestGnssDoppler(
    _env: JNIEnv,
    _this: JObject,
    timestamp_nanos: jlong,
    v_north_ms: jdouble,
    v_east_ms: jdouble,
    v_down_ms: jdouble,
    speed_accuracy_ms: jdouble,
    gnss_lag_sec: jdouble,
) {
    guarded(|| {
        engine().ingest_gnss_doppler(
            timestamp_nanos,
            v_north_ms,
            v_east_ms,
            v_down_ms,
            speed_accuracy_ms,
            gnss_lag_sec,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeUpdateGnssStatus(
    _env: JNIEnv,
    _this: JObject,
    visible_satellites: jint,
    horizontal_accuracy_m: jdouble,
) {
    guarded(|| engine().update_gnss_status(visible_satellites, horizontal_accuracy_m));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeIngestMicrophonePcm48kHz(
    env: JNIEnv,
    _this: JObject,
    pcm_buffer: JFloatArray,
    sample_count: jint,
) {
    guarded(|| {
        if sample_count <= 0 {
            return;
        }
        let len = env
            .get_array_length(&pcm_buffer)
            .unwrap_or(0)
            .max(0)
            .min(sample_count) as usize;
        if len == 0 {
            return;
        }
        let mut samples = vec![0.0f32; len];
        if env
            .get_float_array_region(&pcm_buffer, 0, &mut samples)
            .is_ok()
        {
            engine().ingest_microphone_pcm_48khz(&samples);
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetAcousticEnabled(
    _env: JNIEnv,
    _this: JObject,
    enabled: jboolean,
) {
    guarded(|| engine().set_acoustic_enabled(enabled != 0));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeUpdateAmbientLight(
    _env: JNIEnv,
    _this: JObject,
    ambient_lux: jfloat,
    theme_override_mode: jint,
) {
    guarded(|| engine().update_ambient_light(ambient_lux, theme_override_mode));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeStepAndReadTelemetry120Hz(
    env: JNIEnv,
    _this: JObject,
    timestamp_nanos: jlong,
    out_telemetry_buffer: JDoubleArray,
) {
    guarded(|| {
        let length = env
            .get_array_length(&out_telemetry_buffer)
            .unwrap_or(0)
            .max(0) as usize;
        // Backward-compatible contract: an APK that still allocates the 46-slot
        // v5 buffer gets the legacy pack and nothing else. Requiring the full
        // v6 length here would silently stop every telemetry update on an
        // older install after a library update.
        const LEGACY_PACK_SIZE: usize = 46;
        if length < LEGACY_PACK_SIZE {
            return;
        }
        let mut pack = vec![0.0f64; TELEMETRY_PACK_SIZE];
        if engine().step_and_pack(timestamp_nanos, &mut pack) {
            let write_len = length.min(TELEMETRY_PACK_SIZE);
            let _ = env.set_double_array_region(&out_telemetry_buffer, 0, &pack[..write_len]);
        }
    });
}

// ---------------------------------------------------------------------------
// v6 extended controls. Kotlin declares these next to the legacy natives; an
// older APK simply never calls them.
// ---------------------------------------------------------------------------

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeRefuel(
    _env: JNIEnv,
    _this: JObject,
    liters: jdouble,
) {
    guarded(|| engine().refuel(liters));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetFuelLevel(
    _env: JNIEnv,
    _this: JObject,
    liters: jdouble,
) {
    guarded(|| engine().set_fuel_level(liters));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetOdometer(
    _env: JNIEnv,
    _this: JObject,
    km: jdouble,
) {
    guarded(|| engine().set_odometer(km));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetOdometer(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_odometer());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetTrip(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_trip());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetPerformanceRecords(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_performance_records());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetDragRecords(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_drag_records());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetPeaks(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_peaks());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetWheelieRecords(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_wheelie_records());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeResetService(
    _env: JNIEnv,
    _this: JObject,
) {
    guarded(|| engine().reset_service());
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetEnvironment(
    _env: JNIEnv,
    _this: JObject,
    ambient_temp_c: jdouble,
    altitude_m: jdouble,
    humidity_percent: jdouble,
) {
    guarded(|| {
        engine().set_environment(Environment {
            ambient_temp_c,
            altitude_m,
            humidity_percent,
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetEngineRunning(
    _env: JNIEnv,
    _this: JObject,
    running: jboolean,
) {
    guarded(|| engine().ecu_mut().set_engine_running(running != 0));
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeForceManualGearOrClutch(
    _env: JNIEnv,
    _this: JObject,
    forced_gear: jint,
    clutch_pulled: jboolean,
    throttle_override_rpm: jdouble,
) {
    guarded(|| {
        engine().force_manual_gear_or_clutch(
            forced_gear,
            clutch_pulled != 0,
            throttle_override_rpm,
        );
    });
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTelemetryPackSize(
    _env: JNIEnv,
    _this: JObject,
) -> jint {
    TELEMETRY_PACK_SIZE as jint
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeCoreVersion<
    'local,
>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| {
        env.new_string(CORE_VERSION)
            .map(|value: JString| value.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }));
    result.unwrap_or(std::ptr::null_mut())
}
