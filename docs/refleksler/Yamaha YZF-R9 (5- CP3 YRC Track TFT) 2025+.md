# Yamaha YZF-R9 (5- CP3 YRC Track TFT) 2025+

> MotoCross referans profili · Model #267 · `yamaha_yzf_r9`
> Referans görsel: `docs/gostergeler/Yamaha YZF-R9 (5- CP3 YRC Track TFT) 2025+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Yamaha YZF-R9 (5" CP3 YRC Track TFT) |
| Yıllar | 2025+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Bumerang/bar devir bandı + merkez dijital hız (`BOOMERANG_BAR_TFT`) |
| Shift-LED deseni | İki uçtan merkeze birleşen 5 LED |
| Redline | 10.800 rpm |
| Maksimum skala | 12.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `YAMAHA // YZF-R9` |
| Alt modlar | Theme 1 Track, Theme 2 Street, Theme 3 Minimal |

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

Fiziksel desen: **İki uçtan merkeze birleşen 5 LED**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 10.400 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 10.400 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.800 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 12.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0B0E16 | #06080D |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #0055FF | #0055FF |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #0055FF / #FFFFFF | aynı |

## 6. Araştırma notları

Yamaha TFT'lerinde STREET/TRACK düzeni, otomatik gündüz/gece arka planı ve foto-sensörle parlaklık vardır. R1'de shift indicator ON / OFF / Flash olarak ayarlanır; devir ibresi yeşil→turuncu renk geçişi yapar. MT-09'da bar tach 5.200 rpm'e kadar beyaz, üstünde yeşil, 8.400 rpm'de turuncu olur; vites göstergesi shift anında flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Theme 1 Track, Theme 2 Street, Theme 3 Minimal**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Yamaha YZF-R1 2015 Service Manual](https://www.manualslib.com/manual/1741086/Yamaha-R1-Series-2015.html)
- [Yamaha MT-09 2023 Features](https://yamahamotorsports.com/models/23-mt-09/features)
- [Yamaha meter development interview](https://for-r.jp/vehicle/25019.html)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
