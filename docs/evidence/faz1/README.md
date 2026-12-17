# FAZ 1 kanıtı — Minimalist Koyu & Aydınlık TFT Tema, TftHaptics ve IgnitionScreen

Tarih: 2026-12-15  
Branch: `v7-hybrid`  
Frontend Commit'leri: `f1f733d`, `62f7dbe`, `7f9439e`, `240eea8`, `228a2d6`, `c7950a8`, `4987a3b`, `65dd0e2`, `b6addde`, `73547a3`, `f6361ee`, `923c49c`

## Teslim edilenler

- **4 Resmi Tema Paleti (7 Şema) & Kalıcı Tercih (`TftColorScheme`, `TftThemePreferences`):** Varsayılan minimalist koyu kokpit (`NIGHT`, `#07090C`), OLED saf siyah (`OLED`), güneş altında okunabilir aydınlık (`DAYLIGHT`, `#E9EEF2`), Gece Görüşü (`NIGHT_VISION`) ve 3 renk körü şeması (`Deuteranopia`, `Protanopia`, `Tritanopia`). Sol raydan tek dokunuşla `GÜNDÜZ` / `GECE` geçişi.
- **Haptic Sözlüğü (`TftHaptics`):** 5 donanım deseni (`KEY_CLICK`, `STARTER_PULSE`, `GEAR_SHIFT`, `DETENT_STEP`, `SHIFT_WARNING`), `VIBRATE` izni ve `checkSelfPermission` koruması (sıfır `SecurityException`).
- **Köprüler & Çevrimdışı Sunum Sesi (`MotoCrossBridge`, `MotoAudioBridge`, `PreviewAudioAdapter`):** `PreviewTones` 22.05 kHz PCM sentezleyicisi + `AudioFocus` uyumu + `// TODO(rust-ffi)` sözleşmesi (`docs/ffi-frontend-requests.md`).
- **Kontak & Marş Açılışı (`IgnitionSequencer`, `IgnitionScene`, `IgnitionScreen`):** Otomatik (`~2.0 sn`) ve etkileşimli anahtar/marş modu, 6 ikaz lambası self-testi, 44 segmentli devir süpürmesi, `GEÇ ›` (`>= 56 dp`), TalkBack semantiği ve arka planda zero-wait `wgpu` yüzey ön-ısıtma (sıfır siyah kare delme).
- **SÜRÜŞ Yerleşim Düzeltmesi (`RideScreen`):** `126 dp` yan raylar ile `11:25`, `106.7`, `12480` sayı kırılmaları giderildi; Turn-by-Turn kartı `wgpu` kadranının altına sabitlendi.

## Doğrulama komutları ve sonuçları

| Komut | Çıkış | Not |
| --- | --- | --- |
| `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17) | 0 | Tüm derleme ve birim testler (`TftPaletteContrastTest`, `TftHapticsPatternTest`, `PreviewTonesTest`, `IgnitionSequencerTest`, `SecurityAuditTest` dahil) geçti |
| `aapt2 dump badging app\build\outputs\apk\debug\app-debug.apk \| Select-String INTERNET` | 0 satır | `INTERNET` izni yok (%100 offline) |
| Emülatör `Medium_Phone_API_36.1` (`2400x1080`) | PID 8057 canlı | `motocross_jni 7.0.0 ok`, `RustBridge hazır=true`, `first frame presented in 7.8442995s`, sıfır `FATAL` / `SecurityException` (`logcat.txt`) |

## Ekran görüntüleri (`docs/evidence/faz1/`)

- `ignition-dark.png`: Minimalist koyu tema kontak sahnesi (CNC üst mesnet, `LOCK/OFF/IGN/START`, lazer kesim anahtar, anoda kırmızı `START`, `ECU OK · 12.6 V · %100 OFFLINE`, `GEÇ ›`).
- `ignition-light.png`: Aydınlık tema kontak sahnesi (`MARŞ` fazı, aktif yay ve marş düğmesi).
- `ride-dark.png`: Minimalist koyu `SÜRÜŞ` ekranı, canlı Rust `wgpu` BMW RACE kadranı, tek satır tabular değerler ve altta sabit Turn-by-Turn bloğu.
- `rail-expanded-dark.png`: Genişletilmiş sol ray (`SÜRÜŞ / GARAJ / MOTOR / STÜDYO / SİSTEM` + `GÜNDÜZ` tema düğmesi).
- `ride-light.png`: Aydınlık `DAYLIGHT` tema `SÜRÜŞ` ekranı.
