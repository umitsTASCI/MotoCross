# Harley-Davidson CVO Street Glide (12.3- Skyline OS TFT) 2023

> MotoCross referans profili · Model #223 · `harley_cvo_street_glide`
> Referans görsel: `docs/gostergeler/Harley-Davidson CVO Street Glide (12.3- Skyline OS TFT) 2023.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Harley-Davidson CVO Street Glide (12.3" Skyline OS TFT) |
| Yıllar | 2023 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Panoramik split TFT; sol veri + sağ harita/media (`PANORAMIC_SPLIT_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 5.500 rpm |
| Maksimum skala | 6.500 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `CVO // 121 SKYLINE OS` |
| Alt modlar | Sport, Cruise, Touring |

## 2. Açılış ve kendini test

Kontak ON: H-D logosu/açılış animasyonu, ikaz kontrolü, son kullanılan ekran. Motor çalışınca yağ basıncı ikazı söner; yan sehpa açıkken uyarı pop-up'ı çıkar.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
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
| NORMAL | 0 - 5.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 5.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 5.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 6.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0A0B0E | #050608 |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #FF6600 | #FF6600 |
| Stage 1 | #FF6600 | #FF6600 |
| Stage 2 ters | #FF1744 / #FFFFFF | aynı |

## 6. Araştırma notları

Sportster S ve Nightster'da 4 inç yuvarlak TFT vardır: ortada büyük dijital hız, çevresinde kemerli tach, üst kenarda ikazlar; altta arama/uyarı pop-up'ları. Bike Status ekranında lastik basıncı, motor sıcaklığı, yağ basıncı, akü voltajı ve DTC kodları görünür. Navigasyon H-D App üzerinden gelir.

Bu modelde katalog tarafından tanımlı alt modlar: **Sport, Cruise, Touring**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Harley-Davidson Sportster S instrumentation](https://www.h-dmediakit.com/us/news-articles/harley-davidson%C2%AE-sportster%C2%AE-s-model-power-and-technology-details.html)
- [Sportster S TFT menus](https://www.motorcyclenews.com/mcn-fleet/harley-davidson-sportster-s/learning-the-menus/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
