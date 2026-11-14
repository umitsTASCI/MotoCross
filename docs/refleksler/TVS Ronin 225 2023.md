# TVS Ronin 225 2023

> MotoCross referans profili · Model #103 · `tvs_ronin_225`
> Referans görsel: `docs/gostergeler/TVS Ronin 225 2023.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | TVS Ronin 225 |
| Yıllar | 2023 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Tek yuvarlak puck TFT/LCD (`SINGLE_PUCK_ROUND_TFT_LCD`) |
| Shift-LED deseni | Fiziksel shift LED'i yok; uyarı ekran içinde (bar/renk) |
| Redline | 8.500 rpm |
| Maksimum skala | 10.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `RONIN // UNLEASHED` |
| Alt modlar | Gravel, Street |

## 2. Açılış ve kendini test

Kontak ON: TVS Racing/SmartXonnect açılış ekranı, tüm ikazların kontrolü, seçili modun teması. Motor çalışınca yağ basıncı ikazı söner.

- Açılış: logo/karşılama animasyonu → tüm ikazların kontrolü → son kullanılan ekran.
- Ekran açılışı yaklaşık 1.2 s; bu sırada hız/devir alanları boş kalır, sonra canlı veriye geçer.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | Logo + ikaz testi + son ekran | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İbre/bar devirle birlikte yükselir; dijital hız 120 ms yumuşatma | anlık |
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
| NORMAL | 0 - 8.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 8.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 8.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 10.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #08090C |
| Ana renk | #141414 | #F2E9D4 |
| Marka vurgusu | #E30612 | #E30612 |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #E30612 / #FFFFFF | aynı |

## 6. Araştırma notları

Apache RTR 310'da 5 inç TFT, 5 sürüş moduna özel 5 tema (gündüz/gece), shift light, TPMS, telemetri ve GoPro/kask bağlantısı vardır. RTR 200/160 serisinde segmentli LCD + analog tach görülür. Supermoto modunda arka ABS devre dışı kalır.

Bu modelde katalog tarafından tanımlı alt modlar: **Gravel, Street**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [TVS Apache RTR 310 feature page](https://www.tvsmotor.com/tvs-apache/apache-rtr-310)
- [TVS Apache RTR 310 owner's manual](https://www.easymanua.ls/tvs/apacha-rtr-310/manual?p=58)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
