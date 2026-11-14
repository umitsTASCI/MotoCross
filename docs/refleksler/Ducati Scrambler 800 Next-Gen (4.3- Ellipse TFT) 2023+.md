# Ducati Scrambler 800 Next-Gen (4.3- Ellipse TFT) 2023+

> MotoCross referans profili · Model #63 · `ducati_scrambler_800`
> Referans görsel: `docs/gostergeler/Ducati Scrambler 800 Next-Gen (4.3- Ellipse TFT) 2023+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Ducati Scrambler 800 Next-Gen (4.3" Ellipse TFT) |
| Yıllar | 2023+ |
| Ekran teknolojisi | Retro klasik analog (`RETRO_CLASSIC`) |
| Yerleşim | Tek yuvarlak puck TFT/LCD (`SINGLE_PUCK_ROUND_TFT_LCD`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 9.000 rpm |
| Maksimum skala | 10.500 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Desteklenmiyor |
| Açılış metni | `LAND OF JOY // SCRAMBLER` |
| Alt modlar | Retro Ellipse |

## 2. Açılış ve kendini test

Kontak ON: Ducati logosu, LED warning check, ana ekran. Motor çalıştıktan sonra yağ basıncı ikazı birkaç saniye içinde söner.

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
| OVER-REV | 10.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #08080B |
| Ana renk | #101014 | #FFFFFF |
| Marka vurgusu | #FFC400 | #FFC400 |
| Stage 1 | #FF8800 | #FF8800 |
| Stage 2 ters | #FF0000 / #FFFFFF | aynı |

## 6. Araştırma notları

Ducati TFT'de kontakta DUCATI logosu ve 11 LED'in sıralı kontrolü yapılır; ardından son kullanılan TRACK veya ROAD düzeni gelir. Panigale V4'te 1.000-15.000 rpm ibreli sanal devir saati ve beyaz→turuncu→kırmızıya dönen shift-light izi vardır. DPL (launch) ayrı bir animasyonla 0-100/0-200 ve 0-400 m sürelerini gösterir.

Bu modelde katalog tarafından tanımlı alt modlar: **Retro Ellipse**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Ducati Panigale V4 owner's manual MY22](https://downloads.ctfassets.net/oifkva25gsx4/1XdddUSDSGzH6JolqLSqML/049b0e0b82c2446635bb8b59a8dcc2bc/OM_-_1927_-_Panigale_V4_-_EN_-_MY22_-_ED01.pdf)
- [Ducati Panigale V4 TFT brochure](https://assets.ctfassets.net/x7j9qwvpvr5s/3dttWusRKXI8VEuLlXcZ9I/0a28fca0e859c95569a04fad99f778b2/Brochure_MY21_Panigale_V4_ENG.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
