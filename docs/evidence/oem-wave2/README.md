# MotoCross v7.0.0 — OEM 1:1 Donanım Paritesi (Dalga 2 Doğrulama Kanıtları)

**Ortam:** `Medium_Phone_API_36.1` (`2400×1080` Landscape, `-gpu host`) · **Paket:** `com.oemcluster.pro` · **Dal:** `v7-hybrid`

## Doğrulanmış Komutlar ve Geçerlik

- **Gradle Derleme & Birim Testleri:** `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` (JDK 17) → `BUILD SUCCESSFUL` (`exit 0`, Dalga 2 testleri dahil `OemWave2ParityTest` tam geçiş)
- **İzin Denetimi (`aapt2 dump permissions`):** `INTERNET_COUNT=0` (%100 offline garanti)
- **Kodlama Denetimi:** Tüm yeni ve düzenlenen `.kt` / `.md` dosyalarında `BOM_COUNT=0` (UTF-8 BOM'suz)
- **Emülatör Logcat (`logcat.txt`):** `libmotocross_ffi.so`, `liboemcluster_native.so`, `libmotocross_jni.so` (`motocross_jni 7.0.0 ok`, `RustBridge hazır=true`) temiz yüklendi; uygulama kaynaklı `FATAL EXCEPTION` = `0`, `SecurityException` = `0` (`AndroidRuntime` satırları yalnızca `monkey` başlatıcısının `result code 0` çıkış kaydıdır).

## Emülatörde Görsel Olarak İncelenip Doğrulanan Kadranlar

| Kadran | Donanım Özellikleri & Görsel Doğrulama | Ekran Görüntüsü |
|--------|----------------------------------------|-----------------|
| **Suzuki Hayabusa Gen 3** | 4 krom halkalı analog kadran (`FUEL`, `0–300 KM/H`, `0–12 RPM`, `TEMP`) + merkez kare TFT (`SDMS-α MODE A`, `PW/TC/LF/EB/QS`) | [suzuki-hayabusa-gen3.png](suzuki-hayabusa-gen3.png) |
| **Suzuki GSX-8S / GSX-8R TFT** | Gündüz (`DAY WHITE`) yüksek kontrast modu, mavi devir bloğu + sağ `S.I.R.S.` matrisi | [suzuki-gsx-tft.png](suzuki-gsx-tft.png) |
| **Triumph Street Triple 765 RS** | Simetrik alttan yukarı kıskaç (pincer) yayları (`Cobalt`), sol `F–E` yakıt & sağ `H–C` hararet merdivenleri, sıfır taşma (`3437b73`) | [triumph-mytriumph-pincer.png](triumph-mytriumph-pincer.png) |
| **Aprilia RSV4 Factory / Tuono V4** | `6` sıralı shift LED, eğik yamuk RPM barı, sağ `LAP / LEAN / QS` paneli ve alt `4`'lü `ATC/AWC/AEB/AEM` matrisi (`3437b73`) | [aprilia-rsv4-aprc.png](aprilia-rsv4-aprc.png) |
| **Honda Africa Twin CRF1100L** | Üst `6.5"` `GOLD` TFT (`P/EB/T/W` + `TRIP/RANGE`) + fiziksel olarak ayrılmış alt negatif LCD (`KM/H`, `N`, 6-bar yakıt, `ODO`) | [honda-africa-twin-dual.png](honda-africa-twin-dual.png) |
| **KTM 1290 Super Adventure S** | `7"` 3-bölmeli Split TFT: sol `TPMS / WP SAT / MTC-ABS / FUEL`, orta turuncu kemer + `KM/H` + `N`, sağ `RIDE MODE` listesi (`3437b73`) | [ktm-1290-adventure.png](ktm-1290-adventure.png) |
| **Husqvarna Norden 901** | İskandinav koyu arduvaz zemin, yukarı basamaklı RPM şeridi, volt-sarı `N` çerçevesi ve sağda `9` kademeli `MTC SLIP (1–9)` barı | [husqvarna-norden-901.png](husqvarna-norden-901.png) |
| **Ducati Multistrada V4 S** | V4 yarı-dairesel devir halkası, sağ `ACC / BSD RADAR`, `SKYHOOK DSS EVO` ve `DTC/DWC/ABS/DQS` dörtlüsü | [ducati-multistrada-v4.png](ducati-multistrada-v4.png) |
| **MV Agusta Brutale 1000 RR** | Kırmızı-altın halka devir göstergesi, sol `MVICS 2.1` ve sağ `TELEMETRY` kartları | [mv-agusta-brutale.png](mv-agusta-brutale.png) |

## İlgili Commitler (`v7-hybrid`)

- `46c2d83` — Suzuki Hayabusa Gen 3 & GSX-8S/S1000GT TFT (`SuzukiOemRenderers.kt`)
- `e980974` — Triumph MyTriumph Cobalt/Furnace kıskaç TFT (`TriumphOemRenderer.kt`)
- `3a96b3f` — Aprilia RSV4/RS660 Track & Road A-PRC TFT (`ApriliaOemRenderer.kt`)
- `780c1fc` — Honda Africa Twin CRF1100L çift TFT + negatif LCD (`HondaAdventureOemRenderer.kt`)
- `1d7684b` — KTM 1290 Super Adventure & Husqvarna Norden 901 (`KtmHusqvarnaAdventureOemRenderer.kt`)
- `caeeb4e` — Ducati Multistrada V4 & MV Agusta + `docs/oem-parity-matrix.md` (`ItalianTouringOemRenderers.kt`)
- `3437b73` — Görsel denetim düzeltmeleri (Triumph kıskaç yönü, KTM `super_adv` & Aprilia RSV4 yönlendirme)
