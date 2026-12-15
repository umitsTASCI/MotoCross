# MotoCross v7.0.0 — Tam Kod Tabanı Denetimi ve Genel Doğrulama Kanıtları

**Ortam:** `Medium_Phone_API_36.1` (`2400×1080` Landscape, `-gpu host`) · **Paket:** `com.oemcluster.pro` · **Dal:** `v7-hybrid`

## Denetim Bulguları & Kapatılan Eksikler

1. **Eksik Modüller Tamamlandı (FAZ 5 + FAZ 6):**
   - `CockpitShell` içinde yer tutucu (`ModePlaceholder`) durumunda bırakılmış olan **MOD 4 (`STÜDYO`)**, tam 3 sekmeli [StudioScreen.kt](../../app/src/main/java/com/oemcluster/pro/cockpit/StudioScreen.kt) (`KATALOG 315+` · `A/B INSPECTOR` · `TASARIMCI` + `.mcgauge` SAF içe/dışa aktarım) olarak hayata geçirildi ve yer tutucu kod tamamen silindi.
   - Eski v6 koyu-tema bağımlı ekrana yönlendirilen **MOD 3 (`GARAJ`)**, tüm 7 temayla (Gündüz TFT dahil) uyumlu yerel v7 [GarageScreen.kt](../../app/src/main/java/com/oemcluster/pro/cockpit/GarageScreen.kt) (`MOTORLAR`, `BAKIM`, `YAKIT & DTE`, `YOLCULUKLAR` + `GPX/CSV/JSON` SAF dışa aktarım) olarak yenilendi.
2. **Etkileşim Bağlantıları & Polisaj:**
   - [CockpitShell.kt](../../app/src/main/java/com/oemcluster/pro/cockpit/CockpitShell.kt) içine canlı `Replay` oynatma döngüsü eklendi; `GARAJ -> YOLCULUKLAR -> REPLAY` tıklandığında `SÜRÜŞ` ekranı açılıp kadran üzerinde canlı hız/devir/vites/yatış akıtıyor ve altta `ReplayScrubBar` (`[||]`, `1x/2x/4x`, `KAPAT`) görünüyor.
   - [OemGaugeQuickPicker.kt](../../app/src/main/java/com/oemcluster/pro/cockpit/OemGaugeQuickPicker.kt) marka çiplerine `HUSQVARNA`, `MV AGUSTA`, `CFMOTO`, `ROYAL ENFIELD`, `INDIAN`, `HARLEY` eklendi.
   - A/B Inspector görsel incelemesinde tespit edilen `0x0 · -1°..+0°` varsayılan geometri metni düzeltildi (`895e90e`).

## Genel Doğrulama Çıktıları

- **Gradle Derleme & Tüm Birim Testleri (`895e90e` koduyla):** `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17) → `BUILD SUCCESSFUL` (`exit 0`, [GarageStateTest.kt](../../app/src/test/java/com/oemcluster/pro/GarageStateTest.kt), [StudioStateTest.kt](../../app/src/test/java/com/oemcluster/pro/StudioStateTest.kt), [OemWave2ParityTest.kt](../../app/src/test/java/com/oemcluster/pro/OemWave2ParityTest.kt) ve tüm regresyon testleri geçti).
- **APK İzin Denetimi (`aapt2 dump permissions`):** `INTERNET_COUNT=0` (%100 offline garanti).
- **UTF-8 BOM Denetimi:** Oluşturulan/düzenlenen tüm `.kt` / `.md` dosyalarında `BOM_COUNT=0`.
- **Emülatör Logcat ([logcat.txt](logcat.txt)):** `LOG_LINES=87`, `FATAL_SECURITY_COUNT=0`.

## Emülatörde Görsel Olarak Doğrulanan Ekranlar

| Ekran / Mod | Konu | Kanıt |
|-------------|------|-------|
| **01 · SÜRÜŞ (Gece)** | Tam ekran KTM 1290 Super Adventure TFT + üst shift şeridi + alt HUD | [01-ride-dark.png](01-ride-dark.png) |
| **02 · SÜRÜŞ (Gündüz TFT)** | `#E9EEF2` açık gümüş-beyaz gün ışığı kokpit şeridi | [02-ride-daylight.png](02-ride-daylight.png) |
| **03 · GARAJ (Gündüz TFT)** | Çoklu motor vitrini, marka filtresi ve yüksek kontrast tema uyumu | [03-garage-bikes.png](03-garage-bikes.png) |
| **04 · GARAJ · BAKIM** | 6 kalemlik ilerleme çubuklu bakım panosu (`YAPILDI` `56 dp` hedefler) | [04-garage-maintenance.png](04-garage-maintenance.png) |
| **05 · REPLAY (`SÜRÜŞ`)** | `Şile Viraj Etabı` canlı kadran oynatımı + alt `ReplayScrubBar` | [05-garage-replay-in-ride.png](05-garage-replay-in-ride.png) |
| **06 · STÜDYO · KATALOG** | `315 / 315` anlık arama, marka/sadakat filtreleri, `KOPYALA & DÜZENLE` | [06-studio-catalog.png](06-studio-catalog.png) |
| **07 · STÜDYO · A/B INSPECTOR** | Bölünmüş sürgü, canlı RPM önizleme, `SSIM / ΔE76` ve teknik referans | [07-studio-ab-inspector.png](07-studio-ab-inspector.png) |
| **08 · MOTOR · SİMÜLASYON** | Canlı test tezgahı + yaylı gaz/fren + Quick-Shifter kontrolleri | [08-motor-simulation.png](08-motor-simulation.png) |
| **09 · SİSTEM · SÜRÜCÜ** | 7 tema paleti, soğuk redline, odak kilidi ve birimler | [09-system-settings.png](09-system-settings.png) |
