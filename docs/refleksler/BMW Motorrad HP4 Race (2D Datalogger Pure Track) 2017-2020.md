# BMW Motorrad HP4 Race (2D Datalogger Pure Track) 2017-2020

> MotoCross referans profili · Model #54 · `bmw_hp4_race`
> Referans görsel: `docs/gostergeler/BMW Motorrad HP4 Race (2D Datalogger Pure Track) 2017-2020.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | BMW Motorrad HP4 Race (2D Datalogger Pure Track) |
| Yıllar | 2017–2020 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Keskin yatay EVO düzeni; geniş devir şeridi (`SHARP_HORIZONTAL_EVO_TFT`) |
| Shift-LED deseni | MotoGP marshal barı |
| Redline | 14.800 rpm |
| Maksimum skala | 16.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `HP4 RACE // 2D DATALOGGER` |
| Alt modlar | WSBK Track Logger |

## 2. Açılış ve kendini test

Kontak ON: Pre-Ride-Check (3 faz), uzun bekemeden sonra açılış animasyonu; ABS ve DTC kendi kendine test yapar. ABS lambası 5 km/h üzerinde söner.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
| Vites büyütme | Son tepe devir 1.8 s boyunca ince iz olarak kalır (peak hold) | 1.8 s |
| Redline'a yaklaşma | Shift LED'leri/RPM1 uyarısı devreye girer | redline - 400 rpm |
| Redline | Tüm ekran 8 Hz ters renk flaşına geçer | redline |
| Rev limiter | Devir kesici sınırı gösterilir; aşırı devirde OVER_REV durumu | maks. skala |
| Vites değişimi | Vites rakamı büyüyüp yerine oturur; quickshifter'da 40-80 ms kesinti | 40-80 ms |
| Boş vites | Yeşil `N` ikazı yanar | anlık |
| Yan sehpa açık | Sehpa uyarısı/pop-up | anlık |
| ABS/TC devreye girme | Sarı ikaz flaşı; ABS 5 km/h üzerinde söner | 5 km/h |
| Düşük yakıt | Amber ikaz + kalan menzil | anlık |
| Soğuk motor | Redline/shift eşiği düşer, motor ısındıkça yükselir | sıcaklığa bağlı |
| Gece modu | Arka plan koyulaşır, parlaklık düşer | 80 lux eşiği, 400 ms geçiş |

## 4. Shift-light evreleri

Fiziksel desen: **MotoGP marshal barı**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 14.400 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 14.400 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 14.800 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #06080C | #040508 |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #0066B1 | #0066B1 |
| Stage 1 | #FFD600 | #FFD600 |
| Stage 2 ters | #E60012 / #FFFFFF | aynı |

## 6. Araştırma notları

BMW TFT'de Pure Ride ve Menu görünümü, M modellerinde M açılış animasyonu vardır. Pre-Ride-Check üç fazlıdır: tüm ikazlar yanar, genel uyarı kırmızıdan sarıya döner, ikazlar ters sırayla söner. Shift light ayarlanan devirde yanar/flaşlar; M modellerinde tüm devir saati flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **WSBK Track Logger**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [BMW S1000RR Rider's Manual](https://manuals.bmw-motorrad.com/manuals/BA-Extern/IN/BA-INTERNET-COM/PDF/S_0E21_RM_0520_01.pdf)
- [BMW M 1000 RR TFT / M animation](https://www.bmwmotorcyclesofriverside.com/m1000r-for-sale-in-riverside/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
