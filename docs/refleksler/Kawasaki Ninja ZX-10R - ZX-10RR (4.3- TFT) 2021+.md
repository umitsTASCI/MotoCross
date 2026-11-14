# Kawasaki Ninja ZX-10R - ZX-10RR (4.3- TFT) 2021+

> MotoCross referans profili · Model #34 · `kawasaki_zx10r_2021`
> Referans görsel: `docs/gostergeler/Kawasaki Ninja ZX-10R - ZX-10RR (4.3- TFT) 2021+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Kawasaki Ninja ZX-10R / ZX-10RR (4.3" TFT) |
| Yıllar | 2021+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Kavisli süpürme barı + asimetrik dijital blok (`CURVED_SWEEP_BAR_TFT`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 14.300 rpm |
| Maksimum skala | 16.000 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `RIVER MARK // ZX-10R` |
| Alt modlar | Type 1 Street, Type 2 Circuit |

## 2. Açılış ve kendini test

Kontak ON: tüm ikaz lambaları tabloya göre yanar/söner; TFT açılış kontrolünü yapar. Eski LCD'lerde tach LED segmentleri birkaç saniye flaşlar.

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
| NORMAL | 0 - 13.900 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 13.900 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 14.300 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F2F5F2 | #060906 |
| Ana renk | #0B0E0B | #F2F7F2 |
| Marka vurgusu | #64DD17 | #64DD17 |
| Stage 1 | #FFB300 | #FFB300 |
| Stage 2 ters | #FFB300 / #060906 | aynı |

## 6. Araştırma notları

Kawasaki TFT'lerinde Type 1 (analog görünümlü tach + yol bilgileri) ve Type 2 (bar tach + pist/lap) düzeni vardır. Shift-up göstergesi ayarlanan devirde flaşlar; 2021+ ZX-10R'de harici yarış tipi shift lambası ve 3 flaş deseni bulunur. Menü 5 km/h üzerinde kilitlenir.

Bu modelde katalog tarafından tanımlı alt modlar: **Type 1 Street, Type 2 Circuit**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [2022 Ninja ZX-10R Meter Instruments](https://blownfuse.co/kawasaki/ninja-zx-10r/2022-kawasaki-ninja-zx-10r-meter-instruments-owners-manual/)
- [Kawasaki 2021 ZX-10R basın bülteni](https://content2.kawasaki.com/ContentStorage/KMC/PressReleases/663/21bb471e-0560-4031-95bc-c2edcb4fb8c1.pdf)
- [Kawasaki 2013 ZX-10R owner's manual](https://www.cyclechaos.com/images/3/3d/2013_Kawasaki_Ninja_ZX-10R_ABS_owners_manual.pdf)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
