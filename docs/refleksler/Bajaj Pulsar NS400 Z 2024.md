# Bajaj Pulsar NS400 Z 2024

> MotoCross referans profili · Model #114 · `bajaj_pulsar_ns400z`
> Referans görsel: `docs/gostergeler/Bajaj Pulsar NS400 Z 2024.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Bajaj Pulsar NS400 Z |
| Yıllar | 2024 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Keskin yatay EVO düzeni; geniş devir şeridi (`SHARP_HORIZONTAL_EVO_TFT`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 9.500 rpm |
| Maksimum skala | 11.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `PULSAR // NS400 Z` |
| Alt modlar | Sport, Track |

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

Fiziksel desen: **Tek üst shift LED'i**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 9.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 9.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 9.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 11.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #060608 |
| Ana renk | #0A0A0A | #F5F5F5 |
| Marka vurgusu | #FF3D00 | #FF3D00 |
| Stage 1 | #FF3D00 | #FF3D00 |
| Stage 2 ters | #FF3D00 / #FFFFFF | aynı |

## 6. Araştırma notları

Model, kataloğunda tanımlı OEM ekran teknolojisini kullanır. Açılışta tüm ikaz lambaları kontrol edilir, ardından son kullanılan sürüş ekranı gelir. Shift-light eşiği ve redline model profilinden gelir.

Bu modelde katalog tarafından tanımlı alt modlar: **Sport, Track**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

Bu marka için üretici kılavuzu doğrudan erişilebilir değildi; donanım ve refleks profili katalog şartnamesi ile aynı segmentteki doğrulanmış OEM davranışlarından türetildi. Kesin animasyon süreleri uygulama simülasyon spec'idir.

## 7. Kaynaklar


---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
