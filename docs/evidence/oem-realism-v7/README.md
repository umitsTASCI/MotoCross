# MotoCross v7.0.0 — Hardware-Realistic OEM Cluster Overhaul & Live Verification Evidence

**Branch:** `v7-hybrid`  
**Package:** `com.oemcluster.pro` (`versionCode = 70000`)  
**Verification Target:** `Medium_Phone_API_36.1` (`-gpu host`), Live `Virajlı Dağ Yolu` simulation (`128 KM/H`, `3` gear, `44°` lean, GPX blind-corner HUD) + `MOTOR -> 2A · SİMÜLASYON`

## 1. Commit Series (`cfcbd50` .. `ece12af`)

| Commit | Summary |
|---|---|
| `cfcbd50` | `feat(renderer): add OemHardwareMaterials optical shader kit for 3D bezels, needles and TFT glass` |
| `c498989` | `feat(renderer): rebuild Ducati Panigale V4 with MotoGP curve, metallic road dial and lean silhouette` |
| `b6486f8` | `feat(renderer): rebuild Yamaha R1 with 72-bar spectrum tach, Track YRC layout and brake/accel bars` |
| `866b495` | `feat(renderer): rebuild Fireblade SP and Kawasaki ZX-10R/H2 with angular blade and 3D boost dial` |
| `e988375` | `feat(renderer): upgrade Hayabusa Gen 3 to 3D chrome bezels, tapered needles and GSX ribbon` |
| `38f3a23` | `feat(renderer): upgrade Triumph pincer blades and Aprilia RSV4 LED/lean cockpit` |
| `1a8aee9` | `feat(renderer): upgrade Africa Twin dual LCD and KTM/Husqvarna Adv clusters` |
| `967a956` | `feat(renderer): upgrade Multistrada V4 Radar and MV Agusta 3D metallic dial` |
| `c9eae3e` | `polish(ui): sleek 10dp shift hairline, fix BMW Core2 40% overlap and clean Motor sim preview` |
| `ece12af` | `fix(renderer): clear Ducati peak-hold tick below clock & prevent Yamaha MODE truncation` |

## 2. Build, Unit Tests, UTF-8 BOM & Security Checks (Post-`ece12af`)

- **Gradle Build & Unit Tests:** `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17) -> `BUILD SUCCESSFUL in 1m 2s` (`50 actionable tasks: 14 executed, 36 up-to-date`), exit code `0`
- **Offline Permission Gate (`aapt2`):** `aapt2 dump permissions app\build\outputs\apk\debug\app-debug.apk | Select-String "android.permission.INTERNET"` -> `INTERNET_COUNT=0`
- **UTF-8 Encoding Integrity:** `FINAL_EDIT_BOM=0` (`BOM_COUNT=0`)
- **Emulator Runtime Logcat (`logcat.txt`):** `LOG_LINES=127`, `APP_FATAL_SECURITY=0` (see [logcat.txt](./logcat.txt))

## 3. Visually Verified Emulator Screenshots (12 / 12)

| # | Cluster / Screen | Key Verified Details | Screenshot |
|---|---|---|---|
| 1 | Ducati Panigale V4 (Track) | 5 shift LEDs, MotoGP curve, peak-hold & `16` clear below `23:51` clock, `44°` lean silhouette, slanted `3`, `DTC/DWC/DSC/EBC/DQS` | [01-ducati-panigale-v4.png](./01-ducati-panigale-v4.png) |
| 2 | Yamaha YZF-R1 (YRC Track) | 68-bar 5-color spectrum tach, 5 LEDs, `128 KM/H`, `GEAR 3`, `ACCEL` orange bar, unclipped `MODE STREET` in 8-col YRC matrix | [02-yamaha-r1-yrc.png](./02-yamaha-r1-yrc.png) |
| 3 | Honda CBR1000RR-R Fireblade SP | 5-LED HRC visor, arched racing bar, `128 KM/H`, crimson slanted `3`, `LEAN 44°` silhouette, 5-cell `P/T/W/EB/QS` | [03-honda-cbr1000rrr-sp.png](./03-honda-cbr1000rrr-sp.png) |
| 4 | Kawasaki Ninja Z H2 (Boost) | 45°-elbow lime/amber/red blade, `128 KM/H`, `GEAR 3`, circular 3D metallic `BOOST` gauge (`+1.25 BAR`, `INTAKE 60°C`) | [04-kawasaki-zh2-boost.png](./04-kawasaki-zh2-boost.png) |
| 5 | Suzuki Hayabusa Gen 3 | 4 3D brushed-chrome dials with glowing red needles at `128 KM/H` & `12k RPM`, twin shift LEDs, `3`, `SDMS-α MODE A` | [05-suzuki-hayabusa-gen3.png](./05-suzuki-hayabusa-gen3.png) |
| 6 | Triumph Street Triple 765 RS | Glowing Cobalt pincer blades, `2/6/11/13` numerals, `128 KM/H`, `3`, side `F–E` / `H–C` ladders, `LEAN 44°` | [06-triumph-765rs-pincer.png](./06-triumph-765rs-pincer.png) |
| 7 | Aprilia RSV4 (a-PRC) | 6 shift LEDs, slanted bar, `128 KM/H`, crimson trapezoid `3`, `44°` lean silhouette, 5-cell `ATC/AWC/AEB/AEM/ALC` | [07-aprilia-rsv4-aprc.png](./07-aprilia-rsv4-aprc.png) |
| 8 | BMW S1000RR (Core 2) | Analog needle on 16k redzone, `128 km/h`, `3`, `44°` lean, DTC ladder `10 / 20 / 30 / 40 / %` separated cleanly | [08-bmw-s1000rr-core2.png](./08-bmw-s1000rr-core2.png) |
| 9 | Ducati Multistrada V4 (Radar) | 3D brushed-chrome dial + tapered red needle, `128 KM/H`, `3`, `ACC / BSD RADAR` lane perspective graphic, `SKYHOOK DSS EVO` | [09-ducati-multistrada-v4.png](./09-ducati-multistrada-v4.png) |
| 10 | KTM 1290 Super Adventure | Wheel TPMS rings `2.5 / 2.9`, `OFFROAD` susp, recessed circular dial + orange/red arch, `128 KM/H`, `3`, `LEAN 44°`, `RALLY` | [10-ktm-1290-adventure.png](./10-ktm-1290-adventure.png) |
| 11 | Honda Africa Twin CRF1100L | `TOUR // GOLD` + compass heading strip, `P/EB/T/W` tiles, `44°` lean silhouette + lower recessed LCD (`128 KM/H`, `3`, `FUEL`, `ODO`) | [11-honda-africa-twin.png](./11-honda-africa-twin.png) |
| 12 | Motor Simulation Workbench | `2A · SİMÜLASYON` (`34 KM/H`, `4506 RPM`, gear `2`, `19 HP`) with unobstructed preview clock | [12-motor-sim-clean.png](./12-motor-sim-clean.png) |
