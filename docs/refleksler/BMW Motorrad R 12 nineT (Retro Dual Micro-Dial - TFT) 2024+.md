# BMW Motorrad R 12 nineT (Retro Dual Micro-Dial - TFT) 2024+

> MotoCross referans profili · Model #277 · `bmw_r12_ninet`
> Referans görsel: `docs/gostergeler/BMW Motorrad R 12 nineT (Retro Dual Micro-Dial - TFT) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | BMW Motorrad R 12 nineT (Retro Dual Micro-Dial / TFT) |
| Yıllar | 2024+ |
| Ekran teknolojisi | Retro klasik analog (`RETRO_CLASSIC`) |
| Yerleşim | İkiz klasik analog kadran (tach + speedo) (`DUAL_CLASSIC_ANALOG`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 8.500 rpm |
| Maksimum skala | 10.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `BMW // R 12 nineT` |
| Alt modlar | Heritage Analog, Micro TFT |

## 2. Açılış ve kendini test

Kontak ON: Pre-Ride-Check (3 faz), uzun bekemeden sonra açılış animasyonu; ABS ve DTC kendi kendine test yapar. ABS lambası 5 km/h üzerinde söner.

- İğne/süpürme: kontak ON ile 0 → maksimum → 0, yaklaşık 900 ms, yumuşak yavaşlama.
- Tüm ikaz lambaları aynı anda yanar; motor çalışınca yağ basıncı ve jeneratör ikazları söner.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | İbre süpürmesi + ikaz testi | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İğne doğrusal yükselir; dijital hız 120 ms yumuşatma | anlık |
| Redline'a yaklaşma | Devir bandı uyarı rengine döner | redline - 400 rpm |
| Redline | Devir bandı 8 Hz flaş eder | redline |
| Rev limiter | Devir kesici sınırı gösterilir; aşırı devirde OVER_REV durumu | maks. skala |
| Vites değişimi | Vites rakamı büyüyüp yerine oturur; quickshifter'da 40-80 ms kesinti | 40-80 ms |
| Boş vites | Yeşil `N` ikazı yanar | anlık |
| Yan sehpa açık | Sehpa uyarısı/pop-up | anlık |
| ABS/TC devreye girme | Sarı ikaz flaşı; ABS 5 km/h üzerinde söner | 5 km/h |
| Düşük yakıt | Amber ikaz + kalan menzil | anlık |
| Soğuk motor | Redline/shift eşiği düşer, motor ısındıkça yükselir | sıcaklığa bağlı |
| Gece modu | Arka plan koyulaşır, parlaklık düşer | 80 lux eşiği, 400 ms geçiş |

## 4. Shift-light evreleri

Bu modelde ayrı bir fiziksel shift LED'i yoktur. Uyarı, devir bandının rengi ve ekran içi ikazla verilir:

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 8.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 8.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 8.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 10.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0D0E12 | #08090C |
| Ana renk | #F5F5F5 | #FFE0B2 |
| Marka vurgusu | #0066B1 | #0066B1 |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #E60012 / #FFFFFF | aynı |

## 6. Araştırma notları

BMW TFT'de Pure Ride ve Menu görünümü, M modellerinde M açılış animasyonu vardır. Pre-Ride-Check üç fazlıdır: tüm ikazlar yanar, genel uyarı kırmızıdan sarıya döner, ikazlar ters sırayla söner. Shift light ayarlanan devirde yanar/flaşlar; M modellerinde tüm devir saati flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Heritage Analog, Micro TFT**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [BMW S1000RR Rider's Manual](https://manuals.bmw-motorrad.com/manuals/BA-Extern/IN/BA-INTERNET-COM/PDF/S_0E21_RM_0520_01.pdf)
- [BMW M 1000 RR TFT / M animation](https://www.bmwmotorcyclesofriverside.com/m1000r-for-sale-in-riverside/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
