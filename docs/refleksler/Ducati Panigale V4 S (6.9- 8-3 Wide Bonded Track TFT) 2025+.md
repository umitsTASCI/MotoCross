# Ducati Panigale V4 S (6.9- 8-3 Wide Bonded Track TFT) 2025+

> MotoCross referans profili · Model #278 · `ducati_panigale_v4_2025`
> Referans görsel: `docs/gostergeler/Ducati Panigale V4 S (6.9- 8-3 Wide Bonded Track TFT) 2025+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Ducati Panigale V4 S (6.9" 8:3 Wide Bonded Track TFT) |
| Yıllar | 2025+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Keskin yatay EVO düzeni; geniş devir şeridi (`SHARP_HORIZONTAL_EVO_TFT`) |
| Shift-LED deseni | İki uçtan merkeze birleşen 5 LED |
| Redline | 15.000 rpm |
| Maksimum skala | 16.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `PANIGALE V4 // 2025` |
| Alt modlar | Track, Road, Info |

## 2. Açılış ve kendini test

Kontak ON: Ducati logosu, LED warning check, ana ekran. Motor çalıştıktan sonra yağ basıncı ikazı birkaç saniye içinde söner.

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
| NORMAL | 0 - 14.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 14.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 15.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F6F6F6 | #080809 |
| Ana renk | #101012 | #FFFFFF |
| Marka vurgusu | #E10600 | #E10600 |
| Stage 1 | #FF8800 | #FF8800 |
| Stage 2 ters | #E10600 / #FFFFFF | aynı |

## 6. Araştırma notları

Ducati TFT'de kontakta DUCATI logosu ve 11 LED'in sıralı kontrolü yapılır; ardından son kullanılan TRACK veya ROAD düzeni gelir. Panigale V4'te 1.000-15.000 rpm ibreli sanal devir saati ve beyaz→turuncu→kırmızıya dönen shift-light izi vardır. DPL (launch) ayrı bir animasyonla 0-100/0-200 ve 0-400 m sürelerini gösterir.

Bu modelde katalog tarafından tanımlı alt modlar: **Track, Road, Info**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Ducati Panigale V4 owner's manual MY22](https://downloads.ctfassets.net/oifkva25gsx4/1XdddUSDSGzH6JolqLSqML/049b0e0b82c2446635bb8b59a8dcc2bc/OM_-_1927_-_Panigale_V4_-_EN_-_MY22_-_ED01.pdf)
- [Ducati Panigale V4 TFT brochure](https://assets.ctfassets.net/x7j9qwvpvr5s/3dttWusRKXI8VEuLlXcZ9I/0a28fca0e859c95569a04fad99f778b2/Brochure_MY21_Panigale_V4_ENG.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
