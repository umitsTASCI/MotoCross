# TVS Apache RTR 310 2024

> MotoCross referans profili · Model #102 · `tvs_apache_rtr_310`
> Referans görsel: `docs/gostergeler/TVS Apache RTR 310 2024.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | TVS Apache RTR 310 |
| Yıllar | 2024 |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Kavisli süpürme barı + asimetrik dijital blok (`CURVED_SWEEP_BAR_TFT`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 10.000 rpm |
| Maksimum skala | 11.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `APACHE // RTR 310` |
| Alt modlar | Sport, Urban / Rain |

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

Fiziksel desen: **Tek üst shift LED'i**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 9.600 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 9.600 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.000 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 11.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #F5F5F5 | #06080D |
| Ana renk | #141414 | #FFFFFF |
| Marka vurgusu | #E30612 | #E30612 |
| Stage 1 | #E30612 | #E30612 |
| Stage 2 ters | #FFFFFF / #06080D | aynı |

## 6. Araştırma notları

Apache RTR 310'da 5 inç TFT, 5 sürüş moduna özel 5 tema (gündüz/gece), shift light, TPMS, telemetri ve GoPro/kask bağlantısı vardır. RTR 200/160 serisinde segmentli LCD + analog tach görülür. Supermoto modunda arka ABS devre dışı kalır.

Bu modelde katalog tarafından tanımlı alt modlar: **Sport, Urban / Rain**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [TVS Apache RTR 310 feature page](https://www.tvsmotor.com/tvs-apache/apache-rtr-310)
- [TVS Apache RTR 310 owner's manual](https://www.easymanua.ls/tvs/apacha-rtr-310/manual?p=58)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
