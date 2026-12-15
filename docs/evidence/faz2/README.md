# FAZ 2 kanıtı — Minimalist Tam Ekran OEM `SÜRÜŞ` Kokpiti & Çoklu-OEM Parite

Tarih: 2026-12-15  
Branch: `v7-hybrid`  
Frontend Commit'leri: `dc4a764`, `a37721d`, `1bb8999`, `32173a0`, `322e91e`, `2736843`, `d31c34b`, `ccc76da`, `60d0611`

## Teslim edilenler

- **1:1 OEM Kadran Paritesi (`OemEuropeanClusterRenderers.kt`, `RideScreen.kt`):** Tüm 307+ katalog modeli tam ekran (`showStatusRail = false`, gereksiz dış yan paneller ve üst üste binen GPS kutusu olmadan) kendi fabrika orijinaliyle çizilir; `KTM 390 Duke Gen 3` (`ref-01.jpg` ile 1:1) ve `BMW S1000RR K67 RACE BAR` birebir yükseltildi.
- **Minimalist SÜRÜŞ HUD (`RideCockpitState.kt`, `RideHudWidgets.kt`):**
  - 120 Hz sıfır-recomposition `ShiftColdRedlineStrip` (soğuk motor `< 65 °C` buz mavisi sanal redline + 8/12 Hz shift flaşı + `Reduce Motion` uyumu).
  - Kompakt Yatış & G-G Tutunma Dairesi (`CompactLeanGGWidget`).
  - Alt minimalist dock (`MinimalRideDock`): tek satır Turn-by-Turn / GPX Kör Viraj Radarı (`<= 300 m` öncelikli) + 315 kadranlık anlık `< / seçici / >` düğmeleri.
  - Tam ekran Kaza Geri Sayımı & Acil Durum (`ICE`) Kartı + `ReplayScrubBar` + çift dokunuş %100 saf OEM Zen modu + yatay kaydırmayla alt mod geçişi.
- **Katalog Hızlı Seçici (`OemGaugeQuickPicker.kt`):** Doğal klavyeli arama + 10 marka filtresi (`TÜMÜ`, `KTM`, `BMW`, `DUCATI`, `YAMAHA`, `KAWASAKI`, `HONDA`, `SUZUKI`, `APRILIA`, `TRIUMPH`).
- **Kabuk & Platform (`CockpitShell.kt`, `HardwareKeyController.kt`, `MainActivity.kt`):** Ses/BT gidon tuşları (`dispatchKeyEvent`, emülatörde `KEYCODE_MEDIA_PREVIOUS` ile Zen çıkışı canlı doğrulandı), kalıcı amber simülasyon bandı, hiyerarşik `BackHandler` ve `>= 30 km/h` Yüksek Hız Odak Kilidi.

## Doğrulama komutları ve sonuçları

| Komut | Çıkış | Not |
| --- | --- | --- |
| `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17) | 0 | `GaugeSpeedRpmContractTest`, `BikeAndGaugeAuditTest`, `RideCockpitStateTest`, `HardwareKeyControllerTest`, `SecurityAuditTest` dahil tüm testler geçti |
| `aapt2 dump badging app\build\outputs\apk\debug\app-debug.apk \| Select-String INTERNET` | 0 satır | `INTERNET` izni yok (%100 offline) |
| Emülatör `Medium_Phone_API_36.1` (`2400x1080`) | PID 11785 canlı | `motocross_jni 7.0.0 ok`, `RustBridge hazır=true`, `ERRORS=0` (`logcat.txt`) |

## Görsel kanıtlar (`docs/evidence/faz2/`)

- `ride-ktm390-gen3-dark.png`: KTM 390 Duke Gen 3 (`#002`) — yeşil `N`, çapraz yakıt çubuğu, boomerang devir eğrisi `1..10`, geometrik `0 KM/H`, 4 sütunlu motorsport bar ve minimalist alt dock.
- `gauge-picker-dark.png`: `315 / 315` OEM Kadran Hızlı Seçici (arama + marka filtreleri + `#002 AKTİF`).
- `ride-bmw-s1000rr-dark.png`: BMW M1000RR / S1000RR K67 (`#046`) — `DTC 10..40%`, `8..16` rampa + redline kaması, `00° MAX` yatış podu, `LAP / BEST` ve `WGPU` geçiş düğmesi.
- `ride-ducati-v4-dark.png`: Ducati Panigale V4 (`#055`) — İtalyan üç renk şeridi, kırmızı devir barı, `RANGE 288 km`, `DTC 2 / DWC 2 / DSC 1 / EBC 2 / DQS U/D`, `TRACK EVO`.
- `ride-zen-fullscreen.png`: Çift dokunuş %100 saf OEM tam ekran Zen modu.
- `ride-daylight.png`: `GÜNDÜZ` aydınlık tema altında tam ekran OEM görünümü.
