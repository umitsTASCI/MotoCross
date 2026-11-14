# Aprilia RSV Mille 1000 R (White Analog + Twin Green LCD) 2001-2003

> MotoCross referans profili · Model #283 · `aprilia_rsv_mille_rp`
> Referans görsel: `docs/gostergeler/Aprilia RSV Mille 1000 R (White Analog + Twin Green LCD) 2001-2003.jpg`

## 1. Donanım özeti

| Alan | Değer |
| --- | --- |
| Marka / model | Aprilia RSV Mille 1000 R (White Analog + Twin Green LCD) |
| Yıllar | 2001–2003 |
| Ekran teknolojisi | Analog + dijital hibrit (`ANALOG_HYBRID`) |
| Yerleşim | Merkez analog devir saati + LCD hız/veri (`CENTRAL_ANALOG_HYBRID_LCD`) |
| Shift-LED deseni | Tek üst shift LED'i |
| Redline | 10.500 rpm |
| Maksimum skala | 12.000 rpm |
| Tepe devir izi (peak hold) | Yok |
| Lean / wheelie pod | Destekli |
| Açılış metni | `APRILIA // RSV MILLE R` |
| Alt modlar | Green LCD Analog |

## 2. Açılış ve kendini test

Kontak ON: 2 sn dinamik grafik + tüm ikazlar; ardından son düzen. Motor çalışınca yağ basıncı ikazı söner; ABS 5 km/h sonrası testi tamamlar.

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
| NORMAL | 0 - 10.100 rpm | Palet normal; shift ikazı kapalı |
| STAGE 1 (yaklaşma) | 10.100 rpm | Shift LED'leri yanar / bar uyarı rengine döner |
| STAGE 2 (şimdi) | 10.500 rpm | 8 Hz ters renk flaşı; sürücüye vites büyütme çağrısı |
| OVER-REV | 12.000 rpm | 12 Hz hızlı flaş + limiter durumu |

## 5. Renk paleti

| Rol | Gündüz | Gece |
| --- | --- | --- |
| Arka plan | #0F1410 | #0A0F0B |
| Ana renk | #D9FFCC | #9CFF7A |
| Marka vurgusu | #FF1E1E | #FF1E1E |
| Stage 1 | #FF9100 | #FF9100 |
| Stage 2 ters | #FF1E1E / #FFFFFF | aynı |

## 6. Araştırma notları

Aprilia'da kontak ON ile 2 saniye boyunca dinamik grafik ve tüm ikaz lambaları yanar; RSV4/Tuono logosu görünür. ROAD/RACE düzenleri vardır, alacakaranlık sensörü gündüz/gece modunu otomatik değiştirir. Shift light eşiği aşılınca devir barı ve immobilizer LED'i flaşlar.

Bu modelde katalog tarafından tanımlı alt modlar: **Green LCD Analog**. Mod değişiminde palet ve öncelikli veri alanları değişir; OEM'de mod adı ekranın üst/orta bölgesinde kalıcıdır.

## 7. Kaynaklar

- [Aprilia RSV4 1100 use and maintenance manual](https://apriliasuperstore.com/pdf/179061)
- [Aprilia Tuono V4 1100 manual](https://apriliasuperstore.com/pdf/179067)

---

*Bu dosya MotoCross OEM referans arşivi için üretildi. Marka davranışları üretici kılavuzlarına; milisaniye değerleri ve flaş frekansları MotoCross simülasyon spec'ine dayanır.*
