/*
 * motocross-ffi — C ABI for motocross-core.
 *
 * This is the seam the Android JNI bridge (or a desktop CMake harness) calls.
 * One engine is single-owner and not thread-safe; serialize calls exactly like
 * TelemetryJniBridge.cpp already serializes its sensor and render threads.
 *
 * Return codes: 0 OK, -1 null pointer, -2 buffer too short, -3 bad handle.
 * A destroyed handle must never be used again.
 *
 * McBikeConfig is layout-identical to
 * oemcluster::physics::NativeBikeMechanicalConfig (536 bytes). The static
 * assertions below fail the build if either side drifts; the Rust crate has the
 * matching test. Never pass a struct through reinterpret_cast unless these
 * assertions compile for both translation units.
 */
#ifndef MOTOCROSS_FFI_H
#define MOTOCROSS_FFI_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

#define MC_OK 0
#define MC_ERR_NULL (-1)
#define MC_ERR_SHORT_BUFFER (-2)
#define MC_ERR_BAD_HANDLE (-3)

#define MC_API_VERSION 1
#define MC_TELEMETRY_SLOTS 46
#define MC_MAX_GEARS 8
#define MC_BIKE_CONFIG_SIZE 536

typedef struct McEngine McEngine;

typedef struct McBikeConfig {
    int32_t cylinder_count;
    int32_t front_sprocket_teeth;
    int32_t rear_sprocket_teeth;
    double primary_reduction_ratio;
    int32_t gear_count;
    int32_t transmission_type_code;
    double drivetrain_efficiency;
    double gear_ratios[MC_MAX_GEARS];

    double rear_tire_width_mm;
    double rear_tire_aspect_percent;
    double rear_tire_rim_inch;
    double rear_tire_crown_radius_mm;
    double rear_tire_squish_factor;

    double idle_rpm;
    double max_torque_rpm;
    double max_torque_nm;
    double max_power_rpm;
    double redline_rpm;
    double rev_limiter_rpm;
    double total_mass_kg;
    double drag_cda;

    int32_t torque_point_count;
    double torque_rpm_points[16];
    double torque_nm_points[16];
    double optimal_shift_rpm_per_gear[MC_MAX_GEARS];
} McBikeConfig;

typedef struct McStepInput {
    int64_t timestamp_nanos;
    double dt_sec;
    double true_speed_ms;
    double longitudinal_accel_ms2;
    double lean_angle_rad;
    double pitch_angle_rad;
    double acoustic_rpm;
    double acoustic_confidence;

    int32_t is_299_locked;
    double displayed_speed_kmh;
    double longitudinal_jerk_ms3;
    double lateral_accel_g;
    double gnss_age_sec;
    double gnss_speed_accuracy_ms;
    int32_t is_stationary;
    double speed_source_blend;
    int32_t gnss_satellites;
    double gnss_horizontal_accuracy_m;
} McStepInput;

uint32_t mc_engine_api_version(void);
size_t mc_engine_telemetry_slots(void);
size_t mc_engine_bike_config_size(void);
size_t mc_engine_step_input_size(void);

McEngine* mc_engine_create(void);
McEngine* mc_engine_create_with_bike(const McBikeConfig* cfg);
void mc_engine_destroy(McEngine* engine);

int32_t mc_engine_configure_bike(McEngine* engine, const McBikeConfig* cfg);
int32_t mc_engine_set_shift_light(McEngine* engine, int32_t auto_optimal,
                                  double manual_stage1_rpm, double manual_stage2_rpm,
                                  double human_reaction_sec, double stage1_warn_delta_rpm);
int32_t mc_engine_set_drive_mode(McEngine* engine, int32_t ceiling_mode,
                                 double upshift_light_fraction, double upshift_full_fraction,
                                 double downshift_fraction, double aggression);
int32_t mc_engine_set_wheelie(McEngine* engine, int32_t enabled,
                              double enter_deg, double exit_deg);
int32_t mc_engine_force_manual(McEngine* engine, int32_t gear,
                               int32_t clutch_pulled, double throttle_rpm);
int32_t mc_engine_trigger_ignition_sweep(McEngine* engine, int64_t timestamp_nanos);
int32_t mc_engine_update_ambient_light(McEngine* engine, float ambient_lux,
                                       int32_t theme_override);

/* Writes exactly 46 doubles in the TelemetryJniBridge.cpp order. */
int32_t mc_engine_step(McEngine* engine, const McStepInput* input,
                       double* out_telemetry, size_t out_len);

#ifdef __cplusplus
} /* extern "C" */

/*
 * Layout contract. NativeBikeMechanicalConfig is 536 bytes on arm64-v8a,
 * armeabi-v7a (AAPCS double alignment is 8) and x86_64.
 */
static_assert(sizeof(McBikeConfig) == MC_BIKE_CONFIG_SIZE,
              "McBikeConfig drifted from NativeBikeMechanicalConfig (536 bytes)");
static_assert(offsetof(McBikeConfig, cylinder_count) == 0, "layout drift: cylinder_count");
static_assert(offsetof(McBikeConfig, front_sprocket_teeth) == 4, "layout drift: front_sprocket_teeth");
static_assert(offsetof(McBikeConfig, rear_sprocket_teeth) == 8, "layout drift: rear_sprocket_teeth");
static_assert(offsetof(McBikeConfig, primary_reduction_ratio) == 16, "layout drift: primary_reduction_ratio");
static_assert(offsetof(McBikeConfig, gear_count) == 24, "layout drift: gear_count");
static_assert(offsetof(McBikeConfig, transmission_type_code) == 28, "layout drift: transmission_type_code");
static_assert(offsetof(McBikeConfig, drivetrain_efficiency) == 32, "layout drift: drivetrain_efficiency");
static_assert(offsetof(McBikeConfig, gear_ratios) == 40, "layout drift: gear_ratios");
static_assert(offsetof(McBikeConfig, rear_tire_width_mm) == 104, "layout drift: rear_tire_width_mm");
static_assert(offsetof(McBikeConfig, idle_rpm) == 144, "layout drift: idle_rpm");
static_assert(offsetof(McBikeConfig, torque_point_count) == 208, "layout drift: torque_point_count");
static_assert(offsetof(McBikeConfig, torque_rpm_points) == 216, "layout drift: torque_rpm_points");
static_assert(offsetof(McBikeConfig, torque_nm_points) == 344, "layout drift: torque_nm_points");
static_assert(offsetof(McBikeConfig, optimal_shift_rpm_per_gear) == 472,
              "layout drift: optimal_shift_rpm_per_gear");
#endif

#endif /* MOTOCROSS_FFI_H */
