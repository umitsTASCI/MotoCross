/*
 * motocross-ffi — C ABI for motocross-core.
 *
 * This is the seam the Android JNI bridge (or a desktop CMake harness) calls.
 * One engine is single-owner and not thread-safe; serialize calls exactly like
 * TelemetryJniBridge.cpp already serializes its sensor and render threads.
 *
 * Return codes: 0 OK, -1 null pointer, -2 buffer too short, -3 bad handle,
 * -4 argument outside its documented range (trip_id). A destroyed handle must
 * never be used again.
 *
 * McBikeConfig is layout-identical to
 * oemcluster::physics::NativeBikeMechanicalConfig (536 bytes). The static
 * assertions below fail the build if either side drifts; the Rust crate has the
 * matching test. Never pass a struct through reinterpret_cast unless these
 * assertions compile for both translation units.
 *
 * ============================================================================
 * FROZEN at the end of v5.11.0 W1 (branch rust-core-v6).
 *
 * Do not reorder, renumber, rename or resize anything below without bumping
 * MC_API_VERSION and/or MC_CLUSTER_API_VERSION and writing a hand-off to the
 * mobile lane. The 32-double cluster packet is append-only: new fields take a
 * reserved tail slot or extend past slot 31 behind a version bump, and no
 * existing slot index may move.
 * ============================================================================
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
#define MC_ERR_ARGUMENT (-4)

#define MC_API_VERSION 5
#define MC_TELEMETRY_SLOTS 46
#define MC_MAX_GEARS 8
#define MC_BIKE_CONFIG_SIZE 536

/* ------------------------------------------------------------------------- */
/* Drivetrain What-If packet (spec §5, FAZ 1), 16 doubles.                    */
/* ------------------------------------------------------------------------- */

#define MC_WHATIF_SLOTS 16

/* ------------------------------------------------------------------------- */
/* Session symbols (spec §5, FAZ 1) and the 16-slot diagnostics pack.        */
/* ------------------------------------------------------------------------- */

#define MC_ABI_VERSION 1
#define MC_DIAG_VERSION 1
#define MC_DIAG_SLOTS 16

/* ------------------------------------------------------------------------- */
/* Cluster packet (docs/SHADOW_MODE.md §2.3), 32 doubles, append-only.        */
/* ------------------------------------------------------------------------- */

#define MC_CLUSTER_API_VERSION 1
#define MC_CLUSTER_SLOTS 32
#define MC_CLUSTER_INPUT_SIZE 48

/* Slot 0 of every packet carries MC_CLUSTER_API_VERSION as a double. */
#define MC_CLUSTER_SLOT_SCHEMA_VERSION 0
#define MC_CLUSTER_SLOT_COOLANT_C 1
#define MC_CLUSTER_SLOT_COOLANT_FRACTION 2
#define MC_CLUSTER_SLOT_TEMP_ZONE 3
#define MC_CLUSTER_SLOT_FAN_ON 4
#define MC_CLUSTER_SLOT_COLD_START_RPM_OFFSET 5
#define MC_CLUSTER_SLOT_FUEL_PERCENT 6
#define MC_CLUSTER_SLOT_FUEL_DISPLAYED_PERCENT 7
#define MC_CLUSTER_SLOT_FUEL_LITRES 8
#define MC_CLUSTER_SLOT_FUEL_RESERVE 9
#define MC_CLUSTER_SLOT_FUEL_EMPTY 10
#define MC_CLUSTER_SLOT_FUEL_SLOSH_PERCENT 11
#define MC_CLUSTER_SLOT_ODOMETER_TOTAL_KM 12
#define MC_CLUSTER_SLOT_ODOMETER_TRIP_A_KM 13
#define MC_CLUSTER_SLOT_ODOMETER_TRIP_B_KM 14
/* Slots 15..21: wheel_positions[0..6], the tenths drum first. */
#define MC_CLUSTER_SLOT_WHEEL_POSITION_0 15
#define MC_CLUSTER_SLOT_WHEEL_POSITION_1 16
#define MC_CLUSTER_SLOT_WHEEL_POSITION_2 17
#define MC_CLUSTER_SLOT_WHEEL_POSITION_3 18
#define MC_CLUSTER_SLOT_WHEEL_POSITION_4 19
#define MC_CLUSTER_SLOT_WHEEL_POSITION_5 20
#define MC_CLUSTER_SLOT_WHEEL_POSITION_6 21
#define MC_CLUSTER_SLOT_ODOMETER_TOTAL_ROLLED_OVER 22
#define MC_CLUSTER_SLOT_TELLTALE_MASK 23
#define MC_CLUSTER_SLOT_TELLTALE_PROVE_OUT_ACTIVE 24
#define MC_CLUSTER_SLOT_BACKLIGHT_NIGHT_FACTOR 25
#define MC_CLUSTER_SLOT_BACKLIGHT_BRIGHTNESS 26
#define MC_CLUSTER_SLOT_BACKLIGHT_LUX 27
#define MC_CLUSTER_SLOT_BACKLIGHT_IS_NIGHT 28
#define MC_CLUSTER_SLOT_RESERVED_0 29
#define MC_CLUSTER_SLOT_RESERVED_1 30
#define MC_CLUSTER_SLOT_RESERVED_2 31

/*
 * Tell-tale bits, LSB first. Bits 0..12 are the output lamp order of
 * docs/SHADOW_MODE.md §2.3. On input, bit 12 is ignored (the master warning is
 * derived, never supplied); bits 13/14 carry hazard and shift-now, which have
 * no lamp in v1. Bits 15..31 are ignored.
 */
#define MC_TT_OIL_PRESSURE (1u << 0)   /* fault / lamp on, not "healthy" */
#define MC_TT_BATTERY (1u << 1)        /* fault / lamp on */
#define MC_TT_COOLANT_HOT (1u << 2)
#define MC_TT_FUEL_RESERVE (1u << 3)
#define MC_TT_ABS_FAULT (1u << 4)
#define MC_TT_TC_ACTIVE (1u << 5)
#define MC_TT_NEUTRAL (1u << 6)
#define MC_TT_HIGH_BEAM (1u << 7)
#define MC_TT_LOW_BEAM (1u << 8)
#define MC_TT_TURN_LEFT (1u << 9)
#define MC_TT_TURN_RIGHT (1u << 10)
#define MC_TT_CHECK_ENGINE (1u << 11)
#define MC_TT_MASTER_WARNING (1u << 12) /* output only */
#define MC_TT_HAZARD (1u << 13)         /* input only */
#define MC_TT_SHIFT_NOW (1u << 14)      /* input only */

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

/* One cluster frame. See docs/SHADOW_MODE.md §2.4 for the signal mapping. */
typedef struct McClusterInput {
    double dt_sec;
    double true_speed_ms;
    double lean_angle_rad;
    double load; /* 0..1, an rpm proxy: (rpm - idle) / (redline - idle) */
    float ambient_lux;
    int32_t lights_on;  /* 0 false, anything else true */
    int32_t ignition_on; /* 0 false, anything else true */
    uint32_t telltale_flags; /* MC_TT_* bits */
} McClusterInput;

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

uint32_t mc_engine_cluster_api_version(void);
size_t mc_engine_cluster_slots(void);
size_t mc_engine_cluster_input_size(void);

/*
 * Seeds the cluster session (odometer km, current litres, ambient °C). Replaces
 * the existing cluster state: call once at startup, and only after a deliberate
 * reset.
 */
int32_t mc_engine_cluster_seed(McEngine* engine, double total_km, double tank_l,
                               double ambient_c);
int32_t mc_engine_cluster_refuel(McEngine* engine, double litres);
/* trip_id: 1 = trip A, 2 = trip B, anything else = MC_ERR_ARGUMENT. */
int32_t mc_engine_cluster_reset_trip(McEngine* engine, int32_t trip_id);

/*
 * One cluster frame. Advances thermal, fuel, odometer, tell-tales and
 * backlight, then writes exactly MC_CLUSTER_SLOTS (32) doubles at out_cluster.
 * Returns MC_ERR_SHORT_BUFFER and writes nothing if out_len < 32. Slot 0 is
 * MC_CLUSTER_API_VERSION as a double; every slot is finite.
 */
int32_t mc_engine_cluster_step(McEngine* engine, const McClusterInput* input,
                               double* out_cluster, size_t out_len);

/*
 * Drivetrain What-If (spec §5). The candidate sprocket pair is measured
 * against the profile's own front/rear teeth, so the caller never carries a
 * second copy of the current setup. Writes exactly MC_WHATIF_SLOTS (16)
 * doubles at out, in the nativeWhatIf order:
 *   [0]      gear count
 *   [1..8]   speed per gear, km/h (unused gears stay 0)
 *   [9]      top speed, km/h
 *   [10]     top speed delta, percent
 *   [11]     torque delta, percent
 *   [12]     rpm at 100 km/h
 *   [13]     rpm at 120 km/h
 *   [14]     chain links delta
 *   [15]     final ratio
 * Returns MC_OK, MC_ERR_NULL (bike or out null), MC_ERR_SHORT_BUFFER
 * (out_len < 16, nothing written) or MC_ERR_ARGUMENT (a candidate count
 * <= 0, nothing written). A degenerate profile sprocket pair is not an
 * error: it answers the all-zero packet. A gear_count outside 1..MC_MAX_GEARS
 * is clamped.
 */
size_t mc_engine_drivetrain_what_if_slots(void);
int32_t mc_engine_compute_drivetrain_what_if(const McBikeConfig* bike,
                                             int32_t candidate_front,
                                             int32_t candidate_rear,
                                             double* out, size_t out_len);

/*
 * Session snapshots (spec §5, FAZ 1). These borrow the one live engine handle
 * instead of owning state of their own: one engine is still single-owner and
 * not thread-safe.
 */

/*
 * Loads a new bike profile into a live session. Recalibrates the ECU from bike
 * and resizes the cluster tank to tank_capacity_l litres (the bike profile
 * carries no fuel field), then clears the cached frame, the cached inputs and
 * the step counter so a snapshot can never mix two bikes. Every argument is
 * validated before the first mutation, so a rejected call leaves the engine
 * exactly as it was.
 * Returns MC_OK, MC_ERR_BAD_HANDLE (engine null or stale), MC_ERR_NULL (bike
 * null) or MC_ERR_ARGUMENT (tank_capacity_l not finite or <= 0).
 */
int32_t mc_engine_set_active_bike(McEngine* engine, const McBikeConfig* bike,
                                  double tank_capacity_l);

/*
 * Re-emits the frame the last mc_engine_step produced, without advancing the
 * simulation. Writes exactly MC_TELEMETRY_SLOTS (46) doubles in the
 * mc_engine_step slot order. Returns MC_OK, MC_ERR_BAD_HANDLE, MC_ERR_NULL
 * (out null) or MC_ERR_SHORT_BUFFER (out_len < 46, nothing written).
 */
int32_t mc_engine_get_telemetry_snapshot(const McEngine* engine, double* out,
                                         size_t out_len);

/*
 * Diagnostics pack, fixed 16 slots, every slot finite:
 *   [0]  MC_DIAG_VERSION
 *   [1]  mc_engine_step calls since this bike was loaded
 *   [2]  current gear
 *   [3]  gear confidence
 *   [4]  normalized rpm ratio
 *   [5]  estimated wheel hp
 *   [6]  estimated wheel torque, Nm
 *   [7]  max wheelie angle, deg
 *   [8]  longest wheelie duration, s
 *   [9]  longest wheelie distance, m
 *   [10] ignition boot phase code
 *   [11] night mode factor
 *   [12] traction control active, 1.0/0.0
 *   [13] neutral, 1.0/0.0
 *   [14] clutch pulled, 1.0/0.0
 *   [15] transmission state code
 * Returns MC_OK, MC_ERR_BAD_HANDLE, MC_ERR_NULL (out null) or
 * MC_ERR_SHORT_BUFFER (out_len < 16, nothing written).
 */
/* Number of doubles mc_engine_get_diagnostics_snapshot writes (16). */
size_t mc_engine_diagnostics_slots(void);
int32_t mc_engine_get_diagnostics_snapshot(const McEngine* engine, double* out,
                                           size_t out_len);

/*
 * The FAZ 1 entry points as one immutable, versioned table (spec §5). Resolve
 * motocross_abi_v1 once, check abi_version and struct_size against your own
 * build, then reach the session symbols without a per-symbol lookup. The table
 * never changes at runtime; a later revision appends fields to a new McAbiV2
 * rather than editing this one.
 *
 * Layout: four uint32_t header words, then one size_t and five pointers, so
 * the struct is 64 bytes on 64-bit targets and 40 bytes on 32-bit ones.
 */
typedef struct McAbiV1 {
    uint32_t abi_version;             /* MC_ABI_VERSION */
    uint32_t struct_size;             /* sizeof(McAbiV1) */
    uint32_t api_version;             /* MC_API_VERSION */
    uint32_t reserved;                /* always 0 */
    size_t drivetrain_what_if_slots;  /* MC_WHATIF_SLOTS */
    int32_t (*compute_drivetrain_what_if)(const McBikeConfig* bike,
                                          int32_t candidate_front,
                                          int32_t candidate_rear,
                                          double* out, size_t out_len);
    int32_t (*set_active_bike)(McEngine* engine, const McBikeConfig* bike,
                               double tank_capacity_l);
    int32_t (*get_telemetry_snapshot)(const McEngine* engine, double* out,
                                      size_t out_len);
    int32_t (*get_diagnostics_snapshot)(const McEngine* engine, double* out,
                                        size_t out_len);
    size_t (*diagnostics_slots)(void);
} McAbiV1;

/* Returns the process-lifetime MC_ABI_VERSION table. Never null. */
const McAbiV1* motocross_abi_v1(void);

/* ------------------------------------------------------------------------- */
/* Cockpit audio (spec §5, MotoAudioBridge), 48 kHz mono float.               */
/* ------------------------------------------------------------------------- */

#define MC_AUDIO_SAMPLE_RATE 48000
#define MC_LAYOUT_SINGLE 0
#define MC_LAYOUT_TWIN_180 1
#define MC_LAYOUT_TWIN_270 2
#define MC_LAYOUT_TWIN_360 3
#define MC_LAYOUT_V_TWIN 4
#define MC_LAYOUT_INLINE_3 5
#define MC_LAYOUT_INLINE_4 6
#define MC_LAYOUT_V4 7

typedef struct McAudio McAudio;

/*
 * One McAudio owns a mono mixer and the producer half of its lock-free command
 * ring. Every call except mc_audio_process only queues a command, so a UI
 * thread never blocks the render thread; process drains the ring at the top of
 * the block. A full ring drops the command and still returns MC_OK. A null or
 * destroyed handle answers MC_ERR_BAD_HANDLE.
 */

/*
 * Creates a mixer for layout_code (MC_LAYOUT_*, 0..=7). Returns null for a
 * code outside that range. Release the handle once with mc_audio_destroy.
 */
McAudio* mc_audio_create(int32_t layout_code);

/* Releases an audio handle. Null and already-destroyed handles are ignored. */
void mc_audio_destroy(McAudio* audio);

/*
 * Renders len mono samples at MC_AUDIO_SAMPLE_RATE into out, overwriting the
 * buffer. Commands queued before the call are heard in this same block.
 * Returns MC_OK, MC_ERR_NULL (out null) or MC_ERR_BAD_HANDLE.
 */
int32_t mc_audio_process(McAudio* audio, float* out, size_t len);

/*
 * One-shot cockpit voices: 18 ms key click, 1.2 s fuel-pump prime, 1.1 s
 * starter crank, 260 ms ignition bark and 90 ms quick-shift cut. Each answers
 * MC_OK or MC_ERR_BAD_HANDLE.
 */
int32_t mc_audio_on_key_click(McAudio* audio);
int32_t mc_audio_on_fuel_pump_prime(McAudio* audio);
int32_t mc_audio_on_starter_crank(McAudio* audio);
int32_t mc_audio_on_engine_ignition(McAudio* audio);
int32_t mc_audio_on_quick_shift_cut(McAudio* audio);

/* Master mute; any non-zero value mutes. Returns MC_OK or MC_ERR_BAD_HANDLE. */
int32_t mc_audio_set_muted(McAudio* audio, int32_t muted);

/*
 * Master volume, clamped to 0.0..=1.0 by the mixer. Returns MC_OK,
 * MC_ERR_BAD_HANDLE or MC_ERR_ARGUMENT (NaN or infinite volume, nothing
 * queued).
 */
int32_t mc_audio_set_volume(McAudio* audio, float volume);

/*
 * Live engine state for the gas/load/rev-limiter voice. The mixer sanitises
 * every value on apply (NaN becomes the low bound, out-of-range clamps), so a
 * bad number never reaches the oscillator. Returns MC_OK or MC_ERR_BAD_HANDLE.
 */
int32_t mc_audio_set_live_engine_params(McAudio* audio, double rpm,
                                        double throttle, double load,
                                        double rev_limit_rpm);

/*
 * Switches the firing layout (MC_LAYOUT_*, 0..=7) mid-stream; the voice keeps
 * its phase. Returns MC_OK, MC_ERR_BAD_HANDLE or MC_ERR_ARGUMENT (code outside
 * 0..=7, nothing queued).
 */
int32_t mc_audio_set_layout(McAudio* audio, int32_t layout_code);

/* ------------------------------------------------------------------------- */
/* 400 Hz Simulation, Macro & Replay (C23, MC_API_VERSION = 5), 14 symbols.  */
/* ------------------------------------------------------------------------- */

#define MC_SIM_FRAME_SLOTS 15
#define MC_SIM_MACRO_FRAME_SLOTS 18
#define MC_SIM_REPLAY_STATE_SLOTS 6
#define MC_SIM_SURFACE_ROAD 0
#define MC_SIM_SURFACE_ICE 1

typedef struct McSim McSim;

McSim* mc_sim_create(void);
McSim* mc_sim_create_with_bike(const McBikeConfig* cfg);
void mc_sim_destroy(McSim* sim);

int32_t mc_sim_set_enabled(McSim* sim, int32_t enabled);
int32_t mc_sim_set_controls(McSim* sim, double throttle, double brake,
                            double lean, int32_t gear_up, int32_t gear_down);
int32_t mc_sim_set_surface(McSim* sim, int32_t surface_code);
int32_t mc_sim_run_macro(McSim* sim, int32_t macro_code);
int32_t mc_sim_start_replay(McSim* sim, const double* recorded_frames,
                            size_t frame_count);
int32_t mc_sim_set_replay_state(McSim* sim, int32_t playing,
                                int32_t speed_code, double seek_ratio);
int32_t mc_sim_step(McSim* sim);
int32_t mc_sim_advance(McSim* sim, double dt_s);
int32_t mc_sim_get_frame(const McSim* sim, double* out, size_t out_len);
int32_t mc_sim_get_macro_frame(const McSim* sim, double* out, size_t out_len);
int32_t mc_sim_get_replay_state(const McSim* sim, double* out, size_t out_len);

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

/* The cluster packet contract. */
static_assert(MC_CLUSTER_SLOTS == 32, "the cluster packet is 32 doubles");
static_assert(MC_CLUSTER_API_VERSION == 1, "cluster packet version 1 is frozen");
static_assert(MC_CLUSTER_SLOT_SCHEMA_VERSION == 0, "slot order drift");
static_assert(MC_CLUSTER_SLOT_COOLANT_C == 1, "slot order drift");
static_assert(MC_CLUSTER_SLOT_COOLANT_FRACTION == 2, "slot order drift");
static_assert(MC_CLUSTER_SLOT_TEMP_ZONE == 3, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FAN_ON == 4, "slot order drift");
static_assert(MC_CLUSTER_SLOT_COLD_START_RPM_OFFSET == 5, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_PERCENT == 6, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_DISPLAYED_PERCENT == 7, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_LITRES == 8, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_RESERVE == 9, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_EMPTY == 10, "slot order drift");
static_assert(MC_CLUSTER_SLOT_FUEL_SLOSH_PERCENT == 11, "slot order drift");
static_assert(MC_CLUSTER_SLOT_ODOMETER_TOTAL_KM == 12, "slot order drift");
static_assert(MC_CLUSTER_SLOT_ODOMETER_TRIP_A_KM == 13, "slot order drift");
static_assert(MC_CLUSTER_SLOT_ODOMETER_TRIP_B_KM == 14, "slot order drift");
static_assert(MC_CLUSTER_SLOT_WHEEL_POSITION_0 == 15, "slot order drift");
static_assert(MC_CLUSTER_SLOT_WHEEL_POSITION_6 == 21, "slot order drift");
static_assert(MC_CLUSTER_SLOT_ODOMETER_TOTAL_ROLLED_OVER == 22, "slot order drift");
static_assert(MC_CLUSTER_SLOT_TELLTALE_MASK == 23, "slot order drift");
static_assert(MC_CLUSTER_SLOT_TELLTALE_PROVE_OUT_ACTIVE == 24, "slot order drift");
static_assert(MC_CLUSTER_SLOT_BACKLIGHT_NIGHT_FACTOR == 25, "slot order drift");
static_assert(MC_CLUSTER_SLOT_BACKLIGHT_BRIGHTNESS == 26, "slot order drift");
static_assert(MC_CLUSTER_SLOT_BACKLIGHT_LUX == 27, "slot order drift");
static_assert(MC_CLUSTER_SLOT_BACKLIGHT_IS_NIGHT == 28, "slot order drift");
static_assert(MC_CLUSTER_SLOT_RESERVED_0 == 29, "slot order drift");
static_assert(MC_CLUSTER_SLOT_RESERVED_1 == 30, "slot order drift");
static_assert(MC_CLUSTER_SLOT_RESERVED_2 == 31, "slot order drift");

static_assert(sizeof(McClusterInput) == MC_CLUSTER_INPUT_SIZE,
              "McClusterInput drifted from the frozen 48-byte layout");
static_assert(offsetof(McClusterInput, dt_sec) == 0, "layout drift: dt_sec");
static_assert(offsetof(McClusterInput, true_speed_ms) == 8, "layout drift: true_speed_ms");
static_assert(offsetof(McClusterInput, lean_angle_rad) == 16, "layout drift: lean_angle_rad");
static_assert(offsetof(McClusterInput, load) == 24, "layout drift: load");
static_assert(offsetof(McClusterInput, ambient_lux) == 32, "layout drift: ambient_lux");
static_assert(offsetof(McClusterInput, lights_on) == 36, "layout drift: lights_on");
static_assert(offsetof(McClusterInput, ignition_on) == 40, "layout drift: ignition_on");
static_assert(offsetof(McClusterInput, telltale_flags) == 44, "layout drift: telltale_flags");

/* The drivetrain What-If packet contract. */
static_assert(MC_WHATIF_SLOTS == 16, "the What-If packet is 16 doubles");

/* The diagnostics pack contract. */
static_assert(MC_DIAG_SLOTS == 16, "the diagnostics pack is 16 doubles");
static_assert(MC_DIAG_VERSION == 1, "diagnostics pack version 1 is frozen");

/* The ABI table contract. */
static_assert(MC_ABI_VERSION == 1, "ABI table version 1 is frozen");
static_assert(offsetof(McAbiV1, abi_version) == 0, "layout drift: abi_version");
static_assert(offsetof(McAbiV1, struct_size) == 4, "layout drift: struct_size");
static_assert(offsetof(McAbiV1, api_version) == 8, "layout drift: api_version");
static_assert(offsetof(McAbiV1, reserved) == 12, "layout drift: reserved");
static_assert(offsetof(McAbiV1, drivetrain_what_if_slots) == 16,
              "layout drift: drivetrain_what_if_slots");
#if UINTPTR_MAX == 0xFFFFFFFFFFFFFFFFu
static_assert(sizeof(McAbiV1) == 64, "McAbiV1 is 64 bytes on 64-bit targets");
#else
static_assert(sizeof(McAbiV1) == 40, "McAbiV1 is 40 bytes on 32-bit targets");
#endif

/* Simulation, macro & replay slot contracts (MC_API_VERSION = 5). */
static_assert(MC_SIM_FRAME_SLOTS == 15, "mc_sim_get_frame writes 15 doubles");
static_assert(MC_SIM_MACRO_FRAME_SLOTS == 18, "mc_sim_get_macro_frame writes 18 doubles");
static_assert(MC_SIM_REPLAY_STATE_SLOTS == 6, "mc_sim_get_replay_state writes 6 doubles");
#endif

#endif /* MOTOCROSS_FFI_H */
