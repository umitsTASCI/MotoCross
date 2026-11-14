# CFMoto 800MT Explore (8- CarPlay Radar MMI) 2024+

> MotoCross referans profili · Model #300 · `cfmoto_800mt_explore`
> Referans görsel: `docs/gostergeler/CFMoto 800MT Explore (8- CarPlay Radar MMI) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | CFMoto 800MT Explore (8" CarPlay Radar MMI) |
| Yıllar | 2024+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Panoramik split TFT; sol veri + sağ harita/media (`PANORAMIC_SPLIT_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 9.800 rpm |
| Maksimum skala | 11.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `CFMOTO // 800MT EXPLORE` |
| Alt modlar | CarPlay Split, Adventure |

## 2. Açılış ve kendini test

Kontak ON: gösterge kendini test eder; analog kadranlı sürümlerde ibre 0→maksimum→0 süpürür, TFT sürümlerde logo/açılış animasyonu oynar.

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
| NORMAL | 0 - 9.400 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 9.400 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 9.800 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 11.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0A0E16 | #05080D |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #00B0FF | #00B0FF |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #FF3D00 / #FFFFFF | aynı |

## 6. Araştırma notları

Model, kataloğunda tanımlı OEM ekran teknolojisini kullanır. Açılışta tüm ikaz lambaları kontrol edilir, ardından son kullanılan sürüş ekranı gelir. Shift-light eşiği ve redline model profilinden gelir.

Bu modelde katalog tarafından tanımlı alt modlar: **CarPlay Split, Adventure**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

Bu marka için üretici kılavuzu doğrudan erişilebilir değildi; donanım ve refleks profili katalog şartnamesi ile aynı segmentteki doğrulanmış OEM davranışlarından türetildi. Kesin animasyon süreleri uygulama simülasyon spec'idir.

## 7. Kaynaklar


---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
