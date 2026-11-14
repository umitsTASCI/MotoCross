# Triumph Daytona 675R (Analog + 7 Blue LED Shift-Light) 2013-2017

> MotoCross referans profili · Model #82 · `triumph_daytona_675r`
> Referans görsel: `docs/gostergeler/Triumph Daytona 675R (Analog + 7 Blue LED Shift-Light) 2013-2017.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Triumph Daytona 675R (Analog + 7 Blue LED Shift-Light) |
| Yıllar | 2013–2017 |
| Ekran teknolojisi | Analog + dijital hibrit (`ANALOG_HYBRID`) |
| Yerleşim | Merkez analog devir saati + LCD hız/veri (`CENTRAL_ANALOG_HYBRID_LCD`) |
| Shift-LED deseni | 7 mavi LED (Triumph düzeni) |
| Redline | 14.400 rpm |
| Maksimum skala | 16.500 rpm |
| Tepe devir izi (peak hold) | Var |
| Lean / wheelie pod | Destekli |
| Açılış metni | `DAYTONA 675R // TRIPLE` |
| Alt modlar | 675R Blue LED Analog |

## 2. Açılış ve kendini test

Kontak ON: LCD'li modellerde ibre 0→maksimum→0 süpürür; TFT'de açılış grafiği ve ikaz kontrolü yapılır. Motor çalışınca yağ basıncı ikazı söner.

- İğne/süpürme: kontak ON ile 0 → maksimum → 0, yaklaşık 900 ms, yumuşak yavaşlama.
- Tüm ikaz lambaları aynı anda yanar; motor çalışınca yağ basıncı ve jeneratör ikazları söner.

## 3. Refleksler ve tepkiler

| Olay | Göstergenin tepkisi | Zamanlama |
| --- | --- | --- |
| Kontak ON | İbre süpürmesi + ikaz testi | 0-1.2 s |
| Motor çalıştı | Yağ basıncı ikazı söner, rölanti devri canlı okunur | 1-3 s |
| Gaz açma | İğne doğrusal yükselir; dijital hız 120 ms yumuşatma | anlık |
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

Fiziksel desen: **7 mavi LED (Triumph düzeni)**.

| Evre | Devir | Tepki |
| --- | --- | --- |
| NORMAL | 0 - 14.000 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 14.000 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 14.400 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 16.500 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0B0E14 | #07090D |
| Ana renk | #FFFFFF | #FFFFFF |
| Marka vurgusu | #2979FF | #2979FF |
| Stage 1 | #2979FF | #2979FF |
| Stage 2 ters | #2979FF / #FFFFFF | aynı |

## 6. Araştırma notları

Triumph TFT ve LCD'lerinde mavi gear shift LED'leri 3 LED / 6 LED / SE (kademeli) / OFF modlarında çalışır; 3.500 rpm altında devreye girmez. Rodaj modunda limit kademeli yükselir (3.500→5.000→6.000→7.000→8.000→12.000 rpm). TFT'de bar tach limit yaklaşınca turuncuya döner.

Bu modelde katalog tarafından tanımlı alt modlar: **675R Blue LED Analog**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Triumph Street Triple owner's handbook](https://api.triumphtechnicalinformation.com/handbooks/documents/62ac7316d42225817892310f/pdf)
- [Triumph gear shift light modes](https://www.thetriumphforum.com/threads/tft-tach-colors-and-shift-points.14125/)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
