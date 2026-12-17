<div align="center">

<img src="docs/motocross-banner.svg" alt="MotoCross v7.0.0 — Hibrit Motosiklet TFT Kokpiti" width="100%" />

# MotoCross v7.0.0

**%100 Offline, OEM Kalitesinde Hibrit Motosiklet TFT Kokpiti — Rust 400 Hz Fizik/DSP/wgpu Motoru + Jetpack Compose HMI**

[English (README.md)](README.md) · **Türkçe**

[![Sürüm](https://img.shields.io/badge/S%C3%9CR%C3%9CM-v7.0.0%20(%2370000)-FFB020?style=flat-square&labelColor=0D1117)](https://github.com/umitsTASCI/MotoCross/releases/tag/v7.0.0)
[![Backend](https://img.shields.io/badge/BACKEND-RUST%20(NO--UNSAFE%20CORE)-F74C00?style=flat-square&labelColor=0D1117)](#hibrit-mimari)
[![Frontend](https://img.shields.io/badge/FRONTEND-KOTLIN%20%2F%20COMPOSE-7F52FF?style=flat-square&labelColor=0D1117)](#calisma-alani-ve-depo-haritasi)
[![Renderer](https://img.shields.io/badge/RENDERER-WGPU%20(120%20Hz%20HEDEF)-00D4FF?style=flat-square&labelColor=0D1117)](#neden-motocross-v7)
[![Gizlilik](https://img.shields.io/badge/G%C4%B0ZL%C4%B0L%C4%B0K-0%20INTERNET%20%C4%B0ZN%C4%B0-16E07B?style=flat-square&labelColor=0D1117)](SECURITY.md)
[![API](https://img.shields.io/badge/ABI-C--ABI%20v5%20%E2%80%A2%2038%20JNI-E6EDF3?style=flat-square&labelColor=0D1117)](docs/ffi-frontend-requests.md)
[![Testler](https://img.shields.io/badge/TESTLER-711%20GE%C3%87T%C4%B0%20(453%20RUST%20%2B%20258%20KOTLIN)-16E07B?style=flat-square&labelColor=0D1117)](#kaynaktan-derleme-ve-dogrulama)
[![Lisans](https://img.shields.io/badge/L%C4%B0SANS-PROPRIETARY%20CORE%20%C2%B7%20MIT%2FAPACHE--2.0%20ARA%C3%87LAR-8B949E?style=flat-square&labelColor=0D1117)](#lisans-ve-gelistirici)

</div>

---

## Ekran Görüntüsü Vitrini

v7 kokpitinden gerçek Android ekran görüntüleri (`docs/media/`):

<table>
  <tr>
    <td width="50%">
      <img src="docs/media/01-ignition.png" alt="İnteraktif Kontak ve Marş Açılışı" width="100%" />
      <br /><sub><strong>1. İnteraktif Kontak &amp; Marş</strong> — Fırçalanmış mesnet üzerinde kontak yuvası (<code>LOCK → OFF → IGN → START</code>), 6 ikaz lambası self-test, yakıt pompası prime, haptic darbe &amp; arka plan <code>wgpu</code> ön-ısıtma.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/02-ride-ducati-v4.png" alt="SÜRÜŞ Kokpiti — Ducati Panigale V4 Düzeni" width="100%" />
      <br /><sub><strong>2. Canlı SÜRÜŞ Kokpiti</strong> — Yüksek kontrastlı OEM kadran düzeni, üst RPM şeridi + shift light, tabular (<code>tnum</code>) telemetri, kompakt yatış/G-G şeridi ve katlanabilir sol ray.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/03-ride-yamaha-r1.png" alt="SÜRÜŞ Kokpiti — Yamaha YZF-R1 YRC Düzeni" width="100%" />
      <br /><sub><strong>3. Çok Markalı OEM Kütüphanesi</strong> — PWR/TCS/SCS/LIF/QSS/EBM/BC göstergeli ve ön fren/ivme çubuklu Yamaha R1 YRC telemetri kokpiti.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/04-ride-daylight-ktm.png" alt="Gündüz TFT Paleti — KTM 1290 Super Adventure" width="100%" />
      <br /><sub><strong>4. Güneş Altı Gündüz TFT Paleti</strong> — Gece Kokpit, OLED Saf Siyah, Gece Görüşü ve Renk Körü uyumlu paletlerin yanında yüksek okunurluklu Gündüz TFT çerçevesi.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/05-motor-simulation.png" alt="MOTOR Simülasyon Test Tezgahı" width="100%" />
      <br /><sub><strong>5. 400 Hz Simülasyon Tezgahı (MOTOR)</strong> — Yaylı gaz/fren kolları, 64 dp quick-shifter vites tuşları, yatış/wheelie/stoppie, 6 deterministik makro ve 48 kHz prosedürel motor sesi.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/06-motor-dyno.png" alt="Sanal Road Dyno ve Tur Deltası" width="100%" />
      <br /><sub><strong>6. Sanal Road Dyno &amp; Sektör Delta</strong> — Parmağa duyarlı HP/Nm dyno eğrisi, eğim düzeltmeli 0–100 / 100–200 / 0–400 m kronometre ve offline 3 sektörlü GPS tur sayacı.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/07-garage-fleet.png" alt="Çoklu Motosiklet Garajı ve Bakım Panosu" width="100%" />
      <br /><sub><strong>7. Çoklu Motor Garajı &amp; Bakım</strong> — Tek dokunuşla motor değişimi (dişli/lastik/ateşleme sırası/kadran/bakım sayaçları), yakıt/DTE ve GPX/CSV/JSON yolculuk replay arşivi.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/08-system-diagnostics.png" alt="Sistem Teşhisi ve %100 Offline Doğrulama" width="100%" />
      <br /><sub><strong>8. Teşhis &amp; Sıfır-Ağ Kanıtı</strong> — Canlı sensör sağlığı, Rust JNI durumu, crash-safe izin matrisi, SAF <code>.mcbackup</code> ve doğrulanmış <code>INTERNET = 0</code> kartı.</sub>
    </td>
  </tr>
</table>

---

## Neden MotoCross v7?

- **Sıfır-Ağ Gizliliği (`INTERNET = 0`):** `AndroidManifest.xml` içinde `INTERNET` veya herhangi bir ağ izni tamamen yoktur; her APK derlemesinde `aapt2 dump permissions` ve `SecurityAuditTest` tarafından denetlenir. GPX rotaları, özel kadranlar ve yedekler yalnızca Android SAF üzerinden işlenir.
- **İnteraktif Kontak & 48 kHz Prosedürel Motor Sesi (`motocross-audio`):** Telifli MP3 döngüsü yok. Rust motoru; kontak tıklaması, yakıt pompası prime, marş motoru, ateşleme ve quick-shifter kesintisi dahil 8 silindir mimarisinde (`Single`, `Parallel Twin 180°/270°/360°`, `V-Twin`, `Inline-3`, `Inline-4`, `V4`) canlı 48 kHz mono float PCM sentezler ve düşük gecikmeli Android `AudioTrack` üzerinden aktif motor profiline senkron verir.
- **400 Hz Deterministik Fizik & Canlı Simülasyon (`motocross-core` + `motocross-sim`):** 15 durumlu strapdown EKF, What-If dişli/lastik hesaplayıcı, 6 deterministik sürüş makrosu (`IdleWarmup`, `WotZeroToHundred`, `MountainTwisties`, `CityTurnByTurn`, `FaultMatrix`, `CrashAndIcePreview`), `0.5x–4x` ileri/geri sarılabilir `ReplayPlayer` ve 0-diff `400 Hz` golden replay kapısı (600 CSV satırı, 42.819 bayt).
- **5 Modlu Eldiven Dostu TFT HMI:** `>= 56 dp` dokunmatik hedefler (`>= 64 dp` sürüş kritik kontroller), `tnum` tabular rakamlar, 7 tema paleti, Arapça RTL dahil 10 anlık dil, fiziksel ses/BT gidon tuşu eşleme, soğuk motor sanal redline, offline GPX kör viraj radarı ve otomatik kaza geri sayımlı Acil Durum ICE Kartı.
- **OEM Katalog & Custom Studio Pro:** **403 kayıt** (**32 markadan 307 OEM + 96 özel tasarım**), A/B Fidelity Inspector (`SSIM` / `ΔE76`), 19 elemanlı `800%` zoom Per-Pixel Tasarımcı, `200` adımlı geri al/yinele, koşullu kurallar, referans fotoğraf tracing ve `.mcgauge` içe/dışa aktarma.
- **Şeffaf OEM Sadakat Disiplini (`ADR-0001`):** Görsel sadakat ölçümleri [`PARITY.md`](PARITY.md) ve [`docs/adr/ADR-0001-fidelity-gate-reinterpretation.md`](docs/adr/ADR-0001-fidelity-gate-reinterpretation.md) belgelerinde dürüstçe tutulur. Bugün `A` sınıfı doğrulanmış model sayısı **0**'dır; BMW S 1000 RR K67 `race_bar` düz referansa karşı `ÖLÇÜLDÜ` temelinde (`SSIM 0.7232`, `ΔE76 ort. 8.46`), 50 `tft_bar` modeli ise `family_tft_bar` ile deterministik render edilir (`NOT MEASURED`).

---

## Hibrit Mimari

```mermaid
flowchart LR
  subgraph Android["Android Frontend (Kotlin & Jetpack Compose)"]
    HMI["5 Modlu TFT Kokpiti\n(SURUS · GARAJ · MOTOR · STUDYO · SISTEM)"]
    AUDIO_OUT["AudioTrack Pull Thread\n(48 kHz Mono Float PCM)"]
    PLATFORM["Platform Servisleri\n(IMU/GPS · Haptik · SAF · Gidon Tuşları)"]
  end

  subgraph Bridge["FFI / JNI Sınırı (MC_API_VERSION = 5)"]
    JNI["motocross-jni (cdylib)\n38 Dışa Açık JNI Ucu"]
    FFI["motocross-ffi (C ABI + motocross.h)\n46-Slot Telemetri · 32-Slot Küme · 15/18/6 Sim"]
  end

  subgraph Rust["Rust Workspace"]
    CORE["motocross-core\n(forbid unsafe · 400 Hz EKF · GPX · Aktarma)"]
    SIM["motocross-sim\n(forbid unsafe · 400 Hz Fizik · Makrolar · Replay)"]
    AUDIO["motocross-audio\n(forbid unsafe · Prosedürel DSP Mikseri)"]
    RENDER["motocross-render & motocross-gauges\n(tiny-skia + Cosmic Text + wgpu Presenter)"]
    FID["motocross-fidelity\n(SSIM & Delta E76 Ölçüm Aracı)"]
  end

  HMI -->|"SurfaceView ANativeWindow"| JNI
  HMI -->|"Kontroller, Makrolar, Replay, Teşhis"| JNI
  AUDIO_OUT -->|"256 Örnek PCM Çekişi"| JNI
  PLATFORM -->|"Sensörler, What-If, Motor Değişimi"| JNI
  JNI --> FFI
  FFI --> CORE
  FFI --> SIM
  FFI --> AUDIO
  JNI --> RENDER
  FID -.->|"Offline Kalite Kapısı"| RENDER
```

---

## Çalışma Alanı ve Depo Haritası

### Rust Crate'leri (`rust/`)

| Crate | Sorumluluk | Güvenlik Kuralı |
|---|---|---|
| `motocross-core` | 400 Hz EKF telemetri, `BikeConfig`, What-If aktarma, termal/yakıt/ODO/ikaz paketi, GPX ENU & viraj eğriliği | `#![forbid(unsafe_code)]` |
| `motocross-audio` | Kilit-serbest halka tampon mikseri & 8 ateşleme düzeninde 48 kHz prosedürel ses sentezi | `#![forbid(unsafe_code)]` |
| `motocross-sim` | Deterministik 400 Hz simülatör (`Controls`, `Surface`), 6 `MacroRunner` senaryosu, `0.5x–4x` `ReplayPlayer` | `#![forbid(unsafe_code)]` |
| `motocross-render` | Deterministik CPU `DrawList` raster (`tiny-skia` + `cosmic-text`), Lanczos-3 ölçekleme & `wgpu` sunumu | `#![forbid(unsafe_code)]` |
| `motocross-gauges` | Tipli 403 kadran kataloğu (`307 OEM + 96 özel`), BMW K67 (`race_bar`, `race_pro_1`) & parametrik `family_tft_bar` | `#![forbid(unsafe_code)]` |
| `motocross-fidelity` | Ölçülmüş referanslara karşı SSIM & CIE ΔE76 karşılaştırma aracı | — |
| `motocross-data` | v6→v7 şema taşıma yardımcıları & katalog çekirdek verisi | — |
| `motocross-ffi` | Donmuş/eklemeli C ABI v5 (`mc_engine_*`, `mc_audio_*`, `mc_sim_*`) + `include/motocross.h` `static_assert`'leri | `#![deny(unsafe_op_in_unsafe_fn)]` |
| `motocross-jni` | 38 JNI ucu + `wgpu` yüzey iş parçacığı (`ANativeWindow`) sunan Android `cdylib` (`libmotocross_jni.so`) | `#![deny(unsafe_op_in_unsafe_fn)]` + `#![deny(clippy::undocumented_unsafe_blocks)]` |

### Android Paketleri (`app/src/main/java/com/oemcluster/pro/`)

| Paket | Sorumluluk |
|---|---|
| `cockpit/` | TFT jeton sistemi (`CockpitTokens`, 7 tema), `IgnitionScreen`, `CockpitShell`, `RideScreen`, `MotorScreen` (4 sekme), `GarageScreen`, `CustomGaugeStudioWorkspace`, `SystemScreen` |
| `bridge/` | `RustBridge` (`wgpu`, sağlık, sweep), `RustAudioBridge` (48 kHz `AudioTrack`), `RustSimBridge` (`15/18/6` slot), `RustDiagnosticsBridge`, `MotoCrossBridge` |
| `platform/` | `TftHaptics`, `HardwareKeyController`, `SafDocumentBridge`, `GpxRouteLoader`, `ThermalAndDisplayController`, `PermissionCoordinator` |
| `runtime/` & `sensors/` | `SimulationController`, 400 Hz sensör köprüsü, 10 Hz GNSS Doppler hız monitörü |
| `i18n/` | 10 dilde anlık arayüz çevirisi (`TR`, `EN`, `AR-RTL`, `DE`, `IT`, `ES`, `FR`, `JA`, `PT`, `RU`) |

---

## Kaynaktan Derleme ve Doğrulama

### Gereksinimler

- **JDK 17** (`JAVA_HOME`)
- **Android SDK 35** (`build-tools;35.0.0`) & **Android NDK `27.0.12077973`** (`ANDROID_NDK_HOME`)
- **Rust (`1.100.1` MSVC)** + `cargo-ndk 4.1.2` + Android hedefleri:
  ```powershell
  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
  ```

### 1. Rust Workspace Testleri, Clippy & Golden Replay

```powershell
Set-Location rust
cargo +msvc test --workspace
cargo +msvc clippy --workspace --all-targets -- -D warnings
cargo +msvc test -p motocross-core --test golden_replay
```

### 2. Android Native Kütüphaneler (`arm64-v8a`, `armeabi-v7a`, `x86_64` `.so`)

```powershell
# 1) motocross-ffi + C++ header static_assert + NDK link probe
powershell -ExecutionPolicy Bypass -File scripts/build-rust-android.ps1

# 2) motocross-jni derlemesi (mevcut target/android-jniLibs üzerine ekler)
$env:RUSTFLAGS = "-C link-arg=-Wl,-soname,libmotocross_jni.so"
Set-Location rust
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 --platform 26 -o target\android-jniLibs build --release -p motocross-jni
Remove-Item Env:RUSTFLAGS -ErrorAction SilentlyContinue
```

### 3. Android APK, Kotlin Birim Testleri & Sıfır-İnternet Kontrolü

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_NDK_HOME = "$env:ANDROID_HOME\ndk\27.0.12077973"

.\gradlew.bat assembleDebug testDebugUnitTest --console=plain
& "$env:ANDROID_HOME\build-tools\35.0.0\aapt2.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
```

Çıktıda **`INTERNET` satırı sayısı 0** olmalıdır.

---

## Yol Haritası & Mevcut Durum

- [x] **400 Hz Deterministik Çekirdek & Replay:** EKF telemetri, 32-slot küme paketi, What-If aktarma, 6 makro, ileri/geri sarılabilir replay (`MC_API_VERSION = 5`), 0-diff golden replay.
- [x] **48 kHz Prosedürel Kokpit & Egzoz Sesi:** Kilit-serbest Rust mikseri `RustAudioBridge` + Android `AudioTrack` ile 8 motor mimarisinde aktif.
- [x] **5 Modlu TFT Kokpiti & Custom Studio Pro:** İnteraktif kontak, Turn-by-Turn + GPX viraj radarı, 4 sekmeli `MOTOR`, çoklu `GARAJ`, 19 katmanlı `800%` tasarımcı, 2 katmanlı `SİSTEM`, Arapça RTL, gidon tuşları.
- [x] **Tam JNI Entegrasyonu (`libmotocross_jni.so`):** 38 JNI ucu + dinamik `wgpu` yüzey telemetrisi 3 ABI için APK'da paketli.
- [ ] **Canlı Cihaz Yol Doğrulaması:** Gerçek telefonda 48 kHz akustik FFT'nin Rust'a alınması, uzun yol termal `wgpu` FPS ve GPS sektör/tur doğrulaması.
- [ ] **Kalan OEM Referans Paritesi (`ADR-0001`):** Kalan pilot kadranlar için homografi quad referanslarının çıkarılıp `A` sınıfı SSIM/ΔE76 ölçümlerinin tamamlanması.

---

## Lisans ve Geliştirici

- **Lisanslama:** Çekirdek fizik, simülasyon, ses ve FFI crate'leri (`motocross-core`, `motocross-sim`, `motocross-audio`, `motocross-ffi`) **Proprietary** lisanslıdır. Render, katalog, fidelity, data ve JNI crate'leri (`motocross-render`, `motocross-gauges`, `motocross-fidelity`, `motocross-data`, `motocross-jni`) **MIT OR Apache-2.0** çift lisanslıdır. Gömülü font lisansları [`rust/motocross-render/assets/fonts/LICENSES.md`](rust/motocross-render/assets/fonts/LICENSES.md) içindedir.
- **Geliştirici:** Ümit Samet Taşçı (**`ustlabs`**) — [`github.com/umitsTASCI`](https://github.com/umitsTASCI)
