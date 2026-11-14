# Kawasaki KLR 650 (Adventure Negative LCD) 2022+

> MotoCross referans profili · Model #270 · `kawasaki_klr_650`
> Referans görsel: `docs/gostergeler/Kawasaki KLR 650 (Adventure Negative LCD) 2022+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Kawasaki KLR 650 (Adventure Negative LCD) |
| Yıllar | 2022+ |
| Ekran teknolojisi | Negatif/pozitif segment LCD (`NEGATIVE_POSITIVE_LCD`) |
| Yerleşim | İkiz klasik analog kadran (tach + speedo) (`DUAL_CLASSIC_ANALOG`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 7.500 rpm |
| Maksimum skala | 9.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Desteklenmiyor |
| Açılış metni | `KAWASAKI // KLR 650` |
| Alt modlar | Adventure LCD |

## 2. Açılış ve kendini test

Kontak ON: tüm ikaz lambaları tabloya göre yanar/söner; TFT açılış kontrolünü yapar. Eski LCD'lerde tach LED segmentleri birkaç saniye flaşlar.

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
| NORMAL | 0 - 7.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 7.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 7.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 9.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0B0E0B | #060906 |
| Ana renk | #F2F7F2 | #F2F7F2 |
| Marka vurgusu | #64DD17 | #64DD17 |
| Stage 1 | #FFAB00 | #FFAB00 |
| Stage 2 ters | #64DD17 / #060906 | aynı |

## 6. Araştırma notları

Kawasaki TFT'lerinde Type 1 (analog görünümlü tach + yol bilgileri) ve Type 2 (bar tach + pist/lap) düzeni vardır. Shift-up göstergesi ayarlanan devirde flaşlar; 2021+ ZX-10R'de harici yarış tipi shift lambası ve 3 flaş deseni bulunur. Menü 5 km/h üzerinde kilitlenir.

Bu modelde katalog tarafından tanımlı alt modlar: **Adventure LCD**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [2022 Ninja ZX-10R Meter Instruments](https://blownfuse.co/kawasaki/ninja-zx-10r/2022-kawasaki-ninja-zx-10r-meter-instruments-owners-manual/)
- [Kawasaki 2021 ZX-10R basın bülteni](https://content2.kawasaki.com/ContentStorage/KMC/PressReleases/663/21bb471e-0560-4031-95bc-c2edcb4fb8c1.pdf)
- [Kawasaki 2013 ZX-10R owner's manual](https://www.cyclechaos.com/images/3/3d/2013_Kawasaki_Ninja_ZX-10R_ABS_owners_manual.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
