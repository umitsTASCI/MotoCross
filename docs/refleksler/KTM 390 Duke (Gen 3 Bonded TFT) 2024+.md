# KTM 390 Duke (Gen 3 Bonded TFT) 2026

> MotoCross referans profili · Model #2 · `ktm_390_duke_gen3`
> Referans görsel: `docs/gostergeler/KTM 390 Duke (Gen 3 Bonded TFT) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | KTM 390 Duke (Gen 3 Bonded TFT) |
| Yıllar | 2026 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Keskin yatay EVO düzeni; geniş devir şeridi (`SHARP_HORIZONTAL_EVO_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 10.200 rpm |
| Maksimum skala | 12.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `READY TO RACE` |
| Alt modlar | Street, Track |

## 2. Açılış ve kendini test

Kontak açılınca karşılama yazısı (READY TO RACE) ve tüm ikaz lambaları kısa bir kontrol yapar; TFT açılış animasyonu tamamlanınca son kullanılan ekran gelir.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
| Vites büyütme | Son tepe devir 1.8 s boyunca ince iz olarak kalır (peak hold) | 1.8 s |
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
| NORMAL | 0 - 9.800 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 9.800 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.200 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 12.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #060608 |
| Ana renk | #0C0C0C | #FFFFFF |
| Marka vurgusu | #FF6600 | #FF6600 |
| Stage 1 | #FF6600 | #FF6600 |
| Stage 2 ters | #FF6600 / #FFFFFF | aynı |

## 6. Araştırma notları

KTM'in renkli TFT/LCD kombinasyonu; RPM1'de shift ikazı yanar, RPM2'de tüm ekran turuncu/kırmızıya döner. 2024 390 Duke'ta RPM1'de ekran flaşlar, RPM2'de ekran sürekli kırmızı/turuncu olur. Rodajda (ilk 1.000 km) shift ikazı 6.500 rpm'de sabittir; ilk servisten sonra 6. viteste motor sıcakken devre dışı kalır.

Bu modelde katalog tarafından tanımlı alt modlar: **Street, Track**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [KTM 390 Duke 2018 Owner's Manual](https://www.ktmshop.se/documents/18_3213782_en_OM.pdf)
- [KTM 390 Duke 2024 Owner's Manual](https://www.ktmshop.se/bike-manuals/24_3214960_en_OM.pdf)
- Referans görsel kaynağı: [motoring-trends.com](https://www.motoring-trends.com/two-wheelers/ktm-250-duke-gets-all-new-5-inch-tft-display-with-navigation-bluetooth-connectivity/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
