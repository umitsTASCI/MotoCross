# Frontend → Backend FFI istekleri (v7 FAZ 1)

Bu belge Kotlin/Compose hattının Rust hattından beklediği uçların tek sözleşmesidir.
Frontend dalı `rust/` klasörüne dokunmaz; aşağıdaki uçlar eklenene kadar Kotlin tarafı
`// TODO(rust-ffi)` işaretli yerel adaptörlerle çalışır. Tümü JNI sınıfı:
`com.oemcluster.pro.bridge.RustBridge` (aksi belirtilmedikçe). Thread kuralı: ana thread'den
çağrılır, hepsi < 1 ms döner, hiçbiri fırlatmaz.

## 1. wgpu kadran

| Kotlin imzası | Rust JNI adı | Anlam |
|---|---|---|
| `external fun nativeTriggerIgnitionSweep()` | `Java_com_oemcluster_pro_bridge_RustBridge_nativeTriggerIgnitionSweep` | wgpu kadranında tam devir süpürmesi (şimdilik v6 `NativeTelemetryEngineBridge.triggerIgnitionSweep` kullanılıyor). |
| `external fun nativeSetSurfaceVisible(visible: Boolean)` | `..._nativeSetSurfaceVisible` | Ön yüklemede yüzey ısınır ama ilk kare sunumu, kontak bitene dek bastırılabilir (Z-order için yedek plan). |
| `external fun nativeWarmUp()` | `..._nativeWarmUp` | `wgpu` cihazı + 403 katalog + pipeline'ları asenkron ısıt; hazır olunca `nativeIsReady()` true. |
| `external fun nativeIsReady(): Boolean` | `..._nativeIsReady` | Zero-wait kontrolü. |

## 2. Motor sesi (`MotoAudioBridge`)

Kotlin `PreviewAudioAdapter` yalnızca sunum sesidir (klik, pompa, marş, ateşleme, rölanti).
Gerçek motor sentezleyici şu uçlarla gelecek:

| Kotlin imzası | Anlam |
|---|---|
| `external fun audioEngineStart(profileId: Int)` | Aktif motosiklet ses profilini yükle ve başlat. |
| `external fun audioEngineSetRpm(rpm: Float)` | Canlı devir. |
| `external fun audioEngineSetLoad(load: Float)` | Gaz/yük 0..1. |
| `external fun audioEngineCue(cue: Int)` | 0=prime 1=marş 2=ateşle (bark) 3=rölanti. |
| `external fun audioEngineStop()` | Durdur ve kaynakları bırak. |

## 3. FAZ 2 — Dinamik 307+ Kadran & Canlı Telemetri İsteği (`SÜRÜŞ`)

Mevcut durumda `RustBridge` yalnızca statik BMW RACE barını sunuyor. Tüm 307+ kadranın
`wgpu` yüzeyinde canlı telemetriyle akması için aşağıdaki JNI uçları beklenmektedir:

| Kotlin imzası | Anlam |
|---|---|
| `external fun nativeSetGaugeSkin(skinId: String, subMode: Int)` | Aktif OEM veya CUSTOM kadran kimliğini ve alt modunu Rust sunucusuna geçir. |
| `external fun nativePushTelemetry(speedKmh: Float, rpm: Float, gear: Int, leanDeg: Float, coolantC: Float, fuelRatio: Float)` | 120 Hz canlı telemetri anlık görüntüsünü `wgpu` shader'ına aktar. |

## 4. Sonraki fazlar için ön bildirim

`nativeClusterStep`/`mc_engine_cluster_step` JNI sarmalayıcısı (`SÜRÜŞ` canlı veri), `mc_engine_set_shift_light`,
`mc_engine_set_drive_mode`, `mc_engine_set_wheelie`, `mc_engine_cluster_refuel`,
`mc_engine_cluster_reset_trip`.


## 3. FAZ 3 — `MOTOR` Mühendislik Tezgahı FFI İstekleri

- `road_dyno_curve_snapshot(profile_id: &str) -> Vec<DynoPoint>` (`MotorDynoTab`, geçici önizleme: `buildPreviewDynoCurve`)
- `audio_fft_spectrum_bands(band_count: usize) -> Vec<f32>` (`MotorCalibrationTab`, geçici önizleme: `buildPreviewFftBands`)
- `gear_autolearn_status() -> Vec<GearLearnSlot>` (`MotorCalibrationTab`, geçici önizleme: `buildInitialGearSlots`)
- `lap_timer_summary() -> LapTelemetrySummary` (`MotorDynoTab`, geçici önizleme: `buildPreviewLapSummary`)


## 4. FAZ 4 — `SİSTEM` Mühendis & Teşhis FFI İstekleri

- `ekf_set_tuning(q_imu: f32, r_gps: f32)` (`SystemEngineerTab`, yerel depo: `SystemPreferencesStore`)
- `imu_set_filter(notch_hz: u16)` (`SystemEngineerTab`, yerel depo: `SystemPreferencesStore`)
- `audio_set_wind_gate(gate_db: i16)` (`SystemEngineerTab`, yerel depo: `SystemPreferencesStore`)
- `diagnostics_snapshot() -> DiagnosticsSnapshot` (`SystemDiagnosticsTab`: IMU Hz, GPS HDOP, wgpu p50/p95/p99 ms)


## 5. FAZ 5 & FAZ 6 — `GARAJ` ve `STÜDYO` FFI İstekleri

- `fidelity_compare_snapshot(skin_id: &str) -> FidelityMetrics { ssim: f32, delta_e76: f32 }` (`StudioAbInspectorTab`, geçici önizleme: `studioFidelityMetrics`)
- `studio_export_mcgauge(config_json: &str) -> Result<Vec<u8>>` (`StudioDesignerTab`, şimdilik SAF JSON `.mcgauge` + `serializeMcGauge`)
- `trip_replay_stream(trip_id: &str, progress: f32) -> TelemetrySnapshot` (`CockpitShell` Replay, geçici önizleme: `SimulationController` eğri oynatımı)
