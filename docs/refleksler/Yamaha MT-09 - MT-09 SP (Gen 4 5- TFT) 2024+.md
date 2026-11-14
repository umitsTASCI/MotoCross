# Yamaha MT-09 - MT-09 SP (Gen 4 5- TFT) 2024+

> MotoCross referans profili · Model #18 · `yamaha_mt09_gen4`
> Referans görsel: `docs/gostergeler/Yamaha MT-09 - MT-09 SP (Gen 4 5- TFT) 2024+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Yamaha MT-09 / MT-09 SP (Gen 4 5" TFT) |
| Yıllar | 2024+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Bumerang/bar devir bandı + merkez dijital hız (`BOOMERANG_BAR_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 10.500 rpm |
| Maksimum skala | 12.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `DARK SIDE OF JAPAN` |
| Alt modlar | Theme 1 Cyan, Theme 2 Track, Theme 3 Street, Theme 4 Eco |

## 2. Açılış ve kendini test

Kontak ON ile gösterge kendini test eder, tüm ikazlar yanar; TFT'de Yamaha/YZF açılış grafiği görünür. Analog kadranlı modellerde ibre 0→maksimum→0 süpürmesi yapar.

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
| NORMAL | 0 - 10.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 10.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 12.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F0F4F8 | #06080D |
| Ana renk | #0B0E14 | #F5F7FA |
| Marka vurgusu | #00E5FF | #00E5FF |
| Stage 1 | #FF6D00 | #FF6D00 |
| Stage 2 ters | #FF1744 / #06080D | aynı |

## 6. Araştırma notları

Yamaha TFT'lerinde STREET/TRACK düzeni, otomatik gündüz/gece arka planı ve foto-sensörle parlaklık vardır. R1'de shift indicator ON / OFF / Flash olarak ayarlanır; devir ibresi yeşil→turuncu renk geçişi yapar. MT-09'da bar tach 5.200 rpm'e kadar beyaz, üstünde yeşil, 8.400 rpm'de turuncu olur; vites göstergesi shift anında flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Theme 1 Cyan, Theme 2 Track, Theme 3 Street, Theme 4 Eco**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Yamaha YZF-R1 2015 Service Manual](https://www.manualslib.com/manual/1741086/Yamaha-R1-Series-2015.html)
- [Yamaha MT-09 2023 Features](https://yamahamotorsports.com/models/23-mt-09/features)
- [Yamaha meter development interview](https://for-r.jp/vehicle/25019.html)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
