# FAZ 3 Kanıt Paketi — BMW S1000RR K67 OEM Paritesi & `MOTOR` Mühendislik Tezgahı

- **Branch:** `v7-hybrid`
- **Commitler:**
  - `4ceaca5` — `feat(renderer): add BMW K67 round RACE PRO & Pure Ride dial renderers`
  - `94f3c65` — `feat(renderer): route BMW S1000RR K67 to 4 OEM Core screens`
  - `b85b828` — `feat(motor): add pure workbench state models and preview builders`
  - `2b18f76` — `feat(motor): add tactile throttle, quick-shifter, dynamics and scenario controls`
  - `7404e9e` — `feat(motor): add 2A simulation workbench with live OEM gauge preview`
  - `e661c34` — `feat(motor): add 2B drivetrain and what-if gearing workbench`
  - `96d76e8` — `feat(motor): add 2C road dyno canvas, drag timers and lap sector deltas`
  - `19adcfd` — `feat(motor): add 2D mount level, acoustic FFT and GPS gear calibration`
  - `88cd0c3` — `feat(motor): host 4-subtab MOTOR workbench in EngineScreen`
  - `4e04264` — `feat(motor): wire global live simulation, crash ICE and scenarios into cockpit`
  - `7484d4f` — `fix(ride): move WGPU toggle pill off BMW gear indicator`
  - `5aad739` — `fix(motor): prevent button/header clipping across 2A, 2C and 2D subtabs`

## Derleme, Birim Test & Offline Doğrulama

- `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17): `BUILD SUCCESSFUL`, çıkış kodu `0` (`5aad739` üzerinde çalıştırıldı).
- `aapt2.exe dump badging app\build\outputs\apk\debug\app-debug.apk | Select-String 'INTERNET'`: `INTERNET_COUNT=0` (sıfır ağ izni).
- UTF-8 BOM kontrolü (değiştirilen 16 dosyada): `BOM_COUNT=0`.
- Emülatör `Medium_Phone_API_36.1` (`-gpu host`) üzerinde `docs/evidence/faz3/logcat.txt`: `0` `FATAL`, `0` `AndroidRuntime` crash, `0` `SecurityException`.

## Görsel Doğrulama Ekran Görüntüleri (`2400x1080`)

- `bmw-k67-core2-analog.png`: BMW M1000RR / S1000RR K67 `CORE 2 ANALOG` (`RACE PRO 1`), çakışmasız `N` kutusu ve alt-sol `WGPU` rozeti.
- `motor-simulation-dark.png`: `2A · SİMÜLASYON` canlı OEM kadran önizlemesi, yaylı gaz/fren, `64 dp` quick-shifter ve `"SÜRÜŞ EKRANINDA AÇ"`.
- `motor-gearing-dark.png`: `2B · AKTARMA & WHAT-IF` Rust `EngineCalc` dişli/lastik sonuçları, KPI kartları ve vites tablosu.
- `motor-dyno-dark.png`: `2C · DYNO & PERFORMANS` Cyan HP / Amber Nm Road Dyno Canvas, kronometreler ve 3 sektör delta çubukları.
- `motor-calibration-dark.png`: `2D · KALİBRASYON` 3 sn su terazisi, 32-bant akustik FFT ve GPS vites auto-learn sihirbazları.
- `ride-sim-active.png`: `Virajlı Dağ Yolu` senaryosunun `SÜRÜŞ` ekranında canlı yansıması (`128 km/h`, `44°`, `SİMÜLASYON AKTİF · DURDUR` ve `SERT SOL VİRAJ · 140 m`).
