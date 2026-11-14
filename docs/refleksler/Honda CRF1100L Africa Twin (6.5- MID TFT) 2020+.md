# Honda CRF1100L Africa Twin (6.5- MID TFT) 2020+

> MotoCross referans profili · Model #33 · `honda_africa_twin_1100`
> Referans görsel: `docs/gostergeler/Honda CRF1100L Africa Twin (6.5- MID TFT) 2020+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Honda CRF1100L Africa Twin (6.5" MID TFT) |
| Yıllar | 2020+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Dikey ralli kulesi TFT (`RALLY_TOWER_VERTICAL_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 8.000 rpm |
| Maksimum skala | 10.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `TRUE ADVENTURE // CRF` |
| Alt modlar | Gold, Silver, Bronze |

## 2. Açılış ve kendini test

Kontak ON: Honda logosu, tüm ikaz lambalarının sıralı kontrolü, ardından son kullanılan sürüş ekranı. Motor çalışınca yağ basıncı ikazı birkaç saniye içinde söner.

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
| NORMAL | 0 - 7.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 7.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 8.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 10.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #080A0E |
| Ana renk | #10131A | #FFFFFF |
| Marka vurgusu | #E60012 | #E60012 |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #E60012 / #FFFFFF | aynı |

## 6. Araştırma notları

Honda TFT'lerinde 3'e kadar düzen, otomatik parlaklık ve gündüz/gece arka planı vardır. CBR1000RR-R'de soğuk startta redline 8.000 rpm'e iner, motor sıcaklığı çalışma aralığına gelince 14.000 rpm'in üzerine çıkar. Devir göstergesi ve vites konumu düzenler arasında sabit kalır.

Bu modelde katalog tarafından tanımlı alt modlar: **Gold, Silver, Bronze**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Honda CBR1000RR-R Fireblade SP 2024 basın bülteni](https://hondanews.eu/gb/en/motorcycles/media/pressreleases/462152/24ym-honda-cbr1000rr-r-fireblade-sp)
- [Honda CBR1000RR-R instrument panel](https://powersports.honda.com/motorcycle/supersport/cbr1000rr-r-fireblade-sp)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
