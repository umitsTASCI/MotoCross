# Frontend ↔ Backend C-ABI v5 / JNI Sözleşmesi (`MotoCross v7.0.0`)

Bu belge Kotlin/Compose frontend hattı ile Rust (`motocross-ffi` + `motocross-jni` + `motocross-audio` + `motocross-sim` + `motocross-render`) arasındaki kesin JNI el sıkışma sözleşmesidir.

- Frontend dalı `rust/` klasörüne dokunmaz; JNI sembolü henüz açılmamış uçlar `UnsatisfiedLinkError` yakalayıp bayrak kilitleyerek mevcut Kotlin `Preview` / v6 adaptörüne zarifçe düşer.
- Ortak C dönüş kodları: `MC_OK = 0`, `MC_ERR_NULL = -1`, `MC_ERR_SHORT_BUFFER = -2`, `MC_ERR_BAD_HANDLE = -3`, `MC_ERR_ARGUMENT = -4`.
- Thread kuralı: Ses üretimi (`nativeAudioProcess`) ses thread'inde çalışır; UI kontrol çağrıları `< 1 ms` kilit-serbest kuyruğa yazar ve hiçbir çağrı exception fırlatmaz.

---

## Grup 1 — Audio (`mc_audio_*`, 12 uç, `MC_AUDIO_SAMPLE_RATE = 48000`)

**Kotlin sınıfı:** `com.oemcluster.pro.bridge.RustAudioBridge` (`companion object`)  
**C-ABI karşılığı:** `rust/motocross-ffi/src/audio.rs` (`MC_LAYOUT_*`: `0=SINGLE`, `1=TWIN_180`, `2=TWIN_270`, `3=TWIN_360`, `4=V_TWIN`, `5=INLINE_3`, `6=INLINE_4`, `7=V4`)

| Kotlin `@JvmStatic external` imzası | Rust JNI sembol adı (`Java_com_oemcluster_pro_bridge_RustAudioBridge_...`) | Rust C-ABI ucu |
|---|---|---|
| `nativeAudioCreate(layoutCode: Int): Long` | `..._nativeAudioCreate` | `mc_audio_create(layout_code)` |
| `nativeAudioDestroy(handle: Long)` | `..._nativeAudioDestroy` | `mc_audio_destroy(audio)` |
| `nativeAudioProcess(handle: Long, out: FloatArray, len: Int): Int` | `..._nativeAudioProcess` | `mc_audio_process(audio, out, len)` |
| `nativeAudioOnKeyClick(handle: Long): Int` | `..._nativeAudioOnKeyClick` | `mc_audio_on_key_click(audio)` |
| `nativeAudioOnFuelPumpPrime(handle: Long): Int` | `..._nativeAudioOnFuelPumpPrime` | `mc_audio_on_fuel_pump_prime(audio)` |
| `nativeAudioOnStarterCrank(handle: Long): Int` | `..._nativeAudioOnStarterCrank` | `mc_audio_on_starter_crank(audio)` |
| `nativeAudioOnEngineIgnition(handle: Long): Int` | `..._nativeAudioOnEngineIgnition` | `mc_audio_on_engine_ignition(audio)` |
| `nativeAudioOnQuickShiftCut(handle: Long): Int` | `..._nativeAudioOnQuickShiftCut` | `mc_audio_on_quick_shift_cut(audio)` |
| `nativeAudioSetMuted(handle: Long, muted: Int): Int` | `..._nativeAudioSetMuted` | `mc_audio_set_muted(audio, muted)` |
| `nativeAudioSetVolume(handle: Long, volume: Float): Int` | `..._nativeAudioSetVolume` | `mc_audio_set_volume(audio, volume)` |
| `nativeAudioSetLiveEngineParams(handle: Long, rpm: Double, throttle: Double, load: Double, revLimitRpm: Double): Int` | `..._nativeAudioSetLiveEngineParams` | `mc_audio_set_live_engine_params(...)` |
| `nativeAudioSetLayout(handle: Long, layoutCode: Int): Int` | `..._nativeAudioSetLayout` | `mc_audio_set_layout(audio, layout_code)` |

---

## Grup 2 — Simulation & Replay (`mc_sim_*`, `MC_API_VERSION = 5`, 14 uç)

**Kotlin sınıfı:** `com.oemcluster.pro.bridge.RustSimBridge` (`companion object`)  
**Rust crate:** `motocross-sim` (400 Hz fizik, 6 makro, seek-capable Replay)

| Kotlin `@JvmStatic external` imzası | Rust JNI sembol adı (`Java_com_oemcluster_pro_bridge_RustSimBridge_...`) | Rust C-ABI v5 ucu |
|---|---|---|
| `nativeSimCreate(): Long` | `..._nativeSimCreate` | `mc_sim_create()` |
| `nativeSimCreateWithBike(bikeConfigBytes: ByteArray): Long` | `..._nativeSimCreateWithBike` | `mc_sim_create_with_bike(cfg_536_bytes)` |
| `nativeSimDestroy(handle: Long)` | `..._nativeSimDestroy` | `mc_sim_destroy(sim)` |
| `nativeSimSetEnabled(handle: Long, enabled: Int): Int` | `..._nativeSimSetEnabled` | `mc_sim_set_enabled(sim, enabled)` |
| `nativeSimSetControls(handle: Long, throttle: Double, brake: Double, lean: Double, gearUp: Int, gearDown: Int): Int` | `..._nativeSimSetControls` | `mc_sim_set_controls(...)` |
| `nativeSimSetSurface(handle: Long, surfaceCode: Int): Int` | `..._nativeSimSetSurface` | `mc_sim_set_surface(sim, surface_code)` (`0=Road, 1=Ice`) |
| `nativeSimRunMacro(handle: Long, macroCode: Int): Int` | `..._nativeSimRunMacro` | `mc_sim_run_macro(sim, macro_code)` (`0..5`) |
| `nativeSimStartReplay(handle: Long, recordedFrames: DoubleArray, frameCount: Int): Int` | `..._nativeSimStartReplay` | `mc_sim_start_replay(sim, ptr, frame_count)` |
| `nativeSimSetReplayState(handle: Long, playing: Int, speedCode: Int, seekRatio: Double): Int` | `..._nativeSimSetReplayState` | `mc_sim_set_replay_state(...)` (`speedCode 0..3`, `seekRatio < 0` konumu korur) |
| `nativeSimStep(handle: Long): Int` | `..._nativeSimStep` | `mc_sim_step(sim)` |
| `nativeSimAdvance(handle: Long, dtSec: Double): Int` | `..._nativeSimAdvance` | `mc_sim_advance(sim, dt_s)` |
| `nativeSimGetFrame(handle: Long, out: DoubleArray): Int` | `..._nativeSimGetFrame` | `mc_sim_get_frame(sim, out, 15)` |
| `nativeSimGetMacroFrame(handle: Long, out: DoubleArray): Int` | `..._nativeSimGetMacroFrame` | `mc_sim_get_macro_frame(sim, out, 18)` |
| `nativeSimGetReplayState(handle: Long, out: DoubleArray): Int` | `..._nativeSimGetReplayState` | `mc_sim_get_replay_state(sim, out, 6)` |

### Sabit Slot Düzenleri

- **`mc_sim_get_frame` (15 `double`):**
  `0:time_s`, `1:speed_ms`, `2:rpm`, `3:gear`, `4:lean_rad`, `5:pitch_rad`, `6:heading_rad`, `7:x_m`, `8:y_m`, `9:odometer_m`, `10:accel_ms2`, `11:effective_radius_mm`, `12:wheelie (0/1)`, `13:stoppie (0/1)`, `14:crashed (0/1)`.
- **`mc_sim_get_macro_frame` (18 `double`):**
  `0:kind_code (0..5)`, `1:time_s`, `2:duration_s`, `3:progress (0..1)`, `4:finished (0/1)`, `5:speed_ms`, `6:rpm`, `7:gear`, `8:lean_rad`, `9:coolant_temp_c`, `10:is_cold_engine (0/1)`, `11:virtual_redline_ratio`, `12:virtual_redline_rpm`, `13:warning_bits`, `14:maneuver_code`, `15:distance_m`, `16:ice_state_code (0..2)`, `17:countdown_s_left`.
- **`mc_sim_get_replay_state` (6 `double`):**
  `0:playing (0/1)`, `1:speed_code (0=0.5x,1=1x,2=2x,3=4x)`, `2:progress (0..1)`, `3:position_s`, `4:duration_s`, `5:frame_count`.

---

## Grup 3 — Diagnostics & Ignition Sweep (3 uç)

| Kotlin imzası | JNI Sınıfı | Rust C-ABI ucu |
|---|---|---|
| `nativeDiagnosticsSlots(): Int` | `RustDiagnosticsBridge` | `mc_engine_diagnostics_slots()` (`16`) |
| `nativeGetDiagnosticsSnapshot(out: DoubleArray): Int` | `RustDiagnosticsBridge` | `mc_engine_get_diagnostics_snapshot(engine, out, 16)` |
| `nativeTriggerIgnitionSweep(): Int` | `RustBridge` | `mc_engine_trigger_ignition_sweep(engine, ts_ns)` |

- **`mc_engine_get_diagnostics_snapshot` (16 `double`, `bridge.rs`):**
  `0:diag_version(1)`, `1:step_count`, `2:current_gear`, `3:gear_confidence`, `4:normalized_rpm_ratio`, `5:estimated_wheel_hp`, `6:estimated_wheel_torque_nm`, `7:max_wheelie_angle_deg`, `8:longest_wheelie_duration_sec`, `9:longest_wheelie_distance_meters`, `10:ignition_boot_phase_code`, `11:night_mode_factor`, `12:traction_control_active`, `13:is_neutral`, `14:is_clutch_pulled`, `15:transmission_state_code`.

---

## Grup 4 — `wgpu` Surface Dinamik Kontrolü (4 mevcut + 4 yeni uç)

**Kotlin sınıfı:** `com.oemcluster.pro.bridge.RustBridge`

| Kotlin `external` imzası | Durum | Anlam |
|---|---|---|
| `nativeHealthCheck(): String` | Aktif | JNI sağlık kontrolü. |
| `nativeSurfaceCreated(surface: Surface)` | Aktif | `ANativeWindow` üzerinde `wgpu` yüzeyini kur. |
| `nativeSurfaceChanged(width: Int, height: Int)` | Aktif | Swapchain boyutlandır. |
| `nativeSurfaceDestroyed()` | Aktif | Yüzey kaynaklarını bırak. |
| `nativeWarmUp(): Int` | Bekleyen | `wgpu` cihazı + 403 katalog pipeline ön ısıtması (`MC_OK`). |
| `nativeIsReady(): Boolean` | Bekleyen | Dinamik `wgpu` kadran ve shader hazır mı (`true` → `RideScreen` varsayılan `wgpu` açar). |
| `nativeSetGaugeSkin(skinId: String, subMode: Int): Int` | Bekleyen | Aktif 403 OEM / Custom kadran kimliği ve alt modunu Rust `wgpu` sahnesine geçir. |
| `nativePushTelemetry(speedKmh: Float, rpm: Float, gear: Int, leanDeg: Float, coolantC: Float, fuelRatio: Float): Int` | Bekleyen | 120 Hz canlı telemetriyi shader uniform'larına yaz. |

---

## Sonraki Fazlar (Ön Bildirim)

- `road_dyno_curve_snapshot`, `audio_fft_spectrum_bands`, `gear_autolearn_status`, `lap_timer_summary` (`MOTOR`)
- `ekf_set_tuning`, `imu_set_filter`, `audio_set_wind_gate` (`SİSTEM / Mühendis`)
- `fidelity_compare_snapshot` (`ADR-0001` SSIM / ΔE76 — `STÜDYO A/B Inspector`)

---

## Grup 5 — GPX Projection, Curvature & Lap (`mc_gpx_*`)

**Rust tek kaynak kuralı:** `rust/motocross-core/src/gpx/{projection.rs, curvature.rs, lap.rs}` içindeki `EnuProjection`, `CornerRadar` ve `LapTimer` motorları için C-ABI sözleşmesidir (Kotlin'e ağır Menger eğrilik / ENU projeksiyon matematiği kopyalanmaz):

| Kotlin `@JvmStatic external` imzası | Rust C-ABI ucu | Anlam |
|---|---|---|
| `nativeGpxCreate(): Long` | `mc_gpx_create()` | ENU + CornerRadar + LapTimer oturumu oluştur. |
| `nativeGpxDestroy(handle: Long)` | `mc_gpx_destroy(gpx)` | Oturumu serbest bırak. |
| `nativeGpxLoadTrack(handle: Long, latLonPairs: DoubleArray, pointCount: Int): Int` | `mc_gpx_load_track(gpx, ptr, count)` | WGS84 `(lat, lon)` rotasını ENU düzlemine yükle. |
| `nativeGpxEvaluatePosition(handle: Long, latDeg: Double, lonDeg: Double, out: DoubleArray): Int` | `mc_gpx_evaluate_position(gpx, lat, lon, out, 8)` | Kümülatif mesafe, yaklaşan viraj yönü, viraj mesafesi ve önerilen güvenli hızı döndür. |
| `nativeGpxLapTick(handle: Long, timestampNs: Long, latDeg: Double, lonDeg: Double, out: DoubleArray): Int` | `mc_gpx_lap_tick(gpx, ts, lat, lon, out, 8)` | Tur / 3-sektör delta özetini döndür. |
