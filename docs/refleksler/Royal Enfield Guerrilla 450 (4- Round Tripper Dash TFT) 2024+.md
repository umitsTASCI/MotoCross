# Royal Enfield Guerrilla 450 (4- Round Tripper Dash TFT) 2024+

> MotoCross referans profili · Model #304 · `royal_enfield_guerrilla_450`
> Referans görsel: `docs/gostergeler/Royal Enfield Guerrilla 450 (4- Round Tripper Dash TFT) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Royal Enfield Guerrilla 450 (4" Round Tripper Dash TFT) |
| Yıllar | 2024+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Tek yuvarlak puck TFT/LCD (`SINGLE_PUCK_ROUND_TFT_LCD`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 8.500 rpm |
| Maksimum skala | 9.500 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `ROYAL ENFIELD // GRR 450` |
| Alt modlar | Performance Map, Digital |

## 2. Açılış ve kendini test

Kontak ON: açılış geçiş animasyonu, tüm ikazların kontrolü ve son kullanılan ekran. Motor çalışınca ABS ikazı hareket edene kadar yanık kalır.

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
| NORMAL | 0 - 8.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 8.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 8.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 9.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0C0E14 | #07080C |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #FFC107 | #FFC107 |
| Stage 1 | #FF6D00 | #FF6D00 |
| Stage 2 ters | #FF3D00 / #FFFFFF | aynı |

## 6. Araştırma notları

Himalayan 450 / Guerrilla 450'de 4 inç yuvarlak Tripper Dash TFT vardır. Analog (varsayılan) ve dijital (tam harita) olmak üzere iki mod, otomatik gündüz/gece teması, joystick ile menü, vites yükseltme ikazı ve ABS ON/OFF modları bulunur. Harita Google Maps tabanlıdır.

Bu modelde katalog tarafından tanımlı alt modlar: **Performance Map, Digital**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Royal Enfield Tripper Dash](https://www.royalenfield.com/in/en/tripper-dash/)
- [Himalayan 450 owner's manual](https://www.royalenfield.com/content/dam/open-pdf/royal-enfield-new-himalayan-450-owners-manual-bs-six-english.pdf)
- [Himalayan 450 technical specifications](https://www.royalenfield.com/content/dam/open-pdf/royal-enfield-new-himalayan-450_technical_specifications.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
