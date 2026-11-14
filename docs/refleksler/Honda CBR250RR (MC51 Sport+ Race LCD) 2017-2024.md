# Honda CBR250RR (MC51 Sport+ Race LCD) 2017-2024

> MotoCross referans profili · Model #30 · `honda_cbr250rr_mc51`
> Referans görsel: `docs/gostergeler/Honda CBR250RR (MC51 Sport+ Race LCD) 2017-2024.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Honda CBR250RR (MC51 Sport+ Race LCD) |
| Yıllar | 2017–2024 |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | F1 tarzı dijital ark/segment bar (`F1_DIGITAL_ARC_BAR`) |
| Shift-LED deseni | İki uçtan merkeze birleşen 5 LED |
| Redline | 14.000 rpm |
| Maksimum skala | 16.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `CBR250RR // SPORT+` |
| Alt modlar | Sport+, Sport, Comfort |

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
| NORMAL | 0 - 13.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 13.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 14.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0B0E16 | #06080D |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #E60012 | #E60012 |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #E60012 / #FFFFFF | aynı |

## 6. Araştırma notları

Honda TFT'lerinde 3'e kadar düzen, otomatik parlaklık ve gündüz/gece arka planı vardır. CBR1000RR-R'de soğuk startta redline 8.000 rpm'e iner, motor sıcaklığı çalışma aralığına gelince 14.000 rpm'in üzerine çıkar. Devir göstergesi ve vites konumu düzenler arasında sabit kalır.

Bu modelde katalog tarafından tanımlı alt modlar: **Sport+, Sport, Comfort**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Honda CBR1000RR-R Fireblade SP 2024 basın bülteni](https://hondanews.eu/gb/en/motorcycles/media/pressreleases/462152/24ym-honda-cbr1000rr-r-fireblade-sp)
- [Honda CBR1000RR-R instrument panel](https://powersports.honda.com/motorcycle/supersport/cbr1000rr-r-fireblade-sp)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
