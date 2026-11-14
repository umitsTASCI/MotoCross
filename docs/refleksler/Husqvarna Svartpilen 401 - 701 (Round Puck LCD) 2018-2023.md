# Husqvarna Svartpilen 401 - 701 (Round Puck LCD) 2018-2023

> MotoCross referans profili · Model #87 · `husqvarna_svartpilen_puck_lcd`
> Referans görsel: `docs/gostergeler/Husqvarna Svartpilen 401 - 701 (Round Puck LCD) 2018-2023.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Husqvarna Svartpilen 401 / 701 (Round Puck LCD) |
| Yıllar | 2018–2023 |
| Ekran teknolojisi | Retro klasik analog (`RETRO_CLASSIC`) |
| Yerleşim | Tek yuvarlak puck TFT/LCD (`SINGLE_PUCK_ROUND_TFT_LCD`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 9.000 rpm |
| Maksimum skala | 10.500 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Desteklenmiyor |
| Açılış metni | `SVARTPILEN // VITPILEN` |
| Alt modlar | Monochrome Puck |

## 2. Açılış ve kendini test

Kontak ON: gösterge kendini test eder; analog kadranlı sürümlerde ibre 0→maksimum→0 süpürür, TFT sürümlerde logo/açılış animasyonu oynar.

- İğne/süpürme: kontak ON ile 0 → maksimum → 0, yaklaşık 900 ms, yumuşak yavaşlama.
- Tüm ikaz lambaları aynı anda yanar; motor çalışınca yağ basıncı ve jeneratör ikazları söner.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | İbre süpürmesi + ikaz testi | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İğne doğrusal yükselir; dijital hız 120 ms yumuşatma | anlık |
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
| NORMAL | 0 - 8.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 8.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 9.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 10.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0D0F14 | #08090C |
| Ana renk | #F5F5F5 | #FFEA00 |
| Marka vurgusu | #FFEA00 | #FFEA00 |
| Stage 1 | #FFEA00 | #FFEA00 |
| Stage 2 ters | #FFEA00 / #08090C | aynı |

## 6. Araştırma notları

Model, kataloğunda tanımlı OEM ekran teknolojisini kullanır. Açılışta tüm ikaz lambaları kontrol edilir, ardından son kullanılan sürüş ekranı gelir. Shift-light eşiği ve redline model profilinden gelir.

Bu modelde katalog tarafından tanımlı alt modlar: **Monochrome Puck**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

Bu marka için üretici kılavuzu doğrudan erişilebilir değildi; donanım ve refleks profili katalog şartnamesi ile aynı segmentteki doğrulanmış OEM davranışlarından türetildi. Kesin animasyon süreleri uygulama simülasyon spec'idir.

## 7. Kaynaklar


---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
