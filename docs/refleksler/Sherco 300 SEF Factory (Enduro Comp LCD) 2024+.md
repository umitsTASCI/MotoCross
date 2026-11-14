# Sherco 300 SEF Factory (Enduro Comp LCD) 2024+

> MotoCross referans profili · Model #295 · `sherco_300_sef`
> Referans görsel: `docs/gostergeler/Sherco 300 SEF Factory (Enduro Comp LCD) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Sherco 300 SEF Factory (Enduro Comp LCD) |
| Yıllar | 2024+ |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | F1 tarzı dijital ark/segment bar (`F1_DIGITAL_ARC_BAR`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 12.500 rpm |
| Maksimum skala | 14.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Desteklenmiyor |
| Açılış metni | `SHERCO // 300 SEF` |
| Alt modlar | Factory Enduro |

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
| NORMAL | 0 - 12.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 12.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 12.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 14.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #080D18 | #050810 |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #0091EA | #0091EA |
| Stage 1 | #FFD600 | #FFD600 |
| Stage 2 ters | #0091EA / #FFFFFF | aynı |

## 6. Araştırma notları

Model, kataloğunda tanımlı OEM ekran teknolojisini kullanır. Açılışta tüm ikaz lambaları kontrol edilir, ardından son kullanılan sürüş ekranı gelir. Shift-light eşiği ve redline model profilinden gelir.

Bu modelde katalog tarafından tanımlı alt modlar: **Factory Enduro**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

Bu marka için üretici kılavuzu doğrudan erişilebilir değildi; donanım ve refleks profili katalog şartnamesi ile aynı segmentteki doğrulanmış OEM davranışlarından türetildi. Kesin animasyon süreleri uygulama simülasyon spec'idir.

## 7. Kaynaklar


---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
