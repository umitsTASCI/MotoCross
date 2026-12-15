# FAZ 4 Kanıt Paketi — 1:1 Bayrak Gemisi OEM Kadran Paritesi & `SİSTEM` + Platform Servisleri

- **Branch:** `v7-hybrid`
- **Commitler (tümü `< 450` satır):**
  - `ab78da2` — `feat(renderer): polish BMW K67 and add 1:1 Ducati Panigale V4 Track Evo/Road`
  - `66d8acd` — `feat(renderer): add 1:1 Yamaha YZF-R1/R1M YRC Track and Street TFT`
  - `2957e08` — `feat(renderer): add 1:1 Honda Fireblade SP and Kawasaki ZX-10R/H2 renderers`
  - `a3a392d` — `feat(renderer): route Honda and Kawasaki flagship skins to 1:1 renderers`
  - `c625126` — `feat(platform): add thermal ladder, OLED pixel shift, SAF backup and permissions`
  - `f194e93` — `feat(system): add 5A/5B/5C state store and unit tests`
  - `1424bf2` — `feat(system): add 5A rider settings with 7 themes, units, keys and ICE`
  - `baad0fb` — `feat(system): add 5B locked engineer tuning for EKF, IMU, FFT and OLED`
  - `8730c64` — `feat(system): add 5C live diagnostics, SAF .mcbackup and SystemScreen`
  - `63d61dd` — `feat(shell): wire SİSTEM mode, Crossfade transitions, OLED shift and ICE card`
  - `ccd5b9e` — `fix(system): shorten compact colorblind swatch labels to prevent clipping`

## Derleme, Birim Test & Statik Doğrulamalar

- `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17, `ccd5b9e` üzerinde): `BUILD SUCCESSFUL`, çıkış kodu `0`.
- `aapt2.exe dump badging app\build\outputs\apk\debug\app-debug.apk | Select-String 'INTERNET'`: `INTERNET_COUNT=0`.
- UTF-8 BOM denetimi (20 değiştirilen/oluşturulan dosya): `BOM_COUNT=0`.
- Emülatör `Medium_Phone_API_36.1` (`-gpu host`) üzerinde `docs/evidence/faz4/logcat.txt`: `0` `FATAL`, `0` `AndroidRuntime` crash, `0` `SecurityException`.

## Görsel Doğrulama Ekran Görüntüleri (`2400x1080`)

- `ducati-panigale-v4-oem.png`: Ducati Panigale V4 `Track Evo` — MotoGP eğri RPM şeridi, kutulu vites, eğim yayı ve 5'li `DTC/DWC/DSC/EBC/DQS` matrisi.
- `yamaha-r1-yrc-oem.png`: Yamaha YZF-R1 / R1M — yükselen renk bloklu devir şeridi, `FR BRAKE` / `ACCEL G` çift dikey barlar ve 7'li `YRC` matrisi.
- `kawasaki-zh2-boost-oem.png`: Kawasaki Z H2 Supercharged — zümrüt yeşili kavisli bar, `BOOST PRESSURE` paneli ve `POWER/KTRC/KEBC/KLCM/KQS` şeridi.
- `system-rider-dark.png`: `5A · SÜRÜCÜ AYARLARI` (Gece Kokpit) — 7 tema paleti, kontak/haptic/wake-lock, odak kilidi, fiziksel tuşlar ve ICE düzenleyici.
- `system-rider-daylight.png`: `5A · SÜRÜCÜ AYARLARI` (`GÜNDÜZ TFT` aydınlık mod) — güneş altı yüksek kontrast doğrulandı.
- `system-engineer-dark.png`: `5B · MÜHENDİS` (kilidi açılmış) — `Q_imu`, `R_gps`, `IMU Notch Hz`, `FFT Rüzgar dB`, `GPS %`, `120/90/60 Hz` ve OLED piksel kaydırma.
- `system-diagnostics-dark.png`: `5C · TEŞHİS & VERİ` — `INTERNET İZNİ: YOK · %100 OFFLINE`, canlı donanım sağlığı, 4 izin rozeti ve SAF `.mcbackup`.
