# Triumph Speed Twin 1200 RS (Oblong Color TFT + LCD) 2025+

> MotoCross referans profili · Model #287 · `triumph_speed_twin_1200_rs`
> Referans görsel: `docs/gostergeler/Triumph Speed Twin 1200 RS (Oblong Color TFT + LCD) 2025+.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Triumph Speed Twin 1200 RS (Oblong Color TFT + LCD) |
| Yıllar | 2025+ |
| Ekran teknolojisi | Tam renkli TFT (`MODERN_TFT`) |
| Yerleşim | Dairesel ring devir saati + merkez hız (`CIRCULAR_RING_TFT`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 8.250 rpm |
| Maksimum skala | 9.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `SPEED TWIN 1200 RS` |
| Alt modlar | Sport, Road |

## 2. Açılış ve kendini test

Kontak ON: LCD'li modellerde ibre 0→maksimum→0 süpürür; TFT'de açılış grafiği ve ikaz kontrolü yapılır. Motor çalışınca yağ basıncı ikazı söner.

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
| NORMAL | 0 - 7.850 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 7.850 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 8.250 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 9.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0C0E14 | #07080C |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #FF3D00 | #FF3D00 |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #FF1744 / #FFFFFF | aynı |

## 6. Araştırma notları

Triumph TFT ve LCD'lerinde mavi gear shift LED'leri 3 LED / 6 LED / SE (kademeli) / OFF modlarında çalışır; 3.500 rpm altında devreye girmez. Rodaj modunda limit kademeli yükselir (3.500→5.000→6.000→7.000→8.000→12.000 rpm). TFT'de bar tach limit yaklaşınca turuncuya döner.

Bu modelde katalog tarafından tanımlı alt modlar: **Sport, Road**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Triumph Street Triple owner's handbook](https://api.triumphtechnicalinformation.com/handbooks/documents/62ac7316d42225817892310f/pdf)
- [Triumph gear shift light modes](https://www.thetriumphforum.com/threads/tft-tach-colors-and-shift-points.14125/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
