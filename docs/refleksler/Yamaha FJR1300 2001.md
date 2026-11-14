# Yamaha FJR1300 2001

> MotoCross referans profili · Model #246 · `yamaha_fjr1300`
> Referans görsel: `docs/gostergeler/Yamaha FJR1300 2001.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Yamaha FJR1300 |
| Yıllar | 2001 |
| Ekran teknolojisi | Analog + dijital hibrit (`ANALOG_HYBRID`) |
| Yerleşim | Merkez analog devir saati + LCD hız/veri (`CENTRAL_ANALOG_HYBRID_LCD`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 9.000 rpm |
| Maksimum skala | 11.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `FJR // 1300 GRAND TOURER` |
| Alt modlar | Touring, Sport |

## 2. Açılış ve kendini test

Kontak ON ile gösterge kendini test eder, tüm ikazlar yanar; TFT'de Yamaha/YZF açılış grafiği görünür. Analog kadranlı modellerde ibre 0→maksimum→0 süpürmesi yapar.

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
| NORMAL | 0 - 8.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 8.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 9.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 11.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #080A0F |
| Ana renk | #12151C | #F5F5F5 |
| Marka vurgusu | #00B0FF | #00B0FF |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #00B0FF / #FFFFFF | aynı |

## 6. Araştırma notları

Yamaha TFT'lerinde STREET/TRACK düzeni, otomatik gündüz/gece arka planı ve foto-sensörle parlaklık vardır. R1'de shift indicator ON / OFF / Flash olarak ayarlanır; devir ibresi yeşil→turuncu renk geçişi yapar. MT-09'da bar tach 5.200 rpm'e kadar beyaz, üstünde yeşil, 8.400 rpm'de turuncu olur; vites göstergesi shift anında flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Touring, Sport**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Yamaha YZF-R1 2015 Service Manual](https://www.manualslib.com/manual/1741086/Yamaha-R1-Series-2015.html)
- [Yamaha MT-09 2023 Features](https://yamahamotorsports.com/models/23-mt-09/features)
- [Yamaha meter development interview](https://for-r.jp/vehicle/25019.html)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
